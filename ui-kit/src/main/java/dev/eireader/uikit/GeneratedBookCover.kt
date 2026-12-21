package dev.eireader.uikit

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

internal const val generatedCoverDefaultHue = 30f

// Deterministic hue per title: same book keeps the same generated cover
// palette across screens and restarts without storing anything.
internal fun generatedCoverHue(title: String): Float {
    val trimmed = title.trim()
    if (trimmed.isEmpty()) return generatedCoverDefaultHue
    var hash = 0
    for (ch in trimmed) hash = 31 * hash + ch.code
    return ((hash and 0x7fffffff) % 360).toFloat()
}

// Typographic fallback cover for books without art (local imports, failed
// remote covers, fakes): tinted gradient + title + author instead of a lone
// initial letter. Theme-aware lightness keeps the ink readable on light and
// dark surfaces; tiny slots drop to a single initial and the whole cover is
// decorative for TalkBack because the card already reads title/author.
@Composable
fun GeneratedBookCover(
    title: String,
    author: String?,
    modifier: Modifier = Modifier,
) {
    val label = title.trim().ifEmpty { "?" }
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val hue = generatedCoverHue(title)
    val top = Color.hsl(hue, if (dark) 0.30f else 0.26f, if (dark) 0.26f else 0.88f)
    val bottom = Color.hsl((hue + 18f) % 360f, if (dark) 0.34f else 0.30f, if (dark) 0.17f else 0.80f)
    val ink = Color.hsl(hue, 0.22f, if (dark) 0.90f else 0.16f)
    val rule = Color.hsl((hue + 30f) % 360f, 0.45f, if (dark) 0.62f else 0.45f)
    Box(
        modifier = modifier
            .background(Brush.verticalGradient(listOf(top, bottom)))
            .clearAndSetSemantics {},
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize().padding(EiSpace.Xxs),
            contentAlignment = Alignment.Center,
        ) {
            val tiny = maxWidth < 64.dp || maxHeight < 64.dp
            val roomy = maxWidth >= 150.dp && maxHeight >= 110.dp
            if (tiny) {
                Text(
                    text = label.first().uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = ink,
                    maxLines = 1,
                )
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (roomy) {
                        Box(
                            modifier = Modifier
                                .width(20.dp)
                                .height(2.dp)
                                .background(rule, RoundedCornerShape(EiRadius.Split)),
                        )
                        Spacer(modifier = Modifier.height(EiSpace.S))
                    }
                    Text(
                        text = label,
                        style = if (roomy) {
                            MaterialTheme.typography.titleMedium
                        } else {
                            MaterialTheme.typography.titleSmall
                        },
                        fontWeight = FontWeight.SemiBold,
                        color = ink,
                        textAlign = TextAlign.Center,
                        maxLines = if (roomy) 3 else 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val authorLabel = author?.trim().orEmpty()
                    if (roomy && authorLabel.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(EiSpace.Xs))
                        Text(
                            text = authorLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = ink.copy(alpha = 0.72f),
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
