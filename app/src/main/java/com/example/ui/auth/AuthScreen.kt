package com.example.ui.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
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
import com.example.ui.components.NovaBrandMark
import com.example.ui.components.NovaDeckPanel
import com.example.ui.components.NovaErrorBanner
import com.example.ui.components.NovaStatusBadge
import com.example.ui.components.novaBlueprintGrid
import com.example.ui.theme.NovaAbyss
import com.example.ui.theme.NovaCyanAccent
import com.example.ui.theme.NovaEmerald
import com.example.ui.theme.NovaObsidian
import com.example.ui.theme.NovaOnViolet
import com.example.ui.theme.NovaOutline
import com.example.ui.theme.NovaOutlineSubtle
import com.example.ui.theme.NovaSurface
import com.example.ui.theme.NovaTextPrimary
import com.example.ui.theme.NovaTextSecondary
import com.example.ui.theme.NovaVioletBright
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
            "This build's signing SHA-1 does not match Firebase Google Sign-In. Try 'Browser OAuth' or enter Local Deck mode below."
        msg.contains("canceled", ignoreCase = true) ||
            msg.contains("cancelled", ignoreCase = true) ->
            "Google Sign-In was cancelled before completion. Use 'Browser OAuth' or enter Local Deck mode below."
        msg.isNotBlank() -> msg
        else -> "Google Sign-In failed. Ensure a Google account or browser is available, or enter Local Deck mode below."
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
        onAuthError("Firebase is not initialized yet. Use Local Deck Mode below.")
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
                runSecondChanceGoogleSignIn(activity, credentialManager, clientId, onAuthSuccess, onAuthError)
            } else {
                onAuthCancelled()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: GetCredentialException) {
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
            .background(NovaObsidian)
            .novaBlueprintGrid(dotColor = NovaOutline.copy(alpha = 0.55f), stepDp = 28.dp)
            .safeDrawingPadding(),
    ) {
        // Subtle ambient core wash
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(NovaVioletPrimary.copy(alpha = 0.16f), Color.Transparent),
                        radius = 900f,
                    )
                ),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 520.dp)
                .align(Alignment.Center)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // Top technical status bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    NovaBrandMark(sizeDp = 34)
                    Column {
                        Text(
                            text = "NOVA // ACCESS GATE",
                            style = MaterialTheme.typography.labelLarge,
                            color = NovaTextPrimary,
                        )
                        Text(
                            text = "BUILD v${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.labelSmall,
                            color = NovaTextSecondary,
                        )
                    }
                }
                NovaStatusBadge(label = "Helium", dotColor = NovaEmerald)
            }

            // Left-aligned brutalist-technical display headline
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "// ORBITAL ENGINEERING CONSOLE",
                    style = MaterialTheme.typography.labelSmall,
                    color = NovaCyanAccent,
                )
                Text(
                    text = "BUILD\nBEYOND CHAT.",
                    style = MaterialTheme.typography.displaySmall,
                    color = NovaTextPrimary,
                )
                Text(
                    text = "Autonomous Luau synthesis, live Roblox Studio bridge, and MCP tool orchestration.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = NovaTextSecondary,
                )
            }

            // HUD-bracketed visor artwork
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(NovaSurface),
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_nova_core_banner_1797397725384),
                    contentDescription = "NOVA Engine quantum core visor",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, NovaObsidian.copy(alpha = 0.9f))
                            )
                        ),
                )
                // HUD corner brackets
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val m = 12.dp.toPx()
                    val len = 18.dp.toPx()
                    val stroke = 2.dp.toPx()
                    val c = NovaCyanAccent
                    // Top-left
                    drawLine(c, Offset(m, m), Offset(m + len, m), stroke)
                    drawLine(c, Offset(m, m), Offset(m, m + len), stroke)
                    // Top-right
                    drawLine(c, Offset(size.width - m, m), Offset(size.width - m - len, m), stroke)
                    drawLine(c, Offset(size.width - m, m), Offset(size.width - m, m + len), stroke)
                    // Bottom-left
                    drawLine(c, Offset(m, size.height - m), Offset(m + len, size.height - m), stroke)
                    drawLine(c, Offset(m, size.height - m), Offset(m, size.height - m - len), stroke)
                    // Bottom-right
                    drawLine(c, Offset(size.width - m, size.height - m), Offset(size.width - m - len, size.height - m), stroke)
                    drawLine(c, Offset(size.width - m, size.height - m), Offset(size.width - m, size.height - m - len), stroke)
                }
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "CORE // GEMINI HELIUM",
                        style = MaterialTheme.typography.labelSmall,
                        color = NovaCyanAccent,
                    )
                    Text(
                        text = "SEC // APP CHECK",
                        style = MaterialTheme.typography.labelSmall,
                        color = NovaEmerald,
                    )
                }
            }

            // 3-column hardware spec strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DeckSpecTile(Icons.Rounded.Terminal, "ENGINE", "4 Modes", NovaVioletBright, Modifier.weight(1f))
                DeckSpecTile(Icons.Rounded.Widgets, "STUDIO", "OAuth PKCE", NovaCyanAccent, Modifier.weight(1f))
                DeckSpecTile(Icons.Rounded.GridView, "MCP", "Tool Matrix", NovaEmerald, Modifier.weight(1f))
            }

            Spacer(Modifier.weight(1f))

            // Sharp bottom-anchored Access Deck panel
            NovaDeckPanel(
                accentColor = NovaVioletPrimary,
                containerColor = NovaSurface,
                borderColor = NovaOutline,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = "Operator authentication",
                        tint = NovaCyanAccent,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = if (firebaseReady) "OPERATOR AUTHORIZATION" else "LOCAL DECK MODE",
                        style = MaterialTheme.typography.labelLarge,
                        color = NovaTextPrimary,
                    )
                }

                Text(
                    text = if (firebaseReady) {
                        "Authenticate with Google to mount cloud workspaces, Studio telemetry, and execution audit logs."
                    } else {
                        "Cloud auth is unconfigured in this build. Enter Local Deck Mode to use NOVA, Studio Bridge, and Tool Matrix."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = NovaTextSecondary,
                )

                if (errorMessage != null) {
                    NovaErrorBanner(
                        message = errorMessage.orEmpty(),
                        onDismiss = { errorMessage = null },
                    )
                }

                HorizontalDivider(color = NovaOutlineSubtle)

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
                        shape = RoundedCornerShape(6.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NovaVioletPrimary,
                            contentColor = NovaOnViolet,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("google_sign_in_button"),
                    ) {
                        if (isSigningIn || isAutoChecking) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = NovaOnViolet,
                                strokeWidth = 2.dp,
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = if (isAutoChecking) "VERIFYING SESSION..." else "AUTHORIZING...",
                                style = MaterialTheme.typography.labelLarge,
                            )
                        } else {
                            Text(
                                text = "SIGN IN WITH GOOGLE",
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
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
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(1.dp, NovaOutline),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("google_browser_sign_in_button"),
                        ) {
                            Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("BROWSER OAUTH", style = MaterialTheme.typography.labelSmall)
                        }

                        if (errorMessage != null) {
                            OutlinedButton(
                                onClick = {
                                    errorMessage = null
                                    onEnterStandaloneMode()
                                },
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(1.dp, NovaCyanAccent.copy(alpha = 0.6f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("continue_local_mode_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.RocketLaunch,
                                    contentDescription = null,
                                    tint = NovaCyanAccent,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("LOCAL DECK", style = MaterialTheme.typography.labelSmall, color = NovaCyanAccent)
                            }
                        }
                    }
                } else {
                    Button(
                        onClick = onEnterStandaloneMode,
                        shape = RoundedCornerShape(6.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NovaVioletPrimary,
                            contentColor = NovaOnViolet,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("enter_standalone_mode_button"),
                    ) {
                        Icon(Icons.Rounded.RocketLaunch, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("LAUNCH NOVA DECK", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun DeckSpecTile(
    icon: ImageVector,
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = NovaSurface,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, NovaOutlineSubtle),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = NovaTextSecondary)
            Text(text = value, style = MaterialTheme.typography.labelMedium, color = NovaTextPrimary, maxLines = 1)
        }
    }
}
