package com.example.ui

import android.graphics.Bitmap
import android.util.Log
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
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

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
    private val workspaceRepo: NovaWorkspaceRepository,
    private val aiRepo: NovaEngineRepository,
    private val backendRepo: NovaBackendRepository,
    val currentUserId: String,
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

    private val _bannerFeedback = MutableStateFlow<String?>(null)
    val bannerFeedback: StateFlow<String?> = _bannerFeedback.asStateFlow()

    val projectsState: StateFlow<UiState<List<NovaProject>>> = workspaceRepo.observeProjects(currentUserId)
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
            emit(UiState.Error(root.message ?: "Failed to load NOVA projects"))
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
            } else {
                workspaceRepo.observeMessages(currentUserId, projectId)
                    .map<List<NovaMessage>, UiState<List<NovaMessage>>> { UiState.Success(it) }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val root = firestoreError ?: error
                        Log.w(TAG, "Error observing messages", root)
                        emit(UiState.Error(root.message ?: "Failed to load conversation history"))
                    }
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
            } else {
                workspaceRepo.observeAuditLogs(currentUserId, projectId)
                    .map<List<NovaAuditLog>, UiState<List<NovaAuditLog>>> { UiState.Success(it) }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val root = firestoreError ?: error
                        Log.w(TAG, "Error observing audit logs", root)
                        emit(UiState.Error(root.message ?: "Failed to load audit logs"))
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading,
        )

    init {
        viewModelScope.launch {
            workspaceRepo.ensureDefaultProject(currentUserId).onSuccess { id ->
                if (_selectedProjectId.value == null) {
                    _selectedProjectId.value = id
                }
            }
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
            workspaceRepo.addMessage(
                projectId = project.id,
                role = "USER",
                mode = mode,
                content = trimmed,
            )

            try {
                val reply = aiRepo.streamReasoningTurn(
                    userPrompt = trimmed,
                    mode = mode,
                    projectContext = project.contextSummary,
                    recentMessages = recentHistory,
                    attachedImage = attachedImage,
                    onChunk = { partial ->
                        _engineStreamState.value = EngineStreamState.Streaming(partial)
                    }
                )
                if (reply.isBlank()) {
                    _engineStreamState.value = EngineStreamState.Error("NOVA Engine returned an empty response.")
                    return@launch
                }

                val extractedCode = extractFirstCodeBlock(reply)
                workspaceRepo.addMessage(
                    projectId = project.id,
                    role = "NOVA",
                    mode = mode,
                    content = reply,
                    codeSnippet = extractedCode.second,
                    codeLanguage = extractedCode.first,
                )
                workspaceRepo.logAudit(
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
                workspaceRepo.logAudit(project.id, AuditChannel.NOVA_ENGINE, "reasoning_turn", project.name, AuditStatus.ERROR, msg)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "NOVA Engine failed: ${e.javaClass.simpleName}")
                val msg = NovaSecurityGuard.sanitizeExceptionMessage(e, "NOVA Engine inference failed.")
                _engineStreamState.value = EngineStreamState.Error(msg)
                workspaceRepo.logAudit(project.id, AuditChannel.NOVA_ENGINE, "reasoning_turn", project.name, AuditStatus.ERROR, msg)
            }
        }
    }

    fun generateAutonomousPlan(goal: String, targetHint: String = "ROBLOX_STUDIO") {
        val trimmed = goal.trim()
        if (trimmed.isEmpty()) return
        val project = activeProject() ?: return

        viewModelScope.launch {
            _planState.value = PlanUiState.Loading
            try {
                val plan = aiRepo.generateAutonomousPlan(
                    goal = trimmed,
                    projectContext = project.contextSummary,
                    targetHint = targetHint,
                )
                _planState.value = PlanUiState.Ready(plan)
                workspaceRepo.logAudit(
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
        viewModelScope.launch {
            val action = when (step.actionType) {
                "create_or_update_script" -> "create_or_update_script"
                "set_properties" -> "set_properties"
                "delete_instance" -> "delete_instance"
                else -> "create_instance"
            }
            val result = backendRepo.pushStudioArtifact(
                baseUrl = backendUrl,
                action = action,
                targetPath = step.targetPath,
                name = step.title.replace(" ", "_").take(40),
                className = if (action == "create_or_update_script") "Script" else "Folder",
                sourceOrPropertiesJson = step.payloadPreview,
                projectId = project.id,
            )
            result.onSuccess { dispatch ->
                _backendState.update { it.copy(lastDispatch = dispatch, error = null) }
                val status = if (dispatch.ok) AuditStatus.SUCCESS else AuditStatus.ERROR
                workspaceRepo.logAudit(
                    projectId = project.id,
                    channel = AuditChannel.NOVA_CONNECT,
                    action = action,
                    target = step.targetPath,
                    status = status,
                    detail = "HTTP ${dispatch.httpCode}: ${dispatch.summary}",
                )
                _bannerFeedback.value = if (dispatch.ok) {
                    "Dispatched '${step.title}' to NOVA backend."
                } else {
                    "Backend responded HTTP ${dispatch.httpCode}: ${dispatch.summary}"
                }
            }.onFailure { err ->
                val msg = NovaSecurityGuard.sanitizeExceptionMessage(err, "Studio dispatch failed.")
                _backendState.update { it.copy(error = msg) }
                workspaceRepo.logAudit(project.id, AuditChannel.NOVA_CONNECT, action, step.targetPath, AuditStatus.ERROR, msg)
                _bannerFeedback.value = msg
            }
        }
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
                workspaceRepo.logAudit(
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
                workspaceRepo.logAudit(project.id, AuditChannel.NOVA_CONNECT, action, targetPath, AuditStatus.ERROR, msg)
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
                workspaceRepo.logAudit(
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
                workspaceRepo.logAudit(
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
                workspaceRepo.logAudit(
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
            workspaceRepo.createProject(
                name = name,
                platform = platform,
                description = description,
                contextSummary = contextSummary,
            ).onSuccess { newId ->
                _selectedProjectId.value = newId
                _bannerFeedback.value = "Created workspace '$name'."
            }.onFailure { err ->
                _bannerFeedback.value = err.localizedMessage ?: "Failed to create workspace."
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
            workspaceRepo.updateProjectContext(
                projectId = project.id,
                name = name,
                platform = platform,
                description = description,
                contextSummary = contextSummary,
                backendUrl = validatedUrl,
            ).onSuccess {
                workspaceRepo.logAudit(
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
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            workspaceRepo.deleteProject(projectId).onSuccess {
                if (_selectedProjectId.value == projectId) {
                    _selectedProjectId.value = null
                }
                _bannerFeedback.value = "Workspace deleted."
            }.onFailure { err ->
                _bannerFeedback.value = err.localizedMessage ?: "Failed to delete workspace."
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
    }
}
