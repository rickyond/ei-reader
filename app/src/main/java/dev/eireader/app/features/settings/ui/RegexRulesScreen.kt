@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package dev.eireader.app.features.settings.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.eireader.app.R
import dev.eireader.app.features.settings.data.AppSettings
import dev.eireader.app.features.settings.data.GlossaryTerm
import dev.eireader.app.features.settings.data.MaxRegexRulesFileChars
import dev.eireader.app.features.settings.data.exportRegexRules
import dev.eireader.app.features.settings.data.importRegexRules
import dev.eireader.app.features.translation.data.readUtf8Text
import dev.eireader.app.features.translation.data.glossaryRuleConflicts
import dev.eireader.app.features.translation.data.glossaryStorageKey
import dev.eireader.app.features.translation.data.glossaryTermForRule
import dev.eireader.app.shell.LocalImeBottom
import dev.eireader.core.text.RegexRule
import dev.eireader.core.text.RegexRuleScope
import dev.eireader.core.text.RegexRuleTarget
import dev.eireader.core.text.applyRulesFor
import dev.eireader.core.text.literalPattern
import dev.eireader.core.text.regexError
import dev.eireader.core.text.termSeedRule
import dev.eireader.uikit.AppBottomSheet
import dev.eireader.uikit.EiButton
import dev.eireader.uikit.EiButtonStyle
import dev.eireader.uikit.EiCard
import dev.eireader.uikit.EiChipFlow
import dev.eireader.uikit.EiCompactButton
import dev.eireader.uikit.EiConfirmDialog
import dev.eireader.uikit.EiDropdownMenu
import dev.eireader.uikit.EiDropdownMenuItem
import dev.eireader.uikit.EiEmptyState
import dev.eireader.uikit.EiFilterChip
import dev.eireader.uikit.EiIconButton
import dev.eireader.uikit.EiInlineField
import dev.eireader.uikit.EiMonoType
import dev.eireader.uikit.EiRadius
import dev.eireader.uikit.EiSearchBar
import dev.eireader.uikit.EiSize
import dev.eireader.uikit.EiSpace
import dev.eireader.uikit.EiSwitch
import dev.eireader.uikit.EiTag
import dev.eireader.uikit.EiTextField
import dev.eireader.uikit.LocalEiExtraColors
import dev.eireader.uikit.SettingsPage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal enum class RegexRuleFilter { All, Off, Invalid, Auto }

// Ready-made cleanup rules; added disabled so nothing changes until reviewed.
internal enum class RegexRuleTemplate(val pattern: String, val replacement: String) {
    CollapseSpaces("""[ \t]{2,}""", " "),
    CollapseBlankLines("""\n{3,}""", "\n\n"),
}

// Legacy auto rules are marked with a description starting "auto ". Term
// harvest now writes to the glossary, never to these rules.
internal fun isAutoRule(rule: RegexRule): Boolean = rule.description.startsWith("auto ")

internal fun ruleHasError(rule: RegexRule): Boolean =
    rule.pattern.isNotBlank() && regexError(rule.pattern) != null

internal fun isDuplicatePattern(rule: RegexRule, duplicates: Set<String>): Boolean =
    rule.pattern.isNotBlank() && rule.pattern in duplicates

internal fun duplicatePatternsOf(rules: List<RegexRule>): Set<String> =
    rules.filter { it.pattern.isNotBlank() }
        .groupingBy { it.pattern }
        .eachCount()
        .filterValues { it > 1 }
        .keys

internal fun ruleMatches(rule: RegexRule, query: String): Boolean {
    val q = query.trim()
    if (q.isEmpty()) return true
    return rule.pattern.contains(q, ignoreCase = true) ||
        rule.replacement.contains(q, ignoreCase = true) ||
        rule.description.contains(q, ignoreCase = true)
}

internal fun ruleVisible(
    rule: RegexRule,
    query: String,
    filter: RegexRuleFilter,
    duplicates: Set<String>,
): Boolean {
    if (!ruleMatches(rule, query)) return false
    return when (filter) {
        RegexRuleFilter.All -> true
        RegexRuleFilter.Off -> !rule.enabled
        RegexRuleFilter.Invalid -> ruleHasError(rule) || isDuplicatePattern(rule, duplicates)
        RegexRuleFilter.Auto -> isAutoRule(rule)
    }
}

// Auto candidates only switch on once they have a replacement: an enabled rule
// with an empty replacement would delete the term from every chapter.
internal fun enableAutoRules(rules: List<RegexRule>): List<RegexRule> =
    rules.map { rule ->
        if (isAutoRule(rule) && rule.replacement.isNotBlank()) rule.copy(enabled = true) else rule
    }

