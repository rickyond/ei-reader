package dev.eireader.feature.reader

import dev.eireader.app.features.reader.document.ReadingAnchor

data class SavedReading(
    val anchor: ReadingAnchor?,
    val offsetPx: Int,
    val seq: Long,
    val updatedAt: Long,
)
