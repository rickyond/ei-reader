package dev.eireader.app.features.translation.data

import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.app.features.settings.data.BackupJson
import dev.eireader.app.features.settings.data.CompatibleProfile
import dev.eireader.app.features.settings.data.newProfileId
import kotlinx.serialization.Serializable
import java.io.InputStream
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * The provider keys in one portable file. This is the only export that carries
 * secrets, so it is deliberately separate from the settings backup and the
 * glossary export: the body is AES-256-GCM encrypted under a passphrase the
 * user types (PBKDF2-HMAC-SHA256), and the envelope holds nothing but the salt,
 * the IV and the sealed bytes.
 */
@Serializable
data class ProviderKeysFile(
    val version: Int = ProviderKeysFormatVersion,
    // Slot (provider id) or profile id -> the newline-separated keys behind it.
    val keys: Map<String, String> = emptyMap(),
    val profiles: Map<String, String> = emptyMap(),
    // Endpoint and model of every saved profile: a key alone is useless after a
    // reinstall, and the settings backup that carries them may not be restored.
    val profileDetails: List<ProviderProfileRecord> = emptyList(),
    val endpoints: ProviderEndpoints = ProviderEndpoints(),
)

/** One saved OpenAI-compatible endpoint as it travels in the key file. */
@Serializable
data class ProviderProfileRecord(
    val id: String,
    val name: String = "",
    val baseUrl: String = "",
    val model: String = "",
    val keys: String = "",
    // Per-endpoint limits; 0 means "follow the global ones" after import too.
    val timeoutSeconds: Int = 0,
    val maxAttempts: Int = 0,
    val maxCharsPerRequest: Int = 0,
    val chunkConcurrency: Int = 0,
    val maxOutputTokens: Int = 0,
)

/** Endpoint fields of the single-config providers, blank when unchanged. */
@Serializable
data class ProviderEndpoints(
    val openAiBaseUrl: String = "",
    val openAiModel: String = "",
    val geminiModel: String = "",
    val anthropicModel: String = "",
    val openAiCompatibleBaseUrl: String = "",
    val openAiCompatibleModel: String = "",
    val yandexCloudFolderId: String = "",
)

const val ProviderKeysFormatVersion = 1

/** Anything bigger than a keys file is not ours. */
const val MaxProviderKeysFileChars = 1_000_000

private const val ProviderKeysFormat = "ei-reader/provider-keys"
private const val ProviderKeysKdf = "PBKDF2WithHmacSHA256"
private const val ProviderKeysIterations = 210_000
private const val MinIterations = 10_000
private const val MaxIterations = 2_000_000
private const val MinPassphraseChars = 8
private const val SaltBytes = 16
private const val IvBytes = 12
private const val TagBits = 128
private const val MaxSealedBytes = MaxProviderKeysFileChars

/** The JSON on disk: no provider name, key prefix or count is visible. */
@Serializable
internal data class EncryptedKeysFile(
    val format: String = ProviderKeysFormat,
    val version: Int = ProviderKeysFormatVersion,
    val kdf: String = ProviderKeysKdf,
    val iterations: Int = ProviderKeysIterations,
    val salt: String,
    val iv: String,
    val data: String,
)

fun minProviderKeysPassphrase(): Int = MinPassphraseChars

/** Encrypts [file] under [passphrase]; the file never leaves memory in clear. */
fun encryptProviderKeys(file: ProviderKeysFile, passphrase: CharArray): String {
    require(passphrase.size >= MinPassphraseChars) { "Passphrase is too short" }
    val random = SecureRandom()
    val salt = ByteArray(SaltBytes).also(random::nextBytes)
    val iv = ByteArray(IvBytes).also(random::nextBytes)
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(
        Cipher.ENCRYPT_MODE,
        deriveKey(passphrase, salt, ProviderKeysIterations),
        GCMParameterSpec(TagBits, iv),
    )
    val plain = BackupJson.encodeToString(ProviderKeysFile.serializer(), file).encodeToByteArray()
    val sealed = cipher.doFinal(plain)
    return BackupJson.encodeToString(
        EncryptedKeysFile.serializer(),
        EncryptedKeysFile(salt = b64(salt), iv = b64(iv), data = b64(sealed)),
    )
}

