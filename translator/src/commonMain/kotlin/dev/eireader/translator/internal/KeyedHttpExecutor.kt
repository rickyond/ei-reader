package dev.eireader.translator.internal

import dev.eireader.translator.KeyRotationMode
import dev.eireader.translator.ProviderId
import dev.eireader.translator.TranslationError
import dev.eireader.translator.TranslationFailure
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

internal class KeyedHttpExecutor(
    private val keys: KeyRotator,
    private val provider: ProviderId,
    private val maxAttempts: Int,
    private val keyCooldown: Boolean = true,
    /** Maps endpoint-specific failure statuses to terminal typed errors. */
    private val mapFailure: ((status: Int, body: String) -> TranslationError?)? = null,
    /**
     * Retry a timed-out request with the identical body. LLM callers turn this
     * off: waiting the same timeout again rarely helps, while splitting the
     * chunk usually does.
     */
    private val retryTimeout: Boolean = true,
) {
    suspend fun <T> execute(
        request: suspend (key: String?) -> HttpResponse,
        parse: suspend (HttpResponse) -> T,
        /**
         * A line-count mismatch is deterministic for HTML providers: the same
         * body yields the same count. Those callers recover by bisecting the
         * chunk, so retrying here would multiply requests (maxAttempts per
         * bisection node) before the fallback even starts.
         */
        retryTruncated: Boolean = true,
    ): T {
        var lastError: TranslationError? = null
        var attempt = 0

        while (attempt < maxAttempts.coerceAtLeast(1)) {
            val key = keys.next()
            if (key == null) {
                lastError = lastError ?: TranslationError.Auth(provider, "no usable API key")
                break
            }

            val response = try {
                request(key)
            } catch (e: CancellationException) {
                throw e
            } catch (e: TranslationFailure) {
                // A transport preflight already named the cause; retrying it
                // would turn an actionable error into a generic network one.
                if (e.preflight) throw e
                // A timed-out chunk goes back to the caller to be split; the
                // same body would only hit the same wall.
                if (!retryTimeout && e.timedOut) throw e
                // Provider timeouts surface as typed failures too; keep the
                // existing network backoff/retry for them.
                lastError = e.error
                attempt++
                if (attempt < maxAttempts) delay(backoff(attempt))
                continue
            } catch (e: Throwable) {
                // Network errors are not key-specific; back off and retry with the same key.
                lastError = TranslationError.Network(provider, e.message)
                attempt++
                if (attempt < maxAttempts) delay(backoff(attempt))
                continue
            }

            if (response.status.isSuccess()) {
                keys.reset(key)
                try {
                    return parse(response)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: TranslationFailure) {
                    if (!retryTruncated || e.error !is TranslationError.Truncated) throw e
                    lastError = e.error
                } catch (e: Throwable) {
                    throw TranslationFailure(
                        TranslationError.InvalidResponse(provider, e.message ?: "parse failed"),
                    )
                }

                attempt++
                if (attempt < maxAttempts) delay(backoff(attempt))
                continue
            }

            val rawBody = response.bodyAsText().take(2_000)
            val body = failureDetail(rawBody)
            mapFailure?.invoke(response.status.value, rawBody)?.let { throw TranslationFailure(it) }
            var retryImmediately = false
            // A parked quota key removes one usable key; it must not eat the
            // attempt budget, or maxAttempts=1 would give up with keys to spare.
            var parkedQuota = false
            when (response.status.value) {
                400 -> {
                    if (isInvalidKey(rawBody)) {
                        coolDownIfReplaceable(key)
                        lastError = TranslationError.Auth(provider, body)
                    } else {
                        throw TranslationFailure(
                            TranslationError.InvalidRequest(
                                provider,
                                "HTTP 400: $body",
                            ),
                        )
                    }
                }

                401, 403 -> {
                    if (isQuotaBody(rawBody)) {
                        // Quota belongs to the key, not the provider: park it and
                        // try the next healthy key; only the last key errors out.
                        if (!parkQuotaKey(key)) {
                            throw TranslationFailure(TranslationError.Quota(provider, body))
                        }
                        lastError = TranslationError.Quota(provider, body)
                        parkedQuota = true
                    } else {
                        coolDownIfReplaceable(key)
                        lastError = TranslationError.Auth(provider, body)
                    }
                }

                429 -> {
                    if (isQuotaBody(rawBody)) {
                        if (!parkQuotaKey(key)) {
                            throw TranslationFailure(TranslationError.Quota(provider, body))
                        }
                        lastError = TranslationError.Quota(provider, body)
                        parkedQuota = true
                    } else {
                        val retryAfter = response.headers[HttpHeaders.RetryAfter]
                            ?.toLongOrNull()
                            ?.seconds
                        lastError = TranslationError.RateLimited(provider, retryAfter, body)
                        if (keyCooldown) {
                            // Rotate to a healthy key immediately; only wait when this is the
                            // last usable key. Never keep it cooling longer than the capped wait.
                            val hasAnotherKey = keys.hasOtherAvailable(key)
                            if (retryAfter != null) {
                                keys.coolDown(
                                    key,
                                    if (hasAnotherKey) retryAfter else retryAfter.coerceAtMost(MAX_RETRY_DELAY),
                                )
                                retryImmediately = hasAnotherKey
                            } else if (hasAnotherKey) {
                                // Failover always starts at the first key again, so a
                                // sub-second backoff here would send the next chunk
                                // straight back to the same rate-limited key.
                                val cooldown = if (keys.mode == KeyRotationMode.FAILOVER) {
                                    FAILOVER_RATE_LIMIT_COOLDOWN
                                } else {
                                    backoff(attempt + 1)
                                }
                                keys.coolDown(key, cooldown)
                                retryImmediately = true
                            }
                        }
                    }
                }

                in 500..599 -> {
                    lastError = TranslationError.Server(provider, response.status.value, body)
                }

                // DeepL signals an exhausted character quota with 456.
                456 -> throw TranslationFailure(TranslationError.Quota(provider, body))

                else -> {
                    throw TranslationFailure(
                        TranslationError.InvalidRequest(
                            provider,
                            "HTTP ${response.status.value}: $body",
                        ),
                    )
                }
            }

            if (parkedQuota) continue
            attempt++
            if (attempt >= maxAttempts) break
            if (retryImmediately) continue
            delay(retryDelay(lastError, attempt))
        }

        throw TranslationFailure(lastError ?: TranslationError.Auth(provider, "no usable API key"))
    }

    private fun retryDelay(error: TranslationError?, attempt: Int): Duration =
        when (error) {
            is TranslationError.RateLimited ->
                error.retryAfter?.coerceAtMost(MAX_RETRY_DELAY) ?: backoff(attempt)
            else -> backoff(attempt)
        }

    /**
     * A rejected key is parked for an hour only when another key can take over.
     * With a single key that hour becomes "no usable API key" for every request,
     * so one bad gateway reply turned every chapter into an instant failure.
     */
    private suspend fun coolDownIfReplaceable(key: String) {
        if (keyCooldown && keys.availableCount() > 1) keys.coolDown(key, AUTH_COOLDOWN)
    }

    /**
     * Parks a quota-exhausted key for an hour; false when no other key can take
     * over. Checks other-than-[key], so a concurrent request that already parked
     * this key does not turn the remaining healthy key into a failure.
     */
    private suspend fun parkQuotaKey(key: String): Boolean {
        if (!keyCooldown || !keys.hasOtherAvailable(key)) return false
        keys.coolDown(key, AUTH_COOLDOWN)
        return true
    }

    private fun isInvalidKey(body: String): Boolean =
        INVALID_KEY_MARKERS.any { body.contains(it, ignoreCase = true) }

    private fun backoff(attempt: Int): Duration =
        (250L * (1 shl (attempt.coerceIn(1, 4) - 1))).milliseconds

    private companion object {
        val AUTH_COOLDOWN = 1.hours
        val FAILOVER_RATE_LIMIT_COOLDOWN = 1.minutes
        val MAX_RETRY_DELAY = 30.seconds
        val INVALID_KEY_MARKERS = listOf(
            "api_key_invalid",
            "api key not valid",
            "invalid api key",
            "permission_denied",
        )
    }
}
