package dev.eireader.app.features.translation.data

import dev.eireader.core.api.EiError
import dev.eireader.translator.TranslationError

/**
 * One-line cause shared by the exported log and the settings provider test.
 * Only fixed codes and safe numbers (status/expected/actual/retryAfter) leave
 * this function: provider messages, response bodies and finish reasons can
 * carry keys or internal URLs and must never reach the log or the UI row.
 */
fun describeTranslationFailure(error: EiError?): String = when (error) {
    null -> "unknown"
    is TranslationError.Truncated -> "truncated expected=${error.expected} actual=${error.actual}"
    is TranslationError.InvalidRequest -> "invalid-request"
    is TranslationError.InvalidResponse -> "invalid-response"
    is TranslationError.Auth -> "auth"
    is TranslationError.Quota -> "quota"
    is TranslationError.RateLimited -> error.retryAfter
        ?.let { "rate-limited retryAfter=${it.inWholeSeconds}s" }
        ?: "rate-limited"
    is TranslationError.Network -> "network"
    is TranslationError.Server -> "server ${error.status}"
    is TranslationError.ContentBlocked -> "content-blocked"
    is TranslationError.LocalNetworkRequired -> "local-network-required"
    is TranslationError.CleartextNotAllowed -> "cleartext-not-allowed"
    TranslationError.Cancelled -> "cancelled"
    else -> "unknown"
}
