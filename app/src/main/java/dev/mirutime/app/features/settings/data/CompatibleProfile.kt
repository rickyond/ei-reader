package dev.mirutime.app.features.settings.data

import kotlinx.serialization.Serializable

/**
 * One saved OpenAI-compatible endpoint. Users keep several (a gateway, a local
 * Ollama, a proxy) and switch the active one instead of retyping URL/key/model.
 */
@Serializable
data class CompatibleProfile(
    val id: String,
    val name: String = "",
    val baseUrl: String = "",
    val model: String = "",
    val keys: String = "",
    // Advanced limits for this endpoint; 0 means "follow the global ones".
    // A free gateway answers in minutes on a small budget, a paid API on a big
    // one, and switching profiles must not mean retuning four sliders.
    val timeoutSeconds: Int = 0,
    val maxAttempts: Int = 0,
    val maxCharsPerRequest: Int = 0,
    val chunkConcurrency: Int = 0,
    val maxOutputTokens: Int = 0,
) {
    val label: String get() = name.ifBlank { baseUrl.trim().ifBlank { id } }
}

/** Stable id for a new profile; ids of removed profiles are never reused. */
internal fun newProfileId(profiles: List<CompatibleProfile>): String {
    var index = profiles.size + 1
    while (profiles.any { it.id == "p$index" }) index++
    return "p$index"
}

internal fun upsertProfile(
    profiles: List<CompatibleProfile>,
    profile: CompatibleProfile,
): List<CompatibleProfile> =
    if (profiles.any { it.id == profile.id }) {
        profiles.map { if (it.id == profile.id) profile else it }
    } else {
        profiles + profile
    }

internal fun removeProfile(profiles: List<CompatibleProfile>, id: String): List<CompatibleProfile> =
    profiles.filterNot { it.id == id }

internal fun activeCompatibleProfile(
    profiles: List<CompatibleProfile>,
    activeId: String,
): CompatibleProfile? = profiles.firstOrNull { it.id == activeId } ?: profiles.firstOrNull()

/**
 * The active profile, seeding one from the pre-profile single config the first
 * time so an existing install keeps translating without user action. Once a
 * profile exists the legacy fields are ignored, never merged.
 */
internal fun normalizeCompatibleProfiles(
    profiles: List<CompatibleProfile>,
    activeId: String,
    legacyBaseUrl: String,
    legacyModel: String,
    legacyKeys: String,
): Pair<List<CompatibleProfile>, String> {
    if (profiles.isNotEmpty()) {
        val active = activeCompatibleProfile(profiles, activeId) ?: return profiles to activeId
        return profiles to active.id
    }
    if (legacyBaseUrl.isBlank() && legacyModel.isBlank() && legacyKeys.isBlank()) {
        return emptyList<CompatibleProfile>() to ""
    }
    val seeded = CompatibleProfile(
        id = "p1",
        name = "Default",
        baseUrl = legacyBaseUrl.trim(),
        model = legacyModel.trim(),
        keys = legacyKeys.trim(),
    )
    return listOf(seeded) to seeded.id
}
