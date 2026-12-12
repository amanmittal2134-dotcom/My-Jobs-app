package com.example.security

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.security.MessageDigest

const val DEFAULT_VERIFIED_OWNER_EMAIL = "amanmittal2134@gmail.com"

fun FirebaseUser.isAuthorizedOwner(expectedOwnerEmail: String = DEFAULT_VERIFIED_OWNER_EMAIL): Boolean {
    val userEmail = email?.trim()?.lowercase() ?: return false
    val target = expectedOwnerEmail.trim().lowercase()
    return isEmailVerified && userEmail == target
}

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Returns the uppercase colon-separated SHA-1 fingerprint of the currently installed APK.
 * Helpful when diagnosing Google Sign-In SHA-1 mismatches on sideloaded builds.
 */
fun getInstalledAppSha1(context: Context): String {
    return try {
        val pm = context.packageManager
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            info.signingInfo?.apkContentsSigners ?: info.signingInfo?.signingCertificateHistory
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures
        }
        val certBytes = signatures?.firstOrNull()?.toByteArray() ?: return ""
        val digest = MessageDigest.getInstance("SHA-1").digest(certBytes)
        digest.joinToString(":") { "%02X".format(it) }
    } catch (_: Exception) {
        ""
    }
}

/**
 * Silent startup credential restoration using GetGoogleIdOption (one option per request).
 */
fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope,
) {
    if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
        return
    }
    val activity = context.findActivity() ?: run {
        onUnauthenticated()
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onUnauthenticated()
        return
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

    scope.launch {
        try {
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(
                    GoogleAuthProvider.getCredential(token, null)
                ).await()
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            onUnauthenticated()
        }
    }
}

/**
 * Interactive Google Sign-In using GetSignInWithGoogleOption (one option per request for API 36 safety).
 * Surfaces diagnostic messages (including APK SHA-1) when Play Services aborts after account selection.
 */
fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: (String?) -> Unit = {},
) {
    val activity = context.findActivity() ?: run {
        onAuthError("Unable to launch Google Sign-In without an Activity context.")
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id).trim()
    } catch (_: Exception) {
        onAuthError("Google Sign-In configuration missing: default_web_client_id not found.")
        return
    }
    if (clientId.isBlank()) {
        onAuthError("Google Sign-In configuration is empty. Re-check app/google-services.json.")
        return
    }

    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    scope.launch {
        try {
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(
                    GoogleAuthProvider.getCredential(token, null)
                ).await()
                onAuthSuccess()
            } else {
                onAuthError("Unexpected credential type returned (${cred.type}). Please try again.")
            }
        } catch (e: GetCredentialCancellationException) {
            val raw = e.errorMessage?.toString().orEmpty().ifBlank { e.message.orEmpty() }
            Log.w("Auth", "Google Sign-In cancelled/aborted: $raw", e)
            val looksLikeConfigOrServiceFailure = raw.contains("28436") ||
                raw.contains("28444") ||
                raw.contains("16:") ||
                raw.contains("10:") ||
                raw.contains("DEVELOPER_ERROR", ignoreCase = true) ||
                raw.contains("reauth", ignoreCase = true) ||
                raw.contains("blocked", ignoreCase = true) ||
                raw.contains("matching credential", ignoreCase = true)
            if (looksLikeConfigOrServiceFailure) {
                onAuthError(buildSha1MismatchHint(context, raw))
            } else {
                onAuthCancelled(
                    "Sign-in closed before completing. If you tapped an account and nothing happened, your APK signing SHA-1 may not match Firebase Console."
                )
            }
        } catch (e: NoCredentialException) {
            val raw = e.errorMessage?.toString().orEmpty().ifBlank { e.message.orEmpty() }
            Log.w("Auth", "No Google credentials available: $raw", e)
            onAuthError(
                "Google Play Services returned no usable credential (${raw.ifBlank { "NoCredential" }}). Ensure a Google account is signed in on this phone and that this APK's SHA-1 is registered in Firebase."
            )
        } catch (e: GetCredentialException) {
            val raw = e.errorMessage?.toString().orEmpty().ifBlank { e.localizedMessage.orEmpty() }
            Log.e("Auth", "Credential Manager error (${e.type}): $raw", e)
            onAuthError(buildSha1MismatchHint(context, "${e.type}: $raw"))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("Auth", "Google Sign-In failed", e)
            val raw = e.localizedMessage.orEmpty()
            val friendly = when {
                raw.contains("network", ignoreCase = true) ->
                    "Network error while contacting Firebase Auth. Check your internet connection."
                raw.contains("DEVELOPER_ERROR", ignoreCase = true) ||
                    raw.contains("10:") ||
                    raw.contains("28436") ||
                    raw.contains("28444") ||
                    raw.contains("16:") ->
                    buildSha1MismatchHint(context, raw)
                else -> raw.ifBlank { "Google Sign-In failed (${e.javaClass.simpleName}). Please try again." }
            }
            onAuthError(friendly)
        }
    }
}

private fun buildSha1MismatchHint(context: Context, detail: String): String {
    val sha1 = getInstalledAppSha1(context)
    val shaLine = if (sha1.isNotBlank()) "\nInstalled APK SHA-1: $sha1" else ""
    return "Google Sign-In was rejected by Google Play Services (usually an APK signing SHA-1 mismatch with Firebase Console).$shaLine\nDetails: ${detail.take(180)}"
}

/**
 * Clears Credential Manager state and signs out cleanly inside NonCancellable.
 */
fun signOutAccount(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {},
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w("Auth", "Failed to clear credential state: ${e.message}")
            } finally {
                Firebase.auth.signOut()
                onSignOutComplete()
            }
        }
    }
}
