package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.NovaAbyss
import com.example.ui.theme.NovaCyanAccent
import com.example.ui.theme.NovaEmerald
import com.example.ui.theme.NovaObsidian
import com.example.ui.theme.NovaOnViolet
import com.example.ui.theme.NovaOutline
import com.example.ui.theme.NovaOutlineSubtle
import com.example.ui.theme.NovaRoseContainer
import com.example.ui.theme.NovaRoseError
import com.example.ui.theme.NovaSurface
import com.example.ui.theme.NovaSurfaceElevated
import com.example.ui.theme.NovaTextPrimary
import com.example.ui.theme.NovaTextSecondary
import com.example.ui.theme.NovaVioletBright
import com.example.ui.theme.NovaVioletDeep
import com.example.ui.theme.NovaVioletPrimary
import kotlinx.coroutines.delay

fun novaGeminiAuroraBrush(): Brush = Brush.linearGradient(
    colors = listOf(
        NovaTextPrimary,
        NovaVioletBright,
        NovaCyanAccent,
    )
)

fun novaSignalGradient(): Brush = Brush.horizontalGradient(
    colors = listOf(
        NovaVioletPrimary,
        NovaCyanAccent,
    )
)

/**
 * Subtle architectural blueprint dot-matrix background — gives the entire NOVA Deck
 * an unmistakable engineering console feel rather than a flat chatbot surface.
 */
fun Modifier.novaBlueprintGrid(
    dotColor: Color = NovaOutline.copy(alpha = 0.42f),
    stepDp: Dp = 26.dp,
): Modifier = drawBehind {
    val stepPx = stepDp.toPx().coerceAtLeast(16f)
    val radius = 1.1.dp.toPx()
    var y = stepPx * 0.5f
    while (y < size.height) {
        var x = stepPx * 0.5f
        while (x < size.width) {
            drawCircle(color = dotColor, radius = radius, center = Offset(x, y))
            x += stepPx
        }
        y += stepPx
    }
}

/**
 * Beveled square brand emblem — sharp orbital mark instead of circular AI sparkles.
 */
@Composable
fun NovaBrandMark(
    modifier: Modifier = Modifier,
    sizeDp: Int = 30,
) {
    Box(
        modifier = modifier
            .size(sizeDp.dp)
            .clip(RoundedCornerShape((sizeDp * 0.24f).dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(NovaVioletPrimary, NovaCyanAccent.copy(alpha = 0.8f))
                )
            )
            .padding(1.25.dp)
            .clip(RoundedCornerShape(((sizeDp * 0.24f) - 1f).coerceAtLeast(3f).dp))
            .background(NovaObsidian),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(id = R.drawable.nova_ai_logo),
            contentDescription = "NOVA AI mark",
            contentScale = ContentScale.Fit,
            modifier = Modifier.size((sizeDp * 0.72f).dp),
        )
    }
}

@Composable
fun NovaSparkleEmblem(
    modifier: Modifier = Modifier,
    sizeDp: Int = 28,
) = NovaBrandMark(modifier = modifier, sizeDp = sizeDp)

/**
 * Precision technical panel with optional left-edge vertical signal bar.
 */
@Composable
fun NovaDeckPanel(
    modifier: Modifier = Modifier,
    accentColor: Color? = null,
    containerColor: Color = NovaSurface,
    borderColor: Color = NovaOutlineSubtle,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(10.dp)
    val baseModifier = if (onClick != null) {
        modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(onClick = onClick)
    } else {
        modifier.fillMaxWidth()
    }
    Surface(
        modifier = baseModifier,
        color = containerColor,
        shape = shape,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
        ) {
            if (accentColor != null) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .fillMaxHeight()
                        .background(accentColor),
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                content = content,
            )
        }
    }
}

/**
 * Sharp full-width segmented tab rail with bottom electric signal bar.
 */
@Composable
fun NovaSegmentedBar(
    tabs: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    tagPrefix: String = "seg_tab",
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = NovaObsidian,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, NovaOutlineSubtle),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            tabs.forEachIndexed { index, label ->
                val active = index == selectedIndex
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (active) NovaSurfaceElevated else Color.Transparent)
                        .clickable { onSelect(index) }
                        .testTag("${tagPrefix}_$index"),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            color = if (active) NovaTextPrimary else NovaTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .height(2.dp)
                                .fillMaxWidth(if (active) 0.55f else 0f)
                                .background(if (active) NovaCyanAccent else Color.Transparent),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Compact monospace LED telemetry badge.
 */
@Composable
fun NovaStatusBadge(
    label: String,
    dotColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = dotColor.copy(alpha = 0.1f),
        shape = RoundedCornerShape(5.dp),
        border = BorderStroke(1.dp, dotColor.copy(alpha = 0.36f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(dotColor, RoundedCornerShape(1.5.dp)),
            )
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = NovaTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun NovaSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    eyebrow: String? = null,
    subtitle: String? = null,
    icon: ImageVector? = null,
    accent: Color = NovaCyanAccent,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (icon != null) {
                Surface(
                    color = accent.copy(alpha = 0.1f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.32f)),
                    modifier = Modifier.size(34.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                if (!eyebrow.isNullOrBlank()) {
                    Text(
                        text = "// ${eyebrow.uppercase()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = NovaTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = NovaTextSecondary,
                    )
                }
            }
        }
        trailing?.invoke()
    }
}

