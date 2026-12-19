package com.example.ui.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.example.security.ensureFirebaseInitialized
import com.example.ui.components.NovaBrandMark
import com.example.ui.components.NovaErrorBanner
import com.example.ui.theme.NovaAbyss
import com.example.ui.theme.NovaCyanAccent
import com.example.ui.theme.NovaObsidian
import com.example.ui.theme.NovaOutline
import com.example.ui.theme.NovaTextPrimary
import com.example.ui.theme.NovaTextSecondary
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.OAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private const val OEM_FAST_CANCEL_THRESHOLD_MS = 2500L

private tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun resolveDefaultWebClientId(context: Context): String? {
    val resId = context.resources.getIdentifier(
        "default_web_client_id",
        "string",
        context.packageName,
    )
    if (resId != 0) {
        val resolved = runCatching { context.getString(resId) }.getOrNull()?.takeIf { it.isNotBlank() }
        if (resolved != null) return resolved
    }
    return "479900078060-inndgqvr989j3jcov4sn0gpabk46efvs.apps.googleusercontent.com"
}

private suspend fun completeFirebaseCredentialSignIn(cred: androidx.credentials.Credential) {
    if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
        val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
        Firebase.auth.signInWithCredential(
            GoogleAuthProvider.getCredential(token, null)
        ).await()
    } else {
        error("Unexpected credential type received.")
    }
}

private suspend fun launchGoogleBrowserOAuth(activity: Activity) {
    val pending = Firebase.auth.pendingAuthResult
    if (pending != null) {
        pending.await()
        return
    }
    val provider = OAuthProvider.newBuilder("google.com")
        .addCustomParameter("prompt", "select_account")
        .build()
    Firebase.auth.startActivityForSignInWithProvider(activity, provider).await()
}