/** Wrong passphrase and tampered bytes both fail here, nothing is written. */
fun decryptProviderKeys(text: String, passphrase: CharArray): Result<ProviderKeysFile> = runCatching {
    require(text.length <= MaxProviderKeysFileChars) { "Key file is too large" }
    val envelope = BackupJson.decodeFromString(EncryptedKeysFile.serializer(), text)
    require(envelope.format == ProviderKeysFormat) { "Not an EI Reader key file" }
    require(envelope.version <= ProviderKeysFormatVersion) { "Unsupported key file version" }
    require(envelope.kdf == ProviderKeysKdf) { "Unsupported key derivation" }
    require(envelope.iterations in MinIterations..MaxIterations) { "Unsupported iteration count" }
    val salt = unb64(envelope.salt)
    val iv = unb64(envelope.iv)
    require(salt.size == SaltBytes && iv.size == IvBytes) { "Damaged key file" }
    val sealed = unb64(envelope.data)
    require(sealed.size <= MaxSealedBytes) { "Key file is too large" }
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(
        Cipher.DECRYPT_MODE,
        deriveKey(passphrase, salt, envelope.iterations),
        GCMParameterSpec(TagBits, iv),
    )
    val plain = cipher.doFinal(sealed).decodeToString()
    val file = BackupJson.decodeFromString(ProviderKeysFile.serializer(), plain)
    require(file.version <= ProviderKeysFormatVersion) { "Unsupported key file version" }
    migrateProviderKeysFile(file)
}

/**
 * Brings an accepted file up to [ProviderKeysFormatVersion]. Older exports may
 * predate the per-profile limits (the defaults fill them in) and a hand-edited
 * file may carry duplicate ids or slider values the UI would never produce; the
 * import then always works on one shape. Newer versions are rejected before
 * this runs, so a future format is never silently half-applied.
 */
internal fun migrateProviderKeysFile(file: ProviderKeysFile): ProviderKeysFile = file.copy(
    version = ProviderKeysFormatVersion,
    profiles = file.profiles.filterKeys { it.isNotBlank() },
    profileDetails = file.profileDetails
        .filter { it.id.isNotBlank() }
        .distinctBy { it.id }
        .map { record ->
            record.copy(
                name = record.name.trim(),
                baseUrl = record.baseUrl.trim(),
                model = record.model.trim(),
                timeoutSeconds = record.timeoutSeconds.coerceIn(0, 900),
                maxAttempts = record.maxAttempts.coerceIn(0, 10),
                maxCharsPerRequest = record.maxCharsPerRequest.coerceIn(0, 50_000),
                chunkConcurrency = record.chunkConcurrency.coerceIn(0, 32),
                maxOutputTokens = record.maxOutputTokens.coerceIn(0, 16_000),
            )
        },
)

/** Same bounded read as the glossary import: a picked file cannot be buffered whole. */
fun readProviderKeysText(stream: InputStream): String =
    readUtf8Text(stream, MaxProviderKeysFileChars)

/** Every configured key, empty slots dropped so the file stays small. */
fun collectProviderKeys(): ProviderKeysFile = ProviderKeysFile(
    keys = mapOf(
        "GOOGLE_PA" to AppSettings.googlePaKeys,
        "GEMINI" to AppSettings.geminiKeys,
        "OPENAI" to AppSettings.openAiKeys,
        "OPENAI_COMPATIBLE" to AppSettings.openAiCompatibleKeys,
        "ANTHROPIC" to AppSettings.anthropicKeys,
        "DEEPL" to AppSettings.deeplKeys,
        "YANDEX_CLOUD" to AppSettings.yandexCloudKeys,
    ).filterValues { it.isNotBlank() },
    profiles = AppSettings.compatibleProfiles
        .filter { it.keys.isNotBlank() }
        .associate { it.id to it.keys },
    profileDetails = AppSettings.compatibleProfiles.map { profile ->
        ProviderProfileRecord(
            id = profile.id,
            name = profile.name,
            baseUrl = profile.baseUrl,
            model = profile.model,
            keys = profile.keys,
            timeoutSeconds = profile.timeoutSeconds,
            maxAttempts = profile.maxAttempts,
            maxCharsPerRequest = profile.maxCharsPerRequest,
            chunkConcurrency = profile.chunkConcurrency,
            maxOutputTokens = profile.maxOutputTokens,
        )
    },
    endpoints = ProviderEndpoints(
        openAiBaseUrl = AppSettings.openAiBaseUrl,
        openAiModel = AppSettings.openAiModel,
        geminiModel = AppSettings.geminiModel,
        anthropicModel = AppSettings.anthropicModel,
        openAiCompatibleBaseUrl = AppSettings.openAiCompatibleBaseUrl,
        openAiCompatibleModel = AppSettings.openAiCompatibleModel,
        yandexCloudFolderId = AppSettings.yandexCloudFolderId,
    ),
)

