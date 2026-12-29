package dev.eireader.app.features.updates.data

import dev.eireader.app.core.RemoteBytes
import dev.eireader.core.log.EiLog
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The repository shown in About is also the release source. */
object AppRelease {
    const val RepoUrl = "https://github.com/rickyond/ei-reader"
    const val UpstreamUrl = "https://github.com/HnDK0/MiruTime"
    const val LatestReleaseApi = "https://api.github.com/repos/rickyond/ei-reader/releases/latest"
    const val ReleasesUrl = "$RepoUrl/releases"
    // Note the braces: "$AppRelease.RepoUrl" would interpolate the object only.
    const val NewIssueUrl = "$RepoUrl/issues/new"
}

sealed interface AppUpdateResult {
    data class Available(
        val version: String,
        val url: String,
        val name: String?,
        val body: String? = null,
    ) : AppUpdateResult

    data class UpToDate(val version: String) : AppUpdateResult
    data object NoReleases : AppUpdateResult
    data class Error(val message: String) : AppUpdateResult
}

@Serializable
internal data class GitHubRelease(
    @SerialName("tag_name") val tagName: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    val name: String? = null,
    val body: String? = null,
    val draft: Boolean = false,
    val prerelease: Boolean = false,
)

internal object AppUpdateParser {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun parse(body: String): GitHubRelease? =
        runCatching { json.decodeFromString<GitHubRelease>(body) }
            .getOrNull()
            ?.takeIf { it.tagName.isNotBlank() && it.htmlUrl.isNotBlank() }
}

/**
 * Dotted numeric comparison with a prerelease suffix. `v` is optional; missing
 * components count as zero (`0.1` == `0.1.0`); `1.0.0-beta` < `1.0.0`.
 */
class AppVersion private constructor(
    val parts: List<Int>,
    val prerelease: String?,
) {
    operator fun compareTo(other: AppVersion): Int {
        val size = maxOf(parts.size, other.parts.size)
        for (index in 0 until size) {
            val left = parts.getOrElse(index) { 0 }
            val right = other.parts.getOrElse(index) { 0 }
            if (left != right) return left.compareTo(right)
        }
        return when {
            prerelease == null && other.prerelease == null -> 0
            prerelease == null -> 1
            other.prerelease == null -> -1
            else -> comparePrerelease(prerelease, other.prerelease)
        }
    }

    /**
     * Semver prerelease precedence: dot/dash-separated identifiers, numeric ones
     * compared as numbers ("rc10" > "rc2"), a longer set winning on a prefix.
     */
    private fun comparePrerelease(left: String, right: String): Int {
        val a = left.split('.', '-')
        val b = right.split('.', '-')
        for (index in 0 until minOf(a.size, b.size)) {
            val comparison = compareIdentifier(a[index], b[index])
            if (comparison != 0) return comparison
        }
        return a.size.compareTo(b.size)
    }

    private fun compareIdentifier(left: String, right: String): Int {
        val a = left.toIntOrNull()
        val b = right.toIntOrNull()
        return when {
            a != null && b != null -> a.compareTo(b)
            // Numeric identifiers sort before alphanumeric ones.
            a != null -> -1
            b != null -> 1
            // Mixed identifiers ("rc10", "beta2") compare their digit runs as
            // numbers; plain string order would put "rc10" before "rc2".
            else -> paddedDigitRuns(left).compareTo(paddedDigitRuns(right))
        }
    }

    private fun paddedDigitRuns(identifier: String): String = buildString {
        var index = 0
        while (index < identifier.length) {
            if (identifier[index].isDigit()) {
                val start = index
                while (index < identifier.length && identifier[index].isDigit()) index++
                append(identifier.substring(start, index).padStart(20, '0'))
            } else {
                append(identifier[index])
                index++
            }
        }
    }

    companion object {
        fun parse(raw: String): AppVersion? {
            val trimmed = raw.trim().removePrefix("v").removePrefix("V")
            if (trimmed.isBlank()) return null
            val dash = trimmed.indexOf('-')
            val core = if (dash >= 0) trimmed.substring(0, dash) else trimmed
            val prerelease = if (dash >= 0) {
                trimmed.substring(dash + 1).takeIf { it.isNotBlank() }
            } else {
                null
            }
            val parts = core.split('.').map { token ->
                val digits = token.takeWhile(Char::isDigit)
                if (digits.isEmpty()) return null
                digits.toIntOrNull() ?: return null
            }
            if (parts.isEmpty()) return null
            return AppVersion(parts, prerelease)
        }

        fun isNewer(latest: String, current: String): Boolean = isNewerOrNull(latest, current) ?: false

        /**
         * Null when either side is not a version this app can compare. The
         * caller must not turn that into "up to date": an unparsable release
         * tag would otherwise hide a real update.
         */
        fun isNewerOrNull(latest: String, current: String): Boolean? {
            val latestVersion = parse(stripBuildSuffix(latest)) ?: return null
            val currentVersion = parse(stripBuildSuffix(current)) ?: return null
            return latestVersion > currentVersion
        }

        // Release tags and debug builds append a channel marker ("-plain-debug",
        // "-manga"). That is a build marker, not a prerelease: 0.1.17-plain-debug
        // must compare equal to 0.1.17-debug, or the installed build reports
        // itself as an available update. A semver prerelease ("-rc1") stays.
        private val buildSuffixes = listOf(
            "-plain-debug",
            "-manga-debug",
            "-debug",
            "-manga",
            "-plain",
        )

        private fun stripBuildSuffix(raw: String): String {
            val trimmed = raw.trim()
            val suffix = buildSuffixes.firstOrNull { trimmed.endsWith(it, ignoreCase = true) }
            return if (suffix == null) trimmed else trimmed.dropLast(suffix.length)
        }
    }
}

