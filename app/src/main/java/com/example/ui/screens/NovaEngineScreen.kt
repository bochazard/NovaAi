package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ai.NovaAudioAttachment
import com.example.data.ai.NovaWebsiteAnalyzer
import com.example.data.model.AutonomousPlanStep
import com.example.data.model.NovaMessage
import com.example.data.model.NovaProject
import com.example.data.model.ReasoningMode
import com.example.data.routing.ExecutionChannel
import com.example.data.routing.NovaExecutionRouter
import com.example.security.AppCheckDiagnostics
import com.example.ui.EngineStreamState
import com.example.ui.PlanUiState
import com.example.ui.UiState
import com.example.ui.components.DestructiveConfirmationDialog
import com.example.ui.components.NovaBrandMark
import com.example.ui.components.NovaCodeViewer
import com.example.ui.components.NovaDeckPanel
import com.example.ui.components.NovaErrorBanner
import com.example.ui.components.NovaRichMarkdownContent
import com.example.ui.components.NovaStatusBadge
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NovaAbyss
import com.example.ui.theme.NovaAmber
import com.example.ui.theme.NovaCyanAccent
import com.example.ui.theme.NovaEmerald
import com.example.ui.theme.NovaObsidian
import com.example.ui.theme.NovaOnViolet
import com.example.ui.theme.NovaOutline
import com.example.ui.theme.NovaOutlineSubtle
import com.example.ui.theme.NovaRoseError
import com.example.ui.theme.NovaSurface
import com.example.ui.theme.NovaSurfaceBright
import com.example.ui.theme.NovaSurfaceElevated
import com.example.ui.theme.NovaTextPrimary
import com.example.ui.theme.NovaTextSecondary
import com.example.ui.theme.NovaVioletBright
import com.example.ui.theme.NovaVioletDeep
import com.example.ui.theme.NovaVioletPrimary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun NovaEngineScreen(
    activeProject: NovaProject?,
    selectedMode: ReasoningMode,
    messagesState: UiState<List<NovaMessage>>,
    streamState: EngineStreamState,
    planState: PlanUiState,
    appCheckDiagnostics: AppCheckDiagnostics = AppCheckDiagnostics(),
    isStandaloneMode: Boolean = false,
    onSelectMode: (ReasoningMode) -> Unit,
    onSendPrompt: (String, Bitmap?, NovaAudioAttachment?) -> Unit,
    onGeneratePlan: (String, String) -> Unit,
    onDispatchPlanStep: (AutonomousPlanStep) -> Unit,
    onRefreshAppCheck: () -> Unit = {},
    onApplyDebugToken: (String) -> Unit = {},
    onGenerateDeviceDebugToken: () -> Unit = {},
    onSwitchAppCheckToRecaptcha: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showPlanView by remember { mutableStateOf(false) }
    var promptText by remember { mutableStateOf("") }
    var attachedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var attachedAudio by remember { mutableStateOf<NovaAudioAttachment?>(null) }
    var mediaError by remember { mutableStateOf<String?>(null) }
    var showUrlDialog by remember { mutableStateOf(false) }
    var urlInputText by remember { mutableStateOf("") }
    var planGoalText by remember { mutableStateOf("") }
    var planTargetHint by remember { mutableStateOf("ROBLOX_STUDIO") }
    var pendingConfirmStep by remember { mutableStateOf<AutonomousPlanStep?>(null) }
    var showAppCheckDialog by remember { mutableStateOf(false) }

    if (showPlanView) {
        BackHandler { showPlanView = false }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            mediaError = null
            scope.launch {
                val decoded = withContext(Dispatchers.IO) {
                    runCatching {
                        val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                            val src = ImageDecoder.createSource(context.contentResolver, uri)
                            ImageDecoder.decodeBitmap(src) { decoder, _, _ ->
                                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                                decoder.isMutableRequired = false
                            }
                        } else {
                            @Suppress("DEPRECATION")
                            MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
                        }
                        scaleBitmapDown(raw, maxSide = 1280)
                    }
                }
                decoded
                    .onSuccess { bmp -> attachedBitmap = bmp }
                    .onFailure {
                        attachedBitmap = null
                        mediaError = "Couldn't open that image. Please choose a PNG or JPEG."
                    }
            }
        }
    }

    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            mediaError = null
            scope.launch {
                val loaded = withContext(Dispatchers.IO) {
                    runCatching {
                        val resolver = context.contentResolver
                        val mime = resolver.getType(uri)?.takeIf { it.startsWith("audio/") } ?: "audio/mpeg"
                        var displayName = "Audio track"
                        var declaredSize = -1L
                        resolver.query(
                            uri,
                            arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                            null,
                            null,
                            null,
                        )?.use { cursor ->
                            if (cursor.moveToFirst()) {
                                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                                if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                                    displayName = cursor.getString(nameIdx).orEmpty().ifBlank { displayName }
                                }
                                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                                    declaredSize = cursor.getLong(sizeIdx)
                                }
                            }
                        }
                        if (declaredSize > NovaAudioAttachment.MAX_BYTES) {
                            error("Audio file is over 18 MB. Please pick a shorter clip.")
                        }
                        val bytes = resolver.openInputStream(uri)?.use { stream ->
                            val out = java.io.ByteArrayOutputStream()
                            val buf = ByteArray(8192)
                            var total = 0L
                            while (true) {
                                val read = stream.read(buf)
                                if (read <= 0) break
                                total += read
                                if (total > NovaAudioAttachment.MAX_BYTES) {
                                    error("Audio file is over 18 MB. Please pick a shorter clip.")
                                }
                                out.write(buf, 0, read)
                            }
                            out.toByteArray()
                        } ?: error("Couldn't read that audio file.")
                        if (bytes.isEmpty()) error("Selected audio file is empty.")
                        NovaAudioAttachment(
                            bytes = bytes,
                            mimeType = mime,
                            displayName = displayName.take(48),
                            sizeBytes = bytes.size.toLong(),
                        )
                    }
                }
                loaded
                    .onSuccess { audio -> attachedAudio = audio }
                    .onFailure { err ->
                        attachedAudio = null
                        mediaError = err.message ?: "Couldn't open that audio file."
                    }
            }
        }
    }

    if (showUrlDialog) {
        val urlCandidate = urlInputText.trim()
        val isHttpsValid = runCatching {
            NovaWebsiteAnalyzer.validateSafePublicHttpsUrl(urlCandidate, resolveDns = false)
        }.isSuccess
        AlertDialog(
            onDismissRequest = { showUrlDialog = false },
            containerColor = NovaSurfaceElevated,
            shape = RoundedCornerShape(22.dp),
            titleContentColor = NovaTextPrimary,
            textContentColor = NovaTextSecondary,
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.Language, contentDescription = null, tint = NovaVioletPrimary)
                    Text("Analyze website", style = MaterialTheme.typography.headlineSmall)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Paste a public HTTPS website link and NOVA will read and analyze it with your message.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NovaTextSecondary,
                    )
                    OutlinedTextField(
                        value = urlInputText,
                        onValueChange = { urlInputText = it },
                        label = { Text("Website URL") },
                        placeholder = { Text("https://example.com") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("website_url_input"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = NovaVioletPrimary,
                            unfocusedBorderColor = NovaOutline,
                            focusedContainerColor = NovaObsidian,
                            unfocusedContainerColor = NovaObsidian,
                        ),
                    )
                    if (urlCandidate.isNotEmpty() && !isHttpsValid) {
                        Text(
                            text = "Enter a valid public https:// URL.",
                            style = MaterialTheme.typography.labelSmall,
                            color = NovaRoseError,
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val nextPrompt = if (promptText.isBlank()) {
                            "Analyze and summarize this website: $urlCandidate"
                        } else {
                            "${promptText.trim()} $urlCandidate"
                        }
                        promptText = nextPrompt
                        urlInputText = ""
                        showUrlDialog = false
                    },
                    enabled = isHttpsValid,
                    shape = RoundedCornerShape(99.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = NovaVioletPrimary, contentColor = NovaOnViolet),
                    modifier = Modifier.testTag("insert_website_url_button"),
                ) {
                    Text("Add link", style = MaterialTheme.typography.labelLarge)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showUrlDialog = false },
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Text("Cancel", style = MaterialTheme.typography.labelLarge, color = NovaTextSecondary)
                }
            },
        )
    }

    pendingConfirmStep?.let { step ->
        DestructiveConfirmationDialog(
            title = "Run this step?",
            description = "“${step.title}” will change ${step.targetPath}. Send it to Studio now?",
            confirmLabel = "Run step",
            onConfirm = {
                onDispatchPlanStep(step)
                pendingConfirmStep = null
            },
            onDismiss = { pendingConfirmStep = null },
        )
    }

    if (showAppCheckDialog) {
        AppCheckRecoveryDialog(
            diagnostics = appCheckDiagnostics,
            onDismiss = { showAppCheckDialog = false },
            onRefresh = onRefreshAppCheck,
            onApplyDebugToken = onApplyDebugToken,
            onGenerateDeviceDebugToken = onGenerateDeviceDebugToken,
            onSwitchToRecaptcha = onSwitchAppCheckToRecaptcha,
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NovaAbyss),
    ) {
        if (!showPlanView) {
            ChatCanvasBody(
                activeProject = activeProject,
                selectedMode = selectedMode,
                isStandaloneMode = isStandaloneMode,
                messagesState = messagesState,
                streamState = streamState,
                promptText = promptText,
                attachedBitmap = attachedBitmap,
                attachedAudio = attachedAudio,
                mediaError = mediaError,
                onDismissMediaError = { mediaError = null },
                onSelectMode = onSelectMode,
                onOpenPlanner = { showPlanView = true },
                onOpenAppCheckRecovery = {
                    onRefreshAppCheck()
                    showAppCheckDialog = true
                },
                onPromptChange = { promptText = it },
                onAttachImage = {
                    runCatching {
                        photoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }.onFailure {
                        mediaError = "Photo picker isn't available on this device."
                    }
                },
                onAttachAudio = {
                    runCatching {
                        audioPicker.launch(arrayOf("audio/*"))
                    }.onFailure {
                        mediaError = "Audio picker isn't available on this device."
                    }
                },
                onOpenUrlDialog = { showUrlDialog = true },
                onClearImage = { attachedBitmap = null },
                onClearAudio = { attachedAudio = null },
                onQuickPrompt = { promptText = it },
                onSend = {
                    val toSend = promptText.trim()
                    val img = attachedBitmap
                    val audio = attachedAudio
                    if (toSend.isNotEmpty() || img != null || audio != null) {
                        promptText = ""
                        attachedBitmap = null
                        attachedAudio = null
                        mediaError = null
                        onSendPrompt(toSend, img, audio)
                    }
                },
            )
        } else {
            PlanBuilderBody(
                goalText = planGoalText,
                targetHint = planTargetHint,
                planState = planState,
                onBack = { showPlanView = false },
                onGoalChange = { planGoalText = it },
                onTargetChange = { planTargetHint = it },
                onGenerate = { onGeneratePlan(planGoalText.trim(), planTargetHint) },
                onDispatchStep = { step ->
                    if (step.requiresConfirmation) pendingConfirmStep = step
                    else onDispatchPlanStep(step)
                },
            )
        }
    }
}

