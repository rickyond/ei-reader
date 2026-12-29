package dev.eireader.app.features.book.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// Contract guard for the split book detail page: state branches stay in
// BookScreen, each visual block lives in its own BookDetail* file, and the
// accessibility/confirmation rules of the rework survive the move.
class BookScreenContractTest {

    private fun source(relative: String): String = sequenceOf(
        File(relative),
        File("app/$relative"),
        File("../$relative"),
    ).firstOrNull { it.isFile }?.readText()
        ?: error("source not found: $relative")

    private fun ui(name: String): String =
        source("src/main/java/dev/eireader/app/features/book/ui/$name")

    private val screen get() = ui("BookScreen.kt")
    private val header get() = ui("BookDetailHeader.kt")
    private val stats get() = ui("BookDetailStats.kt")
    private val actions get() = ui("BookDetailActions.kt")
    private val synopsis get() = ui("BookDetailSynopsis.kt")
    private val tools get() = ui("BookDetailTools.kt")
    private val chapterBrowser get() = ui("BookDetailChapters.kt")
    private val chapterRows get() = ui("BookChaptersSection.kt")

    // Balanced-paren extraction so formatting/argument changes do not break
    // the negative assertions on a specific call (e.g. the Stop buttons).
    private fun calls(source: String, name: String): List<String> {
        val result = mutableListOf<String>()
        var index = 0
        while (true) {
            val start = source.indexOf("$name(", index)
            if (start < 0) return result
            var depth = 0
            var end = start + name.length
            while (end < source.length) {
                when (source[end]) {
                    '(' -> depth++
                    ')' -> {
                        depth--
                        if (depth == 0) {
                            end++
                            result += source.substring(start, end)
                            break
                        }
                    }
                }
                end++
            }
            index = end
        }
    }

    @Test
    fun `loading error and empty states stay honest`() {
        assertTrue(screen.contains("BookSkeleton()"))
        assertTrue(tools.contains("internal fun BookSkeleton()"))
        assertTrue(tools.contains("R.string.book_loading"))
        assertTrue(screen.contains("if (chaptersLoading && current.chapters.isEmpty())"))
        assertTrue(screen.contains("ChaptersSkeleton()"))
        assertTrue(screen.contains("R.string.book_chapters_pages_fmt"))
        assertFalse(tools.contains("R.string.book_chapters_pages_fmt"))

        // Typed failures per operation; stored rows stay above the error card.
        assertTrue(screen.contains("operation = \"details\""))
        assertTrue(screen.contains("operation = \"cover\""))
        assertTrue(screen.contains("operation = \"chapters\""))
        assertTrue(screen.contains("item(key = \"cover-error\")"))
        assertTrue(screen.contains("item(key = \"chapters-error\")"))
        assertTrue(screen.contains("BookErrorCard("))
        assertTrue(screen.contains("showChaptersSection(current.chapters, chaptersFailure)"))
        assertTrue(tools.contains("R.string.book_load_failed_desc"))
        assertFalse(actions.contains("R.string.book_ch_empty_no_match"))
        assertTrue(chapterBrowser.contains("R.string.book_ch_empty_no_match"))
        assertTrue(chapterBrowser.contains("if (visible.isEmpty())"))
        assertTrue(chapterRows.contains("showChaptersSection("))
    }

    @Test
    fun `catalog entries hide library blocks and OPDS owns the action slot`() {
        assertTrue(screen.contains("val catalogEntry = current?.action != null && !(isAudioBook && current.inLibrary)"))
        assertTrue(screen.contains("if (!catalogEntry) {"))
        assertTrue(screen.contains("if (opdsAction != null && !(isAudioBook && current.inLibrary))"))
        assertTrue(screen.contains("R.string.opds_no_details"))
        assertTrue(screen.contains("OpdsActions("))
        assertTrue(screen.contains("onAdd = ::addOpdsBook"))
        assertTrue(screen.contains("opdsSelectedOption(opdsOptions, opdsOptionKey)"))
        assertTrue(screen.contains("opdsAddFailure?.let"))
        assertTrue(screen.contains("R.string.opds_open_failed"))
        assertTrue(screen.contains("onCancel = { opdsAddJob?.cancel() }"))
        assertTrue(header.contains("catalogEntry: Boolean = false"))
        assertTrue(header.contains("if (catalogEntry) onOpenCatalog else onOpenSource"))
        assertTrue(actions.contains("BookActionKind.AddToLibrary -> onAdd"))
        assertTrue(actions.contains("BookActionKind.OpenLibrary -> onOpenLibrary"))
        assertTrue(actions.contains("R.string.opds_no_format"))
        assertTrue(actions.contains("R.string.opds_opening_book"))
        assertTrue(actions.contains("enabled = !adding && action != BookActionKind.NotDownloadable"))
    }

