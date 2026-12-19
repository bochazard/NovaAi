package com.example.ui

import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.ai.NovaAudioAttachment
import com.example.data.ai.NovaFirebaseAiEngine
import com.example.data.ai.NovaWebsiteAnalyzer
import com.example.data.audio.NovaSongNote
import com.example.data.audio.NovaSongSpec
import com.example.data.firestore.NovaWorkspaceRepository
import com.example.data.mcp.NovaMcpClient
import com.example.data.mcp.NovaMcpRegistry
import com.example.data.model.AuditChannel
import com.example.data.model.AuditStatus
import com.example.data.model.AutonomousPlan
import com.example.data.model.AutonomousPlanStep
import com.example.data.model.DEFAULT_NOVA_BACKEND_URL
import com.example.data.model.NovaAuditLog
import com.example.data.model.NovaMessage
import com.example.data.model.NovaProject
import com.example.data.model.ProjectPlatform
import com.example.data.model.ReasoningMode
import com.example.data.remote.NovaBackendRepository
import com.example.data.remote.NovaDispatchResult
import com.example.data.remote.NovaManifestInfo
import com.example.data.remote.NovaPluginStatusInfo
import com.example.data.remote.NovaPullResult
import com.example.data.remote.NovaSecurityGuard
import android.content.Context
import android.net.Uri
import com.example.data.remote.RobloxAccountLink
import com.example.data.remote.RobloxConnectionStore
import com.example.data.remote.RobloxOAuthHelper
import com.example.data.routing.ExecutionChannel
import com.example.data.routing.NovaExecutionRouter
import com.example.data.templates.NovaEcosystemAssets
import com.example.security.AppCheckDiagnostics
import com.example.security.enableDeviceDebugTokenMode
import com.example.security.saveCustomDebugToken
import com.example.security.switchToRecaptchaMode
import com.example.security.verifyAppCheckToken
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.io.ByteArrayOutputStream
import java.util.UUID

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface EngineStreamState {
    data object Idle : EngineStreamState
    data object Thinking : EngineStreamState
    data class Streaming(val partialText: String) : EngineStreamState
    data class Error(val message: String) : EngineStreamState
}

sealed interface PlanUiState {
    data object Idle : PlanUiState
    data object Loading : PlanUiState
    data class Ready(val plan: AutonomousPlan) : PlanUiState
    data class Error(val message: String) : PlanUiState
}

data class BackendState(
    val isRefreshing: Boolean = false,
    val manifest: NovaManifestInfo? = null,
    val status: NovaPluginStatusInfo? = null,
    val pullResult: NovaPullResult? = null,
    val lastDispatch: NovaDispatchResult? = null,
    val error: String? = null,
    val autoReconnect: Boolean = true,
)

