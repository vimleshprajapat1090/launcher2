package com.iphone.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Build
import android.service.wallpaper.WallpaperService
import android.view.Choreographer
import android.view.SurfaceHolder
import java.util.Random
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// Asli (system) live wallpaper: home aur lock screen dono par chal sakta hai
class LiveWallService : WallpaperService() {

    override fun onCreateEngine(): Engine = WallEngine()

    inner class WallEngine : Engine() {
        private var lastDraw = 0L
        private var visible = false
        private var w = 0
        private var h = 0
        private val startMs = System.currentTimeMillis()
        private val ribPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val bmpPaint = Paint(Paint.FILTER_BITMAP_FLAG)
        private val starPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val dst = RectF()

        @Volatile private var nebula: Bitmap? = null
        @Volatile private var building = false

        // twinkling stars (Deep Space Live)
        private val starCount = 230
        private val sx = FloatArray(starCount)
        private val sy = FloatArray(starCount)
        private val sb = FloatArray(starCount)
        private val sp = FloatArray(starCount)
        private val sk = IntArray(starCount)

        init {
            val r = Random(77)
            for (i in 0 until starCount) {
                sx[i] = -0.06f + r.nextFloat() * 1.12f
                sy[i] = r.nextFloat()
                val q = r.nextFloat()
                sb[i] = 0.25f + 0.75f * q * q
                sp[i] = r.nextFloat() * 6.2831f
                sk[i] = 1 + r.nextInt(6)
            }
        }

        // Choreographer: frame barabar gap par chalte hain (30 fps), jhatka nahi lagta
        private val frame = object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                if (!visible) return
                val nowMs = frameTimeNanos / 1000000L
                if (nowMs - lastDraw >= 28L) {
                    lastDraw = nowMs
                    drawFrame()
                }
                Choreographer.getInstance().postFrameCallback(this)
            }
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            if (width != w || height != h) {
                nebula = null
            }
            w = width
            h = height
            drawFrame()
        }

        override fun onVisibilityChanged(v: Boolean) {
            visible = v
            Choreographer.getInstance().removeFrameCallback(frame)
            if (v) Choreographer.getInstance().postFrameCallback(frame)
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            visible = false
            Choreographer.getInstance().removeFrameCallback(frame)
            super.onSurfaceDestroyed(holder)
        }

        override fun onDestroy() {
            visible = false
            Choreographer.getInstance().removeFrameCallback(frame)
            super.onDestroy()
        }

        private fun lock(holder: SurfaceHolder): Canvas? {
            if (Build.VERSION.SDK_INT >= 26) {
                try {
                    return holder.lockHardwareCanvas()
                } catch (e: Exception) {
                }
            }
            return holder.lockCanvas()
        }

        private fun drawFrame() {
            if (w <= 0 || h <= 0) return
            val holder = surfaceHolder
            var c: Canvas? = null
            try {
                c = lock(holder)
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

        private fun ensureNebula() {
            if (nebula != null || building) return
            building = true
            val ww = w
            val hh = h
            Thread {
                try {
                    nebula = WallArt.nebulaSmall(ww / 5, hh / 5)
                } catch (e: Throwable) {
                } finally {
                    building = false
                }
            }.start()
        }

        private fun paintScene(c: Canvas) {
            val kind = getSharedPreferences("launcher", Context.MODE_PRIVATE).getInt("syslive", 1)
            val fw = w.toFloat()
            val fh = h.toFloat()
            val t = (((System.currentTimeMillis() - startMs) % 24000L).toFloat() / 24000f) * 2f * PI.toFloat()
            when (kind) {
                2 -> deepSpace(c, fw, fh, t)
                3 -> {
                    c.drawColor(0xFFECEEF3.toInt())
                    WallArt.ribbonLive(c, w, h, t, true, ribPaint)
                }
                else -> {
                    c.drawColor(0xFF030309.toInt())
                    WallArt.ribbonLive(c, w, h, t, false, ribPaint)
                }
            }
        }

        private fun deepSpace(c: Canvas, fw: Float, fh: Float, t: Float) {
            c.drawColor(0xFF020208.toInt())
            ensureNebula()
            val drift = sin(t) * 0.025f * fw
            val dy = cos(t) * 0.012f * fh
            val b = nebula
            if (b != null) {
                c.save()
                c.translate(drift, dy)
                c.scale(1.10f, 1.10f, fw / 2f, fh / 2f)
                dst.set(0f, 0f, fw, fh)
                c.drawBitmap(b, null, dst, bmpPaint)
                c.restore()
            }
            val s = fw / 1080f
            for (i in 0 until starCount) {
                val tw = 0.55f + 0.45f * sin(t * sk[i] + sp[i])
                val a = (sb[i] * tw * 255f).toInt().coerceIn(0, 255)
                starPaint.color = (a shl 24) or 0x00FFFFFF
                val x = sx[i] * fw + drift * 1.6f
                val y = sy[i] * fh + dy * 1.6f
                c.drawCircle(x, y, (0.7f + 1.3f * sb[i]) * s * 1.3f, starPaint)
            }
        }
    }
}
