package dev.eireader.app.architecture

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the shared Atelier control layer: feature UI goes through the Ei*
 * wrappers in ui-kit so shape, spacing, ink and pressed/disabled states stay
 * one language. Raw Material controls are only allowed inside ui-kit or in
 * explicitly listed non-Compose / domain files. Layout/text primitives
 * (`Text`, `Icon`, `Surface`, `Scaffold`, `MaterialTheme`) stay direct and
 * are themed through `EiTheme`.
 */
class MaterialControlContractTest {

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

    // Same simple names outside Compose: the native WebView challenge buttons
    // and the plugin filter domain enums/data classes.
    private val allowed = setOf(
        "app/src/main/java/dev/eireader/app/features/network/cf/CfChallengeActivity.kt",
        "app/src/main/java/dev/eireader/app/features/finder/domain/PluginFilters.kt",
        "app/src/main/java/dev/eireader/app/features/finder/domain/PluginFilterDraft.kt",
    )

    private val banned = listOf(
        "Button", "ElevatedButton", "FilledButton", "FilledTonalButton", "OutlinedButton", "TextButton",
        "IconButton", "FilledIconButton", "FilledTonalIconButton", "OutlinedIconButton", "IconToggleButton",
        "FloatingActionButton", "SmallFloatingActionButton", "LargeFloatingActionButton", "ExtendedFloatingActionButton",
        "FilterChip", "ElevatedFilterChip", "AssistChip", "ElevatedAssistChip", "SuggestionChip", "ElevatedSuggestionChip", "InputChip",
        "Checkbox", "TriStateCheckbox", "Switch", "RadioButton", "Slider", "RangeSlider",
        "CircularProgressIndicator", "LinearProgressIndicator",
        "DropdownMenu", "DropdownMenuItem", "ModalBottomSheet", "AlertDialog", "BasicAlertDialog",
        "NavigationBar", "NavigationBarItem", "NavigationRail", "NavigationRailItem", "Tab", "LeadingIconTab",
        "TabRow", "PrimaryTabRow", "SecondaryTabRow", "ScrollableTabRow", "PrimaryScrollableTabRow", "SecondaryScrollableTabRow",
        "Card", "ElevatedCard", "OutlinedCard", "Badge", "BadgedBox", "Snackbar", "SnackbarHost",
        "TooltipBox", "PlainTooltip", "RichTooltip", "ListItem", "SegmentedButton",
        "SingleChoiceSegmentedButtonRow", "MultiChoiceSegmentedButtonRow", "SearchBar", "DockedSearchBar",
        "TextField", "OutlinedTextField", "BasicTextField", "ExposedDropdownMenuBox",
    )
    private val call = Regex("""(?<![\w.$])(""" + banned.joinToString("|") + """)\s*\(""")
    private val qualifiedCall = Regex(
        """androidx\.compose\.material3\.(""" + banned.joinToString("|") + """)\s*\(""",
    )
    private val rawImport = Regex(
        """^import\s+androidx\.compose\.material3\.(""" + banned.joinToString("|") + """)\b""",
    )

    private fun blankOut(match: MatchResult): String =
        match.value.replace(Regex("[^\\n]"), " ")

    private fun codeOnly(source: String): String = source
        .replace(Regex("\"\"\"[\\s\\S]*?\"\"\"")) { blankOut(it) }
        .replace(Regex("\"(?:\\\\.|[^\"\\\\\\n])*\"")) { blankOut(it) }
        .replace(Regex("/\\*[\\s\\S]*?\\*/")) { blankOut(it) }
        .replace(Regex("//[^\\n]*")) { blankOut(it) }

    private fun scan(): List<String> {
        val violations = mutableListOf<String>()
        fun check(file: File) {
            val relative = file.relativeTo(root).invariantSeparatorsPath
            if (relative in allowed) return
            val source = file.readText()
            source.lineSequence().forEachIndexed { index, line ->
                rawImport.find(line.trim())?.let { match ->
                    violations += "$relative:${index + 1}: import ${match.groupValues[1]}"
                }
            }
            val code = codeOnly(source)
            call.findAll(code).forEach { match ->
                val line = code.take(match.range.first).count { it == '\n' } + 1
                violations += "$relative:$line: ${match.groupValues[1]}("
            }
            qualifiedCall.findAll(code).forEach { match ->
                val line = code.take(match.range.first).count { it == '\n' } + 1
                violations += "$relative:$line: androidx.compose.material3.${match.groupValues[1]}("
            }
        }
        scopes.forEach { scope ->
            val dir = File(root, scope)
            if (!dir.isDirectory) error("Missing UI scope: $scope")
            dir.walkTopDown()
                .filter { it.isFile && it.extension == "kt" }
                .forEach(::check)
        }
        files.forEach { check(File(root, it)) }
        return violations.sorted()
    }

    @Test
    fun `feature ui uses ei wrappers instead of raw material controls`() {
        val violations = scan()
        assertTrue(
            buildString {
                appendLine("Raw Material controls found in feature UI:")
                violations.forEach { appendLine("  $it") }
                appendLine("Use the matching Ei* wrapper from ui-kit.")
            },
            violations.isEmpty(),
        )
    }
}
