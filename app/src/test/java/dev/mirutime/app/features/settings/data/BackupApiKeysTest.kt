package dev.mirutime.app.features.settings.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupApiKeysTest {

    @Test
    fun `withoutApiKeys blanks every credential and profile key`() {
        val settings = PersistedSettings(
            googlePaKeys = "g",
            geminiKeys = "gem",
            openAiKeys = "oa",
            openAiCompatibleKeys = "oc",
            anthropicKeys = "an",
            deeplKeys = "dl",
            yandexCloudKeys = "yc",
            compatibleProfiles = listOf(
                CompatibleProfile(
                    id = "p1",
                    baseUrl = "https://x.example/v1",
                    model = "m",
                    keys = "secret",
                ),
            ),
        )

        val safe = settings.withoutApiKeys()

        assertTrue(
            listOf(
                safe.googlePaKeys,
                safe.geminiKeys,
                safe.openAiKeys,
                safe.openAiCompatibleKeys,
                safe.anthropicKeys,
                safe.deeplKeys,
                safe.yandexCloudKeys,
            ).all { it.isEmpty() },
        )
        assertTrue(safe.compatibleProfiles.all { it.keys.isEmpty() })
        // Only credentials are dropped; the rest of the profile survives.
        assertEquals("https://x.example/v1", safe.compatibleProfiles.single().baseUrl)
    }
}