/** One release-API request over the app's plain engine (redirects followed). */
fun interface AppReleaseFetch {
    suspend fun fetch(url: String, headers: Map<String, String>, timeoutMs: Long): RemoteBytes
}

/**
 * Real GitHub release check. A network/API failure is an error, never
 * "you are on the latest version"; a 404 is the honest "no releases" state.
 */
class AppUpdateChecker(
    private val fetch: AppReleaseFetch,
    private val apiUrl: String = AppRelease.LatestReleaseApi,
    private val timeoutMs: Long = 15_000,
) {
    suspend fun check(currentVersion: String): AppUpdateResult {
        val response = try {
            fetch.fetch(
                apiUrl,
                mapOf(
                    "Accept" to "application/vnd.github+json",
                    "User-Agent" to "EI Reader/$currentVersion",
                ),
                timeoutMs,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The raw message contains the full API URL: log the host only.
            EiLog.w(
                "updates",
                "app release check failed host=${updateHost()} class=${e::class.simpleName}",
            )
            return AppUpdateResult.Error(e.message ?: "Network error")
        }
        return when (val code = response.status) {
            404 -> {
                EiLog.i("updates", "app release check: no releases published")
                AppUpdateResult.NoReleases
            }
            in 200..299 -> {
                val release = AppUpdateParser.parse(response.bytes.decodeToString())
                    ?: return AppUpdateResult.Error("Unreadable release response")
                val tag = release.tagName
                when (AppVersion.isNewerOrNull(tag, currentVersion)) {
                    true -> {
                        EiLog.i("updates", "app release available tag=$tag current=$currentVersion")
                        AppUpdateResult.Available(
                            version = tag,
                            url = release.htmlUrl,
                            name = release.name,
                            body = release.body,
                        )
                    }
                    false -> {
                        EiLog.i("updates", "app release current tag=$tag current=$currentVersion")
                        AppUpdateResult.UpToDate(tag)
                    }
                    null -> {
                        EiLog.w("updates", "app release tag unparsable tag=$tag")
                        AppUpdateResult.Error("Unrecognized release version: $tag")
                    }
                }
            }
            else -> {
                EiLog.w("updates", "app release check HTTP $code")
                AppUpdateResult.Error("GitHub returned HTTP $code")
            }
        }
    }

    private fun updateHost(): String =
        runCatching { java.net.URI(apiUrl).host }.getOrNull() ?: "unknown"
}
