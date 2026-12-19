package com.example.ui.components

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.audio.NovaSongAudioPlayer
import com.example.data.audio.NovaSongSpec
import com.example.ui.theme.JetBrainsMonoFamily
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
        NovaVioletPrimary,
        NovaVioletBright,
    )
)

fun novaSignalGradient(): Brush = Brush.horizontalGradient(
    colors = listOf(
        NovaVioletPrimary,
        NovaVioletBright,
    )
)

/**
 * Intentionally calm clean canvas — removes the old technical dot-matrix grid.
 */
@Suppress("UNUSED_PARAMETER")
fun Modifier.novaBlueprintGrid(
    dotColor: Color = Color.Transparent,
    stepDp: Dp = 26.dp,
): Modifier = this

/**
 * Vibrant logo purple emblem — clean ChatGPT × Claude minimal mark.
 */
@Composable
fun NovaBrandMark(
    modifier: Modifier = Modifier,
    sizeDp: Int = 30,
) {
    Box(
        modifier = modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(NovaVioletPrimary),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.AutoAwesome,
            contentDescription = "NOVA",
            tint = NovaOnViolet,
            modifier = Modifier.size((sizeDp * 0.56f).dp),
        )
    }
}

@Composable
fun NovaSparkleEmblem(
    modifier: Modifier = Modifier,
    sizeDp: Int = 28,
) = NovaBrandMark(modifier = modifier, sizeDp = sizeDp)

/**
 * Calm, softly rounded surface card — zero sharp technical edge bars.
 */
