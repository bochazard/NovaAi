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
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Architecture
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Tune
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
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
import com.example.ui.components.NovaDeckPanel
import com.example.ui.components.NovaErrorBanner
import com.example.ui.components.NovaRichMarkdownContent
import com.example.ui.components.NovaSegmentedBar
import com.example.ui.components.NovaStatusBadge
import com.example.ui.components.novaBlueprintGrid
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
    var subTab by remember { mutableIntStateOf(0) } // 0 = CONSOLE, 1 = BLUEPRINT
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
                        imageError = "Unable to decode that image. Select a standard PNG or JPEG."
                    }
            }
        }
    }

    pendingConfirmStep?.let { step ->
        DestructiveConfirmationDialog(
            title = "Confirm Studio Operation",
            description = "Step '${step.title}' (${step.actionType} on ${step.targetPath}) is marked high-impact. Dispatch to NOVA backend?",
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
            .background(NovaAbyss)
            .novaBlueprintGrid(),
    ) {
        // First-class top mode switcher — replaces hidden chatbot "Plan" chip
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(NovaObsidian.copy(alpha = 0.92f))
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            NovaSegmentedBar(
                tabs = listOf("01 CONSOLE", "02 BLUEPRINT"),
                selectedIndex = subTab,
                onSelect = { subTab = it },
                tagPrefix = "deck_mode_tab",
            )
        }
        HorizontalDivider(color = NovaOutlineSubtle)

        if (subTab == 0) {
            CommandConsoleBody(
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
                onOpenBlueprint = { subTab = 1 },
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
                        imageError = "Photo picker unavailable on this device."
                    }
                },
                onClearImage = { attachedBitmap = null },
                onQuickDirective = { promptText = it },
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
            BlueprintPlannerDeck(
                modifier = Modifier.weight(1f),
                goalText = planGoalText,
                targetHint = planTargetHint,
                planState = planState,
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
private fun CommandConsoleBody(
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
    onOpenBlueprint: () -> Unit,
    onOpenAppCheckRecovery: () -> Unit,
    onPromptChange: (String) -> Unit,
    onAttachImage: () -> Unit,
    onClearImage: () -> Unit,
    onQuickDirective: (String) -> Unit,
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
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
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
                            CircularProgressIndicator(color = NovaCyanAccent, strokeWidth = 2.dp)
                        }
                    }
                }
                is UiState.Error -> {
                    item { NovaErrorBanner(message = messagesState.message) }
                }
                is UiState.Success -> {
                    if (messages.isEmpty() && streamState is EngineStreamState.Idle) {
                        item {
                            NovaMissionLaunchpad(
                                activeProject = activeProject,
                                selectedMode = selectedMode,
                                onSelectMode = onSelectMode,
                                onQuickDirective = onQuickDirective,
                                onOpenBlueprint = onOpenBlueprint,
                            )
                        }
                    } else {
                        items(messages, key = { it.id }) { msg ->
                            NovaConsoleLogEntry(msg)
                        }
                    }
                }
            }

            when (streamState) {
                is EngineStreamState.Thinking -> {
                    item(key = "streaming_thinking") {
                        NovaTransmittingEntry(
                            text = "Evaluating architecture, routing constraints, and tools...",
                            isThinkingOnly = true,
                        )
                    }
                }
                is EngineStreamState.Streaming -> {
                    item(key = "streaming_live") {
                        NovaTransmittingEntry(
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
                            actionLabel = if (isAppCheckError) "Fix App Check Token" else null,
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

        NovaDockedCommandBar(
            promptText = promptText,
            selectedMode = selectedMode,
            attachedBitmap = attachedBitmap,
            streamState = streamState,
            onPromptChange = onPromptChange,
            onSelectMode = onSelectMode,
            onOpenBlueprint = onOpenBlueprint,
            onAttachImage = onAttachImage,
            onClearImage = onClearImage,
            onSend = onSend,
        )
    }
}

private data class DirectivePreset(
    val index: String,
    val tag: String,
    val title: String,
    val prompt: String,
    val accent: Color,
)

@Composable
private fun NovaMissionLaunchpad(
    activeProject: NovaProject?,
    selectedMode: ReasoningMode,
    onSelectMode: (ReasoningMode) -> Unit,
    onQuickDirective: (String) -> Unit,
    onOpenBlueprint: () -> Unit,
) {
    val directives = remember {
        listOf(
            DirectivePreset(
                index = "01",
                tag = "STUDIO",
                title = "Architect & build a luxury mansion in Studio",
                prompt = "Design a complete architectural prototype first, then build a beautiful luxury mansion with courtyard, warm lighting, interior rooms, and interactive doors in Roblox Studio.",
                accent = NovaVioletBright,
            ),
            DirectivePreset(
                index = "02",
                tag = "MCP",
                title = "Audit live MCP endpoints, queue & Studio bridge",
                prompt = "Analyze all live connected MCP plugin operations, Roblox Studio status, queued actions, and execution routing.",
                accent = NovaCyanAccent,
            ),
            DirectivePreset(
                index = "03",
                tag = "COMPUTE",
                title = "Derive RK4 orbital integrator & energy invariants",
                prompt = "Derive a 4th-order Runge-Kutta orbital integrator in Python and verify energy conservation invariants.",
                accent = NovaEmerald,
            ),
            DirectivePreset(
                index = "04",
                tag = "PLAN",
                title = "Open multi-stage Blueprint execution planner",
                prompt = "",
                accent = NovaAmber,
            ),
        )
    }

    val host = activeProject?.backendUrl
        ?.removePrefix("https://")
        ?.substringBefore("/")
        ?.ifBlank { "STANDBY" } ?: "LOCAL"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 760.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Live Telemetry Readout Bar
        Surface(
            color = NovaObsidian,
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, NovaOutline),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TelemetryDatum("ENGINE", selectedMode.modelDisplayName.uppercase(), NovaEmerald)
                TelemetryDatum("MODE", selectedMode.shortLabel.uppercase(), NovaVioletBright)
                TelemetryDatum("NODE", host.take(18).uppercase(), NovaCyanAccent)
                if (activeProject != null) {
                    TelemetryDatum("SPACE", activeProject.name.take(14).uppercase(), NovaTextPrimary)
                }
            }
        }

        // Direct 2×2 Engine Mode Matrix (no hidden dropdown!)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "// SELECT REASONING CORE",
                style = MaterialTheme.typography.labelSmall,
                color = NovaCyanAccent,
            )
            ReasoningMode.entries.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    pair.forEach { mode ->
                        val active = mode == selectedMode
                        Surface(
                            onClick = { onSelectMode(mode) },
                            color = if (active) NovaVioletDeep else NovaSurface,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(
                                1.dp,
                                if (active) NovaVioletPrimary else NovaOutlineSubtle,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("mode_chip_${mode.name.lowercase()}"),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .fillMaxHeight()
                                        .background(if (active) NovaCyanAccent else NovaOutlineSubtle),
                                )
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 10.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = mode.shortLabel.uppercase(),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (active) NovaTextPrimary else NovaTextSecondary,
                                            maxLines = 1,
                                        )
                                        if (active) {
                                            Box(
                                                modifier = Modifier
                                                    .size(6.dp)
                                                    .background(NovaEmerald, RoundedCornerShape(1.5.dp)),
                                            )
                                        }
                                    }
                                    Text(
                                        text = mode.priorityFocus,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (active) NovaCyanAccent else NovaTextSecondary,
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

        // Numbered Command Directive Queue (zero Claude rounded cards!)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "// QUICK DIRECTIVES",
                style = MaterialTheme.typography.labelSmall,
                color = NovaCyanAccent,
            )
            directives.forEachIndexed { idx, preset ->
                Surface(
                    onClick = {
                        if (preset.prompt.isBlank()) onOpenBlueprint()
                        else onQuickDirective(preset.prompt)
                    },
                    color = NovaSurface,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, NovaOutlineSubtle),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("starter_prompt_$idx"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .fillMaxHeight()
                                .background(preset.accent),
                        )
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = preset.index,
                                style = MaterialTheme.typography.labelMedium,
                                color = preset.accent,
                            )
                            Surface(
                                color = preset.accent.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(4.dp),
                                border = BorderStroke(1.dp, preset.accent.copy(alpha = 0.3f)),
                            ) {
                                Text(
                                    text = preset.tag,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = preset.accent,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                            Text(
                                text = preset.title,
                                style = MaterialTheme.typography.bodyMedium,
                                color = NovaTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = NovaTextSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TelemetryDatum(label: String, value: String, accent: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(5.dp)
                .background(accent, RoundedCornerShape(1.dp)),
        )
        Text(
            text = "$label:",
            style = MaterialTheme.typography.labelSmall,
            color = NovaTextSecondary,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            color = NovaTextPrimary,
            fontWeight = FontWeight.Bold,
        )
    }
}

/**
 * Structured Engineering Log Entry — NO chat bubbles!
 */
@Composable
private fun NovaConsoleLogEntry(message: NovaMessage) {
    val isUser = message.role == "USER"
    val clipboard = LocalClipboardManager.current
    var copied by remember(message.id) { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1800)
            copied = false
        }
    }

    val accent = if (isUser) NovaCyanAccent else NovaVioletPrimary
    val container = if (isUser) NovaObsidian else NovaSurface

    NovaDeckPanel(
        accentColor = accent,
        containerColor = container,
        borderColor = if (isUser) NovaCyanAccent.copy(alpha = 0.3f) else NovaOutline,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = if (isUser) "INPUT // OPERATOR" else "OUTPUT // NOVA",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isUser) NovaCyanAccent else NovaVioletBright,
                    fontWeight = FontWeight.Bold,
                )
                if (!isUser) {
                    Surface(
                        color = NovaVioletDeep,
                        shape = RoundedCornerShape(4.dp),
                    ) {
                        Text(
                            text = ReasoningMode.safeValueOf(message.mode).shortLabel.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = NovaVioletBright,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                        )
                    }
                }
            }

            if (!isUser) {
                Surface(
                    onClick = {
                        runCatching { clipboard.setText(AnnotatedString(message.content)) }
                            .onSuccess { copied = true }
                    },
                    color = if (copied) NovaEmerald.copy(alpha = 0.14f) else NovaSurfaceElevated,
                    shape = RoundedCornerShape(4.dp),
                    border = BorderStroke(
                        1.dp,
                        if (copied) NovaEmerald.copy(alpha = 0.5f) else NovaOutlineSubtle,
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("copy_reply_${message.id}"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                            contentDescription = if (copied) "Copied" else "Copy output",
                            tint = if (copied) NovaEmerald else NovaTextSecondary,
                            modifier = Modifier.size(12.dp),
                        )
                        Text(
                            text = if (copied) "COPIED" else "COPY",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (copied) NovaEmerald else NovaTextSecondary,
                        )
                    }
                }
            }
        }

        if (isUser) {
            Text(
                text = message.content,
                style = MaterialTheme.typography.bodyLarge,
                color = NovaTextPrimary,
            )
        } else {
            NovaRichMarkdownContent(content = message.content)
            if (message.codeSnippet.isNotBlank() && !message.content.contains("```")) {
                NovaCodeViewer(
                    title = "Artifact",
                    language = message.codeLanguage.ifBlank { "code" },
                    code = message.codeSnippet,
                )
            }
        }
    }
}

