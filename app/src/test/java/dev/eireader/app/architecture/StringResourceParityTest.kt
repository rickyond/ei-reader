package dev.eireader.app.architecture

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Every UI locale must carry the same resource keys as the default `values/`
 * folder. `MissingTranslation` is only a lint warning, so without this test a
 * new key silently ships as English to the nine translations. Format
 * placeholders are also compared per `<string>` and per `<plurals>` item.
 */
class StringResourceParityTest {

    private val root: File =
        generateSequence(File(requireNotNull(System.getProperty("user.dir")))) { it.parentFile }
            .firstOrNull { File(it, "settings.gradle.kts").isFile }
            ?: error("Cannot find repository root from ${System.getProperty("user.dir")}")

    private val modules = mapOf(
        "app" to listOf(
            "strings.xml",
            "strings_book_ux.xml",
            "strings_loading_a.xml",
            "strings_loading_b.xml",
        ),
        "feature-reader" to listOf("strings.xml"),
        "feature-tts" to listOf("strings.xml"),
        "ui-kit" to listOf("strings.xml"),
    )

    private val locales = listOf("ru", "es", "pt", "in", "vi", "fr", "de", "it", "tr", "ar")

    // CLDR plural categories per locale. A missing one silently falls back to
    // another form at runtime, and lint only warns about it.
    private val pluralQuantities = mapOf(
        "ar" to setOf("zero", "one", "two", "few", "many", "other"),
        "ru" to setOf("one", "few", "many", "other"),
        "es" to setOf("one", "many", "other"),
        "pt" to setOf("one", "many", "other"),
        "it" to setOf("one", "many", "other"),
        "fr" to setOf("one", "many", "other"),
        "de" to setOf("one", "other"),
        "tr" to setOf("one", "other"),
        "in" to setOf("other"),
        "vi" to setOf("other"),
    )

    @Test
    fun `every locale has the same resource keys as the default`() {
        val problems = mutableListOf<String>()
        for ((module, files) in modules) {
            for (file in files) {
                val base = File(root, "$module/src/main/res/values/$file")
                assertTrue("Missing default resource file: $base", base.isFile)
                val expected = keys(base)
                for (locale in locales) {
                    val translated = File(root, "$module/src/main/res/values-$locale/$file")
                    if (!translated.isFile) {
                        problems += "$locale: missing $module/$file"
                        continue
                    }
                    val actual = keys(translated)
                    (expected - actual).forEach { problems += "$locale: $module/$file missing \"$it\"" }
                    (actual - expected).forEach { problems += "$locale: $module/$file extra \"$it\"" }
                    val required = pluralQuantities.getValue(locale)
                    for ((plural, have) in quantities(translated)) {
                        val missing = required - have
                        if (missing.isNotEmpty()) {
                            problems += "$locale: $module/$file $plural missing ${missing.sorted()}"
                        }
                    }
                }
            }
        }
        assertEquals(problems.joinToString("\n"), emptyList<String>(), problems.toList())
    }

    @Test
    fun `format placeholders match across locales`() {
        val problems = mutableListOf<String>()
        for ((module, files) in modules) {
            for (file in files) {
                val baseFile = File(root, "$module/src/main/res/values/$file")
                val base = stringBodies(baseFile)
                val basePlurals = pluralBodies(baseFile)
                for (locale in locales) {
                    val translated = File(root, "$module/src/main/res/values-$locale/$file")
                    if (!translated.isFile) continue
                    val bodies = stringBodies(translated)
                    for ((key, body) in base) {
                        val other = bodies[key] ?: continue
                        val expected = placeholders(body)
                        val actual = placeholders(other)
                        if (expected != actual) {
                            problems += "$locale: $module/$file \"$key\" placeholders " +
                                "${expected.joinToString()} != ${actual.joinToString()}"
                        }
                    }
                    val plurals = pluralBodies(translated)
                    for ((plural, byQuantity) in plurals) {
                        val baseByQuantity = basePlurals[plural] ?: continue
                        for ((quantity, body) in byQuantity) {
                            val reference = baseByQuantity[quantity] ?: baseByQuantity["other"]
                                ?: continue
                            val expected = placeholders(reference)
                            val actual = placeholders(body)
                            if (!placeholdersCompatible(locale, quantity, expected, actual)) {
                                problems += "$locale: $module/$file plural \"$plural\" ($quantity) " +
                                    "placeholders ${expected.joinToString()} != ${actual.joinToString()}"
                            }
                        }
                    }
                }
            }
        }
        assertEquals(problems.joinToString("\n"), emptyList<String>(), problems.toList())
    }

    @Test
    fun `placeholder comparison allows only arabic bare-number plural forms to drop digits`() {
        val counted = listOf("1:d")
        // Arabic zero/one/two forms often omit the counted number.
        assertTrue(placeholdersCompatible("ar", "zero", counted, emptyList()))
        assertTrue(placeholdersCompatible("ar", "one", counted, emptyList()))
        assertTrue(placeholdersCompatible("ar", "two", counted, emptyList()))
        assertTrue(placeholdersCompatible("ar", "few", counted, counted))
        // Other Arabic quantities and all other locales stay exact.
        assertFalse(placeholdersCompatible("ar", "few", counted, emptyList()))
        assertFalse(placeholdersCompatible("ar", "many", counted, emptyList()))
        assertFalse(placeholdersCompatible("ar", "other", counted, emptyList()))
        assertFalse(placeholdersCompatible("ru", "one", counted, emptyList()))
        assertFalse(placeholdersCompatible("de", "two", counted, emptyList()))
        // Non-numeric placeholders remain required and no extra args are allowed.
        assertTrue(placeholdersCompatible("ar", "one", listOf("1:s", "2:d"), listOf("1:s")))
        assertFalse(placeholdersCompatible("ar", "one", listOf("1:s", "2:d"), emptyList()))
        assertFalse(placeholdersCompatible("ar", "one", listOf("1:d"), listOf("1:d", "2:d")))
        assertFalse(placeholdersCompatible("ar", "one", listOf("1:s", "1:d"), listOf("1:s", "2:d")))
        // `%%` is an escape, not a numeric argument that Arabic may drop.
        assertFalse(placeholdersCompatible("ar", "one", listOf("%%"), emptyList()))
    }

