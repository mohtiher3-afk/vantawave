package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.VantaCardBorder
import com.example.ui.theme.VantaFocusBlack
import com.example.ui.theme.VantaGlassSurface
import kotlin.math.PI
import kotlin.math.sin

/**
 * "Living Wave" backdrop: a slow-flowing liquid sunset gradient with two
 * silk wave bands. Pure decoration; drawn once per frame from a 24s loop so
 * it stays cheap, and it never intercepts touches.
 */
@Composable
fun LivingWaveBackground(modifier: Modifier = Modifier) {
    val reducedMotion = rememberReducedMotion()
    val transition = rememberInfiniteTransition(label = "living_wave")
    val animatedPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(24_000, easing = LinearEasing), RepeatMode.Restart),
        label = "wave_phase"
    )
    val phase = if (reducedMotion) 0f else animatedPhase
    Canvas(modifier = modifier) {
        drawRect(
            Brush.verticalGradient(
                listOf(Color(0xFFFFF6EA), Color(0xFFFFDFC0), Color(0xFFFFC9A8), Color(0xFFFFB49A))
            )
        )
        // Soft sun disc bleeding off the top-end corner.
        drawCircle(
            brush = Brush.radialGradient(
                listOf(Color(0xCCFF8A00), Color(0x00FF8A00)),
                center = Offset(size.width * 1.05f, size.height * 0.08f),
                radius = size.width * 0.85f
            ),
            radius = size.width * 0.85f,
            center = Offset(size.width * 1.05f, size.height * 0.08f)
        )
        fun waveBand(baseY: Float, amp: Float, colors: List<Color>, phaseShift: Float) {
            val path = Path().apply {
                moveTo(0f, size.height)
                var x = 0f
                while (x <= size.width) {
                    val y = baseY + sin((x / size.width * 2.2f * PI + phase + phaseShift).toDouble()).toFloat() * amp
                    lineTo(x, y)
                    x += size.width / 48f
                }
                lineTo(size.width, size.height)
                close()
            }
            drawPath(path, Brush.horizontalGradient(colors))
        }
        waveBand(size.height * 0.52f, size.height * 0.045f,
            listOf(Color(0x66FF9500), Color(0x66FF4D7E)), 0f)
        waveBand(size.height * 0.68f, size.height * 0.055f,
            listOf(Color(0x80FF6A00), Color(0x80FF4D7E)), 1.7f)
        waveBand(size.height * 0.86f, size.height * 0.04f,
            listOf(Color(0x99FF6A00), Color(0x99FF9500)), 3.4f)
        // Contrast scrims: keep headers and the floating nav readable
        // where the sunset is brightest.
        drawRect(
            Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.45f), Color.Transparent),
                startY = 0f, endY = size.height * 0.22f
            )
        )
        drawRect(
            Brush.verticalGradient(
                listOf(Color.Transparent, Color.White.copy(alpha = 0.35f)),
                startY = size.height * 0.82f, endY = size.height
            )
        )
    }
}

/** Liquid-glass surface: translucent fill, specular edge, soft shadow. */
fun Modifier.glassSurface(
    cornerRadius: Dp = 28.dp,
    fill: Color = VantaGlassSurface
): Modifier {
    val shape = RoundedCornerShape(cornerRadius)
    return this
        .shadow(18.dp, shape, spotColor = Color(0x33B84A00), ambientColor = Color(0x1AB84A00))
        .clip(shape)
        .background(
            Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.72f), fill, fill.copy(alpha = 0.55f))
            )
        )
        .border(1.dp, VantaCardBorder, shape)
}

/** Springy press feedback (scale), Apple-style micro-interaction. */
@Composable
fun Modifier.pressScale(interactionSource: MutableInteractionSource): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale = if (pressed) 0.96f else 1f
    return this.graphicsLayer(scaleX = scale, scaleY = scale)
}

/** Black capsule primary button with optional trailing arrow glyph. */
@Composable
fun BlackCapsuleButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showArrow: Boolean = true
) {
    val interaction = remember { MutableInteractionSource() }
    val arrow = if (LocalLayoutDirection.current == LayoutDirection.Rtl) "←" else "→"
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .pressScale(interaction)
            .clip(RoundedCornerShape(50))
            .background(VantaFocusBlack)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = if (showArrow) "$text  $arrow" else text,
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}


/** Consistent editorial screen header: large title + quiet subtitle. */
@Composable
fun EditorialHeader(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(
            text = title,
            fontSize = 28.sp,
            fontWeight = FontWeight.Black,
            color = com.example.ui.theme.VantaTextPrimary
        )
        if (subtitle != null) {
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = com.example.ui.theme.VantaTextSecondary
            )
        }
    }
}

/**
 * Apple-style segmented control: glass capsule track, selected segment is
 * a black capsule with white label. 48dp tall, RTL-safe (Row mirrors).
 */
@Composable
fun SegmentedCapsule(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .glassSurface(cornerRadius = 50.dp, fill = Color.White.copy(alpha = 0.55f))
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        labels.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (selected) VantaFocusBlack else Color.Transparent)
                    .clickable(role = Role.Tab) { onSelect(index) }
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) Color.White else com.example.ui.theme.VantaTextSecondary,
                    maxLines = 1
                )
            }
        }
    }
}
