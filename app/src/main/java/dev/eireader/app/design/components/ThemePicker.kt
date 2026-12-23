package dev.eireader.app.design.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.eireader.uikit.EiMedia
import dev.eireader.uikit.R as UiKitR
import dev.eireader.uikit.LocalEiExtraColors
import dev.eireader.uikit.AppBottomSheet
import dev.eireader.uikit.EiRadius
import dev.eireader.uikit.EiSize
import dev.eireader.uikit.EiSpace
import dev.eireader.uikit.ChipOption
import dev.eireader.uikit.ChipRow
import dev.eireader.app.design.PresetBackground
import dev.eireader.app.design.PresetRefreshResult
import dev.eireader.app.design.dedupeBackgroundPaths
import dev.eireader.app.design.dedupePresets
import dev.eireader.app.design.applyPreset
import dev.eireader.app.design.bgLabelRevision
import dev.eireader.app.design.loadBgNames
import dev.eireader.app.design.loadCachedPresetBackgrounds
import dev.eireader.app.design.presetFile
import dev.eireader.app.design.BackgroundImportFailure
import dev.eireader.app.design.BackgroundImportResult
import dev.eireader.app.design.normalizeBackgroundUrl
import dev.eireader.app.design.refreshPresetBackgrounds
import dev.eireader.app.design.rememberCachedPresetPreview
import dev.eireader.uikit.EiTheme
import dev.eireader.uikit.ThemeMode
import dev.eireader.app.design.importBackground
import dev.eireader.app.design.invalidatePresetCaches
import dev.eireader.app.design.rememberBackgroundBitmap
import dev.eireader.uikit.hint
import dev.eireader.uikit.title
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import dev.eireader.uikit.EiTextField
import dev.eireader.uikit.EiButton
import dev.eireader.uikit.EiButtonStyle
import dev.eireader.uikit.EiSpinner

// Rail 1: every palette theme (EI originals + NoveLA mirrors). Rail 2: the
// ready-made backgrounds listed from the app's GitHub folder (BackgroundPresets.kt);
// tapping one downloads it into app storage and makes it the active
// background. Rail 3 holds the user's own backgrounds: a "+" tile to add one (file or link) followed by
// every saved picture, each with a small cross to delete it. Pictures are
// stored in app storage and de-duplicated (see ThemeStorage.kt).
// System first: it is the common default, so it must not sit at the far end
// of a 24-tile rail. Atelier leads the palette themes; Custom lives in the
// background rails.
private val ClassicThemes = listOf(ThemeMode.System) +
    ThemeMode.entries.filter { it != ThemeMode.Custom && it != ThemeMode.System }

// Theme filters split the 24-tile rail into short, purposeful rows.
private enum class ThemeFilter(val labelRes: Int) {
    All(UiKitR.string.theme_filter_all),
    System(UiKitR.string.theme_filter_system),
    Light(UiKitR.string.theme_filter_light),
    Dark(UiKitR.string.theme_filter_dark),
    Colorful(UiKitR.string.theme_filter_colorful),
}

private val LightThemes = setOf(ThemeMode.Paper, ThemeMode.Sepia)
private val NeutralDarkThemes = setOf(
    ThemeMode.Night,
    ThemeMode.Nord,
    ThemeMode.Tachiyomi,
    ThemeMode.Monochrome,
    ThemeMode.YinYang,
)
private val SystemThemes = setOf(ThemeMode.System, ThemeMode.Atelier)

private fun ThemeMode.matches(filter: ThemeFilter): Boolean = when (filter) {
    ThemeFilter.All -> true
    ThemeFilter.System -> this in SystemThemes
    ThemeFilter.Light -> this in LightThemes
    ThemeFilter.Dark -> this in NeutralDarkThemes
    ThemeFilter.Colorful -> this != ThemeMode.Custom &&
        this !in SystemThemes && this !in LightThemes && this !in NeutralDarkThemes
}

// Shared between the theme card and the background card so picking a theme
// still cancels a preset download that would otherwise flip the selection.
@Stable
class ThemePickerController {
    internal var presetJob: Job? = null
    internal var onPresetCancelled: (() -> Unit)? = null

