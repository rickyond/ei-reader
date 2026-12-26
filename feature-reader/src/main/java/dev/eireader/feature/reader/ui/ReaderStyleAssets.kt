package dev.eireader.feature.reader.ui

import dev.eireader.feature.reader.ReaderStyle
import dev.eireader.feature.reader.api.ReaderAssetPort

/**
 * Tracks asset files imported while a style draft is being edited. A host calls
 * [releaseUnreferenced] once the draft is persisted, or [discardAll] when the
 * draft is cancelled, so replaced imports never leak and saved styles never
 * point at a deleted file.
 */
class ReaderStyleAssetTracker {
    private val fonts = mutableSetOf<String>()
    private val backgrounds = mutableSetOf<String>()

    fun trackFont(path: String?) {
        path?.takeIf { it.isNotBlank() }?.let(fonts::add)
    }

    fun trackBackground(path: String?) {
        path?.takeIf { it.isNotBlank() }?.let(backgrounds::add)
    }

    /** Deletes drafted files [style] does not use, then forgets every tracked path. */
    fun releaseUnreferenced(style: ReaderStyle, assets: ReaderAssetPort) {
        val keepFont = style.customFontPath
        val keepBackground = style.backgroundImagePath
        fonts.filter { it != keepFont }.forEach { assets.deleteFont(it) }
        backgrounds.filter { it != keepBackground }.forEach { assets.deleteBackground(it) }
        fonts.clear()
        backgrounds.clear()
    }

    /** Deletes every file imported by a cancelled draft. */
    fun discardAll(assets: ReaderAssetPort) {
        fonts.forEach { assets.deleteFont(it) }
        backgrounds.forEach { assets.deleteBackground(it) }
        fonts.clear()
        backgrounds.clear()
    }
}

/**
 * Runs one picker import and hands the created path to [onImported] before any
 * suspension point. If the handoff fails, the new file is deleted instead of
 * leaking untracked; cancellation is rethrown so the caller can stop quietly.
 */
suspend fun <T : Any> importReaderAsset(
    import: suspend () -> T?,
    pathOf: (T) -> String,
    onImported: (String) -> Unit,
    delete: (String?) -> Unit,
): T? {
    var owned: T? = null
    try {
        val asset = import()
        owned = asset
        if (asset != null) {
            onImported(pathOf(asset))
            owned = null
        }
        return asset
    } finally {
        owned?.let { delete(pathOf(it)) }
    }
}

/** Deletes the persisted assets a committed style no longer references. */
fun releaseReplacedStyleAssets(
    previous: ReaderStyle,
    next: ReaderStyle,
    assets: ReaderAssetPort,
) {
    if (previous.customFontPath != null && previous.customFontPath != next.customFontPath) {
        assets.deleteFont(previous.customFontPath)
    }
    if (previous.backgroundImagePath != null &&
        previous.backgroundImagePath != next.backgroundImagePath
    ) {
        assets.deleteBackground(previous.backgroundImagePath)
    }
}
