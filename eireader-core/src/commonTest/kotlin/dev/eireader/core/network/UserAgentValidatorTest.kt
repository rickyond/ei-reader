package dev.eireader.core.network

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class UserAgentValidatorTest {
    @Test
    fun `blank is valid because requests fall back to the default`() {
        assertTrue(isValidScraperUserAgent(""))
        assertTrue(isValidScraperUserAgent("   "))
    }

    @Test
    fun `printable ascii is valid`() {
        assertTrue(isValidScraperUserAgent("Mozilla/5.0 (Linux; Android 10; K) EiReader/1.0"))
        assertTrue(isValidScraperUserAgent("AppUA/9.0 ~!@#\$%^&*()_+"))
    }

    @Test
    fun `newline, tab and non ascii are invalid`() {
        assertFalse(isValidScraperUserAgent("AppUA/1.0\r\nX-Injected: 1"))
        assertFalse(isValidScraperUserAgent("AppUA/1.0\n"))
        assertFalse(isValidScraperUserAgent("AppUA/1.0\t"))
        assertFalse(isValidScraperUserAgent("Aplikasi/1.0 – Ei"))
    }

    @Test
    fun `registry ignores an invalid app user agent`() {
        PluginUserAgentRegistry.clear()
        PluginUserAgentRegistry.setAppUserAgentProvider { "Bad\nUA" }
        try {
            assertEquals(UserAgentPresets.DEFAULT, PluginUserAgentRegistry.resolve(null, null))
        } finally {
            PluginUserAgentRegistry.clear()
        }
    }
}
