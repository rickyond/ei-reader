package dev.eireader.app.features.ui

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Glossary editor search, filter, bulk actions, dedupe and row a11y contracts. */
class GlossaryEditorContractTest {
    private fun source(relative: String): String = sequenceOf(
        File(relative),
        File("app/$relative"),
        File("../$relative"),
    ).firstOrNull { it.isFile }?.readText()
        ?: error("source not found: $relative")

    private val screen by lazy {
        source("src/main/java/dev/eireader/app/features/translation/ui/GlossaryEditorScreen.kt")
    }

    @Test
    fun `glossary editor searches filters and shows the result count`() {
        assertTrue(screen.contains("EiSearchBar("))
        assertTrue(screen.contains("EiFilterChip("))
        assertTrue(screen.contains("GlossaryFilter.entries.forEach"))
        assertTrue(screen.contains("glossaryTermVisible(term, trimmedQuery, filter)"))
        assertTrue(screen.contains("R.string.glossary_search"))
        assertTrue(screen.contains("R.string.glossary_filter_all"))
        assertTrue(screen.contains("R.string.glossary_filter_enabled"))
        assertTrue(screen.contains("R.string.glossary_filter_disabled"))
        assertTrue(screen.contains("R.string.glossary_filter_auto"))
        assertTrue(screen.contains("R.string.glossary_count_fmt"))
    }

    @Test
    fun `glossary editor has distinct empty and no-result states`() {
        assertTrue(screen.contains("EiEmptyState("))
        assertTrue(screen.contains("R.string.glossary_empty_hint"))
        assertTrue(screen.contains("R.string.glossary_add"))
        assertTrue(screen.contains("R.string.glossary_no_match_title"))
        assertTrue(screen.contains("R.string.glossary_no_match_desc"))
        assertTrue(screen.contains("R.string.glossary_clear_filters"))
        assertTrue(Regex("""onAction\s*=\s*\{""").containsMatchIn(screen))
    }

    @Test
    fun `glossary bulk actions update once and confirm destructive ones`() {
        assertTrue(screen.contains("R.string.glossary_enable_all"))
        assertTrue(screen.contains("R.string.glossary_disable_all"))
        assertTrue(screen.contains("R.string.glossary_delete_disabled"))
        assertTrue(screen.contains("R.string.glossary_delete_all"))
        assertTrue(screen.contains("applyGlossaryBulk(it, action)"))
        assertTrue(
            screen.contains(
                "updateBookGlossary(bookUrl, sourceLanguage) { applyGlossaryBulk(it, action) }",
            ),
        )
        assertTrue(screen.contains("pendingBulkDelete"))
        assertTrue(screen.contains("R.string.glossary_delete_disabled_message_fmt"))
        assertTrue(screen.contains("R.string.glossary_delete_all_message_fmt"))
        assertTrue(screen.contains("EiConfirmDialog("))
        assertTrue(screen.contains("R.string.glossary_export"))
        assertTrue(screen.contains("R.string.glossary_import"))
    }

    @Test
    fun `glossary editor rejects duplicate sources inline`() {
        assertTrue(screen.contains("glossarySourceConflict(terms, source, editingIndex)"))
        assertTrue(screen.contains("R.string.glossary_duplicate_source"))
        assertTrue(screen.contains("isError = duplicate"))
        assertTrue(screen.contains("&& !duplicate"))
    }

    @Test
    fun `glossary term rows expose one edit path plus toggle and delete`() {
        assertTrue(screen.contains("clickable("))
        assertTrue(screen.contains("role = Role.Button"))
        assertTrue(screen.contains("onClickLabel ="))
        assertTrue(screen.contains("EiCheckbox(checked = term.enabled"))
        assertTrue(screen.contains("Icons.Default.Delete"))
        assertFalse(screen.contains("combinedClickable"))
        assertFalse(screen.contains("onLongClick"))
        assertFalse(screen.contains("Icons.Default.Edit"))
        assertTrue(screen.contains("defaultMinSize(minHeight = EiSize.Row)"))
        assertTrue(screen.contains("if (term.note.isNotBlank())"))
    }

    @Test
    fun `glossary editor surfaces stale chapter compliance`() {
        assertTrue(screen.contains("glossaryCheck(bookUrl)"))
        assertTrue(screen.contains("GlossaryCheckResult"))
        assertTrue(screen.contains("R.string.glossary_stale_title"))
        assertTrue(screen.contains("R.string.glossary_stale_message_fmt"))
        assertTrue(screen.contains("R.string.glossary_stale_hint"))
        assertTrue(screen.contains("SettingsSwitchRow("))
        assertFalse(screen.contains("R.string.glossary_auto_enable_title"))
    }

    @Test
    fun `auto detect switch lives in the terminology hub`() {
        assertFalse(screen.contains("autoEnableGlossaryTerms"))
        val hub = source("src/main/java/dev/eireader/app/features/settings/ui/TerminologySettingsScreen.kt")
        assertTrue(hub.contains("SettingsPage(contentPadding)"))
        assertTrue(hub.contains("EiSectionCard("))
        assertTrue(hub.contains("EiActionRow("))
        assertTrue(hub.contains("SettingsSwitchRow("))
        assertTrue(hub.contains("R.string.glossary_auto_enable_title"))
        assertTrue(hub.contains("AppSettings.autoEnableGlossaryTerms"))
        assertTrue(hub.contains("R.string.st_terms_glossary_switch"))
        assertTrue(hub.contains("R.string.st_terms_global_rules_fmt"))
        assertTrue(hub.contains("onOpen(SettingsRoutes.Regex)"))
    }

    @Test
    fun `term edit dialog creates a replace rule and book tools opens the editor`() {
        assertTrue(screen.contains("R.string.glossary_create_rule"))
        assertTrue(screen.contains("glossaryRuleForTerm("))
        assertTrue(screen.contains("AppSettings.replaceNovelRules(bookUrl, result.rules)"))
        assertTrue(screen.contains("R.string.glossary_rule_added"))
        assertTrue(screen.contains("R.string.glossary_rule_updated"))
        assertTrue(screen.contains("R.string.glossary_rule_unchanged"))
        assertTrue(screen.contains("GlossaryEditorRoute"))

        val book = source("src/main/java/dev/eireader/app/features/book/ui/BookScreen.kt")
        val tools = source("src/main/java/dev/eireader/app/features/book/ui/BookDetailTools.kt")
        assertTrue(
            book.contains("onOpenGlossary: (bookUrl: String, title: String, sourceLanguage: String?) -> Unit"),
        )
        assertTrue(tools.contains("R.string.book_tool_glossary"))
        assertTrue(tools.contains("glossaryTile("))
        assertTrue(book.contains("onOpenGlossary(current.bookUrl, current.title, translationMode?.source)"))

        val shell = source("src/main/java/dev/eireader/app/shell/EiShell.kt")
        assertTrue(shell.contains("GlossaryEditorRoute.Pattern"))
        assertTrue(shell.contains("GlossaryEditorRoute.build(novelUrl, title, source)"))
        assertTrue(shell.contains("GlossaryEditorScreen("))
        assertTrue(shell.contains("onOpenGlossary = {"))
    }
}
