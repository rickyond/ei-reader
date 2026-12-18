package dev.eireader.app.features.settings.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CompatibleProfileTest {

    @Test
    fun `records saved before per-profile limits still decode`() {
        val legacy = SettingsStore.encodeRecords(
            listOf(listOf("p1", "Old", "https://x/v1", "model", "key")),
        )

        val profile = SettingsStore.decodeCompatibleProfiles(legacy).single()

        assertEquals("https://x/v1", profile.baseUrl)
        assertEquals(0, profile.timeoutSeconds)
        assertEquals(0, profile.maxAttempts)
        assertEquals(0, profile.maxCharsPerRequest)
        assertEquals(0, profile.chunkConcurrency)
    }

    @Test
    fun `upsert adds then replaces without reordering`() {
        val first = CompatibleProfile(id = "p1", name = "First")
        val second = CompatibleProfile(id = "p2", name = "Second")
        val profiles = upsertProfile(upsertProfile(emptyList(), first), second)

        val edited = upsertProfile(profiles, second.copy(name = "Renamed"))

        assertEquals(listOf("p1", "p2"), edited.map { it.id })
        assertEquals("Renamed", edited[1].name)
    }

    @Test
    fun `new ids never reuse a stored id`() {
        assertEquals("p1", newProfileId(emptyList()))
        assertEquals(
            "p3",
            newProfileId(listOf(CompatibleProfile("p1"), CompatibleProfile("p2"))),
        )
        // A removed middle id is not handed out again while p1/p2 exist.
        assertEquals("p3", newProfileId(listOf(CompatibleProfile("p1"), CompatibleProfile("p2"))))
    }

    @Test
    fun `remove drops only the requested profile`() {
        val profiles = listOf(CompatibleProfile("p1"), CompatibleProfile("p2"))
        assertEquals(listOf("p1"), removeProfile(profiles, "p2").map { it.id })
        assertEquals(profiles, removeProfile(profiles, "missing"))
    }

    @Test
    fun `label falls back to the host and then the id`() {
        assertEquals("Named", CompatibleProfile("p1", name = "Named", baseUrl = "https://x/v1").label)
        assertEquals("https://x/v1", CompatibleProfile("p1", baseUrl = " https://x/v1 ").label)
        assertEquals("p1", CompatibleProfile("p1").label)
    }

    @Test
    fun `active profile prefers the stored id and falls back to the first`() {
        val profiles = listOf(CompatibleProfile("p1"), CompatibleProfile("p2"))
        assertEquals("p2", activeCompatibleProfile(profiles, "p2")?.id)
        assertEquals("p1", activeCompatibleProfile(profiles, "gone")?.id)
        assertNull(activeCompatibleProfile(emptyList(), "p1"))
    }

    @Test
    fun `legacy single config seeds the first profile once`() {
        val (profiles, activeId) = normalizeCompatibleProfiles(
            profiles = emptyList(),
            activeId = "",
            legacyBaseUrl = " http://192.168.1.10:20128/v1 ",
            legacyModel = "Free-Smart",
            legacyKeys = "key",
        )

        assertEquals(1, profiles.size)
        assertEquals("http://192.168.1.10:20128/v1", profiles.single().baseUrl)
        assertEquals("Free-Smart", profiles.single().model)
        assertEquals(profiles.single().id, activeId)
    }

    @Test
    fun `an untouched legacy config seeds nothing`() {
        val (profiles, activeId) = normalizeCompatibleProfiles(emptyList(), "", "", "", "")
        assertEquals(emptyList<CompatibleProfile>(), profiles)
        assertEquals("", activeId)
    }

    @Test
    fun `saved profiles are never overwritten by the legacy fields`() {
        val saved = listOf(CompatibleProfile("p1", baseUrl = "https://saved/v1"))
        val (profiles, activeId) = normalizeCompatibleProfiles(
            profiles = saved,
            activeId = "",
            legacyBaseUrl = "https://legacy/v1",
            legacyModel = "legacy",
            legacyKeys = "legacy-key",
        )

        assertEquals(saved, profiles)
        assertEquals("p1", activeId)
    }
}