@Composable
fun NovaDeckPanel(
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") accentColor: Color? = null,
    containerColor: Color = NovaSurface,
    borderColor: Color = NovaOutlineSubtle,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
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
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

/**
 * Soft rounded pill segmented control matching modern ChatGPT / Claude tabs.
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
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, NovaOutlineSubtle),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            tabs.forEachIndexed { index, label ->
                val active = index == selectedIndex
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) NovaSurfaceElevated else Color.Transparent)
                        .clickable { onSelect(index) }
                        .testTag("${tagPrefix}_$index"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (active) NovaTextPrimary else NovaTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(vertical = 9.dp, horizontal = 6.dp),
                    )
                }
            }
        }
    }
}

/**
 * Interactive playable Song Preview Card with real multi-voice synthesis,
 * lyrics view, and one-tap web audio preview export.
 */
@Composable
fun NovaSongPreviewCard(
    song: NovaSongSpec,
    rawJson: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val player = remember(song) { NovaSongAudioPlayer(song) }
    val isPlaying by player.isPlaying.collectAsState()
    val progress by player.playbackProgress.collectAsState()
    val isSynthesizing by player.isSynthesizing.collectAsState()
    var showLyrics by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }

    DisposableEffect(player) {
        onDispose { player.release() }
    }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1800)
            copied = false
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("song_preview_card"),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, NovaVioletPrimary.copy(alpha = 0.45f)),
        color = NovaSurface,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(NovaVioletPrimary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = "Song",
                            tint = NovaOnViolet,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Column {
                        Text(
                            text = song.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = NovaTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${song.genre} · ${song.mood}",
                            style = MaterialTheme.typography.bodySmall,
                            color = NovaTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(99.dp),
                    color = NovaVioletDeep,
                    border = BorderStroke(1.dp, NovaVioletPrimary.copy(alpha = 0.35f)),
                ) {
                    Text(
                        text = "AI Song",
                        style = MaterialTheme.typography.labelSmall,
                        color = NovaVioletBright,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                    )
                }
            }

            // Metadata Chips (BPM, Key, Chords)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(99.dp),
                    color = NovaObsidian,
                    border = BorderStroke(1.dp, NovaOutlineSubtle),
                ) {
                    Text(
                        text = "${song.tempoBpm} BPM",
                        style = MaterialTheme.typography.labelSmall,
                        color = NovaTextPrimary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }

                Surface(
                    shape = RoundedCornerShape(99.dp),
                    color = NovaObsidian,
                    border = BorderStroke(1.dp, NovaOutlineSubtle),
                ) {
                    Text(
                        text = "Key: ${song.key}",
                        style = MaterialTheme.typography.labelSmall,
                        color = NovaTextPrimary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }

                if (song.chords.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(99.dp),
                        color = NovaObsidian,
                        border = BorderStroke(1.dp, NovaOutlineSubtle),
                    ) {
                        Text(
                            text = "Chords: ${song.chords.take(4).joinToString(" - ")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = NovaTextSecondary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }
            }

            // Animated Visualizer Bars + Audio Progress
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = NovaObsidian,
                border = BorderStroke(1.dp, NovaOutlineSubtle),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // Visualizer wave effect
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(28.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val barCount = 18
                        val infiniteTransition = rememberInfiniteTransition(label = "music_bars")
                        repeat(barCount) { i ->
                            val heightFraction by infiniteTransition.animateFloat(
                                initialValue = 0.2f,
                                targetValue = if (isPlaying) 1.0f else 0.25f,
                                animationSpec = infiniteRepeatable(
                                    animation = tween(350 + (i * 35) % 250, easing = LinearEasing),
                                    repeatMode = RepeatMode.Reverse,
                                ),
                                label = "bar_$i",
                            )
                            val barHeight = (28 * if (isPlaying) heightFraction else 0.25f).dp.coerceAtLeast(4.dp)
                            Box(
                                modifier = Modifier
                                    .width(3.5.dp)
                                    .height(barHeight)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(
                                        if (isPlaying) {
                                            if (i % 2 == 0) NovaVioletPrimary else NovaVioletBright
                                        } else {
                                            NovaTextSecondary.copy(alpha = 0.3f)
                                        }
                                    ),
                            )
                        }
                    }

                    // Progress bar
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .testTag("song_progress_bar"),
                        color = NovaVioletPrimary,
                        trackColor = NovaSurfaceElevated,
                    )

                    // Controls Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            // Play/Pause button
                            Surface(
                                onClick = {
                                    if (isPlaying) player.pause() else player.play()
                                },
                                shape = CircleShape,
                                color = NovaVioletPrimary,
                                contentColor = NovaOnViolet,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(44.dp)
                                    .testTag("song_play_button"),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (isSynthesizing) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            color = NovaOnViolet,
                                            strokeWidth = 2.dp,
                                        )
                                    } else {
                                        Icon(
                                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                            contentDescription = if (isPlaying) "Pause song" else "Play song",
                                            modifier = Modifier.size(22.dp),
                                        )
                                    }
                                }
                            }

                            // Stop button
                            IconButton(
                                onClick = { player.stop() },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("song_stop_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Stop,
                                    contentDescription = "Stop song",
                                    tint = NovaTextSecondary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }

                            Text(
                                text = if (isSynthesizing) "Synthesizing..." else if (isPlaying) "Playing" else "Paused",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isPlaying) NovaVioletBright else NovaTextSecondary,
                            )
                        }

                        // Lyrics toggle button
                        TextButton(
                            onClick = { showLyrics = !showLyrics },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("toggle_lyrics_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.QueueMusic,
                                contentDescription = null,
                                tint = if (showLyrics) NovaVioletBright else NovaTextSecondary,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (showLyrics) "Hide lyrics" else "Lyrics",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (showLyrics) NovaVioletBright else NovaTextSecondary,
                            )
                        }
                    }
                }
            }

            // Expandable Lyrics Panel
            AnimatedVisibility(visible = showLyrics) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = NovaObsidian,
                    border = BorderStroke(1.dp, NovaOutlineSubtle),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Lyrics",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = NovaVioletBright,
                        )
                        Text(
                            text = song.lyrics.ifBlank { "No lyrics included for this track." },
                            style = MaterialTheme.typography.bodySmall,
                            color = NovaTextPrimary,
                            lineHeight = 18.sp,
                        )
                    }
                }
            }

            // Action Row: Open Web Preview & Copy JSON
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = {
                        runCatching {
                            val uri = song.toWebPreviewUri()
                            val intent = Intent(Intent.ACTION_VIEW, uri)
                            context.startActivity(intent)
                        }
                    },
                    shape = RoundedCornerShape(99.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NovaVioletDeep,
                        contentColor = NovaVioletBright,
                    ),
                    border = BorderStroke(1.dp, NovaVioletPrimary.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("open_web_song_preview"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.OpenInBrowser,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Web preview", style = MaterialTheme.typography.labelMedium)
                }

                OutlinedButton(
                    onClick = {
                        runCatching { clipboard.setText(AnnotatedString(rawJson)) }
                            .onSuccess { copied = true }
                    },
                    shape = RoundedCornerShape(99.dp),
                    border = BorderStroke(1.dp, NovaOutline),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = NovaTextPrimary),
                    modifier = Modifier
                        .height(44.dp)
                        .testTag("copy_song_json_button"),
                ) {
                    Icon(
                        imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                        tint = if (copied) NovaEmerald else NovaTextSecondary,
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = if (copied) "Copied" else "Copy JSON",
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
    }
}

