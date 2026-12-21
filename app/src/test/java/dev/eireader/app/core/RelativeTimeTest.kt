package dev.eireader.app.core

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RelativeTimeTest {
    private val minute = 60_000L
    private val hour = 60 * minute
    private val day = 24 * hour

    private fun source(relative: String): String = sequenceOf(
        File(relative),
        File("app/$relative"),
    ).first { it.isFile }.readText()

    @Test
    fun `parts pick the largest whole unit`() {
        val now = 1_000_000_000_000L

        assertEquals(RelativeTimeParts(0, false, RelativeUnitKind.NOW), relativeTimeParts(now - 30_000L, now))
        assertEquals(RelativeTimeParts(5, false, RelativeUnitKind.MINUTE), relativeTimeParts(now - 5 * minute - 30_000L, now))
        assertEquals(RelativeTimeParts(1, false, RelativeUnitKind.HOUR), relativeTimeParts(now - 60 * minute, now))
        assertEquals(RelativeTimeParts(23, false, RelativeUnitKind.HOUR), relativeTimeParts(now - 23 * hour, now))
        assertEquals(RelativeTimeParts(1, false, RelativeUnitKind.DAY), relativeTimeParts(now - 25 * hour, now))
        assertEquals(RelativeTimeParts(6, false, RelativeUnitKind.DAY), relativeTimeParts(now - 6 * day, now))
        assertEquals(RelativeTimeParts(1, false, RelativeUnitKind.WEEK), relativeTimeParts(now - 7 * day, now))
        assertEquals(RelativeTimeParts(1, false, RelativeUnitKind.MONTH), relativeTimeParts(now - 30 * day, now))
        assertEquals(RelativeTimeParts(1, false, RelativeUnitKind.YEAR), relativeTimeParts(now - 365 * day, now))
        assertEquals(RelativeTimeParts(2, true, RelativeUnitKind.HOUR), relativeTimeParts(now + 2 * hour, now))
    }

    @Test
    fun `providers format relative time in the app locale`() {
        val dashboard = source("src/main/java/dev/eireader/app/features/dashboard/data/RoomDashboardDataProvider.kt")
        val library = source("src/main/java/dev/eireader/app/features/library/data/RoomLibraryDataProvider.kt")
        val updates = source("src/main/java/dev/eireader/app/features/dashboard/ui/UpdatesScreen.kt")
        val backup = source("src/main/java/dev/eireader/app/features/settings/ui/BackupSettingsScreen.kt")

        listOf(dashboard, library, updates, backup).forEach { text ->
            assertTrue("uses the locale-aware helper", text.contains("relativeTimeLabel("))
            assertFalse("does not fall back to the device locale", text.contains("getRelativeTimeSpanString"))
        }
    }
}
