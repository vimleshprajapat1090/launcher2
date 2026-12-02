package com.iphone.launcher

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// Asli (system) live wallpaper: home aur lock screen dono par chal sakta hai
class LiveWallService : WallpaperService() {

    override fun onCreateEngine(): Engine = WallEngine()

    inner class WallEngine : Engine() {
        private val handler = Handler(Looper.getMainLooper())
        private var visible = false
        private var w = 0
        private var h = 0
        private val startMs = System.currentTimeMillis()
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val path = Path()
        private val frame = object : Runnable {
            override fun run() {
                drawFrame()
                if (visible) handler.postDelayed(this, 33L)
            }
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            w = width
            h = height
            drawFrame()
        }

        override fun onVisibilityChanged(v: Boolean) {
            visible = v
            handler.removeCallbacks(frame)
            if (v) handler.post(frame)
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            visible = false
            handler.removeCallbacks(frame)
            super.onSurfaceDestroyed(holder)
        }

        override fun onDestroy() {
            visible = false
            handler.removeCallbacks(frame)
            super.onDestroy()
        }

        private fun glow(c: Canvas, cx: Float, cy: Float, r: Float, rgb: Int, alpha: Float) {
            val a = (alpha * 255f).toInt().coerceIn(0, 255)
            val m = (a * 0.4f).toInt()
            val base = rgb and 0x00FFFFFF
            paint.shader = RadialGradient(
                cx, cy, r,
                intArrayOf((a shl 24) or base, (m shl 24) or base, base),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
            c.drawCircle(cx, cy, r, paint)
            paint.shader = null
        }

        private fun silk(c: Canvas, t: Float, baseY: Float, amp: Float, k: Int, phase: Float, top: Int, bottom: Int) {
            val fw = w.toFloat()
            val fh = h.toFloat()
            path.reset()
            path.moveTo(0f, fh)
            var x = 0f
            while (x <= fw) {
                val y = baseY + amp * sin((x / fw) * 2f * PI.toFloat() * 1.1f + phase + t * k)
                path.lineTo(x, y)
                x += 12f
            }
            path.lineTo(fw, fh)
            path.close()
            paint.shader = LinearGradient(0f, baseY - amp, 0f, fh, top, bottom, Shader.TileMode.CLAMP)
            c.drawPath(path, paint)
            paint.shader = null
        }

        private fun drawFrame() {
            if (w <= 0 || h <= 0) return
            val holder = surfaceHolder
            var c: Canvas? = null
            try {
                c = holder.lockCanvas()
                if (c != null) paintScene(c)
            } catch (e: Exception) {
            } finally {
                if (c != null) {
                    try {
                        holder.unlockCanvasAndPost(c)
                    } catch (e: Exception) {
                    }
                }
            }
        }

        private fun paintScene(c: Canvas) {
            val kind = getSharedPreferences("launcher", Context.MODE_PRIVATE).getInt("syslive", 1)
            val fw = w.toFloat()
            val fh = h.toFloat()
            val t = (((System.currentTimeMillis() - startMs) % 48000L).toFloat() / 48000f) * 2f * PI.toFloat()
            when (kind) {
                2 -> { // Lava Glow
                    c.drawColor(0xFF050202.toInt())
                    glow(c, fw * (0.50f + 0.20f * sin(t)), fh * (0.92f - 0.05f * cos(t * 2f)), fw * 1.05f, 0xFF4A12, 0.62f)
                    glow(c, fw * (0.20f + 0.10f * cos(t)), fh * (0.80f + 0.08f * sin(t * 2f)), fw * 0.70f, 0xFF2D55, 0.50f)
                    glow(c, fw * (0.82f + 0.08f * sin(t * 2f + 2f)), fh * (0.70f + 0.07f * cos(t)), fw * 0.65f, 0xFF9F0A, 0.40f)
                }
                3 -> { // Silver Flow (light)
                    paint.shader = LinearGradient(0f, 0f, 0f, fh, 0xFFF4F5F7.toInt(), 0xFFB9BDC6.toInt(), Shader.TileMode.CLAMP)
                    c.drawRect(0f, 0f, fw, fh, paint)
                    paint.shader = null
                    silk(c, t, fh * 0.42f, fh * 0.05f, 1, 0.5f, 0xD2FFFFFF.toInt(), 0x78C4C8D0)
                    silk(c, t, fh * 0.56f, fh * 0.055f, 2, 2.4f, 0xBEFFFFFF.toInt(), 0x8CA9AEB8.toInt())
                    silk(c, t, fh * 0.70f, fh * 0.05f, 1, 4.2f, 0xAAEEF0F4.toInt(), 0xAA9298A4.toInt())
                    silk(c, t, fh * 0.84f, fh * 0.045f, 2, 1.1f, 0x96DDE0E6.toInt(), 0xC87F8592.toInt())
                }
                else -> { // Aurora
                    c.drawColor(0xFF000000.toInt())
                    glow(c, fw * (0.30f + 0.12f * sin(t)), fh * (0.30f + 0.06f * cos(t)), fw * 0.9f, 0x30D158, 0.42f)
                    glow(c, fw * (0.75f + 0.10f * cos(t * 2f)), fh * (0.45f + 0.08f * sin(t)), fw * 0.85f, 0x64D2FF, 0.34f)
                    glow(c, fw * (0.45f + 0.15f * sin(t * 2f + 1f)), fh * (0.70f + 0.06f * cos(t * 2f)), fw * 0.95f, 0xBF5AF2, 0.38f)
                }
            }
        }
    }
}