    @Test
    fun `local video and audio books keep distinct action surfaces`() {
        assertTrue(screen.contains("isLocalFileBook(bookUrl) || LocalBookProvider.isLocalBook(bookUrl)"))
        assertTrue(screen.contains("!current.bookUrl.startsWith(\"local\")"))
        assertTrue(screen.contains("cbzEnabled = cbzExporter != null && !exportBusy && !isLocalBook"))
        assertTrue(screen.contains("showSource = !current.bookUrl.startsWith(\"local\") &&"))

        assertTrue(screen.contains("val isVideoBook = book?.contentType == ContentType.Video"))
        assertTrue(screen.contains("VideoVariantSheet("))
        assertTrue(screen.contains("VideoDownloadPausedNotice(onResume = ::resumeVideoDownloads)"))
        assertTrue(screen.contains("if (isVideoBook && (videoPausedAll || videoPausedCount > 0))"))
        assertTrue(screen.contains("downloadedOverride = if (isVideoBook) videoCompletedCount else null"))
        assertTrue(screen.contains("onOpenVideo(bookUrl, target)"))
        assertTrue(screen.contains("current.contentType == ContentType.Video ||"))
        assertTrue(screen.contains("current.contentType == ContentType.Audio"))
        assertTrue(actions.contains("internal fun VideoDownloadPausedNotice("))

        assertTrue(screen.contains("val isAudioBook = book?.contentType == ContentType.Audio"))
        assertTrue(screen.contains("showDownload = !isAudioBook"))
        assertTrue(screen.contains("showTools = !isAudioBook"))
        assertTrue(screen.contains("toolsExpanded && !catalogEntry && !isAudioBook"))
        assertTrue(stats.contains("R.string.book_stat_tracks_fmt"))
    }