    fun cancelPendingPreset() {
        presetJob?.cancel()
        presetJob = null
        onPresetCancelled?.invoke()
    }
}

@Composable
fun rememberThemePickerController(): ThemePickerController = remember { ThemePickerController() }

// Theme card: a filterable rail of palette themes, each with a live
// mini-library preview in its own palette, plus the active theme hint.
@Composable
fun ThemePickerRail(
    selected: ThemeMode,
    controller: ThemePickerController,
    onSelect: (ThemeMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    var filter by remember { mutableStateOf(ThemeFilter.All) }
    val visibleThemes = remember(filter) {
        ClassicThemes.filter { it.matches(filter) }
    }
    val filters = ThemeFilter.entries.map { ChipOption(it.name, stringResource(it.labelRes)) }

    // The rail opens on the active tile: first placement jumps, later
    // selection or filter changes animate.
    val themeState = rememberLazyListState()
    var themeScrolled by remember { mutableStateOf(false) }
    val activeThemeIndex = visibleThemes.indexOf(selected)
    LaunchedEffect(filter, activeThemeIndex) {
        if (activeThemeIndex < 0) return@LaunchedEffect
        if (themeScrolled) themeState.animateScrollToItem(activeThemeIndex) else {
            themeState.scrollToItem(activeThemeIndex)
            themeScrolled = true
        }
    }

    // A theme tap wins over a preset still downloading: cancel it so its late
    // completion cannot flip the selection to Custom.
    fun selectTheme(mode: ThemeMode) {
        controller.cancelPendingPreset()
        onSelect(mode)
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(UiKitR.string.theme_rail_classic),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(EiSpace.S))
        ChipRow(
            options = filters,
            selectedIds = setOf(filter.name),
            onToggle = { id -> filter = ThemeFilter.valueOf(id) },
            contentPadding = PaddingValues(0.dp),
        )
        Spacer(modifier = Modifier.height(EiSpace.S))
        LazyRow(
            state = themeState,
            modifier = Modifier.selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(EiSpace.M),
        ) {
            items(visibleThemes, key = { it.name }) { mode ->
                ThemeTile(
                    mode = mode,
                    selected = mode == selected,
                    onClick = { selectTheme(mode) },
                )
            }
        }
        Spacer(modifier = Modifier.height(EiSpace.Xs))
        Text(
            text = selected.hint(),
            style = MaterialTheme.typography.bodySmall,
            color = LocalEiExtraColors.current.muted,
        )
    }
}

