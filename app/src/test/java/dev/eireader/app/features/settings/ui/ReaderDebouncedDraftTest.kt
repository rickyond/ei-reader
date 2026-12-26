package dev.eireader.app.features.settings.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderDebouncedDraftTest {
    @Test
    fun `edit commits the last draft after the debounce`() {
        val draft = DebouncedDraft("a")
        val commits = mutableListOf<String>()
        val discards = mutableListOf<String>()

        draft.update("b")
        draft.update("c")
        assertTrue(draft.edited)
        assertFalse(draft.checkRevert { discards += it })

        draft.commitPending { commits += it }

        assertEquals(listOf("c"), commits)
        assertTrue(discards.isEmpty())
        assertFalse(draft.edited)
        // Once committed the draft is clean, so dispose discards instead of
        // committing a second time.
        draft.dispose({ commits += it }, { discards += it })
        assertEquals(listOf("c"), commits)
        assertEquals(listOf("c"), discards)
    }

    @Test
    fun `reverting to the persisted value discards instead of committing`() {
        val draft = DebouncedDraft("a")
        val commits = mutableListOf<String>()
        val discards = mutableListOf<String>()

        draft.update("b")
        draft.update("a")

        assertTrue(draft.checkRevert { discards += it })
        assertFalse(draft.edited)
        assertEquals(listOf("a"), discards)
        assertEquals(emptyList<String>(), commits)
        // The revert is consumed once; it must not discard again.
        assertFalse(draft.checkRevert { discards += it })
        assertEquals(listOf("a"), discards)
    }

    @Test
    fun `dispose flushes pending edit and discards a clean draft`() {
        val pending = DebouncedDraft("a")
        pending.update("b")
        val commits = mutableListOf<String>()
        val discards = mutableListOf<String>()

        pending.dispose({ commits += it }, { discards += it })

        assertEquals(listOf("b"), commits)
        assertTrue(discards.isEmpty())

        val clean = DebouncedDraft("a")
        clean.dispose({ commits += it }, { discards += it })

        assertEquals(listOf("b"), commits)
        assertEquals(listOf("a"), discards)
    }

    @Test
    fun `external change replaces an idle draft`() {
        val draft = DebouncedDraft("a")
        val discards = mutableListOf<String>()

        assertFalse(draft.onExternalChange("a") { discards += it })
        assertTrue(draft.onExternalChange("b") { discards += it })

        assertEquals("b", draft.draft)
        assertFalse(draft.edited)
        assertTrue(discards.isEmpty())
    }

    @Test
    fun `external change keeps a newer local edit`() {
        val draft = DebouncedDraft("a")
        val commits = mutableListOf<String>()
        val discards = mutableListOf<String>()
        draft.update("local")

        assertFalse(draft.onExternalChange("remote") { discards += it })
        assertEquals("local", draft.draft)
        assertTrue(draft.edited)

        draft.commitPending { commits += it }
        assertEquals(listOf("local"), commits)
        assertTrue(discards.isEmpty())
    }

    @Test
    fun `external change matching the edited draft discards the draft`() {
        val draft = DebouncedDraft("a")
        val discards = mutableListOf<String>()
        draft.update("b")
        draft.update("a")

        assertTrue(draft.onExternalChange("remote") { discards += it })

        assertEquals("remote", draft.draft)
        assertFalse(draft.edited)
        assertEquals(listOf("remote"), discards)
    }
}
