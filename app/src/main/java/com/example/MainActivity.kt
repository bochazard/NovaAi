package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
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
import com.example.data.ai.NovaEngineRepository
import com.example.data.firestore.NovaWorkspaceRepository
import com.example.data.remote.NovaBackendRepository
import com.example.data.remote.RobloxConnectionStore
import com.example.data.remote.RobloxOAuthClient
import com.example.data.remote.RobloxOAuthCallbackBus
import com.example.security.configureAppCheck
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
import com.example.ui.theme.NovaOutline
import com.example.ui.theme.NovaSurface
import com.example.ui.theme.NovaSurfaceElevated
import com.example.ui.theme.NovaVioletBright
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.collect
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
        label = "NOVA Chat",
        selectedIcon = Icons.Rounded.AutoAwesome,
        unselectedIcon = Icons.Outlined.AutoAwesome,
        testTag = "nav_engine",
    ),
    NovaNavDestination(
        route = ROUTE_STUDIO,
        label = "Roblox Connection",
        selectedIcon = Icons.Rounded.Terminal,
        unselectedIcon = Icons.Outlined.Terminal,
        testTag = "nav_studio",
    ),
    NovaNavDestination(
        route = ROUTE_MCP,
        label = "NOVA MCP Hub",
        selectedIcon = Icons.Rounded.Hub,
        unselectedIcon = Icons.Outlined.Hub,
        testTag = "nav_mcp",
    ),
    NovaNavDestination(
        route = ROUTE_WORKSPACE,
        label = "Workspaces & Memory",
        selectedIcon = Icons.Rounded.FolderOpen,
        unselectedIcon = Icons.Outlined.FolderOpen,
        testTag = "nav_workspace",
    ),
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        RobloxOAuthCallbackBus.publish(intent?.data)

        // STEP 1: Configure App Check with launch intent before setContent, ViewModels, or Firebase calls
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            NovaAiTheme {
                AppContent()
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        RobloxOAuthCallbackBus.publish(intent.data)
    }
}

