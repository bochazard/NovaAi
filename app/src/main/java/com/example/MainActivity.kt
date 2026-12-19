package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.firestore.NovaWorkspaceRepository
import com.example.data.mcp.NovaMcpOAuth
import com.example.data.model.NovaAuditLog
import com.example.data.model.NovaMessage
import com.example.data.model.NovaProject
import com.example.data.model.ReasoningMode
import com.example.data.remote.NovaBackendRepository
import com.example.data.remote.RobloxAccountLink
import com.example.data.remote.RobloxConnectionStore
import com.example.data.remote.RobloxOAuthHelper
import com.example.security.AppCheckDiagnostics
import com.example.security.configureAppCheck
import com.example.security.ensureFirebaseInitialized
import com.example.security.verifyAppCheckToken
import com.example.ui.BackendState
import com.example.ui.EngineStreamState
import com.example.ui.NovaEcosystemViewModel
import com.example.ui.PlanUiState
import com.example.ui.UiState
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOutUser
import com.example.ui.components.NovaBrandMark
import com.example.ui.components.novaBlueprintGrid
import com.example.ui.screens.McpHubScreen
import com.example.ui.screens.NovaEngineScreen
import com.example.ui.screens.StudioConnectScreen
import com.example.ui.screens.WorkspaceScreen
import com.example.ui.theme.NovaAbyss
import com.example.ui.theme.NovaAiTheme
import com.example.ui.theme.NovaCyanAccent
import com.example.ui.theme.NovaEmerald
import com.example.ui.theme.NovaObsidian
import com.example.ui.theme.NovaOnViolet
import com.example.ui.theme.NovaOutline
import com.example.ui.theme.NovaOutlineSubtle
import com.example.ui.theme.NovaSurface
import com.example.ui.theme.NovaSurfaceElevated
import com.example.ui.theme.NovaTextPrimary
import com.example.ui.theme.NovaTextSecondary
import com.example.ui.theme.NovaVioletBright
import com.example.ui.theme.NovaVioletDeep
import com.example.ui.theme.NovaVioletPrimary
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

private const val ROUTE_ENGINE = "nova_engine"
private const val ROUTE_STUDIO = "nova_connect"
private const val ROUTE_MCP = "nova_mcp"
private const val ROUTE_WORKSPACE = "nova_workspace"