// Background card: ready-made pictures from GitHub plus the user's own saved
// backgrounds. Presets are applied in place; user pictures live in app
// storage and are de-duplicated (see ThemeStorage.kt).
@Composable
fun BackgroundPickerRails(
    selected: ThemeMode,
    customBg: String?,
    bgLibrary: List<String>,
    controller: ThemePickerController,
    onSelect: (ThemeMode) -> Unit,
    onCustomBg: (String?) -> Unit,
    onRemoveBg: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var addOpen by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<String?>(null) }

    // Ready-made backgrounds from GitHub: null = cached list still reading,
    // empty = nothing cached and the last refresh failed. Opening reads the
    // cache only; "Refresh all" fetches the listing and every picture (with
    // progress and Cancel), a tile tap downloads just that one missing picture.
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var presets by remember { mutableStateOf<List<PresetBackground>?>(null) }
    var refreshing by remember { mutableStateOf(false) }
    var refreshProgress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var refreshResult by remember { mutableStateOf<PresetRefreshResult?>(null) }
    var importingUrl by remember { mutableStateOf<String?>(null) }
    var refreshJob by remember { mutableStateOf<Job?>(null) }
    var refreshToken by remember { mutableIntStateOf(0) }
    var importFailed by remember { mutableStateOf(false) }
    var previewRevision by remember { mutableIntStateOf(0) }

    DisposableEffect(controller) {
        controller.onPresetCancelled = {
            importingUrl = null
            importFailed = false
        }
        onDispose {
            controller.presetJob?.cancel()
            controller.presetJob = null
            controller.onPresetCancelled = null
        }
    }

    val presetState = rememberLazyListState()
    val bgState = rememberLazyListState()
    var presetScrolled by remember { mutableStateOf(false) }
    var bgScrolled by remember { mutableStateOf(false) }
    val presetList = presets?.let(::dedupePresets)
    val backgrounds = remember(bgLibrary) { dedupeBackgroundPaths(bgLibrary) }
    val labelRevision by bgLabelRevision.collectAsState()
    var bgNames by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    LaunchedEffect(bgLibrary, labelRevision) {
        bgNames = withContext(Dispatchers.IO) { loadBgNames(context) }
    }
    val activePresetIndex = remember(presets, customBg, selected) {
        if (selected != ThemeMode.Custom || customBg == null) {
            -1
        } else {
            presets?.let(::dedupePresets)
                ?.indexOfFirst { presetFile(context, it).absolutePath == customBg }
                ?: -1
        }
    }
    val activeBgIndex = remember(backgrounds, customBg, selected) {
        if (selected != ThemeMode.Custom || customBg == null) {
            -1
        } else {
            backgrounds.indexOf(customBg).takeIf { it >= 0 }?.plus(1) ?: -1
        }
    }
    LaunchedEffect(activePresetIndex) {
        if (activePresetIndex < 0) return@LaunchedEffect
        if (presetScrolled) presetState.animateScrollToItem(activePresetIndex) else {
            presetState.scrollToItem(activePresetIndex)
            presetScrolled = true
        }
    }
    LaunchedEffect(activeBgIndex) {
        if (activeBgIndex < 0) return@LaunchedEffect
        if (bgScrolled) bgState.animateScrollToItem(activeBgIndex) else {
            bgState.scrollToItem(activeBgIndex)
            bgScrolled = true
        }
    }

    LaunchedEffect(Unit) {
        presets = loadCachedPresetBackgrounds(context)
    }

    fun startRefresh() {
        if (refreshing) return
        val token = refreshToken + 1
        refreshToken = token
        refreshing = true
        importFailed = false
        refreshResult = null
        refreshProgress = null
        refreshJob = scope.launch {
            try {
                val result = refreshPresetBackgrounds(context) { done, total ->
                    scope.launch {
                        if (refreshToken == token && refreshing) {
                            refreshProgress = done to total
                        }
                    }
                }
                if (refreshToken == token) {
                    presets = result.presets
                    refreshResult = result
                    previewRevision++
                }
            } catch (_: CancellationException) {
                // Cancelled by the user: keep the cached list and status clean.
            } finally {
                if (refreshToken == token) {
                    refreshing = false
                    refreshProgress = null
                    refreshJob = null
                }
            }
        }
    }

    fun cancelRefresh() {
        refreshToken++
        refreshJob?.cancel()
        refreshJob = null
        refreshing = false
        refreshProgress = null
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(UiKitR.string.theme_rail_presets),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            if (refreshing) {
                EiSpinner(
                    strokeWidth = EiSize.Stroke * 2,
                    color = LocalEiExtraColors.current.accent,
                    modifier = Modifier.size(EiSize.Indicator),
                )
                EiButton(style = EiButtonStyle.Text, onClick = { cancelRefresh() }) {
                    Text(text = stringResource(UiKitR.string.theme_presets_cancel))
                }
            } else {
                EiButton(style = EiButtonStyle.Text, onClick = { startRefresh() }) {
                    Text(text = stringResource(UiKitR.string.theme_presets_refresh))
                }
            }
        }
        if (refreshing) {
            val progress = refreshProgress
            Text(
                text = if (progress != null) {
                    stringResource(UiKitR.string.theme_presets_progress_fmt, progress.first, progress.second)
                } else {
                    stringResource(UiKitR.string.theme_presets_updating)
                },
                style = MaterialTheme.typography.bodySmall,
                color = LocalEiExtraColors.current.muted,
            )
        }
        Spacer(modifier = Modifier.height(EiSpace.Xs))
        when {
            presetList == null -> LazyRow(horizontalArrangement = Arrangement.spacedBy(EiSpace.M)) {
                items(3) { PresetPlaceholderTile() }
            }
            presetList.isEmpty() -> Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(UiKitR.string.theme_presets_failed),
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalEiExtraColors.current.muted,
                    modifier = Modifier.weight(1f),
                )
                EiButton(style = EiButtonStyle.Text, onClick = { startRefresh() }, enabled = !refreshing) {
                    Text(text = stringResource(UiKitR.string.theme_presets_retry))
                }
            }
            else -> LazyRow(
                state = presetState,
                modifier = Modifier.selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(EiSpace.M),
            ) {
                itemsIndexed(presetList, key = { _, preset -> preset.url }) { index, preset ->
                    PresetTile(
                        preset = preset,
                        label = stringResource(UiKitR.string.theme_preset_item_fmt, index + 1),
                        previewRevision = previewRevision,
                        activeSavedPath = if (selected == ThemeMode.Custom) customBg else null,
                        busy = importingUrl == preset.url,
                        onClick = {
                            if (importingUrl != null) return@PresetTile
                            controller.presetJob?.cancel()
                            importingUrl = preset.url
                            importFailed = false
                            controller.presetJob = scope.launch {
                                // Applied in place; never copied into bgLibrary.
                                val local = applyPreset(context, preset)
                                importingUrl = null
                                if (local != null) {
                                    // The file may have just been (re)written: drop
                                    // the stale decodes before the revision bump.
                                    invalidatePresetCaches(local)
                                    previewRevision++
                                    onCustomBg(local)
                                    onSelect(ThemeMode.Custom)
                                } else {
                                    importFailed = true
                                }
                            }
                        },
                    )
                }
            }
        }
        if (importFailed) {
            Spacer(modifier = Modifier.height(EiSpace.Xs))
            Text(
                text = stringResource(UiKitR.string.theme_preset_download_failed),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        val refreshed = refreshResult
        if (refreshed != null && !presetList.isNullOrEmpty()) {
            Spacer(modifier = Modifier.height(EiSpace.Xs))
            Text(
                text = if (refreshed.listingFetched) {
                    stringResource(
                        UiKitR.string.theme_presets_downloaded_fmt,
                        refreshed.downloaded + refreshed.skipped,
                        refreshed.presets.size,
                    )
                } else {
                    stringResource(UiKitR.string.theme_presets_failed)
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (!refreshed.listingFetched || refreshed.failed > 0) {
                    MaterialTheme.colorScheme.error
                } else {
                    LocalEiExtraColors.current.muted
                },
            )
        }
        Spacer(modifier = Modifier.height(EiSpace.L))
        Text(
            text = stringResource(UiKitR.string.theme_rail_background),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(EiSpace.S))
        LazyRow(
            state = bgState,
            modifier = Modifier.selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(EiSpace.M),
        ) {
            item(key = "add-bg") {
                AddBackgroundTile(onClick = { addOpen = true })
            }
            itemsIndexed(backgrounds, key = { _, source -> source }) { index, source ->
                BackgroundTile(
                    source = source,
                    label = bgNames[source]?.takeIf { it.isNotBlank() }
                        ?: stringResource(UiKitR.string.theme_custom_item_fmt, index + 1),
                    selected = selected == ThemeMode.Custom && source == customBg,
                    onClick = {
                        onCustomBg(source)
                        controller.cancelPendingPreset()
                        onSelect(ThemeMode.Custom)
                    },
                    onRemove = { pendingDelete = source },
                )
            }
        }
    }
    if (addOpen) {
        AddBackgroundSheet(
            onClose = { addOpen = false },
            onPick = {
                onCustomBg(it)
                controller.cancelPendingPreset()
                onSelect(ThemeMode.Custom)
                addOpen = false
            },
        )
    }
    pendingDelete?.let { source ->
        AppBottomSheet(
            title = stringResource(UiKitR.string.theme_bg_delete_title),
            description = stringResource(UiKitR.string.theme_bg_delete_desc),
            onClose = { pendingDelete = null },
            doneLabel = stringResource(UiKitR.string.theme_bg_delete),
            doneDanger = true,
            onDone = {
                onRemoveBg(source)
                pendingDelete = null
            },
        ) {}
    }
}

// Tile: live mini-library preview in the theme's own palette + localized
// name; selected tile gets the accent ring. No Color() literals anywhere —
// the preview reads the nested theme's scheme and extra tokens only.
@Composable
private fun ThemeTile(
    mode: ThemeMode,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val ring = LocalEiExtraColors.current.accent
    Column(
        modifier = Modifier
            .width(132.dp)
            .clip(RoundedCornerShape(EiRadius.Control))
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) {
                    ring
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                },
                shape = RoundedCornerShape(EiRadius.Control),
            )
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        EiTheme(mode = mode) {
            MiniLibrary()
        }
        Spacer(modifier = Modifier.height(EiSpace.Xs))
        Text(
            text = mode.title(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// Two abstract mini cards in the preview theme: cover block + title bar +
// gold progress bar. Same visual language as LibraryCard, zero literals.
@Composable
private fun MiniLibrary() {
    val extra = LocalEiExtraColors.current
    Surface(
        shape = RoundedCornerShape(EiRadius.Chip),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Row(
            modifier = Modifier.padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            repeat(2) {
                Column(
                    modifier = Modifier.width(52.dp),
                    horizontalAlignment = Alignment.Start,
                ) {
                    Box(
                        modifier = Modifier
                            .width(52.dp)
                            .height(58.dp)
                            .clip(RoundedCornerShape(EiRadius.Badge))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    ) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(4.dp)
                                .size(width = 18.dp, height = 8.dp)
                                .clip(RoundedCornerShape(EiRadius.Split))
                                .background(extra.accent),
                        )
                    }
                    Spacer(modifier = Modifier.height(EiSpace.Xs))
                    Box(
                        modifier = Modifier
                            .width(44.dp)
                            .height(5.dp)
                            .clip(RoundedCornerShape(EiRadius.Split))
                            .background(
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                            ),
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .width(52.dp)
                            .height(3.dp)
                            .clip(RoundedCornerShape(EiRadius.Split))
                            .background(
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f),
                            ),
                    ) {
                        Box(
                            modifier = Modifier
                                .width(30.dp)
                                .height(3.dp)
                                .clip(RoundedCornerShape(EiRadius.Split))
                                .background(extra.accent),
                        )
                    }
                }
            }
        }
    }
}

