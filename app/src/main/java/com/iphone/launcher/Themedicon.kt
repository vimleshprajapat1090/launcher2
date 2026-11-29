package com.iphone.launcher

import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas

// ---------------------------------------------------------------
// THEMED ICONS: saare icons ek rang me (Dark / Tinted / Light)
// ---------------------------------------------------------------
object ThemedIcons {
    val mode = mutableStateOf(0) // 0 Normal, 1 Dark, 2 Tinted, 3 Light
    val tint = mutableStateOf(0)

    private val tints = listOf(
        0xFF0A84FF.toInt(), 0xFFFF9F0A.toInt(), 0xFF30D158.toInt(),
        0xFFBF5AF2.toInt(), 0xFFFF375F.toInt(), 0xFF64D2FF.toInt()
    )
    private val tintNames = listOf("Neela", "Orange", "Hara", "Jamuni", "Gulabi", "Aasmani")

    fun load(p: SharedPreferences) {
        mode.value = p.getInt("icontheme", 0)
        tint.value = p.getInt("icontint", 0).coerceIn(0, tints.size - 1)
    }

    fun modeName(): String = when (mode.value) {
        1 -> "Dark"
        2 -> "Tinted (" + tintNames[tint.value.coerceIn(0, tintNames.size - 1)] + ")"
        3 -> "Light"
        else -> "Normal"
    }

    fun cycleMode(p: SharedPreferences) {
        val n = (mode.value + 1) % 4
        mode.value = n
        p.edit().putInt("icontheme", n).apply()
    }

    fun cycleTint(p: SharedPreferences) {
        val n = (tint.value + 1) % tints.size
        tint.value = n
        mode.value = 2
        p.edit().putInt("icontint", n).putInt("icontheme", 2).apply()
    }

    private fun gray(
        sr: Float, sg: Float, sb: Float,
        offR: Float, offG: Float, offB: Float
    ): ColorMatrix {
        val lr = 0.299f
        val lg = 0.587f
        val lb = 0.114f
        return ColorMatrix(
            floatArrayOf(
                lr * sr, lg * sr, lb * sr, 0f, offR,
                lr * sg, lg * sg, lb * sg, 0f, offG,
                lr * sb, lg * sb, lb * sb, 0f, offB,
                0f, 0f, 0f, 1f, 0f
            )
        )
    }

    fun matrix(): ColorMatrix? {
        return when (mode.value) {
            1 -> gray(0.72f, 0.72f, 0.76f, 0f, 0f, 4f)
            2 -> {
                val c = tints[tint.value.coerceIn(0, tints.size - 1)]
                val r = ((c shr 16) and 0xFF) / 255f
                val g = ((c shr 8) and 0xFF) / 255f
                val b = (c and 0xFF) / 255f
                gray(r * 1.35f, g * 1.35f, b * 1.35f, 6f, 6f, 6f)
            }
            3 -> gray(0.92f, 0.92f, 0.92f, 32f, 32f, 32f)
            else -> null
        }
    }
}

fun Modifier.themedIcon(): Modifier = this.drawWithContent {
    val m = ThemedIcons.matrix()
    if (m == null) {
        drawContent()
    } else {
        drawIntoCanvas { canvas ->
            val paint = Paint()
            paint.colorFilter = ColorFilter.colorMatrix(m)
            canvas.saveLayer(Rect(Offset.Zero, size), paint)
            drawContent()
            canvas.restore()
        }
    }
}