@OptIn(ExperimentalCoroutinesApi::class)
class NovaEcosystemViewModel(
    private val workspaceRepo: NovaWorkspaceRepository?,
    private val backendRepo: NovaBackendRepository,
    val currentUserId: String,
    val isStandaloneMode: Boolean = workspaceRepo == null,
    private val robloxStore: RobloxConnectionStore? = null,
    private val appContext: Context? = null,
) : ViewModel() {
    private val firebaseAiEngine = NovaFirebaseAiEngine(appContext)

    private val _selectedProjectId = MutableStateFlow<String?>(null)
    val selectedProjectId: StateFlow<String?> = _selectedProjectId.asStateFlow()

    private val _selectedMode = MutableStateFlow(ReasoningMode.ARCHITECT)
    val selectedMode: StateFlow<ReasoningMode> = _selectedMode.asStateFlow()

    private val _engineStreamState = MutableStateFlow<EngineStreamState>(EngineStreamState.Idle)
    val engineStreamState: StateFlow<EngineStreamState> = _engineStreamState.asStateFlow()

    private val _planState = MutableStateFlow<PlanUiState>(PlanUiState.Idle)
    val planState: StateFlow<PlanUiState> = _planState.asStateFlow()

    private val _backendState = MutableStateFlow(BackendState())
    val backendState: StateFlow<BackendState> = _backendState.asStateFlow()

    private val _mcpDispatchState = MutableStateFlow<UiState<NovaDispatchResult>?>(null)
    val mcpDispatchState: StateFlow<UiState<NovaDispatchResult>?> = _mcpDispatchState.asStateFlow()

    private val _studioAnalysisState = MutableStateFlow<UiState<String>?>(null)
    val studioAnalysisState: StateFlow<UiState<String>?> = _studioAnalysisState.asStateFlow()

    private val _robloxLink = MutableStateFlow(robloxStore?.load(currentUserId) ?: RobloxAccountLink())
    val robloxLink: StateFlow<RobloxAccountLink> = _robloxLink.asStateFlow()

    private val _isConnectingRoblox = MutableStateFlow(false)
    val isConnectingRoblox: StateFlow<Boolean> = _isConnectingRoblox.asStateFlow()

    private val _bannerFeedback = MutableStateFlow<String?>(null)
    val bannerFeedback: StateFlow<String?> = _bannerFeedback.asStateFlow()

    private val _appCheckDiagnostics = MutableStateFlow(AppCheckDiagnostics())
    val appCheckDiagnostics: StateFlow<AppCheckDiagnostics> = _appCheckDiagnostics.asStateFlow()

    private val _serverTokenConfigured = MutableStateFlow(backendRepo.hasCustomSessionToken())
    val serverTokenConfigured: StateFlow<Boolean> = _serverTokenConfigured.asStateFlow()

    val activeAiProviderLabel: String
        get() = if (isStandaloneMode) "NOVA Server Engine" else "Firebase AI (Google)"

    // In-memory state used only when running standalone without Firebase config
    private val localProjects = MutableStateFlow(
        listOf(
            NovaProject(
                id = LOCAL_DEFAULT_PROJECT_ID,
                userId = currentUserId,
                name = "NOVA Core Workspace",
                description = "Direct HTTPS NOVA backend, Studio Connect & MCP workspace",
                platform = ProjectPlatform.ROBLOX_STUDIO.name,
                contextSummary = "Roblox Studio + MCP engineering workspace powered by NOVA Engine.",
                backendUrl = DEFAULT_NOVA_BACKEND_URL,
            )
        )
    )
    private val localMessagesByProject = MutableStateFlow<Map<String, List<NovaMessage>>>(emptyMap())
    private val localAuditLogsByProject = MutableStateFlow<Map<String, List<NovaAuditLog>>>(emptyMap())

    val projectsState: StateFlow<UiState<List<NovaProject>>> = (
        workspaceRepo?.observeProjects(currentUserId) ?: localProjects
    )
        .map<List<NovaProject>, UiState<List<NovaProject>>> { list ->
            if (_selectedProjectId.value == null && list.isNotEmpty()) {
                _selectedProjectId.value = list.first().id
            } else if (_selectedProjectId.value != null && list.none { it.id == _selectedProjectId.value }) {
                _selectedProjectId.value = list.firstOrNull()?.id
            }
            UiState.Success(list)
        }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val root = firestoreError ?: error
            Log.w(TAG, "Error observing projects", root)
            emit(UiState.Error(NovaSecurityGuard.sanitizeExceptionMessage(root, "Failed to load NOVA projects")))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading,
        )

    val messagesState: StateFlow<UiState<List<NovaMessage>>> = _selectedProjectId
        .flatMapLatest { projectId ->
            if (projectId.isNullOrBlank()) {
                flowOf(UiState.Success(emptyList()))
            } else if (workspaceRepo != null) {
                workspaceRepo.observeMessages(currentUserId, projectId)
                    .map<List<NovaMessage>, UiState<List<NovaMessage>>> { UiState.Success(it) }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val root = firestoreError ?: error
                        Log.w(TAG, "Error observing messages", root)
                        emit(UiState.Error(NovaSecurityGuard.sanitizeExceptionMessage(root, "Failed to load conversation history")))
                    }
            } else {
                localMessagesByProject.map { map -> UiState.Success(map[projectId].orEmpty()) }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading,
        )

    val auditLogsState: StateFlow<UiState<List<NovaAuditLog>>> = _selectedProjectId
        .flatMapLatest { projectId ->
            if (projectId.isNullOrBlank()) {
                flowOf(UiState.Success(emptyList()))
            } else if (workspaceRepo != null) {
                workspaceRepo.observeAuditLogs(currentUserId, projectId)
                    .map<List<NovaAuditLog>, UiState<List<NovaAuditLog>>> { UiState.Success(it) }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val root = firestoreError ?: error
                        Log.w(TAG, "Error observing audit logs", root)
                        emit(UiState.Error(NovaSecurityGuard.sanitizeExceptionMessage(root, "Failed to load audit logs")))
                    }
            } else {
                localAuditLogsByProject.map { map -> UiState.Success(map[projectId].orEmpty()) }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading,
        )

    init {
        appContext?.let { ctx ->
            val prefs = ctx.getSharedPreferences(SERVER_PREFS_NAME, Context.MODE_PRIVATE)
            val savedToken = prefs.getString(SERVER_TOKEN_KEY, "").orEmpty()
            if (savedToken.isNotBlank()) {
                backendRepo.setCustomSessionToken(savedToken)
                _serverTokenConfigured.value = true
            }
            NovaMcpRegistry.initialize(ctx)
            reconnectSavedExternalConnectors(ctx)
        }
        registerBuiltInMcpTools()
        if (workspaceRepo != null) {
            viewModelScope.launch {
                workspaceRepo.ensureDefaultProject(currentUserId).onSuccess { id ->
                    if (_selectedProjectId.value == null) {
                        _selectedProjectId.value = id
                    }
                }
            }
        } else {
            _selectedProjectId.value = LOCAL_DEFAULT_PROJECT_ID
        }
        refreshBackendTelemetry()
        if (!isStandaloneMode) {
            refreshAppCheckDiagnostics(forceRefresh = false)
        }
    }

    fun saveNovaServerToken(rawToken: String) {
        val clean = rawToken.trim()
        backendRepo.setCustomSessionToken(clean)
        _serverTokenConfigured.value = clean.isNotBlank()
        appContext?.getSharedPreferences(SERVER_PREFS_NAME, Context.MODE_PRIVATE)
            ?.edit()
            ?.apply {
                if (clean.isBlank()) remove(SERVER_TOKEN_KEY) else putString(SERVER_TOKEN_KEY, clean)
            }
            ?.apply()
        _bannerFeedback.value = if (clean.isBlank()) {
            "NOVA Server token cleared."
        } else {
            "NOVA Server token saved on this device."
        }
    }

    private fun reconnectSavedExternalConnectors(context: Context) {
        val saved = NovaMcpRegistry.savedEndpoints(context)
        if (saved.isEmpty()) return
        viewModelScope.launch {
            saved.forEach { endpoint ->
                if (NovaMcpRegistry.serverFor(endpoint) == null) {
                    runCatching {
                        val client = NovaMcpRegistry.clientFor(endpoint) ?: NovaMcpClient(endpoint)
                        val connection = client.connect()
                        NovaMcpRegistry.register(endpoint, client, connection)
                    }.onFailure { err ->
                        Log.w(TAG, "Deferred reconnect needed for $endpoint: ${err.message}")
                    }
                }
            }
        }
    }

    fun registerBuiltInMcpTools() {
        val builtInDefinitions = buildBuiltInMcpToolDefinitions()
        NovaMcpRegistry.registerBuiltIn(
            endpoint = NovaMcpRegistry.BUILTIN_ENDPOINT,
            name = "NOVA AI MCP",
            version = BuildConfig.VERSION_NAME,
            definitions = builtInDefinitions,
        ) { toolName, args ->
            val project = activeProject() ?: localProjects.value.first()
            val assetToolNames = NovaEcosystemAssets.mcpTools.map { it.name }.toSet()
            if (toolName in assetToolNames) {
                executeNovaChatTool(
                    project = project,
                    toolName = "mcp_dispatch_tool",
                    args = buildJsonObject {
                        put("toolName", toolName)
                        put("argumentsJson", args.toString())
                    },
                )
            } else {
                executeNovaChatTool(
                    project = project,
                    toolName = toolName,
                    args = args,
                    onProgress = { status ->
                        _engineStreamState.value = EngineStreamState.Streaming(status)
                    },
                )
            }
        }
    }

    private fun buildBuiltInMcpToolDefinitions(): List<NovaMcpRegistry.BuiltInToolDefinition> {
        fun schemaOf(
            props: Map<String, Pair<String, String>>,
            required: List<String> = emptyList(),
        ): JsonObject = buildJsonObject {
            put("type", "object")
            put("properties", buildJsonObject {
                props.forEach { (key, spec) ->
                    put(key, buildJsonObject {
                        put("type", spec.first)
                        put("description", spec.second)
                    })
                }
            })
            if (required.isNotEmpty()) {
                putJsonArray("required") { required.forEach { add(JsonPrimitive(it)) } }
            }
        }

        val coreStudioTools = listOf(
            NovaMcpRegistry.BuiltInToolDefinition(
                name = "studio_build_prototype",
                displayTitle = "Build complete Roblox Studio prototype",
                category = "Roblox Studio",
                description = "Queue an ordered batch of scripts, parts, lights, and models into Roblox Studio via NOVA CONNECT.",
                inputSchema = schemaOf(
                    props = mapOf(
                        "prototypeName" to ("string" to "Short name for the Studio prototype"),
                        "architecturePlan" to ("string" to "Concise summary of the prototype architecture"),
                        "stepsJson" to ("string" to "JSON array of build step objects"),
                    ),
                    required = listOf("prototypeName", "stepsJson"),
                ),
            ),
            NovaMcpRegistry.BuiltInToolDefinition(
                name = "studio_create_or_update_script",
                displayTitle = "Create or update Luau script in Studio",
                category = "Roblox Studio",
                description = "Create or update a Script, LocalScript, or ModuleScript inside Roblox Studio.",
                inputSchema = schemaOf(
                    props = mapOf(
                        "targetPath" to ("string" to "Service path such as ServerScriptService or StarterPlayer.StarterPlayerScripts"),
                        "name" to ("string" to "Script instance name"),
                        "className" to ("string" to "Script, LocalScript, or ModuleScript"),
                        "source" to ("string" to "Complete valid Luau source code"),
                    ),
                    required = listOf("targetPath", "name", "source"),
                ),
            ),
            NovaMcpRegistry.BuiltInToolDefinition(
                name = "studio_create_instance",
                displayTitle = "Create Roblox Studio instance",
                category = "Roblox Studio",
                description = "Create a Part, Model, Folder, RemoteEvent, Light, UI element, or other allowed Instance in Studio.",
                inputSchema = schemaOf(
                    props = mapOf(
                        "targetPath" to ("string" to "Parent service or instance path"),
                        "name" to ("string" to "New instance name"),
                        "className" to ("string" to "Roblox Instance class name"),
                        "propertiesJson" to ("string" to "JSON object of instance properties"),
                    ),
                    required = listOf("targetPath", "name", "className"),
                ),
            ),
            NovaMcpRegistry.BuiltInToolDefinition(
                name = "studio_set_properties",
                displayTitle = "Update Roblox instance properties",
                category = "Roblox Studio",
                description = "Update Size, Position, Color, Material, Anchored, or other properties on an existing Studio instance.",
                inputSchema = schemaOf(
                    props = mapOf(
                        "targetPath" to ("string" to "Dot-separated path to target instance"),
                        "propertiesJson" to ("string" to "JSON object of properties to apply"),
                    ),
                    required = listOf("targetPath", "propertiesJson"),
                ),
            ),
            NovaMcpRegistry.BuiltInToolDefinition(
                name = "studio_delete_instance",
                displayTitle = "Delete Roblox Studio instance",
                category = "Roblox Studio",
                description = "Remove an instance from Roblox Studio (destructive action requiring confirmation).",
                inputSchema = schemaOf(
                    props = mapOf(
                        "targetPath" to ("string" to "Parent path of the instance"),
                        "name" to ("string" to "Name of the instance to remove"),
                        "confirmDestructive" to ("boolean" to "Must be true to confirm deletion"),
                    ),
                    required = listOf("targetPath", "name", "confirmDestructive"),
                ),
                defaultPermission = NovaMcpRegistry.Permission.NEEDS_APPROVAL,
            ),
            NovaMcpRegistry.BuiltInToolDefinition(
                name = "studio_inspect_status",
                displayTitle = "Inspect Roblox Studio connection & queue",
                category = "Roblox Studio",
                description = "Read live NOVA CONNECT plugin heartbeat, active Studio place, queued operations, and linked Roblox account.",
                inputSchema = schemaOf(props = emptyMap()),
                readOnly = true,
            ),
            NovaMcpRegistry.BuiltInToolDefinition(
                name = "studio_sync_workspace",
                displayTitle = "Sync workspace context to Studio bridge",
                category = "Roblox Studio",
                description = "Push active NOVA workspace context and linked Roblox identity to the Studio backend bridge.",
                inputSchema = schemaOf(props = emptyMap()),
            ),
            NovaMcpRegistry.BuiltInToolDefinition(
                name = "connect_roblox_account",
                displayTitle = "Verify and link Roblox account & place",
                category = "Roblox Identity",
                description = "Verify a public Roblox username and optional Place ID for this workspace.",
                inputSchema = schemaOf(
                    props = mapOf(
                        "username" to ("string" to "Public Roblox username"),
                        "placeId" to ("string" to "Optional numeric Roblox Place ID"),
                    ),
                    required = listOf("username"),
                ),
            ),
            NovaMcpRegistry.BuiltInToolDefinition(
                name = "workspace_update_memory",
                displayTitle = "Update persistent project memory",
                category = "Workspace Memory",
                description = "Persist updated architectural notes and workspace summary in NOVA AI.",
                inputSchema = schemaOf(
                    props = mapOf(
                        "contextSummary" to ("string" to "Updated persistent workspace context"),
                        "description" to ("string" to "Optional project description"),
                    ),
                    required = listOf("contextSummary"),
                ),
            ),
            NovaMcpRegistry.BuiltInToolDefinition(
                name = "mcp_dispatch_tool",
                displayTitle = "Dispatch NOVA Backend MCP operation",
                category = "NOVA Backend",
                description = "Dispatch a named operation to the configured NOVA Backend MCP bridge.",
                inputSchema = schemaOf(
                    props = mapOf(
                        "toolName" to ("string" to "Backend MCP tool name"),
                        "argumentsJson" to ("string" to "JSON object of tool arguments"),
                    ),
                    required = listOf("toolName"),
                ),
            ),
            NovaMcpRegistry.BuiltInToolDefinition(
                name = "nova_generate_song",
                displayTitle = "Compose and synthesize AI song",
                category = "Creative Audio",
                description = "Compose structured music, chords, melody, bass, and lyrics with instant audio preview.",
                inputSchema = schemaOf(
                    props = mapOf(
                        "prompt" to ("string" to "Song theme, style, story or mood"),
                        "genre" to ("string" to "Genre such as Lo-Fi, Synthwave, Cyberpunk, Pop, Chiptune"),
                    ),
                    required = listOf("prompt"),
                ),
            ),
        )

        val ecosystemTools = NovaEcosystemAssets.mcpTools.map { spec ->
            NovaMcpRegistry.BuiltInToolDefinition(
                name = spec.name,
                displayTitle = when (spec.name) {
                    "nova_prompt" -> "Send engineering reasoning prompt"
                    "nova_codebase_analyze" -> "Analyze codebase & audit security"
                    "nova_api_orchestrate" -> "Orchestrate external backend APIs"
                    "nova_verify_system" -> "Verify system tests & invariants"
                    "nova_studio_telemetry_read" -> "Read Studio telemetry & queue"
                    "nova_project_sync" -> "Synchronize workspace memory across clients"
                    else -> spec.name
                },
                category = spec.category,
                description = spec.description,
                inputSchema = schemaOf(
                    props = spec.requiredParams.associateWith { param ->
                        "string" to "Required parameter: $param"
                    },
                    required = spec.requiredParams,
                ),
                readOnly = spec.name == "nova_studio_telemetry_read",
            )
        }
        return coreStudioTools + ecosystemTools
    }

    fun refreshAppCheckDiagnostics(forceRefresh: Boolean = false) {
        val ctx = appContext ?: return
        viewModelScope.launch {
            _appCheckDiagnostics.update { it.copy(isChecking = true) }
            val result = verifyAppCheckToken(ctx, forceRefresh = forceRefresh)
            _appCheckDiagnostics.value = result
        }
    }

    fun applyCustomAppCheckDebugToken(rawToken: String) {
        val ctx = appContext ?: return
        saveCustomDebugToken(ctx, rawToken).onSuccess {
            _engineStreamState.value = EngineStreamState.Idle
            _planState.value = PlanUiState.Idle
            viewModelScope.launch {
                _appCheckDiagnostics.update { it.copy(isChecking = true) }
                val result = verifyAppCheckToken(ctx, forceRefresh = true)
                _appCheckDiagnostics.value = result
                _bannerFeedback.value = if (result.tokenReady) {
                    "App Check Debug Token verified and active."
                } else {
                    "Debug token saved and installed (${result.detail})."
                }
            }
        }.onFailure { err ->
            _bannerFeedback.value = err.message ?: "Invalid debug token."
        }
    }

    fun enableDeviceAppCheckDebugToken() {
        val ctx = appContext ?: return
        val token = enableDeviceDebugTokenMode(ctx)
        _engineStreamState.value = EngineStreamState.Idle
        viewModelScope.launch {
            _appCheckDiagnostics.update { it.copy(isChecking = true, deviceDebugToken = token) }
            val result = verifyAppCheckToken(ctx, forceRefresh = true)
            _appCheckDiagnostics.value = result.copy(deviceDebugToken = result.deviceDebugToken.ifBlank { token })
            _bannerFeedback.value = if (result.tokenReady) {
                "Device Debug Token active."
            } else {
                "Copy the Device Debug Token and register it in Firebase Console → App Check → Manage debug tokens."
            }
        }
    }

    fun switchAppCheckToRecaptcha() {
        val ctx = appContext ?: return
        if (!switchToRecaptchaMode(ctx)) {
            _bannerFeedback.value = "reCAPTCHA site key is not present in this build."
            return
        }
        _engineStreamState.value = EngineStreamState.Idle
        viewModelScope.launch {
            _appCheckDiagnostics.update { it.copy(isChecking = true) }
            val result = verifyAppCheckToken(ctx, forceRefresh = true)
            _appCheckDiagnostics.value = result
            _bannerFeedback.value = if (result.tokenReady) {
                "reCAPTCHA Enterprise attestation active."
            } else {
                "reCAPTCHA check: ${result.detail}"
            }
        }
    }

    private suspend fun buildAppCheckErrorMessage(e: Exception, fallback: String): String {
        val raw = e.localizedMessage?.trim().orEmpty()
        val sanitizedRaw = NovaSecurityGuard.sanitizeExceptionMessage(e, fallback)
        if (raw.contains("App Check", ignoreCase = true) || raw.contains("403")) {
            val diag = appContext?.let { verifyAppCheckToken(it, forceRefresh = false) }
                ?.also { _appCheckDiagnostics.value = it }
            val providerDetail = diag?.let { status ->
                val detail = status.detail.ifBlank { sanitizedRaw }
                "Provider: ${status.mode}. $detail"
            } ?: sanitizedRaw
            return "Firebase App Check rejected this request (HTTP 403). $providerDetail"
        }
        return sanitizedRaw
    }

    fun activeProject(): NovaProject? {
        val current = (projectsState.value as? UiState.Success)?.data ?: return null
        return current.firstOrNull { it.id == _selectedProjectId.value } ?: current.firstOrNull()
    }

    fun selectProject(projectId: String) {
        _selectedProjectId.value = projectId
        _planState.value = PlanUiState.Idle
    }

    fun selectReasoningMode(mode: ReasoningMode) {
        _selectedMode.value = mode
    }

    fun setFeedback(message: String) {
        _bannerFeedback.value = message
    }

    fun clearFeedback() {
        _bannerFeedback.value = null
    }

    fun toggleAutoReconnect(enabled: Boolean) {
        _backendState.update { it.copy(autoReconnect = enabled) }
    }

    fun startNewChatSession() {
        _engineStreamState.value = EngineStreamState.Idle
        _planState.value = PlanUiState.Idle
        createProject(
            name = "New Chat",
            platform = ProjectPlatform.ROBLOX_STUDIO,
            description = "NOVA AI conversation",
            contextSummary = "New conversation. Ask what the user needs before assuming project details.",
        )
    }

    private suspend fun recordMessage(
        projectId: String,
        role: String,
        mode: ReasoningMode,
        content: String,
        codeSnippet: String = "",
        codeLanguage: String = "",
    ) {
        if (workspaceRepo != null) {
            workspaceRepo.addMessage(
                projectId = projectId,
                role = role,
                mode = mode,
                content = content,
                codeSnippet = codeSnippet,
                codeLanguage = codeLanguage,
            )
        } else {
            val msg = NovaMessage(
                id = UUID.randomUUID().toString(),
                userId = currentUserId,
                projectId = projectId,
                role = role,
                mode = mode.name,
                content = content,
                codeSnippet = codeSnippet,
                codeLanguage = codeLanguage,
            )
            localMessagesByProject.update { current ->
                val existing = current[projectId].orEmpty()
                current + (projectId to (existing + msg))
            }
        }
    }

    private suspend fun recordAudit(
        projectId: String,
        channel: AuditChannel,
        action: String,
        target: String,
        status: AuditStatus,
        detail: String,
    ) {
        if (workspaceRepo != null) {
            workspaceRepo.logAudit(projectId, channel, action, target, status, detail)
        } else {
            val log = NovaAuditLog(
                id = UUID.randomUUID().toString(),
                userId = currentUserId,
                projectId = projectId,
                channel = channel.name,
                action = action,
                target = target,
                status = status.name,
                detail = detail,
            )
            localAuditLogsByProject.update { current ->
                val existing = current[projectId].orEmpty()
                current + (projectId to (listOf(log) + existing).take(40))
            }
        }
    }

    fun sendEnginePrompt(
        prompt: String,
        attachedImage: Bitmap? = null,
        attachedAudio: NovaAudioAttachment? = null,
    ) {
        val rawPrompt = prompt.trim()
        val effectivePrompt = when {
            rawPrompt.isNotEmpty() -> rawPrompt
            attachedAudio != null && attachedImage != null -> "Analyze this image and music/audio clip together in detail."
            attachedAudio != null -> "Listen to and analyze this music/audio clip (genre, mood, estimated tempo, instruments, vocals/lyrics, and key takeaways)."
            attachedImage != null -> "Analyze this image in detail."
            else -> return
        }
        val project = activeProject() ?: run {
            _bannerFeedback.value = "Create or select a workspace project first."
            return
        }
        val mode = _selectedMode.value
        val recentHistory = (messagesState.value as? UiState.Success)?.data.orEmpty()
        val detectedUrl = NovaWebsiteAnalyzer.extractFirstHttpsUrl(effectivePrompt)
        val attachmentPrefix = buildList {
            if (attachedImage != null) add("[Image]")
            if (attachedAudio != null) add("[Audio: ${attachedAudio.displayName}]")
        }.joinToString(" ")
        val recordedUserText = if (attachmentPrefix.isNotEmpty()) "$attachmentPrefix $effectivePrompt" else effectivePrompt

        val isNewChatSession = project.name.trim().equals("New Chat", ignoreCase = true)
        if (isNewChatSession) {
            val derivedTitle = deriveChatTitle(effectivePrompt)
            localProjects.update { list ->
                list.map { if (it.id == project.id) it.copy(name = derivedTitle) else it }
            }
            if (workspaceRepo != null) {
                viewModelScope.launch {
                    runCatching {
                        workspaceRepo.renameProject(project.id, derivedTitle)
                    }.onFailure { Log.w(TAG, "Could not auto-rename project in Firestore.", it) }
                }
            }
        }

        viewModelScope.launch {
            _engineStreamState.value = EngineStreamState.Thinking
            // Save without blocking the first model token on Firestore latency.
            viewModelScope.launch {
                runCatching {
                    recordMessage(project.id, "USER", mode, recordedUserText)
                }.onFailure { Log.w(TAG, "Could not persist user message.", it) }
            }

            try {
                val modalities = buildList {
                    if (attachedImage != null) add("image")
                    if (attachedAudio != null) add("audio")
                    if (detectedUrl != null) add("website")
                }.ifEmpty { listOf("text") }.joinToString("+")

                val finalContent: String
                val auditAction: String
                val auditDetail: String

                if (isStandaloneMode) {
                    // Non-Google / local mode routes strictly to the NOVA Server Engine (never Firebase AI Logic).
                    val backendUrl = project.backendUrl.ifBlank { DEFAULT_NOVA_BACKEND_URL }
                    val serverResult = when {
                        attachedImage != null -> {
                            _engineStreamState.value = EngineStreamState.Streaming("Sending image to NOVA Server…")
                            val encodedImage = withContext(Dispatchers.IO) {
                                encodeBitmapToJpegBase64(attachedImage)
                            }
                            backendRepo.analyzeImageWithNovaServer(
                                baseUrl = backendUrl,
                                projectId = project.id,
                                base64Data = encodedImage,
                                mimeType = "image/jpeg",
                                filename = "attachment.jpg",
                                prompt = effectivePrompt,
                            )
                        }
                        attachedAudio != null -> {
                            if (attachedAudio.bytes.size.toLong() > NovaBackendRepository.MAX_SERVER_AUDIO_BYTES) {
                                throw IllegalArgumentException(
                                    "Audio file exceeds the 4 MB NOVA Server limit. Choose a smaller clip, or sign in with Google to use Firebase AI."
                                )
                            }
                            _engineStreamState.value = EngineStreamState.Streaming("Sending audio to NOVA Server…")
                            val encodedAudio = withContext(Dispatchers.IO) {
                                Base64.encodeToString(attachedAudio.bytes, Base64.NO_WRAP)
                            }
                            backendRepo.analyzeAudioWithNovaServer(
                                baseUrl = backendUrl,
                                projectId = project.id,
                                base64Data = encodedAudio,
                                mimeType = attachedAudio.mimeType,
                                filename = attachedAudio.displayName,
                                prompt = effectivePrompt,
                            )
                        }
                        detectedUrl != null -> {
                            _engineStreamState.value = EngineStreamState.Streaming("Reading website via NOVA Server…")
                            backendRepo.analyzeWebsiteWithNovaServer(
                                baseUrl = backendUrl,
                                projectId = project.id,
                                url = detectedUrl,
                                prompt = effectivePrompt,
                            )
                        }
                        else -> {
                            _engineStreamState.value = EngineStreamState.Streaming("Generating with NOVA Server Engine…")
                            backendRepo.generateWithNovaServer(
                                baseUrl = backendUrl,
                                projectId = project.id,
                                prompt = effectivePrompt,
                                mode = mode.name,
                                contextSummary = project.contextSummary,
                                fetchWebsite = true,
                            )
                        }
                    }

                    val dispatch = serverResult.getOrElse { err ->
                        throw IllegalStateException(
                            NovaSecurityGuard.sanitizeExceptionMessage(
                                err,
                                "Could not reach NOVA Server Engine. Check your Server URL in Settings, or sign in with Google to use Firebase AI."
                            )
                        )
                    }
                    if (!dispatch.ok) {
                        throw IllegalStateException(NovaBackendRepository.parseServerErrorMessage(dispatch))
                    }
                    val respJson = runCatching { org.json.JSONObject(dispatch.rawJson) }.getOrNull()
                    finalContent = respJson?.optString("reply")?.takeIf { it.isNotBlank() }
                        ?: dispatch.summary.takeIf { it.isNotBlank() }
                        ?: throw IllegalStateException("NOVA Server Engine returned an empty response.")
                    val provider = respJson?.optString("aiProvider")?.takeIf { it.isNotBlank() }
                        ?: respJson?.optString("provider")?.takeIf { it.isNotBlank() }
                        ?: "nova-server-engine"
                    auditAction = "nova_server_inference"
                    auditDetail = "Generated using NOVA Server Engine ($provider, modality=$modalities)."
                } else {
                    // Google Sign-In mode uses Firebase AI Logic.
                    var websiteContext = ""
                    if (detectedUrl != null) {
                        _engineStreamState.value = EngineStreamState.Streaming("Reading website…")
                        websiteContext = NovaWebsiteAnalyzer.fetchAndAnalyze(detectedUrl).fold(
                            onSuccess = { snapshot -> snapshot.toPromptContext() },
                            onFailure = { err ->
                                val safeReason = NovaSecurityGuard.sanitizeExceptionMessage(err, "Could not fetch website content.")
                                "Attempted to read website $detectedUrl, but it could not be loaded ($safeReason). Be honest that the live page was unavailable and do not invent its contents."
                            },
                        )
                    } else if (attachedAudio != null) {
                        _engineStreamState.value = EngineStreamState.Streaming("Analyzing audio…")
                    } else if (attachedImage != null) {
                        _engineStreamState.value = EngineStreamState.Streaming("Analyzing image…")
                    }

                    finalContent = firebaseAiEngine.generate(
                        prompt = effectivePrompt,
                        projectId = project.id,
                        assistantMode = mode.name,
                        projectContext = project.contextSummary,
                        recentHistory = recentHistory.map { it.role to it.content },
                        attachedImage = attachedImage,
                        attachedAudio = attachedAudio,
                        websiteContext = websiteContext,
                        onStatus = { status ->
                            _engineStreamState.value = EngineStreamState.Streaming(status)
                        },
                        onChunk = { partial ->
                            _engineStreamState.value = EngineStreamState.Streaming(partial)
                        },
                    )
                    auditAction = "firebase_ai_inference"
                    auditDetail = "Generated using Firebase AI Logic (${NovaFirebaseAiEngine.modelForMode(mode.name)}, modality=$modalities)."
                }

                val extractedCode = extractFirstCodeBlock(finalContent)
                recordMessage(
                    projectId = project.id,
                    role = "NOVA",
                    mode = mode,
                    content = finalContent,
                    codeSnippet = extractedCode.second,
                    codeLanguage = extractedCode.first,
                )
                viewModelScope.launch {
                    runCatching {
                        recordAudit(
                            projectId = project.id,
                            channel = AuditChannel.NOVA_ENGINE,
                            action = auditAction,
                            target = project.name,
                            status = AuditStatus.SUCCESS,
                            detail = auditDetail,
                        )
                    }.onFailure { Log.w(TAG, "Could not persist inference audit.", it) }
                }
                _engineStreamState.value = EngineStreamState.Idle
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "NOVA inference timed out.", e)
                val failAction = if (isStandaloneMode) "nova_server_inference" else "firebase_ai_inference"
                val failMsg = if (isStandaloneMode) {
                    "NOVA Server Engine timed out. Please try again."
                } else {
                    "NOVA cloud AI timed out. Please try again."
                }
                runCatching {
                    recordAudit(
                        projectId = project.id,
                        channel = AuditChannel.NOVA_ENGINE,
                        action = failAction,
                        target = project.name,
                        status = AuditStatus.ERROR,
                        detail = failMsg,
                    )
                }
                _engineStreamState.value = EngineStreamState.Error(failMsg)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "NOVA inference failed.", e)
                val failAction = if (isStandaloneMode) "nova_server_inference" else "firebase_ai_inference"
                val friendlyError = if (isStandaloneMode) {
                    NovaSecurityGuard.sanitizeExceptionMessage(
                        e,
                        "NOVA Server Engine could not generate a response."
                    )
                } else {
                    buildAppCheckErrorMessage(
                        e = e,
                        fallback = "NOVA cloud AI could not generate a response.",
                    )
                }
                runCatching {
                    recordAudit(
                        projectId = project.id,
                        channel = AuditChannel.NOVA_ENGINE,
                        action = failAction,
                        target = project.name,
                        status = AuditStatus.ERROR,
                        detail = friendlyError,
                    )
                }.onFailure { Log.w(TAG, "Could not persist inference error audit.", it) }
                _engineStreamState.value = EngineStreamState.Error(friendlyError)
            }
        }
    }

