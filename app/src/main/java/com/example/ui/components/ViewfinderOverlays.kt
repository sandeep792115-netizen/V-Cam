package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.camera.FocusIndicatorState
import com.example.camera.GridMode
import com.example.ui.theme.LevelGreen
import com.example.ui.theme.OverlayScrim
import com.example.ui.theme.SoftWhite
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pure preview overlays (never burned into saved images).
 */
@Composable
fun CompositionGridOverlay(
    gridMode: GridMode,
    modifier: Modifier = Modifier
) {
    if (gridMode == GridMode.OFF) return
    val lineColor = SoftWhite.copy(alpha = 0.28f)
    val accentColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val stroke = 1.dp.toPx()

        when (gridMode) {
            GridMode.RULE_OF_THIRDS -> {
                for (i in 1..2) {
                    drawLine(lineColor, Offset(w * i / 3f, 0f), Offset(w * i / 3f, h), stroke)
                    drawLine(lineColor, Offset(0f, h * i / 3f), Offset(w, h * i / 3f), stroke)
                }
            }
            GridMode.GRID_4X4 -> {
                for (i in 1..3) {
                    drawLine(lineColor, Offset(w * i / 4f, 0f), Offset(w * i / 4f, h), stroke)
                    drawLine(lineColor, Offset(0f, h * i / 4f), Offset(w, h * i / 4f), stroke)
                }
            }
            GridMode.GOLDEN_RATIO -> {
                val phi = 0.382f
                val phiInv = 0.618f
                drawLine(accentColor, Offset(w * phi, 0f), Offset(w * phi, h), stroke)
                drawLine(accentColor, Offset(w * phiInv, 0f), Offset(w * phiInv, h), stroke)
                drawLine(accentColor, Offset(0f, h * phi), Offset(w, h * phi), stroke)
                drawLine(accentColor, Offset(0f, h * phiInv), Offset(w, h * phiInv), stroke)
            }
            GridMode.GOLDEN_SPIRAL -> {
                val phi = 0.618f
                drawLine(lineColor, Offset(w * phi, 0f), Offset(w * phi, h), stroke)
                drawLine(lineColor, Offset(w * phi, h * phi), Offset(w, h * phi), stroke)
                val path = Path().apply {
                    arcTo(Rect(0f, 0f, w * phi * 2f, h * 2f), 180f, 90f, true)
                }
                drawPath(path, accentColor, style = Stroke(width = 1.4.dp.toPx()))
                drawArc(
                    color = accentColor,
                    startAngle = 270f,
                    sweepAngle = 90f,
                    useCenter = false,
                    topLeft = Offset(w * phi - w * (1f - phi), 0f),
                    size = Size(w * (1f - phi) * 2f, h * phi * 2f),
                    style = Stroke(width = 1.4.dp.toPx())
                )
            }
            GridMode.CROSSHAIR -> {
                val cx = w / 2f
                val cy = h / 2f
                val arm = 18.dp.toPx()
                drawLine(accentColor, Offset(cx - arm, cy), Offset(cx + arm, cy), 1.4.dp.toPx(), StrokeCap.Round)
                drawLine(accentColor, Offset(cx, cy - arm), Offset(cx, cy + arm), 1.4.dp.toPx(), StrokeCap.Round)
            }
            GridMode.SAFE_FRAME -> {
                val mx = w * 0.08f
                val my = h * 0.08f
                val corner = 24.dp.toPx()
                val c = accentColor
                // Top-left
                drawLine(c, Offset(mx, my), Offset(mx + corner, my), 1.8.dp.toPx())
                drawLine(c, Offset(mx, my), Offset(mx, my + corner), 1.8.dp.toPx())
                // Top-right
                drawLine(c, Offset(w - mx - corner, my), Offset(w - mx, my), 1.8.dp.toPx())
                drawLine(c, Offset(w - mx, my), Offset(w - mx, my + corner), 1.8.dp.toPx())
                // Bottom-left
                drawLine(c, Offset(mx, h - my), Offset(mx + corner, h - my), 1.8.dp.toPx())
                drawLine(c, Offset(mx, h - my - corner), Offset(mx, h - my), 1.8.dp.toPx())
                // Bottom-right
                drawLine(c, Offset(w - mx - corner, h - my), Offset(w - mx, h - my), 1.8.dp.toPx())
                drawLine(c, Offset(w - mx, h - my - corner), Offset(w - mx, h - my), 1.8.dp.toPx())
            }
            GridMode.OFF -> Unit
        }
    }
}