// "+" tile that opens the add-background sheet.
@Composable
private fun AddBackgroundTile(onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(132.dp)
            .clip(RoundedCornerShape(EiRadius.Control))
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(EiRadius.Control),
            )
            .clickable(role = Role.Button, onClick = onClick)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .width(116.dp)
                .height(104.dp)
                .clip(RoundedCornerShape(EiRadius.Chip))
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outline,
                    shape = RoundedCornerShape(EiRadius.Chip),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "+",
                style = MaterialTheme.typography.displaySmall,
                color = LocalEiExtraColors.current.muted,
            )
        }
        Spacer(modifier = Modifier.height(EiSpace.S))
        Text(
            text = stringResource(UiKitR.string.theme_custom_add),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// A saved background: the picture itself as the preview, accent ring when it
// is the active one, a small cross in the corner to delete it. The cross has
// a 40dp hit box over a 24dp scrim disc so it reads on any picture.
@Composable
private fun BackgroundTile(
    source: String,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit,
) {
    val ring = LocalEiExtraColors.current.accent
    // A 132dp tile never needs the full-screen decode.
    val bitmap = rememberBackgroundBitmap(source, maxSide = 512)
    Column(
        modifier = Modifier
            .width(132.dp)
            .clip(RoundedCornerShape(EiRadius.Control))
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) ring else MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(EiRadius.Control),
            )
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .width(116.dp)
                .height(104.dp)
                .clip(RoundedCornerShape(EiRadius.Chip))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(EiSize.Touch)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onRemove),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .background(EiMedia.Scrim.copy(alpha = 0.66f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(UiKitR.string.theme_bg_delete),
                        tint = EiMedia.Ink,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(EiSpace.S))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// Ready-made background tile: the preset label while nothing is cached, the
// already-downloaded picture when it exists (local read only), a progress ring
// while it is being applied. Accent ring when it is the active background
// (matched by the in-place preset path). No delete cross — a preset stays in
// its own folder and never joins "My backgrounds".
@Composable
private fun PresetTile(
    preset: PresetBackground,
    label: String,
    previewRevision: Int,
    activeSavedPath: String?,
    busy: Boolean,
    onClick: () -> Unit,
) {
    val ring = LocalEiExtraColors.current.accent
    val preview = rememberCachedPresetPreview(preset, previewRevision)
    val selected = preview != null && preview.savedPath == activeSavedPath
    Column(
        modifier = Modifier
            .width(132.dp)
            .clip(RoundedCornerShape(EiRadius.Control))
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) ring else MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(EiRadius.Control),
            )
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(EiSpace.S),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .width(116.dp)
                .height(104.dp)
                .clip(RoundedCornerShape(EiRadius.Chip))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            if (preview != null) {
                Image(
                    bitmap = preview.thumb,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                // Text-only placeholder: no source/plugin icon.
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = LocalEiExtraColors.current.muted,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = EiSpace.Xs),
                )
            }
            if (busy) {
                EiSpinner(
                    strokeWidth = 2.dp,
                    color = ring,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(EiSpace.Xs))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// Same footprint as PresetTile while the folder listing loads, so the rail
// does not jump when the pictures arrive.
@Composable
private fun PresetPlaceholderTile() {
    Column(
        modifier = Modifier
            .width(132.dp)
            .clip(RoundedCornerShape(EiRadius.Control))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(EiRadius.Control))
            .padding(EiSpace.S),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .width(116.dp)
                .height(104.dp)
                .clip(RoundedCornerShape(EiRadius.Chip))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        )
        Spacer(modifier = Modifier.height(EiSpace.Xs))
        Spacer(modifier = Modifier.height(17.dp))
    }
}