@Composable
fun AppContent() {
    val context = LocalContext.current
    val firebaseReady = remember(context) { FirebaseApp.getApps(context).isNotEmpty() }
    var currentUser by remember(firebaseReady) {
        mutableStateOf(if (firebaseReady) Firebase.auth.currentUser else null)
    }
    var standaloneEntered by remember { mutableStateOf(false) }

    DisposableEffect(firebaseReady) {
        if (!firebaseReady) {
            onDispose { }
        } else {
            val listener = FirebaseAuth.AuthStateListener { auth ->
                currentUser = auth.currentUser
            }
            Firebase.auth.addAuthStateListener(listener)
            onDispose { Firebase.auth.removeAuthStateListener(listener) }
        }
    }

    val user = currentUser
    if (firebaseReady && user != null) {
        key(user.uid) {
            NovaAuthenticatedShell(
                currentUserId = user.uid,
                userEmail = user.email.orEmpty(),
                firebaseReady = true,
                onExitSession = {},
            )
        }
    } else if (!firebaseReady && standaloneEntered) {
        NovaAuthenticatedShell(
            currentUserId = "standalone_operator",
            userEmail = "Backend Mode (No Firebase Config)",
            firebaseReady = false,
            onExitSession = { standaloneEntered = false },
        )
    } else {
        AuthScreen(
            firebaseReady = firebaseReady,
            onAuthSuccess = {
                if (firebaseReady) {
                    currentUser = Firebase.auth.currentUser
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
    onExitSession: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: NovaEcosystemViewModel = viewModel(
        key = "${currentUserId}_$firebaseReady",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val robloxStore = RobloxConnectionStore(app.applicationContext)
                val robloxOAuthClient = RobloxOAuthClient(app.applicationContext)
                val aiRepo = NovaEngineRepository()
                if (firebaseReady) {
                    val databaseId = app.getString(R.string.firestore_database_id)
                    val db = FirebaseFirestore.getInstance(databaseId)
                    NovaEcosystemViewModel(
                        workspaceRepo = NovaWorkspaceRepository(db),
                        aiRepo = aiRepo,
                        backendRepo = NovaBackendRepository(),
                        currentUserId = currentUserId,
                        isStandaloneMode = false,
                        robloxStore = robloxStore,
                        robloxOAuthClient = robloxOAuthClient,
                    )
                } else {
                    NovaEcosystemViewModel(
                        workspaceRepo = null,
                        aiRepo = aiRepo,
                        backendRepo = NovaBackendRepository(),
                        currentUserId = currentUserId,
                        isStandaloneMode = true,
                        robloxStore = robloxStore,
                        robloxOAuthClient = robloxOAuthClient,
                    )
                }
            }
        }
    )

    LaunchedEffect(viewModel) {
        RobloxOAuthCallbackBus.events.collect { callback ->
            viewModel.completeRobloxOAuth(callback)
        }
    }

    val projectsState by viewModel.projectsState.collectAsStateWithLifecycle()
    val selectedProjectId by viewModel.selectedProjectId.collectAsStateWithLifecycle()
    val selectedMode by viewModel.selectedMode.collectAsStateWithLifecycle()
    val messagesState by viewModel.messagesState.collectAsStateWithLifecycle()
    val streamState by viewModel.engineStreamState.collectAsStateWithLifecycle()
    val planState by viewModel.planState.collectAsStateWithLifecycle()
    val backendState by viewModel.backendState.collectAsStateWithLifecycle()
    val mcpDispatchState by viewModel.mcpDispatchState.collectAsStateWithLifecycle()
    val studioAnalysisState by viewModel.studioAnalysisState.collectAsStateWithLifecycle()
    val robloxLink by viewModel.robloxLink.collectAsStateWithLifecycle()
    val isConnectingRoblox by viewModel.isConnectingRoblox.collectAsStateWithLifecycle()
    val auditLogsState by viewModel.auditLogsState.collectAsStateWithLifecycle()
    val bannerFeedback by viewModel.bannerFeedback.collectAsStateWithLifecycle()

    val projectsList = (projectsState as? UiState.Success)?.data.orEmpty()
    val activeProject = projectsList.firstOrNull { it.id == selectedProjectId } ?: projectsList.firstOrNull()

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
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

    val navigateTo: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    if (drawerState.isOpen) {
        BackHandler {
            scope.launch { drawerState.close() }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        val shellScaffold: @Composable () -> Unit = {
            Scaffold(
                containerColor = NovaAbyss,
                contentWindowInsets = WindowInsets.safeDrawing.only(
                    WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                ),
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    TopAppBar(
                        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                            containerColor = NovaAbyss,
                            titleContentColor = MaterialTheme.colorScheme.onBackground,
                        ),
                        navigationIcon = {
                            if (!useRail) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    IconButton(
                                        onClick = { scope.launch { drawerState.open() } },
                                        modifier = Modifier.testTag("drawer_menu_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Menu,
                                            contentDescription = "Open navigation menu",
                                        )
                                    }
                                    TopBarModeSelector(
                                        selectedMode = selectedMode,
                                        onSelectMode = viewModel::selectReasoningMode,
                                    )
                                }
                            }
                        },
                        title = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = when (currentRoute) {
                                        ROUTE_STUDIO -> "Roblox Connect"
                                        ROUTE_MCP -> "NOVA MCP"
                                        ROUTE_WORKSPACE -> "Workspace"
                                        else -> "NOVA"
                                    },
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                if (useRail) {
                                    Surface(
                                        color = NovaSurfaceElevated,
                                        shape = RoundedCornerShape(99.dp),
                                        border = BorderStroke(1.dp, NovaOutline),
                                    ) {
                                        Text(
                                            text = BuildConfig.VERSION_NAME,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = NovaVioletBright,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                            maxLines = 1,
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
                                )
                            }
                            IconButton(
                                onClick = { navigateTo(ROUTE_WORKSPACE) },
                                modifier = Modifier.testTag("profile_workspace_button"),
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = NovaSurfaceElevated,
                                    border = BorderStroke(1.dp, NovaVioletBright.copy(alpha = 0.45f)),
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
                },
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .consumeWindowInsets(innerPadding),
                ) {
                    if (useRail) {
                        NavigationRail(containerColor = NovaAbyss) {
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
                                    label = { Text(dest.label.substringBefore(" ")) },
                                    modifier = Modifier.testTag(dest.testTag),
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .windowInsetsPadding(
                                WindowInsets.ime.union(WindowInsets.navigationBars)
                            ),
                    ) {
                        NavHost(
                            navController = navController,
                            startDestination = ROUTE_ENGINE,
                        ) {
                            composable(ROUTE_ENGINE) {
                                NovaEngineScreen(
                                    activeProject = activeProject,
                                    messagesState = messagesState,
                                    streamState = streamState,
                                    planState = planState,
                                    onSendPrompt = viewModel::sendEnginePrompt,
                                    onGeneratePlan = viewModel::generateAutonomousPlan,
                                    onDispatchPlanStep = viewModel::dispatchPlanStepToStudio,
                                )
                            }
                            composable(ROUTE_STUDIO) {
                                StudioConnectScreen(
                                    activeProject = activeProject,
                                    backendState = backendState,
                                    robloxLink = robloxLink,
                                    isConnectingRoblox = isConnectingRoblox,
                                    studioAnalysisState = studioAnalysisState,
                                    onRefreshTelemetry = viewModel::refreshBackendTelemetry,
                                    onSyncWorkspace = viewModel::syncWorkspaceToBackend,
                                    onAnalyzeStudioOps = viewModel::analyzeAllStudioOperations,
                                    onConnectRoblox = { viewModel.startRobloxOAuth(context) },
                                    onDisconnectRoblox = viewModel::disconnectRobloxAccount,
                                    onTestStudioConnection = viewModel::testAndConnectStudioBridge,
                                    onToggleAutoReconnect = viewModel::toggleAutoReconnect,
                                    onExecuteOperation = viewModel::executeStudioOperation,
                                )
                            }
                            composable(ROUTE_MCP) {
                                McpHubScreen(
                                    activeProject = activeProject,
                                    mcpDispatchState = mcpDispatchState,
                                    onDispatchTool = viewModel::dispatchMcpTool,
                                )
                            }
                            composable(ROUTE_WORKSPACE) {
                                WorkspaceScreen(
                                    userEmail = userEmail,
                                    userId = currentUserId,
                                    projectsState = projectsState,
                                    activeProject = activeProject,
                                    auditLogsState = auditLogsState,
                                    onSelectProject = viewModel::selectProject,
                                    onCreateProject = viewModel::createProject,
                                    onUpdateProject = viewModel::updateProjectContext,
                                    onDeleteProject = viewModel::deleteProject,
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
        }

        if (useRail) {
            shellScaffold()
        } else {
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ModalDrawerSheet(
                        drawerContainerColor = NovaSurface,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 12.dp, vertical = 16.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                NovaSparkleEmblem(sizeDp = 34)
                                Column {
                                    Text(
                                        text = "NOVA AI",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = "Version ${BuildConfig.VERSION_NAME}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = NovaVioletBright,
                                    )
                                }
                            }

                            Spacer(Modifier.height(10.dp))

                            Surface(
                                onClick = {
                                    scope.launch { drawerState.close() }
                                    viewModel.startNewChatSession()
                                    navigateTo(ROUTE_ENGINE)
                                },
                                color = NovaSurfaceElevated,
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
                                    Icon(Icons.Rounded.EditNote, contentDescription = null, tint = NovaVioletBright)
                                    Text("New chat", style = MaterialTheme.typography.labelLarge)
                                }
                            }

                            Spacer(Modifier.height(14.dp))
                            HorizontalDivider(color = NovaOutline.copy(alpha = 0.5f))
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
                                        selectedContainerColor = NovaSurfaceElevated,
                                        selectedIconColor = NovaVioletBright,
                                        selectedTextColor = NovaVioletBright,
                                    ),
                                    modifier = Modifier
                                        .padding(vertical = 2.dp)
                                        .testTag(dest.testTag),
                                )
                            }

                            Spacer(Modifier.weight(1f))
                            HorizontalDivider(color = NovaOutline.copy(alpha = 0.5f))
                            Spacer(Modifier.height(10.dp))

                            Text(
                                text = activeProject?.name ?: "NOVA Workspace",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 12.dp),
                            )
                            Text(
                                text = userEmail.ifBlank { "Google Account" },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
                            )
                        }
                    }
                },
                content = shellScaffold,
            )
        }
    }
}