    @Test
    fun `locale config lists every supported locale`() {
        val config = File(root, "app/src/main/res/xml/locales_config.xml")
        assertTrue("Missing locales_config.xml", config.isFile)
        val listed = Regex("""<locale\s+android:name="([^"]+)"""")
            .findAll(config.readText())
            .map { it.groupValues[1] }
            .toSet()
        assertEquals((setOf("en") + locales).toSet(), listed)
    }

    /** `<plurals name=…>` → the `<item quantity=…>` it declares. */
    private fun quantities(file: File): Map<String, Set<String>> =
        Regex("""<plurals\s+name="([^"]+)"[^>]*>(.*?)</plurals>""", RegexOption.DOT_MATCHES_ALL)
            .findAll(file.readText())
            .associate { block ->
                block.groupValues[1] to
                    Regex("""<item\s+quantity="([^"]+)"""")
                        .findAll(block.groupValues[2])
                        .map { it.groupValues[1] }
                        .toSet()
            }

    /**
     * `<plurals name=…>` → quantity → `<item>` body, skipping
     * `translatable="false"` and `formatted="false"`.
     */
    private fun pluralBodies(file: File): Map<String, Map<String, String>> =
        Regex("""<plurals\s+name="([^"]+)"([^>]*)>(.*?)</plurals>""", RegexOption.DOT_MATCHES_ALL)
            .findAll(file.readText())
            .filterNot { skipsFormatCheck(it.groupValues[2]) }
            .associate { block ->
                block.groupValues[1] to
                    Regex("""<item\s+quantity="([^"]+)"([^>]*)>(.*?)</item>""", RegexOption.DOT_MATCHES_ALL)
                        .findAll(block.groupValues[3])
                        .filterNot { skipsFormatCheck(it.groupValues[2]) }
                        .associate { it.groupValues[1] to it.groupValues[3] }
            }

    /**
     * `<string name=…>` body per key, skipping `translatable="false"` and
     * `formatted="false"` (e.g. `st_scale_desc` holds literal percent signs,
     * not format arguments).
     */
    private fun stringBodies(file: File): Map<String, String> =
        Regex("""<string\s+name="([^"]+)"([^>]*)>(.*?)</string>""", RegexOption.DOT_MATCHES_ALL)
            .findAll(file.readText())
            .filterNot { skipsFormatCheck(it.groupValues[2]) }
            .associate { it.groupValues[1] to it.groupValues[3] }

    private fun skipsFormatCheck(attributes: String): Boolean =
        attributes.contains("translatable=\"false\"") ||
            attributes.contains("formatted=\"false\"")

    // Arabic plural forms zero/one/two often omit the counted number
    // grammatically, so those three quantities may drop numeric format args
    // (`%n$d`). Every non-numeric placeholder must still match and no extra
    // token is allowed. Other Arabic quantities and other locales stay exact.
    private val arabicBareNumberQuantities = setOf("zero", "one", "two")

    private fun placeholdersCompatible(
        locale: String,
        quantity: String,
        expected: List<String>,
        actual: List<String>,
    ): Boolean {
        if (expected == actual) return true
        if (locale != "ar" || quantity !in arabicBareNumberQuantities) return false
        val expectedNonNumeric = expected.filterNot { it.endsWith(":d") }
        val actualNonNumeric = actual.filterNot { it.endsWith(":d") }
        if (expectedNonNumeric != actualNonNumeric) return false
        val allowedNumeric = expected.filter { it.endsWith(":d") }.toMutableList()
        return actual.filter { it.endsWith(":d") }.all { allowedNumeric.remove(it) }
    }

    /**
     * Format token multiset: positional index plus conversion type (`%1$s` and
     * `%s` stay distinct). `%%` is kept as a token so a missing escape is caught.
     */
    private fun placeholders(body: String): List<String> =
        Regex("%(?:([0-9]+)\\$)?[-#+ 0,(<]*[0-9]*(?:\\.[0-9]+)?([a-zA-Z%])")
            .findAll(body)
            .map { match ->
                if (match.groupValues[2] == "%") {
                    "%%"
                } else {
                    "${match.groupValues[1]}:${match.groupValues[2]}"
                }
            }
            .sorted()
            .toList()

    /** `<string name=…>` and `<plurals name=…>`, skipping translatable="false". */
    private fun keys(file: File): Set<String> =
        Regex("""<(string|plurals)\s+name="([^"]+)"([^>]*)>""")
            .findAll(file.readText())
            .filterNot { it.groupValues[3].contains("translatable=\"false\"") }
            .map { it.groupValues[2] }
            .toSet()
}