/** Providers that currently have a key, for the settings row. */
fun providerKeysCount(): Int = collectProviderKeys().let { it.keys.size + it.profiles.size }

/** Total API keys across every provider and saved profile (one key per line). */
fun providerKeyCount(): Int {
    fun count(raw: String): Int =
        raw.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.distinct().count()
    val file = collectProviderKeys()
    return file.keys.values.sumOf(::count) + file.profiles.values.sumOf(::count)
}

/**
 * Blanks every stored key and keeps the profiles, endpoints and models: the
 * user can retype a key without losing the setup. Returns slots cleared.
 */
fun clearProviderKeys(): Int {
    var cleared = 0
    fun blank(value: String, set: (String) -> Unit) {
        if (value.isNotBlank()) {
            set("")
            cleared++
        }
    }
    blank(AppSettings.googlePaKeys) { AppSettings.googlePaKeys = it }
    blank(AppSettings.geminiKeys) { AppSettings.geminiKeys = it }
    blank(AppSettings.openAiKeys) { AppSettings.openAiKeys = it }
    blank(AppSettings.openAiCompatibleKeys) { AppSettings.openAiCompatibleKeys = it }
    blank(AppSettings.anthropicKeys) { AppSettings.anthropicKeys = it }
    blank(AppSettings.deeplKeys) { AppSettings.deeplKeys = it }
    blank(AppSettings.yandexCloudKeys) { AppSettings.yandexCloudKeys = it }
    val profiles = AppSettings.compatibleProfiles
    val withoutKeys = profiles.map { profile ->
        if (profile.keys.isBlank()) {
            profile
        } else {
            cleared++
            profile.copy(keys = "")
        }
    }
    if (withoutKeys != profiles) AppSettings.compatibleProfiles = withoutKeys
    return cleared
}

/**
 * Overwrites the keys present in [file] and leaves every other provider alone:
 * an import cannot wipe a key the file does not mention. Returns how many
 * provider slots changed.
 */
