package com.mrchess.cloudsync

import android.content.Intent
import android.os.SystemClock
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.auth.api.signin.GoogleSignInStatusCodes
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.OAuthProvider
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.tasks.await
import kotlin.coroutines.resume


/**
 * Google sign-in / sign-up for Firebase Auth with three routes tried in order, so the Google
 * account chooser always gets a chance to open:
 *  1. Credential Manager with GetSignInWithGoogleOption (full account picker, first-time users too);
 *  2. the Play services GoogleSignInClient account picker (signInIntent);
 *  3. Firebase's hosted Google OAuth page in a Chrome Custom Tab (OAuthProvider "google.com").
 * Google still checks who is asking on every route: routes 1 and 2 need the APK's SHA-1 in the
 * Firebase project, and route 3 needs the package's SHA-1/SHA-256 and the Google provider enabled.
 */
class GoogleAuthHelper(private val auth: FirebaseAuth, private val webClientId: String) {

    suspend fun signIn(act: ComponentActivity): FirebaseUser {
        val problems = mutableListOf<String>()
        Log.i(TAG, "sign-in start: package=${act.packageName} webClientId=…${webClientId.takeLast(32)}")
        if (!webClientId.endsWith(".apps.googleusercontent.com")) {
            throw SignInException("This build has no Web OAuth client ID (default_web_client_id). Download google-services.json again from Firebase.", IllegalStateException("bad web client id"), Kind.CONFIG)
        }

        // Tier 1: Credential Manager, then tier 2: the Play services account picker.
        val idToken: String? = credentialManagerIdToken(act, problems) ?: try {
            playServicesIdToken(act)
        } catch (e2: CancelledException) {
            Log.i(TAG, "Play services picker: cancelled by the user")
            throw SignInException(CANCELLED_MESSAGE, e2, Kind.CANCELLED)
        } catch (e2: Exception) {
            if (e2 is kotlinx.coroutines.CancellationException) throw e2
            Log.w(TAG, "Play services picker failed: ${e2::class.simpleName}: ${e2.message}")
            problems += "Google Sign-In: ${e2.message ?: e2.javaClass.simpleName}"
            null
        }

        val user = if (idToken != null) {
            try {
                firebaseSignIn(idToken)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Firebase signInWithCredential failed: ${e::class.simpleName}: ${e.message}", e)
                throw SignInException(
                    CloudErrors.friendly(e)?.let { "Google accepted your account, but Firebase refused it. $it" }
                        ?: ("Google accepted the account but Firebase refused it (${e.message}). " +
                            "In the Firebase console, check that Authentication → Sign-in method → Google is enabled."),
                    e, if (com.mrchess.core.sync.Backoff.isRetryable(e)) Kind.NETWORK else Kind.CONFIG,
                )
            }
        } else {
            // Tier 3: Firebase-hosted Google OAuth in a Custom Tab.
            try {
                val provider = OAuthProvider.newBuilder("google.com")
                    .addCustomParameter("prompt", "select_account")
                    .setScopes(listOf("email", "profile"))
                    .build()
                val pending = auth.pendingAuthResult
                (pending ?: auth.startActivityForSignInWithProvider(act, provider)).await().user
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                Log.w(TAG, "browser sign-in failed: ${e::class.simpleName}: ${e.message}")
                problems += "Browser sign-in: ${e.message ?: e.javaClass.simpleName}"
                val network = problems.any { it.contains("network", ignoreCase = true) }
                throw SignInException(explain(problems), e, if (network) Kind.NETWORK else Kind.CONFIG)
            }
        } ?: error("Sign-in returned no user")
        Log.i(TAG, "sign-in ok")
        return user
    }

    /**
     * Credential Manager's Google ID token, or null (with the reason added to [problems]) so the
     * next route runs. A real "user closed the sheet" ends sign-in; a cancellation Google raises by
     * itself does not. With a missing or wrong SHA-1 (no Android OAuth client for
     * com.mrchess.app), Credential Manager closes its sheet at once and reports
     * GetCredentialCancellationException ("[16] Account reauth failed"): that is the "Sign-in
     * cancelled" users saw before 1.15, and it is a configuration error, not a cancellation.
     */
    private suspend fun credentialManagerIdToken(act: ComponentActivity, problems: MutableList<String>): String? {
        val started = SystemClock.elapsedRealtime()
        return try {
            val option = GetSignInWithGoogleOption.Builder(webClientId).build()
            val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
            val cred = CredentialManager.create(act).getCredential(act, request).credential
            require(cred is CustomCredential && cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) { "Unexpected credential type ${cred.type}" }
            GoogleIdTokenCredential.createFrom(cred.data).idToken
        } catch (e: GetCredentialCancellationException) {
            val ms = SystemClock.elapsedRealtime() - started
            Log.w(TAG, "Credential Manager: ${e::class.simpleName} type=${e.type} after $ms ms: ${e.message}")
            if (isUserCancel(e.message, ms)) throw SignInException(CANCELLED_MESSAGE, e, Kind.CANCELLED)
            problems += "Credential Manager closed without a choice (${e.message}); usually the SHA-1 of this APK is not registered for com.mrchess.app"
            null
        } catch (e: GetCredentialException) {
            Log.w(TAG, "Credential Manager: ${e::class.simpleName} type=${e.type}: ${e.message}")
            problems += "Credential Manager: ${e.type}: ${e.message ?: e.javaClass.simpleName}"
            null
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Credential Manager failed: ${e::class.simpleName}: ${e.message}")
            problems += "Credential Manager: ${e.message ?: e.javaClass.simpleName}"
            null
        }
    }

