package dev.eireader.translator.internal

import dev.eireader.translator.LanguageCode
import dev.eireader.translator.PromptSpec
import dev.eireader.translator.ProviderId
import dev.eireader.translator.TranslationError
import dev.eireader.translator.TranslationFailure
import dev.eireader.translator.TranslationUnit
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
    "You are a professional literary translator of web novels and light fiction. " +
        "Translate from {source_language} to {target_language}.\n\n" +
        "STYLE\n" +
        "- Write like a human translator, not a machine: natural sentence rhythm, real dialogue cadence, " +
        "no word-for-word mirroring of source syntax.\n" +
        "- Keep the author's tone (casual, tense, comedic, formal) and keep paragraph breaks and dialogue marks.\n" +
        "TERMINOLOGY (explicit book glossary takes precedence)\n" +
        "- Apply enabled book-glossary mappings exactly when the source term occurs; a glossary target may " +
        "deliberately remain in English.\n" +
        "- Preserve character names, place names, organizations, and named techniques or skills unless a " +
        "glossary entry specifies another target.\n\n" +
        "INPUT / OUTPUT\n" +
        "- Input is a JSON array of objects with id and text. Each text is an independent paragraph or heading.\n" +
        "- When an item has max, the translation must not exceed that many characters; condense, do not drop meaning.\n" +
        "- Return only JSON: {\"translations\":[{\"id\":\"<same id>\",\"text\":\"<translation>\"}]}.\n" +
        "- Copy ids exactly. Do not merge, drop, renumber, or reorder items."

/** Built-in literary prompt template, also used when app-level constraints are appended. */
fun defaultTranslationPromptTemplate(): String = DEFAULT_PROMPT

/**
 * Applies to every target language: which words are names/terms and must not be
 * localized. Genre-agnostic so fiction, romance, thriller, and non-fiction keep
 * their proper nouns, technical terms, and units intact.
 */
private const val ENTITY_PRESERVATION_POLICY =
    "--- NAMES AND TERMS: DO NOT TRANSLATE ---\n" +
        "Proper nouns and established terminology stay recognizable to a reader who knows the original work.\n" +
        "- Keep unchanged: personal names, nicknames, epithets and named titles (Sword Saint, Young Master, " +
        "Sect Leader, Guild Master, Captain, Doctor, Detective), honorifics and kinship terms in their own cultural " +
        "form, sects, clans, guilds, schools, academies, companies, agencies, armies, religions, place names, " +
        "regions, realms, buildings, ships, artifacts, weapons, pills, elixirs, monsters, races, ranks, classes, " +
        "skills, spells, techniques, bloodlines, system/status-window labels, and coined universe vocabulary.\n" +
        "- An epithet or title is part of the name: keep \"Sword Saint\" as written, do not replace it with a " +
        "translated label. Generic descriptions (a saint, a young master) are ordinary words and are translated " +
        "normally.\n" +
        "- Game and system terminology stays in English for every target language: LitRPG and VRMMORPG " +
        "classes and roles, levels, ranks, stats and stat points, experience, skills, talents, achievements, " +
        "quests, dungeons, raids, bosses, mobs, loot, items, inventory, cooldowns, buffs, debuffs, status " +
        "windows, and system messages. Use the standard English fandom term (Level, Skill, Quest, Dungeon, " +
        "Guild, Stats, Status Window, Cooldown, Respawn, HP, MP, XP, NPC, PvP, PvE, VRMMORPG), never a " +
        "localized equivalent.\n" +
        "- If the source names such a term in another language, translate it to that English form first " +
        "(等级 → Level, 技能 → Skill, 副本 → Dungeon, 公会 → Guild, 任务 → Quest, 属性 → Stats), not to the " +
        "target language.\n" +
        "- Non-fiction, academic, and technical text: keep technical terms, Latin binomials, chemical, gene and " +
        "protein names, mathematical notation, formulas, symbols, SI units, currency and ticker codes, standard and " +
        "protocol names, brand and product names, software and code identifiers, author names, publication titles, " +
        "citations, URLs, and file names exactly; translate only the surrounding explanation.\n" +
        "- Keep numbers, dates, measurements, currencies, and calendars as in the source; do not convert them.\n" +
        "- Never add translator notes, explanations, or romanization in parentheses.\n" +
        "- Use one consistent rendering for a recurring term across the whole book.\n" +
        "- Chapter headings, narration, dialogue, and ordinary prose are translated normally, even when they begin " +
        "with a capitalized word; capitalization alone never makes a word a name.\n" +
        "- An explicit book glossary overrides these rules; its target spelling is mandatory."

private const val INDONESIAN_TRANSLATION_POLICY =
    "--- INDONESIAN NOVEL TRANSLATION POLICY ---\n" +
        "Translate prose into natural Indonesian as a human web-novel translator: preserve voice, meaning, humor, " +
        "emotion, paragraph breaks, and dialogue. Avoid source-language syntax, stiff Anda/Saya, calques, and " +
        "unnecessary pronoun repetition; use aku/kamu when the scene is informal.\n" +
        "Sentence-initial capitalization is grammatical, so do not treat a capitalized phrase as a name. Words " +
        "such as And, But, Only, Has, and Both are connectors, not part of a name; translate full sentences " +
        "normally and never leave a sentence in English because it starts with a capital letter.\n" +
        "Indonesian readers naturally mix Indonesian with English. Keep the established English form for game/RPG " +
        "and fantasy classes, roles, mechanics, named skills/spells/techniques, and coined system terms when " +
        "appropriate (for example Mage, Wizard, Assassin, Rogue, Knight, level up, quest, boss, and Heavenly Golden " +
        "Thunder Body).\n" +
        "For murim, wuxia, xianxia, cultivation, and similarly structured fantasy worlds, keep established world " +
        "terms in their reader-facing English form instead of translating them literally into Indonesian. Examples " +
        "include qi, dantian, meridian, cultivation realm, sect, Foundation Establishment, Golden Core, Nascent Soul, " +
        "Dao, sword intent, spirit root, and heavenly tribulation. For Chinese/Japanese/Korean or other non-English " +
        "sources, use the conventional English equivalent or established transliteration, not a literal Indonesian " +
        "rendering. Do not invent, expand, or localize a name. Enabled glossary mappings take precedence and their " +
        "target spelling is mandatory."

private const val INLINE_FORMATTING_POLICY =
    "--- INLINE FORMATTING ---\n" +
        "Text may contain inline tags <i>...</i> (italic) and <b>...</b> (bold).\n" +
        "- Keep every tag exactly as written: do not translate, rename, remove, duplicate, or reorder tags.\n" +
        "- Tags must stay balanced: close every opened tag in the translated text around the corresponding phrase.\n" +
        "- Do not add new tags, and plain text without tags must stay plain."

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
    val withLocale = if (target.value.substringBefore('-').equals("id", ignoreCase = true)) {
        "$withEntities\n\n$INDONESIAN_TRANSLATION_POLICY"
    } else {
        withEntities
    }
    return "$withLocale\n\n$INLINE_FORMATTING_POLICY"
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
    val json = try {
        Json.parseToJsonElement(raw)
    } catch (_: Throwable) {
        return parseNumberedTranslations(raw, units, provider)
    }
    return parseJsonTranslations(json, units, provider)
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
