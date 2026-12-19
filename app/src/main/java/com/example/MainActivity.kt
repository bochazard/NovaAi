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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Widgets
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
import com.example.ui.screens.McpHubScreen
import com.example.ui.screens.NovaEngineScreen
import com.example.ui.screens.StudioConnectScreen
import com.example.ui.screens.WorkspaceScreen
import com.example.ui.theme.NovaAbyss
import com.example.ui.theme.NovaAiTheme
import com.example.ui.theme.NovaEmerald
import com.example.ui.theme.NovaObsidian
import com.example.ui.theme.NovaOnViolet
import com.example.ui.theme.NovaOutlineSubtle
import com.example.ui.theme.NovaSurface
import com.example.ui.theme.NovaSurfaceElevated
import com.example.ui.theme.NovaTextPrimary
import com.example.ui.theme.NovaTextSecondary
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
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

private val novaDestinations = listOf(
    NovaNavDestination(
        route = ROUTE_ENGINE,
        label = "Chat",
        selectedIcon = Icons.Rounded.ChatBubble,
        unselectedIcon = Icons.Outlined.ChatBubbleOutline,
        testTag = "nav_engine",
    ),
    NovaNavDestination(
        route = ROUTE_STUDIO,
        label = "Studio",
        selectedIcon = Icons.Rounded.Widgets,
        unselectedIcon = Icons.Outlined.Widgets,
        testTag = "nav_studio",
    ),
    NovaNavDestination(
        route = ROUTE_MCP,
        label = "Tools",
        selectedIcon = Icons.Rounded.Extension,
        unselectedIcon = Icons.Outlined.Extension,
        testTag = "nav_mcp",
    ),
    NovaNavDestination(
        route = ROUTE_WORKSPACE,
        label = "Settings",
        selectedIcon = Icons.Rounded.Settings,
        unselectedIcon = Icons.Outlined.Settings,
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
            userEmail = "NOVA Server",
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
    val serverTokenConfigured by viewModel.serverTokenConfigured.collectAsStateWithLifecycle()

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
            ROUTE_STUDIO -> "Studio"
            ROUTE_MCP -> "Tools"
            ROUTE_WORKSPACE -> "Settings"
            else -> "Chat"
        }
        runCatching {
            DiscordRichPresence.update(
                details = details,
                state = "NOVA · ${selectedMode.shortLabel}",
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
    val headerTitle = when (currentRoute) {
        ROUTE_STUDIO -> "Studio"
        ROUTE_MCP -> "Tools"
        ROUTE_WORKSPACE -> "Settings"
        else -> activeProject?.name?.ifBlank { "NOVA" } ?: "NOVA"
    }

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
                            actionColor = NovaVioletPrimary,
                            shape = RoundedCornerShape(14.dp),
                        )
                    }
                },
                topBar = {
                    NovaCleanTopBar(
                        title = headerTitle,
                        showDrawerButton = !useRail,
                        showNewChat = currentRoute == ROUTE_ENGINE,
                        onOpenDrawer = { scope.launch { drawerState.open() } },
                        onNewChat = {
                            viewModel.startNewChatSession()
                            if (currentRoute != ROUTE_ENGINE) navigateTo(ROUTE_ENGINE)
                        },
                    )
                },
                bottomBar = {
                    if (!useRail && !imeVisible) {
                        NovaCleanBottomBar(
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
                                    label = { Text(dest.label, style = MaterialTheme.typography.labelSmall) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = NovaTextPrimary,
                                        selectedTextColor = NovaTextPrimary,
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
                            isStandaloneMode = viewModel.isStandaloneMode,
                            serverTokenConfigured = serverTokenConfigured,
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
                        drawerShape = RoundedCornerShape(topEnd = 22.dp, bottomEnd = 22.dp),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .windowInsetsPadding(WindowInsets.statusBars)
                                .windowInsetsPadding(WindowInsets.navigationBars)
                                .padding(horizontal = 16.dp, vertical = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            // Clean brand row
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(horizontal = 4.dp),
                            ) {
                                NovaBrandMark(sizeDp = 30)
                                Text(
                                    text = "NOVA",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = NovaTextPrimary,
                                )
                            }

                            // Classic ChatGPT/Claude New Chat pill
                            Surface(
                                onClick = {
                                    scope.launch { drawerState.close() }
                                    viewModel.startNewChatSession()
                                    navigateTo(ROUTE_ENGINE)
                                },
                                color = NovaSurface,
                                shape = RoundedCornerShape(99.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("drawer_new_chat_button"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.EditNote,
                                        contentDescription = null,
                                        tint = NovaVioletPrimary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Text(
                                        text = "New chat",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = NovaTextPrimary,
                                    )
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                novaDestinations.forEach { dest ->
                                    val selected = currentRoute == dest.route
                                    Surface(
                                        onClick = {
                                            scope.launch { drawerState.close() }
                                            navigateTo(dest.route)
                                        },
                                        color = if (selected) NovaSurfaceElevated else Color.Transparent,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .minimumInteractiveComponentSize()
                                            .testTag(dest.testTag),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            Icon(
                                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = dest.label,
                                                tint = if (selected) NovaTextPrimary else NovaTextSecondary,
                                                modifier = Modifier.size(20.dp),
                                            )
                                            Text(
                                                text = dest.label,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                                color = if (selected) NovaTextPrimary else NovaTextSecondary,
                                            )
                                        }
                                    }
                                }
                            }

                            HorizontalDivider(color = NovaOutlineSubtle)

                            Text(
                                text = "Recent",
                                style = MaterialTheme.typography.labelSmall,
                                color = NovaTextSecondary,
                                modifier = Modifier.padding(horizontal = 12.dp),
                            )

                            val recentSessions = projectsList
                                .sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
                                .take(6)
                            if (recentSessions.isEmpty()) {
                                Text(
                                    text = "Your conversations will appear here.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NovaTextSecondary,
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                )
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    recentSessions.forEach { session ->
                                        val isCurrent = session.id == selectedProjectId
                                        Surface(
                                            onClick = {
                                                viewModel.selectProject(session.id)
                                                scope.launch { drawerState.close() }
                                                navigateTo(ROUTE_ENGINE)
                                            },
                                            color = if (isCurrent) NovaSurfaceElevated else Color.Transparent,
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .minimumInteractiveComponentSize()
                                                .testTag("chat_history_${session.id}"),
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(
                                                    text = session.name.ifBlank { "New chat" },
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = if (isCurrent) NovaTextPrimary else NovaTextSecondary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Spacer(Modifier.weight(1f))

                            HorizontalDivider(color = NovaOutlineSubtle)

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                val initial = userEmail.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "N"
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(NovaSurfaceElevated),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = initial,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = NovaTextPrimary,
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = userEmail.ifBlank { "Account" },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = NovaTextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .background(
                                                    if (firebaseReady) NovaEmerald else NovaVioletPrimary,
                                                    CircleShape,
                                                ),
                                        )
                                        Text(
                                            text = if (firebaseReady) "Firebase AI" else "NOVA Server",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = NovaTextSecondary,
                                        )
                                    }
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
 * Calm, minimal top bar blending ChatGPT's centered selector with Claude's airy cleanliness.
 */
@Composable
private fun NovaCleanTopBar(
    title: String,
    showDrawerButton: Boolean,
    showNewChat: Boolean,
    onOpenDrawer: () -> Unit,
    onNewChat: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(NovaAbyss)
            .windowInsetsPadding(WindowInsets.statusBars)
            .height(56.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        if (showDrawerButton) {
            IconButton(
                onClick = onOpenDrawer,
                modifier = Modifier.testTag("drawer_menu_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Menu,
                    contentDescription = "Open menu",
                    tint = NovaTextPrimary,
                )
            }
        } else {
            Spacer(Modifier.size(48.dp))
        }

        Surface(
            onClick = { if (showDrawerButton) onOpenDrawer() },
            color = Color.Transparent,
            shape = RoundedCornerShape(99.dp),
            modifier = Modifier.minimumInteractiveComponentSize(),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = NovaTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (showDrawerButton) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = null,
                        tint = NovaTextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        if (showNewChat) {
            IconButton(
                onClick = onNewChat,
                modifier = Modifier.testTag("new_chat_action_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.EditNote,
                    contentDescription = "New chat",
                    tint = NovaTextPrimary,
                    modifier = Modifier.size(24.dp),
                )
            }
        } else {
            Spacer(Modifier.size(48.dp))
        }
    }
}

/**
 * Quiet, uncluttered bottom navigation bar with subtle rounded pill highlight.
 */
@Composable
private fun NovaCleanBottomBar(
    currentRoute: String,
    onSelect: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(NovaAbyss)
            .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
        HorizontalDivider(color = NovaOutlineSubtle)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(62.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            novaDestinations.forEach { dest ->
                val selected = currentRoute == dest.route
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSelect(dest.route) }
                        .testTag("bottom_${dest.testTag}"),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(99.dp))
                                .background(if (selected) NovaSurfaceElevated else Color.Transparent)
                                .padding(horizontal = 14.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                contentDescription = dest.label,
                                tint = if (selected) NovaTextPrimary else NovaTextSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Text(
                            text = dest.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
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
    isStandaloneMode: Boolean,
    serverTokenConfigured: Boolean,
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
                isStandaloneMode = isStandaloneMode,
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
                isStandaloneMode = isStandaloneMode,
                serverTokenConfigured = serverTokenConfigured,
                projectsState = projectsState,
                activeProject = activeProject,
                auditLogsState = auditLogsState,
                appCheckDiagnostics = appCheckDiagnostics,
                onSelectProject = viewModel::selectProject,
                onCreateProject = viewModel::createProject,
                onUpdateProject = viewModel::updateProjectContext,
                onDeleteProject = viewModel::deleteProject,
                onSaveServerToken = viewModel::saveNovaServerToken,
                onRefreshAppCheck = { viewModel.refreshAppCheckDiagnostics(forceRefresh = true) },
                onApplyDebugToken = viewModel::applyCustomAppCheckDebugToken,
                onGenerateDeviceDebugToken = viewModel::enableDeviceAppCheckDebugToken,
                onSwitchAppCheckToRecaptcha = viewModel::switchAppCheckToRecaptcha,
                onSignOut = onSignOut,
            )
        }
    }
}
