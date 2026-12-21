package dev.eireader.app.features.library.ui

import org.junit.Assert.assertEquals
import org.junit.Test

// Adaptive library grid: the stored column preference is a maximum, narrowed
// so a phone never squeezes cards below a readable cover width.
class LibraryGridColumnsTest {

    @Test
    fun `phone width caps four stored columns to three`() {
        assertEquals(3, libraryGridColumns(storedColumns = 4, contentWidthDp = 395f, fontScale = 1f))
        assertEquals(3, libraryGridColumns(storedColumns = 6, contentWidthDp = 395f, fontScale = 1f))
    }

    @Test
    fun `wide screens keep the stored column count`() {
        assertEquals(4, libraryGridColumns(storedColumns = 4, contentWidthDp = 568f, fontScale = 1f))
        assertEquals(2, libraryGridColumns(storedColumns = 2, contentWidthDp = 700f, fontScale = 1f))
    }

    @Test
    fun `large text still forces two columns and width never drops below two`() {
        assertEquals(2, libraryGridColumns(storedColumns = 4, contentWidthDp = 700f, fontScale = 1.4f))
        assertEquals(2, libraryGridColumns(storedColumns = 4, contentWidthDp = 200f, fontScale = 1f))
    }
}
