package com.iphone.launcher

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import java.util.Random
import kotlin.math.PI
import kotlin.math.sin

// Naye iPhone-type wallpapers: zyada dark, 2 silver/light
object WallFx {
    val NAMES = listOf(
        "Midnight Bloom",
        "Ember Glow",
        "Deep Ocean",
        "Aurora Night",
        "Graphite Waves",
        "Dark Rings",
        "Silver Silk (light)",
        "Pearl Light (light)"
    )

    private fun argb(a: Int, rgb: Int): Int = (a shl 24) or (rgb and 0x00FFFFFF)

    private fun fillBg(c: Canvas, w: Int, h: Int, top: Int, bottom: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), top, bottom, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
    }

    private fun blob(c: Canvas, cx: Float, cy: Float, r: Float, rgb: Int, alpha: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val mid = (alpha * 0.45f).toInt()
        p.shader = RadialGradient(
            cx, cy, r,
            intArrayOf(argb(alpha, rgb), argb(mid, rgb), argb(0, rgb)),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
        c.drawCircle(cx, cy, r, p)
    }

    private fun wave(
        c: Canvas, w: Int, h: Int, baseY: Float, amp: Float, cycles: Float, phase: Float,
        topRgb: Int, bottomRgb: Int, alphaTop: Int, alphaBottom: Int
    ) {
        val path = Path()
        path.moveTo(0f, h.toFloat())
        var x = 0f
        while (x <= w) {
            val y = baseY + amp * sin((x / w) * cycles * 2.0 * PI + phase).toFloat()
            path.lineTo(x, y)
            x += 8f
        }
        path.lineTo(w.toFloat(), h.toFloat())
        path.close()
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(
            0f, baseY - amp, 0f, h.toFloat(),
            argb(alphaTop, topRgb), argb(alphaBottom, bottomRgb), Shader.TileMode.CLAMP
        )
        c.drawPath(path, p)
    }

    private fun clamp(x: Int): Int = if (x < 0) 0 else if (x > 255) 255 else x

    // Halka sa grain: dark gradient me patti (banding) nahi dikhti
    private fun grain(b: Bitmap, amount: Int) {
        val w = b.width
        val h = b.height
        val px = IntArray(w * h)
        b.getPixels(px, 0, w, 0, 0, w, h)
        val r = Random(7)
        for (i in px.indices) {
            val n = r.nextInt(amount * 2 + 1) - amount
            val v = px[i]
            val rr = clamp(((v shr 16) and 255) + n)
            val gg = clamp(((v shr 8) and 255) + n)
            val bb = clamp((v and 255) + n)
            px[i] = (0xFF shl 24) or (rr shl 16) or (gg shl 8) or bb
        }
        b.setPixels(px, 0, w, 0, 0, w, h)
    }

    fun make(index: Int, w: Int, h: Int): Bitmap {
        val ww = if (w < 100) 1080 else w
        val hh = if (h < 100) 2400 else h
        val bmp = Bitmap.createBitmap(ww, hh, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val fw = ww.toFloat()
        val fh = hh.toFloat()
        var amount = 2
        when (index) {
            0 -> { // Midnight Bloom: kaala, neeche neela-jamuni glow
                fillBg(c, ww, hh, 0xFF000000.toInt(), 0xFF05060F.toInt())
                blob(c, fw * 0.25f, fh * 0.92f, fw * 1.0f, 0x3A5BFF, 200)
                blob(c, fw * 0.85f, fh * 1.0f, fw * 0.95f, 0xB04DFF, 190)
                blob(c, fw * 0.55f, fh * 0.78f, fw * 0.55f, 0x2F7BFF, 90)
            }
            1 -> { // Ember Glow: kaala, neeche orange-laal glow
                fillBg(c, ww, hh, 0xFF000000.toInt(), 0xFF0A0402.toInt())
                blob(c, fw * 0.5f, fh * 1.02f, fw * 1.15f, 0xFF4A12, 215)
                blob(c, fw * 0.15f, fh * 0.95f, fw * 0.7f, 0xFF2D55, 150)
                blob(c, fw * 0.8f, fh * 0.86f, fw * 0.6f, 0xFF9F0A, 130)
            }
            2 -> { // Deep Ocean
                fillBg(c, ww, hh, 0xFF02060E.toInt(), 0xFF000000.toInt())
                blob(c, fw * 0.8f, fh * 0.18f, fw * 0.9f, 0x0A84FF, 120)
                blob(c, fw * 0.2f, fh * 0.75f, fw * 1.0f, 0x00C7BE, 120)
                blob(c, fw * 0.6f, fh * 0.98f, fw * 0.8f, 0x0A4DA8, 170)
            }
            3 -> { // Aurora Night
                fillBg(c, ww, hh, 0xFF000000.toInt(), 0xFF020805.toInt())
                blob(c, fw * 0.3f, fh * 0.30f, fw * 0.85f, 0x30D158, 105)
                blob(c, fw * 0.75f, fh * 0.45f, fw * 0.8f, 0x64D2FF, 85)
                blob(c, fw * 0.45f, fh * 0.68f, fw * 0.9f, 0xBF5AF2, 95)
                blob(c, fw * 0.9f, fh * 0.85f, fw * 0.6f, 0x30D158, 70)
            }
            4 -> { // Graphite Waves
                fillBg(c, ww, hh, 0xFF050506.toInt(), 0xFF0E0E10.toInt())
                wave(c, ww, hh, fh * 0.60f, fh * 0.045f, 1.2f, 0.4f, 0x4A4A52, 0x0A0A0C, 190, 255)
                wave(c, ww, hh, fh * 0.70f, fh * 0.050f, 1.0f, 2.1f, 0x5E5E68, 0x0C0C0E, 190, 255)
                wave(c, ww, hh, fh * 0.80f, fh * 0.045f, 1.4f, 3.6f, 0x74747F, 0x0E0E10, 190, 255)
                wave(c, ww, hh, fh * 0.90f, fh * 0.040f, 1.1f, 5.0f, 0x8A8A96, 0x101012, 200, 255)
            }
            5 -> { // Dark Rings
                fillBg(c, ww, hh, 0xFF000000.toInt(), 0xFF040408.toInt())
                val cx = fw * 0.5f
                val cy = fh * 0.64f
                blob(c, cx, cy, fw * 0.9f, 0x5E5CE6, 120)
                val p = Paint(Paint.ANTI_ALIAS_FLAG)
                p.style = Paint.Style.STROKE
                p.strokeWidth = 2.5f
                for (i in 1..9) {
                    val a = 150 - i * 14
                    p.color = argb(if (a < 20) 20 else a, 0xFFFFFF)
                    c.drawCircle(cx, cy, fw * 0.13f * i, p)
                }
            }
            6 -> { // Silver Silk (light)
                fillBg(c, ww, hh, 0xFFF4F5F7.toInt(), 0xFFB9BDC6.toInt())
                wave(c, ww, hh, fh * 0.42f, fh * 0.05f, 1.0f, 0.5f, 0xFFFFFF, 0xC4C8D0, 210, 120)
                wave(c, ww, hh, fh * 0.56f, fh * 0.055f, 1.3f, 2.4f, 0xFFFFFF, 0xA9AEB8, 190, 140)
                wave(c, ww, hh, fh * 0.70f, fh * 0.05f, 0.9f, 4.2f, 0xEEF0F4, 0x9298A4, 170, 170)
                wave(c, ww, hh, fh * 0.84f, fh * 0.045f, 1.2f, 1.1f, 0xDDE0E6, 0x7F8592, 150, 200)
                amount = 1
            }
            else -> { // Pearl Light (light)
                fillBg(c, ww, hh, 0xFFFAFAFC.toInt(), 0xFFE2E5EE.toInt())
                blob(c, fw * 0.2f, fh * 0.2f, fw * 0.9f, 0xBFD4FF, 170)
                blob(c, fw * 0.9f, fh * 0.5f, fw * 0.9f, 0xFFCFE0, 150)
                blob(c, fw * 0.3f, fh * 0.9f, fw * 1.0f, 0xD9CCFF, 160)
                amount = 1
            }
        }
        grain(bmp, amount)
        return bmp
    }
}
