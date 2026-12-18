package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Brush
import com.example.R
import com.example.ui.theme.NovaLavenderGlow
import com.example.ui.theme.NovaObsidian
import com.example.ui.theme.NovaOutline
import com.example.ui.theme.NovaRoseError
import com.example.ui.theme.NovaSurfaceElevated
import com.example.ui.theme.NovaVioletBright
import com.example.ui.theme.NovaVioletPrimary
import kotlinx.coroutines.delay

fun novaGeminiAuroraBrush(): Brush = Brush.linearGradient(
    colors = listOf(
        NovaVioletPrimary,
        NovaVioletBright,
        NovaLavenderGlow,
    )
)

@Composable
fun NovaSparkleEmblem(
    modifier: Modifier = Modifier,
    sizeDp: Int = 28,
) {
    Surface(
        modifier = modifier.size(sizeDp.dp),
        shape = CircleShape,
        color = NovaObsidian,
        border = BorderStroke(1.dp, NovaVioletBright.copy(alpha = 0.45f)),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding((sizeDp * 0.12f).dp),
        ) {
            Image(
                painter = painterResource(id = R.drawable.nova_ai_logo),
                contentDescription = "NOVA AI logo",
                contentScale = ContentScale.Fit,
                modifier = Modifier.size((sizeDp * 0.76f).dp),
            )
        }
    }
}

@Composable
fun NovaStatusBadge(
    label: String,
    dotColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = NovaSurfaceElevated,
        shape = RoundedCornerShape(99.dp),
        border = BorderStroke(1.dp, dotColor.copy(alpha = 0.45f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Surface(
                modifier = Modifier.size(8.dp),
                shape = CircleShape,
                color = dotColor,
                content = {},
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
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

    LaunchedEffect(copied) {
        if (copied) {
            delay(1800)
            copied = false
        }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = NovaObsidian,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, NovaOutline),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge,
                        color = NovaVioletBright,
                    )
                    if (language.isNotBlank()) {
                        Surface(
                            color = NovaSurfaceElevated,
                            shape = RoundedCornerShape(6.dp),
                        ) {
                            Text(
                                text = language.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                IconButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(code))
                        copied = true
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag(copyTag),
                ) {
                    Icon(
                        imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                        contentDescription = if (copied) "Copied code" else "Copy code",
                        tint = if (copied) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(start = 14.dp, end = 14.dp, bottom = 14.dp)
            ) {
                Text(
                    text = code,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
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
        icon = {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = "Confirmation required",
                tint = NovaRoseError,
            )
        },
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = NovaRoseError,
                    contentColor = NovaObsidian,
                ),
                modifier = Modifier.testTag("confirm_destructive_action"),
            ) {
                Text(confirmLabel, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("cancel_destructive_action"),
            ) {
                Text("Cancel")
            }
        },
    )
}

private sealed interface MarkdownSegment {
    data class TextBlock(val markdown: String) : MarkdownSegment
    data class CodeBlock(val language: String, val code: String) : MarkdownSegment
}

@Composable
fun NovaRichMarkdownContent(
    content: String,
    modifier: Modifier = Modifier,
) {
    val segments = remember(content) { parseMarkdownSegments(content) }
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
                            when {
                                line.isBlank() -> Unit
                                line.startsWith("### ") -> {
                                    Text(
                                        text = buildInlineStyledText(line.removePrefix("### ").trim()),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = NovaVioletBright,
                                    )
                                }
                                line.startsWith("## ") -> {
                                    Text(
                                        text = buildInlineStyledText(line.removePrefix("## ").trim()),
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                                line.startsWith("# ") -> {
                                    Text(
                                        text = buildInlineStyledText(line.removePrefix("# ").trim()),
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                                line.trimStart().startsWith("- ") || line.trimStart().startsWith("• ") -> {
                                    val body = line.trimStart().drop(2).trim()
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.Top,
                                    ) {
                                        Text(
                                            text = "•",
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = NovaVioletBright,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        Text(
                                            text = buildInlineStyledText(body),
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                                else -> {
                                    Text(
                                        text = buildInlineStyledText(line),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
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
            val trailing = input.substring(fenceStart).trim()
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
    val builder = androidx.compose.ui.text.AnnotatedString.Builder()
    var i = 0
    while (i < text.length) {
        when {
            text.startsWith("**", i) -> {
                val close = text.indexOf("**", i + 2)
                if (close != -1) {
                    val inner = text.substring(i + 2, close)
                    builder.pushStyle(
                        androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.Bold)
                    )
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
                if (close != -1) {
                    val inner = text.substring(i + 1, close)
                    builder.pushStyle(
                        androidx.compose.ui.text.SpanStyle(
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                            background = NovaSurfaceElevated,
                            color = NovaVioletBright,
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
