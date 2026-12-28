package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.AudioTrack
import com.example.export.ExportProgress
import com.example.export.ExportStage
import com.example.ui.theme.SunsetGradient
import com.example.ui.theme.VantaFocusBlack
import com.example.ui.theme.VantaPrimary
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin

/**
 * Dynamic Island-style floating black pill (Apple-inspired, original code).
 * Compact: circular artwork + animated equalizer (or export progress ring).
 * Tap expands with a spring to title/artist + 48dp controls; auto-collapses.
 * UI-only: reuses existing playback/export state and actions.
 */
@Composable
fun DynamicIsland(
    currentTrack: AudioTrack?,
    isPlaying: Boolean,
    exportProgress: ExportProgress,
    onPlayPauseClick: () -> Unit,
    onNextClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val exporting = exportProgress.stage in setOf(
        ExportStage.PREPARING, ExportStage.ANALYZING_AUDIO,
        ExportStage.ENCODING_VIDEO, ExportStage.MUXING_AUDIO
    )
    // Linger briefly on terminal export states so the result is seen
    // even when the export dialog is closed; then fall back to playback.
    var terminalStage by remember { mutableStateOf<ExportStage?>(null) }
    LaunchedEffect(exportProgress.stage) {
        if (exportProgress.stage in setOf(
                ExportStage.COMPLETED, ExportStage.FAILED, ExportStage.CANCELLED
            )
        ) {
            terminalStage = exportProgress.stage
            delay(4_000)
            terminalStage = null
        } else if (exporting) {
            terminalStage = null
        }
    }
    val terminal = terminalStage
    var expanded by remember { mutableStateOf(false) }
    LaunchedEffect(expanded, currentTrack?.id, exporting) {
        if (expanded) {
            delay(5_000)
            expanded = false
        }
    }

    AnimatedVisibility(
        visible = currentTrack != null || exporting || terminal != null,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .animateContentSize(animationSpec = spring(dampingRatio = 0.72f, stiffness = 260f))
                .shadow(16.dp, RoundedCornerShape(50), spotColor = Color(0x66000000))
                .clip(RoundedCornerShape(50))
                .background(VantaFocusBlack)
                .clickable { expanded = !expanded }
                .padding(horizontal = 10.dp, vertical = 8.dp)
                .testTag("dynamic_island"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Circular artwork / export ring
            Box(
                modifier = Modifier.size(36.dp).clip(CircleShape).background(SunsetGradient),
                contentAlignment = Alignment.Center
            ) {
                if (terminal != null && !exporting) {
                    Icon(
                        if (terminal == ExportStage.COMPLETED) Icons.Default.CheckCircle
                        else Icons.Default.ErrorOutline,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                } else if (exporting) {
                    CircularProgressIndicator(
                        progress = { exportProgress.progress.coerceIn(0f, 1f) },
                        modifier = Modifier.size(30.dp),
                        color = Color.White,
                        trackColor = Color.White.copy(alpha = 0.3f),
                        strokeWidth = 3.dp
                    )
                } else if (currentTrack?.albumArtUri != null) {
                    AsyncImage(
                        model = currentTrack.albumArtUri,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(36.dp).clip(CircleShape)
                    )
                } else {
                    Icon(Icons.Default.GraphicEq, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }

            if (!expanded) {
                Spacer(Modifier.width(10.dp))
                if (terminal != null && !exporting) {
                    Text(
                        text = when (terminal) {
                            ExportStage.COMPLETED -> "Export done"
                            ExportStage.CANCELLED -> "Export cancelled"
                            else -> "Export failed"
                        },
                        color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.width(6.dp))
                } else if (exporting) {
                    Text(
                        text = "${(exportProgress.progress * 100).toInt()}%",
                        color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.width(6.dp))
                } else {
                    EqualizerBars(isPlaying = isPlaying)
                    Spacer(Modifier.width(4.dp))
                }
            } else {
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.widthIn(max = 170.dp)) {
                    Text(
                        text = if (exporting) "Exporting video" else if (terminal != null) when (terminal) { ExportStage.COMPLETED -> "Export done"; ExportStage.CANCELLED -> "Export cancelled"; else -> "Export failed" } else (currentTrack?.title ?: ""),
                        color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (exporting || terminal != null) exportProgress.message else (currentTrack?.artist ?: ""),
                        color = Color.White.copy(alpha = 0.65f), fontSize = 12.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                if (!exporting && terminal == null) {
                    Spacer(Modifier.width(8.dp))
                    IconButton(onClick = onPlayPauseClick, modifier = Modifier.size(48.dp).testTag("island_play_pause")) {
                        Icon(
                            if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = VantaPrimary, modifier = Modifier.size(26.dp)
                        )
                    }
                    IconButton(onClick = onNextClick, modifier = Modifier.size(48.dp).testTag("island_next")) {
                        Icon(Icons.Default.SkipNext, contentDescription = "Next Track", tint = Color.White, modifier = Modifier.size(24.dp))
                    }
                } else if (exporting) {
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "${(exportProgress.progress * 100).toInt()}%",
                        color = VantaPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.width(6.dp))
                }
            }
        }
    }
}

@Composable
private fun EqualizerBars(isPlaying: Boolean) {
    val reducedMotion = rememberReducedMotion()
    val transition = rememberInfiniteTransition(label = "island_eq")
    val animatedPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart),
        label = "eq_phase"
    )
    val phase = if (reducedMotion) 0f else animatedPhase
    Canvas(modifier = Modifier.width(26.dp).height(18.dp)) {
        val bars = 4
        val barWidth = size.width / (bars * 2 - 1)
        for (i in 0 until bars) {
            val level = if (isPlaying) {
                0.35f + 0.65f * kotlin.math.abs(sin(phase + i * 1.3f))
            } else 0.25f
            val h = size.height * level
            drawRoundRect(
                color = VantaPrimary,
                topLeft = Offset(i * barWidth * 2, (size.height - h) / 2),
                size = Size(barWidth, h),
                cornerRadius = CornerRadius(barWidth / 2, barWidth / 2)
            )
        }
    }
}
