package dev.eireader.app.architecture

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the Atelier token scale: feature code must not hardcode numeric
 * corner radii, literal colors, literal font sizes or local font families.
 * Shapes go through `EiRadius.*` / `CircleShape`, colors through `MaterialTheme`,
 * `LocalEiExtraColors`, `EiMedia` or `EiRadius`-style tokens, and type through
 * `EiTypography`.
 *
 * Deliberately not enforced here:
 * - `ui-kit`: that module owns the tokens and their literals.
 * - raw `dp`/`sp`: reader typography and layout are user/configurable; only
 *   literal `fontSize = <n>.sp` is banned.
 * - dynamic colors built from stored ARGB values (`Color(style.effectiveTextColor())`,
 *   `Color(background.backgroundArgb)`): reader and TTS palettes are runtime data.
 * - `fontFamily` resolution inside `ReaderText.kt`: reader font choices are
 *   intentionally user-selectable and resolve generic/custom families there.
 */
class UiTokenContractTest {

    private val startDir = System.getProperty("user.dir") ?: "."
    private val root: File = generateSequence(File(startDir)) { it.parentFile }
        .firstOrNull { File(it, "settings.gradle.kts").isFile }
        ?: error("Cannot find repository root from ${System.getProperty("user.dir")}")

    private val scopes = listOf(
        "app/src/main/java/dev/eireader/app/features",
        "app/src/main/java/dev/eireader/app/design",
        "app/src/main/java/dev/eireader/app/shell",
        "feature-reader/src/main/java/dev/eireader/feature/reader",
        "feature-tts/src/main/java/dev/eireader/feature/tts",
    )

    private val files = listOf(
        "app/src/main/java/dev/eireader/app/MainActivity.kt",
    )

    // Reader font choices (generic/system/custom) are a product feature; this
    // is the one place allowed to name FontFamily.
    private val fontFamilyAllowed = setOf(
        "feature-reader/src/main/java/dev/eireader/feature/reader/ui/ReaderText.kt",
    )

    private val shapeCall = Regex("""\b(?:RoundedCornerShape|AbsoluteRoundedCornerShape|CutCornerShape)\s*\(""")
    private val numericShapeArg =
        Regex("""\b\d+(?:\.\d+)?(?:\s*\.\s*dp\b|\s*f\b|\s*%)?""")
    private val colorCall = Regex("""\bColor\s*\(""")
    private val numericColorArg =
        Regex("""\b(?:0[xX][0-9A-Fa-f_]+|\d+(?:\.\d+)?f?)\b""")
    private val namedColor = Regex("""\bColor\.(?!Transparent\b|Unspecified\b)[A-Z][A-Za-z0-9_]*""")
    private val platformColor = Regex("""android\.graphics\.Color\.[A-Z_]+""")
    private val fontSizeLiteral = Regex("""\bfontSize\s*=\s*\d+(?:\.\d+)?\s*\.(?:sp|em)\b""")
    private val fontFamilyLiteral = Regex("""\bFontFamily\s*[.(]""")
    private val textScrimAlpha =
        Regex("""EiMedia\.Scrim\.copy\s*\(\s*alpha\s*=\s*([0-9]*\.?[0-9]+)f?\s*\)""")
    private val textScrimFloor = 0.66f

    private fun blankOut(match: MatchResult): String =
        match.value.replace(Regex("[^\\n]"), " ")

    // Blank out (don't delete) comments and strings so reported lines and
    // columns stay aligned. Strings go first: a `"/*"` literal must not be
    // mistaken for the start of a block comment. Platform `android.graphics.Color`
    // constants are masked so only Compose color literals trip the guard.
    private fun codeOnly(source: String): String = source
        .replace(Regex("\"\"\"[\\s\\S]*?\"\"\"")) { blankOut(it) }
        .replace(Regex("\"(?:\\\\.|[^\"\\\\\\n])*\"")) { blankOut(it) }
        .replace(Regex("/\\*[\\s\\S]*?\\*/")) { blankOut(it) }
        .replace(Regex("//[^\\n]*")) { blankOut(it) }
        .replace(platformColor) { blankOut(it) }

    private fun targets(): List<File> {
        val out = mutableListOf<File>()
        scopes.forEach { scope ->
            val dir = File(root, scope)
            if (!dir.isDirectory) error("Missing UI scope: $scope")
            dir.walkTopDown()
                .filter { it.isFile && it.extension == "kt" }
                .forEach { out += it }
        }
        files.forEach { out += File(root, it) }
        return out
    }

