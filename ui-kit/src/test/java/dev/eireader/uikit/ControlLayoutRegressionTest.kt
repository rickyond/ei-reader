package dev.eireader.uikit

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// Source wiring checks complement JVM geometry tests; neither is device evidence.
class ControlLayoutRegressionTest {
    private fun source(name: String): String = sequenceOf(
        File("src/main/java/dev/eireader/uikit/$name.kt"),
        File("ui-kit/src/main/java/dev/eireader/uikit/$name.kt"),
    ).first { it.isFile }.readText()

    @Test
    fun `chip reserves a minimum target independently of its intrinsic face`() {
        val chip = source("FilterChips").substringAfter("fun EiFilterChip(")
            .substringBefore("fun EiChipFlow(")
        assertFalse("The old 40dp outer chip clips the minimum target", chip.contains(".height(40.dp)"))
        assertTrue(chip.contains("minimumInteractiveComponentSize()"))
        assertTrue(chip.contains("touchTarget: Dp = compactTouchTarget(EiSize.RowCompact)"))
        assertTrue(chip.contains("LocalMinimumInteractiveComponentSize provides touchTarget"))
        assertTrue(chip.contains("heightIn(min = EiSize.RowCompact)"))
    }

    @Test
    fun `a long section summary cannot collapse its header title`() {
        // A preset's text filter can be hundreds of characters; measured
        // unweighted it took the whole row and left the title at zero width,
        // rendering it one character per line.
        val sheet = source("AppBottomSheet").substringAfter("private fun CollapsibleSheetSection(")
            .substringBefore("private fun Modifier.sheetScrollIndicator(")
        assertTrue(sheet.contains("contentAlignment = Alignment.CenterEnd"))
        assertTrue(sheet.contains(".weight(1f)"))
        assertTrue(source("EiPickerRows").contains("overflow = TextOverflow.Ellipsis"))
    }

    @Test
    fun `sheet budgets the native handle and owns navigation insets inside the cap`() {
        val sheet = source("AppBottomSheet")
        assertFalse("A screen-height cap on only the inner column is not a whole-sheet cap", sheet.contains("LocalConfiguration.current.screenHeightDp"))
        assertTrue(sheet.contains("BoxWithConstraints"))
        assertTrue(sheet.contains("sheetContentMaxHeight("))
        assertTrue(sheet.contains("EiSize.SheetHandleBox"))
        assertTrue(sheet.contains("onSizeChanged"))
        assertTrue(sheet.contains("contentWindowInsets = { WindowInsets(0) }"))
        assertTrue(sheet.contains("windowInsetsPadding(WindowInsets.navigationBars)"))
    }

    @Test
    fun `section header forwards compact to both plate and canvas rows`() {
        // Dropping the flag made compact photo headers render the 18sp display
        // title on a full plate, right above the continue card.
        val header = source("SectionHeader").substringAfter("fun SectionHeader(")
            .substringBefore("// === Section card ===")
        assertEquals(2, header.split("compact = compact").size - 1)
    }

    @Test
    fun `compact section header keeps a readable title`() {
        // labelSmall (11sp) made the dashboard continue header read as fine print.
        val header = source("SectionHeader").substringAfter("private fun HeaderRow(")
        assertTrue(header.contains("MaterialTheme.typography.titleSmall"))
        val titleStyle = header.substringAfter("text = title,").substringBefore("color =")
        assertFalse(titleStyle.contains("labelSmall"))
    }

    @Test
    fun `section header trailing action shares the half-width budget`() {
        // Unbounded trailing took the row at 200% font and left the title a few
        // characters wide, stacking it one character per line.
        val header = source("SectionHeader").substringAfter("private fun HeaderRow(")
        val capped = header.split("widthIn(max = maxActionWidth)").size - 1
        assertEquals("both the action label and trailing stay inside the budget", 2, capped)
    }

    @Test
    fun `settings page centers its bounded column without changing caller padding`() {
        val page = source("SettingsRows").substringAfter("fun SettingsPage(")
            .substringBefore("private fun RowTexts(")
        assertTrue(page.contains("Alignment.TopCenter"))
        assertTrue(page.contains("widthIn(max = EiSize.ContentMaxWidth)"))
        assertTrue(page.contains("contentPadding.calculateTopPadding() + EiSpace.Xs"))
        assertTrue(page.contains("contentPadding.calculateBottomPadding() + EiSize.Touch"))
    }

    @Test
    fun `section action truncates instead of squeezing the title`() {
        // The dense strip is deliberately single-line; the half-width budget
        // keeps a long action from collapsing the title at 200% font, and the
        // ellipsis keeps the truncation readable instead of mid-glyph.
        val header = source("SectionHeader").substringAfter("private fun HeaderRow(")
        val action = header.substringAfter("if (actionLabel != null && onAction != null)")
            .substringBefore("trailing?.let")
        assertTrue(action.contains("maxLines = 1"))
        assertTrue(action.contains("overflow = TextOverflow.Ellipsis"))
    }

    @Test
    fun `settings values can wrap instead of clipping at 200 percent`() {
        val rows = source("SettingsRows").substringAfter("fun SettingsValueRow(")
            .substringBefore("// Slider with")
        assertFalse(rows.contains("maxLines = 1"))
    }
}
