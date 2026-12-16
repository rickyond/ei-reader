package dev.mirutime.app.features.translation.data

import dev.mirutime.app.features.settings.data.AppSettings
import dev.mirutime.app.features.settings.data.CompatibleProfile
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.time.Duration.Companion.seconds

class ChapterBudgetTest {
    private val profiles = AppSettings.compatibleProfiles
    private val activeId = AppSettings.compatibleProfileId
    private val globalTimeout = AppSettings.timeoutSeconds

    @After
    fun restoreSettings() {
        AppSettings.compatibleProfiles = profiles
        AppSettings.compatibleProfileId = activeId
        AppSettings.timeoutSeconds = globalTimeout
    }

    @Test
    fun `chapter budget never undercuts a long request timeout`() {
        // One slow chunk retried a few times outlives a fixed 300 s cap, and the
        // chapter would die before the configured timeout could fire.
        assertEquals(300.seconds, chapterBudget(30))
        assertEquals(300.seconds, chapterBudget(150))
        assertEquals(1_200.seconds, chapterBudget(600))
    }

    @Test
    fun `the active profile timeout drives the budget, not the global one`() {
        // A 600 s endpoint used to be killed by the global 180 s budget long
        // before its own timeout or the bisection could run.
        AppSettings.timeoutSeconds = 180
        AppSettings.compatibleProfiles = listOf(
            CompatibleProfile(id = "p1", baseUrl = "https://slow", model = "m", timeoutSeconds = 600),
        )
        AppSettings.compatibleProfileId = "p1"

        assertEquals(600, effectiveRequestTimeoutSeconds())
        assertEquals(1_200.seconds, chapterBudget(effectiveRequestTimeoutSeconds()))

        // No per-profile value means the global setting still rules.
        AppSettings.compatibleProfiles = listOf(
            CompatibleProfile(id = "p1", baseUrl = "https://slow", model = "m"),
        )
        assertEquals(180, effectiveRequestTimeoutSeconds())
    }
}