    /** Firebase sign-in with the Google ID token: 20 s per attempt, one retry with backoff on network errors. */
    private suspend fun firebaseSignIn(idToken: String): FirebaseUser? {
        val credential = GoogleAuthProvider.getCredential(idToken, null)
        var attempt = 0
        while (true) {
            try {
                return withTimeout(FIREBASE_TIMEOUT_MS) { auth.signInWithCredential(credential).await().user }
            } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                if (attempt >= 1) throw IllegalStateException("Firebase did not answer within ${FIREBASE_TIMEOUT_MS / 1000} s (network timeout)", e)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                if (attempt >= 1 || !com.mrchess.core.sync.Backoff.isRetryable(e)) throw e
                Log.w(TAG, "Firebase sign-in attempt ${attempt + 1} failed, retrying: ${e.message}")
            }
            delay(com.mrchess.core.sync.Backoff.delayMs(attempt, base = 1_000, cap = 4_000))
            attempt++
        }
    }

    /** How a sign-in failed, so the UI can tell "you closed it" from "the setup is wrong" or "offline". */
    enum class Kind { CANCELLED, CONFIG, NETWORK }

    companion object {
        private const val TAG = "MrChessAuth"
        private const val FIREBASE_TIMEOUT_MS = 20_000L
        private const val CANCELLED_MESSAGE = "Sign-in cancelled. Tap Continue with Google to try again, or keep playing as a guest."

        /** See [com.mrchess.core.sync.SignInErrors]: Google's own cancellations are configuration errors. */
        internal fun isUserCancel(message: String?, elapsedMs: Long): Boolean =
            com.mrchess.core.sync.SignInErrors.isUserCancel(message, elapsedMs)
    }

    private class CancelledException : Exception("cancelled")

    /** Tier 2: the classic Play services account chooser, launched through the activity result registry. */
    private suspend fun playServicesIdToken(act: ComponentActivity): String {
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken(webClientId)
            .requestEmail()
            .build()
        val client = GoogleSignIn.getClient(act, gso)
        runCatching { client.signOut().await() } // always show the chooser, never silently reuse an account
        val result = suspendCancellableCoroutine<ActivityResult> { cont ->
            lateinit var launcher: ActivityResultLauncher<Intent>
            launcher = act.activityResultRegistry.register("mrchess-google-${System.nanoTime()}", ActivityResultContracts.StartActivityForResult()) { r ->
                launcher.unregister()
                if (cont.isActive) cont.resume(r)
            }
            cont.invokeOnCancellation { launcher.unregister() }
            launcher.launch(client.signInIntent)
        }
        try {
            val account = GoogleSignIn.getSignedInAccountFromIntent(result.data).getResult(ApiException::class.java)
            return account.idToken ?: error("Google returned no ID token")
        } catch (e: ApiException) {
            Log.w(TAG, "Play services picker: ApiException statusCode=${e.statusCode} (${CommonStatusCodes.getStatusCodeString(e.statusCode)})")
            if (e.statusCode == GoogleSignInStatusCodes.SIGN_IN_CANCELLED) throw CancelledException()
            throw IllegalStateException("status ${e.statusCode}" + when (e.statusCode) {
                CommonStatusCodes.DEVELOPER_ERROR -> " (developer error: this APK's SHA-1 is not registered for com.mrchess.app)"
                GoogleSignInStatusCodes.SIGN_IN_FAILED -> " (sign-in failed: usually the SHA-1 or the OAuth consent screen)"
                CommonStatusCodes.NETWORK_ERROR -> " (no internet connection)"
                else -> ""
            }, e)
        }
    }

    private fun explain(problems: List<String>): String {
        val all = problems.joinToString(" ")
        // A project setting (Authentication not started, provider off, …) explains every route failing.
        CloudErrors.friendly(IllegalStateException(all))?.let { return "$it\n\nDetails: ${problems.joinToString("; ")}" }
        val config = listOf("10", "12500", "28444", "28433", "developer", "No credentials", "SHA-1", "INVALID_CERT", "app_not_authorized", "not authorized")
            .any { all.contains(it, ignoreCase = true) }
        return buildString {
            if (all.contains("network", ignoreCase = true)) append("Sign-in needs an internet connection. ")
            if (config || !all.contains("network", ignoreCase = true)) {
                append("Google didn't accept this app's sign-in setup. In the Firebase console check three things: ")
                append("1) Authentication → Sign-in method → Google is enabled with a support e-mail; ")
                append("2) Project settings → Your apps → com.mrchess.app lists SHA-1 D4:36:F4:E5:35:57:2E:7C:80:B3:D3:02:3A:32:A1:CD:55:A6:82:0D ")
                append("and SHA-256 A3:C0:89:B8:57:A2:3E:13:DF:15:19:9E:52:62:85:D7:CE:AB:62:B2:0D:D3:F4:2F:53:C5:68:DE:10:84:15:12 ")
                append("(for a Play Store install, also the App signing key's SHA-1 / SHA-256 from Play Console → Setup → App signing); ")
                append("3) the phone has a Google account added. Changes can take about 5 minutes to reach Google. ")
            }
            append("You can keep using every feature without signing in.")
            append("\n\nDetails: ").append(problems.joinToString("; "))
        }
    }

    class SignInException(message: String, cause: Throwable, val kind: Kind = Kind.CONFIG) : Exception(message, cause)
}
