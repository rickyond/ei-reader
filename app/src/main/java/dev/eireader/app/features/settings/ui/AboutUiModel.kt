package dev.eireader.app.features.settings.ui

import dev.eireader.app.R
import dev.eireader.core.log.LogExporter
import java.io.File
import java.net.URLEncoder
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** File count and total bytes under the app's log directory. */
data class SupportLogSummary(val files: Int, val bytes: Long) {
    val hasLogs: Boolean get() = files > 0
}

/**
 * Pure About-screen helpers: version wording, the prefilled issue URL and the
 * support log summary, kept out of the composable so they run in unit tests.
 */
object AboutUiModel {

    // Release builds show only the version name; debug/manga builds append the
    // commit so a tester can name the exact build. Version names usually carry
    // the build type already ("1.2.16-debug"), so only add it when missing.
    fun versionLabel(version: String, buildType: String, commit: String): String = when {
        buildType == "release" -> version
        version.contains(buildType, ignoreCase = true) -> "$version · $commit"
        else -> "$version · $buildType · $commit"
    }

    fun issueUrl(baseUrl: String, title: String, body: String): String {
        fun encode(value: String): String =
            URLEncoder.encode(value, "UTF-8").replace("+", "%20")
        return "$baseUrl?title=${encode(title)}&body=${encode(body)}"
    }

    fun supportLogSummary(dir: File?): SupportLogSummary {
        if (dir == null) return SupportLogSummary(0, 0L)
        val files = LogExporter.files(dir)
        return SupportLogSummary(files.size, files.sumOf { it.length() })
    }

    const val EXPORTED_LOG_KEEP = 3
    private const val EXPORTED_LOG_PREFIX = "eireader-logs-"
    private val EXPORT_STAMP: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS").withZone(ZoneId.systemDefault())

    // Timestamp plus a unique suffix: two exports in the same millisecond must
    // not overwrite each other.
    fun logExportFileName(nowMs: Long, unique: String): String =
        "$EXPORTED_LOG_PREFIX${EXPORT_STAMP.format(Instant.ofEpochMilli(nowMs))}-$unique.txt"

    // Cache exports live inside the FileProvider folder, so keep only the
    // newest few instead of letting every share pile up copies.
    fun pruneExportedLogs(dir: File, keep: Int = EXPORTED_LOG_KEEP) {
        val files = dir.listFiles { file ->
            file.isFile && file.name.startsWith(EXPORTED_LOG_PREFIX) && file.name.endsWith(".txt")
        } ?: return
        files.sortedByDescending { it.name }.drop(keep).forEach { it.delete() }
    }

    // Every `st_about*` copy resource, so the home search finds About by
    // release, license, upstream, diagnostics and keyword queries alike.
    fun aboutSearchFields(str: (Int) -> String): List<String> = listOf(
        R.string.st_about,
        R.string.st_about_header_desc,
        R.string.st_about_summary,
        R.string.st_about_desc,
        R.string.st_about_version,
        R.string.st_about_repo,
        R.string.st_about_report,
        R.string.st_about_report_desc,
        R.string.st_about_releases,
        R.string.st_about_releases_desc,
        R.string.st_about_license,
        R.string.st_about_license_desc,
        R.string.st_about_license_heading,
        R.string.st_about_license_failed,
        R.string.st_about_upstream,
        R.string.st_about_upstream_desc,
        R.string.st_about_attribution,
        R.string.st_about_copy_diagnostics,
        R.string.st_about_copy_diagnostics_desc,
        R.string.st_about_link_failed,
        R.string.st_about_copy_commit,
        R.string.st_about_copy_version,
        R.string.st_about_issue_title_fmt,
        R.string.st_about_issue_body_fmt,
        R.string.st_about_search_keywords,
    ).map(str)
}