/**
 * Friendly rounded pill status indicator in calm sentence case.
 */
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
        border = BorderStroke(1.dp, NovaOutlineSubtle),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(dotColor, CircleShape),
            )
            Text(
                text = label,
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
    accent: Color = NovaVioletPrimary,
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
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (icon != null) {
                Surface(
                    color = NovaSurfaceElevated,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.size(38.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = NovaTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val hint = subtitle?.takeIf { it.isNotBlank() } ?: eyebrow?.takeIf { it.isNotBlank() }
                if (hint != null) {
                    Text(
                        text = hint,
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
        color = NovaRoseContainer,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, NovaRoseError.copy(alpha = 0.35f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = "Notice",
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
                            contentDescription = "Dismiss",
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
                        text = actionLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = NovaVioletBright,
                        fontWeight = FontWeight.SemiBold,
                    )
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
    accent: Color = NovaVioletPrimary,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = NovaSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, NovaOutlineSubtle),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 30.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                color = NovaSurfaceElevated,
                shape = CircleShape,
                modifier = Modifier.size(48.dp),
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
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = NovaTextPrimary,
                textAlign = TextAlign.Center,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = NovaTextSecondary,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * Clean ChatGPT / Claude style dark code block with a minimal top bar and Copy button.
 */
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
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, NovaOutlineSubtle),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(NovaSurfaceElevated.copy(alpha = 0.65f))
                    .padding(start = 14.dp, end = 6.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = if (language.isNotBlank()) language.lowercase() else title,
                    style = MaterialTheme.typography.labelSmall,
                    color = NovaTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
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
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = if (copied) " Copied" else " Copy code",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (copied) NovaEmerald else NovaTextSecondary,
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Text(
                    text = code,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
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
        shape = RoundedCornerShape(22.dp),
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
                style = MaterialTheme.typography.headlineSmall,
                color = NovaTextPrimary,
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
                shape = RoundedCornerShape(99.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = NovaRoseError,
                    contentColor = NovaOnViolet,
                ),
                modifier = Modifier.testTag("confirm_destructive_action"),
            ) {
                Text(confirmLabel, style = MaterialTheme.typography.labelLarge)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("cancel_destructive_action"),
            ) {
                Text("Cancel", style = MaterialTheme.typography.labelLarge, color = NovaTextSecondary)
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
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        segments.forEachIndexed { idx, segment ->
            when (segment) {
                is MarkdownSegment.CodeBlock -> {
                    val isSongBlock = segment.language.equals("nova-song", ignoreCase = true) ||
                        (segment.language.equals("json", ignoreCase = true) &&
                            (segment.code.contains("\"melodyNotes\"") || segment.code.contains("\"tempoBpm\"")) &&
                            segment.code.contains("\"chords\""))
                    val parsedSong = if (isSongBlock) NovaSongSpec.fromJson(segment.code) else null

                    if (parsedSong != null) {
                        NovaSongPreviewCard(
                            song = parsedSong,
                            rawJson = segment.code,
                        )
                    } else {
                        NovaCodeViewer(
                            title = segment.language.ifBlank { "code" },
                            language = segment.language.ifBlank { "code" },
                            code = segment.code,
                            copyTag = "copy_code_block_$idx",
                        )
                    }
                }
                is MarkdownSegment.TextBlock -> {
                    val lines = segment.markdown.lines()
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        lines.forEach { rawLine ->
                            val line = rawLine.trimEnd()
                            val trimmed = line.trimStart()
                            val numberedMatch = NUMBERED_LIST_REGEX.matchEntire(trimmed)
                            when {
                                line.isBlank() -> Unit
                                trimmed == "---" || trimmed == "***" -> {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(vertical = 6.dp),
                                        color = NovaOutlineSubtle,
                                    )
                                }
                                line.startsWith("### ") -> {
                                    Text(
                                        text = buildInlineStyledText(line.removePrefix("### ").trim()),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = NovaTextPrimary,
                                    )
                                }
                                line.startsWith("## ") -> {
                                    Text(
                                        text = buildInlineStyledText(line.removePrefix("## ").trim()),
                                        style = MaterialTheme.typography.titleLarge,
                                        color = NovaTextPrimary,
                                    )
                                }
                                line.startsWith("# ") -> {
                                    Text(
                                        text = buildInlineStyledText(line.removePrefix("# ").trim()),
                                        style = MaterialTheme.typography.headlineSmall,
                                        color = NovaTextPrimary,
                                    )
                                }
                                trimmed.startsWith("> ") -> {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(IntrinsicSize.Min)
                                            .padding(vertical = 2.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .width(3.dp)
                                                .fillMaxHeight()
                                                .clip(RoundedCornerShape(2.dp))
                                                .background(NovaOutline),
                                        )
                                        Text(
                                            text = buildInlineStyledText(trimmed.removePrefix("> ").trim()),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = NovaTextSecondary,
                                            modifier = Modifier.padding(start = 12.dp, top = 2.dp, bottom = 2.dp),
                                        )
                                    }
                                }
                                numberedMatch != null -> {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.Top,
                                    ) {
                                        Text(
                                            text = "${numberedMatch.groupValues[1]}.",
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = NovaTextSecondary,
                                        )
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
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.Top,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .padding(top = 10.dp)
                                                .size(5.dp)
                                                .background(NovaTextSecondary, CircleShape),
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
                    builder.pushStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = NovaCyanAccent))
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
                            fontFamily = JetBrainsMonoFamily,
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
