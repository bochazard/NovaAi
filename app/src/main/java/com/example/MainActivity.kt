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
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.graphics.Brush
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
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.firestore.NovaWorkspaceRepository
import com.example.data.mcp.NovaMcpOAuth
import com.example.data.remote.NovaBackendRepository
import com.example.data.remote.RobloxConnectionStore
import com.example.data.remote.RobloxOAuthHelper
import com.example.security.configureAppCheck
import com.example.security.ensureFirebaseInitialized
import com.example.security.verifyAppCheckToken
import com.example.ui.NovaEcosystemViewModel
import com.example.ui.UiState
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOutUser
import com.example.ui.components.NovaSparkleEmblem
import com.example.ui.screens.McpHubScreen
import com.example.ui.screens.NovaEngineScreen
import com.example.ui.screens.StudioConnectScreen
import com.example.ui.screens.WorkspaceScreen
import com.example.ui.theme.NovaAbyss
import com.example.ui.theme.NovaAiTheme
import com.example.ui.theme.NovaCyanAccent
import com.example.ui.theme.NovaEmerald
import com.example.ui.theme.NovaObsidian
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
    val route: String,
    val label: String,
    val shortLabel: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

private val novaDestinations = listOf(
    NovaNavDestination(
        route = ROUTE_ENGINE,
        label = "NOVA Chat",
        shortLabel = "Chat",
        selectedIcon = Icons.Rounded.AutoAwesome,
        unselectedIcon = Icons.Outlined.AutoAwesome,
        testTag = "nav_engine",
    ),
    NovaNavDestination(
        route = ROUTE_STUDIO,
        label = "Roblox Connection",
        shortLabel = "Studio",
        selectedIcon = Icons.Rounded.Terminal,
        unselectedIcon = Icons.Outlined.Terminal,
        testTag = "nav_studio",
    ),
    NovaNavDestination(
        route = ROUTE_MCP,
        label = "Connectors (MCP)",
        shortLabel = "MCP",
        selectedIcon = Icons.Rounded.Hub,
        unselectedIcon = Icons.Outlined.Hub,
        testTag = "nav_mcp",
    ),
    NovaNavDestination(
        route = ROUTE_WORKSPACE,
        label = "Workspaces & Memory",
        shortLabel = "Spaces",
        selectedIcon = Icons.Rounded.FolderOpen,
        unselectedIcon = Icons.Outlined.FolderOpen,
        testTag = "nav_workspace",
    ),
)