// File (SAF image picker) or link (http/https). The picture is copied into
// app storage first (importBackground): unreadable files, dead links and
// non-images are refused with a toast instead of being set as the theme.
@Composable
private fun AddBackgroundSheet(
    onClose: () -> Unit,
    onPick: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var link by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<BackgroundImportFailure?>(null) }

    fun startImport(raw: String) {
        if (busy) return
        val source = normalizeBackgroundUrl(raw)
        if (source == null) {
            error = BackgroundImportFailure.InvalidScheme
            return
        }
        error = null
        busy = true
        scope.launch {
            val result = importBackground(context, source)
            busy = false
            when (result) {
                is BackgroundImportResult.Success -> onPick(result.path)
                is BackgroundImportResult.Failure -> error = result.reason
            }
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) startImport(uri.toString()) }

    AppBottomSheet(
        title = stringResource(UiKitR.string.theme_custom_bg),
        description = stringResource(UiKitR.string.theme_custom_desc),
        onClose = onClose,
        doneLabel = stringResource(UiKitR.string.theme_custom_ok),
        doneEnabled = !busy && link.isNotBlank(),
        doneBusy = busy,
        onDone = { startImport(link) },
    ) {
        EiTextField(
            value = link,
            onValueChange = {
                link = it
                error = null
            },
            placeholder = stringResource(UiKitR.string.theme_custom_link_hint),
            singleLine = true,
            enabled = !busy,
            isError = error != null,
            supportingText = error?.let { stringResource(it.messageRes()) },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(12.dp))
        EiButton(
            style = EiButtonStyle.Secondary,
            onClick = { filePicker.launch(arrayOf("image/*")) },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(text = stringResource(UiKitR.string.theme_custom_file))
        }
        Spacer(modifier = Modifier.height(4.dp))
    }
}

private fun BackgroundImportFailure.messageRes(): Int = when (this) {
    BackgroundImportFailure.InvalidScheme -> UiKitR.string.theme_custom_err_link
    BackgroundImportFailure.Unreadable -> UiKitR.string.theme_custom_err_fetch
    BackgroundImportFailure.StoreFailed -> UiKitR.string.theme_custom_failed
    BackgroundImportFailure.TooLarge -> UiKitR.string.theme_custom_err_size
    BackgroundImportFailure.NotAnImage -> UiKitR.string.theme_custom_err_image
}
