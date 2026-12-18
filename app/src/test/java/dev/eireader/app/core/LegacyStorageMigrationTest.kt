package dev.eireader.app.core

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LegacyStorageMigrationTest {

    @Test
    fun `moves legacy database prefs and plugin dir once`() {
        val dataDir = Files.createTempDirectory("eireader-migration").toFile()
        val databases = File(dataDir, "databases").apply { mkdirs() }
        File(databases, "mirutime.db").writeText("db")
        File(databases, "mirutime.db-wal").writeText("wal")
        val prefs = File(dataDir, "shared_prefs").apply { mkdirs() }
        listOf("settings", "kv", "view_state").forEach {
            File(prefs, "mirutime_$it.xml").writeText("prefs-$it")
        }
        val plugins = File(dataDir, "files/mirutime_plugins/lua_plugins").apply { mkdirs() }
        File(plugins, "a.lua").writeText("plugin")

        LegacyStorageMigration.migrateFiles(dataDir)

        assertTrue(File(databases, "eireader.db").readText() == "db")
        assertTrue(File(databases, "eireader.db-wal").readText() == "wal")
        assertFalse(File(databases, "mirutime.db").exists())
        assertTrue(File(prefs, "eireader_settings.xml").readText() == "prefs-settings")
        assertTrue(File(prefs, "eireader_kv.xml").readText() == "prefs-kv")
        assertTrue(File(prefs, "eireader_view_state.xml").readText() == "prefs-view_state")
        assertTrue(File(dataDir, "files/eireader_plugins/lua_plugins/a.lua").readText() == "plugin")
        assertFalse(File(dataDir, "files/mirutime_plugins").exists())

        // Second run is a no-op and an existing new file is never overwritten.
        File(databases, "mirutime.db").writeText("stale")
        LegacyStorageMigration.migrateFiles(dataDir)
        assertTrue(File(databases, "eireader.db").readText() == "db")
        assertTrue(File(databases, "mirutime.db").exists())
    }
}
