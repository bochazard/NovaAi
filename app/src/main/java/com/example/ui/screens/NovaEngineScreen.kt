package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Architecture
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
import com.example.ui.components.NovaCodeViewer
import com.example.ui.components.NovaErrorBanner
import com.example.ui.components.NovaRichMarkdownContent
import com.example.ui.components.NovaSparkleEmblem
import com.example.ui.components.NovaStatusBadge
import com.example.ui.components.novaGeminiAuroraBrush
import com.example.ui.theme.NovaAbyss
import com.example.ui.theme.NovaAmber
import com.example.ui.theme.NovaCyanAccent
import com.example.ui.theme.NovaEmerald
import com.example.ui.theme.NovaLavenderGlow
import com.example.ui.theme.NovaObsidian
import com.example.ui.theme.NovaOnViolet
import com.example.ui.theme.NovaOutline
import com.example.ui.theme.NovaOutlineSubtle
import com.example.ui.theme.NovaRoseError
import com.example.ui.theme.NovaSurface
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
    onSelectMode: (ReasoningMode) -> Unit,
    onSendPrompt: (String, Bitmap?) -> Unit,
    onGeneratePlan: (String, String) -> Unit,
    onDispatchPlanStep: (AutonomousPlanStep) -> Unit,
    onRefreshAppCheck: () -> Unit = {},
    onApplyDebugToken: (String) -> Unit = {},
    onGenerateDeviceDebugToken: () -> Unit = {},
    onSwitchAppCheckToRecaptcha: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var subTab by remember { mutableIntStateOf(0) } // 0 = Chat, 1 = Autonomous Planner
    var promptText by remember { mutableStateOf("") }
    var attachedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var imageError by remember { mutableStateOf<String?>(null) }
    var planGoalText by remember { mutableStateOf("") }
    var planTargetHint by remember { mutableStateOf("ROBLOX_STUDIO") }
    var pendingConfirmStep by remember { mutableStateOf<AutonomousPlanStep?>(null) }
    var showAppCheckDialog by remember { mutableStateOf(false) }

    if (subTab == 1) {
        BackHandler { subTab = 0 }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            imageError = null
            scope.launch {
                val decoded = withContext(Dispatchers.IO) {
                    runCatching {
                        val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                            val src = ImageDecoder.createSource(context.contentResolver, uri)
                            ImageDecoder.decodeBitmap(src) { decoder, _, _ ->
                                // Force software allocation so scaling/compression never crashes on HARDWARE bitmaps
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
                        imageError = "Could not load that image. Please choose a standard PNG or JPEG photo."
                    }
            }
        }
    }

    val stepToConfirm = pendingConfirmStep
    if (stepToConfirm != null) {
        val step = stepToConfirm
        DestructiveConfirmationDialog(
            title = "Confirm Studio Operation",
            description = "Step '${step.title}' (${step.actionType} on ${step.targetPath}) is marked as destructive or high-impact. Dispatch to NOVA backend?",
            confirmLabel = "Execute Step",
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(NovaObsidian, NovaAbyss, Color(0xFF140D2A))
                )
            ),
    ) {
        if (subTab == 0) {
            ReasoningChatBody(
                modifier = Modifier.weight(1f),
                activeProject = activeProject,
                selectedMode = selectedMode,
                messagesState = messagesState,
                streamState = streamState,
                promptText = promptText,
                attachedBitmap = attachedBitmap,
                imageError = imageError,
                onDismissImageError = { imageError = null },
                onSelectMode = onSelectMode,
                onOpenPlanner = { subTab = 1 },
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
                        imageError = "Photo picker is unavailable on this device."
                    }
                },
                onClearImage = { attachedBitmap = null },
                onQuickPrompt = { promptText = it },
                onSend = {
                    val toSend = promptText.trim()
                    if (toSend.isNotEmpty()) {
                        val img = attachedBitmap
                        promptText = ""
                        attachedBitmap = null
                        imageError = null
                        onSendPrompt(toSend, img)
                    }
                },
            )
        } else {
            AutonomousPlannerBody(
                modifier = Modifier.weight(1f),
                goalText = planGoalText,
                targetHint = planTargetHint,
                planState = planState,
                onBackToChat = { subTab = 0 },
                onGoalChange = { planGoalText = it },
                onTargetChange = { planTargetHint = it },
                onGenerate = { onGeneratePlan(planGoalText.trim(), planTargetHint) },
                onDispatchStep = { step ->
                    if (step.requiresConfirmation) {
                        pendingConfirmStep = step
                    } else {
                        onDispatchPlanStep(step)
                    }
                },
            )
        }
    }
}

