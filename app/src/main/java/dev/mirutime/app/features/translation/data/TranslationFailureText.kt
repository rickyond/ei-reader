package dev.mirutime.app.features.translation.data

import dev.mirutime.core.api.MiruError
import dev.mirutime.translator.TranslationError

/**
 * One-line cause shared by the exported log and the settings provider test.
 * Without it a failing chapter only showed `ok=false`, so an auth/quota/parse
 * error was indistinguishable from a network one. Provider messages are
 * truncated; chapter text never reaches the log or the UI row.
 */
fun describeTranslationFailure(error: MiruError?): String = when (error) {
    null -> "unknown"
    is TranslationError.Truncated -> "truncated expected=${error.expected} actual=${error.actual}"
    is TranslationError.InvalidRequest -> "invalid-request ${error.message.take(160)}"
    is TranslationError.InvalidResponse -> "invalid-response ${error.message.take(160)}"
    is TranslationError.Auth -> "auth ${error.message.orEmpty().take(160)}"
    is TranslationError.Quota -> "quota ${error.message.orEmpty().take(160)}"
    is TranslationError.RateLimited -> "rate-limited ${error.message.orEmpty().take(160)}"
    is TranslationError.Network -> "network ${error.message.orEmpty().take(160)}"
    is TranslationError.Server -> "server ${error.status} ${error.message.orEmpty().take(160)}"
    is TranslationError.ContentBlocked -> "content-blocked ${error.finishReason.orEmpty()}"
    is TranslationError.LocalNetworkRequired -> "local-network-required"
    is TranslationError.CleartextNotAllowed -> "cleartext-not-allowed"
    TranslationError.Cancelled -> "cancelled"
    else -> error::class.simpleName.orEmpty()
}
