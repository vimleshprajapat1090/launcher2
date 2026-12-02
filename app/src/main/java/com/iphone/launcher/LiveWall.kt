package com.iphone.launcher

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// Live (chalte hue) wallpapers: ye launcher ke home screen par chalte hain
object LiveWallNames {
    val NAMES = listOf("Aurora Live", "Lava Glow Live", "Silver Flow Live (light)")
}

private fun DrawScope.glow(cx: Float, cy: Float, r: Float, color: Color, alpha: Float) {
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(color.copy(alpha = alpha), color.copy(alpha = alpha * 0.4f), Color.Transparent),
            center = Offset(cx, cy),
            radius = r
        ),
        radius = r,
        center = Offset(cx, cy)
    )
}

private fun DrawScope.silkWave(
    t: Float, baseY: Float, amp: Float, k: Int, phase: Float, top: Color, bottom: Color
) {
    val w = size.width
    val h = size.height
    val path = Path()
    path.moveTo(0f, h)
    var x = 0f
    while (x <= w) {
        val y = baseY + amp * sin((x / w) * 2f * PI.toFloat() * 1.1f + phase + t * k)
        path.lineTo(x, y)
        x += 10f
    }
    path.lineTo(w, h)
    path.close()
    drawPath(
        path,
        brush = Brush.verticalGradient(
            colors = listOf(top, bottom),
            startY = baseY - amp,
            endY = h
        )
    )
}

@Composable
fun LiveWallpaper(kind: Int, modifier: Modifier = Modifier) {
    val tr = rememberInfiniteTransition(label = "liveWall")
    val t by tr.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(48000, easing = LinearEasing)),
        label = "liveWallT"
    )
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        when (kind) {
            1 -> { // Aurora Live
                drawRect(Color.Black)
                glow(w * (0.30f + 0.12f * sin(t)), h * (0.30f + 0.06f * cos(t)), w * 0.9f, Color(0xFF30D158), 0.42f)
                glow(w * (0.75f + 0.10f * cos(t * 2f)), h * (0.45f + 0.08f * sin(t)), w * 0.85f, Color(0xFF64D2FF), 0.34f)
                glow(w * (0.45f + 0.15f * sin(t * 2f + 1f)), h * (0.70f + 0.06f * cos(t * 2f)), w * 0.95f, Color(0xFFBF5AF2), 0.38f)
            }
            2 -> { // Lava Glow Live
                drawRect(Color(0xFF050202))
                glow(w * (0.50f + 0.20f * sin(t)), h * (0.92f - 0.05f * cos(t * 2f)), w * 1.05f, Color(0xFFFF4A12), 0.62f)
                glow(w * (0.20f + 0.10f * cos(t)), h * (0.80f + 0.08f * sin(t * 2f)), w * 0.70f, Color(0xFFFF2D55), 0.50f)
                glow(w * (0.82f + 0.08f * sin(t * 2f + 2f)), h * (0.70f + 0.07f * cos(t)), w * 0.65f, Color(0xFFFF9F0A), 0.40f)
            }
            else -> { // Silver Flow Live (light)
                drawRect(
                    brush = Brush.verticalGradient(listOf(Color(0xFFF4F5F7), Color(0xFFB9BDC6)))
                )
                silkWave(t, h * 0.42f, h * 0.05f, 1, 0.5f, Color(0xD2FFFFFF), Color(0x78C4C8D0))
                silkWave(t, h * 0.56f, h * 0.055f, 2, 2.4f, Color(0xBEFFFFFF), Color(0x8CA9AEB8))
                silkWave(t, h * 0.70f, h * 0.05f, 1, 4.2f, Color(0xAAEEF0F4), Color(0xAA9298A4))
                silkWave(t, h * 0.84f, h * 0.045f, 2, 1.1f, Color(0x96DDE0E6), Color(0xC87F8592))
            }
        }
    }
}
