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
        "Nebula Night",
        "Moonrise",
        "Earth Horizon",
        "Silk Ribbon",
        "Silver Ribbon (light)",
        "Deep Ocean",
        "Aurora Night",
        "Graphite Waves",
        "Bloom (iOS style)",
        "Sunset Satin (iOS style)",
        "Aqua Dream (iOS style)",
        "Midnight Satin (iOS style, dark)",
        "Peach Light (iOS style, light)",
        "Violet Noir (iOS style, dark)",
        "Graphite Titanium (iOS style, dark)",
        "Forest Night (iOS style, dark)",
        "Rose Noir (iOS style, dark)",
        "Black Gold Marble",
        "Black Silver Marble",
        "Violet Marble",
        "Pulse Lines",
        "Topo Night",
        "Topo Ember"
    )

    // Menu me pehle iOS style wale dikhte hain
    val MENU_ORDER = listOf(17, 18, 19, 20, 21, 22, 11, 13, 14, 15, 16, 0, 3, 4, 7)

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
        val art: Bitmap? = when (index) {
            0 -> WallArt.nebulaStatic(ww, hh)
            1 -> WallArt.moonStatic(ww, hh)
            2 -> WallArt.earthStatic(ww, hh)
            3 -> WallArt.ribbonStatic(ww, hh, false)
            4 -> WallArt.ribbonStatic(ww, hh, true)
            8 -> WallArt.satinStatic(ww, hh, 0)
            9 -> WallArt.satinStatic(ww, hh, 1)
            10 -> WallArt.satinStatic(ww, hh, 2)
            11 -> WallArt.satinStatic(ww, hh, 3)
            12 -> WallArt.satinStatic(ww, hh, 4)
            13 -> WallArt.satinStatic(ww, hh, 5)
            14 -> WallArt.satinStatic(ww, hh, 6)
            15 -> WallArt.satinStatic(ww, hh, 7)
            16 -> WallArt.satinStatic(ww, hh, 8)
            17 -> WallArt.marbleStatic(ww, hh, 0)
            18 -> WallArt.marbleStatic(ww, hh, 1)
            19 -> WallArt.marbleStatic(ww, hh, 2)
            20 -> WallArt.pulseStatic(ww, hh)
            21 -> WallArt.topoStatic(ww, hh, false)
            22 -> WallArt.topoStatic(ww, hh, true)
            else -> null
        }
        if (art != null) {
            grain(art, if (index == 4 || index == 12) 1 else 2)
            return art
        }
        val bmp = Bitmap.createBitmap(ww, hh, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val fw = ww.toFloat()
        val fh = hh.toFloat()
        var amount = 2
        when (index) {
            5 -> { // Deep Ocean
                fillBg(c, ww, hh, 0xFF02060E.toInt(), 0xFF000000.toInt())
                blob(c, fw * 0.8f, fh * 0.18f, fw * 0.9f, 0x0A84FF, 120)
                blob(c, fw * 0.2f, fh * 0.75f, fw * 1.0f, 0x00C7BE, 120)
                blob(c, fw * 0.6f, fh * 0.98f, fw * 0.8f, 0x0A4DA8, 170)
            }
            6 -> { // Aurora Night
                fillBg(c, ww, hh, 0xFF000000.toInt(), 0xFF020805.toInt())
                blob(c, fw * 0.3f, fh * 0.30f, fw * 0.85f, 0x30D158, 105)
                blob(c, fw * 0.75f, fh * 0.45f, fw * 0.8f, 0x64D2FF, 85)
                blob(c, fw * 0.45f, fh * 0.68f, fw * 0.9f, 0xBF5AF2, 95)
                blob(c, fw * 0.9f, fh * 0.85f, fw * 0.6f, 0x30D158, 70)
            }
            7 -> { // Graphite Waves
                fillBg(c, ww, hh, 0xFF050506.toInt(), 0xFF0E0E10.toInt())
                wave(c, ww, hh, fh * 0.60f, fh * 0.045f, 1.2f, 0.4f, 0x4A4A52, 0x0A0A0C, 190, 255)
                wave(c, ww, hh, fh * 0.70f, fh * 0.050f, 1.0f, 2.1f, 0x5E5E68, 0x0C0C0E, 190, 255)
                wave(c, ww, hh, fh * 0.80f, fh * 0.045f, 1.4f, 3.6f, 0x74747F, 0x0E0E10, 190, 255)
                wave(c, ww, hh, fh * 0.90f, fh * 0.040f, 1.1f, 5.0f, 0x8A8A96, 0x101012, 200, 255)
            }
            else -> {
                fillBg(c, ww, hh, 0xFF000000.toInt(), 0xFF05060F.toInt())
            }
        }
        grain(bmp, amount)
        return bmp
    }
}
