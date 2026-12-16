package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Architecture
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AutonomousPlanStep
import com.example.data.model.NovaMessage
import com.example.data.model.NovaProject
import com.example.data.model.ReasoningMode
import com.example.ui.EngineStreamState
import com.example.ui.PlanUiState
import com.example.ui.UiState
import com.example.ui.components.DestructiveConfirmationDialog
import com.example.ui.components.NovaCodeViewer
import com.example.ui.components.NovaStatusBadge
import com.example.ui.theme.NovaAbyss
import com.example.ui.theme.NovaCyanAccent
import com.example.ui.theme.NovaEmerald
import com.example.ui.theme.NovaObsidian
import com.example.ui.theme.NovaOutline
import com.example.ui.theme.NovaRoseError
import com.example.ui.theme.NovaSurface
import com.example.ui.theme.NovaSurfaceElevated
import com.example.ui.theme.NovaVioletBright
import com.example.ui.theme.NovaVioletDeep

@Composable
fun NovaEngineScreen(
    activeProject: NovaProject?,
    selectedMode: ReasoningMode,
    messagesState: UiState<List<NovaMessage>>,
    streamState: EngineStreamState,
    planState: PlanUiState,
    onSelectMode: (ReasoningMode) -> Unit,
    onSendPrompt: (String, Bitmap?) -> Unit,
    onGeneratePlan: (String, String) -> Unit,
    onDispatchPlanStep: (AutonomousPlanStep) -> Unit,
) {
    val context = LocalContext.current
    var subTab by remember { mutableIntStateOf(0) } // 0 = Reasoning Chat, 1 = Autonomous Planner
    var promptText by remember { mutableStateOf("") }
    var attachedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var planGoalText by remember { mutableStateOf("") }
    var planTargetHint by remember { mutableStateOf("ROBLOX_STUDIO") }
    var pendingConfirmStep by remember { mutableStateOf<AutonomousPlanStep?>(null) }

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

    if (pendingConfirmStep != null) {
        val step = pendingConfirmStep!!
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(NovaObsidian, NovaAbyss))),
    ) {
        // Header + Mode Strip
        Surface(
            color = NovaAbyss,
            border = BorderStroke(1.dp, NovaOutline.copy(alpha = 0.5f)),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "NOVA Engine",
                            style = MaterialTheme.typography.headlineSmall,
                        )
                        Text(
                            text = activeProject?.name ?: "Initializing workspace...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    NovaStatusBadge(
                        label = "nova-engine • online",
                        dotColor = NovaEmerald,
                    )
                }

                // Sub-mode switcher: Reasoning vs Autonomous Planner
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = subTab == 0,
                        onClick = { subTab = 0 },
                        label = { Text("Reasoning & Code") },
                        leadingIcon = {
                            Icon(Icons.Rounded.Psychology, contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("engine_chat_tab"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = NovaVioletDeep,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                    )
                    FilterChip(
                        selected = subTab == 1,
                        onClick = { subTab = 1 },
                        label = { Text("Autonomous Plan") },
                        leadingIcon = {
                            Icon(Icons.Rounded.Architecture, contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("engine_planner_tab"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = NovaVioletDeep,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                    )
                }

                if (subTab == 0) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ReasoningMode.entries.forEach { mode ->
                            FilterChip(
                                selected = selectedMode == mode,
                                onClick = { onSelectMode(mode) },
                                label = { Text(mode.label) },
                                modifier = Modifier.testTag("mode_chip_${mode.name.lowercase()}"),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = NovaSurfaceElevated,
                                    selectedLabelColor = NovaVioletBright,
                                ),
                            )
                        }
                    }
                }
            }
        }

        if (subTab == 0) {
            ReasoningChatBody(
                modifier = Modifier.weight(1f),
                messagesState = messagesState,
                streamState = streamState,
                promptText = promptText,
                attachedBitmap = attachedBitmap,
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
    messagesState: UiState<List<NovaMessage>>,
    streamState: EngineStreamState,
    promptText: String,
    attachedBitmap: Bitmap?,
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
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (messagesState) {
                is UiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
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
                            EmptyEngineStarterCard(onQuickPrompt = onQuickPrompt)
                        }
                    } else {
                        items(messages, key = { it.id }) { msg ->
                            MessageBubble(msg)
                        }
                    }
                }
            }

            when (streamState) {
                is EngineStreamState.Thinking -> {
                    item(key = "streaming_thinking") {
                        StreamingIndicatorCard(text = "NOVA Engine is synthesizing architecture & reasoning...")
                    }
                }
                is EngineStreamState.Streaming -> {
                    item(key = "streaming_live") {
                        StreamingIndicatorCard(text = streamState.partialText)
                    }
                }
                is EngineStreamState.Error -> {
                    item(key = "streaming_error") {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = MaterialTheme.shapes.medium,
                            border = BorderStroke(1.dp, NovaRoseError.copy(alpha = 0.5f)),
                        ) {
                            Text(
                                text = streamState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(14.dp),
                            )
                        }
                    }
                }
                EngineStreamState.Idle -> Unit
            }
        }

        // Composer Bar
        Surface(
            color = NovaSurface,
            border = BorderStroke(1.dp, NovaOutline),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (attachedBitmap != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Image(
                            bitmap = attachedBitmap.asImageBitmap(),
                            contentDescription = "Attached visual context",
                            modifier = Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(10.dp)),
                            contentScale = ContentScale.Crop,
                        )
                        Text(
                            text = "Image attached for multimodal inspection",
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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    IconButton(
                        onClick = onAttachImage,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("attach_image_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AddPhotoAlternate,
                            contentDescription = "Attach screenshot or diagram",
                            tint = NovaCyanAccent,
                        )
                    }

                    OutlinedTextField(
                        value = promptText,
                        onValueChange = onPromptChange,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("engine_prompt_input"),
                        placeholder = {
                            Text("Ask NOVA Engine to architect, solve, or write code...")
                        },
                        maxLines = 4,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = NovaVioletBright,
                            unfocusedBorderColor = NovaOutline,
                            focusedContainerColor = NovaObsidian,
                            unfocusedContainerColor = NovaObsidian,
                        ),
                        shape = MaterialTheme.shapes.medium,
                    )

                    val busy = streamState is EngineStreamState.Thinking || streamState is EngineStreamState.Streaming
                    Button(
                        onClick = onSend,
                        enabled = !busy && promptText.isNotBlank(),
                        modifier = Modifier
                            .height(52.dp)
                            .testTag("send_engine_prompt_button"),
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        if (busy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send to NOVA Engine")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyEngineStarterCard(onQuickPrompt: (String) -> Unit) {
    val starters = listOf(
        "Create a complete Roblox island with a guardian NPC, perimeter walls, an egg spawn system, and a shop UI in Luau.",
        "Derive a 4th-order Runge-Kutta orbital integrator in Python and verify energy conservation invariants.",
        "Design a production-ready TypeScript MCP server with Zod schema validation and audit logging.",
    )
    Card(
        colors = CardDefaults.cardColors(containerColor = NovaSurface),
        border = BorderStroke(1.dp, NovaOutline),
        shape = MaterialTheme.shapes.large,
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = NovaVioletBright)
                Spacer(Modifier.width(8.dp))
                Text("NOVA Engine Ready", style = MaterialTheme.typography.titleLarge)
            }
            Text(
                text = "Select a reasoning mode above or launch an architectural, mathematical, or Roblox Studio engineering prompt:",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            starters.forEachIndexed { idx, prompt ->
                AssistChip(
                    onClick = { onQuickPrompt(prompt) },
                    label = { Text(prompt, maxLines = 2) },
                    colors = AssistChipDefaults.assistChipColors(containerColor = NovaSurfaceElevated),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("starter_prompt_$idx"),
                )
            }
        }
    }
}

