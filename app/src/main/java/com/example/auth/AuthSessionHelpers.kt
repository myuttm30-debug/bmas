package com.example.auth

import android.content.Context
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
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

enum class GoogleAuthLaunchIntent {
    SIGN_IN,
    APPLY_AS_MEMBER
}

object GoogleAuthIntentHolder {
    @Volatile
    private var intent: GoogleAuthLaunchIntent = GoogleAuthLaunchIntent.SIGN_IN

    fun set(nextIntent: GoogleAuthLaunchIntent) {
        intent = nextIntent
    }

    fun peek(): GoogleAuthLaunchIntent = intent

    fun reset() {
        intent = GoogleAuthLaunchIntent.SIGN_IN
    }
}

data class ResolvedGoogleSession(
    val uid: String = "",
    val email: String = "",
    val normalizedEmail: String = "",
    val isEmailVerified: Boolean = false,
    val isGoogleProvider: Boolean = false,
    val displayName: String = "",
    val photoUrl: String? = null
)

data class AuthTokenClaims(
    val role: String = "MEMBER",
    val username: String = "",
    val mustChangePassword: Boolean = false
)

/**
 * Current signed-in Google account session summary for Profile and Settings UI.
 */
data class AuthSessionSummary(
    val uid: String = "",
    val email: String = "",
    val displayName: String = "",
    val photoUrl: String? = null,
    val role: String = "MEMBER",
    val username: String = "",
    val mustChangePassword: Boolean = false
)

/**
 * Reloads the signed-in Firebase user and inspects both FirebaseUser state, providerData,
 * and ID token claims so valid Google OAuth accounts never falsely fail verification.
 */
suspend fun resolveVerifiedGoogleSession(
    auth: FirebaseAuth = Firebase.auth,
    forceRefresh: Boolean = true,
    fallbackDisplayName: String? = null
): ResolvedGoogleSession {
    val user = auth.currentUser ?: return ResolvedGoogleSession()
    if (forceRefresh) {
        runCatching { user.reload().await() }
    }
    val freshUser = auth.currentUser ?: user
    val tokenResult = runCatching { freshUser.getIdToken(forceRefresh).await() }.getOrNull()
    val claims = tokenResult?.claims.orEmpty()

    val claimEmail = (claims["email"] as? String).orEmpty().trim()
    val providerEmail = freshUser.providerData
        .firstOrNull { it.providerId == GoogleAuthProvider.PROVIDER_ID && !it.email.isNullOrBlank() }
        ?.email
        .orEmpty()
        .trim()
    val rawEmail = freshUser.email.orEmpty().trim()
        .ifBlank { claimEmail }
        .ifBlank { providerEmail }
    val normalizedEmail = com.example.util.PhoneAndInputValidator.normalizeEmail(rawEmail).take(120)

    val firebaseMap = claims["firebase"] as? Map<*, *>
    val signInProvider = firebaseMap?.get("sign_in_provider") as? String
    val hasGoogleProvider = signInProvider == GoogleAuthProvider.PROVIDER_ID ||
        freshUser.providerData.any { it.providerId == GoogleAuthProvider.PROVIDER_ID }
    val claimEmailVerified = (claims["email_verified"] as? Boolean) == true

    val effectiveVerified = normalizedEmail.isNotBlank() && (
        freshUser.isEmailVerified ||
            claimEmailVerified ||
            hasGoogleProvider
        )

    val resolvedDisplayName = freshUser.displayName.orEmpty().trim()
        .ifBlank { fallbackDisplayName.orEmpty().trim() }
        .ifBlank { (claims["name"] as? String).orEmpty().trim() }
    val resolvedPhoto = freshUser.photoUrl?.toString()?.takeIf { it.isNotBlank() }
        ?: (claims["picture"] as? String)?.takeIf { it.isNotBlank() }

    return ResolvedGoogleSession(
        uid = freshUser.uid,
        email = rawEmail,
        normalizedEmail = normalizedEmail,
        isEmailVerified = effectiveVerified,
        isGoogleProvider = hasGoogleProvider,
        displayName = resolvedDisplayName,
        photoUrl = resolvedPhoto
    )
}

/**
 * Reads custom claims inside the signed Firebase ID token.
 */
suspend fun readTokenAuthClaims(
    auth: FirebaseAuth = Firebase.auth,
    forceRefresh: Boolean = false
): AuthTokenClaims {
    val user = auth.currentUser ?: return AuthTokenClaims()
    return try {
        val tokenResult = user.getIdToken(forceRefresh).await()
        val claims = tokenResult.claims
        val role = (claims["role"] as? String).orEmpty().ifBlank { "MEMBER" }
        val username = (claims["username"] as? String).orEmpty()
        val mustChange = (claims["mustChangePassword"] as? Boolean) ?: false
        AuthTokenClaims(
            role = role,
            username = username,
            mustChangePassword = mustChange
        )
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        AuthTokenClaims()
    }
}

