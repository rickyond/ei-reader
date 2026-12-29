package dev.eireader.translator.internal

import dev.eireader.translator.LanguageCode
import dev.eireader.translator.PromptSpec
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
        assertContains(customRendered, "conventional English equivalent or established transliteration")
        assertContains(customRendered, "Sentence-initial capitalization is grammatical")
        assertContains(customRendered, "murim, wuxia, xianxia, cultivation")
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
        val marker = "NAMES AND TERMS: DO NOT TRANSLATE"
        val rendered = renderPrompt(
            prompt = PromptSpec("Translate normally."),
            source = LanguageCode.parse("ja"),
            target = LanguageCode.parse("en"),
        )

        assertContains(rendered, marker)
        assertContains(rendered, "Sword Saint")
        assertContains(rendered, "Latin binomials")
        assertContains(rendered, "SI units")
        assertContains(rendered, "Never add translator notes")
        // The policy sits after the user's prompt, so a custom instruction keeps priority.
        assertTrue(rendered.startsWith("Translate normally."))
        // And it is appended once, not duplicated by renderPrompt.
        assertEquals(1, rendered.windowed(marker.length).count { it == marker })
    }

    @Test
    fun inlineFormattingPolicyIsAppendedAfterExistingPolicies() {
        val marker = "INLINE FORMATTING"
        val rendered = renderPrompt(
            prompt = PromptSpec("Translate normally."),
            source = LanguageCode.parse("en"),
            target = LanguageCode.parse("id-ID"),
        )

        assertContains(rendered, "<i>...</i>")
        assertContains(rendered, "<b>...</b>")
        assertContains(rendered, "do not translate, rename, remove, duplicate, or reorder tags")
        assertContains(rendered, "Tags must stay balanced")
        assertEquals(1, rendered.windowed(marker.length).count { it == marker })
        assertTrue(rendered.indexOf(marker) > rendered.indexOf("INDONESIAN NOVEL TRANSLATION POLICY"))
        assertTrue(rendered.indexOf("NAMES AND TERMS") < rendered.indexOf(marker))
        // Built-in template stays untouched so cache identity does not change.
        assertFalse(DEFAULT_PROMPT.contains(marker))
    }

    @Test
    fun gameTerminologyStaysEnglishForEveryTargetLanguage() {
        val rendered = renderPrompt(
            prompt = PromptSpec("Translate normally."),
            source = LanguageCode.parse("zh"),
            target = LanguageCode.parse("ru"),
        )

        assertContains(rendered, "Game and system terminology stays in English")
        assertContains(rendered, "VRMMORPG")
        assertContains(rendered, "never a localized equivalent")
        // A CJK term must land on the English fandom form, not the target language.
        assertContains(rendered, "技能 → Skill")
    }
}
