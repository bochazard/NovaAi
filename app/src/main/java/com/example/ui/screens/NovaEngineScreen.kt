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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.example.ui.components.NovaRichMarkdownContent
import com.example.ui.components.NovaSparkleEmblem
import com.example.ui.components.NovaStatusBadge
import com.example.ui.components.novaGeminiAuroraBrush
import kotlinx.coroutines.delay
import com.example.ui.theme.NovaAbyss
import com.example.ui.theme.NovaAmber
import com.example.ui.theme.NovaCyanAccent
import com.example.ui.theme.NovaEmerald
import com.example.ui.theme.NovaLavenderGlow
import com.example.ui.theme.NovaObsidian
import com.example.ui.theme.NovaOnViolet
import com.example.ui.theme.NovaOutline
import com.example.ui.theme.NovaRoseError
import com.example.ui.theme.NovaSurface
import com.example.ui.theme.NovaSurfaceElevated
import com.example.ui.theme.NovaVioletBright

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
    var subTab by remember { mutableIntStateOf(0) } // 0 = Gemini-style Chat, 1 = Autonomous Planner
    var promptText by remember { mutableStateOf("") }
    var attachedBitmap by remember { mutableStateOf<Bitmap?>(null) }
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
            attachedBitmap = runCatching {
                val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val src = ImageDecoder.createSource(context.contentResolver, uri)
                    ImageDecoder.decodeBitmap(src)
                } else {
                    @Suppress("DEPRECATION")
                    MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
                }
                scaleBitmapDown(raw, maxSide = 1280)
            }.getOrNull()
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
            .background(NovaAbyss),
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
                onSelectMode = onSelectMode,
                onOpenPlanner = { subTab = 1 },
                onOpenAppCheckRecovery = {
                    onRefreshAppCheck()
                    showAppCheckDialog = true
                },
                onPromptChange = { promptText = it },
                onAttachImage = {
                    photoPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onClearImage = { attachedBitmap = null },
                onQuickPrompt = { promptText = it },
                onSend = {
                    val toSend = promptText
                    val img = attachedBitmap
                    promptText = ""
                    attachedBitmap = null
                    onSendPrompt(toSend, img)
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
                onGenerate = { onGeneratePlan(planGoalText, planTargetHint) },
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
            listState.animateScrollToItem(totalCount - 1)
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            when (messagesState) {
                is UiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(40.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(color = NovaVioletBright)
                        }
                    }
                }
                is UiState.Error -> {
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = MaterialTheme.shapes.medium,
                        ) {
                            Text(
                                text = messagesState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(14.dp),
                            )
                        }
                    }
                }
                is UiState.Success -> {
                    if (messages.isEmpty() && streamState is EngineStreamState.Idle) {
                        item {
                            GeminiStyleGreetingCanvas(
                                activeProject = activeProject,
                                onQuickPrompt = onQuickPrompt,
                                onOpenPlanner = onOpenPlanner,
                            )
                        }
                    } else {
                        items(messages, key = { it.id }) { msg ->
                            GeminiMessageTurn(msg)
                        }
                    }
                }
            }

            when (streamState) {
                is EngineStreamState.Thinking -> {
                    item(key = "streaming_thinking") {
                        GeminiStreamingTurn(
                            text = "Thinking through architecture and constraints...",
                            isThinkingOnly = true,
                        )
                    }
                }
                is EngineStreamState.Streaming -> {
                    item(key = "streaming_live") {
                        GeminiStreamingTurn(
                            text = streamState.partialText,
                            isThinkingOnly = false,
                        )
                    }
                }
                is EngineStreamState.Error -> {
                    item(key = "streaming_error") {
                        val isAppCheckError = streamState.message.contains("App Check", ignoreCase = true) ||
                            streamState.message.contains("403")
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = MaterialTheme.shapes.medium,
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = streamState.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                )
                                if (isAppCheckError) {
                                    OutlinedButton(
                                        onClick = onOpenAppCheckRecovery,
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("fix_app_check_button"),
                                        shape = RoundedCornerShape(99.dp),
                                        border = BorderStroke(
                                            1.dp,
                                            MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.55f),
                                        ),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Security,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = "Fix App Check / Debug Token",
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                EngineStreamState.Idle -> Unit
            }
        }

        // Gemini Mobile Floating Pill Composer Bar
        GeminiFloatingComposerBar(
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
private fun GeminiFloatingComposerBar(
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
            border = BorderStroke(1.dp, NovaOutline.copy(alpha = 0.65f)),
            tonalElevation = 2.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 8.dp),
            ) {
                if (attachedBitmap != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Image(
                            bitmap = attachedBitmap.asImageBitmap(),
                            contentDescription = "Attached visual context",
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(12.dp)),
                            contentScale = ContentScale.Crop,
                        )
                        Text(
                            text = "Image ready for NOVA vision",
                            style = MaterialTheme.typography.bodySmall,
                            color = NovaCyanAccent,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = onClearImage,
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Remove attached image")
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
                            text = "Ask NOVA",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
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
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Attach screenshot or diagram",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        // Compact Gemini/Claude-style mode selector pill inside scrollable composer track
                        Box {
                            Surface(
                                onClick = { showModeMenu = true },
                                color = NovaSurfaceElevated,
                                shape = RoundedCornerShape(99.dp),
                                border = BorderStroke(1.dp, NovaOutline.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("composer_mode_selector"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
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
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.ExpandMore,
                                        contentDescription = "Change reasoning mode",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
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
                                                    color = if (selectedMode == mode) NovaVioletBright else MaterialTheme.colorScheme.onSurface,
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
                            border = BorderStroke(1.dp, NovaOutline.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("engine_planner_tab"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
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
                                    color = MaterialTheme.colorScheme.onSurface,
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
                        color = if (canSend) NovaVioletBright else NovaSurfaceElevated,
                        shape = CircleShape,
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
                                    tint = if (canSend) NovaOnViolet else MaterialTheme.colorScheme.onSurfaceVariant,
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

private data class GeminiStarterPrompt(
    val title: String,
    val subtitle: String,
    val prompt: String,
    val icon: ImageVector,
    val tint: Color,
)

@Composable
private fun GeminiStyleGreetingCanvas(
    activeProject: NovaProject?,
    onQuickPrompt: (String) -> Unit,
    onOpenPlanner: () -> Unit,
) {
    val starters = remember {
        listOf(
            GeminiStarterPrompt(
                title = "Build a beautiful mansion",
                subtitle = "Plan prototype first, then build directly in Roblox Studio",
                prompt = "Design a complete architectural prototype first, then build a beautiful luxury mansion with courtyard, warm lighting, interior rooms, and interactive doors in Roblox Studio.",
                icon = Icons.Rounded.Home,
                tint = NovaVioletBright,
            ),
            GeminiStarterPrompt(
                title = "Analyze connected operations",
                subtitle = "Inspect MCP plugin endpoint, queue & Studio telemetry",
                prompt = "Analyze all live connected MCP plugin operations, Roblox Studio status, queued actions, and execution routing.",
                icon = Icons.Rounded.Psychology,
                tint = NovaCyanAccent,
            ),
            GeminiStarterPrompt(
                title = "Orbital RK4 physics solver",
                subtitle = "Scientific simulation with energy invariants",
                prompt = "Derive a 4th-order Runge-Kutta orbital integrator in Python and verify energy conservation invariants.",
                icon = Icons.Rounded.Science,
                tint = NovaLavenderGlow,
            ),
            GeminiStarterPrompt(
                title = "Multi-step Studio planner",
                subtitle = "Break complex goals into staged build steps",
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
                .padding(top = 20.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    color = NovaSurfaceElevated,
                    shape = RoundedCornerShape(99.dp),
                    border = BorderStroke(1.dp, NovaOutline.copy(alpha = 0.6f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        NovaSparkleEmblem(sizeDp = 20)
                        Text(
                            text = "NOVA AI • Studio & Reasoning Engine",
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
                        fontWeight = FontWeight.SemiBold,
                    ),
                )
                Text(
                    text = "How can NOVA help you plan and build today?",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                            label = "Workspace: ${activeProject.name}",
                            dotColor = NovaCyanAccent,
                        )
                        NovaStatusBadge(
                            label = "Endpoint: $host",
                            dotColor = NovaEmerald,
                        )
                    }
                }
            }

            // Editorial Gemini + Claude rounded prompt cards
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                starters.forEachIndexed { idx, item ->
                    Surface(
                        onClick = {
                            if (item.prompt.isBlank()) {
                                onOpenPlanner()
                            } else {
                                onQuickPrompt(item.prompt)
                            }
                        },
                        color = NovaSurface,
                        shape = RoundedCornerShape(22.dp),
                        border = BorderStroke(1.dp, NovaOutline.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .width(210.dp)
                            .height(148.dp)
                            .testTag("starter_prompt_$idx"),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = item.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.BottomEnd,
                            ) {
                                Surface(
                                    color = NovaSurfaceElevated,
                                    shape = CircleShape,
                                    modifier = Modifier.size(34.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = item.icon,
                                            contentDescription = null,
                                            tint = item.tint,
                                            modifier = Modifier.size(18.dp),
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
private fun GeminiMessageTurn(message: NovaMessage) {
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
                        color = NovaSurfaceElevated,
                        border = BorderStroke(1.dp, NovaOutline.copy(alpha = 0.45f)),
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
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        )
                    }
                }
            } else {
                // Editorial Gemini + Claude + ChatGPT assistant turn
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
                                fontWeight = FontWeight.SemiBold,
                            )
                            Surface(
                                color = NovaSurfaceElevated,
                                shape = RoundedCornerShape(99.dp),
                            ) {
                                Text(
                                    text = ReasoningMode.safeValueOf(message.mode).label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            IconButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(message.content))
                                    copied = true
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("copy_reply_${message.id}"),
                            ) {
                                Icon(
                                    imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                    contentDescription = if (copied) "Copied NOVA reply" else "Copy NOVA reply",
                                    tint = if (copied) NovaEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                            Text(
                                text = if (copied) "Copied" else "Copy",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (copied) NovaEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GeminiStreamingTurn(
    text: String,
    isThinkingOnly: Boolean,
) {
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
            NovaSparkleEmblem(sizeDp = 30)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    color = NovaSurfaceElevated,
                    shape = RoundedCornerShape(99.dp),
                    border = BorderStroke(1.dp, NovaOutline.copy(alpha = 0.5f)),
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
                            text = if (isThinkingOnly) "NOVA • Planning & reasoning" else "NOVA • Executing & streaming",
                            style = MaterialTheme.typography.labelMedium,
                            color = NovaVioletBright,
                        )
                    }
                }
                if (isThinkingOnly) {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                        Text("Back to Chat", style = MaterialTheme.typography.labelLarge)
                    }
                }
                Text(
                    text = "Autonomous Planner",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = NovaSurface),
                border = BorderStroke(1.dp, NovaOutline),
                shape = MaterialTheme.shapes.large,
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "Decompose goals into dimensions, Luau/code scripts, and verifiable execution steps.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                            Text("e.g., Create a complete island with a guardian, walls, an egg spawn system, and a shop.")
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
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("generate_plan_button"),
                        shape = RoundedCornerShape(99.dp),
                    ) {
                        if (planState is PlanUiState.Loading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Synthesizing Plan...")
                        } else {
                            Icon(Icons.Rounded.RocketLaunch, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Generate Executable Plan")
                        }
                    }
                }
            }
        }

        when (planState) {
            is PlanUiState.Error -> {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Text(
                            text = planState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(14.dp),
                        )
                    }
                }
            }
            is PlanUiState.Ready -> {
                val plan = planState.plan
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = NovaSurfaceElevated),
                        border = BorderStroke(1.dp, NovaVioletBright.copy(alpha = 0.4f)),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(plan.goal, style = MaterialTheme.typography.titleLarge, color = NovaVioletBright)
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
                        border = BorderStroke(1.dp, NovaOutline),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Step ${step.stepNumber}: ${step.title}",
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
                                    text = "Target: ${step.targetPath}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Text(
                                text = routeDecision.rationale,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    if (isStudioPlugin) "Execute via Studio Plugin" else "Dispatch via NOVA MCP"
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
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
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
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }

                Text(
                    text = if (diagnostics.tokenReady) {
                        "Firebase App Check debug attestation is verified and ready on launch."
                    } else {
                        "NOVA AI automatically creates and activates a persistent Device Debug Token on launch. Register the token below once in Firebase Console → App Check → Apps → NOVA AI → Manage debug tokens (or store one in GitHub Secret FIREBASE_APPCHECK_DEBUG_TOKEN so every downloaded APK works immediately)."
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
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                )
                            }
                            IconButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(diagnostics.deviceDebugToken))
                                    copiedToken = true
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
                Text("Refresh Status")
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