@Composable
private fun ReasoningChatBody(
    modifier: Modifier,
    activeProject: NovaProject?,
    selectedMode: ReasoningMode,
    messagesState: UiState<List<NovaMessage>>,
    streamState: EngineStreamState,
    promptText: String,
    attachedBitmap: Bitmap?,
    imageError: String?,
    onDismissImageError: () -> Unit,
    onSelectMode: (ReasoningMode) -> Unit,
    onOpenPlanner: () -> Unit,
    onOpenAppCheckRecovery: () -> Unit,
    onPromptChange: (String) -> Unit,
    onAttachImage: () -> Unit,
    onClearImage: () -> Unit,
    onQuickPrompt: (String) -> Unit,
    onSend: () -> Unit,
) {
    val listState = rememberLazyListState()
    val messages = (messagesState as? UiState.Success)?.data.orEmpty()
    val imeBottomPx = WindowInsets.ime.getBottom(LocalDensity.current)

    LaunchedEffect(messages.size, streamState, imeBottomPx > 0) {
        val totalCount = messages.size + if (streamState !is EngineStreamState.Idle) 1 else 0
        if (totalCount > 0) {
            runCatching { listState.animateScrollToItem(totalCount - 1) }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            when (messagesState) {
                is UiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(48.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(color = NovaVioletBright)
                        }
                    }
                }
                is UiState.Error -> {
                    item {
                        NovaErrorBanner(message = messagesState.message)
                    }
                }
                is UiState.Success -> {
                    if (messages.isEmpty() && streamState is EngineStreamState.Idle) {
                        item {
                            NovaGreetingCanvas(
                                activeProject = activeProject,
                                selectedMode = selectedMode,
                                onQuickPrompt = onQuickPrompt,
                                onOpenPlanner = onOpenPlanner,
                            )
                        }
                    } else {
                        items(messages, key = { it.id }) { msg ->
                            NovaMessageTurn(msg)
                        }
                    }
                }
            }

            when (streamState) {
                is EngineStreamState.Thinking -> {
                    item(key = "streaming_thinking") {
                        NovaStreamingTurn(
                            text = "Thinking through architecture and constraints...",
                            isThinkingOnly = true,
                        )
                    }
                }
                is EngineStreamState.Streaming -> {
                    item(key = "streaming_live") {
                        NovaStreamingTurn(
                            text = streamState.partialText,
                            isThinkingOnly = false,
                        )
                    }
                }
                is EngineStreamState.Error -> {
                    item(key = "streaming_error") {
                        val isAppCheckError = streamState.message.contains("App Check", ignoreCase = true) ||
                            streamState.message.contains("403")
                        NovaErrorBanner(
                            message = streamState.message,
                            actionLabel = if (isAppCheckError) "Fix App Check / Debug Token" else null,
                            onAction = if (isAppCheckError) onOpenAppCheckRecovery else null,
                            modifier = if (isAppCheckError) Modifier.testTag("fix_app_check_button") else Modifier,
                        )
                    }
                }
                EngineStreamState.Idle -> Unit
            }
        }

        if (!imageError.isNullOrBlank()) {
            NovaErrorBanner(
                message = imageError,
                onDismiss = onDismissImageError,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }

        NovaFloatingComposerBar(
            promptText = promptText,
            selectedMode = selectedMode,
            attachedBitmap = attachedBitmap,
            streamState = streamState,
            onPromptChange = onPromptChange,
            onSelectMode = onSelectMode,
            onOpenPlanner = onOpenPlanner,
            onAttachImage = onAttachImage,
            onClearImage = onClearImage,
            onSend = onSend,
        )
    }
}

