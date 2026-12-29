package dev.eireader.app.features.book.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import dev.eireader.app.R
import dev.eireader.uikit.EiCard
import dev.eireader.uikit.EiRadius
import dev.eireader.uikit.EiSize
import dev.eireader.uikit.EiSpace
import dev.eireader.uikit.LocalEiExtraColors
import dev.eireader.uikit.compactTouchTarget
import java.util.Locale

// ABOUT THIS STORY: ONE card — title + description line, hairline, then the
// synopsis (three lines max, inline "Read more" at the end of the third line,
// toggling in place). Same construction as the genre block of the header.
@Composable
internal fun AboutSection(
    description: String,
    translated: String? = null,
    translating: Boolean = false,
    onTranslate: (() -> Unit)? = null,
) {
    if (description.isBlank()) return
    val translation = translated?.takeIf { it.isNotBlank() }
    // The translation owns the card once it exists; the original stays one tap
    // away, the same deal the reader gives chapter text.
    var originalShown by remember(translation) { mutableStateOf(false) }
    val shown = translation?.takeIf { !originalShown } ?: description
    val synopsisTitle = stringResource(R.string.book_synopsis)
    val extra = LocalEiExtraColors.current
    EiCard {
        Text(
            text = remember(synopsisTitle) { synopsisTitle.uppercase(Locale.ROOT) },
            style = MaterialTheme.typography.labelSmall,
            color = extra.accent,
        )
        Spacer(modifier = Modifier.height(EiSpace.Xs))
        // Inline expander: "… Read more" / "Read less" lives inside the
        // paragraph like the reader's own toggle, with no tiny corner chip.
        ExpandableBody(text = shown, collapsedLines = 3)
        if (translation != null || onTranslate != null) {
            Spacer(modifier = Modifier.height(EiSpace.Xs))
            val label = when {
                translation == null -> R.string.book_translate_synopsis
                originalShown -> R.string.book_synopsis_translation
                else -> R.string.book_synopsis_original
            }
            val click: (() -> Unit)? = when {
                translation == null -> onTranslate?.takeIf { !translating }
                originalShown -> ({ originalShown = false })
                else -> ({ originalShown = true })
            }
            Text(
                text = stringResource(label),
                style = MaterialTheme.typography.labelSmall,
                color = if (click != null) extra.accent else extra.muted,
                modifier = Modifier
                    .clip(RoundedCornerShape(EiRadius.Cover))
                    .clickable(enabled = click != null, role = Role.Button) { click?.invoke() }
                    .compactTouchTarget(EiSize.Touch)
                    .padding(EiSpace.Xs),
            )
        }
    }
}

// Shared inline expander (About). The toggle is part of the
// text itself, never a sibling in a Row: a sibling stole its width from the
// paragraph, so an expanded text stopped short of the card edge and left a
// void next to the toggle.
//   collapsed: the text is cut so that "… Read more" ends exactly the last
//              allowed line (measured with the real width + style, so it also
//              holds for long words, CJK without spaces and big font scales);
//   expanded:  the full text at the full width, "Read less" trails the last
//              line inline.
// A text that fits in N lines gets no toggle at all.
@Composable
internal fun ExpandableBody(text: String, collapsedLines: Int) {
    val style = MaterialTheme.typography.bodyMedium
    val ink = MaterialTheme.colorScheme.onSurface
    val accent = LocalEiExtraColors.current.accent
    val measurer = rememberTextMeasurer()
    var expanded by remember(text) { mutableStateOf(false) }
    val more = stringResource(R.string.book_read_more)
    val less = stringResource(R.string.book_read_less)
    val linkLook = remember(accent) {
        TextLinkStyles(style = SpanStyle(color = accent, fontWeight = FontWeight.Medium))
    }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth().animateContentSize()) {
        val widthPx = constraints.maxWidth
        val shown: AnnotatedString = remember(text, expanded, widthPx, style, more, less, linkLook) {
            val layout = measurer.measure(
                text = AnnotatedString(text),
                style = style,
                constraints = Constraints(maxWidth = widthPx),
            )
            when {
                layout.lineCount <= collapsedLines -> AnnotatedString(text)
                expanded -> buildAnnotatedString {
                    append(text.trimEnd())
                    append("  ")
                    withLink(
                        LinkAnnotation.Clickable(tag = "less", styles = linkLook) {
                            expanded = false
                        },
                    ) { append(less) }
                }
                else -> {
                    val lastLineStart = layout.getLineStart(collapsedLines - 1)
                    var low = lastLineStart
                    var high = layout.getLineEnd(collapsedLines - 1, visibleEnd = true)
                    fun candidate(end: Int) = buildAnnotatedString {
                        append(text.substring(0, end).trimEnd())
                        append("… ")
                        withStyle(linkLook.style!!) { append(more) }
                    }
                    // Largest cut whose "… Read more" still fits the allowed lines.
                    while (low < high) {
                        val mid = (low + high + 1) / 2
                        val lines = measurer.measure(
                            text = candidate(mid),
                            style = style,
                            constraints = Constraints(maxWidth = widthPx),
                        ).lineCount
                        if (lines <= collapsedLines) low = mid else high = mid - 1
                    }
                    // Prefer a word boundary when the last line has one.
                    val head = text.substring(0, low)
                    val space = head.lastIndexOfAny(charArrayOf(' ', '\n'))
                    val end = if (space > lastLineStart) space else low
                    buildAnnotatedString {
                        append(text.substring(0, end).trimEnd())
                        append("… ")
                        withLink(
                            LinkAnnotation.Clickable(tag = "more", styles = linkLook) {
                                expanded = true
                            },
                        ) { append(more) }
                    }
                }
            }
        }
        Text(
            text = shown,
            style = style,
            color = ink,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