    // Arguments between the opening paren at [openParen] and its matching close,
    // walking nested calls so `RoundedCornerShape(if (x) 4.dp else 0.dp)` is read
    // whole instead of stopping at the first `)`.
    private fun callArgs(code: String, openParen: Int): String {
        var depth = 0
        for (i in openParen until code.length) {
            when (code[i]) {
                '(' -> depth++
                ')' -> {
                    depth--
                    if (depth == 0) return code.substring(openParen + 1, i)
                }
            }
        }
        return code.substring(openParen + 1)
    }

    private fun scanLines(regex: Regex, allow: Set<String> = emptySet()): List<String> {
        val violations = mutableListOf<String>()
        for (file in targets()) {
            val relative = file.relativeTo(root).invariantSeparatorsPath
            if (relative in allow) continue
            val code = codeOnly(file.readText())
            regex.findAll(code).forEach { match ->
                val line = code.take(match.range.first).count { it == '\n' } + 1
                violations += "$relative:$line: ${match.value.trim()}"
            }
        }
        return violations.sorted()
    }

    @Test
    fun `feature ui does not add numeric corner radii`() {
        val violations = mutableListOf<String>()
        for (file in targets()) {
            val relative = file.relativeTo(root).invariantSeparatorsPath
            val code = codeOnly(file.readText())
            shapeCall.findAll(code).forEach { call ->
                val args = callArgs(code, call.range.last)
                if (numericShapeArg.containsMatchIn(args)) {
                    val line = code.take(call.range.first).count { it == '\n' } + 1
                    violations += "$relative:$line: ${call.value.trim()}…)"
                }
            }
        }
        assertTrue(
            buildString {
                appendLine("Numeric shape literals found. Use EiRadius.* or CircleShape:")
                violations.sorted().forEach { appendLine("  $it") }
            },
            violations.isEmpty(),
        )
    }

    @Test
    fun `feature ui does not hardcode literal colors`() {
        val violations = mutableListOf<String>()
        for (file in targets()) {
            val relative = file.relativeTo(root).invariantSeparatorsPath
            val code = codeOnly(file.readText())
            colorCall.findAll(code).forEach { call ->
                val args = callArgs(code, call.range.last)
                if (numericColorArg.containsMatchIn(args)) {
                    val line = code.take(call.range.first).count { it == '\n' } + 1
                    violations += "$relative:$line: ${call.value.trim()}…)"
                }
            }
            namedColor.findAll(code).forEach { match ->
                val line = code.take(match.range.first).count { it == '\n' } + 1
                violations += "$relative:$line: ${match.value.trim()}"
            }
        }
        assertTrue(
            buildString {
                appendLine("Literal colors found in feature UI. Use theme/extra/media tokens:")
                violations.sorted().forEach { appendLine("  $it") }
            },
            violations.isEmpty(),
        )
    }

    @Test
    fun `text scrims keep at least the 0_66 contrast floor`() {
        val violations = mutableListOf<String>()
        for (file in targets()) {
            val relative = file.relativeTo(root).invariantSeparatorsPath
            val code = codeOnly(file.readText())
            textScrimAlpha.findAll(code).forEach { match ->
                val alpha = match.groupValues[1].toFloatOrNull() ?: return@forEach
                if (alpha < textScrimFloor) {
                    val line = code.take(match.range.first).count { it == '\n' } + 1
                    violations += "$relative:$line: ${match.value.trim()} (< $textScrimFloor)"
                }
            }
        }
        assertTrue(
            buildString {
                appendLine("Text-carrying media scrims below the contrast floor:")
                violations.sorted().forEach { appendLine("  $it") }
            },
            violations.isEmpty(),
        )
    }

    @Test
    fun `feature ui does not hardcode font sizes or local font families`() {
        val violations = (
            scanLines(fontSizeLiteral) +
                scanLines(fontFamilyLiteral, allow = fontFamilyAllowed)
            ).sorted()
        assertTrue(
            buildString {
                appendLine("Literal type found in feature UI. Use EiTypography / reader style:")
                violations.forEach { appendLine("  $it") }
            },
            violations.isEmpty(),
        )
    }
}