@Composable
fun NovaErrorBanner(
    message: String,
    modifier: Modifier = Modifier,
    onDismiss: (() -> Unit)? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = NovaRoseContainer.copy(alpha = 0.92f),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, NovaRoseError.copy(alpha = 0.55f)),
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
                    .background(NovaRoseError),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = "Fault",
                        tint = NovaRoseError,
                        modifier = Modifier
                            .padding(top = 1.dp)
                            .size(18.dp),
                    )
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = NovaTextPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    if (onDismiss != null) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Dismiss error",
                                tint = NovaTextSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
                if (!actionLabel.isNullOrBlank() && onAction != null) {
                    TextButton(
                        onClick = onAction,
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Text(
                            text = actionLabel.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = NovaRoseError,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun NovaEmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    accent: Color = NovaCyanAccent,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = NovaSurface.copy(alpha = 0.8f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, NovaOutlineSubtle),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                color = accent.copy(alpha = 0.1f),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.3f)),
                modifier = Modifier.size(44.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.labelLarge,
                color = NovaTextPrimary,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = NovaTextSecondary,
            )
        }
    }
}

@Composable
fun NovaCodeViewer(
    title: String,
    language: String,
    code: String,
    modifier: Modifier = Modifier,
    copyTag: String = "copy_code_button",
) {
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    val lineCount = remember(code) { if (code.isEmpty()) 0 else code.count { it == '\n' } + 1 }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1800)
            copied = false
        }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = NovaObsidian,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, NovaOutline),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(NovaAbyss)
                    .padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .background(NovaCyanAccent, RoundedCornerShape(1.5.dp)),
                    )
                    Text(
                        text = title.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = NovaTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (language.isNotBlank()) {
                        Surface(
                            color = NovaVioletDeep,
                            shape = RoundedCornerShape(4.dp),
                        ) {
                            Text(
                                text = language.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = NovaVioletBright,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                            )
                        }
                    }
                    if (lineCount > 1) {
                        Text(
                            text = "${lineCount}L",
                            style = MaterialTheme.typography.labelSmall,
                            color = NovaTextSecondary,
                        )
                    }
                }
                IconButton(
                    onClick = {
                        runCatching { clipboard.setText(AnnotatedString(code)) }
                            .onSuccess { copied = true }
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag(copyTag),
                ) {
                    Icon(
                        imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                        contentDescription = if (copied) "Copied code" else "Copy code",
                        tint = if (copied) NovaEmerald else NovaTextSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            HorizontalDivider(color = NovaOutlineSubtle)

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Text(
                    text = code,
                    style = MaterialTheme.typography.labelMedium,
                    color = NovaTextPrimary,
                )
            }
        }
    }
}

@Composable
fun DestructiveConfirmationDialog(
    title: String,
    description: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NovaSurfaceElevated,
        shape = RoundedCornerShape(12.dp),
        icon = {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = "Confirmation required",
                tint = NovaRoseError,
            )
        },
        title = {
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = NovaTextSecondary,
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                shape = RoundedCornerShape(6.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = NovaRoseError,
                    contentColor = NovaObsidian,
                ),
                modifier = Modifier.testTag("confirm_destructive_action"),
            ) {
                Text(confirmLabel.uppercase(), style = MaterialTheme.typography.labelLarge)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("cancel_destructive_action"),
            ) {
                Text("CANCEL", style = MaterialTheme.typography.labelLarge, color = NovaTextSecondary)
            }
        },
    )
}

private sealed interface MarkdownSegment {
    data class TextBlock(val markdown: String) : MarkdownSegment
    data class CodeBlock(val language: String, val code: String) : MarkdownSegment
}

private val NUMBERED_LIST_REGEX = Regex("""^(\d{1,3})\.\s+(.*)$""")

