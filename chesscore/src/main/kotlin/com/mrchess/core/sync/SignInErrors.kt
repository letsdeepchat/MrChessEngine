package com.mrchess.core.sync

/**
 * Tells a Google sign-in the user cancelled from one Google cancelled by itself.
 *
 * Credential Manager reports both as a cancellation. When the app's signing certificate (SHA-1)
 * is not registered for the package in Firebase, there is no Android OAuth client for it and
 * Google closes the account sheet at once with "[16] Account reauth failed": a configuration
 * error that must fall through to the next sign-in route and be explained, not shown as
 * "Sign-in cancelled".
 */
object SignInErrors {
    /** A sheet that closes faster than this was not closed by a person. */
    const val MIN_HUMAN_CANCEL_MS = 700L

    private val AUTOMATIC = listOf("[16]", "reauth", "developer", "no credentials", "28444", "28433")

    fun isUserCancel(message: String?, elapsedMs: Long): Boolean {
        val m = message.orEmpty().lowercase()
        if (AUTOMATIC.any { it in m }) return false
        return elapsedMs >= MIN_HUMAN_CANCEL_MS
    }
}