// Moves one position inside the visible (search-filtered) order and swaps the
// two neighbours in the full list, so hidden rules keep their place.
internal fun moveRuleInList(
    rules: List<RegexRule>,
    visible: List<RegexRule>,
    id: Long,
    direction: Int,
): List<RegexRule> {
    val at = visible.indexOfFirst { it.id == id }
    if (at < 0) return rules
    val neighbor = visible.getOrNull(at + direction) ?: return rules
    val from = rules.indexOfFirst { it.id == id }
    val to = rules.indexOfFirst { it.id == neighbor.id }
    if (from < 0 || to < 0) return rules
    val swapped = rules.toMutableList()
    val tmp = swapped[from]
    swapped[from] = swapped[to]
    swapped[to] = tmp
    return swapped
}

// Master [W] is on only when every rule matches whole words; tapping it flips
// the whole list in one direction.
internal fun allRulesWholeWords(rules: List<RegexRule>): Boolean =
    rules.isNotEmpty() && rules.all { it.wholeWords }

internal fun toggleAllWholeWords(rules: List<RegexRule>): List<RegexRule> {
    val next = !allRulesWholeWords(rules)
    return rules.map { it.copy(wholeWords = next) }
}

// Preview mirrors the scope currently being edited, projected with its apply-to.
internal fun previewRules(rules: List<RegexRule>, applyTo: RegexRuleScope): List<RegexRule> =
    rules.map { it.copy(scope = applyTo) }