@Composable
private fun NovaTransmittingEntry(
    text: String,
    isThinkingOnly: Boolean,
) {
    val transition = rememberInfiniteTransition(label = "nova_scan")
    val barFraction by transition.animateFloat(
        initialValue = 0.15f,
        targetValue = 0.92f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "scan_fraction",
    )

    NovaDeckPanel(
        accentColor = NovaCyanAccent,
        containerColor = NovaSurface,
        borderColor = NovaCyanAccent.copy(alpha = 0.45f),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = if (isThinkingOnly) "STATUS // REASONING" else "STATUS // STREAMING",
                style = MaterialTheme.typography.labelSmall,
                color = NovaCyanAccent,
            )
            Text(
                text = "ACTIVE",
                style = MaterialTheme.typography.labelSmall,
                color = NovaEmerald,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(NovaOutlineSubtle),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(barFraction)
                    .height(2.dp)
                    .background(NovaCyanAccent),
            )
        }
        if (isThinkingOnly) {
            Text(text = text, style = MaterialTheme.typography.bodyMedium, color = NovaTextSecondary)
        } else {
            NovaRichMarkdownContent(content = text)
        }
    }
}

/**
 * Edge-to-edge Docked Command Input — replaces Claude's floating pill composer!
 */
@Composable
private fun NovaDockedCommandBar(
    promptText: String,
    selectedMode: ReasoningMode,
    attachedBitmap: Bitmap?,
    streamState: EngineStreamState,
    onPromptChange: (String) -> Unit,
    onSelectMode: (ReasoningMode) -> Unit,
    onOpenBlueprint: () -> Unit,
    onAttachImage: () -> Unit,
    onClearImage: () -> Unit,
    onSend: () -> Unit,
) {
    var showModeMenu by remember { mutableStateOf(false) }
    val busy = streamState is EngineStreamState.Thinking || streamState is EngineStreamState.Streaming
    val canSend = !busy && promptText.isNotBlank()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(NovaObsidian),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(if (canSend) NovaCyanAccent.copy(alpha = 0.7f) else NovaOutline),
        )

        if (attachedBitmap != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(NovaSurface)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Image(
                    bitmap = attachedBitmap.asImageBitmap(),
                    contentDescription = "Attached image",
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    contentScale = ContentScale.Crop,
                )
                Text(
                    text = "VISUAL CONTEXT ATTACHED",
                    style = MaterialTheme.typography.labelSmall,
                    color = NovaCyanAccent,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = onClearImage,
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Remove image", tint = NovaTextSecondary)
                }
            }
            HorizontalDivider(color = NovaOutlineSubtle)
        }

        // Utility toolbar strip above input
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Surface(
                onClick = onAttachImage,
                color = NovaSurface,
                shape = RoundedCornerShape(5.dp),
                border = BorderStroke(1.dp, NovaOutlineSubtle),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("attach_image_button"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = "Attach image", tint = NovaCyanAccent, modifier = Modifier.size(14.dp))
                    Text("IMG", style = MaterialTheme.typography.labelSmall, color = NovaTextPrimary)
                }
            }

            Box {
                Surface(
                    onClick = { showModeMenu = true },
                    color = NovaVioletDeep,
                    shape = RoundedCornerShape(5.dp),
                    border = BorderStroke(1.dp, NovaVioletPrimary.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("composer_mode_selector"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = "Switch mode", tint = NovaVioletBright, modifier = Modifier.size(14.dp))
                        Text(selectedMode.shortLabel.uppercase(), style = MaterialTheme.typography.labelSmall, color = NovaTextPrimary)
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
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selectedMode == mode) NovaCyanAccent else NovaTextPrimary,
                                    )
                                    Text(
                                        text = "${mode.modelDisplayName} · ${mode.priorityFocus}",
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
                onClick = onOpenBlueprint,
                color = NovaSurface,
                shape = RoundedCornerShape(5.dp),
                border = BorderStroke(1.dp, NovaOutlineSubtle),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("engine_planner_tab"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(Icons.Rounded.Architecture, contentDescription = "Open Blueprint Planner", tint = NovaEmerald, modifier = Modifier.size(14.dp))
                    Text("BLUEPRINT", style = MaterialTheme.typography.labelSmall, color = NovaTextPrimary)
                }
            }
        }

        // Terminal-style prompt line + square RUN button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 10.dp, bottom = 8.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = ">",
                style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace),
                color = if (canSend) NovaCyanAccent else NovaVioletBright,
                modifier = Modifier.padding(bottom = 14.dp),
            )
            TextField(
                value = promptText,
                onValueChange = onPromptChange,
                modifier = Modifier
                    .weight(1f)
                    .testTag("engine_prompt_input"),
                placeholder = {
                    Text(
                        text = "Issue directive to NOVA...",
                        style = MaterialTheme.typography.bodyLarge,
                        color = NovaTextSecondary,
                    )
                },
                maxLines = 4,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    disabledContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    disabledIndicatorColor = Color.Transparent,
                    focusedTextColor = NovaTextPrimary,
                    unfocusedTextColor = NovaTextPrimary,
                    cursorColor = NovaCyanAccent,
                ),
            )
            Surface(
                onClick = { if (canSend) onSend() },
                enabled = canSend || busy,
                color = if (canSend) NovaVioletPrimary else NovaSurfaceElevated,
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(
                    1.dp,
                    if (canSend) NovaCyanAccent.copy(alpha = 0.65f) else NovaOutlineSubtle,
                ),
                modifier = Modifier
                    .height(48.dp)
                    .width(74.dp)
                    .testTag("send_engine_prompt_button"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (busy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = NovaCyanAccent,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Text(
                            text = "RUN",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (canSend) NovaOnViolet else NovaTextSecondary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BlueprintPlannerDeck(
    modifier: Modifier,
    goalText: String,
    targetHint: String,
    planState: PlanUiState,
    onGoalChange: (String) -> Unit,
    onTargetChange: (String) -> Unit,
    onGenerate: () -> Unit,
    onDispatchStep: (AutonomousPlanStep) -> Unit,
) {
    val targets = listOf("ROBLOX_STUDIO", "NOVA_MCP", "CODEBASE")

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            NovaDeckPanel(accentColor = NovaCyanAccent, borderColor = NovaOutline) {
                Text(
                    text = "// EXECUTION BLUEPRINT SYNTHESIZER",
                    style = MaterialTheme.typography.labelSmall,
                    color = NovaCyanAccent,
                )
                Text(
                    text = "Compile objectives into sequenced Studio operations, MCP calls, and verification gates.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NovaTextSecondary,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    targets.forEach { target ->
                        FilterChip(
                            selected = targetHint == target,
                            onClick = { onTargetChange(target) },
                            label = { Text(target.replace("_", " "), style = MaterialTheme.typography.labelSmall) },
                            shape = RoundedCornerShape(5.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = NovaVioletDeep,
                                selectedLabelColor = NovaCyanAccent,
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
                    label = { Text("Objective") },
                    placeholder = { Text("e.g., Island with guardian, perimeter walls, egg spawns & shop.") },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(6.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = NovaCyanAccent,
                        unfocusedBorderColor = NovaOutline,
                        focusedContainerColor = NovaObsidian,
                        unfocusedContainerColor = NovaObsidian,
                    ),
                )

                Button(
                    onClick = onGenerate,
                    enabled = planState !is PlanUiState.Loading && goalText.isNotBlank(),
                    shape = RoundedCornerShape(6.dp),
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
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = NovaOnViolet, strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("COMPILING BLUEPRINT...", style = MaterialTheme.typography.labelLarge)
                    } else {
                        Icon(Icons.Rounded.RocketLaunch, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("COMPILE BLUEPRINT", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        when (planState) {
            is PlanUiState.Error -> item { NovaErrorBanner(message = planState.message) }
            is PlanUiState.Ready -> {
                val plan = planState.plan
                item {
                    NovaDeckPanel(
                        accentColor = NovaEmerald,
                        containerColor = NovaSurfaceElevated,
                        borderColor = NovaEmerald.copy(alpha = 0.45f),
                    ) {
                        Text("// ACTIVE PLAN", style = MaterialTheme.typography.labelSmall, color = NovaEmerald)
                        Text(plan.goal, style = MaterialTheme.typography.titleMedium, color = NovaTextPrimary)
                        if (plan.reasoningSummary.isNotBlank()) {
                            Text(plan.reasoningSummary, style = MaterialTheme.typography.bodySmall, color = NovaTextSecondary)
                        }
                        if (plan.architectureNotes.isNotBlank()) {
                            Text(
                                text = "ARCH: ${plan.architectureNotes}",
                                style = MaterialTheme.typography.labelSmall,
                                color = NovaCyanAccent,
                            )
                        }
                    }
                }

                items(plan.steps, key = { it.stepNumber }) { step ->
                    val routeDecision = remember(step) { NovaExecutionRouter.routeStep(step) }
                    val isStudioPlugin = routeDecision.channel == ExecutionChannel.STUDIO_PLUGIN
                    NovaDeckPanel(
                        accentColor = if (step.requiresConfirmation) NovaRoseError else if (isStudioPlugin) NovaVioletPrimary else NovaCyanAccent,
                        borderColor = NovaOutline,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "STEP ${step.stepNumber.toString().padStart(2, '0')} // ${step.title.uppercase()}",
                                style = MaterialTheme.typography.labelLarge,
                                color = NovaTextPrimary,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            NovaStatusBadge(
                                label = if (isStudioPlugin) "STUDIO" else "MCP",
                                dotColor = if (isStudioPlugin) NovaVioletBright else NovaEmerald,
                            )
                        }
                        Text(
                            text = "${step.actionType} → ${step.targetPath}",
                            style = MaterialTheme.typography.labelSmall,
                            color = NovaCyanAccent,
                        )
                        Text(
                            text = routeDecision.rationale,
                            style = MaterialTheme.typography.bodySmall,
                            color = NovaTextSecondary,
                        )
                        if (step.payloadPreview.isNotBlank()) {
                            NovaCodeViewer(
                                title = "Payload",
                                language = if (step.actionType.contains("script")) "luau" else "json",
                                code = step.payloadPreview,
                                copyTag = "copy_step_${step.stepNumber}",
                            )
                        }
                        Text(
                            text = "CHECK: ${step.verificationCheck}",
                            style = MaterialTheme.typography.labelSmall,
                            color = NovaEmerald,
                        )
                        OutlinedButton(
                            onClick = { onDispatchStep(step) },
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(1.dp, NovaCyanAccent.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("dispatch_step_${step.stepNumber}"),
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = NovaCyanAccent, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isStudioPlugin) "EXECUTE ON STUDIO" else "DISPATCH VIA MCP",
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
        containerColor = NovaSurface,
        shape = RoundedCornerShape(12.dp),
        titleContentColor = NovaTextPrimary,
        textContentColor = NovaTextSecondary,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.Security, contentDescription = null, tint = NovaCyanAccent)
                Text("APP CHECK TELEMETRY", style = MaterialTheme.typography.titleMedium)
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                NovaStatusBadge(
                    label = "${diagnostics.mode} · ${if (diagnostics.tokenReady) "VERIFIED" else "PENDING"}",
                    dotColor = if (diagnostics.tokenReady) NovaEmerald else NovaAmber,
                )

                if (diagnostics.detail.isNotBlank()) {
                    Surface(
                        color = NovaObsidian,
                        shape = RoundedCornerShape(6.dp),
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

                if (diagnostics.deviceDebugToken.isNotBlank()) {
                    Surface(
                        color = NovaObsidian,
                        shape = RoundedCornerShape(6.dp),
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
                                Text("DEVICE DEBUG TOKEN", style = MaterialTheme.typography.labelSmall, color = NovaCyanAccent)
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
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("generate_device_debug_token_button"),
                ) {
                    Text(
                        if (diagnostics.deviceDebugToken.isBlank()) "ENABLE DEVICE DEBUG TOKEN" else "RE-VERIFY DEBUG TOKEN",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }

                OutlinedTextField(
                    value = tokenInput,
                    onValueChange = { tokenInput = it },
                    label = { Text("Custom Debug Token") },
                    placeholder = { Text("xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx") },
                    singleLine = true,
                    shape = RoundedCornerShape(6.dp),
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
                    shape = RoundedCornerShape(6.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = NovaVioletPrimary, contentColor = NovaOnViolet),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("apply_custom_debug_token_button"),
                ) {
                    Text("APPLY & VERIFY", style = MaterialTheme.typography.labelLarge)
                }

                OutlinedButton(
                    onClick = onSwitchToRecaptcha,
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("switch_recaptcha_mode_button"),
                ) {
                    Text("TEST RECAPTCHA ENTERPRISE", style = MaterialTheme.typography.labelSmall)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onRefresh, modifier = Modifier.minimumInteractiveComponentSize()) {
                Text("REFRESH", style = MaterialTheme.typography.labelLarge, color = NovaCyanAccent)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.minimumInteractiveComponentSize()) {
                Text("CLOSE", style = MaterialTheme.typography.labelLarge, color = NovaTextSecondary)
            }
        },
    )
}