@Composable
private fun NovaFloatingComposerBar(
    promptText: String,
    selectedMode: ReasoningMode,
    attachedBitmap: Bitmap?,
    streamState: EngineStreamState,
    onPromptChange: (String) -> Unit,
    onSelectMode: (ReasoningMode) -> Unit,
    onOpenPlanner: () -> Unit,
    onAttachImage: () -> Unit,
    onClearImage: () -> Unit,
    onSend: () -> Unit,
) {
    var showModeMenu by remember { mutableStateOf(false) }
    val busy = streamState is EngineStreamState.Thinking || streamState is EngineStreamState.Streaming
    val canSend = !busy && promptText.isNotBlank()

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 720.dp)
                .align(Alignment.Center),
            color = NovaSurface,
            shape = RoundedCornerShape(28.dp),
            border = BorderStroke(
                1.dp,
                if (canSend) NovaVioletBright.copy(alpha = 0.55f) else NovaOutline.copy(alpha = 0.75f),
            ),
            tonalElevation = 4.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 8.dp),
            ) {
                if (attachedBitmap != null) {
                    Surface(
                        color = NovaSurfaceElevated,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, NovaCyanAccent.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Image(
                                bitmap = attachedBitmap.asImageBitmap(),
                                contentDescription = "Attached visual context",
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(10.dp)),
                                contentScale = ContentScale.Crop,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Image attached",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = NovaCyanAccent,
                                )
                                Text(
                                    text = "Ready for NOVA vision analysis",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = NovaTextSecondary,
                                )
                            }
                            IconButton(
                                onClick = onClearImage,
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Remove attached image",
                                    tint = NovaTextSecondary,
                                )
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
                            text = "Ask NOVA anything...",
                            style = MaterialTheme.typography.bodyLarge,
                            color = NovaTextSecondary,
                        )
                    },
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
                        cursorColor = NovaVioletBright,
                    ),
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        IconButton(
                            onClick = onAttachImage,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("attach_image_button"),
                        ) {
                            Surface(
                                color = NovaSurfaceElevated,
                                shape = CircleShape,
                                modifier = Modifier.size(34.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = "Attach screenshot or diagram",
                                        tint = NovaTextPrimary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }

                        Box {
                            Surface(
                                onClick = { showModeMenu = true },
                                color = NovaVioletDeep.copy(alpha = 0.72f),
                                shape = RoundedCornerShape(99.dp),
                                border = BorderStroke(1.dp, NovaVioletBright.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("composer_mode_selector"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Psychology,
                                        contentDescription = null,
                                        tint = NovaVioletBright,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = selectedMode.shortLabel,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = NovaTextPrimary,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.ExpandMore,
                                        contentDescription = "Change reasoning mode",
                                        tint = NovaVioletBright,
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
                                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text(
                                                    text = mode.label,
                                                    fontWeight = if (selectedMode == mode) FontWeight.Bold else FontWeight.Medium,
                                                    color = if (selectedMode == mode) NovaVioletBright else NovaTextPrimary,
                                                )
                                                Text(
                                                    text = "${mode.modelDisplayName} • ${mode.priorityFocus}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = NovaCyanAccent,
                                                )
                                            }
                                        },
                                        onClick = {
                                            showModeMenu = false
                                            onSelectMode(mode)
                                        },
                                        modifier = Modifier.testTag("mode_chip_${mode.name.lowercase()}"),
                                    )
                                }
                            }
                        }

                        Surface(
                            onClick = onOpenPlanner,
                            color = NovaSurfaceElevated,
                            shape = RoundedCornerShape(99.dp),
                            border = BorderStroke(1.dp, NovaOutline.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("engine_planner_tab"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Architecture,
                                    contentDescription = null,
                                    tint = NovaCyanAccent,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "Plan",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = NovaTextPrimary,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }

                    Spacer(Modifier.width(8.dp))

                    Surface(
                        onClick = { if (canSend) onSend() },
                        enabled = canSend || busy,
                        color = if (canSend) NovaVioletPrimary else NovaSurfaceElevated,
                        shape = CircleShape,
                        border = if (canSend) BorderStroke(1.dp, NovaVioletBright.copy(alpha = 0.5f)) else null,
                        modifier = Modifier
                            .requiredSize(48.dp)
                            .testTag("send_engine_prompt_button"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (busy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = NovaVioletBright,
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = "Send to NOVA Engine",
                                    tint = if (canSend) NovaOnViolet else NovaTextSecondary,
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

private data class NovaStarterPrompt(
    val title: String,
    val subtitle: String,
    val prompt: String,
    val icon: ImageVector,
    val tint: Color,
)

@Composable
private fun NovaGreetingCanvas(
    activeProject: NovaProject?,
    selectedMode: ReasoningMode,
    onQuickPrompt: (String) -> Unit,
    onOpenPlanner: () -> Unit,
) {
    val starters = remember {
        listOf(
            NovaStarterPrompt(
                title = "Build a Mansion",
                subtitle = "Plan & build in Studio",
                prompt = "Design a complete architectural prototype first, then build a beautiful luxury mansion with courtyard, warm lighting, interior rooms, and interactive doors in Roblox Studio.",
                icon = Icons.Rounded.Home,
                tint = NovaVioletBright,
            ),
            NovaStarterPrompt(
                title = "Audit Operations",
                subtitle = "Inspect MCP & Studio",
                prompt = "Analyze all live connected MCP plugin operations, Roblox Studio status, queued actions, and execution routing.",
                icon = Icons.Rounded.Psychology,
                tint = NovaCyanAccent,
            ),
            NovaStarterPrompt(
                title = "RK4 Physics",
                subtitle = "Orbital solver & tests",
                prompt = "Derive a 4th-order Runge-Kutta orbital integrator in Python and verify energy conservation invariants.",
                icon = Icons.Rounded.Science,
                tint = NovaLavenderGlow,
            ),
            NovaStarterPrompt(
                title = "Step Planner",
                subtitle = "Multi-stage roadmap",
                prompt = "",
                icon = Icons.Rounded.Architecture,
                tint = NovaEmerald,
            ),
        )
    }

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 760.dp)
                .padding(top = 12.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    color = NovaVioletDeep.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(99.dp),
                    border = BorderStroke(1.dp, NovaVioletBright.copy(alpha = 0.38f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        NovaSparkleEmblem(sizeDp = 20)
                        Text(
                            text = "NOVA AI • ${selectedMode.modelDisplayName}",
                            style = MaterialTheme.typography.labelMedium,
                            color = NovaVioletBright,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                Text(
                    text = "Hello, Engineer",
                    style = MaterialTheme.typography.displaySmall.copy(
                        brush = novaGeminiAuroraBrush(),
                        fontWeight = FontWeight.Bold,
                    ),
                )
                Text(
                    text = "What are we architecting, scripting, or deploying today?",
                    style = MaterialTheme.typography.headlineSmall,
                    color = NovaTextSecondary,
                )
                if (activeProject != null) {
                    val host = activeProject.backendUrl
                        .removePrefix("https://")
                        .substringBefore("/")
                        .ifBlank { "Standby" }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        NovaStatusBadge(
                            label = activeProject.name.ifBlank { "Workspace" },
                            dotColor = NovaCyanAccent,
                        )
                        NovaStatusBadge(
                            label = host,
                            dotColor = NovaEmerald,
                        )
                    }
                }
            }

            // Crisp 2x2 starter grid (no clipped horizontal scrolling!)
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                starters.chunked(2).forEachIndexed { rowIdx, rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        rowItems.forEachIndexed { colIdx, item ->
                            val idx = rowIdx * 2 + colIdx
                            Surface(
                                onClick = {
                                    if (item.prompt.isBlank()) onOpenPlanner()
                                    else onQuickPrompt(item.prompt)
                                },
                                color = NovaSurface,
                                shape = RoundedCornerShape(22.dp),
                                border = BorderStroke(1.dp, NovaOutlineSubtle),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(126.dp)
                                    .testTag("starter_prompt_$idx"),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Surface(
                                        color = item.tint.copy(alpha = 0.14f),
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, item.tint.copy(alpha = 0.3f)),
                                        modifier = Modifier.size(36.dp),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = item.icon,
                                                contentDescription = null,
                                                tint = item.tint,
                                                modifier = Modifier.size(19.dp),
                                            )
                                        }
                                    }
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = NovaTextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = item.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = NovaTextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NovaMessageTurn(message: NovaMessage) {
    val isUser = message.role == "USER"
    val clipboard = LocalClipboardManager.current
    var copied by remember(message.id) { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1800)
            copied = false
        }
    }

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 760.dp),
        ) {
            if (isUser) {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Surface(
                        modifier = Modifier.widthIn(max = 330.dp),
                        color = NovaVioletDeep.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, NovaVioletBright.copy(alpha = 0.35f)),
                        shape = RoundedCornerShape(
                            topStart = 22.dp,
                            topEnd = 22.dp,
                            bottomStart = 22.dp,
                            bottomEnd = 6.dp,
                        ),
                    ) {
                        Text(
                            text = message.content,
                            style = MaterialTheme.typography.bodyLarge,
                            color = NovaTextPrimary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    NovaSparkleEmblem(sizeDp = 30)
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "NOVA",
                                style = MaterialTheme.typography.labelLarge,
                                color = NovaVioletBright,
                                fontWeight = FontWeight.Bold,
                            )
                            Surface(
                                color = NovaSurfaceElevated,
                                shape = RoundedCornerShape(99.dp),
                                border = BorderStroke(1.dp, NovaOutlineSubtle),
                            ) {
                                Text(
                                    text = ReasoningMode.safeValueOf(message.mode).shortLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = NovaCyanAccent,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                        }

                        NovaRichMarkdownContent(content = message.content)

                        if (message.codeSnippet.isNotBlank() && !message.content.contains("```")) {
                            NovaCodeViewer(
                                title = "Generated Artifact",
                                language = message.codeLanguage.ifBlank { "code" },
                                code = message.codeSnippet,
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            IconButton(
                                onClick = {
                                    runCatching { clipboard.setText(AnnotatedString(message.content)) }
                                        .onSuccess { copied = true }
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("copy_reply_${message.id}"),
                            ) {
                                Icon(
                                    imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                    contentDescription = if (copied) "Copied NOVA reply" else "Copy NOVA reply",
                                    tint = if (copied) NovaEmerald else NovaTextSecondary,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                            Text(
                                text = if (copied) "Copied" else "Copy reply",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (copied) NovaEmerald else NovaTextSecondary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NovaStreamingTurn(
    text: String,
    isThinkingOnly: Boolean,
) {
    val transition = rememberInfiniteTransition(label = "nova_pulse")
    val pulseAlpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(750),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse_alpha",
    )

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 760.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            NovaSparkleEmblem(sizeDp = 30, modifier = Modifier.alpha(pulseAlpha))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    color = NovaVioletDeep.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(99.dp),
                    border = BorderStroke(1.dp, NovaVioletBright.copy(alpha = 0.4f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(13.dp),
                            color = NovaVioletBright,
                            strokeWidth = 2.dp,
                        )
                        Text(
                            text = if (isThinkingOnly) "NOVA • Reasoning" else "NOVA • Streaming response",
                            style = MaterialTheme.typography.labelMedium,
                            color = NovaVioletBright,
                        )
                    }
                }
                if (isThinkingOnly) {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = NovaTextSecondary,
                    )
                } else {
                    NovaRichMarkdownContent(content = text)
                }
            }
        }
    }
}

@Composable
private fun AutonomousPlannerBody(
    modifier: Modifier,
    goalText: String,
    targetHint: String,
    planState: PlanUiState,
    onBackToChat: () -> Unit,
    onGoalChange: (String) -> Unit,
    onTargetChange: (String) -> Unit,
    onGenerate: () -> Unit,
    onDispatchStep: (AutonomousPlanStep) -> Unit,
) {
    val targets = listOf("ROBLOX_STUDIO", "NOVA_MCP", "CODEBASE")

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    onClick = onBackToChat,
                    color = NovaSurface,
                    shape = RoundedCornerShape(99.dp),
                    border = BorderStroke(1.dp, NovaOutline),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("engine_chat_tab"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back to NOVA Chat",
                            modifier = Modifier.size(18.dp),
                        )
                        Text("Chat", style = MaterialTheme.typography.labelLarge)
                    }
                }
                Column {
                    Text(
                        text = "Autonomous Planner",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = NovaTextPrimary,
                    )
                    Text(
                        text = "Multi-step execution roadmap",
                        style = MaterialTheme.typography.bodySmall,
                        color = NovaTextSecondary,
                    )
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = NovaSurface),
                border = BorderStroke(1.dp, NovaOutline),
                shape = RoundedCornerShape(22.dp),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "Decompose goals into dimensions, Luau/code scripts, and verifiable execution steps.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NovaTextSecondary,
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        targets.forEach { target ->
                            FilterChip(
                                selected = targetHint == target,
                                onClick = { onTargetChange(target) },
                                label = { Text(target.replace("_", " ")) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = NovaVioletDeep,
                                    selectedLabelColor = NovaVioletBright,
                                ),
                                modifier = Modifier.testTag("plan_target_$target"),
                            )
                        }
                    }

                    OutlinedTextField(
                        value = goalText,
                        onValueChange = onGoalChange,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("autonomous_goal_input"),
                        label = { Text("Engineering Goal") },
                        placeholder = {
                            Text("e.g., Create an island with a guardian, walls, egg spawn system, and shop.")
                        },
                        minLines = 2,
                        maxLines = 4,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = NovaVioletBright,
                            unfocusedBorderColor = NovaOutline,
                            focusedContainerColor = NovaObsidian,
                            unfocusedContainerColor = NovaObsidian,
                        ),
                    )

                    Button(
                        onClick = onGenerate,
                        enabled = planState !is PlanUiState.Loading && goalText.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NovaVioletPrimary,
                            contentColor = NovaOnViolet,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("generate_plan_button"),
                        shape = RoundedCornerShape(99.dp),
                    ) {
                        if (planState is PlanUiState.Loading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = NovaOnViolet,
                                strokeWidth = 2.dp,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Synthesizing Plan...")
                        } else {
                            Icon(Icons.Rounded.RocketLaunch, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Generate Executable Plan", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        when (planState) {
            is PlanUiState.Error -> {
                item {
                    NovaErrorBanner(message = planState.message)
                }
            }
            is PlanUiState.Ready -> {
                val plan = planState.plan
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = NovaSurfaceElevated),
                        border = BorderStroke(1.dp, NovaVioletBright.copy(alpha = 0.45f)),
                        shape = RoundedCornerShape(20.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = plan.goal,
                                style = MaterialTheme.typography.titleLarge,
                                color = NovaVioletBright,
                            )
                            if (plan.reasoningSummary.isNotBlank()) {
                                Text(plan.reasoningSummary, style = MaterialTheme.typography.bodyMedium)
                            }
                            if (plan.architectureNotes.isNotBlank()) {
                                Text(
                                    text = "Architecture: ${plan.architectureNotes}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NovaCyanAccent,
                                )
                            }
                        }
                    }
                }

                items(plan.steps, key = { it.stepNumber }) { step ->
                    val routeDecision = remember(step) { NovaExecutionRouter.routeStep(step) }
                    val isStudioPlugin = routeDecision.channel == ExecutionChannel.STUDIO_PLUGIN
                    Card(
                        colors = CardDefaults.cardColors(containerColor = NovaSurface),
                        border = BorderStroke(1.dp, NovaOutlineSubtle),
                        shape = RoundedCornerShape(20.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Surface(
                                    color = NovaVioletDeep,
                                    shape = CircleShape,
                                    modifier = Modifier.size(30.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = step.stepNumber.toString(),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = NovaVioletBright,
                                        )
                                    }
                                }
                                Text(
                                    text = step.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.weight(1f),
                                )
                                NovaStatusBadge(
                                    label = step.actionType,
                                    dotColor = if (step.requiresConfirmation) NovaRoseError else NovaCyanAccent,
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                NovaStatusBadge(
                                    label = routeDecision.channel.label,
                                    dotColor = if (isStudioPlugin) NovaCyanAccent else NovaEmerald,
                                )
                                Text(
                                    text = step.targetPath,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = NovaTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Text(
                                text = routeDecision.rationale,
                                style = MaterialTheme.typography.bodySmall,
                                color = NovaTextSecondary,
                            )
                            if (step.payloadPreview.isNotBlank()) {
                                NovaCodeViewer(
                                    title = "Operation Payload",
                                    language = if (step.actionType.contains("script")) "luau" else "json",
                                    code = step.payloadPreview,
                                    copyTag = "copy_step_${step.stepNumber}",
                                )
                            }
                            Text(
                                text = "Verify: ${step.verificationCheck}",
                                style = MaterialTheme.typography.bodySmall,
                                color = NovaEmerald,
                            )
                            OutlinedButton(
                                onClick = { onDispatchStep(step) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("dispatch_step_${step.stepNumber}"),
                                shape = RoundedCornerShape(99.dp),
                                border = BorderStroke(1.dp, NovaVioletBright.copy(alpha = 0.5f)),
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = NovaVioletBright)
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (isStudioPlugin) "Execute via Studio Plugin" else "Dispatch via NOVA MCP",
                                    color = NovaTextPrimary,
                                )
                            }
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
        containerColor = NovaSurface,
        titleContentColor = NovaTextPrimary,
        textContentColor = NovaTextSecondary,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.Security, contentDescription = null, tint = NovaVioletBright)
                Text("Firebase App Check", style = MaterialTheme.typography.titleLarge)
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                NovaStatusBadge(
                    label = "${diagnostics.mode} • ${if (diagnostics.tokenReady) "Verified" else "Needs Attestation"}",
                    dotColor = if (diagnostics.tokenReady) NovaEmerald else NovaAmber,
                )

                if (diagnostics.detail.isNotBlank()) {
                    Surface(
                        color = NovaObsidian,
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(1.dp, NovaOutline),
                    ) {
                        Text(
                            text = diagnostics.detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = NovaTextPrimary,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }

                Text(
                    text = if (diagnostics.tokenReady) {
                        "Firebase App Check debug attestation is verified and ready on launch."
                    } else {
                        "NOVA AI automatically creates and activates a persistent Device Debug Token on launch. Register the token below once in Firebase Console → App Check → Apps → NOVA AI → Manage debug tokens."
                    },
                    style = MaterialTheme.typography.bodySmall,
                )

                if (diagnostics.deviceDebugToken.isNotBlank()) {
                    Surface(
                        color = NovaObsidian,
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(1.dp, NovaCyanAccent.copy(alpha = 0.45f)),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Device Debug Token",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = NovaCyanAccent,
                                )
                                Text(
                                    text = diagnostics.deviceDebugToken,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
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
                                    tint = if (copiedToken) NovaEmerald else NovaCyanAccent,
                                )
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = onGenerateDeviceDebugToken,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("generate_device_debug_token_button"),
                ) {
                    Text(
                        if (diagnostics.deviceDebugToken.isBlank()) {
                            "Enable & Generate Device Debug Token"
                        } else {
                            "Re-verify Device Debug Token"
                        }
                    )
                }

                OutlinedTextField(
                    value = tokenInput,
                    onValueChange = { tokenInput = it },
                    label = { Text("Or paste Firebase Console debug token") },
                    placeholder = { Text("xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx") },
                    singleLine = true,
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
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NovaVioletPrimary,
                        contentColor = NovaOnViolet,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("apply_custom_debug_token_button"),
                ) {
                    Text("Apply & Verify Token")
                }

                OutlinedButton(
                    onClick = onSwitchToRecaptcha,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("switch_recaptcha_mode_button"),
                ) {
                    Text("Test reCAPTCHA Enterprise")
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onRefresh,
                modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
                Text("Refresh Status", color = NovaVioletBright)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
                Text("Close")
            }
        },
    )
}
