package dev.mirutime.translator.internal

import dev.mirutime.translator.LanguageCode
import dev.mirutime.translator.PromptSpec
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PromptingTest {
    @Test
    fun indonesianPolicyAppliesToDefaultAndCustomPromptsExactlyOnce() {
        val policyMarker = "INDONESIAN NOVEL TRANSLATION POLICY"
        val defaultRendered = renderPrompt(
            prompt = null,
            source = LanguageCode.parse("en"),
            target = LanguageCode.parse("id-ID"),
        )
        val customRendered = renderPrompt(
            prompt = PromptSpec("Use concise prose."),
            source = LanguageCode.parse("zh"),
            target = LanguageCode.parse("id"),
        )

        assertContains(defaultRendered, "Heavenly Golden Thunder Body")
        assertContains(customRendered, "Use concise prose.")
        assertContains(customRendered, "established English form or transliteration")
        assertContains(customRendered, "translate every sentence")
        assertContains(customRendered, "murim, wuxia, xianxia")
        assertContains(customRendered, "Foundation Establishment")
        assertEquals(1, defaultRendered.windowed(policyMarker.length).count { it == policyMarker })
        assertEquals(1, customRendered.windowed(policyMarker.length).count { it == policyMarker })
        assertFalse(
            renderPrompt(
                prompt = PromptSpec("Translate normally."),
                source = LanguageCode.parse("id"),
                target = LanguageCode.parse("en"),
            ).contains(policyMarker),
        )
    }

    @Test
    fun entityPreservationPolicyAppliesToEveryTargetLanguage() {
        val marker = "NAMES AND TERMS"
        val rendered = renderPrompt(
            prompt = PromptSpec("Translate normally."),
            source = LanguageCode.parse("ja"),
            target = LanguageCode.parse("en"),
        )

        assertContains(rendered, marker)
        assertContains(rendered, "Sword Saint")
        assertContains(rendered, "Latin binomials")
        assertContains(rendered, "SI units")
        assertContains(rendered, "add no translator notes")
        assertContains(rendered, "capitalization alone never makes a word a name")
        assertContains(rendered, "Do not invent or expand a name")
        // The policy sits after the user's prompt, so a custom instruction keeps priority.
        assertTrue(rendered.startsWith("Translate normally."))
        // And it is appended once, not duplicated by renderPrompt.
        assertEquals(1, rendered.windowed(marker.length).count { it == marker })
    }

    @Test
    fun appendedPolicyStaysSmallEnoughForCheapModels() {
        val indonesian = renderPrompt(
            prompt = null,
            source = LanguageCode.parse("en"),
            target = LanguageCode.parse("id"),
        )

        assertTrue(
            indonesian.length < 2800,
            "appended Indonesian prompt is too long: ${indonesian.length}",
        )
    }
}