fun applyProviderKeys(file: ProviderKeysFile): Int {
    var applied = 0
    file.keys.forEach { (slot, value) ->
        if (value.isBlank()) return@forEach
        when (slot) {
            "GOOGLE_PA" -> AppSettings.googlePaKeys = value
            "GEMINI" -> AppSettings.geminiKeys = value
            "OPENAI" -> AppSettings.openAiKeys = value
            "OPENAI_COMPATIBLE" -> AppSettings.openAiCompatibleKeys = value
            "ANTHROPIC" -> AppSettings.anthropicKeys = value
            "DEEPL" -> AppSettings.deeplKeys = value
            "YANDEX_CLOUD" -> AppSettings.yandexCloudKeys = value
            else -> return@forEach
        }
        applied++
    }
    file.endpoints.let { endpoints ->
        endpoints.openAiBaseUrl.takeIf(String::isNotBlank)?.let { AppSettings.openAiBaseUrl = it }
        endpoints.openAiModel.takeIf(String::isNotBlank)?.let { AppSettings.openAiModel = it }
        endpoints.geminiModel.takeIf(String::isNotBlank)?.let { AppSettings.geminiModel = it }
        endpoints.anthropicModel.takeIf(String::isNotBlank)?.let { AppSettings.anthropicModel = it }
        endpoints.openAiCompatibleBaseUrl.takeIf(String::isNotBlank)?.let {
            AppSettings.openAiCompatibleBaseUrl = it
        }
        endpoints.openAiCompatibleModel.takeIf(String::isNotBlank)?.let {
            AppSettings.openAiCompatibleModel = it
        }
        endpoints.yandexCloudFolderId.takeIf(String::isNotBlank)?.let {
            AppSettings.yandexCloudFolderId = it
        }
    }
    // Legacy files carry only id -> keys; detail records also carry the endpoint
    // and model, and a profile unknown to this install is created from them.
    val details = file.profileDetails.associateBy { it.id }
    val legacy = file.profiles.filterValues { it.isNotBlank() }
    val existing = AppSettings.compatibleProfiles
    val existingById = existing.associateBy { it.id }
    val patched = existing.map { profile ->
        // Only patch a profile the file actually describes. A file may reuse
        // this id for a different gateway; that record is handled below.
        val record = details[profile.id]
        val detail = record?.takeIf { it.sameEndpointAs(profile) }
        // A detail record owns its id: the legacy id -> keys map would hand this
        // profile the other gateway's key, which then gets sent to the wrong host.
        val keys = if (record == null) {
            legacy[profile.id]
        } else {
            detail?.keys?.takeIf(String::isNotBlank)
        }
        if (detail == null && keys == null) return@map profile
        applied++
        profile.copy(
            name = detail?.name?.takeIf(String::isNotBlank) ?: profile.name,
            baseUrl = detail?.baseUrl?.takeIf(String::isNotBlank) ?: profile.baseUrl,
            model = detail?.model?.takeIf(String::isNotBlank) ?: profile.model,
            keys = keys ?: profile.keys,
            timeoutSeconds = detail?.timeoutSeconds?.takeIf { it > 0 } ?: profile.timeoutSeconds,
            maxAttempts = detail?.maxAttempts?.takeIf { it > 0 } ?: profile.maxAttempts,
            maxCharsPerRequest = detail?.maxCharsPerRequest?.takeIf { it > 0 }
                ?: profile.maxCharsPerRequest,
            chunkConcurrency = detail?.chunkConcurrency?.takeIf { it > 0 } ?: profile.chunkConcurrency,
            maxOutputTokens = detail?.maxOutputTokens?.takeIf { it > 0 } ?: profile.maxOutputTokens,
        )
    }
    // Same id at a different endpoint = a different profile. Overwriting the
    // local one would mix this gateway's name/model into the other's, so keep
    // both and hand the imported record a free id.
    val added = mutableListOf<CompatibleProfile>()
    val idsInUse = existing.toMutableList()
    file.profileDetails.forEach { record ->
        val local = existingById[record.id]
        if (record.baseUrl.isBlank() || (local != null && record.sameEndpointAs(local))) {
            return@forEach
        }
        val profile = CompatibleProfile(
            id = if (idsInUse.any { it.id == record.id }) newProfileId(idsInUse) else record.id,
            name = record.name,
            baseUrl = record.baseUrl,
            model = record.model,
            keys = record.keys,
            timeoutSeconds = record.timeoutSeconds,
            maxAttempts = record.maxAttempts,
            maxCharsPerRequest = record.maxCharsPerRequest,
            chunkConcurrency = record.chunkConcurrency,
            maxOutputTokens = record.maxOutputTokens,
        )
        added += profile
        idsInUse += profile
        applied++
    }
    if (added.isNotEmpty() || patched != existing) {
        AppSettings.compatibleProfiles = patched + added
    }
    return applied
}

/** Blank baseUrl means the record predates the field; treat it as the same one. */
private fun ProviderProfileRecord.sameEndpointAs(profile: CompatibleProfile): Boolean =
    baseUrl.isBlank() ||
        profile.baseUrl.isBlank() ||
        baseUrl.trim().equals(profile.baseUrl.trim(), ignoreCase = true)

private fun deriveKey(passphrase: CharArray, salt: ByteArray, iterations: Int): SecretKeySpec {
    val spec = PBEKeySpec(passphrase, salt, iterations, 256)
    try {
        val bytes = SecretKeyFactory.getInstance(ProviderKeysKdf).generateSecret(spec).encoded
        return SecretKeySpec(bytes, "AES")
    } finally {
        spec.clearPassword()
    }
}

private fun b64(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)

private fun unb64(text: String): ByteArray = Base64.getDecoder().decode(text)