@Composable
private fun TopBarModeSelector(
    selectedMode: com.example.data.model.ReasoningMode,
    onSelectMode: (com.example.data.model.ReasoningMode) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val compactLabel = when (selectedMode) {
        com.example.data.model.ReasoningMode.ARCHITECT -> "Arch"
        com.example.data.model.ReasoningMode.DEEP_REASONING -> "Deep"
        else -> selectedMode.label
    }
    Box {
        Surface(
            onClick = { expanded = true },
            color = NovaSurface,
            shape = RoundedCornerShape(99.dp),
            border = BorderStroke(1.dp, NovaOutline.copy(alpha = 0.7f)),
            modifier = Modifier
                .height(36.dp)
                .widthIn(max = 96.dp)
                .testTag("topbar_mode_selector"),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Psychology,
                    contentDescription = null,
                    tint = NovaVioletBright,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = compactLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
                Icon(
                    imageVector = Icons.Rounded.ExpandMore,
                    contentDescription = "Choose reasoning mode",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(15.dp),
                )
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = NovaSurface,
        ) {
            com.example.data.model.ReasoningMode.entries.forEach { mode ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(
                                text = mode.label,
                                fontWeight = if (mode == selectedMode) FontWeight.Bold else FontWeight.Medium,
                                color = if (mode == selectedMode) NovaVioletBright else MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = mode.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    onClick = {
                        expanded = false
                        onSelectMode(mode)
                    },
                )
            }
        }
    }
}