    @Test
    fun `book detail keeps 48dp touch targets and accessible labels`() {
        // Hero gear keeps the default 48dp slot and labels its action.
        assertTrue(header.contains("icon = Icons.Filled.Settings"))
        assertTrue(header.contains("contentDescription = stringResource(R.string.book_menu_more)"))
        assertTrue(header.contains("onClickLabel = stringResource(R.string.book_menu_open)"))
        assertFalse(header.contains("Modifier.size(EiSize.ButtonCompact)"))
        assertTrue(header.contains("R.string.book_action_reload_chapters"))

        // Title tap/long-press searches/copies over a 48dp row; the inline
        // show-full/collapse toggle grows to 48dp without looking larger.
        val titleBlock = header
            .substringAfter("val originalTitle = book.title.trim()")
            .substringBefore("R.string.book_by_author_fmt")
        assertTrue(titleBlock.contains("onClickLabel = stringResource(R.string.book_title_action_search)"))
        assertTrue(titleBlock.contains("onLongClickLabel = stringResource(R.string.book_title_action_copy)"))
        assertTrue(titleBlock.contains("originalTitle.ifEmpty { title.trim() }"))
        assertTrue(titleBlock.contains("R.string.book_title_copied"))
        assertTrue(Regex("""defaultMinSize\s*\(\s*minHeight\s*=\s*EiSize\.Touch\s*\)""").containsMatchIn(titleBlock))
        val toggleBlock = header
            .substringAfter("R.string.book_title_show_full")
            .substringBefore("R.string.book_by_author_fmt")
        assertTrue(Regex("""compactTouchTarget\s*\(\s*EiSize\.Touch\s*\)""").containsMatchIn(toggleBlock))
        assertFalse(toggleBlock.contains("ChipCompact"))
        assertTrue(header.contains("onClickLabel = stringResource(R.string.book_shelf_action)"))

        // Stop actions rely on EiIconButton's own 48dp slot: no smaller size
        // override, no compact flag, tint/icon intact.
        val actionStops = calls(actions, "EiIconButton").filter { it.contains("Icons.Filled.Stop") }
        val chapterStops = calls(chapterBrowser, "EiIconButton").filter { it.contains("Icons.Filled.Stop") }
        assertEquals(1, actionStops.size)
        assertEquals(1, chapterStops.size)
        (actionStops + chapterStops).forEach { stop ->
            assertTrue(stop.contains("tint = MaterialTheme.colorScheme.error"))
            assertFalse(
                Regex("""Modifier\s*\.\s*size\s*\(\s*EiSize\s*\.\s*(Control|ControlCompact|ButtonCompact|ChipCompact)\s*\)""")
                    .containsMatchIn(stop),
            )
            assertFalse(Regex("""Modifier\s*\.\s*size\s*\(\s*\d+(?:\.\d+)?\.dp\s*\)""").containsMatchIn(stop))
            assertFalse(Regex("""\bcompact\s*=\s*true\b""").containsMatchIn(stop))
        }

        // Chapter header refresh is a plain 48dp click with a decorative icon;
        // full reparse lives in hero.
        assertTrue(chapterBrowser.contains(".size(EiSize.Touch)"))
        assertTrue(chapterBrowser.contains("onClickLabel = refreshCd"))
        assertTrue(chapterBrowser.contains("onClickLabel = stringResource(R.string.book_order_cd)"))
        assertTrue(chapterBrowser.contains(".defaultMinSize(minHeight = EiSize.Touch)"))
        assertFalse(chapterBrowser.contains("onForceRefresh"))
        val refreshBlock = chapterBrowser
            .substringAfter("val refreshCd =")
            .substringBefore("ChapterOrderToggle(")
        assertTrue(Regex("""contentDescription\s*=\s*null""").containsMatchIn(refreshBlock))
        assertFalse(Regex("""contentDescription\s*=\s*refreshCd""").containsMatchIn(refreshBlock))

        // Row expander: clickable before the 48dp touch target, visual slot
        // 40dp inside; the icon is decorative because clickable names it.
        val expander = chapterRows
            .substringAfter("if (canExpand) {")
            .substringBefore("if (meta.isNotEmpty())")
        val clickableAt = Regex("""\.\s*clickable\s*\(""").find(expander)?.range?.first
        val touchAt = Regex("""compactTouchTarget\s*\(\s*EiSize\.Touch\s*\)""").find(expander)?.range?.first
        val visualAt = Regex("""\.\s*size\s*\(\s*EiSize\.Control\s*\)""").find(expander)?.range?.first
        assertTrue(
            "expander modifiers out of order: $clickableAt / $touchAt / $visualAt",
            clickableAt != null && touchAt != null && visualAt != null &&
                clickableAt < touchAt && touchAt < visualAt,
        )
        val expanderLabels = Regex("""onClickLabel\s*=\s*stringResource\(R\.string\.book_ch_expand_title\)""")
            .findAll(expander).count()
        assertEquals(1, expanderLabels)
        assertTrue(Regex("""contentDescription\s*=\s*null""").containsMatchIn(expander))
        assertFalse(Regex("""contentDescription\s*=\s*stringResource\(R\.string\.book_ch_expand_title\)""").containsMatchIn(expander))

        // Retry translation uses one label, not contentDescription + onClickLabel
        // repeating the same string.
        val retryBlock = chapterRows
            .substringAfter("val retryLabel =")
            .substringBefore("onClick = onRetryTranslation")
        assertTrue(Regex("""contentDescription\s*=\s*retryLabel""").containsMatchIn(retryBlock))
        assertFalse(Regex("""onClickLabel\s*=\s*retryLabel""").containsMatchIn(retryBlock))
        assertTrue(chapterRows.contains("compactTouchTarget(EiSize.Touch)"))
        assertTrue(synopsis.contains("compactTouchTarget(EiSize.Touch)"))
    }

