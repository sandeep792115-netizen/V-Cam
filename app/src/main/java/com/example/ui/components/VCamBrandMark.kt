package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.GraphiteElevated
import com.example.ui.theme.SoftWhite
import kotlin.math.cos
import kotlin.math.sin

/**
 * Custom vector aperture emblem with subtle V-shaped iris identity.
 */
@Composable
fun VCamApertureMark(
    modifier: Modifier = Modifier,
    accentColor: Color = ChampagneGold,
    bladeColor: Color = GraphiteElevated,
    highlightColor: Color = SoftWhite,
    rotationDegrees: Float = 0f
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f
        val outerR = minOf(w, h) * 0.46f

        rotate(degrees = rotationDegrees, pivot = Offset(cx, cy)) {
            // Outer precision lens barrel ring
            drawCircle(
                color = accentColor.copy(alpha = 0.85f),
                radius = outerR,
                center = Offset(cx, cy),
                style = Stroke(width = outerR * 0.06f)
            )

            // 6 subtle aperture blades around the center
            val bladeCount = 6
            for (i in 0 until bladeCount) {
                val angleRad = Math.toRadians((i * 60.0) - 90.0)
                val nextRad = Math.toRadians(((i + 1) * 60.0) - 90.0)
                val innerR = outerR * 0.56f
                val p1 = Offset(cx + (outerR * 0.94f * cos(angleRad)).toFloat(), cy + (outerR * 0.94f * sin(angleRad)).toFloat())
                val p2 = Offset(cx + (innerR * cos(nextRad)).toFloat(), cy + (innerR * sin(nextRad)).toFloat())
                drawLine(
                    color = if (i % 2 == 0) accentColor.copy(alpha = 0.65f) else bladeColor,
                    start = p1,
                    end = p2,
                    strokeWidth = outerR * 0.14f,
                    cap = StrokeCap.Butt
                )
            }

            // Inner lens ring mask
            drawCircle(
                color = Color(0xFF050505),
                radius = outerR * 0.52f,
                center = Offset(cx, cy)
            )
            drawCircle(
                color = accentColor.copy(alpha = 0.4f),
                radius = outerR * 0.52f,
                center = Offset(cx, cy),
                style = Stroke(width = outerR * 0.03f)
            )
        }

        // Sharp upright V-shaped identity inside the aperture
        val vTop = cy - outerR * 0.24f
        val vBottom = cy + outerR * 0.28f
        val vHalfW = outerR * 0.27f
        val vPath = Path().apply {
            moveTo(cx - vHalfW, vTop)
            lineTo(cx, vBottom)
            lineTo(cx + vHalfW, vTop)
        }
        drawPath(
            path = vPath,
            color = accentColor,
            style = Stroke(
                width = outerR * 0.11f,
                cap = StrokeCap.Square,
                join = StrokeJoin.Miter
            )
        )
        drawPath(
            path = vPath,
            color = highlightColor.copy(alpha = 0.3f),
            style = Stroke(
                width = outerR * 0.025f,
                cap = StrokeCap.Square,
                join = StrokeJoin.Miter
            )
        )
    }
}
