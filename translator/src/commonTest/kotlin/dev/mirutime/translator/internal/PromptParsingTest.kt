package dev.mirutime.translator.internal

import dev.mirutime.translator.ProviderId
import dev.mirutime.translator.TranslationUnit
import kotlin.test.Test
import kotlin.test.assertEquals

class PromptParsingTest {
    private val units = listOf(
        TranslationUnit("a", "Hello world"),
        TranslationUnit("b", "Goodbye"),
    )
    private val expected = mapOf("a" to "Halo dunia", "b" to "Selamat tinggal")

    @Test
    fun parsesJsonWrappedInMarkdownFence() {
        val raw = """
            ```json
            {"translations":[{"id":"a","text":"Halo dunia"},{"id":"b","text":"Selamat tinggal"}]}
            ```
        """.trimIndent()

        assertEquals(expected, parseTranslations(raw, units, ProviderId.OPENAI_COMPATIBLE))
    }

    @Test
    fun parsesJsonSurroundedByProse() {
        val raw = """Here are the translations:
            {"translations":[{"id":"a","text":"Halo dunia"},{"id":"b","text":"Selamat tinggal"}]}
            Hope this helps."""

        assertEquals(expected, parseTranslations(raw, units, ProviderId.OPENAI_COMPATIBLE))
    }

    @Test
    fun keepsBareJsonArrayWorking() {
        val raw = """[{"id":"a","text":"Halo dunia"},{"id":"b","text":"Selamat tinggal"}]"""

        assertEquals(expected, parseTranslations(raw, units, ProviderId.OPENAI_COMPATIBLE))
    }

    @Test
    fun parsesFencedJsonArray() {
        val raw = """
            ```json
            [{"id":"a","text":"Halo dunia"},{"id":"b","text":"Selamat tinggal"}]
            ```
        """.trimIndent()

        assertEquals(expected, parseTranslations(raw, units, ProviderId.OPENAI_COMPATIBLE))
    }

    @Test
    fun proseWrappedSingleItemArraySkipsTheLoneObject() {
        val raw = """Here it is:
            [{"id":"a","text":"Halo dunia"}]
            Done."""

        val parsed = parseTranslations(
            raw = raw.trimIndent(),
            units = listOf(TranslationUnit("a", "Hello world")),
            provider = ProviderId.OPENAI_COMPATIBLE,
        )

        assertEquals(mapOf("a" to "Halo dunia"), parsed)
    }

    @Test
    fun parsesJsonFollowedByProseWithBraces() {
        val raw = """{"translations":[{"id":"a","text":"Halo dunia"},{"id":"b","text":"Selamat tinggal"}]}
            Note: keep {curly} braces out of the JSON."""

        assertEquals(expected, parseTranslations(raw, units, ProviderId.OPENAI_COMPATIBLE))
    }

    @Test
    fun fallsBackToNumberedLinesWhenJsonIsBroken() {
        val raw = """1. Halo dunia
            2. Selamat tinggal"""

        assertEquals(expected, parseTranslations(raw.trimIndent(), units, ProviderId.OPENAI_COMPATIBLE))
    }
}