    @Test
    fun `compact shell header stays scoped to the book route`() {
        val shell = source("src/main/java/dev/eireader/app/shell/EiShell.kt")
        val appHeader = source("src/main/java/dev/eireader/app/shell/AppHeader.kt")
        assertTrue(Regex("""compact\s*:\s*Boolean\s*=\s*false""").containsMatchIn(appHeader))
        assertTrue(Regex("""\bcompact\s*=\s*compact\b""").containsMatchIn(appHeader))
        assertTrue(
            Regex("""\bval\s+onBook\s*=\s*route\s*==\s*"book/\{bookUrl\}"""").containsMatchIn(shell),
        )
        assertTrue(Regex("""else\s+if\s*\(\s*onBook\s*\)\s*\{\s*\"\"""").containsMatchIn(shell))
        assertFalse(Regex("""compact\s*=\s*(true|bookTitle\s*!=\s*null)""").containsMatchIn(shell))
        val compactArgs = Regex("""\bcompact\s*=\s*([^,\n)]+)""").findAll(shell)
            .map { it.groupValues[1].trim() }
            .toList()
        assertEquals(listOf("onBook"), compactArgs)
    }

    @Test
    fun `stat strip drops the rating cell when the rating is missing`() {
        assertEquals(listOf(StatCell.Progress, StatCell.Time), statStripCells(0f))
        assertEquals(listOf(StatCell.Progress, StatCell.Time), statStripCells(-1f))
        assertEquals(listOf(StatCell.Rating, StatCell.Progress, StatCell.Time), statStripCells(4.5f))
        assertTrue(stats.contains("statStripCells(book.rating)"))
        assertTrue(stats.contains("cells.forEachIndexed"))
        assertTrue(stats.contains("R.string.book_stat_total_time_fmt"))
        assertTrue(stats.contains("R.string.book_stat_read_pct_dec_fmt"))
    }

    @Test
    fun `removing a library book with local data confirms once`() {
        assertTrue(screen.contains("membershipRemoveNeedsConfirm(current, readyTranslationCount)"))
        assertTrue(screen.contains("removeConfirmOpen = true"))
        val confirmAt = screen.indexOf("EiConfirmDialog(")
        assertTrue("remove confirmation dialog missing", confirmAt >= 0)
        val confirmBlock = screen.substring(confirmAt, (confirmAt + 900).coerceAtMost(screen.length))
        assertTrue(confirmBlock.contains("R.string.book_remove_confirm_title"))
        assertTrue(confirmBlock.contains("R.string.book_remove_confirm_desc"))
        assertTrue(confirmBlock.contains("R.string.book_remove_confirm_action"))
        assertTrue(confirmBlock.contains("R.string.book_sel_cancel"))
        assertTrue(confirmBlock.contains("requestMembership(false)"))
        assertTrue(screen.contains("book = book?.copy(inLibrary = confirmedInLibrary ?: !target)"))
    }

    @Test
    fun `tools stay grouped by purpose and render only when expanded`() {
        assertTrue(tools.contains("R.string.book_section_tools"))
        assertTrue(tools.contains("R.string.book_tools_scope"))
        assertTrue(tools.contains("R.string.book_tools_group_translate"))
        assertTrue(tools.contains("R.string.book_tools_group_export"))
        assertTrue(tools.contains("R.string.book_tools_group_more"))
        assertTrue(tools.contains("val translateTiles"))
        assertTrue(tools.contains("val exportTiles"))
        assertTrue(tools.contains("val moreTiles"))
        assertTrue(tools.contains("renderGroup(R.string.book_tools_group_translate, translateTiles)"))
        assertTrue(tools.contains("renderGroup(R.string.book_tools_group_export, exportTiles)"))
        assertTrue(tools.contains("renderGroup(R.string.book_tools_group_more, moreTiles)"))
        assertTrue(tools.contains("R.string.book_tool_glossary"))
        assertTrue(actions.contains("R.string.book_action_tools_cd_fmt"))
        assertTrue(screen.contains("toolsExpanded && !catalogEntry && !isAudioBook"))
        assertTrue(screen.contains("ToolsSection("))
    }

    @Test
    fun `new chapter badge and one-tap copy link stay wired`() {
        assertTrue(chapterRows.contains("if (isNew && !isLastRead) add(stringResource(R.string.book_ch_new_badge))"))
        assertTrue(chapterBrowser.contains("R.string.book_chapters_new_fmt, newCount"))
        assertTrue(screen.contains("newChapters = newChapterIndexes(current.chapters, view.rows)"))
        assertTrue(screen.contains("newChapters = newChapters"))

        assertTrue(header.contains("R.string.book_action_copy_link"))
        assertTrue(header.contains("clipboard.setText(AnnotatedString(book.sourceUrl))"))
        assertTrue(header.contains("R.string.st_copied"))
        assertTrue(header.contains("book.sourceUrl.isNotBlank() &&"))
        assertTrue(header.contains("!book.bookUrl.startsWith(\"local\")"))
    }
}
