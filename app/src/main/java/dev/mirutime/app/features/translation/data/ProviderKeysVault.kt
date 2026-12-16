package dev.mirutime.app.features.translation.data

import dev.mirutime.app.features.settings.data.AppSettings
import dev.mirutime.app.features.settings.data.BackupJson
import kotlinx.serialization.Serializable
import java.io.ByteArrayOutputStream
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
    val keys: Map<String, String> = emptyMap(),
    val profiles: Map<String, String> = emptyMap(),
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
    file
}

/** Same bounded read as the glossary import: a picked file cannot be buffered whole. */
fun readProviderKeysText(stream: InputStream): String {
    val limit = MaxProviderKeysFileChars.toLong() * 4 + 1
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(8 * 1024)
    while (out.size() < limit) {
        val want = minOf(buffer.size.toLong(), limit - out.size()).toInt()
        val read = stream.read(buffer, 0, want)
        if (read < 0) break
        out.write(buffer, 0, read)
    }
    return out.toByteArray().toString(Charsets.UTF_8)
}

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
)

/** Providers that currently have a key, for the settings row. */
fun providerKeysCount(): Int = collectProviderKeys().let { it.keys.size + it.profiles.size }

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
    val imported = file.profiles.filterValues { it.isNotBlank() }
    if (imported.isNotEmpty()) {
        val existing = AppSettings.compatibleProfiles
        val matched = imported.keys.intersect(existing.mapTo(HashSet()) { it.id })
        if (matched.isNotEmpty()) {
            AppSettings.compatibleProfiles = existing.map { profile ->
                imported[profile.id]?.let { profile.copy(keys = it) } ?: profile
            }
            applied += matched.size
        }
    }
    return applied
}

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
