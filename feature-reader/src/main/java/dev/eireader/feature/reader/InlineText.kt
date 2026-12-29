package dev.eireader.feature.reader

import dev.eireader.app.features.reader.document.InlineMarkup
import dev.eireader.app.features.reader.document.MarkupText

/** Parses translated inline markup; legacy plain text skips the parser. */
internal fun parseInlineMarkup(marked: String): MarkupText =
    if ('<' in marked || '&' in marked) InlineMarkup.parse(marked) else MarkupText(marked, emptyList())

/** Plain text of translated inline markup for TTS, offsets, pairing and slicing. */
internal fun inlinePlainText(marked: String): String =
    if ('<' in marked || '&' in marked) InlineMarkup.strip(marked) else marked