class MainActivity : ComponentActivity() {
    private val _pendingOAuthUri = MutableStateFlow<Uri?>(null)
    private val pendingOAuthUri: StateFlow<Uri?> = _pendingOAuthUri.asStateFlow()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // STEP 1: Configure App Check with launch intent before setContent, ViewModels, or Firebase calls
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

@OptIn(ExperimentalMaterial3Api::class)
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
                .onSuccess { viewModel.setFeedback("MCP connector authorized and connected. NOVA discovered its tools.") }
                .onFailure { error -> viewModel.setFeedback(error.message ?: "MCP authorization failed. Reconnect and try again.") }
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
            ROUTE_STUDIO -> "Building in Roblox Studio"
            ROUTE_MCP -> "Managing MCP Connectors"
            ROUTE_WORKSPACE -> "Managing Workspaces"
            else -> "Chatting with NOVA"
        }
        runCatching {
            DiscordRichPresence.update(
                details = details,
                state = "NOVA AI • ${selectedMode.shortLabel}",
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
    val studioConnected = backendState.status?.connected == true || backendState.manifest?.reachable == true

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
                            shape = RoundedCornerShape(14.dp),
                        )
                    }
                },
                topBar = {
                    Column {
                        CenterAlignedTopAppBar(
                            colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                                containerColor = NovaObsidian,
                                titleContentColor = NovaTextPrimary,
                            ),
                            navigationIcon = {
                                if (!useRail) {
                                    IconButton(
                                        onClick = { scope.launch { drawerState.open() } },
                                        modifier = Modifier.testTag("drawer_menu_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Menu,
                                            contentDescription = "Open navigation menu",
                                            tint = NovaTextPrimary,
                                        )
                                    }
                                }
                            },
                            title = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    NovaSparkleEmblem(sizeDp = 26)
                                    Text(
                                        text = when (currentRoute) {
                                            ROUTE_STUDIO -> "Studio Connect"
                                            ROUTE_MCP -> "Connectors"
                                            ROUTE_WORKSPACE -> "Workspaces"
                                            else -> "NOVA"
                                        },
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Surface(
                                        color = NovaVioletDeep.copy(alpha = 0.7f),
                                        shape = RoundedCornerShape(99.dp),
                                        border = BorderStroke(1.dp, NovaVioletBright.copy(alpha = 0.35f)),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(6.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (studioConnected) NovaEmerald else NovaVioletBright
                                                    ),
                                            )
                                            Text(
                                                text = if (currentRoute == ROUTE_ENGINE) "Helium" else "v${BuildConfig.VERSION_NAME}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = NovaVioletBright,
                                            )
                                        }
                                    }
                                }
                            },
                            actions = {
                                IconButton(
                                    onClick = {
                                        viewModel.startNewChatSession()
                                        if (currentRoute != ROUTE_ENGINE) {
                                            navigateTo(ROUTE_ENGINE)
                                        }
                                    },
                                    modifier = Modifier.testTag("new_chat_action_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.EditNote,
                                        contentDescription = "New NOVA session",
                                        tint = NovaTextPrimary,
                                    )
                                }
                                IconButton(
                                    onClick = { navigateTo(ROUTE_WORKSPACE) },
                                    modifier = Modifier.testTag("profile_workspace_button"),
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = NovaSurfaceElevated,
                                        border = BorderStroke(1.dp, NovaVioletBright.copy(alpha = 0.5f)),
                                        modifier = Modifier.size(30.dp),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.Person,
                                                contentDescription = "Workspace and account",
                                                tint = NovaVioletBright,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                            },
                        )
                        HorizontalDivider(color = NovaOutlineSubtle)
                    }
                },
                bottomBar = {
                    if (!useRail && !imeVisible) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(NovaObsidian),
                        ) {
                            HorizontalDivider(color = NovaOutlineSubtle)
                            NavigationBar(
                                containerColor = NovaObsidian,
                                tonalElevation = 0.dp,
                                windowInsets = WindowInsets.navigationBars,
                            ) {
                                novaDestinations.forEach { dest ->
                                    val selected = currentRoute == dest.route
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { navigateTo(dest.route) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = dest.label,
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = dest.shortLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                maxLines = 1,
                                            )
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = NovaVioletBright,
                                            selectedTextColor = NovaVioletBright,
                                            unselectedIconColor = NovaTextSecondary,
                                            unselectedTextColor = NovaTextSecondary,
                                            indicatorColor = NovaVioletDeep,
                                        ),
                                        modifier = Modifier.testTag("bottom_${dest.testTag}"),
                                    )
                                }
                            }
                        }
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
                                    label = { Text(dest.shortLabel) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = NovaVioletBright,
                                        selectedTextColor = NovaVioletBright,
                                        unselectedIconColor = NovaTextSecondary,
                                        unselectedTextColor = NovaTextSecondary,
                                        indicatorColor = NovaVioletDeep,
                                    ),
                                    modifier = Modifier.testTag(dest.testTag),
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .weight(1f)
                                .windowInsetsPadding(
                                    WindowInsets.ime.union(WindowInsets.navigationBars)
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
                                firebaseReady = firebaseReady,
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
                    } else {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .then(
                                    if (imeVisible) Modifier.windowInsetsPadding(WindowInsets.ime)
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
                                firebaseReady = firebaseReady,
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
        }

        if (useRail) {
            shellScaffold()
        } else {
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ModalDrawerSheet(
                        drawerContainerColor = NovaObsidian,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(NovaObsidian, NovaAbyss)
                                    )
                                )
                                .padding(horizontal = 14.dp, vertical = 18.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                NovaSparkleEmblem(sizeDp = 40)
                                Column {
                                    Text(
                                        text = "NOVA AI",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = NovaTextPrimary,
                                    )
                                    Text(
                                        text = "v${BuildConfig.VERSION_NAME} • Helium Engine",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = NovaVioletBright,
                                    )
                                }
                            }

                            Spacer(Modifier.height(14.dp))

                            Surface(
                                onClick = {
                                    scope.launch { drawerState.close() }
                                    viewModel.startNewChatSession()
                                    navigateTo(ROUTE_ENGINE)
                                },
                                color = NovaVioletPrimary,
                                shape = RoundedCornerShape(99.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("drawer_new_chat_button"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 18.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.EditNote,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "New Chat",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                    )
                                }
                            }

                            Spacer(Modifier.height(16.dp))
                            HorizontalDivider(color = NovaOutlineSubtle)
                            Spacer(Modifier.height(10.dp))

                            novaDestinations.forEach { dest ->
                                val selected = currentRoute == dest.route
                                NavigationDrawerItem(
                                    selected = selected,
                                    onClick = {
                                        scope.launch { drawerState.close() }
                                        navigateTo(dest.route)
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.label,
                                        )
                                    },
                                    label = { Text(dest.label) },
                                    colors = NavigationDrawerItemDefaults.colors(
                                        selectedContainerColor = NovaVioletDeep,
                                        selectedIconColor = NovaVioletBright,
                                        selectedTextColor = NovaTextPrimary,
                                        unselectedIconColor = NovaTextSecondary,
                                        unselectedTextColor = NovaTextSecondary,
                                    ),
                                    modifier = Modifier
                                        .padding(vertical = 2.dp)
                                        .testTag(dest.testTag),
                                )
                            }

                            Spacer(Modifier.height(18.dp))
                            Text(
                                text = "RECENT WORKSPACES",
                                style = MaterialTheme.typography.labelSmall,
                                color = NovaTextSecondary,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            )
                            val recentSessions = projectsList
                                .sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
                                .take(6)
                            if (recentSessions.isEmpty()) {
                                Text(
                                    text = "Your workspaces will appear here.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NovaTextSecondary,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                )
                            } else {
                                recentSessions.forEach { session ->
                                    NavigationDrawerItem(
                                        selected = session.id == selectedProjectId,
                                        onClick = {
                                            viewModel.selectProject(session.id)
                                            scope.launch { drawerState.close() }
                                            navigateTo(ROUTE_ENGINE)
                                        },
                                        label = {
                                            Text(
                                                text = session.name.ifBlank { "Untitled workspace" },
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        },
                                        icon = {
                                            Icon(
                                                imageVector = Icons.Outlined.AutoAwesome,
                                                contentDescription = null,
                                            )
                                        },
                                        colors = NavigationDrawerItemDefaults.colors(
                                            selectedContainerColor = NovaSurfaceElevated,
                                            selectedIconColor = NovaCyanAccent,
                                            selectedTextColor = NovaTextPrimary,
                                            unselectedIconColor = NovaTextSecondary,
                                            unselectedTextColor = NovaTextSecondary,
                                        ),
                                        modifier = Modifier
                                            .padding(vertical = 1.dp)
                                            .testTag("chat_history_${session.id}"),
                                    )
                                }
                            }

                            Spacer(Modifier.weight(1f))
                            HorizontalDivider(color = NovaOutlineSubtle)
                            Spacer(Modifier.height(12.dp))

                            Surface(
                                color = NovaSurface,
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, NovaOutlineSubtle),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = activeProject?.name ?: "NOVA Workspace",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = NovaTextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = userEmail.ifBlank { "Google Account" },
                                        style = MaterialTheme.typography.labelSmall,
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

@Composable
private fun NovaNavHost(
    navController: androidx.navigation.NavHostController,
    activeProject: com.example.data.model.NovaProject?,
    selectedMode: com.example.data.model.ReasoningMode,
    messagesState: UiState<List<com.example.data.model.NovaMessage>>,
    streamState: com.example.ui.EngineStreamState,
    planState: com.example.ui.PlanUiState,
    backendState: com.example.ui.BackendState,
    studioAnalysisState: UiState<String>?,
    robloxLink: com.example.data.remote.RobloxAccountLink,
    isConnectingRoblox: Boolean,
    auditLogsState: UiState<List<com.example.data.model.NovaAuditLog>>,
    appCheckDiagnostics: com.example.security.AppCheckDiagnostics,
    projectsState: UiState<List<com.example.data.model.NovaProject>>,
    userEmail: String,
    currentUserId: String,
    firebaseReady: Boolean,
    viewModel: NovaEcosystemViewModel,
    onStartRobloxOAuth: (redirectUri: String, placeIdHint: String) -> Unit,
    onSignOut: () -> Unit,
) {
    NavHost(
        navController = navController,
        startDestination = ROUTE_ENGINE,
        enterTransition = { fadeIn(animationSpec = tween(200)) },
        exitTransition = { fadeOut(animationSpec = tween(160)) },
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
