package dev.eireader.app.features.settings.data

/**
 * Environment block prepended to an exported support log: what the build, the
 * device and the translation settings were while the lines below were written.
 * It never carries credentials — only provider ids, model names and hosts, and
 * only the numbers that decide whether a chapter times out.
 */
internal fun diagnosticsHeader(
    version: String,
    buildType: String,
    commit: String,
    device: String,
    androidSdk: Int,
    locale: String,
    settings: PersistedSettings,
): String = buildString {
    appendLine("== EI Reader diagnostics ==")
    appendLine("version=$version build=$buildType commit=$commit")
    appendLine("device=$device android=$androidSdk locale=$locale")
    appendLine(
        "translation provider=${settings.provider} " +
            "source=${settings.globalSource} target=${settings.globalTarget} " +
            "globalMode=${settings.translationGlobalMode}",
    )
    appendLine(
        "limits timeout=${settings.timeoutSeconds}s attempts=${settings.maxAttempts} " +
            "chars=${settings.maxCharsPerRequest} outputTokens=${settings.maxOutputTokens} " +
            "concurrency=${settings.chunkConcurrency} jsonSchema=${settings.useJsonSchema}",
    )
    appendLine(
        "glossary enabled=${settings.glossaryEnabled} " +
            "autoTerms=${settings.autoEnableGlossaryTerms} " +
            "books=${settings.novelGlossaries.size} " +
            "manualOff=${settings.glossaryOffBooks.size}",
    )
    val active = activeCompatibleProfile(
        settings.compatibleProfiles,
        settings.compatibleProfileId,
    )
    appendLine(
        "profiles=${settings.compatibleProfiles.size} " +
            "active=${active?.id ?: "none"}",
    )
    settings.compatibleProfiles.forEach { profile ->
        // The count is enough to explain "no usable key"; the key itself never
        // leaves the settings file.
        appendLine(
            "  profile ${profile.id} name=${profile.name.ifBlank { "-" }} " +
                "host=${hostOf(profile.baseUrl)} " +
                "model=${profile.model.ifBlank { "default" }} " +
                "timeout=${profile.timeoutSeconds} attempts=${profile.maxAttempts} " +
                "chars=${profile.maxCharsPerRequest} " +
                "concurrency=${profile.chunkConcurrency} " +
                "outputTokens=${profile.maxOutputTokens}",
        )
    }
    appendLine("== end diagnostics ==")
}

/** Scheme, credentials, path, query and fragment dropped: only `host:port` survives. */
internal fun hostOf(baseUrl: String): String {
    val trimmed = baseUrl.trim()
    if (trimmed.isEmpty()) return "-"
    // A bare host (no scheme) is accepted by the settings screens; URI needs one.
    val withScheme = if ("://" in trimmed) trimmed else "http://$trimmed"
    val uri = runCatching { java.net.URI(withScheme) }.getOrNull() ?: return "-"
    val host = uri.host?.takeIf { it.isNotBlank() } ?: return "-"
    return if (uri.port > 0) "$host:${uri.port}" else host
}