@Composable
fun NovaRichMarkdownContent(
    content: String,
    modifier: Modifier = Modifier,
) {
    val segments = remember(content) {
        runCatching { parseMarkdownSegments(content) }
            .getOrElse { listOf(MarkdownSegment.TextBlock(content)) }
    }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        segments.forEachIndexed { idx, segment ->
            when (segment) {
                is MarkdownSegment.CodeBlock -> {
                    NovaCodeViewer(
                        title = segment.language.ifBlank { "code" }.uppercase(),
                        language = segment.language.ifBlank { "code" },
                        code = segment.code,
                        copyTag = "copy_code_block_$idx",
                    )
                }
                is MarkdownSegment.TextBlock -> {
                    val lines = segment.markdown.lines()
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        lines.forEach { rawLine ->
                            val line = rawLine.trimEnd()
                            val trimmed = line.trimStart()
                            val numberedMatch = NUMBERED_LIST_REGEX.matchEntire(trimmed)
                            when {
                                line.isBlank() -> Unit
                                trimmed == "---" || trimmed == "***" -> {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(vertical = 4.dp),
                                        color = NovaOutline,
                                    )
                                }
                                line.startsWith("### ") -> {
                                    Text(
                                        text = buildInlineStyledText(line.removePrefix("### ").trim()),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = NovaCyanAccent,
                                    )
                                }
                                line.startsWith("## ") -> {
                                    Text(
                                        text = buildInlineStyledText(line.removePrefix("## ").trim()),
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = NovaTextPrimary,
                                    )
                                }
                                line.startsWith("# ") -> {
                                    Text(
                                        text = buildInlineStyledText(line.removePrefix("# ").trim()),
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = NovaTextPrimary,
                                    )
                                }
                                trimmed.startsWith("> ") -> {
                                    Surface(
                                        color = NovaObsidian,
                                        shape = RoundedCornerShape(6.dp),
                                        border = BorderStroke(1.dp, NovaOutlineSubtle),
                                        modifier = Modifier.fillMaxWidth(),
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
                                                    .background(NovaCyanAccent),
                                            )
                                            Text(
                                                text = buildInlineStyledText(trimmed.removePrefix("> ").trim()),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = NovaTextSecondary,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                            )
                                        }
                                    }
                                }
                                numberedMatch != null -> {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.Top,
                                    ) {
                                        Surface(
                                            color = NovaVioletDeep,
                                            shape = RoundedCornerShape(4.dp),
                                            border = BorderStroke(1.dp, NovaVioletPrimary.copy(alpha = 0.5f)),
                                        ) {
                                            Text(
                                                text = numberedMatch.groupValues[1].padStart(2, '0'),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = NovaVioletBright,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                            )
                                        }
                                        Text(
                                            text = buildInlineStyledText(numberedMatch.groupValues[2].trim()),
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = NovaTextPrimary,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                                trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("• ") -> {
                                    val body = trimmed.drop(2).trim()
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.Top,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .padding(top = 8.dp)
                                                .size(5.dp)
                                                .background(NovaCyanAccent, RoundedCornerShape(1.dp)),
                                        )
                                        Text(
                                            text = buildInlineStyledText(body),
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = NovaTextPrimary,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                                else -> {
                                    Text(
                                        text = buildInlineStyledText(line),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = NovaTextPrimary,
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

private fun parseMarkdownSegments(input: String): List<MarkdownSegment> {
    if (input.isEmpty()) return emptyList()
    val result = mutableListOf<MarkdownSegment>()
    var cursor = 0
    while (cursor < input.length) {
        val fenceStart = input.indexOf("```", cursor)
        if (fenceStart == -1) {
            val remaining = input.substring(cursor).trim()
            if (remaining.isNotEmpty()) {
                result += MarkdownSegment.TextBlock(remaining)
            }
            break
        }
        val before = input.substring(cursor, fenceStart).trim()
        if (before.isNotEmpty()) {
            result += MarkdownSegment.TextBlock(before)
        }
        val langLineEnd = input.indexOf('\n', fenceStart + 3)
        if (langLineEnd == -1) {
            val trailing = input.substring(fenceStart + 3).trim()
            if (trailing.isNotEmpty()) result += MarkdownSegment.TextBlock(trailing)
            break
        }
        val lang = input.substring(fenceStart + 3, langLineEnd).trim().take(24)
        val fenceEnd = input.indexOf("```", langLineEnd + 1)
        if (fenceEnd == -1) {
            val code = input.substring(langLineEnd + 1).trim()
            if (code.isNotEmpty()) {
                result += MarkdownSegment.CodeBlock(lang, code)
            }
            break
        }
        val code = input.substring(langLineEnd + 1, fenceEnd).trim()
        if (code.isNotEmpty()) {
            result += MarkdownSegment.CodeBlock(lang, code)
        }
        cursor = fenceEnd + 3
    }
    return if (result.isEmpty()) listOf(MarkdownSegment.TextBlock(input)) else result
}

private fun buildInlineStyledText(text: String): AnnotatedString {
    val builder = AnnotatedString.Builder()
    var i = 0
    while (i < text.length) {
        when {
            text.startsWith("**", i) -> {
                val close = text.indexOf("**", i + 2)
                if (close != -1 && close > i + 2) {
                    val inner = text.substring(i + 2, close)
                    builder.pushStyle(SpanStyle(fontWeight = FontWeight.Bold, color = NovaOnViolet))
                    builder.append(inner)
                    builder.pop()
                    i = close + 2
                } else {
                    builder.append(text[i])
                    i++
                }
            }
            text[i] == '`' -> {
                val close = text.indexOf('`', i + 1)
                if (close != -1 && close > i + 1) {
                    val inner = text.substring(i + 1, close)
                    builder.pushStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            background = NovaSurfaceElevated,
                            color = NovaCyanAccent,
                        )
                    )
                    builder.append(" $inner ")
                    builder.pop()
                    i = close + 1
                } else {
                    builder.append(text[i])
                    i++
                }
            }
            else -> {
                builder.append(text[i])
                i++
            }
        }
    }
    return builder.toAnnotatedString()
}