@Composable
private fun ChatCanvasBody(
    activeProject: NovaProject?,
    selectedMode: ReasoningMode,
    isStandaloneMode: Boolean,
    messagesState: UiState<List<NovaMessage>>,
    streamState: EngineStreamState,
    promptText: String,
    attachedBitmap: Bitmap?,
    attachedAudio: NovaAudioAttachment?,
    mediaError: String?,
    onDismissMediaError: () -> Unit,
    onSelectMode: (ReasoningMode) -> Unit,
    onOpenPlanner: () -> Unit,
    onOpenAppCheckRecovery: () -> Unit,
    onPromptChange: (String) -> Unit,
    onAttachImage: () -> Unit,
    onAttachAudio: () -> Unit,
    onOpenUrlDialog: () -> Unit,
    onClearImage: () -> Unit,
    onClearAudio: () -> Unit,
    onQuickPrompt: (String) -> Unit,
    onSend: () -> Unit,
) {
    val listState = rememberLazyListState()
    val messages = (messagesState as? UiState.Success)?.data.orEmpty()
    val imeBottomPx = WindowInsets.ime.getBottom(LocalDensity.current)
    val isEmpty = messagesState is UiState.Success && messages.isEmpty() && streamState is EngineStreamState.Idle

    LaunchedEffect(messages.size, streamState, imeBottomPx > 0) {
        val totalCount = messages.size + if (streamState !is EngineStreamState.Idle) 1 else 0
        if (totalCount > 0 && !isEmpty) {
            runCatching { listState.animateScrollToItem(totalCount - 1) }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 760.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        when {
            messagesState is UiState.Loading -> {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        color = NovaVioletPrimary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }

            isEmpty -> {
                WelcomeEmptyCanvas(
                    activeProject = activeProject,
                    selectedMode = selectedMode,
                    isStandaloneMode = isStandaloneMode,
                    onQuickPrompt = onQuickPrompt,
                    onOpenPlanner = onOpenPlanner,
                    onSelectMode = onSelectMode,
                    modifier = Modifier.weight(1f),
                )
            }

            else -> {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(22.dp),
                ) {
                    if (messagesState is UiState.Error) {
                        item { NovaErrorBanner(message = messagesState.message) }
                    }

                    items(messages, key = { it.id }) { msg ->
                        ChatMessageEntry(message = msg)
                    }

                    when (streamState) {
                        is EngineStreamState.Thinking -> {
                            item(key = "streaming_thinking") {
                                ThinkingIndicatorRow()
                            }
                        }

                        is EngineStreamState.Streaming -> {
                            item(key = "streaming_live") {
                                AssistantStreamingEntry(text = streamState.partialText)
                            }
                        }

                        is EngineStreamState.Error -> {
                            item(key = "streaming_error") {
                                val isAppCheckError = !isStandaloneMode && (
                                    streamState.message.contains("App Check", ignoreCase = true) ||
                                        streamState.message.contains("403")
                                    )
                                NovaErrorBanner(
                                    message = streamState.message,
                                    actionLabel = if (isAppCheckError) "Fix connection token" else null,
                                    onAction = if (isAppCheckError) onOpenAppCheckRecovery else null,
                                    modifier = if (isAppCheckError) Modifier.testTag("fix_app_check_button") else Modifier,
                                )
                            }
                        }

                        EngineStreamState.Idle -> Unit
                    }
                }
            }
        }

        if (!mediaError.isNullOrBlank()) {
            NovaErrorBanner(
                message = mediaError,
                onDismiss = onDismissMediaError,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }

        FloatingComposerPill(
            promptText = promptText,
            selectedMode = selectedMode,
            attachedBitmap = attachedBitmap,
            attachedAudio = attachedAudio,
            streamState = streamState,
            onPromptChange = onPromptChange,
            onSelectMode = onSelectMode,
            onOpenPlanner = onOpenPlanner,
            onAttachImage = onAttachImage,
            onAttachAudio = onAttachAudio,
            onOpenUrlDialog = onOpenUrlDialog,
            onClearImage = onClearImage,
            onClearAudio = onClearAudio,
            onSend = onSend,
        )
    }
}

private data class StarterSuggestion(
    val icon: ImageVector,
    val label: String,
    val prompt: String,
    val opensPlanner: Boolean = false,
)

@Composable
private fun WelcomeEmptyCanvas(
    activeProject: NovaProject?,
    selectedMode: ReasoningMode,
    isStandaloneMode: Boolean,
    onQuickPrompt: (String) -> Unit,
    onOpenPlanner: () -> Unit,
    onSelectMode: (ReasoningMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val suggestions = remember {
        listOf(
            StarterSuggestion(
                icon = Icons.Rounded.Widgets,
                label = "Build a mansion in Studio",
                prompt = "Design a complete architectural prototype first, then build a beautiful luxury mansion with courtyard, warm lighting, interior rooms, and interactive doors in Roblox Studio.",
            ),
            StarterSuggestion(
                icon = Icons.Rounded.MusicNote,
                label = "Generate an AI song",
                prompt = "Compose a complete song with chords, melody notes, bass, and lyrics in Chill Lo-Fi style about starlight and quiet midnight coding.",
            ),
            StarterSuggestion(
                icon = Icons.Rounded.AutoAwesome,
                label = "Help plan a feature",
                prompt = "Help me break down a new gameplay feature into clean Luau scripts, RemoteEvents, and UI components.",
            ),
            StarterSuggestion(
                icon = Icons.Rounded.Route,
                label = "Plan step by step",
                prompt = "",
                opensPlanner = true,
            ),
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        NovaBrandMark(sizeDp = 42)
        Spacer(Modifier.height(18.dp))
        Text(
            text = "What can I help you build?",
            style = MaterialTheme.typography.headlineMedium,
            color = NovaTextPrimary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = if (activeProject != null) {
                "Working in ${activeProject.name} · ${selectedMode.shortLabel} mode"
            } else {
                "Chat, write Luau, or build directly in Roblox Studio."
            },
            style = MaterialTheme.typography.bodySmall,
            color = NovaTextSecondary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(10.dp))
        NovaStatusBadge(
            label = if (isStandaloneMode) "NOVA Server Engine" else "Firebase AI · Google",
            dotColor = if (isStandaloneMode) NovaVioletPrimary else NovaEmerald,
            modifier = Modifier.testTag("chat_active_engine_badge"),
        )

        Spacer(Modifier.height(28.dp))

        // Friendly suggestion pills (2 rows of 2 / wrapped)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            suggestions.chunked(2).forEachIndexed { rowIdx, pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    pair.forEachIndexed { colIdx, item ->
                        val flatIdx = rowIdx * 2 + colIdx
                        Surface(
                            onClick = {
                                if (item.opensPlanner) onOpenPlanner()
                                else onQuickPrompt(item.prompt)
                            },
                            color = NovaSurface,
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(1.dp, NovaOutlineSubtle),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("starter_prompt_$flatIdx"),
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = null,
                                    tint = NovaVioletBright,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = item.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = NovaTextPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(20.dp))

        // Quiet horizontal mode chips so tests & quick switching remain effortless
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ReasoningMode.entries.forEach { mode ->
                val active = mode == selectedMode
                Surface(
                    onClick = { onSelectMode(mode) },
                    color = if (active) NovaSurfaceElevated else Color.Transparent,
                    shape = RoundedCornerShape(99.dp),
                    border = BorderStroke(
                        1.dp,
                        if (active) NovaOutline else NovaOutlineSubtle,
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("mode_chip_${mode.name.lowercase()}"),
                ) {
                    Text(
                        text = mode.shortLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (active) NovaTextPrimary else NovaTextSecondary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatMessageEntry(message: NovaMessage) {
    val isUser = message.role.equals("USER", ignoreCase = true)
    if (isUser) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            Surface(
                color = NovaSurfaceElevated,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.widthIn(max = 310.dp),
            ) {
                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyLarge,
                    color = NovaTextPrimary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp),
                )
            }
        }
    } else {
        val clipboard = LocalClipboardManager.current
        var copied by remember(message.id) { mutableStateOf(false) }

        LaunchedEffect(copied) {
            if (copied) {
                delay(1800)
                copied = false
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                NovaBrandMark(sizeDp = 24)
                Text(
                    text = "NOVA",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = NovaTextPrimary,
                )
                Text(
                    text = ReasoningMode.safeValueOf(message.mode).shortLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = NovaTextSecondary,
                )
            }

            NovaRichMarkdownContent(content = message.content)

            if (message.codeSnippet.isNotBlank() && !message.content.contains("```")) {
                NovaCodeViewer(
                    title = "Snippet",
                    language = message.codeLanguage.ifBlank { "code" },
                    code = message.codeSnippet,
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = {
                        runCatching { clipboard.setText(AnnotatedString(message.content)) }
                            .onSuccess { copied = true }
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("copy_reply_${message.id}"),
                ) {
                    Icon(
                        imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                        contentDescription = if (copied) "Copied" else "Copy reply",
                        tint = if (copied) NovaEmerald else NovaTextSecondary,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (copied) "Copied" else "Copy",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (copied) NovaEmerald else NovaTextSecondary,
                    )
                }
            }
        }
    }
}

@Composable
private fun ThinkingIndicatorRow() {
    val transition = rememberInfiniteTransition(label = "nova_pulse")
    val pulse by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(750, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse_alpha",
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        NovaBrandMark(sizeDp = 24)
        Box(
            modifier = Modifier
                .size(8.dp)
                .alpha(pulse)
                .background(NovaVioletPrimary, CircleShape),
        )
        Text(
            text = "Thinking...",
            style = MaterialTheme.typography.bodyMedium,
            color = NovaTextSecondary,
        )
    }
}

@Composable
private fun AssistantStreamingEntry(text: String) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            NovaBrandMark(sizeDp = 24)
            Text(
                text = "NOVA",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = NovaTextPrimary,
            )
        }
        NovaRichMarkdownContent(content = text)
    }
}

@Composable
private fun FloatingComposerPill(
    promptText: String,
    selectedMode: ReasoningMode,
    attachedBitmap: Bitmap?,
    attachedAudio: NovaAudioAttachment?,
    streamState: EngineStreamState,
    onPromptChange: (String) -> Unit,
    onSelectMode: (ReasoningMode) -> Unit,
    onOpenPlanner: () -> Unit,
    onAttachImage: () -> Unit,
    onAttachAudio: () -> Unit,
    onOpenUrlDialog: () -> Unit,
    onClearImage: () -> Unit,
    onClearAudio: () -> Unit,
    onSend: () -> Unit,
) {
    var showModeMenu by remember { mutableStateOf(false) }
    var showAttachMenu by remember { mutableStateOf(false) }
    val detectedUrl = remember(promptText) { NovaWebsiteAnalyzer.extractFirstHttpsUrl(promptText) }
    val busy = streamState is EngineStreamState.Thinking || streamState is EngineStreamState.Streaming
    val canSend = !busy && (promptText.isNotBlank() || attachedBitmap != null || attachedAudio != null)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Surface(
            color = NovaSurface,
            shape = RoundedCornerShape(28.dp),
            border = BorderStroke(1.dp, NovaOutline),
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 8.dp),
            ) {
                if (attachedBitmap != null || attachedAudio != null || detectedUrl != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (attachedBitmap != null) {
                            Surface(
                                color = NovaSurfaceElevated,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, NovaOutlineSubtle),
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 6.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Image(
                                        bitmap = attachedBitmap.asImageBitmap(),
                                        contentDescription = "Attached photo",
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(RoundedCornerShape(10.dp)),
                                        contentScale = ContentScale.Crop,
                                    )
                                    Text(
                                        text = "Image",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = NovaTextPrimary,
                                    )
                                    IconButton(
                                        onClick = onClearImage,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("remove_image_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Remove image",
                                            tint = NovaTextSecondary,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }

                        if (attachedAudio != null) {
                            val sizeLabel = if (attachedAudio.sizeBytes >= 1024 * 1024) {
                                String.format("%.1f MB", attachedAudio.sizeBytes / (1024f * 1024f))
                            } else {
                                "${(attachedAudio.sizeBytes / 1024L).coerceAtLeast(1L)} KB"
                            }
                            Surface(
                                color = NovaSurfaceElevated,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, NovaVioletPrimary.copy(alpha = 0.55f)),
                                modifier = Modifier.testTag("attached_audio_chip"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 10.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MusicNote,
                                        contentDescription = "Attached audio",
                                        tint = NovaVioletBright,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Column {
                                        Text(
                                            text = attachedAudio.displayName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = NovaTextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = sizeLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = NovaTextSecondary,
                                        )
                                    }
                                    IconButton(
                                        onClick = onClearAudio,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("remove_audio_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Remove audio",
                                            tint = NovaTextSecondary,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }

                        if (detectedUrl != null) {
                            Surface(
                                color = NovaVioletDeep,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, NovaVioletPrimary.copy(alpha = 0.5f)),
                                modifier = Modifier.testTag("detected_website_chip"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Language,
                                        contentDescription = "Website link detected",
                                        tint = NovaVioletBright,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Text(
                                        text = "Will read website",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = NovaVioletBright,
                                    )
                                }
                            }
                        }
                    }
                }

                TextField(
                    value = promptText,
                    onValueChange = onPromptChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("engine_prompt_input"),
                    placeholder = {
                        Text(
                            text = "Message NOVA, attach media, or paste https://...",
                            style = MaterialTheme.typography.bodyLarge,
                            color = NovaTextSecondary,
                        )
                    },
                    textStyle = MaterialTheme.typography.bodyLarge,
                    maxLines = 5,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        disabledContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        disabledIndicatorColor = Color.Transparent,
                        focusedTextColor = NovaTextPrimary,
                        unfocusedTextColor = NovaTextPrimary,
                        cursorColor = NovaVioletPrimary,
                    ),
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Box {
                            IconButton(
                                onClick = { showAttachMenu = true },
                                modifier = Modifier.testTag("attach_image_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = "Attach image, music, or website",
                                    tint = NovaTextSecondary,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            DropdownMenu(
                                expanded = showAttachMenu,
                                onDismissRequest = { showAttachMenu = false },
                                containerColor = NovaSurfaceElevated,
                            ) {
                                DropdownMenuItem(
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Image,
                                            contentDescription = null,
                                            tint = NovaVioletBright,
                                        )
                                    },
                                    text = {
                                        Text("Image", style = MaterialTheme.typography.labelLarge, color = NovaTextPrimary)
                                    },
                                    onClick = {
                                        showAttachMenu = false
                                        onAttachImage()
                                    },
                                    modifier = Modifier.testTag("attach_menu_image"),
                                )
                                DropdownMenuItem(
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.MusicNote,
                                            contentDescription = null,
                                            tint = NovaVioletBright,
                                        )
                                    },
                                    text = {
                                        Text("Music / Audio", style = MaterialTheme.typography.labelLarge, color = NovaTextPrimary)
                                    },
                                    onClick = {
                                        showAttachMenu = false
                                        onAttachAudio()
                                    },
                                    modifier = Modifier.testTag("attach_menu_audio"),
                                )
                                DropdownMenuItem(
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Language,
                                            contentDescription = null,
                                            tint = NovaVioletBright,
                                        )
                                    },
                                    text = {
                                        Text("Website URL", style = MaterialTheme.typography.labelLarge, color = NovaTextPrimary)
                                    },
                                    onClick = {
                                        showAttachMenu = false
                                        onOpenUrlDialog()
                                    },
                                    modifier = Modifier.testTag("attach_menu_website"),
                                )
                            }
                        }

                        Box {
                            Surface(
                                onClick = { showModeMenu = true },
                                color = NovaSurfaceElevated,
                                shape = RoundedCornerShape(99.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("composer_mode_selector"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = selectedMode.shortLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = NovaTextPrimary,
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = "Switch mode",
                                        tint = NovaTextSecondary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                            DropdownMenu(
                                expanded = showModeMenu,
                                onDismissRequest = { showModeMenu = false },
                                containerColor = NovaSurfaceElevated,
                            ) {
                                ReasoningMode.entries.forEach { mode ->
                                    DropdownMenuItem(
                                        text = {
                                            Column {
                                                Text(
                                                    text = mode.label,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = if (selectedMode == mode) NovaVioletBright else NovaTextPrimary,
                                                )
                                                Text(
                                                    text = mode.priorityFocus,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = NovaTextSecondary,
                                                )
                                            }
                                        },
                                        onClick = {
                                            showModeMenu = false
                                            onSelectMode(mode)
                                        },
                                    )
                                }
                            }
                        }

                        Surface(
                            onClick = onOpenPlanner,
                            color = Color.Transparent,
                            shape = RoundedCornerShape(99.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("engine_planner_tab"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Route,
                                    contentDescription = "Open planner",
                                    tint = NovaTextSecondary,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "Plan",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = NovaTextSecondary,
                                )
                            }
                        }

                        Surface(
                            onClick = {
                                onPromptChange("Compose a full chill lo-fi song with chords, melody, and lyrics")
                            },
                            color = Color.Transparent,
                            shape = RoundedCornerShape(99.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("engine_song_tab"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MusicNote,
                                    contentDescription = "Create song",
                                    tint = NovaTextSecondary,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "Song",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = NovaTextSecondary,
                                )
                            }
                        }
                    }

                    // Crisp ChatGPT-style circular Send button
                    Surface(
                        onClick = { if (canSend) onSend() },
                        enabled = canSend || busy,
                        color = if (canSend) NovaCyanAccent else NovaSurfaceBright,
                        shape = CircleShape,
                        modifier = Modifier
                            .requiredSize(48.dp)
                            .testTag("send_engine_prompt_button"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (busy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = NovaTextPrimary,
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.ArrowUpward,
                                    contentDescription = "Send message",
                                    tint = if (canSend) NovaObsidian else NovaTextSecondary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlanBuilderBody(
    goalText: String,
    targetHint: String,
    planState: PlanUiState,
    onBack: () -> Unit,
    onGoalChange: (String) -> Unit,
    onTargetChange: (String) -> Unit,
    onGenerate: () -> Unit,
    onDispatchStep: (AutonomousPlanStep) -> Unit,
) {
    val targets = listOf(
        "ROBLOX_STUDIO" to "Roblox Studio",
        "NOVA_MCP" to "Tools",
        "CODEBASE" to "Codebase",
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 760.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back to chat",
                        tint = NovaTextPrimary,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Step-by-step plan",
                        style = MaterialTheme.typography.headlineSmall,
                        color = NovaTextPrimary,
                    )
                    Text(
                        text = "Turn an idea into clear steps you can run right away.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NovaTextSecondary,
                    )
                }
            }
        }

        item {
            NovaDeckPanel {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    targets.forEach { (key, label) ->
                        val selected = targetHint == key
                        FilterChip(
                            selected = selected,
                            onClick = { onTargetChange(key) },
                            label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                            shape = RoundedCornerShape(99.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = NovaVioletDeep,
                                selectedLabelColor = NovaVioletBright,
                            ),
                            modifier = Modifier.testTag("plan_target_$key"),
                        )
                    }
                }

                OutlinedTextField(
                    value = goalText,
                    onValueChange = onGoalChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("autonomous_goal_input"),
                    label = { Text("What do you want to build?") },
                    placeholder = { Text("e.g., A floating island with a guardian, walls, egg spawns, and a shop.") },
                    minLines = 3,
                    maxLines = 5,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = NovaVioletPrimary,
                        unfocusedBorderColor = NovaOutline,
                        focusedContainerColor = NovaObsidian,
                        unfocusedContainerColor = NovaObsidian,
                    ),
                )

                Button(
                    onClick = onGenerate,
                    enabled = planState !is PlanUiState.Loading && goalText.isNotBlank(),
                    shape = RoundedCornerShape(99.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NovaVioletPrimary,
                        contentColor = NovaOnViolet,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("generate_plan_button"),
                ) {
                    if (planState is PlanUiState.Loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = NovaOnViolet,
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Creating plan...", style = MaterialTheme.typography.labelLarge)
                    } else {
                        Text("Create plan", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        when (planState) {
            is PlanUiState.Error -> item { NovaErrorBanner(message = planState.message) }
            is PlanUiState.Ready -> {
                val plan = planState.plan
                item {
                    NovaDeckPanel(containerColor = NovaSurfaceElevated) {
                        Text(
                            text = plan.goal,
                            style = MaterialTheme.typography.titleMedium,
                            color = NovaTextPrimary,
                        )
                        if (plan.reasoningSummary.isNotBlank()) {
                            Text(
                                text = plan.reasoningSummary,
                                style = MaterialTheme.typography.bodySmall,
                                color = NovaTextSecondary,
                            )
                        }
                        if (plan.architectureNotes.isNotBlank()) {
                            HorizontalDivider(color = NovaOutlineSubtle)
                            Text(
                                text = plan.architectureNotes,
                                style = MaterialTheme.typography.bodySmall,
                                color = NovaVioletBright,
                            )
                        }
                    }
                }

                items(plan.steps, key = { it.stepNumber }) { step ->
                    val routeDecision = remember(step) { NovaExecutionRouter.routeStep(step) }
                    val isStudioPlugin = routeDecision.channel == ExecutionChannel.STUDIO_PLUGIN
                    NovaDeckPanel {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                color = NovaSurfaceElevated,
                                shape = CircleShape,
                                modifier = Modifier.size(28.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "${step.stepNumber}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = NovaTextPrimary,
                                    )
                                }
                            }
                            Text(
                                text = step.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = NovaTextPrimary,
                                modifier = Modifier.weight(1f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            NovaStatusBadge(
                                label = if (isStudioPlugin) "Studio" else "Tools",
                                dotColor = if (isStudioPlugin) NovaVioletPrimary else NovaEmerald,
                            )
                        }
                        Text(
                            text = routeDecision.rationale,
                            style = MaterialTheme.typography.bodySmall,
                            color = NovaTextSecondary,
                        )
                        if (step.payloadPreview.isNotBlank()) {
                            NovaCodeViewer(
                                title = "Preview",
                                language = if (step.actionType.contains("script")) "luau" else "json",
                                code = step.payloadPreview,
                                copyTag = "copy_step_${step.stepNumber}",
                            )
                        }
                        if (step.verificationCheck.isNotBlank()) {
                            Text(
                                text = "Check: ${step.verificationCheck}",
                                style = MaterialTheme.typography.bodySmall,
                                color = NovaEmerald,
                            )
                        }
                        OutlinedButton(
                            onClick = { onDispatchStep(step) },
                            shape = RoundedCornerShape(99.dp),
                            border = BorderStroke(1.dp, NovaOutline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("dispatch_step_${step.stepNumber}"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = NovaTextPrimary,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isStudioPlugin) "Run in Studio" else "Run tool",
                                style = MaterialTheme.typography.labelLarge,
                                color = NovaTextPrimary,
                            )
                        }
                    }
                }
            }

            else -> Unit
        }
    }
}

private fun scaleBitmapDown(bitmap: Bitmap, maxSide: Int): Bitmap {
    val width = bitmap.width
    val height = bitmap.height
    if (width <= 0 || height <= 0) return bitmap
    if (width <= maxSide && height <= maxSide) return bitmap
    val ratio = width.toFloat() / height.toFloat()
    val targetW: Int
    val targetH: Int
    if (ratio >= 1f) {
        targetW = maxSide
        targetH = (maxSide / ratio).toInt().coerceAtLeast(1)
    } else {
        targetH = maxSide
        targetW = (maxSide * ratio).toInt().coerceAtLeast(1)
    }
    return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
}

@Composable
fun AppCheckRecoveryDialog(
    diagnostics: AppCheckDiagnostics,
    onDismiss: () -> Unit,
    onRefresh: () -> Unit,
    onApplyDebugToken: (String) -> Unit,
    onGenerateDeviceDebugToken: () -> Unit,
    onSwitchToRecaptcha: () -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    var tokenInput by remember(diagnostics.customDebugToken) {
        mutableStateOf(diagnostics.customDebugToken)
    }
    var copiedToken by remember { mutableStateOf(false) }

    LaunchedEffect(copiedToken) {
        if (copiedToken) {
            delay(2000)
            copiedToken = false
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NovaSurfaceElevated,
        shape = RoundedCornerShape(22.dp),
        titleContentColor = NovaTextPrimary,
        textContentColor = NovaTextSecondary,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.Security, contentDescription = null, tint = NovaVioletPrimary)
                Text("App Check", style = MaterialTheme.typography.headlineSmall)
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                NovaStatusBadge(
                    label = if (diagnostics.tokenReady) "${diagnostics.mode} · Verified" else "${diagnostics.mode} · Pending",
                    dotColor = if (diagnostics.tokenReady) NovaEmerald else NovaAmber,
                )

                if (diagnostics.detail.isNotBlank()) {
                    Surface(
                        color = NovaObsidian,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, NovaOutlineSubtle),
                    ) {
                        Text(
                            text = diagnostics.detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = NovaTextPrimary,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }

                if (diagnostics.deviceDebugToken.isNotBlank()) {
                    Surface(
                        color = NovaObsidian,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, NovaOutline),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Device debug token",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = NovaTextSecondary,
                                )
                                Text(
                                    text = diagnostics.deviceDebugToken,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = NovaTextPrimary,
                                    maxLines = 2,
                                )
                            }
                            IconButton(
                                onClick = {
                                    runCatching { clipboard.setText(AnnotatedString(diagnostics.deviceDebugToken)) }
                                        .onSuccess { copiedToken = true }
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("copy_device_debug_token_button"),
                            ) {
                                Icon(
                                    imageVector = if (copiedToken) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                    contentDescription = "Copy device debug token",
                                    tint = if (copiedToken) NovaEmerald else NovaTextSecondary,
                                )
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = onGenerateDeviceDebugToken,
                    shape = RoundedCornerShape(99.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("generate_device_debug_token_button"),
                ) {
                    Text(
                        if (diagnostics.deviceDebugToken.isBlank()) "Enable debug token" else "Re-verify debug token",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }

                OutlinedTextField(
                    value = tokenInput,
                    onValueChange = { tokenInput = it },
                    label = { Text("Custom debug token") },
                    placeholder = { Text("xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_debug_token_input"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = NovaObsidian,
                        unfocusedContainerColor = NovaObsidian,
                    ),
                )

                Button(
                    onClick = { onApplyDebugToken(tokenInput) },
                    enabled = tokenInput.trim().length >= 8,
                    shape = RoundedCornerShape(99.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = NovaVioletPrimary, contentColor = NovaOnViolet),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("apply_custom_debug_token_button"),
                ) {
                    Text("Apply & verify", style = MaterialTheme.typography.labelLarge)
                }

                OutlinedButton(
                    onClick = onSwitchToRecaptcha,
                    shape = RoundedCornerShape(99.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("switch_recaptcha_mode_button"),
                ) {
                    Text("Use reCAPTCHA instead", style = MaterialTheme.typography.labelMedium)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onRefresh, modifier = Modifier.minimumInteractiveComponentSize()) {
                Text("Refresh", style = MaterialTheme.typography.labelLarge, color = NovaVioletBright)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.minimumInteractiveComponentSize()) {
                Text("Close", style = MaterialTheme.typography.labelLarge, color = NovaTextSecondary)
            }
        },
    )
}
