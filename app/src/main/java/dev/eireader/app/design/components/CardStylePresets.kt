package dev.eireader.app.design.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.eireader.app.R
import dev.eireader.app.features.library.domain.CardStyle
import dev.eireader.uikit.EiCardPreset

// One mapping shared by the library card, the picker, Settings and the
// dashboard. Legacy persisted values stay readable; Share is no longer a
// selectable preset (it was the flat twin of Mat).
internal val GridStyles = listOf(
    CardStyle.Mat,
    CardStyle.Above,
    CardStyle.OnCover,
    CardStyle.OnCoverAbove,
    CardStyle.ProgressAbove,
)

internal fun CardStyle.toPreset(): EiCardPreset = when (this) {
    CardStyle.Mat -> EiCardPreset.Mat
    CardStyle.Above -> EiCardPreset.Above
    CardStyle.OnCover -> EiCardPreset.OnCover
    CardStyle.OnCoverAbove -> EiCardPreset.OnCoverAbove
    CardStyle.ProgressAbove -> EiCardPreset.ProgressAbove
    // Legacy persisted values, kept readable for backup/restore.
    CardStyle.CoverTitle -> EiCardPreset.OnCover
    CardStyle.BelowCover -> EiCardPreset.Mat
    CardStyle.Stats -> EiCardPreset.ProgressAbove
    CardStyle.Share -> EiCardPreset.Mat
    CardStyle.Horizontal -> EiCardPreset.List
}

@Composable
fun cardStyleLabel(style: CardStyle): String = stringResource(
    when (style) {
        CardStyle.Above -> R.string.card_style_above
        CardStyle.Share -> R.string.card_style_share
        CardStyle.OnCover, CardStyle.CoverTitle -> R.string.card_style_on_cover
        CardStyle.OnCoverAbove -> R.string.card_style_on_cover_above
        CardStyle.ProgressAbove, CardStyle.Stats -> R.string.card_style_progress_above
        CardStyle.Horizontal -> R.string.card_style_list
        CardStyle.Mat, CardStyle.BelowCover -> R.string.card_style_mat
    },
)

// The list layout is not a grid choice; it always renders CardStyle.Horizontal.
internal fun CardStyle.isGridPreset(): Boolean = this != CardStyle.Horizontal