@Composable
private fun MessageBubble(message: NovaMessage) {
    val isUser = message.role == "USER"
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 620.dp),
            color = if (isUser) NovaVioletDeep.copy(alpha = 0.72f) else NovaSurface,
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, if (isUser) NovaVioletBright.copy(alpha = 0.45f) else NovaOutline),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = if (isUser) "YOU" else "NOVA ENGINE",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isUser) NovaCyanAccent else NovaVioletBright,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "• ${ReasoningMode.safeValueOf(message.mode).label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )

                if (message.codeSnippet.isNotBlank()) {
                    NovaCodeViewer(
                        title = "Generated Artifact",
                        language = message.codeLanguage.ifBlank { "code" },
                        code = message.codeSnippet,
                    )
                }
            }
        }
    }
}

@Composable
private fun StreamingIndicatorCard(text: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = NovaSurfaceElevated,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, NovaVioletBright.copy(alpha = 0.5f)),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    color = NovaVioletBright,
                    strokeWidth = 2.dp,
                )
                Text(
                    text = "NOVA ENGINE • STREAMING",
                    style = MaterialTheme.typography.labelSmall,
                    color = NovaVioletBright,
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun AutonomousPlannerBody(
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
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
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
                        text = "Autonomous Multi-Step Planner",
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        text = "Describe a complete system or Roblox Studio build. NOVA Engine decomposes dimensions, hierarchy, scripts, and verification steps into executable operations.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                            Text(
                                text = "Target: ${step.targetPath} (${step.targetPlatform})",
                                style = MaterialTheme.typography.labelMedium,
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
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Dispatch to NOVA Backend")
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