/**
 * Reactive FirebaseAuth user session Flow used by AppNavigation.
 */
fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        trySend(firebaseAuth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

/**
 * Attempts silent One-Tap sign-in with previously authorized Google accounts only.
 * Gracefully falls back when no authorized credential exists or when the user dismisses it.
 */
fun attemptSilentGoogleSignIn(
    context: Context,
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    auth: FirebaseAuth = Firebase.auth,
    onSuccess: () -> Unit = {},
    onDone: () -> Unit = {}
) {
    scope.launch {
        try {
            val clientId = context.getString(R.string.default_web_client_id)
            if (clientId.isBlank()) {
                onDone()
                return@launch
            }
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(true)
                .setServerClientId(clientId)
                .setAutoSelectEnabled(true)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()
            val result = credentialManager.getCredential(
                context = context,
                request = request
            )
            val credential = result.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
                auth.signInWithCredential(
                    GoogleAuthProvider.getCredential(googleIdTokenCredential.idToken, null)
                ).await()
                runCatching { auth.currentUser?.reload()?.await() }
                runCatching { auth.currentUser?.getIdToken(true)?.await() }
                onSuccess()
            } else {
                onDone()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Silent Google sign-in cancelled", e)
            onDone()
        } catch (_: NoCredentialException) {
            onDone()
        } catch (e: Exception) {
            Log.w("Auth", "Silent Google sign-in unavailable: ${e.message}")
            onDone()
        }
    }
}

/**
 * Interactive "Continue with Google" flow via Jetpack CredentialManager and Firebase Auth.
 */
fun launchInteractiveGoogleSignIn(
    context: Context,
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    auth: FirebaseAuth = Firebase.auth,
    onSuccess: () -> Unit = {},
    onCancelled: () -> Unit = {},
    onError: (String) -> Unit = {}
) {
    scope.launch {
        try {
            val clientId = context.getString(R.string.default_web_client_id)
            if (clientId.isBlank()) {
                onError("Google সাইন-ইন কনফিগারেশন পাওয়া যায়নি।")
                return@launch
            }
            val signInWithGoogleOption = GetSignInWithGoogleOption.Builder(clientId)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(signInWithGoogleOption)
                .build()
            val result = credentialManager.getCredential(
                context = context,
                request = request
            )
            val credential = result.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
                auth.signInWithCredential(
                    GoogleAuthProvider.getCredential(googleIdTokenCredential.idToken, null)
                ).await()
                runCatching { auth.currentUser?.reload()?.await() }
                runCatching { auth.currentUser?.getIdToken(true)?.await() }
                onSuccess()
            } else {
                onError("Google অ্যাকাউন্ট যাচাই করা যায়নি। অনুগ্রহ করে আবার চেষ্টা করুন।")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Interactive Google sign-in cancelled", e)
            onCancelled()
        } catch (e: NoCredentialException) {
            Log.w("Auth", "No Google account found on device", e)
            onError("এই ডিভাইসে কোনো সক্রিয় Google অ্যাকাউন্ট পাওয়া যায়নি। অনুগ্রহ করে ফোনের Settings > Google-এ একটি অ্যাকাউন্ট যোগ করে আবার চেষ্টা করুন।")
        } catch (e: GetCredentialException) {
            Log.e("Auth", "Google sign-in credential error", e)
            onError(e.errorMessage?.toString()?.takeIf { it.isNotBlank() }
                ?: "Google সাইন-ইন সম্পন্ন করা যায়নি। অনুগ্রহ করে ইন্টারনেট সংযোগ পরীক্ষা করে আবার চেষ্টা করুন।")
        } catch (e: Exception) {
            Log.e("Auth", "Google sign-in failed", e)
            onError(e.localizedMessage ?: "Google সাইন-ইন ব্যর্থ হয়েছে।")
        }
    }
}

/**
 * Signs the user out cleanly from CredentialManager and Firebase Auth inside NonCancellable context.
 */
fun signOutUser(
    context: Context? = null,
    scope: CoroutineScope,
    auth: FirebaseAuth = Firebase.auth,
    onSignedOut: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            if (context != null) {
                runCatching {
                    CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
                }.onFailure { err ->
                    Log.w("Auth", "Failed to clear credential state: ${err.message}")
                }
            }
            auth.signOut()
            onSignedOut()
        }
    }
}
