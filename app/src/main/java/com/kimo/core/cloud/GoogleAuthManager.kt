package com.kimo.core.cloud

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import com.kimo.core.ui.icons.AppIcons
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private const val AUTH_TAG = "Auth"

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Resolves the Google Services generated `default_web_client_id` resource safely at runtime.
 * Using dynamic resource lookup avoids compile-time `R.string.default_web_client_id` failures
 * on CI runners where `app/google-services.json` is omitted or lacks a type-3 web OAuth client,
 * while `res/raw/keep.xml` ensures R8 resource shrinking preserves it in release builds.
 */
internal fun resolveDefaultWebClientId(context: Context): String {
    val resources = context.resources
    val candidatePackages = listOf(context.packageName, "com.kimo").distinct()
    for (pkg in candidatePackages) {
        val resId = resources.getIdentifier("default_web_client_id", "string", pkg)
        if (resId != 0) {
            val value = runCatching { context.getString(resId) }.getOrDefault("").trim()
            if (value.isNotEmpty()) return value
        }
    }
    return ""
}

fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        trySend(firebaseAuth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

/**
 * Silent startup auto sign-in using GetGoogleIdOption (one option per request for API 36).
 */
suspend fun attemptAutoSignIn(
    context: Context,
    onAuthenticated: (FirebaseUser) -> Unit = {},
    onCompleted: () -> Unit = {}
) {
    val auth = runCatching { Firebase.auth }.getOrNull() ?: run {
        onCompleted()
        return
    }
    val existing = auth.currentUser
    if (existing != null) {
        onAuthenticated(existing)
        onCompleted()
        return
    }
    val activity = context.findActivity() ?: run {
        onCompleted()
        return
    }
    val webClientId = resolveDefaultWebClientId(context)
    if (webClientId.isBlank()) {
        onCompleted()
        return
    }
    try {
        val credentialManager = CredentialManager.create(activity)
        val autoSignInOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(true)
            .setServerClientId(webClientId)
            .setAutoSelectEnabled(true)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(autoSignInOption)
            .build()
        val result = credentialManager.getCredential(
            request = request,
            context = activity
        )
        val credential = result.credential
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
            val firebaseCred = GoogleAuthProvider.getCredential(idToken, null)
            val authResult = auth.signInWithCredential(firebaseCred).await()
            authResult.user?.let(onAuthenticated)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: NoCredentialException) {
        // Expected on first launch when no previously authorized Google account is cached.
    } catch (e: GetCredentialCancellationException) {
        Log.w(AUTH_TAG, "Silent auto sign-in cancelled", e)
    } catch (e: Exception) {
        Log.w(AUTH_TAG, "Silent auto sign-in skipped: ${e.localizedMessage}")
    } finally {
        onCompleted()
    }
}

/**
 * Interactive Google Sign-In using GetSignInWithGoogleOption exclusively (one option per request).
 */
suspend fun onGoogleSignInClicked(
    context: Context,
    onSuccess: (FirebaseUser) -> Unit,
    onError: (String) -> Unit
) {
    val activity = context.findActivity()
    if (activity == null) {
        onError("Unable to start Google Sign-In from this screen.")
        return
    }
    val webClientId = resolveDefaultWebClientId(context)
    if (webClientId.isBlank()) {
        onError("Google Sign-In client ID is not configured.")
        return
    }
    try {
        val credentialManager = CredentialManager.create(activity)
        val signInWithGoogleOption = GetSignInWithGoogleOption.Builder(webClientId)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInWithGoogleOption)
            .build()
        val result = credentialManager.getCredential(
            request = request,
            context = activity
        )
        val credential = result.credential
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
            val firebaseCredential = GoogleAuthProvider.getCredential(googleIdTokenCredential.idToken, null)
            val authResult = Firebase.auth.signInWithCredential(firebaseCredential).await()
            val signedInUser = authResult.user
            if (signedInUser != null) {
                onSuccess(signedInUser)
            } else {
                onError("Sign-in succeeded but no user profile was returned.")
            }
        } else {
            onError("Unexpected credential type received from Google Sign-In.")
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: GetCredentialCancellationException) {
        Log.w(AUTH_TAG, "Google Sign-In cancelled (check SHA-1 / OAuth config if unexpected)", e)
        onError("Sign-in was cancelled. Select a Google account to enable Cloud Sync.")
    } catch (e: GoogleIdTokenParsingException) {
        Log.e(AUTH_TAG, "Invalid Google ID token response", e)
        onError("Could not verify Google account credentials.")
    } catch (e: GetCredentialException) {
        Log.e(AUTH_TAG, "CredentialManager error during Google Sign-In", e)
        onError(e.localizedMessage ?: "Google Sign-In failed. Please try again.")
    } catch (e: Exception) {
        Log.e(AUTH_TAG, "Firebase Google Sign-In failed", e)
        onError(e.localizedMessage ?: "Unable to sign in with Google.")
    }
}

/**
 * Signs out cleanly in NonCancellable context so credential clearing finishes before teardown.
 */
suspend fun signOutGoogleAndFirebase(context: Context) {
    withContext(NonCancellable) {
        runCatching {
            val credentialManager = CredentialManager.create(context.applicationContext)
            credentialManager.clearCredentialState(ClearCredentialStateRequest())
        }.onFailure { err ->
            Log.w(AUTH_TAG, "clearCredentialState skipped: ${err.localizedMessage}")
        }
        Firebase.auth.signOut()
    }
}

@Composable
fun KimoGoogleSignInButton(
    isLoading: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    label: String = "Continue with Google",
    testTag: String = "google_sign_in_button"
) {
    Surface(
        onClick = { if (!isLoading) onClick() },
        enabled = !isLoading,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Signing in…",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimary
                )
            } else {
                Icon(
                    imageVector = AppIcons.Verified,
                    contentDescription = "Google account sign-in",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimary
                )
            }
        }
    }
}