@Composable
fun HorizonLevelOverlay(
    rollDegrees: Float,
    modifier: Modifier = Modifier
) {
    val isLevel = abs(rollDegrees) <= 1.2f
    val color = if (isLevel) LevelGreen else SoftWhite.copy(alpha = 0.5f)
    val clampedRoll = rollDegrees.coerceIn(-45f, 45f)

    Canvas(modifier = modifier.fillMaxSize()) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val tickSpan = 66.dp.toPx()
        val gap = 18.dp.toPx()

        // Fixed reference marks
        drawLine(color.copy(alpha = 0.65f), Offset(cx - tickSpan, cy), Offset(cx - gap, cy), 1.dp.toPx())
        drawLine(color.copy(alpha = 0.65f), Offset(cx + gap, cy), Offset(cx + tickSpan, cy), 1.dp.toPx())

        // Rotating live roll horizon line
        rotate(degrees = -clampedRoll, pivot = Offset(cx, cy)) {
            drawLine(
                color = color,
                start = Offset(cx - gap + 3.dp.toPx(), cy),
                end = Offset(cx + gap - 3.dp.toPx(), cy),
                strokeWidth = if (isLevel) 2.2.dp.toPx() else 1.4.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
fun FocusReticleOverlay(
    state: FocusIndicatorState,
    previewWidthPx: Int,
    previewHeightPx: Int,
    modifier: Modifier = Modifier
) {
    if (!state.visible || previewWidthPx == 0 || previewHeightPx == 0) return
    val targetScale by animateFloatAsState(
        targetValue = if (state.isFocused) 1f else 1.22f,
        animationSpec = tween(160),
        label = "focusScale"
    )
    val color = if (state.isLocked || state.isFocused) MaterialTheme.colorScheme.primary else SoftWhite
    val boxSize = (64f * targetScale).dp
    val xPx = (state.xFraction * previewWidthPx).roundToInt()
    val yPx = (state.yFraction * previewHeightPx).roundToInt()

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .offset { IntOffset(xPx - 32.dp.roundToPx(), yPx - 32.dp.roundToPx()) }
                .size(boxSize)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val c = 13.dp.toPx()
                val s = 1.6.dp.toPx()
                // Minimal DSLR bracket corners
                drawLine(color, Offset(0f, 0f), Offset(c, 0f), s)
                drawLine(color, Offset(0f, 0f), Offset(0f, c), s)
                drawLine(color, Offset(w - c, 0f), Offset(w, 0f), s)
                drawLine(color, Offset(w, 0f), Offset(w, c), s)
                drawLine(color, Offset(0f, h), Offset(c, h), s)
                drawLine(color, Offset(0f, h - c), Offset(0f, h), s)
                drawLine(color, Offset(w - c, h), Offset(w, h), s)
                drawLine(color, Offset(w, h - c), Offset(w, h), s)
                drawCircle(color.copy(alpha = 0.7f), radius = 2.dp.toPx(), center = Offset(w / 2f, h / 2f))
            }
            if (state.isLocked) {
                Text(
                    text = "AE/AF LOCK",
                    style = MaterialTheme.typography.labelSmall,
                    color = color,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .offset(y = (-18).dp)
                        .background(OverlayScrim, RoundedCornerShape(3.dp))
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
fun MiniHistogramOverlay(
    bins: FloatArray,
    modifier: Modifier = Modifier
) {
    val barColor = SoftWhite.copy(alpha = 0.82f)
    val accentColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f)
    Box(
        modifier = modifier
            .width(104.dp)
            .height(42.dp)
            .background(OverlayScrim, RoundedCornerShape(4.dp))
            .border(0.8.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(4.dp))
            .padding(horizontal = 6.dp, vertical = 5.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (bins.isEmpty()) return@Canvas
            val step = size.width / bins.size
            bins.forEachIndexed { idx, value ->
                val h = (value.coerceIn(0f, 1f)) * size.height
                drawLine(
                    color = if (idx >= bins.size - 2) accentColor else barColor,
                    start = Offset(idx * step + step * 0.5f, size.height),
                    end = Offset(idx * step + step * 0.5f, size.height - h),
                    strokeWidth = (step * 0.75f).coerceAtLeast(1f)
                )
            }
        }
    }
}