// Regex cleanup: one compact screen for the global list and one novel's list.
// Each rule is two lines (pattern + replacement above; enabled, whole words,
// move and delete below) and every field autosaves. Apply-to and whole words
// are list-level: apply-to is a data property of the whole list, [W] is a
// batch toggle over it.
@Composable
fun RegexRulesScreen(
    novelUrl: String?,
    contentPadding: PaddingValues,
    /** Term selected in the reader; seeds a literal rule in this book's list. */
    initialFind: String? = null,
) {
    val s = AppSettings
    val context = LocalContext.current
    val resources = LocalResources.current
    val coroutines = rememberCoroutineScope()
    val extra = LocalEiExtraColors.current
    val initialSample = stringResource(R.string.st_rx_sample_text)
    val ime = LocalImeBottom.current
    val wrapToolbar = LocalDensity.current.fontScale >= 1.5f
    var sample by remember { mutableStateOf(initialSample) }
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(RegexRuleFilter.All) }
    // Opened from a book, the book's own list is the initial scope.
    var bookScope by rememberSaveable { mutableStateOf(novelUrl != null) }
    var previewOpen by remember { mutableStateOf(false) }
    var clearOpen by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var confirmDeleteAuto by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<RegexRule?>(null) }
    // Which row takes the caret, and in which field. One state so a seed and a
    // manual add cannot leave the other flag behind.
    var autoFocus by remember { mutableStateOf<RuleFocus?>(null) }

    val scopedNovel = if (bookScope) novelUrl else null
    // Read the store directly: a fast gesture or keystroke must not write back
    // an order or text frame from an older composition.
    fun currentRules(): List<RegexRule> =
        if (scopedNovel == null) s.globalRegexRules.toList() else s.novelRegexRules[scopedNovel].orEmpty()

    fun store(list: List<RegexRule>) {
        if (scopedNovel == null) s.replaceGlobalRules(list) else s.replaceNovelRules(scopedNovel, list)
    }

    fun edit(id: Long, change: (RegexRule) -> RegexRule) {
        store(currentRules().map { if (it.id == id) change(it) else it })
    }

    fun setApplyTo(target: RegexRuleScope) {
        if (scopedNovel == null) {
            s.setGlobalRegexApplyTo(target)
        } else {
            s.setNovelRegexApplyTo(scopedNovel, target)
        }
    }

    fun toast(text: String) {
        Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
    }

    val rules = currentRules()
    val applyTo = s.regexApplyTo(scopedNovel)
    // Book-scope rules can be linked to the saved glossary of that book. No
    // default seeding here: an unsaved glossary simply shows no badge.
    val glossaryTerms = scopedNovel
        ?.let { AppSettings.novelGlossaries[glossaryStorageKey(it)] }
        .orEmpty()
    val trimmedQuery = query.trim()
    val duplicatePatterns = remember(rules) { duplicatePatternsOf(rules) }
    fun visibleOrder(list: List<RegexRule>): List<RegexRule> {
        val duplicates = duplicatePatternsOf(list)
        return list.filter { ruleVisible(it, trimmedQuery, filter, duplicates) }
    }
    val shown = remember(rules, trimmedQuery, filter) { visibleOrder(rules) }
    val enabledCount = remember(rules) { rules.count { it.enabled } }
    val autoRules = remember(rules) { rules.filter(::isAutoRule) }
    val autoCanEnable = remember(autoRules) {
        autoRules.any { it.replacement.isNotBlank() && !it.enabled }
    }
    val scopeLabel = stringResource(if (scopedNovel == null) R.string.st_rx_global else R.string.st_rx_book)
    val applyLabel = applyToLabel(applyTo)

    // The order comes from the store, not from this composition: one drag can
    // cross several thresholds before the next frame.
    fun move(id: Long, direction: Int) {
        val list = currentRules()
        val moved = moveRuleInList(list, visibleOrder(list), id, direction)
        if (moved !== list) store(moved)
    }

    fun addRule() {
        val list = currentRules()
        val id = s.newRuleId()
        val wholeWords = list.isEmpty() || list.any { it.wholeWords }
        store(list + RegexRule(id, "", "", "", true, wholeWords, applyTo))
        query = ""
        filter = RegexRuleFilter.All
        autoFocus = RuleFocus(id, replacement = false)
    }

    fun addTemplate(template: RegexRuleTemplate) {
        val list = currentRules()
        val id = s.newRuleId()
        store(
            list + RegexRule(
                id = id,
                pattern = template.pattern,
                replacement = template.replacement,
                description = "",
                enabled = false,
                wholeWords = false,
                scope = applyTo,
            ),
        )
        query = ""
        filter = RegexRuleFilter.All
    }

    // A term carried in from the reader selection menu: seed a literal,
    // whole-word rule in this book's list so only the replacement is left.
    var seededTerm by rememberSaveable { mutableStateOf(false) }
    var seededRuleId by rememberSaveable { mutableStateOf(0L) }
    LaunchedEffect(initialFind) {
        // Blocks are replaced one at a time, so only the selection's first line
        // can be a term.
        val term = initialFind?.lineSequence()?.firstOrNull()?.trim().orEmpty()
        if (seededTerm || term.isEmpty() || scopedNovel == null) return@LaunchedEffect
        seededTerm = true
        val list = currentRules()
        val existing = list.firstOrNull { it.pattern == literalPattern(term) }
        if (existing == null) {
            val rule = termSeedRule(term, s.newRuleId(), applyTo)
            store(list + rule)
            seededRuleId = rule.id
            autoFocus = RuleFocus(rule.id, replacement = true)
        } else {
            // A rule that is still off with no replacement takes the same
            // "switches on with its first replacement" path.
            if (!existing.enabled && existing.replacement.isBlank()) seededRuleId = existing.id
            autoFocus = RuleFocus(existing.id, replacement = true)
        }
        query = ""
        filter = RegexRuleFilter.All
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val exportRules = currentRules()
        val exportApplyTo = s.regexApplyTo(scopedNovel)
        coroutines.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(exportRegexRules(exportRules, exportApplyTo).toByteArray())
                    } ?: error("No output stream")
                    true
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    false
                }
            }
            toast(resources.getString(if (ok) R.string.st_rx_exported else R.string.st_rx_export_failed))
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val existingPatterns = currentRules().map { it.pattern }.toSet()
        coroutines.launch {
            val imported = withContext(Dispatchers.IO) {
                try {
                    val text = context.contentResolver.openInputStream(uri)
                        ?.use { readUtf8Text(it, MaxRegexRulesFileChars) }
                        ?: error("No input stream")
                    importRegexRules(
                        text = text,
                        existingPatterns = existingPatterns,
                        newId = s::newRuleId,
                    )
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    Result.failure(error)
                }
            }
            imported.fold(
                onSuccess = { result ->
                    // Import is additive; the file's apply-to becomes the scope's.
                    if (scopedNovel == null) {
                        s.setGlobalRegexApplyTo(result.applyTo)
                    } else {
                        s.setNovelRegexApplyTo(scopedNovel, result.applyTo)
                    }
                    store(currentRules() + result.added)
                    toast(
                        resources.getString(
                            R.string.st_rx_imported_fmt,
                            result.added.size,
                            result.duplicates + result.invalid,
                        ),
                    )
                },
                onFailure = { toast(resources.getString(R.string.st_rx_import_failed)) },
            )
        }
    }

    val focus = LocalFocusManager.current
    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(onTap = { focus.clearFocus() })
            },
    ) {
    SettingsPage(
        contentPadding,
        bottomInset = ime + EiSize.ButtonCompact,
    ) {
        item(key = "regex") {
            EiCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(0.dp)) {
                // Scope switcher, live counter, batch IO + templates.
                val scopeItems: @Composable () -> Unit = {
                    if (novelUrl != null) {
                        EiFilterChip(
                            selected = !bookScope,
                            onClick = { bookScope = false },
                            label = stringResource(R.string.st_rx_global),
                        )
                        EiFilterChip(
                            selected = bookScope,
                            onClick = { bookScope = true },
                            label = stringResource(R.string.st_rx_book),
                        )
                    } else {
                        // The global settings entry has no book scope, so its
                        // label is a plain tag, never a clickable chip.
                        EiTag(label = stringResource(R.string.st_rx_global))
                    }
                    if (rules.isNotEmpty()) {
                        Text(
                            text = "$enabledCount/${rules.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = extra.muted,
                            modifier = Modifier.padding(horizontal = EiSpace.Xxs),
                        )
                    }
                }
                val ioItems: @Composable () -> Unit = {
                    Box {
                        EiIconButton(
                            icon = Icons.Filled.MoreVert,
                            contentDescription = stringResource(R.string.st_rx_more),
                            onClick = { menuOpen = true },
                        )
                        EiDropdownMenu(
                            expanded = menuOpen,
                            onDismissRequest = { menuOpen = false },
                        ) {
                            EiDropdownMenuItem(
                                text = { Text(stringResource(R.string.st_rx_import)) },
                                onClick = {
                                    menuOpen = false
                                    importLauncher.launch(arrayOf("application/json", "text/plain"))
                                },
                            )
                            EiDropdownMenuItem(
                                text = { Text(stringResource(R.string.st_rx_export)) },
                                onClick = {
                                    menuOpen = false
                                    exportLauncher.launch("regex-rules.json")
                                },
                            )
                            EiDropdownMenuItem(
                                text = { Text(stringResource(R.string.st_rx_clear)) },
                                enabled = rules.isNotEmpty(),
                                onClick = {
                                    menuOpen = false
                                    clearOpen = true
                                },
                            )
                            RegexRuleTemplate.entries.forEach { template ->
                                EiDropdownMenuItem(
                                    text = {
                                        Text(
                                            stringResource(
                                                when (template) {
                                                    RegexRuleTemplate.CollapseSpaces -> R.string.st_rx_template_spaces
                                                    RegexRuleTemplate.CollapseBlankLines -> R.string.st_rx_template_blank_lines
                                                },
                                            ),
                                        )
                                    },
                                    onClick = {
                                        menuOpen = false
                                        addTemplate(template)
                                    },
                                )
                            }
                        }
                    }
                }
                if (wrapToolbar) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(EiSpace.Xs),
                        verticalArrangement = Arrangement.spacedBy(EiSpace.Xxs),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = EiSpace.S, vertical = EiSpace.Xs),
                    ) {
                        scopeItems()
                        ioItems()
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(EiSpace.Xs),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = EiSpace.S, vertical = EiSpace.Xs),
                    ) {
                        scopeItems()
                        Spacer(Modifier.weight(1f))
                        ioItems()
                    }
                }
                RuleDivider()
                if (rules.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = EiSpace.S, vertical = EiSpace.S),
                    ) {
                        EiEmptyState(
                            title = stringResource(R.string.st_rx_empty),
                            description = stringResource(R.string.st_rx_empty_desc),
                            actionLabel = stringResource(R.string.st_rx_add),
                            onAction = { addRule() },
                        )
                        EiCompactButton(
                            label = stringResource(R.string.st_rx_import),
                            onClick = {
                                importLauncher.launch(arrayOf("application/json", "text/plain"))
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = EiSpace.Xs),
                        )
                    }
                } else {
                    // Search + on-demand preview.
                    val search: @Composable () -> Unit = {
                        EiSearchBar(
                            value = query,
                            onValueChange = { query = it },
                            placeholder = stringResource(R.string.st_rx_search),
                            onClear = { query = "" },
                            modifier = Modifier.fillMaxWidth(),
                            plate = false,
                        )
                    }
                    val previewAction: @Composable () -> Unit = {
                        EiButton(
                            onClick = { previewOpen = true },
                            style = EiButtonStyle.Secondary,
                            leadingIcon = Icons.Filled.Visibility,
                        ) {
                            Text(stringResource(R.string.st_rx_preview))
                        }
                    }
                    if (wrapToolbar) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(EiSpace.Xs),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = EiSpace.S, vertical = EiSpace.Xs),
                        ) {
                            search()
                            Box(modifier = Modifier.align(Alignment.End)) { previewAction() }
                        }
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(EiSpace.S),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = EiSpace.S, vertical = EiSpace.Xs),
                        ) {
                            Box(modifier = Modifier.weight(1f)) { search() }
                            previewAction()
                        }
                    }
                    // Search + filter chips narrow the visible list; move keeps
                    // working on this same visible order.
                    EiChipFlow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = EiSpace.S)
                            .padding(bottom = EiSpace.Xs),
                    ) {
                        RegexRuleFilter.entries.forEach { option ->
                            EiFilterChip(
                                selected = filter == option,
                                onClick = { filter = option },
                                label = stringResource(
                                    when (option) {
                                        RegexRuleFilter.All -> R.string.st_rx_filter_all
                                        RegexRuleFilter.Off -> R.string.st_off
                                        RegexRuleFilter.Invalid -> R.string.st_rx_filter_invalid
                                        RegexRuleFilter.Auto -> R.string.st_rx_auto_badge
                                    },
                                ),
                            )
                        }
                    }
                    RuleDivider()
                    // List-level settings: where the rules apply and the [W] batch.
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = EiSpace.S, vertical = EiSpace.Xs),
                    ) {
                        Text(
                            text = stringResource(R.string.st_rx_scope),
                            style = MaterialTheme.typography.labelSmall,
                            color = extra.muted,
                        )
                        EiChipFlow(modifier = Modifier.padding(top = EiSpace.Xxs)) {
                            listOf(RegexRuleScope.Both, RegexRuleScope.Original, RegexRuleScope.Translation)
                                .forEach { target ->
                                    EiFilterChip(
                                        selected = applyTo == target,
                                        onClick = { setApplyTo(target) },
                                        label = applyToChipLabel(target),
                                    )
                                }
                            WholeWordsMaster(
                                active = allRulesWholeWords(rules),
                                onClick = { store(toggleAllWholeWords(currentRules())) },
                            )
                        }
                        Text(
                            text = stringResource(R.string.st_rx_scope_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = extra.muted,
                            modifier = Modifier.padding(top = EiSpace.Xxs),
                        )
                        Text(
                            text = stringResource(R.string.st_rx_whole_words_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = extra.muted,
                            modifier = Modifier.padding(top = EiSpace.Xxs),
                        )
                    }
                    RuleDivider()
                    if (autoRules.isNotEmpty()) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(EiSpace.Xs),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = EiSpace.S, vertical = EiSpace.Xs),
                        ) {
                            EiCompactButton(
                                label = stringResource(R.string.st_rx_enable_auto),
                                enabled = autoCanEnable,
                                onClick = { store(enableAutoRules(currentRules())) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            EiCompactButton(
                                label = stringResource(R.string.st_rx_delete_auto),
                                onClick = { confirmDeleteAuto = true },
                                ink = MaterialTheme.colorScheme.error,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        RuleDivider()
                    }
                    if (shown.isEmpty()) {
                        EiEmptyState(
                            title = stringResource(R.string.st_rx_no_match),
                            description = stringResource(R.string.st_rx_no_match_desc),
                            actionLabel = stringResource(R.string.st_rx_clear_filters),
                            onAction = {
                                query = ""
                                filter = RegexRuleFilter.All
                            },
                            modifier = Modifier.padding(EiSpace.S),
                        )
                    } else {
                        Column(modifier = Modifier.padding(vertical = EiSpace.Xxs)) {
                            shown.forEachIndexed { index, rule ->
                                key(rule.id) {
                                    RegexRuleLine(
                                        rule = rule,
                                        autoFocus = autoFocus?.id == rule.id,
                                        focusReplacement = autoFocus?.replacement == true,
                                        stackFields = wrapToolbar,
                                        onAutoFocusConsumed = { autoFocus = null },
                                        canMoveUp = index > 0,
                                        canMoveDown = index < shown.lastIndex,
                                        onMove = { direction -> move(rule.id, direction) },
                                        onToggleEnabled = { edit(rule.id) { it.copy(enabled = !it.enabled) } },
                                        onPatternChange = { text -> edit(rule.id) { it.copy(pattern = text) } },
                                        onReplacementChange = { text ->
                                            edit(rule.id) {
                                                it.copy(
                                                    replacement = text,
                                                    // The seeded term rule switches
                                                    // itself on with its first
                                                    // replacement.
                                                    enabled = if (rule.id == seededRuleId) {
                                                        text.isNotBlank()
                                                    } else {
                                                        it.enabled
                                                    },
                                                )
                                            }
                                        },
                                        onToggleWholeWords = {
                                            edit(rule.id) { it.copy(wholeWords = !it.wholeWords) }
                                        },
                                        syntaxError = regexError(rule.pattern),
                                        duplicate = isDuplicatePattern(rule, duplicatePatterns),
                                        glossaryTerm = glossaryTermForRule(rule, glossaryTerms),
                                        onDelete = { pendingDelete = rule },
                                    )
                                }
                            }
                        }
                    }
                    RuleDivider()
                }
            }
        }
    }
    RegexBottomBar(
        addLabel = stringResource(R.string.st_rx_add),
        onAdd = { addRule() },
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .padding(
                start = EiSize.ScreenPad,
                end = EiSize.ScreenPad,
                bottom = contentPadding.calculateBottomPadding() + ime,
            )
            // With the keyboard open the bar would land between the search
            // field and Apply; drop it one compact row so it covers Apply
            // cleanly instead of half-covering the search row.
            .offset(y = if (ime > 0.dp) EiSpace.Xl else 0.dp),
    )
    }

    if (previewOpen) {
        // The preview mirrors the list being edited, projected with the active
        // list's apply-to, so its label and output stay in sync.
        val effective = previewRules(rules, applyTo)
        val effectiveEnabled = effective.count { it.enabled }
        val original = applyRulesFor(effective, sample, RegexRuleTarget.Original)
        val translation = applyRulesFor(effective, sample, RegexRuleTarget.Translation)
        AppBottomSheet(
            title = stringResource(R.string.st_rx_preview),
            description = stringResource(R.string.st_rx_preview_desc),
            onClose = { previewOpen = false },
        ) {
            Text(
                text = stringResource(R.string.st_rx_preview_count_fmt, effectiveEnabled, applyLabel),
                style = MaterialTheme.typography.labelSmall,
                color = extra.accent,
            )
            EiTextField(
                value = sample,
                onValueChange = { sample = it },
                label = stringResource(R.string.st_rx_sample),
                singleLine = false,
                minLines = 2,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = EiSpace.S),
                plate = false,
            )
            if (original == sample && translation == sample) {
                Text(
                    text = stringResource(R.string.st_rx_no_changes),
                    style = MaterialTheme.typography.bodySmall,
                    color = extra.muted,
                    modifier = Modifier.padding(top = EiSpace.M),
                )
            } else {
                RegexResultBlock(stringResource(R.string.st_rx_scope_original), original)
                RegexResultBlock(stringResource(R.string.st_rx_scope_translation), translation)
            }
        }
    }

    if (clearOpen) {
        AppBottomSheet(
            title = stringResource(R.string.st_rx_clear_title),
            description = stringResource(R.string.st_rx_clear_desc_fmt, scopeLabel),
            onClose = { clearOpen = false },
            closeLabel = stringResource(R.string.st_cancel),
            doneLabel = stringResource(R.string.st_rx_clear_all),
            doneDanger = true,
            onDone = {
                store(emptyList())
                clearOpen = false
            },
        ) {
            Text(
                text = "$enabledCount/${rules.size}",
                style = MaterialTheme.typography.bodySmall,
                color = extra.muted,
            )
        }
    }

    pendingDelete?.let { rule ->
        AppBottomSheet(
            title = stringResource(R.string.st_rx_delete_rule),
            description = stringResource(
                R.string.st_rx_delete_rule_desc_fmt,
                rule.pattern.ifBlank { "—" },
            ),
            onClose = { pendingDelete = null },
            closeLabel = stringResource(R.string.st_cancel),
            doneLabel = stringResource(R.string.st_delete),
            doneDanger = true,
            onDone = {
                store(currentRules().filter { it.id != rule.id })
                pendingDelete = null
            },
        ) {
            Text(
                text = rule.pattern.ifBlank { "—" },
                style = EiMonoType.Code,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }

    if (confirmDeleteAuto) {
        EiConfirmDialog(
            title = stringResource(R.string.st_rx_delete_auto_title),
            message = stringResource(R.string.st_rx_delete_auto_desc_fmt, autoRules.size),
            confirmLabel = stringResource(R.string.st_delete),
            cancelLabel = stringResource(R.string.st_cancel),
            onConfirm = {
                store(currentRules().filterNot(::isAutoRule))
                confirmDeleteAuto = false
            },
            onDismiss = { confirmDeleteAuto = false },
        )
    }
}

@Composable
private fun RuleDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = EiSpace.S)
            .height(EiSize.Stroke)
            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
    )
}

