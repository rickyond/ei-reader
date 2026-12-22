package dev.eireader.app.features.opds.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import dev.eireader.core.log.EiLog
import java.io.File
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private const val ENCRYPTED_PREFIX = "ei1:"

/**
 * Login/password pairs for OPDS catalogs, keyed by catalog id.
 *
 * The file lives in noBackupFilesDir and, on device, is AES-256-GCM sealed with
 * a key from the Android Keystore: the key is not exportable and dies with the
 * install, so a copied file is useless elsewhere. Files written by older builds
 * are plaintext JSON; they still read and get sealed on the next write.
 *
 * Unit tests pass the plain codec, because the JVM has no Keystore.
 */
class OpdsCredentialStore internal constructor(
    private val file: File,
    private val codec: Codec = Codec.Plain,
) {
    // org.json cannot run in JVM unit tests (the android.jar stub returns
    // null under returnDefaultValues); kotlinx.serialization is already an app
    // dependency and behaves the same on both.
    @Serializable
    data class Credentials(val login: String, val password: String)

    /** Turns the JSON payload into what lands on disk, and back. */
    internal interface Codec {
        /** True when [encode] hides the payload, so old plaintext files migrate. */
        val encrypts: Boolean

        fun encode(text: String): String

        /** Plaintext for [raw], [raw] itself for a legacy file, null if unreadable. */
        fun decode(raw: String): String?

        object Plain : Codec {
            override val encrypts = false
            override fun encode(text: String): String = text
            override fun decode(raw: String): String = raw
        }
    }

    private val json = Json { ignoreUnknownKeys = true }

    @Synchronized
    fun read(): Map<String, Credentials> {
        val raw = runCatching { file.readText() }.getOrNull() ?: return emptyMap()
        val text = codec.decode(raw) ?: return emptyMap()
        val all = runCatching { json.decodeFromString<Map<String, Credentials>>(text) }
            .getOrDefault(emptyMap())
        if (codec.encrypts && !raw.startsWith(ENCRYPTED_PREFIX) && all.isNotEmpty()) {
            write(all)
        }
        return all
    }

    @Synchronized
    fun put(id: String, login: String, password: String) {
        // Emptying both fields is "no login": drop the row so the catalog row
        // stops claiming saved credentials.
        if (login.isBlank() && password.isBlank()) {
            remove(id)
            return
        }
        val all = read().toMutableMap()
        all[id] = Credentials(login, password)
        write(all)
    }

    fun get(id: String): Credentials? = read()[id]

    @Synchronized
    fun remove(id: String) {
        val all = read().toMutableMap()
        if (all.remove(id) == null) return
        write(all)
    }

    @Synchronized
    fun clear() {
        file.delete()
    }

    private fun write(all: Map<String, Credentials>) {
        val text = json.encodeToString(all)
        val payload = runCatching { codec.encode(text) }.getOrElse { error ->
            // A missing Keystore key must not take the settings screen down.
            EiLog.w("opds", "credential-write-failed", error)
            return
        }
        file.parentFile?.mkdirs()
        // Temp + rename: a process death mid-write must not leave a truncated
        // file that reads as "no saved credentials".
        val temp = File(file.parentFile, "${file.name}.tmp")
        temp.writeText(payload)
        if (!temp.renameTo(file)) file.writeText(payload)
        temp.delete()
    }

    companion object {
        private const val FILE_NAME = "opds_credentials.json"

        /** Excluded from Auto Backup and from the app's own export by location. */
        fun android(context: Context): OpdsCredentialStore =
            OpdsCredentialStore(File(context.noBackupFilesDir, FILE_NAME), KeystoreCodec())
    }
}

/**
 * AES-256-GCM under a non-exportable Android Keystore key. On-disk layout is
 * `ei1:` + base64(IV || ciphertext || tag).
 */
private class KeystoreCodec : OpdsCredentialStore.Codec {
    override val encrypts = true

    override fun encode(text: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val payload = cipher.iv + cipher.doFinal(text.toByteArray(StandardCharsets.UTF_8))
        return ENCRYPTED_PREFIX + Base64.getEncoder().encodeToString(payload)
    }

    override fun decode(raw: String): String? {
        if (!raw.startsWith(ENCRYPTED_PREFIX)) return raw
        return runCatching {
            val payload = Base64.getDecoder()
                .decode(raw.removePrefix(ENCRYPTED_PREFIX).trim())
            require(payload.size > IV_BYTES)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                key(),
                GCMParameterSpec(TAG_BITS, payload, 0, IV_BYTES),
            )
            String(cipher.doFinal(payload, IV_BYTES, payload.size - IV_BYTES), StandardCharsets.UTF_8)
        }.getOrNull()
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (store.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val ALIAS = "opds_credentials"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        // Keystore GCM IVs are 12 bytes; the tag is 16.
        const val IV_BYTES = 12
        const val TAG_BITS = 128
    }
}