private data class NovaNavDestination(
    val index: String,
    val route: String,
    val label: String,
    val dockLabel: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

private val novaDestinations = listOf(
    NovaNavDestination(
        index = "01",
        route = ROUTE_ENGINE,
        label = "Command Deck",
        dockLabel = "DECK",
        selectedIcon = Icons.Rounded.Terminal,
        unselectedIcon = Icons.Outlined.Terminal,
        testTag = "nav_engine",
    ),
    NovaNavDestination(
        index = "02",
        route = ROUTE_STUDIO,
        label = "Studio Bridge",
        dockLabel = "STUDIO",
        selectedIcon = Icons.Rounded.Dashboard,
        unselectedIcon = Icons.Outlined.Dashboard,
        testTag = "nav_studio",
    ),
    NovaNavDestination(
        index = "03",
        route = ROUTE_MCP,
        label = "Tool Matrix",
        dockLabel = "TOOLS",
        selectedIcon = Icons.Rounded.GridView,
        unselectedIcon = Icons.Outlined.GridView,
        testTag = "nav_mcp",
    ),
    NovaNavDestination(
        index = "04",
        route = ROUTE_WORKSPACE,
        label = "Vault & Audit",
        dockLabel = "VAULT",
        selectedIcon = Icons.Rounded.Dns,
        unselectedIcon = Icons.Outlined.Dns,
        testTag = "nav_workspace",
    ),
)

class MainActivity : ComponentActivity() {
    private val _pendingOAuthUri = MutableStateFlow<Uri?>(null)
    private val pendingOAuthUri: StateFlow<Uri?> = _pendingOAuthUri.asStateFlow()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        runCatching { configureAppCheck(this, intent) }
        captureIncomingOAuthUri(intent)
        runCatching { DiscordRichPresence.initialize(this) }

        setContent {
            NovaAiTheme {
                val oauthCallbackUri by pendingOAuthUri.collectAsStateWithLifecycle()
                AppContent(
                    pendingOAuthUri = oauthCallbackUri,
                    onConsumePendingOAuth = { _pendingOAuthUri.value = null },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        runCatching { DiscordRichPresence.onResume(this) }
    }

    override fun onDestroy() {
        runCatching { DiscordRichPresence.shutdown() }
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.hasExtra("FIREBASE_APPCHECK_DEBUG_TOKEN")) {
            runCatching { configureAppCheck(this, intent) }
        }
        captureIncomingOAuthUri(intent)
    }

    private fun captureIncomingOAuthUri(intent: Intent?) {
        val data = intent?.data ?: return
        if (runCatching { RobloxOAuthHelper.isRobloxOAuthCallbackUri(data) }.getOrDefault(false)) {
            _pendingOAuthUri.value = data
        }
    }
}

@Composable
fun AppContent(
    pendingOAuthUri: Uri? = null,
    onConsumePendingOAuth: () -> Unit = {},
) {
    val context = LocalContext.current
    val firebaseReady = remember(context) {
        runCatching { ensureFirebaseInitialized(context) != null }.getOrDefault(false)
    }
    LaunchedEffect(firebaseReady) {
        if (firebaseReady) {
            runCatching { verifyAppCheckToken(context, forceRefresh = false) }
        }
    }
    var currentUser by remember(firebaseReady) {
        mutableStateOf(
            if (firebaseReady) runCatching { Firebase.auth.currentUser }.getOrNull() else null
        )
    }
    var standaloneEntered by remember { mutableStateOf(false) }

    DisposableEffect(firebaseReady) {
        if (!firebaseReady) {
            onDispose { }
        } else {
            val authInstance = runCatching { Firebase.auth }.getOrNull()
            val listener = FirebaseAuth.AuthStateListener { auth ->
                currentUser = auth.currentUser
            }
            authInstance?.addAuthStateListener(listener)
            onDispose { authInstance?.removeAuthStateListener(listener) }
        }
    }

    val user = currentUser
    if (firebaseReady && user != null) {
        key(user.uid) {
            NovaAuthenticatedShell(
                currentUserId = user.uid,
                userEmail = user.email.orEmpty(),
                firebaseReady = true,
                pendingOAuthUri = pendingOAuthUri,
                onConsumePendingOAuth = onConsumePendingOAuth,
                onExitSession = {},
            )
        }
    } else if (standaloneEntered) {
        NovaAuthenticatedShell(
            currentUserId = "standalone_operator",
            userEmail = "Local & AI Mode (No Cloud Sync)",
            firebaseReady = false,
            pendingOAuthUri = pendingOAuthUri,
            onConsumePendingOAuth = onConsumePendingOAuth,
            onExitSession = { standaloneEntered = false },
        )
    } else {
        AuthScreen(
            firebaseReady = firebaseReady,
            onAuthSuccess = {
                if (firebaseReady) {
                    currentUser = runCatching { Firebase.auth.currentUser }.getOrNull()
                }
            },
            onEnterStandaloneMode = { standaloneEntered = true },
        )
    }
}

@Composable
private fun NovaAuthenticatedShell(
    currentUserId: String,
    userEmail: String,
    firebaseReady: Boolean,
    pendingOAuthUri: Uri?,
    onConsumePendingOAuth: () -> Unit,
    onExitSession: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) {
        runCatching { CredentialManager.create(context) }.getOrNull()
    }

    val viewModel: NovaEcosystemViewModel = viewModel(
        key = "${currentUserId}_$firebaseReady",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val robloxStore = RobloxConnectionStore(app.applicationContext)
                val workspaceRepo = if (firebaseReady) {
                    runCatching {
                        val databaseId = app.getString(R.string.firestore_database_id)
                        NovaWorkspaceRepository(FirebaseFirestore.getInstance(databaseId))
                    }.getOrNull()
                } else {
                    null
                }
                NovaEcosystemViewModel(
                    workspaceRepo = workspaceRepo,
                    backendRepo = NovaBackendRepository(),
                    currentUserId = currentUserId,
                    isStandaloneMode = workspaceRepo == null,
                    robloxStore = robloxStore,
                    appContext = app.applicationContext,
                )
            }
        }
    )

    val projectsState by viewModel.projectsState.collectAsStateWithLifecycle()
    val selectedProjectId by viewModel.selectedProjectId.collectAsStateWithLifecycle()
    val selectedMode by viewModel.selectedMode.collectAsStateWithLifecycle()
    val messagesState by viewModel.messagesState.collectAsStateWithLifecycle()
    val streamState by viewModel.engineStreamState.collectAsStateWithLifecycle()
    val planState by viewModel.planState.collectAsStateWithLifecycle()
    val backendState by viewModel.backendState.collectAsStateWithLifecycle()
    val studioAnalysisState by viewModel.studioAnalysisState.collectAsStateWithLifecycle()
    val robloxLink by viewModel.robloxLink.collectAsStateWithLifecycle()
    val isConnectingRoblox by viewModel.isConnectingRoblox.collectAsStateWithLifecycle()
    val auditLogsState by viewModel.auditLogsState.collectAsStateWithLifecycle()
    val bannerFeedback by viewModel.bannerFeedback.collectAsStateWithLifecycle()
    val appCheckDiagnostics by viewModel.appCheckDiagnostics.collectAsStateWithLifecycle()

    val projectsList = (projectsState as? UiState.Success)?.data.orEmpty()
    val activeProject = projectsList.firstOrNull { it.id == selectedProjectId } ?: projectsList.firstOrNull()

    LaunchedEffect(pendingOAuthUri) {
        val uri = pendingOAuthUri ?: return@LaunchedEffect
        if (uri.host == "oauth" && uri.path == "/mcp") {
            runCatching { NovaMcpOAuth.complete(uri.toString()) }
                .onSuccess { viewModel.setFeedback("MCP server authorized and linked.") }
                .onFailure { error -> viewModel.setFeedback(error.message ?: "MCP authorization failed.") }
        } else {
            viewModel.handleRobloxOAuthCallback(uri.toString())
        }
        onConsumePendingOAuth()
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(bannerFeedback) {
        if (!bannerFeedback.isNullOrBlank()) {
            snackbarHostState.showSnackbar(bannerFeedback.orEmpty())
            viewModel.clearFeedback()
        }
    }

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: ROUTE_ENGINE
    LaunchedEffect(currentRoute, selectedMode) {
        val details = when (currentRoute) {
            ROUTE_STUDIO -> "Studio Bridge"
            ROUTE_MCP -> "Tool Matrix"
            ROUTE_WORKSPACE -> "Vault & Audit"
            else -> "Command Deck"
        }
        runCatching {
            DiscordRichPresence.update(
                details = details,
                state = "NOVA • ${selectedMode.shortLabel}",
            )
        }
    }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

    val navigateTo: (String) -> Unit = { route ->
        runCatching {
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    if (drawerState.isOpen) {
        BackHandler {
            scope.launch { drawerState.close() }
        }
    }

    val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val linkOnline = backendState.status?.connected == true || backendState.manifest?.reachable == true

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(NovaAbyss),
    ) {
        val useRail = maxWidth >= 600.dp

        val shellScaffold: @Composable () -> Unit = {
            Scaffold(
                containerColor = NovaAbyss,
                contentWindowInsets = WindowInsets.safeDrawing.only(
                    WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                ),
                snackbarHost = {
                    SnackbarHost(snackbarHostState) { data ->
                        Snackbar(
                            snackbarData = data,
                            containerColor = NovaSurfaceElevated,
                            contentColor = NovaTextPrimary,
                            actionColor = NovaCyanAccent,
                            shape = RoundedCornerShape(8.dp),
                        )
                    }
                },
                topBar = {
                    NovaCommandHeader(
                        activeProjectName = activeProject?.name.orEmpty().ifBlank { "WORKSPACE" },
                        linkOnline = linkOnline,
                        showDrawerButton = !useRail,
                        onOpenDrawer = { scope.launch { drawerState.open() } },
                        onNewSession = {
                            viewModel.startNewChatSession()
                            if (currentRoute != ROUTE_ENGINE) navigateTo(ROUTE_ENGINE)
                        },
                    )
                },
                bottomBar = {
                    if (!useRail && !imeVisible) {
                        NovaOrbitalDock(
                            currentRoute = currentRoute,
                            onSelect = navigateTo,
                        )
                    }
                },
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .consumeWindowInsets(innerPadding),
                ) {
                    if (useRail) {
                        NavigationRail(
                            containerColor = NovaObsidian,
                            modifier = Modifier.padding(top = 8.dp),
                        ) {
                            novaDestinations.forEach { dest ->
                                val selected = currentRoute == dest.route
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateTo(dest.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.label,
                                        )
                                    },
                                    label = { Text(dest.dockLabel, style = MaterialTheme.typography.labelSmall) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = NovaCyanAccent,
                                        selectedTextColor = NovaCyanAccent,
                                        unselectedIconColor = NovaTextSecondary,
                                        unselectedTextColor = NovaTextSecondary,
                                        indicatorColor = NovaSurfaceElevated,
                                    ),
                                    modifier = Modifier.testTag(dest.testTag),
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .then(
                                if (useRail) Modifier.windowInsetsPadding(
                                    WindowInsets.ime.union(WindowInsets.navigationBars)
                                ) else if (imeVisible) Modifier.windowInsetsPadding(WindowInsets.ime)
                                else Modifier
                            ),
                    ) {
                        NovaNavHost(
                            navController = navController,
                            activeProject = activeProject,
                            selectedMode = selectedMode,
                            messagesState = messagesState,
                            streamState = streamState,
                            planState = planState,
                            backendState = backendState,
                            studioAnalysisState = studioAnalysisState,
                            robloxLink = robloxLink,
                            isConnectingRoblox = isConnectingRoblox,
                            auditLogsState = auditLogsState,
                            appCheckDiagnostics = appCheckDiagnostics,
                            projectsState = projectsState,
                            userEmail = userEmail,
                            currentUserId = currentUserId,
                            viewModel = viewModel,
                            onStartRobloxOAuth = { redirectUri, placeIdHint ->
                                val authUri = viewModel.startRobloxOAuthFlow(
                                    redirectUri = redirectUri,
                                    placeIdHint = placeIdHint,
                                )
                                if (authUri.scheme.equals("https", ignoreCase = true)) {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, authUri))
                                    }.onFailure {
                                        viewModel.handleRobloxOAuthCallback(
                                            "error=browser_unavailable&error_description=Unable to open system browser for Roblox OAuth."
                                        )
                                    }
                                } else {
                                    viewModel.setFeedback("Invalid Roblox authorization URL.")
                                }
                            },
                            onSignOut = {
                                if (firebaseReady) {
                                    signOutUser(
                                        credentialManager = credentialManager,
                                        scope = scope,
                                        firebaseReady = true,
                                    )
                                } else {
                                    onExitSession()
                                }
                            },
                        )
                    }
                }
            }
        }

        if (useRail) {
            shellScaffold()
        } else {
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ModalDrawerSheet(
                        drawerContainerColor = NovaObsidian,
                        drawerShape = RoundedCornerShape(topEnd = 12.dp, bottomEnd = 12.dp),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .novaBlueprintGrid()
                                .windowInsetsPadding(WindowInsets.statusBars)
                                .padding(horizontal = 14.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                NovaBrandMark(sizeDp = 36)
                                Column {
                                    Text(
                                        text = "NOVA // DECK",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = NovaTextPrimary,
                                    )
                                    Text(
                                        text = "BUILD ${BuildConfig.VERSION_NAME} · GEMINI HELIUM",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = NovaCyanAccent,
                                    )
                                }
                            }

                            Surface(
                                onClick = {
                                    scope.launch { drawerState.close() }
                                    viewModel.startNewChatSession()
                                    navigateTo(ROUTE_ENGINE)
                                },
                                color = NovaVioletPrimary,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("drawer_new_chat_button"),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, tint = NovaOnViolet)
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "NEW DIRECTIVE",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = NovaOnViolet,
                                    )
                                }
                            }

                            HorizontalDivider(color = NovaOutlineSubtle)

                            Text(
                                text = "// MODULES",
                                style = MaterialTheme.typography.labelSmall,
                                color = NovaTextSecondary,
                            )

                            novaDestinations.forEach { dest ->
                                val selected = currentRoute == dest.route
                                Surface(
                                    onClick = {
                                        scope.launch { drawerState.close() }
                                        navigateTo(dest.route)
                                    },
                                    color = if (selected) NovaSurfaceElevated else Color.Transparent,
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) NovaCyanAccent.copy(alpha = 0.45f) else Color.Transparent,
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .minimumInteractiveComponentSize()
                                        .testTag(dest.testTag),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Text(
                                            text = dest.index,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (selected) NovaCyanAccent else NovaTextSecondary,
                                        )
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.label,
                                            tint = if (selected) NovaCyanAccent else NovaTextSecondary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Text(
                                            text = dest.label.uppercase(),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) NovaTextPrimary else NovaTextSecondary,
                                        )
                                    }
                                }
                            }

                            HorizontalDivider(color = NovaOutlineSubtle)

                            Text(
                                text = "// SAVED WORKSPACES",
                                style = MaterialTheme.typography.labelSmall,
                                color = NovaTextSecondary,
                            )

                            val recentSessions = projectsList
                                .sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
                                .take(5)
                            if (recentSessions.isEmpty()) {
                                Text(
                                    text = "No workspaces initialized yet.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NovaTextSecondary,
                                )
                            } else {
                                recentSessions.forEach { session ->
                                    val isCurrent = session.id == selectedProjectId
                                    Surface(
                                        onClick = {
                                            viewModel.selectProject(session.id)
                                            scope.launch { drawerState.close() }
                                            navigateTo(ROUTE_ENGINE)
                                        },
                                        color = if (isCurrent) NovaVioletDeep else NovaSurface,
                                        shape = RoundedCornerShape(6.dp),
                                        border = BorderStroke(
                                            1.dp,
                                            if (isCurrent) NovaVioletPrimary.copy(alpha = 0.6f) else NovaOutlineSubtle,
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .minimumInteractiveComponentSize()
                                            .testTag("chat_history_${session.id}"),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(6.dp)
                                                    .background(
                                                        if (isCurrent) NovaEmerald else NovaOutline,
                                                        RoundedCornerShape(1.5.dp),
                                                    ),
                                            )
                                            Text(
                                                text = session.name.ifBlank { "Untitled" },
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                                color = NovaTextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(Modifier.weight(1f))

                            Surface(
                                color = NovaSurface,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, NovaOutlineSubtle),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = if (firebaseReady) "CLOUD SYNC ACTIVE" else "LOCAL DECK MODE",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (firebaseReady) NovaEmerald else NovaCyanAccent,
                                    )
                                    Text(
                                        text = userEmail.ifBlank { "Operator" },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = NovaTextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                },
                content = shellScaffold,
            )
        }
    }
}

