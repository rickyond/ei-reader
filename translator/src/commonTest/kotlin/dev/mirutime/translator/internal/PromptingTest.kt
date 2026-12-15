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

    private fun promptWithGlossary(vararg entries: Pair<String, String>): String =
        "Translate normally.\n\n$BOOK_GLOSSARY_MARKER\n" +
            "GLOSSARY (mandatory; match source terms case-insensitively and preserve each " +
            "target spelling exactly):\n" +
            entries.joinToString("\n") { (source, target) -> "\"$source\" → \"$target\"" }

    @Test
    fun glossaryKeepsOnlyTermsPresentInTheChunk() {
        val prompt = promptWithGlossary(
            "Sword Saint" to "Sword Saint",
            "Golden Core" to "Golden Core",
            "Heavenly Thunder Body" to "Heavenly Thunder Body",
        )

        val narrowed = narrowGlossary(
            prompt = prompt,
            group = listOf(
                dev.mirutime.translator.TranslationUnit(
                    id = "1",
                    text = "The sword saint climbed toward the golden core.",
                ),
            ),
        )

        assertContains(narrowed, "\"Sword Saint\" → \"Sword Saint\"")
        assertContains(narrowed, "\"Golden Core\" → \"Golden Core\"")
        assertFalse(narrowed.contains("Heavenly Thunder Body"))
        assertTrue(narrowed.startsWith("Translate normally."))
    }

    @Test
    fun glossarySectionIsDroppedWhenNoTermOccurs() {
        val prompt = promptWithGlossary("Sword Saint" to "Sword Saint")

        val narrowed = narrowGlossary(
            prompt = prompt,
            group = listOf(dev.mirutime.translator.TranslationUnit("1", "A quiet morning.")),
        )

        assertEquals("Translate normally.", narrowed)
        assertFalse(narrowed.contains(BOOK_GLOSSARY_MARKER))
    }

    @Test
    fun promptWithoutGlossaryIsUntouched() {
        val prompt = renderPrompt(
            prompt = PromptSpec("Translate normally."),
            source = LanguageCode.parse("en"),
            target = LanguageCode.parse("id"),
        )

        val group = listOf(dev.mirutime.translator.TranslationUnit("1", "Hello"))

        assertEquals(prompt, narrowGlossary(prompt, group))
    }
}
