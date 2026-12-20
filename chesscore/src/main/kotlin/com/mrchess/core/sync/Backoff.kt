package com.mrchess.core.sync

import kotlin.random.Random

/**
 * Exponential backoff with jitter for cloud and network retries, and the rule for which errors
 * are worth retrying (rate limits, server errors, timeouts, dropped connections) and which are
 * not (permissions, bad requests).
 */
object Backoff {
    const val BASE_MS = 2_000L
    const val CAP_MS = 5 * 60_000L

    /** Delay before retry number [attempt] (0-based): base·2^attempt capped, then "equal jitter" (50–100 %). */
    fun delayMs(attempt: Int, random: Random = Random.Default, base: Long = BASE_MS, cap: Long = CAP_MS): Long {
        val exp = (base shl attempt.coerceIn(0, 20)).coerceAtMost(cap).coerceAtLeast(base)
        return exp / 2 + (random.nextDouble() * (exp / 2)).toLong()
    }

    private val PERMANENT = listOf("PERMISSION_DENIED", "INSUFFICIENT PERMISSIONS", "UNAUTHENTICATED", "INVALID_ARGUMENT", "NOT SIGNED IN", "HTTP 400", "HTTP 401", "HTTP 403", "HTTP 404")
    private val RETRYABLE = listOf(
        "UNAVAILABLE", "RESOURCE_EXHAUSTED", "DEADLINE_EXCEEDED", "ABORTED", "INTERNAL", "TIMEOUT", "TIMED OUT",
        "HTTP 429", "HTTP 500", "HTTP 502", "HTTP 503", "HTTP 504", "NETWORK", "UNABLE TO RESOLVE HOST", "CONNECTION", "DID NOT ANSWER",
    )

    fun isRetryable(e: Throwable): Boolean {
        val text = generateSequence(e) { it.cause }.take(6).mapNotNull { it.message ?: it::class.simpleName }.joinToString(" | ").uppercase()
        if (PERMANENT.any { it in text }) return false
        if (RETRYABLE.any { it in text }) return true
        return e is java.io.IOException || e.cause is java.io.IOException || e::class.simpleName?.contains("Timeout") == true
    }
}