private fun formatGoogleAuthError(error: Throwable): String {
    val msg = error.localizedMessage.orEmpty()
    return when {
        msg.contains("certificate hash", ignoreCase = true) ||
            msg.contains("CERT_HASH", ignoreCase = true) ||
            msg.contains("10:", ignoreCase = true) ||
            msg.contains("DEVELOPER_ERROR", ignoreCase = true) ||
            msg.contains("12500", ignoreCase = true) ->
            "Google Sign-In couldn't verify this build. Try signing in with your browser, or continue locally."
        msg.contains("canceled", ignoreCase = true) ||
            msg.contains("cancelled", ignoreCase = true) ->
            "Sign-in was cancelled. Try again or continue locally."
        msg.isNotBlank() -> msg
        else -> "Couldn't sign in with Google. Please try again or continue locally."
    }
}

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager?,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope,
) {
    if (ensureFirebaseInitialized(context) == null) {
        onUnauthenticated()
        return
    }
    if (runCatching { Firebase.auth.currentUser }.getOrNull() != null) {
        onAuthSuccess()
        return
    }
    val activity = context.findActivity() ?: run {
        onUnauthenticated()
        return
    }
    if (credentialManager == null) {
        onUnauthenticated()
        return
    }

    scope.launch {
        try {
            val pending = Firebase.auth.pendingAuthResult
            if (pending != null) {
                pending.await()
                if (Firebase.auth.currentUser != null) {
                    onAuthSuccess()
                    return@launch
                }
            }
            val clientId = resolveDefaultWebClientId(context)
            if (clientId == null) {
                onUnauthenticated()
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

            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                completeFirebaseCredentialSignIn(cred)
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

fun onGoogleBrowserSignInClicked(
    context: Context,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
) {
    if (ensureFirebaseInitialized(context) == null) {
        onAuthError("Firebase isn't ready yet. Please retry in a moment.")
        return
    }
    val activity = context.findActivity() ?: run {
        onAuthError("Unable to open sign-in without an active screen.")
        return
    }
    scope.launch {
        try {
            launchGoogleBrowserOAuth(activity)
            onAuthSuccess()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("Auth", "Browser Google OAuth failed", e)
            onAuthError(formatGoogleAuthError(e))
        }
    }
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager?,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {},
) {
    if (ensureFirebaseInitialized(context) == null) {
        onAuthError("Firebase isn't ready yet. Continue locally below.")
        return
    }
    val activity = context.findActivity() ?: run {
        onAuthError("Unable to open sign-in without an active screen.")
        return
    }
    val clientId = resolveDefaultWebClientId(context) ?: run {
        onAuthError("Google Sign-In isn't configured for this build.")
        return
    }
    if (credentialManager == null) {
        onGoogleBrowserSignInClicked(context, onAuthSuccess, onAuthError, scope)
        return
    }

    scope.launch {
        val startMs = System.currentTimeMillis()
        try {
            val pending = Firebase.auth.pendingAuthResult
            if (pending != null) {
                pending.await()
                onAuthSuccess()
                return@launch
            }
            val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(signInOption)
                .build()
            val cred = credentialManager.getCredential(activity, request).credential
            completeFirebaseCredentialSignIn(cred)
            onAuthSuccess()
        } catch (e: GetCredentialCancellationException) {
            val elapsedMs = System.currentTimeMillis() - startMs
            if (elapsedMs < OEM_FAST_CANCEL_THRESHOLD_MS) {
                runSecondChanceGoogleSignIn(activity, credentialManager, clientId, onAuthSuccess, onAuthError)
            } else {
                onAuthCancelled()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: GetCredentialException) {
            runSecondChanceGoogleSignIn(activity, credentialManager, clientId, onAuthSuccess, onAuthError)
        } catch (e: Exception) {
            Log.e("Auth", "Google Sign-In failed", e)
            onAuthError(formatGoogleAuthError(e))
        }
    }
}

private suspend fun runSecondChanceGoogleSignIn(
    activity: Activity,
    credentialManager: CredentialManager,
    clientId: String,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
) {
    try {
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(false)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()
        val cred = credentialManager.getCredential(activity, request).credential
        completeFirebaseCredentialSignIn(cred)
        onAuthSuccess()
        return
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
    }

    try {
        launchGoogleBrowserOAuth(activity)
        onAuthSuccess()
    } catch (e: CancellationException) {
        throw e
    } catch (fallbackErr: Exception) {
        onAuthError(formatGoogleAuthError(fallbackErr))
    }
}

fun signOutUser(
    credentialManager: CredentialManager?,
    scope: CoroutineScope,
    firebaseReady: Boolean = true,
    onSignOutComplete: () -> Unit = {},
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                if (firebaseReady && credentialManager != null) {
                    credentialManager.clearCredentialState(ClearCredentialStateRequest())
                }
            } catch (e: Exception) {
                Log.w("Auth", "Failed to clear credential state: ${e.message}")
            } finally {
                if (firebaseReady) {
                    runCatching { Firebase.auth.signOut() }
                }
                onSignOutComplete()
            }
        }
    }
}

@Composable
fun AuthScreen(
    firebaseReady: Boolean = true,
    onAuthSuccess: () -> Unit,
    onEnterStandaloneMode: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) {
        runCatching { CredentialManager.create(context) }.getOrNull()
    }

    var isAutoChecking by remember { mutableStateOf(firebaseReady) }
    var isSigningIn by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(firebaseReady) {
        if (!firebaseReady) {
            isAutoChecking = false
        } else {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {
                    isAutoChecking = false
                    onAuthSuccess()
                },
                onUnauthenticated = { isAutoChecking = false },
                scope = scope,
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NovaAbyss)
            .safeDrawingPadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 460.dp)
                .align(Alignment.Center)
                .padding(horizontal = 28.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.weight(1f))

            NovaBrandMark(sizeDp = 52)
            Spacer(Modifier.height(22.dp))

            Text(
                text = "Your ideas, built live.",
                style = MaterialTheme.typography.displaySmall,
                color = NovaTextPrimary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Chat, plan, write code, and connect directly to Roblox Studio in one calm workspace.",
                style = MaterialTheme.typography.bodyLarge,
                color = NovaTextSecondary,
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.weight(1.2f))

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (errorMessage != null) {
                    NovaErrorBanner(
                        message = errorMessage.orEmpty(),
                        onDismiss = { errorMessage = null },
                    )
                }

                if (firebaseReady) {
                    Button(
                        onClick = {
                            errorMessage = null
                            isSigningIn = true
                            onGoogleSignInClicked(
                                context = context,
                                credentialManager = credentialManager,
                                onAuthSuccess = {
                                    isSigningIn = false
                                    onAuthSuccess()
                                },
                                onAuthError = { msg ->
                                    isSigningIn = false
                                    errorMessage = msg
                                },
                                scope = scope,
                                onAuthCancelled = { isSigningIn = false },
                            )
                        },
                        enabled = !isSigningIn && !isAutoChecking,
                        shape = RoundedCornerShape(99.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NovaCyanAccent,
                            contentColor = NovaObsidian,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("google_sign_in_button"),
                    ) {
                        if (isSigningIn || isAutoChecking) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = NovaObsidian,
                                strokeWidth = 2.dp,
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = if (isAutoChecking) "Checking session..." else "Signing in...",
                                style = MaterialTheme.typography.labelLarge,
                            )
                        } else {
                            Text(
                                text = "Continue with Google",
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            errorMessage = null
                            isSigningIn = true
                            onGoogleBrowserSignInClicked(
                                context = context,
                                onAuthSuccess = {
                                    isSigningIn = false
                                    onAuthSuccess()
                                },
                                onAuthError = { msg ->
                                    isSigningIn = false
                                    errorMessage = msg
                                },
                                scope = scope,
                            )
                        },
                        enabled = !isSigningIn && !isAutoChecking,
                        shape = RoundedCornerShape(99.dp),
                        border = BorderStroke(1.dp, NovaOutline),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = NovaTextPrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("google_browser_sign_in_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.OpenInBrowser,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Sign in with browser", style = MaterialTheme.typography.labelLarge)
                    }

                    TextButton(
                        onClick = {
                            errorMessage = null
                            onEnterStandaloneMode()
                        },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("enter_standalone_mode_button"),
                    ) {
                        Text(
                            text = "Use NOVA Server Engine",
                            style = MaterialTheme.typography.labelLarge,
                            color = NovaTextSecondary,
                        )
                    }
                } else {
                    Button(
                        onClick = onEnterStandaloneMode,
                        shape = RoundedCornerShape(99.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NovaCyanAccent,
                            contentColor = NovaObsidian,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("enter_standalone_mode_button"),
                    ) {
                        Text("Use NOVA Server Engine", style = MaterialTheme.typography.labelLarge)
                    }
                }

                Text(
                    text = "Google login uses Firebase AI · Without Google uses NOVA Server Engine.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NovaTextSecondary.copy(alpha = 0.78f),
                    textAlign = TextAlign.Center,
                )

                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Powered by Nova Inc.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NovaTextSecondary.copy(alpha = 0.7f),
                )
            }
        }
    }
}
