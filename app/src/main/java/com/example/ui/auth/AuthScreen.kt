package com.example.ui.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.example.BuildConfig
import com.example.R
import com.example.security.ensureFirebaseInitialized
import com.example.ui.components.NovaErrorBanner
import com.example.ui.components.novaGeminiAuroraBrush
import com.example.ui.theme.NovaAbyss
import com.example.ui.theme.NovaCyanAccent
import com.example.ui.theme.NovaEmerald
import com.example.ui.theme.NovaLavenderGlow
import com.example.ui.theme.NovaObsidian
import com.example.ui.theme.NovaOnViolet
import com.example.ui.theme.NovaOutline
import com.example.ui.theme.NovaOutlineSubtle
import com.example.ui.theme.NovaSurface
import com.example.ui.theme.NovaSurfaceElevated
import com.example.ui.theme.NovaVioletBright
import com.example.ui.theme.NovaVioletDeep
import com.example.ui.theme.NovaVioletPrimary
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
            "This build's signing SHA-1 does not match Firebase Google Sign-In. Try 'Sign in with Browser (Google)' or continue in Local Mode below."
        msg.contains("canceled", ignoreCase = true) ||
            msg.contains("cancelled", ignoreCase = true) ->
            "Google Sign-In was cancelled before completion. Tap 'Sign in with Browser (Google)' or continue in Local Mode below."
        msg.isNotBlank() -> msg
        else -> "Google Sign-In failed. Ensure a Google account or browser is available, or continue in Local Mode below."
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
        onAuthError("Firebase is not initialized yet. Verify Google configuration and retry.")
        return
    }
    val activity = context.findActivity() ?: run {
        onAuthError("Unable to launch Google Sign-In without an Activity context.")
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
        onAuthError("Firebase is not initialized yet. Use Local Mode below or verify Firebase configuration.")
        return
    }
    val activity = context.findActivity() ?: run {
        onAuthError("Unable to launch Google Sign-In without an Activity context.")
        return
    }
    val clientId = resolveDefaultWebClientId(context) ?: run {
        onAuthError("Google Sign-In configuration missing: default_web_client_id not found.")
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
                Log.w("Auth", "CredentialManager cancelled rapidly (${elapsedMs}ms); falling back to Firebase Google OAuth", e)
                runSecondChanceGoogleSignIn(activity, credentialManager, clientId, onAuthSuccess, onAuthError)
            } else {
                Log.w("Auth", "Google Sign-In flow cancelled by user after ${elapsedMs}ms", e)
                onAuthCancelled()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: GetCredentialException) {
            Log.w("Auth", "CredentialManager failed (${e.type}); falling back to Google ID / Browser OAuth", e)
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
    } catch (secondaryErr: Exception) {
        Log.w("Auth", "Secondary CredentialManager attempt failed; launching browser OAuth", secondaryErr)
    }

    try {
        launchGoogleBrowserOAuth(activity)
        onAuthSuccess()
    } catch (e: CancellationException) {
        throw e
    } catch (fallbackErr: Exception) {
        Log.e("Auth", "Firebase Google Browser OAuth failed", fallbackErr)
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

@OptIn(ExperimentalLayoutApi::class)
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
                onUnauthenticated = {
                    isAutoChecking = false
                },
                scope = scope,
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(NovaObsidian, NovaAbyss, Color(0xFF1A0F35))
                )
            )
            .safeDrawingPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 500.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Framed glowing brand logo
            Box(
                modifier = Modifier
                    .size(104.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                NovaVioletPrimary.copy(alpha = 0.55f),
                                NovaVioletDeep.copy(alpha = 0.2f),
                                Color.Transparent,
                            )
                        )
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = CircleShape,
                    color = NovaObsidian,
                    border = BorderStroke(1.5.dp, NovaVioletBright.copy(alpha = 0.5f)),
                    modifier = Modifier.size(84.dp),
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(10.dp)) {
                        Image(
                            painter = painterResource(id = R.drawable.nova_ai_logo),
                            contentDescription = "NOVA AI logo",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    color = NovaVioletDeep.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(99.dp),
                    border = BorderStroke(1.dp, NovaVioletBright.copy(alpha = 0.35f)),
                ) {
                    Text(
                        text = "NOVA AI • v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.labelSmall,
                        color = NovaVioletBright,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    )
                }
                Text(
                    text = "Meet NOVA",
                    style = MaterialTheme.typography.displaySmall.copy(
                        brush = novaGeminiAuroraBrush(),
                        fontWeight = FontWeight.Bold,
                    ),
                )
                Text(
                    text = "Autonomous engineering, Roblox Studio & MCP intelligence in one command center.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(152.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(NovaSurface),
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_nova_core_banner_1797397725384),
                    contentDescription = "NOVA Engine quantum neural core visualization",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, NovaObsidian.copy(alpha = 0.86f))
                            )
                        )
                )
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        color = NovaObsidian.copy(alpha = 0.8f),
                        shape = RoundedCornerShape(99.dp),
                        border = BorderStroke(1.dp, NovaEmerald.copy(alpha = 0.45f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(NovaEmerald),
                            )
                            Text(
                                text = "Gemini Helium Ready",
                                style = MaterialTheme.typography.labelSmall,
                                color = NovaEmerald,
                            )
                        }
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CapabilityPill(Icons.Rounded.AutoAwesome, "NOVA Engine", NovaVioletBright)
                CapabilityPill(Icons.Rounded.Terminal, "Studio Bridge", NovaCyanAccent)
                CapabilityPill(Icons.Rounded.Hub, "MCP Hub", NovaLavenderGlow)
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = NovaSurface),
                border = BorderStroke(1.dp, NovaOutline),
                shape = RoundedCornerShape(26.dp),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Surface(
                            color = NovaVioletDeep,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.size(36.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = "Zero-trust authentication",
                                    tint = NovaVioletBright,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        Column {
                            Text(
                                text = if (firebaseReady) "Unified Ecosystem Sign-In" else "Local & Studio Mode",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = if (firebaseReady) "Synced via Firebase & App Check" else "Direct backend & plugin mode",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Text(
                        text = if (firebaseReady) {
                            "Sign in with Google to synchronize project memory, autonomous plans, Studio plugin operations, and audit logs."
                        } else {
                            "Google Sign-In requires google-services.json in the build. Launch immediately in Local Mode to use NOVA, Studio Connect, and MCP Hub."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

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
                                    onAuthCancelled = {
                                        isSigningIn = false
                                    },
                                )
                            },
                            enabled = !isSigningIn && !isAutoChecking,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("google_sign_in_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = NovaVioletPrimary,
                                contentColor = NovaOnViolet,
                            ),
                            shape = RoundedCornerShape(99.dp),
                        ) {
                            if (isSigningIn || isAutoChecking) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = NovaOnViolet,
                                    strokeWidth = 2.dp,
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = if (isAutoChecking) "Checking session..." else "Signing in...",
                                    fontWeight = FontWeight.SemiBold,
                                )
                            } else {
                                Text(
                                    text = "Sign in with Google",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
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
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("google_browser_sign_in_button"),
                            shape = RoundedCornerShape(99.dp),
                            border = BorderStroke(1.dp, NovaOutline),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.OpenInBrowser,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Sign in with Browser (Google)")
                        }

                        if (errorMessage != null) {
                            OutlinedButton(
                                onClick = {
                                    errorMessage = null
                                    onEnterStandaloneMode()
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("continue_local_mode_button"),
                                shape = RoundedCornerShape(99.dp),
                                border = BorderStroke(1.dp, NovaCyanAccent.copy(alpha = 0.5f)),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.RocketLaunch,
                                    contentDescription = null,
                                    tint = NovaCyanAccent,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Continue in Local Mode", color = NovaCyanAccent)
                            }
                        }
                    } else {
                        Button(
                            onClick = onEnterStandaloneMode,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("enter_standalone_mode_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = NovaVioletPrimary,
                                contentColor = NovaOnViolet,
                            ),
                            shape = RoundedCornerShape(99.dp),
                        ) {
                            Icon(Icons.Rounded.RocketLaunch, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Enter NOVA AI",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                errorMessage = "To enable Google Sign-In in GitHub APK releases: open your GitHub repo -> Settings -> Secrets and variables -> Actions -> ensure google-services.json and DEBUG_KEYSTORE_BASE64 are present, then run the Android Test Build workflow."
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = RoundedCornerShape(99.dp),
                            border = BorderStroke(1.dp, NovaOutline),
                        ) {
                            Text("How to enable Google Sign-In")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CapabilityPill(
    icon: ImageVector,
    label: String,
    accent: Color,
) {
    Surface(
        color = NovaSurface,
        shape = RoundedCornerShape(99.dp),
        border = BorderStroke(1.dp, NovaOutlineSubtle),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