/**
 * Original beveled top command bar — left brand mark + right workspace switcher & quick-new square.
 */
@Composable
private fun NovaCommandHeader(
    activeProjectName: String,
    linkOnline: Boolean,
    showDrawerButton: Boolean,
    onOpenDrawer: () -> Unit,
    onNewSession: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(NovaObsidian)
            .windowInsetsPadding(WindowInsets.statusBars),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                NovaBrandMark(sizeDp = 30)
                Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                    Text(
                        text = "NOVA",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = NovaTextPrimary,
                    )
                    Text(
                        text = "SYS // v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.labelSmall,
                        color = NovaCyanAccent,
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (showDrawerButton) {
                    Surface(
                        onClick = onOpenDrawer,
                        color = NovaSurface,
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, NovaOutline),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("drawer_menu_button"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .background(
                                        if (linkOnline) NovaEmerald else NovaVioletBright,
                                        RoundedCornerShape(1.5.dp),
                                    ),
                            )
                            Text(
                                text = activeProjectName.take(12).uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = NovaTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Switch workspace",
                                tint = NovaTextSecondary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onNewSession,
                    modifier = Modifier.testTag("new_chat_action_button"),
                ) {
                    Surface(
                        color = NovaVioletDeep,
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, NovaVioletPrimary.copy(alpha = 0.65f)),
                        modifier = Modifier.size(34.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "New directive session",
                                tint = NovaVioletBright,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
        HorizontalDivider(color = NovaOutlineSubtle)
    }
}

/**
 * Custom Orbital Dock — top glowing rail bar indicator (no Material oval pill!).
 */
@Composable
private fun NovaOrbitalDock(
    currentRoute: String,
    onSelect: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(NovaObsidian)
            .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
        HorizontalDivider(color = NovaOutline)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            novaDestinations.forEach { dest ->
                val selected = currentRoute == dest.route
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(60.dp)
                        .clickable { onSelect(dest.route) }
                        .testTag("bottom_${dest.testTag}"),
                ) {
                    // Active glowing top rail edge
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth(if (selected) 0.62f else 0f)
                            .height(2.5.dp)
                            .background(if (selected) NovaCyanAccent else Color.Transparent),
                    )
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(
                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                            contentDescription = dest.label,
                            tint = if (selected) NovaCyanAccent else NovaTextSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = dest.dockLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) NovaTextPrimary else NovaTextSecondary,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NovaNavHost(
    navController: NavHostController,
    activeProject: NovaProject?,
    selectedMode: ReasoningMode,
    messagesState: UiState<List<NovaMessage>>,
    streamState: EngineStreamState,
    planState: PlanUiState,
    backendState: BackendState,
    studioAnalysisState: UiState<String>?,
    robloxLink: RobloxAccountLink,
    isConnectingRoblox: Boolean,
    auditLogsState: UiState<List<NovaAuditLog>>,
    appCheckDiagnostics: AppCheckDiagnostics,
    projectsState: UiState<List<NovaProject>>,
    userEmail: String,
    currentUserId: String,
    viewModel: NovaEcosystemViewModel,
    onStartRobloxOAuth: (redirectUri: String, placeIdHint: String) -> Unit,
    onSignOut: () -> Unit,
) {
    NavHost(
        navController = navController,
        startDestination = ROUTE_ENGINE,
        enterTransition = { fadeIn(animationSpec = tween(180)) },
        exitTransition = { fadeOut(animationSpec = tween(140)) },
    ) {
        composable(ROUTE_ENGINE) {
            NovaEngineScreen(
                activeProject = activeProject,
                selectedMode = selectedMode,
                messagesState = messagesState,
                streamState = streamState,
                planState = planState,
                appCheckDiagnostics = appCheckDiagnostics,
                onSelectMode = viewModel::selectReasoningMode,
                onSendPrompt = viewModel::sendEnginePrompt,
                onGeneratePlan = viewModel::generateAutonomousPlan,
                onDispatchPlanStep = viewModel::dispatchPlanStepToStudio,
                onRefreshAppCheck = { viewModel.refreshAppCheckDiagnostics(forceRefresh = true) },
                onApplyDebugToken = viewModel::applyCustomAppCheckDebugToken,
                onGenerateDeviceDebugToken = viewModel::enableDeviceAppCheckDebugToken,
                onSwitchAppCheckToRecaptcha = viewModel::switchAppCheckToRecaptcha,
            )
        }
        composable(ROUTE_STUDIO) {
            StudioConnectScreen(
                activeProject = activeProject,
                backendState = backendState,
                robloxLink = robloxLink,
                isConnectingRoblox = isConnectingRoblox,
                studioAnalysisState = studioAnalysisState,
                chatHistory = (messagesState as? UiState.Success)?.data.orEmpty(),
                auditLogs = (auditLogsState as? UiState.Success)?.data.orEmpty(),
                onRefreshTelemetry = viewModel::refreshBackendTelemetry,
                onSyncWorkspace = viewModel::syncWorkspaceToBackend,
                onAnalyzeStudioOps = viewModel::analyzeAllStudioOperations,
                onStartRobloxOAuth = onStartRobloxOAuth,
                onCompleteRobloxOAuthCallback = viewModel::handleRobloxOAuthCallback,
                onConnectRoblox = viewModel::connectRobloxAccount,
                onDisconnectRoblox = viewModel::disconnectRobloxAccount,
                onTestStudioConnection = viewModel::testAndConnectStudioBridge,
                onToggleAutoReconnect = viewModel::toggleAutoReconnect,
                onExecuteOperation = viewModel::executeStudioOperation,
                onSendChatPrompt = { prompt -> viewModel.sendEnginePrompt(prompt) },
            )
        }
        composable(ROUTE_MCP) {
            McpHubScreen(
                activeProject = activeProject,
                backendState = backendState,
                robloxLink = robloxLink,
                studioAnalysisState = studioAnalysisState,
                onConnectPlugin = viewModel::connectMcpEndpointAndAnalyze,
                onAnalyzeOperations = viewModel::analyzeAllStudioOperations,
            )
        }
        composable(ROUTE_WORKSPACE) {
            WorkspaceScreen(
                userEmail = userEmail,
                userId = currentUserId,
                projectsState = projectsState,
                activeProject = activeProject,
                auditLogsState = auditLogsState,
                appCheckDiagnostics = appCheckDiagnostics,
                onSelectProject = viewModel::selectProject,
                onCreateProject = viewModel::createProject,
                onUpdateProject = viewModel::updateProjectContext,
                onDeleteProject = viewModel::deleteProject,
                onRefreshAppCheck = { viewModel.refreshAppCheckDiagnostics(forceRefresh = true) },
                onApplyDebugToken = viewModel::applyCustomAppCheckDebugToken,
                onGenerateDeviceDebugToken = viewModel::enableDeviceAppCheckDebugToken,
                onSwitchAppCheckToRecaptcha = viewModel::switchAppCheckToRecaptcha,
                onSignOut = onSignOut,
            )
        }
    }
}
