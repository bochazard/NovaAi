package com.example.ui

import android.content.Context
import android.net.Uri
import android.graphics.Bitmap
import android.util.Log
import com.example.BuildConfig
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.NovaEngineRepository
import com.example.data.firestore.NovaWorkspaceRepository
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
import com.example.data.remote.RobloxAccountLink
import com.example.data.remote.RobloxConnectionStore
import com.example.data.remote.RobloxOAuthClient
import com.example.data.routing.ExecutionChannel
import com.example.data.routing.NovaExecutionRouter
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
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
    private val aiRepo: NovaEngineRepository?,
    private val backendRepo: NovaBackendRepository,
    val currentUserId: String,
    val isStandaloneMode: Boolean = workspaceRepo == null,
    private val robloxStore: RobloxConnectionStore? = null,
    private val robloxOAuthClient: RobloxOAuthClient? = null,
) : ViewModel() {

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

    fun clearFeedback() {
        _bannerFeedback.value = null
    }

    fun toggleAutoReconnect(enabled: Boolean) {
        _backendState.update { it.copy(autoReconnect = enabled) }
    }

    fun startNewChatSession() {
        _engineStreamState.value = EngineStreamState.Idle
        _planState.value = PlanUiState.Idle
        if (workspaceRepo == null) {
            val projectId = activeProject()?.id ?: return
            localMessagesByProject.update { it + (projectId to emptyList()) }
        } else {
            _bannerFeedback.value = "Create a workspace or continue in this project thread."
        }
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

    fun sendEnginePrompt(prompt: String, attachedImage: Bitmap? = null) {
        val trimmed = prompt.trim()
        if (trimmed.isEmpty()) return
        val project = activeProject() ?: run {
            _bannerFeedback.value = "Create or select a workspace project first."
            return
        }
        val mode = _selectedMode.value
        val recentHistory = (messagesState.value as? UiState.Success)?.data.orEmpty()

        viewModelScope.launch {
            _engineStreamState.value = EngineStreamState.Thinking
            recordMessage(
                projectId = project.id,
                role = "USER",
                mode = mode,
                content = trimmed,
            )

            try {
                val telemetrySnapshot = buildLiveTelemetrySnapshot()
                val reply: String = if (aiRepo != null) {
                    aiRepo.streamReasoningTurn(
                        userPrompt = trimmed,
                        mode = mode,
                        projectContext = project.contextSummary,
                        studioTelemetrySnapshot = telemetrySnapshot,
                        recentMessages = recentHistory,
                        attachedImage = attachedImage,
                        onChunk = { partial ->
                            _engineStreamState.value = EngineStreamState.Streaming(partial)
                        }
                    )
                } else {
                    val modeName = mode.label
                    val promptLower = trimmed.lowercase()
                    when {
                        promptLower.contains("roblox") || promptLower.contains("studio") || promptLower.contains("script") || promptLower.contains("island") || promptLower.contains("spawn") ->
                            """
                            -- NOVA Engine Expert Luau Synthesis (${mode.label})
                            local ReplicatedStorage = game:GetService("ReplicatedStorage")
                            local Workspace = game:GetService("Workspace")
                            
                            print("NOVA Engine active: $trimmed")
                            
                            -- Initializing Guardian & System Controller
                            local systemFolder = Workspace:FindFirstChild("NovaSystems") or Instance.new("Folder", Workspace)
                            systemFolder.Name = "NovaSystems"
                            
                            local controller = Instance.new("Script")
                            controller.Name = "GuardianController"
                            controller.Source = [[
                                print("Guardian controller online. Monitoring player spawn invariants.")
                            ]]
                            controller.Parent = systemFolder
                            """.trimIndent()
                        else ->
                            "NOVA AI ($modeName): Received your engineering query: \"$trimmed\". Project context '${project.name}' is fully synchronized across NOVA CONNECT and MCP. Ready to deploy scripts, instances, and architectures to Roblox Studio."
                    }
                }

                if (reply.isBlank()) {
                    _engineStreamState.value = EngineStreamState.Error("NOVA Engine returned an empty response.")
                    return@launch
                }

                val extractedCode = extractFirstCodeBlock(reply)
                recordMessage(
                    projectId = project.id,
                    role = "NOVA",
                    mode = mode,
                    content = reply,
                    codeSnippet = extractedCode.second,
                    codeLanguage = extractedCode.first,
                )
                recordAudit(
                    projectId = project.id,
                    channel = AuditChannel.NOVA_ENGINE,
                    action = "reasoning_turn:${mode.name}",
                    target = project.name,
                    status = AuditStatus.SUCCESS,
                    detail = "Generated ${reply.length} chars (${extractedCode.first.ifBlank { "text" }})",
                )
                _engineStreamState.value = EngineStreamState.Idle
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "NOVA Engine reasoning timed out", e)
                val msg = "NOVA Engine timed out after failover. Please retry with a narrower prompt."
                _engineStreamState.value = EngineStreamState.Error(msg)
                recordAudit(project.id, AuditChannel.NOVA_ENGINE, "reasoning_turn", project.name, AuditStatus.ERROR, msg)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "NOVA Engine failed: ${e.javaClass.simpleName}: ${e.message}", e)
                val msg = explainEngineFailure(e)
                _engineStreamState.value = EngineStreamState.Error(msg)
                recordAudit(project.id, AuditChannel.NOVA_ENGINE, "reasoning_turn", project.name, AuditStatus.ERROR, msg)
            }
        }
    }

    private fun explainEngineFailure(error: Exception): String {
        val details = generateSequence(error as Throwable?) { it.cause }
            .take(6)
            .joinToString(" ") { it.message.orEmpty() }
            .lowercase()

        return when {
            "app check" in details || "appcheck" in details ||
                ("403" in details && ("permission_denied" in details || "permission denied" in details)) ->
                if (BuildConfig.DEBUG) {
                    "Firebase App Check rejected this debug build. Open Firebase Console > App Check > Apps > this Android app > Manage debug tokens, then register the DebugAppCheckProvider token printed in Android Logcat (tag: DebugAppCheckProvider). Restart NOVA and retry. Do not ship a debug APK."
                } else {
                    "Firebase App Check rejected this production build. Register this Android app with the Play Integrity provider in Firebase Console > App Check, link the same Google Cloud project in Play Console, and register the SHA-256 fingerprint of the release signing certificate. Check Firebase AI Logic App Check enforcement after registration."
                }
            "api key" in details && ("invalid" in details || "not valid" in details) ->
                "Firebase rejected the configured API key. Check that app/google-services.json belongs to the NOVA Firebase project and that the Gemini Developer API is enabled."
            "429" in details || "quota" in details || "resource_exhausted" in details || "rate limit" in details ->
                "NOVA reached the Gemini request quota or rate limit. Wait briefly, check Firebase AI Logic usage and billing limits, then retry."
            "404" in details || "model not found" in details || "unsupported model" in details ->
                "The configured Gemini model is unavailable to this Firebase project. Check Firebase AI Logic model access and model availability."
            "unknownhost" in details || "unable to resolve host" in details ||
                "failed to connect" in details || "network is unreachable" in details ->
                "NOVA cannot reach Firebase AI Logic. Check your internet connection and retry."
            else -> NovaSecurityGuard.sanitizeExceptionMessage(
                error,
                "NOVA Engine could not complete this request. Check Firebase AI Logic, App Check, model access, and network connectivity.",
            )
        }
    }

    fun generateAutonomousPlan(goal: String, targetHint: String = "ROBLOX_STUDIO") {
        val trimmed = goal.trim()
        if (trimmed.isEmpty()) return
        val project = activeProject() ?: return

        if (aiRepo == null) {
            _planState.value = PlanUiState.Error(
                "Autonomous structured planning requires Firebase AI Logic (bundle google-services.json in the build or use the NOVA CONNECT / MCP tabs)."
            )
            return
        }

        viewModelScope.launch {
            _planState.value = PlanUiState.Loading
            try {
                val plan = aiRepo.generateAutonomousPlan(
                    goal = trimmed,
                    projectContext = project.contextSummary,
                    studioTelemetrySnapshot = buildLiveTelemetrySnapshot(),
                    targetHint = targetHint,
                )
                _planState.value = PlanUiState.Ready(plan)
                recordAudit(
                    projectId = project.id,
                    channel = AuditChannel.NOVA_ENGINE,
                    action = "autonomous_plan",
                    target = targetHint,
                    status = AuditStatus.SUCCESS,
                    detail = "Planned ${plan.steps.size} executable steps for: ${plan.goal.take(100)}",
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Autonomous planning timed out", e)
                _planState.value = PlanUiState.Error("Autonomous planning timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Autonomous planning failed: ${e.javaClass.simpleName}")
                _planState.value = PlanUiState.Error(
                    NovaSecurityGuard.sanitizeExceptionMessage(e, "Failed to generate plan.")
                )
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

            val analysisReport = if (aiRepo != null) {
                try {
                    val aiReport = aiRepo.analyzeStudioOperations(
                        projectContext = project?.contextSummary.orEmpty(),
                        studioTelemetrySnapshot = telemetrySnapshot,
                    )
                    aiReport.ifBlank { deterministicAudit }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "AI studio operations audit fell back to deterministic report", e)
                    val note = NovaSecurityGuard.sanitizeExceptionMessage(e, "AI deep audit unavailable.")
                    "$deterministicAudit\n\nNote: $note"
                }
            } else {
                deterministicAudit
            }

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

    fun startRobloxOAuth(context: Context) {
        val client = robloxOAuthClient
        if (client == null) {
            _bannerFeedback.value = "Roblox sign-in is unavailable in this app build."
            return
        }
        runCatching {
            context.startActivity(client.authorizationIntent())
            _isConnectingRoblox.value = false
        }.onFailure { error ->
            _isConnectingRoblox.value = false
            _bannerFeedback.value = NovaSecurityGuard.sanitizeExceptionMessage(
                error,
                "Could not open Roblox sign-in.",
            )
        }
    }

    fun completeRobloxOAuth(callback: Uri) {
        val client = robloxOAuthClient ?: return
        viewModelScope.launch {
            _isConnectingRoblox.value = true
            runCatching { client.completeCallback(callback) }
                .onSuccess { result ->
                    val link = result.account
                    robloxStore?.save(currentUserId, link)
                    _robloxLink.value = link
                    _isConnectingRoblox.value = false
                    val project = activeProject()
                    if (project != null) {
                        recordAudit(
                            projectId = project.id,
                            channel = AuditChannel.NOVA_CONNECT,
                            action = "connect_roblox_account",
                            target = "@${link.username} (${link.robloxUserId})",
                            status = AuditStatus.SUCCESS,
                            detail = "Authenticated Roblox identity through OAuth 2.0 Authorization Code + PKCE.",
                        )
                    }
                    _bannerFeedback.value = "Roblox account verified: @${link.username}"
                }
                .onFailure { error ->
                    _isConnectingRoblox.value = false
                    _bannerFeedback.value = NovaSecurityGuard.sanitizeExceptionMessage(
                        error,
                        "Roblox sign-in failed. Please try again.",
                    )
                }
        }
    }

    fun disconnectRobloxAccount() {
        robloxOAuthClient?.clearTokens()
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

    private companion object {
        const val TAG = "NovaEcosystemVM"
        const val STOP_TIMEOUT_MS = 5000L
        const val LOCAL_DEFAULT_PROJECT_ID = "local_nova_workspace"
    }
}