private fun argString(args: Map<String, JsonElement>, key: String, default: String = ""): String {
        val elem = args[key] ?: return default
        return when (elem) {
            is JsonPrimitive -> elem.contentOrNull ?: default
            else -> elem.toString()
        }
    }

    private fun argBoolean(args: Map<String, JsonElement>, key: String, default: Boolean = false): Boolean {
        val elem = args[key] ?: return default
        return if (elem is JsonPrimitive) {
            elem.booleanOrNull ?: elem.contentOrNull?.equals("true", ignoreCase = true) ?: default
        } else {
            default
        }
    }

    private suspend fun executeNovaChatTool(
        project: NovaProject,
        toolName: String,
        args: Map<String, JsonElement>,
        onProgress: (String) -> Unit = {},
    ): JsonObject {
        val backendUrl = project.backendUrl.ifBlank { DEFAULT_NOVA_BACKEND_URL }
        return when (toolName) {
            "studio_build_prototype" -> {
                val prototypeName = argString(args, "prototypeName", "NovaPrototype").trim()
                val architecturePlan = argString(args, "architecturePlan").trim()
                val stepsRaw = argString(args, "stepsJson", "[]").trim()
                val stepsArray = runCatching { org.json.JSONArray(stepsRaw) }.getOrNull()
                if (stepsArray == null || stepsArray.length() == 0) {
                    buildJsonObject {
                        put("ok", false)
                        put("error", "stepsJson must be a non-empty JSON array of Studio build operations.")
                    }
                } else {
                    recordAudit(
                        projectId = project.id,
                        channel = AuditChannel.NOVA_ENGINE,
                        action = "prototype_plan:$prototypeName",
                        target = "Workspace",
                        status = AuditStatus.SUCCESS,
                        detail = architecturePlan.take(1500).ifBlank { "Planned ${stepsArray.length()} build step(s)" },
                    )
                    var succeeded = 0
                    var failed = 0
                    val stepSummaries = mutableListOf<String>()
                    val total = stepsArray.length().coerceAtMost(40)
                    for (i in 0 until total) {
                        val item = stepsArray.optJSONObject(i) ?: continue
                        val rawAction = item.optString("action", "create_instance").trim()
                        val action = when (rawAction) {
                            "create_or_update_script", "create_instance", "set_properties" -> rawAction
                            else -> "create_instance"
                        }
                        val targetPath = item.optString("targetPath", "Workspace").trim()
                        val name = item.optString("name", "Part_${i + 1}").trim()
                        val className = item.optString(
                            "className",
                            if (action == "create_or_update_script") "Script" else "Part"
                        ).trim()
                        val propsObj = item.optJSONObject("properties")
                        val sourceOrProps = if (action == "create_or_update_script") {
                            item.optString("source", "")
                        } else {
                            propsObj?.toString() ?: item.optString("propertiesJson", "{}")
                        }
                        onProgress("Prototype '$prototypeName': building step ${i + 1}/$total — $name ($className)")
                        val stepRes = backendRepo.pushStudioArtifact(
                            baseUrl = backendUrl,
                            action = action,
                            targetPath = targetPath,
                            name = name,
                            className = className,
                            sourceOrPropertiesJson = sourceOrProps,
                            projectId = project.id,
                        )
                        stepRes.fold(
                            onSuccess = { dispatch ->
                                _backendState.update { it.copy(lastDispatch = dispatch) }
                                if (dispatch.ok) {
                                    succeeded++
                                    stepSummaries += "${i + 1}. $name ($className -> $targetPath): OK (${dispatch.summary})"
                                } else {
                                    failed++
                                    stepSummaries += "${i + 1}. $name ($className -> $targetPath): HTTP ${dispatch.httpCode} (${dispatch.summary})"
                                }
                            },
                            onFailure = { err ->
                                failed++
                                val msg = NovaSecurityGuard.sanitizeExceptionMessage(err, "Step failed")
                                stepSummaries += "${i + 1}. $name ($className -> $targetPath): ERROR ($msg)"
                            },
                        )
                    }
                    recordAudit(
                        projectId = project.id,
                        channel = AuditChannel.NOVA_CONNECT,
                        action = "studio_build_prototype:$prototypeName",
                        target = "Workspace",
                        status = if (failed == 0) AuditStatus.SUCCESS else AuditStatus.ERROR,
                        detail = "Prototype build pushed $succeeded/$total operations ($failed failed).",
                    )
                    refreshBackendTelemetry()
                    buildJsonObject {
                        put("ok", failed == 0 && succeeded > 0)
                        put("channel", "NOVA_CONNECT_STUDIO_PLUGIN")
                        put("prototypeName", prototypeName)
                        put("totalSteps", total)
                        put("succeededCount", succeeded)
                        put("failedCount", failed)
                        putJsonArray("stepResults") {
                            stepSummaries.forEach { add(JsonPrimitive(it)) }
                        }
                    }
                }
            }
            "studio_create_or_update_script" -> {
                val targetPath = argString(args, "targetPath", "ServerScriptService").trim()
                val name = argString(args, "name", "NovaScript").trim()
                val className = argString(args, "className", "Script").trim()
                val source = argString(args, "source")
                val res = backendRepo.pushStudioArtifact(
                    baseUrl = backendUrl,
                    action = "create_or_update_script",
                    targetPath = targetPath,
                    name = name,
                    className = className,
                    sourceOrPropertiesJson = source,
                    projectId = project.id,
                )
                handleStudioToolResult(project, "create_or_update_script", "$targetPath.$name", res)
            }
            "studio_create_instance" -> {
                val targetPath = argString(args, "targetPath", "Workspace").trim()
                val name = argString(args, "name", "NovaObject").trim()
                val className = argString(args, "className", "Folder").trim()
                val propertiesJson = argString(args, "propertiesJson", "{}").ifBlank { "{}" }
                val res = backendRepo.pushStudioArtifact(
                    baseUrl = backendUrl,
                    action = "create_instance",
                    targetPath = targetPath,
                    name = name,
                    className = className,
                    sourceOrPropertiesJson = propertiesJson,
                    projectId = project.id,
                )
                handleStudioToolResult(project, "create_instance", "$targetPath.$name", res)
            }
            "studio_set_properties" -> {
                val targetPath = argString(args, "targetPath", "Workspace").trim()
                val propertiesJson = argString(args, "propertiesJson", "{}").ifBlank { "{}" }
                val instanceName = targetPath.substringAfterLast('.', targetPath).ifBlank { "Instance" }
                val res = backendRepo.pushStudioArtifact(
                    baseUrl = backendUrl,
                    action = "set_properties",
                    targetPath = targetPath,
                    name = instanceName,
                    className = "Instance",
                    sourceOrPropertiesJson = propertiesJson,
                    projectId = project.id,
                )
                handleStudioToolResult(project, "set_properties", targetPath, res)
            }
            "studio_delete_instance" -> {
                val targetPath = argString(args, "targetPath", "Workspace").trim()
                val name = argString(args, "name").trim()
                val confirmed = argBoolean(args, "confirmDestructive", false)
                if (!confirmed) {
                    buildJsonObject {
                        put("ok", false)
                        put("error", "Deletion aborted: confirmDestructive must be true.")
                    }
                } else {
                    val res = backendRepo.pushStudioArtifact(
                        baseUrl = backendUrl,
                        action = "delete_instance",
                        targetPath = targetPath,
                        name = name,
                        className = "Instance",
                        sourceOrPropertiesJson = "{}",
                        projectId = project.id,
                    )
                    handleStudioToolResult(project, "delete_instance", "$targetPath.$name", res)
                }
            }
            "studio_inspect_status" -> {
                val manifestRes = backendRepo.fetchManifest(backendUrl)
                val statusRes = backendRepo.fetchPluginStatus(backendUrl)
                val pullRes = backendRepo.pullPendingOperations(backendUrl)
                val updatedManifest = manifestRes.getOrNull() ?: _backendState.value.manifest
                val updatedStatus = statusRes.getOrNull() ?: _backendState.value.status
                val updatedPull = pullRes.getOrNull() ?: _backendState.value.pullResult
                _backendState.update {
                    it.copy(
                        isRefreshing = false,
                        manifest = updatedManifest,
                        status = updatedStatus,
                        pullResult = updatedPull,
                    )
                }
                val link = _robloxLink.value
                recordAudit(
                    projectId = project.id,
                    channel = AuditChannel.NOVA_CONNECT,
                    action = "studio_inspect_status",
                    target = updatedStatus?.placeName ?: project.name,
                    status = AuditStatus.SUCCESS,
                    detail = "AI inspected Studio status (connected=${updatedStatus?.connected ?: false}, queued=${updatedPull?.operationsCount ?: 0})",
                )
                buildJsonObject {
                    put("ok", true)
                    put("manifestEngine", updatedManifest?.engine ?: "nova-engine")
                    put("manifestVersion", updatedManifest?.version ?: "2.1.0")
                    put("manifestReachable", updatedManifest?.reachable ?: false)
                    putJsonArray("supportedActions") {
                        updatedManifest?.supportedActions.orEmpty().forEach { add(JsonPrimitive(it)) }
                    }
                    put("studioConnected", updatedStatus?.connected ?: false)
                    put("studioSessionId", updatedStatus?.studioSessionId ?: "idle")
                    put("placeName", updatedStatus?.placeName ?: "Studio Polling Idle")
                    put("pendingOperations", updatedPull?.operationsCount ?: updatedStatus?.pendingOperations ?: 0)
                    put("lastHeartbeat", updatedStatus?.lastHeartbeat ?: "Idle")
                    putJsonArray("queuedOperations") {
                        updatedPull?.operationsSummary.orEmpty().forEach { add(JsonPrimitive(it)) }
                    }
                    put("robloxConnected", link.isConnected)
                    put("robloxUsername", link.username)
                    put("robloxUserId", link.robloxUserId)
                    put("robloxPlaceId", link.placeId)
                    put("robloxUniverseName", link.universeName)
                }
            }
            "studio_sync_workspace" -> {
                val contextSummary = buildString {
                    append(project.contextSummary)
                    val link = _robloxLink.value
                    if (link.isConnected) {
                        append("\nRoblox Account: @${link.username} (ID ${link.robloxUserId})")
                        if (link.placeId.isNotBlank()) {
                            append(", Place #${link.placeId} (${link.universeName})")
                        }
                    }
                }
                val res = backendRepo.syncProjectContext(
                    baseUrl = backendUrl,
                    projectId = project.id,
                    projectName = project.name,
                    platform = project.platform,
                    contextSummary = contextSummary,
                )
                res.fold(
                    onSuccess = { dispatch ->
                        _backendState.update { it.copy(lastDispatch = dispatch, error = null) }
                        recordAudit(
                            projectId = project.id,
                            channel = AuditChannel.NOVA_CONNECT,
                            action = "sync_context",
                            target = project.name,
                            status = if (dispatch.ok) AuditStatus.SUCCESS else AuditStatus.ERROR,
                            detail = dispatch.summary,
                        )
                        buildJsonObject {
                            put("ok", dispatch.ok)
                            put("httpCode", dispatch.httpCode)
                            put("summary", dispatch.summary)
                            put("projectId", project.id)
                            put("projectName", project.name)
                        }
                    },
                    onFailure = { err ->
                        val msg = NovaSecurityGuard.sanitizeExceptionMessage(err, "Workspace sync failed.")
                        recordAudit(project.id, AuditChannel.NOVA_CONNECT, "sync_context", project.name, AuditStatus.ERROR, msg)
                        buildJsonObject {
                            put("ok", false)
                            put("error", msg)
                        }
                    },
                )
            }
            "connect_roblox_account" -> {
                val username = argString(args, "username").trim()
                val placeId = argString(args, "placeId").trim()
                val res = backendRepo.verifyRobloxAccountAndPlace(username, placeId)
                res.fold(
                    onSuccess = { link ->
                        robloxStore?.save(currentUserId, link)
                        _robloxLink.value = link
                        recordAudit(
                            projectId = project.id,
                            channel = AuditChannel.NOVA_CONNECT,
                            action = "connect_roblox_account",
                            target = "@${link.username} (${link.robloxUserId})",
                            status = AuditStatus.SUCCESS,
                            detail = "Verified via NOVA AI operation.",
                        )
                        backendRepo.syncProjectContext(
                            baseUrl = backendUrl,
                            projectId = project.id,
                            projectName = project.name,
                            platform = project.platform,
                            contextSummary = "${project.contextSummary}\nRoblox Account: @${link.username} (ID ${link.robloxUserId})",
                        )
                        buildJsonObject {
                            put("ok", true)
                            put("username", link.username)
                            put("displayName", link.displayName)
                            put("robloxUserId", link.robloxUserId)
                            put("placeId", link.placeId)
                            put("universeId", link.universeId)
                            put("universeName", link.universeName)
                        }
                    },
                    onFailure = { err ->
                        val msg = NovaSecurityGuard.sanitizeExceptionMessage(err, "Failed to verify Roblox account.")
                        recordAudit(project.id, AuditChannel.NOVA_CONNECT, "connect_roblox_account", username, AuditStatus.ERROR, msg)
                        buildJsonObject {
                            put("ok", false)
                            put("error", msg)
                        }
                    },
                )
            }
            "mcp_dispatch_tool" -> {
                val requestedTool = argString(args, "toolName", "nova_prompt").trim()
                val argumentsJson = argString(args, "argumentsJson", "{}").ifBlank { "{}" }
                if (requestedTool.equals("nova_studio_dispatch", ignoreCase = true)) {
                    buildJsonObject {
                        put("ok", false)
                        put("error", "Routing policy violation: Roblox Studio operations must use studio_* Studio Plugin tools, not MCP.")
                    }
                } else {
                    val res = backendRepo.dispatchMcpTool(
                        baseUrl = backendUrl,
                        toolName = requestedTool,
                        argumentsJson = argumentsJson,
                        projectId = project.id,
                    )
                    res.fold(
                        onSuccess = { dispatch ->
                            _mcpDispatchState.value = UiState.Success(dispatch)
                            recordAudit(
                                projectId = project.id,
                                channel = AuditChannel.NOVA_MCP,
                                action = "mcp:$requestedTool",
                                target = backendUrl,
                                status = if (dispatch.ok) AuditStatus.SUCCESS else AuditStatus.ERROR,
                                detail = "HTTP ${dispatch.httpCode}: ${dispatch.summary}",
                            )
                            buildJsonObject {
                                put("ok", dispatch.ok)
                                put("httpCode", dispatch.httpCode)
                                put("toolName", requestedTool)
                                put("summary", dispatch.summary)
                                put("response", dispatch.rawJson.take(4000))
                            }
                        },
                        onFailure = { err ->
                            val msg = NovaSecurityGuard.sanitizeExceptionMessage(err, "NOVA MCP dispatch failed.")
                            _mcpDispatchState.value = UiState.Error(msg)
                            recordAudit(project.id, AuditChannel.NOVA_MCP, "mcp:$requestedTool", backendUrl, AuditStatus.ERROR, msg)
                            buildJsonObject {
                                put("ok", false)
                                put("error", msg)
                            }
                        },
                    )
                }
            }
            "workspace_update_memory" -> {
                val newSummary = argString(args, "contextSummary").trim().take(4000)
                val newDescription = argString(args, "description", project.description).trim().take(400)
                if (newSummary.isBlank()) {
                    buildJsonObject {
                        put("ok", false)
                        put("error", "contextSummary cannot be blank.")
                    }
                } else {
                    val platform = runCatching { ProjectPlatform.valueOf(project.platform) }
                        .getOrDefault(ProjectPlatform.ROBLOX_STUDIO)
                    val validatedUrl = project.backendUrl.ifBlank { DEFAULT_NOVA_BACKEND_URL }
                    if (workspaceRepo != null) {
                        val res = workspaceRepo.updateProjectContext(
                            projectId = project.id,
                            name = project.name,
                            platform = platform,
                            description = newDescription,
                            contextSummary = newSummary,
                            backendUrl = validatedUrl,
                        )
                        res.fold(
                            onSuccess = {
                                recordAudit(
                                    projectId = project.id,
                                    channel = AuditChannel.SECURITY,
                                    action = "update_project_context",
                                    target = project.name,
                                    status = AuditStatus.SUCCESS,
                                    detail = "NOVA AI updated persistent workspace memory.",
                                )
                                buildJsonObject {
                                    put("ok", true)
                                    put("projectId", project.id)
                                    put("projectName", project.name)
                                    put("contextSummaryLength", newSummary.length)
                                }
                            },
                            onFailure = { err ->
                                val msg = NovaSecurityGuard.sanitizeExceptionMessage(err, "Failed to update workspace memory.")
                                buildJsonObject {
                                    put("ok", false)
                                    put("error", msg)
                                }
                            },
                        )
                    } else {
                        localProjects.update { list ->
                            list.map { item ->
                                if (item.id == project.id) {
                                    item.copy(description = newDescription, contextSummary = newSummary)
                                } else {
                                    item
                                }
                            }
                        }
                        recordAudit(
                            projectId = project.id,
                            channel = AuditChannel.SECURITY,
                            action = "update_project_context",
                            target = project.name,
                            status = AuditStatus.SUCCESS,
                            detail = "NOVA AI updated local workspace memory.",
                        )
                        buildJsonObject {
                            put("ok", true)
                            put("projectId", project.id)
                            put("projectName", project.name)
                            put("contextSummaryLength", newSummary.length)
                        }
                    }
                }
            }
            "nova_generate_song" -> {
                val songPrompt = argString(args, "prompt", "Nova theme").trim()
                val genre = argString(args, "genre", "Lo-Fi").trim()
                onProgress("Composing song: $songPrompt ($genre)…")
                val song: NovaSongSpec = if (isStandaloneMode) {
                    val backendUrl = project.backendUrl.ifBlank { DEFAULT_NOVA_BACKEND_URL }
                    val res = backendRepo.generateSongWithNovaServer(backendUrl, songPrompt, genre)
                    val dispatch = res.getOrElse { err ->
                        return buildJsonObject {
                            put("ok", false)
                            put(
                                "error",
                                NovaSecurityGuard.sanitizeExceptionMessage(
                                    err,
                                    "Could not reach NOVA Server Engine to generate song."
                                ),
                            )
                        }
                    }
                    if (!dispatch.ok) {
                        return buildJsonObject {
                            put("ok", false)
                            put("error", NovaBackendRepository.parseServerErrorMessage(dispatch))
                        }
                    }
                    parseServerSongJson(dispatch.rawJson)
                        ?: return buildJsonObject {
                            put("ok", false)
                            put("error", "NOVA Server Engine returned an invalid song payload.")
                        }
                } else {
                    runCatching {
                        firebaseAiEngine.generateSong(songPrompt, genre)
                    }.getOrElse { NovaSongSpec.defaultSample() }
                }

                val songJson = song.toJsonString()
                val responseMarkdown = buildString {
                    append("Here is your AI composed song **${song.title}** (${song.genre} · ${song.tempoBpm} BPM):\n\n")
                    append("```nova-song\n")
                    append(songJson)
                    append("\n```\n")
                }
                buildJsonObject {
                    put("ok", true)
                    put("title", song.title)
                    put("genre", song.genre)
                    put("tempoBpm", song.tempoBpm)
                    put("key", song.key)
                    put("markdown", responseMarkdown)
                }
            }
            else -> buildJsonObject {
                put("ok", false)
                put("error", "Unknown operation '$toolName'.")
            }
        }
    }

    private suspend fun handleStudioToolResult(
        project: NovaProject,
        action: String,
        target: String,
        res: Result<NovaDispatchResult>,
    ): JsonObject = res.fold(
        onSuccess = { dispatch ->
            _backendState.update { it.copy(lastDispatch = dispatch, error = null) }
            recordAudit(
                projectId = project.id,
                channel = AuditChannel.NOVA_CONNECT,
                action = action,
                target = target,
                status = if (dispatch.ok) AuditStatus.SUCCESS else AuditStatus.ERROR,
                detail = "HTTP ${dispatch.httpCode}: ${dispatch.summary}",
            )
            refreshBackendTelemetry()
            buildJsonObject {
                put("ok", dispatch.ok)
                put("httpCode", dispatch.httpCode)
                put("channel", "NOVA_CONNECT_STUDIO_PLUGIN")
                put("action", action)
                put("target", target)
                put("summary", dispatch.summary)
                put("response", dispatch.rawJson.take(4000))
            }
        },
        onFailure = { err ->
            val msg = NovaSecurityGuard.sanitizeExceptionMessage(err, "Studio Plugin operation failed.")
            _backendState.update { it.copy(error = msg) }
            recordAudit(project.id, AuditChannel.NOVA_CONNECT, action, target, AuditStatus.ERROR, msg)
            buildJsonObject {
                put("ok", false)
                put("channel", "NOVA_CONNECT_STUDIO_PLUGIN")
                put("action", action)
                put("target", target)
                put("error", msg)
            }
        },
    )

    fun generateAutonomousPlan(goal: String, targetHint: String = "ROBLOX_STUDIO") {
        val trimmed = goal.trim()
        if (trimmed.isEmpty()) return
        val project = activeProject() ?: return

        viewModelScope.launch {
            _planState.value = PlanUiState.Loading
            try {
                val plan: AutonomousPlan
                val auditAction: String
                val auditDetail: String

                if (isStandaloneMode) {
                    val backendUrl = project.backendUrl.ifBlank { DEFAULT_NOVA_BACKEND_URL }
                    val res = backendRepo.generatePlanWithNovaServer(
                        baseUrl = backendUrl,
                        projectId = project.id,
                        goal = trimmed,
                        mode = _selectedMode.value.name,
                        contextSummary = project.contextSummary + "\n" + buildLiveTelemetrySnapshot(),
                    )
                    val dispatch = res.getOrElse { err ->
                        throw IllegalStateException(
                            NovaSecurityGuard.sanitizeExceptionMessage(
                                err,
                                "Could not reach NOVA Server Engine for planning."
                            )
                        )
                    }
                    if (!dispatch.ok) {
                        throw IllegalStateException(NovaBackendRepository.parseServerErrorMessage(dispatch))
                    }
                    plan = parseServerPlanJson(dispatch.rawJson, trimmed, targetHint)
                    auditAction = "nova_server_autonomous_plan"
                    auditDetail = "Generated ${plan.steps.size} plan steps using NOVA Server Engine."
                } else {
                    val rawPlan = firebaseAiEngine.generate(
                        prompt = """
                            Create a safe, ordered implementation plan for this goal: $trimmed
                            Target: $targetHint
                            Return ONLY one valid JSON object with keys:
                            goal, reasoningSummary, architectureNotes, steps.
                            steps must be an array of objects with keys:
                            stepNumber, title, targetPlatform, actionType, targetPath,
                            payloadPreview, verificationCheck, requiresConfirmation.
                            Mark destructive or externally modifying steps requiresConfirmation=true.
                        """.trimIndent(),
                        projectId = "${project.id}:planner",
                        assistantMode = "STUDIO_BUILDER",
                        projectContext = project.contextSummary + "\n" + buildLiveTelemetrySnapshot(),
                        recentHistory = emptyList(),
                        attachedImage = null,
                        onStatus = {},
                        onChunk = {},
                    )
                    val jsonStart = rawPlan.indexOf('{')
                    val jsonEnd = rawPlan.lastIndexOf('}')
                    check(jsonStart >= 0 && jsonEnd > jsonStart) { "Local model did not return a valid JSON plan." }
                    val json = org.json.JSONObject(rawPlan.substring(jsonStart, jsonEnd + 1))
                    val stepsJson = json.optJSONArray("steps")
                        ?: throw IllegalStateException("Local plan is missing its steps array.")
                    val steps = (0 until stepsJson.length()).map { index ->
                        val step = stepsJson.getJSONObject(index)
                        AutonomousPlanStep(
                            stepNumber = step.optInt("stepNumber", index + 1),
                            title = step.optString("title", "Plan step ${index + 1}"),
                            targetPlatform = step.optString("targetPlatform", targetHint),
                            actionType = step.optString("actionType", "manual_review"),
                            targetPath = step.optString("targetPath", ""),
                            payloadPreview = step.optString("payloadPreview", ""),
                            verificationCheck = step.optString("verificationCheck", "Review the result manually."),
                            requiresConfirmation = step.optBoolean("requiresConfirmation", true),
                        )
                    }
                    check(steps.isNotEmpty()) { "Local model returned a plan with no steps." }
                    plan = AutonomousPlan(
                        goal = json.optString("goal", trimmed),
                        reasoningSummary = json.optString("reasoningSummary", ""),
                        architectureNotes = json.optString("architectureNotes", ""),
                        steps = steps,
                    )
                    auditAction = "firebase_autonomous_plan"
                    auditDetail = "Generated ${plan.steps.size} plan steps using Firebase AI Logic."
                }
                _planState.value = PlanUiState.Ready(plan)
                recordAudit(
                    projectId = project.id,
                    channel = AuditChannel.NOVA_ENGINE,
                    action = auditAction,
                    target = targetHint,
                    status = AuditStatus.SUCCESS,
                    detail = auditDetail,
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Autonomous planning timed out.", e)
                _planState.value = PlanUiState.Error("Autonomous planning timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Autonomous planning failed.", e)
                val friendlyError = if (isStandaloneMode) {
                    NovaSecurityGuard.sanitizeExceptionMessage(e, "NOVA Server autonomous planning failed.")
                } else {
                    buildAppCheckErrorMessage(e, "Autonomous planning failed.")
                }
                _planState.value = PlanUiState.Error(friendlyError)
            }
        }
    }

    fun dispatchPlanStepToStudio(step: AutonomousPlanStep) {
        val project = activeProject() ?: return
        val backendUrl = project.backendUrl.ifBlank { DEFAULT_NOVA_BACKEND_URL }
        val routeDecision = NovaExecutionRouter.routeStep(step)
        viewModelScope.launch {
            when (routeDecision.channel) {
                ExecutionChannel.STUDIO_PLUGIN -> {
                    val result = backendRepo.pushStudioArtifact(
                        baseUrl = backendUrl,
                        action = routeDecision.resolvedAction,
                        targetPath = step.targetPath,
                        name = step.title.replace(" ", "_").take(40),
                        className = if (routeDecision.resolvedAction == "create_or_update_script") "Script" else "Folder",
                        sourceOrPropertiesJson = step.payloadPreview,
                        projectId = project.id,
                    )
                    result.onSuccess { dispatch ->
                        _backendState.update { it.copy(lastDispatch = dispatch, error = null) }
                        val status = if (dispatch.ok) AuditStatus.SUCCESS else AuditStatus.ERROR
                        recordAudit(
                            projectId = project.id,
                            channel = AuditChannel.NOVA_CONNECT,
                            action = routeDecision.resolvedAction,
                            target = step.targetPath,
                            status = status,
                            detail = "Studio Plugin HTTP ${dispatch.httpCode}: ${dispatch.summary}",
                        )
                        _bannerFeedback.value = if (dispatch.ok) {
                            "Queued '${step.title}' for Roblox Studio Plugin."
                        } else {
                            "Studio Plugin bridge responded HTTP ${dispatch.httpCode}: ${dispatch.summary}"
                        }
                        refreshBackendTelemetry()
                    }.onFailure { err ->
                        val msg = NovaSecurityGuard.sanitizeExceptionMessage(err, "Studio Plugin dispatch failed.")
                        _backendState.update { it.copy(error = msg) }
                        recordAudit(project.id, AuditChannel.NOVA_CONNECT, routeDecision.resolvedAction, step.targetPath, AuditStatus.ERROR, msg)
                        _bannerFeedback.value = msg
                    }
                }
                ExecutionChannel.MCP_PROTOCOL -> {
                    _mcpDispatchState.value = UiState.Loading
                    val argsPayload = step.payloadPreview.trim().let { raw ->
                        if (raw.startsWith("{") && raw.endsWith("}")) {
                            raw
                        } else {
                            org.json.JSONObject()
                                .put("goal", step.title)
                                .put("targetPath", step.targetPath)
                                .put("verification", step.verificationCheck)
                                .put("payload", raw)
                                .toString()
                        }
                    }
                    val result = backendRepo.dispatchMcpTool(
                        baseUrl = backendUrl,
                        toolName = routeDecision.mcpToolName,
                        argumentsJson = argsPayload,
                        projectId = project.id,
                    )
                    result.onSuccess { dispatch ->
                        _mcpDispatchState.value = UiState.Success(dispatch)
                        val status = if (dispatch.ok) AuditStatus.SUCCESS else AuditStatus.ERROR
                        recordAudit(
                            projectId = project.id,
                            channel = AuditChannel.NOVA_MCP,
                            action = "mcp:${routeDecision.mcpToolName}",
                            target = step.targetPath,
                            status = status,
                            detail = "MCP HTTP ${dispatch.httpCode}: ${dispatch.summary}",
                        )
                        _bannerFeedback.value = if (dispatch.ok) {
                            "Executed '${step.title}' via NOVA MCP (${routeDecision.mcpToolName})."
                        } else {
                            "MCP responded HTTP ${dispatch.httpCode}: ${dispatch.summary}"
                        }
                    }.onFailure { err ->
                        val msg = NovaSecurityGuard.sanitizeExceptionMessage(err, "NOVA MCP dispatch failed.")
                        _mcpDispatchState.value = UiState.Error(msg)
                        recordAudit(project.id, AuditChannel.NOVA_MCP, "mcp:${routeDecision.mcpToolName}", step.targetPath, AuditStatus.ERROR, msg)
                        _bannerFeedback.value = msg
                    }
                }
            }
        }
    }

    fun connectMcpEndpointAndAnalyze(endpointUrl: String) {
        val validatedUrl = runCatching { NovaSecurityGuard.validateBackendUrl(endpointUrl) }
            .getOrElse { err ->
                val msg = err.message ?: "Invalid HTTPS MCP endpoint URL."
                _studioAnalysisState.value = UiState.Error(msg)
                _bannerFeedback.value = msg
                return
            }

        val project = activeProject() ?: return
        val recentLogs = (auditLogsState.value as? UiState.Success)?.data.orEmpty()

        viewModelScope.launch {
            _studioAnalysisState.value = UiState.Loading
            _backendState.update { it.copy(isRefreshing = true, error = null) }

            val platform = runCatching { ProjectPlatform.valueOf(project.platform) }
                .getOrDefault(ProjectPlatform.ROBLOX_STUDIO)
            if (workspaceRepo != null) {
                workspaceRepo.updateProjectContext(
                    projectId = project.id,
                    name = project.name,
                    platform = platform,
                    description = project.description,
                    contextSummary = project.contextSummary,
                    backendUrl = validatedUrl,
                )
            } else {
                localProjects.update { list ->
                    list.map { item ->
                        if (item.id == project.id) item.copy(backendUrl = validatedUrl) else item
                    }
                }
            }

            val manifestRes = backendRepo.fetchManifest(validatedUrl)
            val statusRes = backendRepo.fetchPluginStatus(validatedUrl)
            val pullRes = backendRepo.pullPendingOperations(validatedUrl)
            val syncRes = backendRepo.syncProjectContext(
                baseUrl = validatedUrl,
                projectId = project.id,
                projectName = project.name,
                platform = project.platform,
                contextSummary = buildString {
                    append(project.contextSummary)
                    val link = _robloxLink.value
                    if (link.isConnected) {
                        append("\nRoblox Account: @${link.username} (ID ${link.robloxUserId})")
                    }
                },
            )

            val updatedManifest = manifestRes.getOrNull() ?: _backendState.value.manifest
            val updatedStatus = statusRes.getOrNull() ?: _backendState.value.status
            val updatedPull = pullRes.getOrNull() ?: _backendState.value.pullResult
            val lastDispatch = syncRes.getOrNull() ?: _backendState.value.lastDispatch
            val errors = listOfNotNull(
                manifestRes.exceptionOrNull()?.let { NovaSecurityGuard.sanitizeExceptionMessage(it, "Manifest check failed.") },
                statusRes.exceptionOrNull()?.let { NovaSecurityGuard.sanitizeExceptionMessage(it, "Studio status check failed.") },
                pullRes.exceptionOrNull()?.let { NovaSecurityGuard.sanitizeExceptionMessage(it, "Queue pull failed.") },
                syncRes.exceptionOrNull()?.let { NovaSecurityGuard.sanitizeExceptionMessage(it, "Plugin handshake failed.") },
            )

            _backendState.update {
                it.copy(
                    isRefreshing = false,
                    manifest = updatedManifest,
                    status = updatedStatus,
                    pullResult = updatedPull,
                    lastDispatch = lastDispatch,
                    error = errors.firstOrNull(),
                )
            }

            recordAudit(
                projectId = project.id,
                channel = AuditChannel.NOVA_MCP,
                action = "connect_mcp_plugin",
                target = validatedUrl,
                status = if (updatedManifest?.reachable == true) AuditStatus.SUCCESS else AuditStatus.ERROR,
                detail = "Connected MCP endpoint (reachable=${updatedManifest?.reachable ?: false}, queued=${updatedPull?.operationsCount ?: 0})",
            )

            val telemetrySnapshot = NovaExecutionRouter.buildStudioTelemetrySnapshot(
                manifest = updatedManifest,
                status = updatedStatus,
                pullResult = updatedPull,
                lastDispatch = lastDispatch,
                recentAuditLogs = recentLogs,
                robloxLink = _robloxLink.value,
            )
            val deterministicAudit = NovaExecutionRouter.buildDeterministicStudioAudit(
                manifest = updatedManifest,
                status = updatedStatus,
                pullResult = updatedPull,
                lastDispatch = lastDispatch,
                recentAuditLogs = recentLogs,
                robloxLink = _robloxLink.value,
            )

            val report = deterministicAudit
            _studioAnalysisState.value = UiState.Success(report)
            _bannerFeedback.value = if (updatedManifest?.reachable == true) {
                "Plugin connected & AI operations audit completed."
            } else {
                "Endpoint saved; completed diagnostic analysis."
            }
        }
    }

    fun analyzeAllStudioOperations() {
        val project = activeProject()
        val backendUrl = project?.backendUrl?.ifBlank { DEFAULT_NOVA_BACKEND_URL } ?: DEFAULT_NOVA_BACKEND_URL
        val recentLogs = (auditLogsState.value as? UiState.Success)?.data.orEmpty()

        viewModelScope.launch {
            _studioAnalysisState.value = UiState.Loading
            _backendState.update { it.copy(isRefreshing = true, error = null) }

            val manifestRes = backendRepo.fetchManifest(backendUrl)
            val statusRes = backendRepo.fetchPluginStatus(backendUrl)
            val pullRes = backendRepo.pullPendingOperations(backendUrl)

            val errors = listOfNotNull(
                manifestRes.exceptionOrNull()?.let { NovaSecurityGuard.sanitizeExceptionMessage(it, "Manifest check failed.") },
                statusRes.exceptionOrNull()?.let { NovaSecurityGuard.sanitizeExceptionMessage(it, "Studio status check failed.") },
                pullRes.exceptionOrNull()?.let { NovaSecurityGuard.sanitizeExceptionMessage(it, "Queue pull failed.") },
            )

            val updatedManifest = manifestRes.getOrNull() ?: _backendState.value.manifest
            val updatedStatus = statusRes.getOrNull() ?: _backendState.value.status
            val updatedPull = pullRes.getOrNull() ?: _backendState.value.pullResult
            val lastDispatch = _backendState.value.lastDispatch

            _backendState.update {
                it.copy(
                    isRefreshing = false,
                    manifest = updatedManifest,
                    status = updatedStatus,
                    pullResult = updatedPull,
                    error = errors.firstOrNull(),
                )
            }

            if (updatedManifest == null && updatedStatus == null && updatedPull == null && errors.isNotEmpty()) {
                _studioAnalysisState.value = UiState.Error(errors.first())
                return@launch
            }

            val telemetrySnapshot = NovaExecutionRouter.buildStudioTelemetrySnapshot(
                manifest = updatedManifest,
                status = updatedStatus,
                pullResult = updatedPull,
                lastDispatch = lastDispatch,
                recentAuditLogs = recentLogs,
                robloxLink = _robloxLink.value,
            )
            val deterministicAudit = NovaExecutionRouter.buildDeterministicStudioAudit(
                manifest = updatedManifest,
                status = updatedStatus,
                pullResult = updatedPull,
                lastDispatch = lastDispatch,
                recentAuditLogs = recentLogs,
                robloxLink = _robloxLink.value,
            )

            val analysisReport = deterministicAudit
            _studioAnalysisState.value = UiState.Success(analysisReport)
            if (project != null) {
                recordAudit(
                    projectId = project.id,
                    channel = AuditChannel.NOVA_CONNECT,
                    action = "analyze_studio_operations",
                    target = updatedStatus?.placeName ?: project.name,
                    status = AuditStatus.SUCCESS,
                    detail = "Audited Studio manifest, connection, ${updatedPull?.operationsCount ?: 0} queued op(s), and Plugin/MCP isolation.",
                )
            }
        }
    }

    fun startRobloxOAuthFlow(
        redirectUri: String = RobloxOAuthHelper.ROBLOX_DEFAULT_REDIRECT_URI,
        placeIdHint: String = "",
        clientId: String = RobloxOAuthHelper.ROBLOX_OAUTH_CLIENT_ID,
    ): Uri {
        val (authUri, pending) = RobloxOAuthHelper.createAuthorizationRequest(
            clientId = clientId,
            redirectUri = redirectUri,
            placeIdHint = placeIdHint,
        )
        robloxStore?.savePendingOAuth(currentUserId, pending)
        val project = activeProject()
        viewModelScope.launch {
            if (project != null) {
                recordAudit(
                    projectId = project.id,
                    channel = AuditChannel.NOVA_CONNECT,
                    action = "start_roblox_oauth",
                    target = "Client ${pending.clientId}",
                    status = AuditStatus.SUCCESS,
                    detail = "Started Roblox OAuth 2.0 PKCE authorization (${pending.redirectUri}).",
                )
            }
        }
        return authUri
    }

    fun handleRobloxOAuthCallback(callbackInput: String) {
        val parsed = RobloxOAuthHelper.parseCallback(callbackInput)
        val project = activeProject()

        if (!parsed.error.isNullOrBlank()) {
            val detail = parsed.errorDescription ?: parsed.error
            val msg = "Roblox authorization returned '${parsed.error}': $detail"
            _bannerFeedback.value = msg
            robloxStore?.clearPendingOAuth(currentUserId)
            viewModelScope.launch {
                if (project != null) {
                    recordAudit(
                        projectId = project.id,
                        channel = AuditChannel.NOVA_CONNECT,
                        action = "roblox_oauth_callback",
                        target = "Client ${RobloxOAuthHelper.ROBLOX_OAUTH_CLIENT_ID}",
                        status = AuditStatus.ERROR,
                        detail = msg,
                    )
                }
            }
            return
        }

        val code = parsed.code?.trim().orEmpty()
        if (code.isEmpty()) {
            _bannerFeedback.value = "Roblox OAuth callback did not contain an authorization code."
            return
        }

        val pending = robloxStore?.loadPendingOAuth(currentUserId)
        if (pending == null) {
            _bannerFeedback.value = "OAuth session expired. Tap 'Authorize with Roblox' again."
            return
        }

        if (parsed.state.isNullOrBlank() || parsed.state != pending.state) {
            robloxStore.clearPendingOAuth(currentUserId)
            _bannerFeedback.value = "Roblox OAuth state is missing or does not match. Start authorization again for security."
            return
        }
        if (System.currentTimeMillis() - pending.createdAtMs > 10 * 60 * 1000L) {
            robloxStore.clearPendingOAuth(currentUserId)
            _bannerFeedback.value = "Roblox OAuth session expired. Start authorization again."
            return
        }

        viewModelScope.launch {
            _isConnectingRoblox.value = true
            val res = backendRepo.exchangeRobloxOAuthCode(
                code = code,
                codeVerifier = pending.codeVerifier,
                redirectUri = pending.redirectUri,
                clientId = pending.clientId,
                placeIdHint = pending.placeIdHint,
            )
            robloxStore.clearPendingOAuth(currentUserId)
            res.onSuccess { link ->
                robloxStore.save(currentUserId, link)
                _robloxLink.value = link
                _isConnectingRoblox.value = false
                if (project != null) {
                    recordAudit(
                        projectId = project.id,
                        channel = AuditChannel.NOVA_CONNECT,
                        action = "roblox_oauth_pkce",
                        target = "@${link.username} (${link.robloxUserId})",
                        status = AuditStatus.SUCCESS,
                        detail = "Authorized via Roblox OAuth 2.0 PKCE (Client ${pending.clientId}).",
                    )
                }
                _bannerFeedback.value = if (link.universeName.isNotBlank()) {
                    "Roblox OAuth connected: @${link.username} • ${link.universeName}"
                } else {
                    "Roblox OAuth connected: @${link.username} (ID ${link.robloxUserId})"
                }
                syncWorkspaceToBackend()
            }.onFailure { err ->
                _isConnectingRoblox.value = false
                val msg = NovaSecurityGuard.sanitizeExceptionMessage(err, "Roblox OAuth token exchange failed.")
                if (project != null) {
                    recordAudit(
                        projectId = project.id,
                        channel = AuditChannel.NOVA_CONNECT,
                        action = "roblox_oauth_pkce",
                        target = "Client ${pending.clientId}",
                        status = AuditStatus.ERROR,
                        detail = msg,
                    )
                }
                _bannerFeedback.value = msg
            }
        }
    }

    fun connectRobloxAccount(username: String, placeId: String) {
        val project = activeProject()
        viewModelScope.launch {
            _isConnectingRoblox.value = true
            val res = backendRepo.verifyRobloxAccountAndPlace(username, placeId)
            res.onSuccess { link ->
                robloxStore?.save(currentUserId, link)
                _robloxLink.value = link
                _isConnectingRoblox.value = false
                if (project != null) {
                    recordAudit(
                        projectId = project.id,
                        channel = AuditChannel.NOVA_CONNECT,
                        action = "connect_roblox_account",
                        target = "@${link.username} (${link.robloxUserId})",
                        status = AuditStatus.SUCCESS,
                        detail = if (link.placeId.isNotBlank()) {
                            "Verified Roblox account and Place #${link.placeId} (${link.universeName.ifBlank { "Experience" }})."
                        } else {
                            "Verified Roblox account @${link.username}."
                        },
                    )
                }
                _bannerFeedback.value = if (link.universeName.isNotBlank()) {
                    "Connected Roblox @${link.username} • ${link.universeName}"
                } else {
                    "Connected Roblox @${link.username} (ID ${link.robloxUserId})"
                }
                syncWorkspaceToBackend()
            }.onFailure { err ->
                _isConnectingRoblox.value = false
                val msg = NovaSecurityGuard.sanitizeExceptionMessage(err, "Failed to verify Roblox account.")
                if (project != null) {
                    recordAudit(
                        projectId = project.id,
                        channel = AuditChannel.NOVA_CONNECT,
                        action = "connect_roblox_account",
                        target = username.trim(),
                        status = AuditStatus.ERROR,
                        detail = msg,
                    )
                }
                _bannerFeedback.value = msg
            }
        }
    }

    fun disconnectRobloxAccount() {
        val project = activeProject()
        robloxStore?.clear(currentUserId)
        _robloxLink.value = RobloxAccountLink()
        viewModelScope.launch {
            if (project != null) {
                recordAudit(
                    projectId = project.id,
                    channel = AuditChannel.NOVA_CONNECT,
                    action = "disconnect_roblox_account",
                    target = project.name,
                    status = AuditStatus.SUCCESS,
                    detail = "Unlinked Roblox account from this workspace.",
                )
            }
            _bannerFeedback.value = "Roblox account disconnected."
        }
    }

    fun testAndConnectStudioBridge() {
        val project = activeProject() ?: return
        val backendUrl = project.backendUrl.ifBlank { DEFAULT_NOVA_BACKEND_URL }
        viewModelScope.launch {
            _backendState.update { it.copy(isRefreshing = true, error = null) }
            val manifestRes = backendRepo.fetchManifest(backendUrl)
            val statusRes = backendRepo.fetchPluginStatus(backendUrl)
            val pullRes = backendRepo.pullPendingOperations(backendUrl)
            val syncRes = backendRepo.syncProjectContext(
                baseUrl = backendUrl,
                projectId = project.id,
                projectName = project.name,
                platform = project.platform,
                contextSummary = buildString {
                    append(project.contextSummary)
                    val link = _robloxLink.value
                    if (link.isConnected) {
                        append("\nRoblox Account: @${link.username} (ID ${link.robloxUserId})")
                        if (link.placeId.isNotBlank()) {
                            append(", Place #${link.placeId} (${link.universeName})")
                        }
                    }
                },
            )

            val updatedStatus = statusRes.getOrNull() ?: _backendState.value.status
            _backendState.update {
                it.copy(
                    isRefreshing = false,
                    manifest = manifestRes.getOrNull() ?: it.manifest,
                    status = updatedStatus,
                    pullResult = pullRes.getOrNull() ?: it.pullResult,
                    lastDispatch = syncRes.getOrNull() ?: it.lastDispatch,
                    error = listOfNotNull(
                        manifestRes.exceptionOrNull(),
                        statusRes.exceptionOrNull(),
                        syncRes.exceptionOrNull(),
                    ).firstOrNull()?.let { err ->
                        NovaSecurityGuard.sanitizeExceptionMessage(err, "Studio bridge handshake failed.")
                    },
                )
            }

            _bannerFeedback.value = if (updatedStatus?.connected == true) {
                "Roblox Studio connected: ${updatedStatus.placeName} (${updatedStatus.studioSessionId})"
            } else {
                "Backend bridge ready — open Roblox Studio and click 'One-Click Connect' inside NOVA_CONNECT."
            }
        }
    }

    private fun buildLiveTelemetrySnapshot(): String {
        val state = _backendState.value
        val recentLogs = (auditLogsState.value as? UiState.Success)?.data.orEmpty()
        return NovaExecutionRouter.buildStudioTelemetrySnapshot(
            manifest = state.manifest,
            status = state.status,
            pullResult = state.pullResult,
            lastDispatch = state.lastDispatch,
            recentAuditLogs = recentLogs,
            robloxLink = _robloxLink.value,
        )
    }

    fun refreshBackendTelemetry() {
        val backendUrl = activeProject()?.backendUrl?.ifBlank { DEFAULT_NOVA_BACKEND_URL }
            ?: DEFAULT_NOVA_BACKEND_URL
        viewModelScope.launch {
            _backendState.update { it.copy(isRefreshing = true, error = null) }
            val manifestRes = backendRepo.fetchManifest(backendUrl)
            val statusRes = backendRepo.fetchPluginStatus(backendUrl)
            val pullRes = backendRepo.pullPendingOperations(backendUrl)

            val errors = listOfNotNull(
                manifestRes.exceptionOrNull()?.let { NovaSecurityGuard.sanitizeExceptionMessage(it, "Manifest check failed.") },
                statusRes.exceptionOrNull()?.let { NovaSecurityGuard.sanitizeExceptionMessage(it, "Studio status check failed.") },
                pullRes.exceptionOrNull()?.let { NovaSecurityGuard.sanitizeExceptionMessage(it, "Queue pull failed.") },
            )

            _backendState.update {
                it.copy(
                    isRefreshing = false,
                    manifest = manifestRes.getOrNull() ?: it.manifest,
                    status = statusRes.getOrNull() ?: it.status,
                    pullResult = pullRes.getOrNull() ?: it.pullResult,
                    error = errors.firstOrNull(),
                )
            }
        }
    }

    fun executeStudioOperation(
        action: String,
        targetPath: String,
        instanceName: String,
        className: String,
        payloadText: String,
    ) {
        val project = activeProject() ?: return
        val backendUrl = project.backendUrl.ifBlank { DEFAULT_NOVA_BACKEND_URL }
        viewModelScope.launch {
            _backendState.update { it.copy(isRefreshing = true, error = null) }
            val res = backendRepo.pushStudioArtifact(
                baseUrl = backendUrl,
                action = action,
                targetPath = targetPath,
                name = instanceName,
                className = className,
                sourceOrPropertiesJson = payloadText,
                projectId = project.id,
            )
            res.onSuccess { dispatch ->
                _backendState.update { it.copy(isRefreshing = false, lastDispatch = dispatch) }
                recordAudit(
                    projectId = project.id,
                    channel = AuditChannel.NOVA_CONNECT,
                    action = action,
                    target = "$targetPath.$instanceName",
                    status = if (dispatch.ok) AuditStatus.SUCCESS else AuditStatus.ERROR,
                    detail = dispatch.summary,
                )
                _bannerFeedback.value = dispatch.summary
                refreshBackendTelemetry()
            }.onFailure { err ->
                val msg = NovaSecurityGuard.sanitizeExceptionMessage(err, "Failed to push Studio artifact.")
                _backendState.update { it.copy(isRefreshing = false, error = msg) }
                recordAudit(project.id, AuditChannel.NOVA_CONNECT, action, targetPath, AuditStatus.ERROR, msg)
                _bannerFeedback.value = msg
            }
        }
    }

    fun syncWorkspaceToBackend() {
        val project = activeProject() ?: return
        val backendUrl = project.backendUrl.ifBlank { DEFAULT_NOVA_BACKEND_URL }
        viewModelScope.launch {
            val res = backendRepo.syncProjectContext(
                baseUrl = backendUrl,
                projectId = project.id,
                projectName = project.name,
                platform = project.platform,
                contextSummary = project.contextSummary,
            )
            res.onSuccess { dispatch ->
                _backendState.update { it.copy(lastDispatch = dispatch, error = null) }
                recordAudit(
                    projectId = project.id,
                    channel = AuditChannel.NOVA_CONNECT,
                    action = "sync_context",
                    target = project.name,
                    status = if (dispatch.ok) AuditStatus.SUCCESS else AuditStatus.ERROR,
                    detail = dispatch.summary,
                )
                _bannerFeedback.value = "Workspace synced: ${dispatch.summary}"
            }.onFailure { err ->
                val msg = NovaSecurityGuard.sanitizeExceptionMessage(err, "Workspace sync failed.")
                _backendState.update { it.copy(error = msg) }
                _bannerFeedback.value = msg
            }
        }
    }

    fun dispatchMcpTool(toolName: String, argumentsJson: String) {
        val project = activeProject() ?: return
        val backendUrl = project.backendUrl.ifBlank { DEFAULT_NOVA_BACKEND_URL }
        viewModelScope.launch {
            _mcpDispatchState.value = UiState.Loading
            val res = backendRepo.dispatchMcpTool(
                baseUrl = backendUrl,
                toolName = toolName,
                argumentsJson = argumentsJson,
                projectId = project.id,
            )
            res.onSuccess { dispatch ->
                _mcpDispatchState.value = UiState.Success(dispatch)
                recordAudit(
                    projectId = project.id,
                    channel = AuditChannel.NOVA_MCP,
                    action = "mcp:$toolName",
                    target = backendUrl,
                    status = if (dispatch.ok) AuditStatus.SUCCESS else AuditStatus.ERROR,
                    detail = "HTTP ${dispatch.httpCode}: ${dispatch.summary}",
                )
            }.onFailure { err ->
                val msg = NovaSecurityGuard.sanitizeExceptionMessage(err, "MCP dispatch failed.")
                _mcpDispatchState.value = UiState.Error(msg)
                recordAudit(
                    projectId = project.id,
                    channel = AuditChannel.NOVA_MCP,
                    action = "mcp:$toolName",
                    target = backendUrl,
                    status = AuditStatus.ERROR,
                    detail = msg,
                )
            }
        }
    }

    fun createProject(
        name: String,
        platform: ProjectPlatform,
        description: String,
        contextSummary: String,
    ) {
        viewModelScope.launch {
            if (workspaceRepo != null) {
                workspaceRepo.createProject(
                    name = name,
                    platform = platform,
                    description = description,
                    contextSummary = contextSummary,
                ).onSuccess { newId ->
                    _selectedProjectId.value = newId
                    _bannerFeedback.value = "Created workspace '$name'."
                }.onFailure { err ->
                    _bannerFeedback.value = NovaSecurityGuard.sanitizeExceptionMessage(err, "Failed to create workspace.")
                }
            } else {
                val newId = UUID.randomUUID().toString()
                val newProj = NovaProject(
                    id = newId,
                    userId = currentUserId,
                    name = name.trim().take(80),
                    description = description.trim().take(400),
                    platform = platform.name,
                    contextSummary = contextSummary.trim().take(4000),
                    backendUrl = DEFAULT_NOVA_BACKEND_URL,
                )
                localProjects.update { listOf(newProj) + it }
                _selectedProjectId.value = newId
                _bannerFeedback.value = "Created local workspace '${newProj.name}'."
            }
        }
    }

    fun updateProjectContext(
        project: NovaProject,
        name: String,
        platform: ProjectPlatform,
        description: String,
        contextSummary: String,
        backendUrl: String,
    ) {
        val validatedUrl = runCatching { NovaSecurityGuard.validateBackendUrl(backendUrl) }
            .getOrElse { err ->
                _bannerFeedback.value = err.message ?: "Invalid NOVA backend URL."
                return
            }
        viewModelScope.launch {
            if (workspaceRepo != null) {
                workspaceRepo.updateProjectContext(
                    projectId = project.id,
                    name = name,
                    platform = platform,
                    description = description,
                    contextSummary = contextSummary,
                    backendUrl = validatedUrl,
                ).onSuccess {
                    recordAudit(
                        projectId = project.id,
                        channel = AuditChannel.SECURITY,
                        action = "update_project_context",
                        target = name,
                        status = AuditStatus.SUCCESS,
                        detail = "Updated persistent project memory and endpoint configuration.",
                    )
                    _bannerFeedback.value = "Project context saved."
                }.onFailure { err ->
                    _bannerFeedback.value = NovaSecurityGuard.sanitizeExceptionMessage(err, "Failed to update project.")
                }
            } else {
                localProjects.update { list ->
                    list.map { item ->
                        if (item.id == project.id) {
                            item.copy(
                                name = name.trim().take(80),
                                platform = platform.name,
                                description = description.trim().take(400),
                                contextSummary = contextSummary.trim().take(4000),
                                backendUrl = validatedUrl,
                            )
                        } else {
                            item
                        }
                    }
                }
                recordAudit(
                    projectId = project.id,
                    channel = AuditChannel.SECURITY,
                    action = "update_project_context",
                    target = name,
                    status = AuditStatus.SUCCESS,
                    detail = "Updated workspace memory and endpoint configuration.",
                )
                _bannerFeedback.value = "Workspace settings saved."
            }
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            if (workspaceRepo != null) {
                workspaceRepo.deleteProject(projectId).onSuccess {
                    if (_selectedProjectId.value == projectId) {
                        _selectedProjectId.value = null
                    }
                    _bannerFeedback.value = "Workspace deleted."
                }.onFailure { err ->
                    _bannerFeedback.value = NovaSecurityGuard.sanitizeExceptionMessage(err, "Failed to delete workspace.")
                }
            } else {
                localProjects.update { list ->
                    if (list.size <= 1) list else list.filterNot { it.id == projectId }
                }
                _bannerFeedback.value = "Workspace deleted."
            }
        }
    }

    private fun extractFirstCodeBlock(markdown: String): Pair<String, String> {
        val start = markdown.indexOf("```")
        if (start == -1) return "" to ""
        val headerEnd = markdown.indexOf('\n', start + 3)
        if (headerEnd == -1) return "" to ""
        val lang = markdown.substring(start + 3, headerEnd).trim().take(32)
        val end = markdown.indexOf("```", headerEnd + 1)
        if (end == -1) return "" to ""
        val code = markdown.substring(headerEnd + 1, end).trim()
        return lang to code
    }

    companion object {
        const val TAG = "NovaEcosystemVM"
        const val STOP_TIMEOUT_MS = 5000L
        const val LOCAL_DEFAULT_PROJECT_ID = "local_nova_workspace"
        private const val SERVER_PREFS_NAME = "nova_server_session"
        private const val SERVER_TOKEN_KEY = "nova_server_session_token"
        private const val MAX_SERVER_IMAGE_DIM = 1280

        fun deriveChatTitle(prompt: String): String {
            val trimmed = prompt.trim().replace(Regex("\\s+"), " ")
            if (trimmed.isEmpty()) return "New Chat"
            if (trimmed.length <= 42) return trimmed
            val cut = trimmed.take(40)
            val lastSpace = cut.lastIndexOf(' ')
            return if (lastSpace > 12) {
                cut.substring(0, lastSpace) + "…"
            } else {
                cut + "…"
            }
        }

        fun encodeBitmapToJpegBase64(bitmap: Bitmap): String {
            val maxDim = maxOf(bitmap.width, bitmap.height)
            val scaled = if (maxDim > MAX_SERVER_IMAGE_DIM) {
                val scale = MAX_SERVER_IMAGE_DIM.toFloat() / maxDim.toFloat()
                Bitmap.createScaledBitmap(
                    bitmap,
                    (bitmap.width * scale).toInt().coerceAtLeast(1),
                    (bitmap.height * scale).toInt().coerceAtLeast(1),
                    true,
                )
            } else {
                bitmap
            }
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 80, out)
            if (scaled !== bitmap) scaled.recycle()
            return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        }

        fun parseServerSongJson(rawJson: String): NovaSongSpec? = runCatching {
            val root = org.json.JSONObject(rawJson)
            val songObj = root.optJSONObject("song") ?: root
            val bpm = songObj.optInt("tempoBpm", songObj.optInt("bpm", 120)).coerceIn(40, 220)
            val beatsPerSec = bpm / 60.0f
            val chordsArr = songObj.optJSONArray("chords")
            val chords = buildList {
                if (chordsArr != null) {
                    for (i in 0 until chordsArr.length()) {
                        val c = chordsArr.optString(i).trim()
                        if (c.isNotEmpty()) add(c)
                    }
                }
            }.ifEmpty { listOf("Am", "F", "C", "G") }

            val melodyNotes = mutableListOf<NovaSongNote>()
            val bassNotes = mutableListOf<NovaSongNote>()
            val notesArr = songObj.optJSONArray("notes")
            if (notesArr != null) {
                var melodyBeat = 0f
                var bassBeat = 0f
                for (i in 0 until notesArr.length()) {
                    val n = notesArr.optJSONObject(i) ?: continue
                    val noteName = n.optString("note", "C").trim().ifEmpty { "C" }
                    val octave = n.optInt("octave", 4).coerceIn(1, 7)
                    val durSec = n.optDouble("durationSeconds", 0.5).toFloat().coerceAtLeast(0.1f)
                    val durBeats = (durSec * beatsPerSec).coerceAtLeast(0.25f)
                    val voice = n.optString("voice", "melody").lowercase()
                    if (voice == "bass") {
                        bassNotes += NovaSongNote("$noteName$octave", bassBeat, durBeats)
                        bassBeat += durBeats
                    } else {
                        melodyNotes += NovaSongNote("$noteName$octave", melodyBeat, durBeats)
                        melodyBeat += durBeats
                    }
                }
            }

            NovaSongSpec(
                title = songObj.optString("title", "Untitled Nova Song"),
                genre = songObj.optString("genre", "Synthwave"),
                mood = songObj.optString("mood", "Energetic"),
                tempoBpm = bpm,
                key = songObj.optString("key", "C Major"),
                timeSignature = songObj.optString("timeSignature", "4/4"),
                chords = chords,
                melodyNotes = melodyNotes.ifEmpty { NovaSongSpec.defaultSample().melodyNotes },
                bassNotes = bassNotes.ifEmpty { NovaSongSpec.defaultSample().bassNotes },
                lyrics = songObj.optString("lyrics", ""),
                description = songObj.optString("description", "Composed by NOVA Server Engine."),
            )
        }.getOrNull()

        fun parseServerPlanJson(
            rawJson: String,
            fallbackGoal: String,
            targetHint: String,
        ): AutonomousPlan {
            val root = org.json.JSONObject(rawJson)
            val planObj = root.optJSONObject("plan") ?: root
            val stepsJson = planObj.optJSONArray("steps")
                ?: throw IllegalStateException("NOVA Server plan is missing its steps array.")
            val steps = (0 until stepsJson.length()).map { index ->
                val step = stepsJson.getJSONObject(index)
                AutonomousPlanStep(
                    stepNumber = step.optInt("stepNumber", index + 1),
                    title = step.optString("title", "Plan step ${index + 1}"),
                    targetPlatform = step.optString("targetPlatform", targetHint),
                    actionType = step.optString("actionType", "manual_review"),
                    targetPath = step.optString("targetPath", ""),
                    payloadPreview = step.optString("payloadPreview", ""),
                    verificationCheck = step.optString("verificationCheck", "Review the result manually."),
                    requiresConfirmation = step.optBoolean("requiresConfirmation", true),
                )
            }
            check(steps.isNotEmpty()) { "NOVA Server returned a plan with no steps." }
            return AutonomousPlan(
                goal = planObj.optString("goal", fallbackGoal),
                reasoningSummary = planObj.optString("reasoningSummary", ""),
                architectureNotes = planObj.optString("architectureNotes", ""),
                steps = steps,
            )
        }
    }
}