@Composable
private fun applyToLabel(target: RegexRuleScope): String = stringResource(
    when (target) {
        RegexRuleScope.Both -> R.string.st_rx_scope_both
        RegexRuleScope.Original -> R.string.st_rx_scope_original
        RegexRuleScope.Translation -> R.string.st_rx_scope_translation
    },
)

@Composable
private fun applyToChipLabel(target: RegexRuleScope): String = stringResource(
    when (target) {
        RegexRuleScope.Both -> R.string.st_rx_apply_both
        RegexRuleScope.Original -> R.string.st_rx_apply_original
        RegexRuleScope.Translation -> R.string.st_rx_apply_translation
    },
)

// The sticky action bar: the one primary action pinned above the navigation
// inset, so a long rule list never hides it.
@Composable
private fun RegexBottomBar(
    addLabel: String,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(vertical = EiSpace.Xs),
    ) {
        EiCompactButton(
            label = addLabel,
            icon = Icons.Filled.Add,
            onClick = onAdd,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

// One rule: pattern + replacement above, controls below. Every control sits on
// a 48dp touch target and the fields stack when the system font is large.
private data class RuleFocus(val id: Long, val replacement: Boolean)

@Composable
private fun RegexRuleLine(
    rule: RegexRule,
    autoFocus: Boolean,
    /** A seeded term already has its pattern; put the caret in replacement. */
    focusReplacement: Boolean = false,
    stackFields: Boolean,
    onAutoFocusConsumed: () -> Unit,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMove: (Int) -> Unit,
    onToggleEnabled: () -> Unit,
    onPatternChange: (String) -> Unit,
    onReplacementChange: (String) -> Unit,
    onToggleWholeWords: () -> Unit,
    syntaxError: String?,
    duplicate: Boolean,
    glossaryTerm: GlossaryTerm?,
    onDelete: () -> Unit,
) {
    val extra = LocalEiExtraColors.current
    val patternFocus = remember { FocusRequester() }
    val replacementFocus = remember { FocusRequester() }
    val requester = remember { BringIntoViewRequester() }
    if (autoFocus) {
        // Let the new row be laid out before focusing and scrolling it clear
        // of the keyboard (same two-frame wait as the rest of the app).
        LaunchedEffect(rule.id) {
            withFrameNanos { }
            withFrameNanos { }
            // Clear the intent first: the focus request triggers a recomposition
            // that disposes this effect.
            onAutoFocusConsumed()
            try {
                (if (focusReplacement) replacementFocus else patternFocus).requestFocus()
                requester.bringIntoView()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: IllegalStateException) {
                // The row left composition mid-layout; nothing to focus.
            }
        }
    }
    val ink = if (rule.enabled) MaterialTheme.colorScheme.onSurface else extra.muted
    val auto = isAutoRule(rule)
    val enabledDescription = stringResource(R.string.st_rx_enabled)
    val wholeWordsDescription = stringResource(R.string.st_rx_whole_words)
    val moveUpDescription = stringResource(R.string.st_rx_move_up)
    val moveDownDescription = stringResource(R.string.st_rx_move_down)
    val deleteDescription = stringResource(R.string.st_delete)
    val patternField: @Composable (Modifier) -> Unit = { fieldModifier ->
        RuleField(
            value = rule.pattern,
            onValueChange = onPatternChange,
            placeholder = stringResource(R.string.st_rx_pattern),
            description = stringResource(R.string.st_rx_pattern),
            ink = ink,
            isError = syntaxError != null || duplicate,
            modifier = fieldModifier,
            focusRequester = patternFocus,
        )
    }
    val replacementField: @Composable (Modifier) -> Unit = { fieldModifier ->
        RuleField(
            value = rule.replacement,
            onValueChange = onReplacementChange,
            placeholder = stringResource(R.string.st_rx_replacement_empty),
            description = stringResource(R.string.st_rx_replacement),
            ink = ink,
            modifier = fieldModifier,
            focusRequester = replacementFocus,
        )
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(EiSpace.Xs),
        modifier = Modifier
            .fillMaxWidth()
            .bringIntoViewRequester(requester)
            .defaultMinSize(minHeight = EiSize.RowDense)
            .padding(horizontal = EiSpace.S, vertical = EiSpace.S),
    ) {
        if (stackFields) {
            Column(verticalArrangement = Arrangement.spacedBy(EiSpace.Xs)) {
                patternField(Modifier.fillMaxWidth())
                replacementField(Modifier.fillMaxWidth())
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(EiSpace.Xs)) {
                patternField(Modifier.weight(1f))
                replacementField(Modifier.weight(1f))
            }
        }
        if (auto || rule.description.isNotBlank()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(EiSpace.Xs),
            ) {
                if (auto) {
                    EiTag(
                        label = stringResource(R.string.st_rx_auto_badge),
                        emphasized = true,
                    )
                }
                Text(
                    // Legacy auto rules carry an internal English note; show
                    // the localized hint instead.
                    text = if (auto) stringResource(R.string.st_rx_auto_desc) else rule.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = extra.muted,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        if (syntaxError != null) {
            Text(
                text = "${stringResource(R.string.st_rx_error_syntax)}: $syntaxError",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        if (duplicate) {
            Text(
                text = stringResource(R.string.st_rx_error_duplicate),
                style = MaterialTheme.typography.bodySmall,
                color = extra.accent,
            )
        }
        if (glossaryTerm != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(EiSpace.Xs),
            ) {
                EiTag(
                    label = stringResource(R.string.st_rx_glossary_badge),
                    emphasized = true,
                )
                if (glossaryRuleConflicts(rule, glossaryTerm)) {
                    Text(
                        text = stringResource(
                            R.string.st_rx_glossary_conflict_fmt,
                            glossaryTerm.target.trim(),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = extra.accent,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(EiSpace.Xxs),
            modifier = Modifier.fillMaxWidth(),
        ) {
            EiSwitch(
                checked = rule.enabled,
                onCheckedChange = { onToggleEnabled() },
                modifier = Modifier.semantics { contentDescription = enabledDescription },
            )
            WholeWordsBadge(
                active = rule.wholeWords,
                contentDescription = wholeWordsDescription,
                onClick = onToggleWholeWords,
            )
            Spacer(Modifier.weight(1f))
            EiIconButton(
                icon = Icons.Filled.KeyboardArrowUp,
                contentDescription = moveUpDescription,
                onClick = { onMove(-1) },
                enabled = canMoveUp,
            )
            EiIconButton(
                icon = Icons.Filled.KeyboardArrowDown,
                contentDescription = moveDownDescription,
                onClick = { onMove(1) },
                enabled = canMoveDown,
            )
            EiIconButton(
                icon = Icons.Filled.Delete,
                contentDescription = deleteDescription,
                onClick = onDelete,
                tint = MaterialTheme.colorScheme.error,
            )
        }
    }
}

// Autosaving single-line regex field: the shared inline field keeps the row
// at one compact line while the caller owns the save policy.
@Composable
private fun RuleField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    description: String,
    ink: Color,
    isError: Boolean = false,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
) {
    EiInlineField(
        value = value,
        onValueChange = onValueChange,
        placeholder = placeholder,
        contentDescription = description,
        modifier = modifier,
        ink = ink,
        isError = isError,
        focusRequester = focusRequester,
    )
}

// The [W] legend made interactive: whole-word matching for one rule. A switch
// target so TalkBack announces the on/off state instead of a fake "selected".
@Composable
private fun WholeWordsBadge(
    active: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
) {
    val extra = LocalEiExtraColors.current
    val shape = RoundedCornerShape(EiRadius.Badge)
    Box(
        modifier = Modifier
            .size(EiSize.Touch)
            .clip(shape)
            .toggleable(value = active, role = Role.Switch, onValueChange = { onClick() })
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(EiSize.Chip)
                .clip(shape)
                .background(if (active) extra.accent.copy(alpha = 0.16f) else Color.Transparent)
                .border(
                    EiSize.Stroke,
                    if (active) extra.accent else MaterialTheme.colorScheme.outline,
                    shape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "W",
                style = EiMonoType.Label,
                color = if (active) extra.accent else extra.muted,
            )
        }
    }
}

// Same [W] face in the settings bar, with its label. Tapping flips every rule
// in the list; the active state means every rule matches whole words.
@Composable
private fun WholeWordsMaster(active: Boolean, onClick: () -> Unit) {
    val extra = LocalEiExtraColors.current
    val shape = RoundedCornerShape(EiRadius.Chip)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(EiSpace.Xs),
        modifier = Modifier
            .defaultMinSize(minHeight = EiSize.Touch)
            .clip(shape)
            .background(if (active) extra.accent.copy(alpha = 0.12f) else Color.Transparent)
            .border(
                EiSize.Stroke,
                if (active) extra.accent.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outline,
                shape,
            )
            .toggleable(value = active, role = Role.Switch, onValueChange = { onClick() })
            .padding(horizontal = EiSpace.S, vertical = EiSpace.Xs),
    ) {
        Text(
            text = "W",
            style = EiMonoType.Label,
            color = if (active) extra.onAccent else extra.muted,
            modifier = Modifier
                .clip(RoundedCornerShape(EiRadius.Badge))
                .background(
                    if (active) {
                        extra.accent
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                )
                .padding(horizontal = EiSpace.Xs, vertical = EiSpace.Xxs),
        )
        Text(
            text = stringResource(R.string.st_rx_whole_words),
            style = MaterialTheme.typography.labelSmall,
            color = if (active) MaterialTheme.colorScheme.onSurface else extra.muted,
        )
    }
}

@Composable
private fun RegexResultBlock(label: String, text: String) {
    val extra = LocalEiExtraColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = EiSpace.M),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = extra.muted,
        )
        Text(
            text = text.ifEmpty { "—" },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(top = EiSpace.Xxs),
        )
    }
}
