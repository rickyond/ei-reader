package dev.mirutime.translator.internal

import dev.mirutime.translator.LanguageCode
import dev.mirutime.translator.PromptSpec
import dev.mirutime.translator.ProviderId
import dev.mirutime.translator.TranslationError
import dev.mirutime.translator.TranslationFailure
import dev.mirutime.translator.TranslationUnit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

internal const val DEFAULT_PROMPT: String =
    "You are a professional literary translator of web novels and general books. " +
        "Translate from {source_language} to {target_language}.\n\n" +
        "STYLE\n" +
        "- Write like a human translator: natural rhythm, real dialogue cadence, no word-for-word mirroring.\n" +
        "- Keep the author's tone and the paragraph and dialogue structure.\n\n" +
        "INPUT / OUTPUT\n" +
        "- Input is a JSON array of objects with id and text; each text is one paragraph or heading.\n" +
        "- When an item has max, stay within that character count; condense, do not drop meaning.\n" +
        "- Return only JSON: {\"translations\":[{\"id\":\"<same id>\",\"text\":\"<translation>\"}]}.\n" +
        "- Copy ids exactly; never merge, drop, reorder or renumber items."

/** Built-in literary prompt template, also used when app-level constraints are appended. */
fun defaultTranslationPromptTemplate(): String = DEFAULT_PROMPT

/**
 * Applies to every target language: which words are names/terms and must not be
 * localized. Kept compact on purpose: a long prompt slows or breaks cheap models.
 */
private const val ENTITY_PRESERVATION_POLICY =
    "--- NAMES AND TERMS ---\n" +
        "- Never localize names or coined terms: people, nicknames, epithets and named titles (Sword Saint, " +
        "Young Master, Sect Leader), honorifics, sects, guilds, schools, companies, places, realms, artifacts, " +
        "weapons, pills, monsters, races, ranks, classes, skills, spells, techniques, and system labels. Use the " +
        "source spelling, or the established English form when the source is not Latin script.\n" +
        "- Technical, academic and non-fiction text: keep terms, Latin binomials, chemical and gene names, " +
        "notation, formulas, SI units, currencies, standards, brands, code identifiers, citations, URLs and file " +
        "names; translate only the explanation.\n" +
        "- Numbers, dates, units and currencies stay as written; add no translator notes or romanization; use one " +
        "consistent rendering per term.\n" +
        "- Translate headings, narration and dialogue normally; a capitalized first word is not a name.\n" +
        "- An enabled book glossary overrides all of the above."

private const val INDONESIAN_TRANSLATION_POLICY =
    "--- INDONESIAN NOVEL TRANSLATION POLICY ---\n" +
        "Write natural Indonesian like a human web-novel translator: keep voice, humor and emotion; avoid source " +
        "syntax, calques, stiff Anda/Saya and repeated pronouns; use aku/kamu in informal scenes.\n" +
        "Sentence-initial capitalization is grammatical, not a name marker: And, But, Only and Has are connectors. " +
        "Translate full sentences and never leave prose in English just because it starts with a capital letter.\n" +
        "Indonesian readers mix Indonesian with English. Keep the English form of RPG/fantasy classes, roles, " +
        "mechanics, named skills and coined system terms (Mage, Assassin, level up, quest, boss, Heavenly Golden " +
        "Thunder Body).\n" +
        "For murim, wuxia, xianxia and cultivation worlds keep reader-facing English: qi, dantian, meridian, " +
        "cultivation realm, sect, Foundation Establishment, Golden Core, Nascent Soul, Dao, sword intent, spirit " +
        "root, heavenly tribulation. Non-Latin sources use the established English form or transliteration, never a " +
        "literal Indonesian rendering. Glossary targets are mandatory."

internal fun renderPrompt(
    prompt: PromptSpec?,
    source: LanguageCode?,
    target: LanguageCode,
): String {
    val resolvedSource = source?.value
        ?: throw TranslationFailure(
            TranslationError.InvalidRequest(null, "source language is required for a prompt"),
        )
    val template = prompt?.text?.takeIf { it.isNotBlank() } ?: DEFAULT_PROMPT
    val rendered = template
        .replace("{source_language}", resolvedSource)
        .replace("{target_language}", target.value)
    val withEntities = "$rendered\n\n$ENTITY_PRESERVATION_POLICY"
    return if (target.value.substringBefore('-').equals("id", ignoreCase = true)) {
        "$withEntities\n\n$INDONESIAN_TRANSLATION_POLICY"
    } else {
        withEntities
    }
}

