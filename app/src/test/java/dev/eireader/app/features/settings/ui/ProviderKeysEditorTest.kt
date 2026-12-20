package dev.eireader.app.features.settings.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderKeysEditorTest {

    @Test
    fun `parseKeyLines trims drops blank lines and dedupes`() {
        assertEquals(
            listOf("key-a", "key-b", "key-c"),
            parseKeyLines(" key-a \n\nkey-b\nkey-a\n key-c "),
        )
        assertTrue(parseKeyLines(" \n\t\n").isEmpty())
    }

    @Test
    fun `maskKey never exposes more than the last four characters`() {
        assertEquals("••••", maskKey("abc"))
        assertEquals("••••••wxyz", maskKey("sk-secret-wxyz"))
        assertFalse(maskKey("sk-secret-wxyz").contains("secret"))
    }
}