package dev.eireader.app.features.settings.ui

import java.util.Locale
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsSearchTest {
    private val en = Locale.ENGLISH

    @Test
    fun `empty query matches and whitespace is normalized`() {
        assertTrue(settingsSearchMatches("", en, "Appearance", "Language, scale and theme"))
        assertTrue(settingsSearchMatches("   ", en, "Provider API keys"))
        assertTrue(settingsSearchMatches("api  key", en, "Provider API keys"))
        assertTrue(settingsSearchMatches("api\tkey", en, "Provider API keys"))
    }

    @Test
    fun `every word must appear`() {
        assertTrue(settingsSearchMatches("theme scale", en, "Appearance", "Language, scale and theme"))
        assertFalse(settingsSearchMatches("theme wifi", en, "Appearance", "Language, scale and theme"))
        assertFalse(settingsSearchMatches("font", en, "Appearance", "Language, scale and theme"))
    }
}