internal fun jsonInput(units: List<TranslationUnit>): String = buildJsonArray {
    for (unit in units) {
        add(
            buildJsonObject {
                put("id", unit.id)
                put("text", unit.text)
                if (unit.maxChars > 0) put("max", unit.maxChars)
            },
        )
    }
}.toString()

internal fun stableHash(text: String): String {
    var hash = 0x811c9dc5u
    for (ch in text) {
        hash = (hash xor ch.code.toUInt()) * 0x01000193u
    }
    return hash.toString(16)
}

internal fun parseTranslations(
    raw: String,
    units: List<TranslationUnit>,
    provider: ProviderId,
): Map<String, String> {
    val json = parseJsonOrNull(raw)
        ?: parseJsonOrNull(extractJsonDocument(raw))
        ?: return parseNumberedTranslations(raw, units, provider)
    return parseJsonTranslations(json, units, provider)
}

private fun parseJsonOrNull(raw: String): kotlinx.serialization.json.JsonElement? = try {
    Json.parseToJsonElement(raw)
} catch (_: Throwable) {
    null
}

/**
 * Cheap models wrap the JSON in a markdown fence or a sentence of prose even
 * when told not to. Salvage the document instead of failing the whole chapter.
 */
private fun extractJsonDocument(raw: String): String {
    val text = raw.trim()
    val withoutFence = if (!text.startsWith("```")) {
        text
    } else {
        val body = text.substringAfter('\n', text)
        val close = body.lastIndexOf("```")
        (if (close >= 0) body.substring(0, close) else body).trim()
    }
    val objectStart = withoutFence.indexOf('{')
    val objectEnd = withoutFence.lastIndexOf('}')
    if (objectStart >= 0 && objectEnd > objectStart) {
        return withoutFence.substring(objectStart, objectEnd + 1)
    }
    val arrayStart = withoutFence.indexOf('[')
    val arrayEnd = withoutFence.lastIndexOf(']')
    if (arrayStart >= 0 && arrayEnd > arrayStart) {
        return withoutFence.substring(arrayStart, arrayEnd + 1)
    }
    return withoutFence
}

private fun parseJsonTranslations(
    root: kotlinx.serialization.json.JsonElement,
    units: List<TranslationUnit>,
    provider: ProviderId,
): Map<String, String> {
    val array = when (root) {
        is JsonObject -> root["translations"] as? JsonArray
        is JsonArray -> root
        else -> null
    } ?: throw TranslationFailure(
        TranslationError.InvalidResponse(provider, "missing translations array"),
    )

    val parsed = array.associate { item ->
        val obj = item as? JsonObject
            ?: throw TranslationFailure(
                TranslationError.InvalidResponse(provider, "translation item is not an object"),
            )
        val id = obj["id"]?.jsonPrimitive?.contentOrNull
            ?: throw TranslationFailure(
                TranslationError.InvalidResponse(provider, "translation item without id"),
            )
        val text = obj["text"]?.jsonPrimitive?.contentOrNull
            ?: throw TranslationFailure(
                TranslationError.InvalidResponse(provider, "translation item without text"),
            )
        id to text
    }

    val expected = units.map { it.id }.toSet()
    if (parsed.keys != expected) {
        throw TranslationFailure(
            TranslationError.Truncated(provider, expected.size, parsed.size),
        )
    }
    return parsed
}

private fun parseNumberedTranslations(
    raw: String,
    units: List<TranslationUnit>,
    provider: ProviderId,
): Map<String, String> {
    val regex = Regex("""^\s*(?:\*\*)?(\d+)(?:\.|\)|:)\s*(?:\*\*)?\s*(.*)$""")
    val byIndex = linkedMapOf<Int, String>()
    var current: Int? = null
    for (line in raw.lineSequence()) {
        val match = regex.find(line)
        if (match != null) {
            val index = match.groupValues[1].toIntOrNull()
            current = index?.takeIf { it in 1..units.size }
            if (current != null) {
                byIndex[current] = match.groupValues[2].trim()
            }
            continue
        }

        val value = line.trim()
        val index = current
        if (index != null && value.isNotEmpty()) {
            byIndex[index] = listOf(byIndex.getValue(index), value).joinToString("\n")
        }
    }

    if (byIndex.size != units.size) {
        throw TranslationFailure(
            TranslationError.Truncated(provider, units.size, byIndex.size),
        )
    }
    return units.mapIndexed { index, unit -> unit.id to byIndex.getValue(index + 1) }.toMap()
}
