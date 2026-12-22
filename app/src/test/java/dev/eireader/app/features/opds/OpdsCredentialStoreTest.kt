package dev.eireader.app.features.opds

import dev.eireader.app.features.opds.data.OpdsCredentialStore
import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OpdsCredentialStoreTest {
    private val tempDirs = mutableListOf<File>()

    @After
    fun tearDown() {
        tempDirs.forEach { it.deleteRecursively() }
    }

    @Test
    fun `round-trips login and password per catalog`() {
        val store = OpdsCredentialStore(file("credentials.json"))
        store.put("a", "user", "пароль")
        store.put("b", "other", "secret")

        assertEquals(
            OpdsCredentialStore.Credentials("user", "пароль"),
            store.get("a"),
        )
        assertEquals(setOf("a", "b"), store.read().keys)

        // A second store on the same file sees the persisted map.
        assertEquals("secret", OpdsCredentialStore(file("credentials.json")).get("b")?.password)
    }

    @Test
    fun `clearing both fields drops the saved credentials`() {
        val store = OpdsCredentialStore(file("credentials.json"))
        store.put("a", "user", "pass")

        store.put("a", "", "")

        assertNull(store.get("a"))
        assertTrue(store.read().isEmpty())
    }

    @Test
    fun `corrupt file reads as empty instead of throwing`() {
        val file = file("credentials.json")
        file.parentFile?.mkdirs()
        file.writeText("{not json")

        val store = OpdsCredentialStore(file)
        assertTrue(store.read().isEmpty())
        assertNull(store.get("a"))

        // A write after corruption recovers a valid file.
        store.put("a", "user", "pass")
        assertEquals("user", store.get("a")?.login)
    }

    @Test
    fun `remove drops only the chosen catalog and clear deletes the file`() {
        val file = file("credentials.json")
        val store = OpdsCredentialStore(file)
        store.put("a", "user", "pass")
        store.put("b", "other", "secret")

        store.remove("a")
        assertNull(store.get("a"))
        assertEquals("secret", store.get("b")?.password)

        store.clear()
        assertTrue(store.read().isEmpty())
    }

    @Test
    fun `an encrypted store keeps the json off disk and seals a legacy file`() {
        // Stands in for the Keystore codec, which a JVM test cannot provide.
        val sealed = OpdsCredentialStore(file("credentials.json"), ReversingCodec())
        sealed.put("a", "user", "pass")
        val onDisk = file("credentials.json").readText()
        assertFalse(onDisk.contains("pass"))
        assertEquals("user", sealed.get("a")?.login)
        // A second store on the same file decrypts it.
        assertEquals(
            "pass",
            OpdsCredentialStore(file("credentials.json"), ReversingCodec()).get("a")?.password,
        )

        // A file from an older build is plaintext JSON: still readable, and the
        // first write seals it.
        val legacy = file("legacy.json")
        legacy.writeText("""{"b":{"login":"l","password":"p"}}""")
        val migrated = OpdsCredentialStore(legacy, ReversingCodec())
        assertEquals("p", migrated.get("b")?.password)
        assertFalse(legacy.readText().contains("password"))
    }

    @Test
    fun `a file that cannot be decrypted reads as empty`() {
        val file = file("credentials.json")
        file.writeText("ei1:not-ours")
        val broken = object : OpdsCredentialStore.Codec {
            override val encrypts = true
            override fun encode(text: String): String = text
            override fun decode(raw: String): String? = null
        }
        assertTrue(OpdsCredentialStore(file, broken).read().isEmpty())
    }

    private class ReversingCodec : OpdsCredentialStore.Codec {
        override val encrypts = true
        override fun encode(text: String): String = "sealed:" + text.reversed()
        override fun decode(raw: String): String =
            if (raw.startsWith("sealed:")) raw.removePrefix("sealed:").reversed() else raw
    }

    private var dir: File? = null

    private fun file(name: String): File = File(dir(), name)

    private fun dir(): File = dir ?: Files.createTempDirectory("opds-credentials").toFile()
        .also {
            dir = it
            tempDirs += it
        }
}
