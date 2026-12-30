package com.lunara.tracker.data

import android.app.Activity
import com.google.android.gms.tasks.Task
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.OAuthProvider
import com.lunara.tracker.model.AuthSession
import kotlinx.coroutines.suspendCancellableCoroutine
import java.time.Instant
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { cont ->
    addOnCompleteListener { task ->
        if (task.isCanceled) {
            cont.cancel()
        } else if (task.isSuccessful) {
            cont.resume(task.result)
        } else {
            cont.resumeWithException(task.exception ?: RuntimeException("Firebase task failed"))
        }
    }
}

/**
 * Firebase Auth client replacing SupabaseAuthClient for Google Sign-In and ID token refresh.
 */
class FirebaseAuthClient(
    private val authProvider: () -> FirebaseAuth = { FirebaseAuth.getInstance() },
    private val clockEpochSeconds: () -> Long = { Instant.now().epochSecond }
) {
    private val auth: FirebaseAuth
        get() = authProvider()

    suspend fun signInWithGoogleIdToken(idToken: String): AuthResult<AuthSession> {
        if (idToken.isBlank()) {
            return AuthResult.Failure("Missing Google sign-in token.")
        }
        return runCatching {
            val credential = GoogleAuthProvider.getCredential(idToken, null)
            val result = auth.signInWithCredential(credential).awaitResult()
            val user = result.user
                ?: return AuthResult.Failure("Could not verify Google account with Firebase.")
            toSessionResult(user, forceRefresh = true)
        }.getOrElse { error ->
            AuthResult.Failure(error.message ?: "Google sign-in failed. Please try again.")
        }
    }

    suspend fun signInWithGoogleWebFallback(activity: Activity): AuthResult<AuthSession> {
        return runCatching {
            val provider = OAuthProvider.newBuilder("google.com")
                .addCustomParameter("prompt", "select_account")
                .build()
            val result = auth.startActivityForSignInWithProvider(activity, provider).awaitResult()
            val user = result.user
                ?: return AuthResult.Failure("Could not verify Google account with Firebase.")
            toSessionResult(user, forceRefresh = true)
        }.getOrElse { error ->
            AuthResult.Failure(error.message ?: "Google sign-in failed. Please try again.")
        }
    }

    suspend fun refreshCurrentSession(forceRefresh: Boolean = true): AuthResult<AuthSession> {
        val user = auth.currentUser
            ?: return AuthResult.Failure("Session expired. Sign in again.", code = "NO_FIREBASE_USER")
        return runCatching {
            toSessionResult(user, forceRefresh = forceRefresh)
        }.getOrElse { error ->
            AuthResult.Failure(
                error.message ?: "Session expired. Sign in again.",
                code = "REFRESH_FAILED"
            )
        }
    }

    fun signOut() {
        runCatching { auth.signOut() }
    }

    private suspend fun toSessionResult(
        user: FirebaseUser,
        forceRefresh: Boolean
    ): AuthResult<AuthSession> {
        val tokenResult = user.getIdToken(forceRefresh).awaitResult()
        val token = tokenResult.token
        if (token.isNullOrBlank()) {
            return AuthResult.Failure("Missing Firebase ID token.", code = "EMPTY_TOKEN")
        }
        val exp = tokenResult.expirationTimestamp.takeIf { it > 0L }
            ?: (clockEpochSeconds() + 3600L)
        return AuthResult.Success(
            AuthSession(
                accessToken = token,
                refreshToken = "",
                expiresAtEpochSeconds = exp,
                userId = user.uid,
                email = user.email.orEmpty()
            )
        )
    }
}
