package com.iphone.launcher

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Shader
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

// Asli (detail wale) wallpapers: Nebula, Moon, Earth, Silk Ribbon. Static aur live dono yahin se bante hain.
object WallArt {
    // Live menu me sirf ye dikhte hain (index): Silk Ribbon, Deep Space, Midnight
    val LIVE_MENU = listOf(0, 1, 5)
    val LIVE_NAMES = listOf(
        "Silk Ribbon Live", "Deep Space Live", "Silver Ribbon Live (light)",
        "Bloom Live (iOS style)", "Sunset Live (iOS style)", "Midnight Live (iOS style)"
    )

    // ---------- noise ----------
    private fun hash(ix: Int, iy: Int, seed: Int): Float {
        var n = ix * 374761393 + iy * 668265263 + seed * 1442695041
        n = (n xor (n ushr 13)) * 1274126177
        n = n xor (n ushr 16)
        return (n and 0xFFFFFF) / 16777216f
    }

    private fun vnoise(x: Float, y: Float, seed: Int): Float {
        val xf = floor(x)
        val yf = floor(y)
        val ix = xf.toInt()
        val iy = yf.toInt()
        var fx = x - xf
        var fy = y - yf
        fx = fx * fx * (3f - 2f * fx)
        fy = fy * fy * (3f - 2f * fy)
        val a = hash(ix, iy, seed)
        val b = hash(ix + 1, iy, seed)
        val c = hash(ix, iy + 1, seed)
        val d = hash(ix + 1, iy + 1, seed)
        return a + (b - a) * fx + (c - a) * fy + (a - b - c + d) * fx * fy
    }

    private fun fbm(x: Float, y: Float, seed: Int, oct: Int): Float {
        var s = 0f
        var amp = 0.5f
        var f = 1f
        for (i in 0 until oct) {
            s += amp * vnoise(x * f, y * f, seed + i * 17)
            f *= 2f
            amp *= 0.5f
        }
        return s
    }

    private fun smooth(a: Float, b: Float, x: Float): Float {
        val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun pack(r: Float, g: Float, b: Float): Int {
        val ri = r.toInt().coerceIn(0, 255)
        val gi = g.toInt().coerceIn(0, 255)
        val bi = b.toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (ri shl 16) or (gi shl 8) or bi
    }

    private fun toBitmap(px: IntArray, lw: Int, lh: Int): Bitmap =
        Bitmap.createBitmap(px, lw, lh, Bitmap.Config.ARGB_8888)

    private fun upscale(small: Bitmap, w: Int, h: Int): Bitmap {
        var big = Bitmap.createScaledBitmap(small, w, h, true)
        if (big !== small) small.recycle()
        if (!big.isMutable) big = big.copy(Bitmap.Config.ARGB_8888, true)
        return big
    }

    // ---------- Nebula ----------
    private fun nebCh(n: Float, p: Float, te: Float, m: Float, t1: Float, t2: Float, t3: Float, ym: Float): Float {
        var col = n + (p - n) * t1
        col += (te - col) * (t2 * 0.55f * t1)
        col += (m - col) * t3 * 0.7f
        return n + (col - n) * ym
    }

    fun nebulaSmall(lw: Int, lh: Int): Bitmap {
        val px = IntArray(lw * lh)
        for (y in 0 until lh) {
            val fy = y.toFloat() / lh
            val v = fy * 4.2f
            val ym = 0.35f + 0.65f * smooth(0f, 0.7f, fy)
            for (x in 0 until lw) {
                val u = x.toFloat() / lw * 2.2f
                val qx = fbm(u, v, 1, 5)
                val qy = fbm(u + 5.2f, v + 1.3f, 2, 5)
                val rx = fbm(u + 3f * qx + 1.7f, v + 3f * qy + 9.2f, 3, 5)
                val ry = fbm(u + 3f * qx + 8.3f, v + 3f * qy + 2.8f, 4, 5)
                val f = fbm(u + 3f * rx, v + 3f * ry, 5, 5)
                val t1 = smooth(0.30f, 0.75f, f)
                val t2 = smooth(0.45f, 0.85f, rx)
                val t3 = smooth(0.55f, 0.95f, ry * f * 1.6f)
                val r = nebCh(4f, 92f, 40f, 220f, t1, t2, t3, ym)
                val g = nebCh(5f, 40f, 150f, 70f, t1, t2, t3, ym)
                val b = nebCh(18f, 190f, 230f, 170f, t1, t2, t3, ym)
                px[y * lw + x] = pack(r, g, b)
            }
        }
        return toBitmap(px, lw, lh)
    }

    // ---------- Moon ----------
    private fun moonSmall(lw: Int, lh: Int): Bitmap {
        val cx = lw * 0.5f
        val cy = lh * 0.80f
        val rad0 = lw * 0.78f
        val cr = FloatArray(lw * lh)
        val rnd = Random(9)
        for (k in 0 until 260) {
            val a = rnd.nextFloat() * 2f * PI.toFloat()
            val d = sqrt(rnd.nextFloat()) * 0.97f
            val x0 = d * cos(a)
            val y0 = d * sin(a)
            val rad = 0.012f + 0.07f * rnd.nextFloat().pow(2.2f)
            val pxr = rad * rad0
            val mx = cx + x0 * rad0
            val my = cy + y0 * rad0
            val ext = pxr * 2.6f
            val xa = max(0, (mx - ext).toInt())
            val xb = min(lw - 1, (mx + ext).toInt())
            val ya = max(0, (my - ext).toInt())
            val yb = min(lh - 1, (my + ext).toInt())
            for (yy in ya..yb) {
                for (xx in xa..xb) {
                    val ddx = xx - mx
                    val ddy = yy - my
                    val dd = sqrt(ddx * ddx + ddy * ddy) / pxr
                    val bowl = if (dd < 1.3f) -0.5f * exp(-dd * dd * 1.2f) else 0f
                    val rim = 0.35f * exp(-((dd - 1f) * (dd - 1f)) * 14f)
                    cr[yy * lw + xx] += bowl + rim
                }
            }
        }
        val lx = -0.5513f
        val ly = -0.4511f
        val lz = 0.7018f
        val px = IntArray(lw * lh)
        for (y in 0 until lh) {
            val t = y.toFloat() / lh
            val bgR = 2f + 6f * t
            val bgG = 3f + 9f * t
            val bgB = 10f + 20f * t
            for (x in 0 until lw) {
                val dx = (x - cx) / rad0
                val dy = (y - cy) / rad0
                val r2 = dx * dx + dy * dy
                val d = sqrt(r2)
                if (d >= 1f) {
                    val gl = exp(-(d - 1f) * 9f) * 0.55f
                    px[y * lw + x] = pack(bgR + 90f * gl, bgG + 120f * gl, bgB + 190f * gl)
                } else {
                    val nz = sqrt(1f - r2)
                    val tex = fbm(dx * 3f + 7f, dy * 3f + 3f, 11, 5)
                    val mare = smooth(0.45f, 0.62f, fbm(dx * 1.6f + 2f, dy * 1.6f + 9f, 21, 4))
                    val alb = (0.62f + 0.25f * tex - 0.30f * mare + 0.28f * cr[y * lw + x]).coerceIn(0f, 1f)
                    val lam = (dx * lx + dy * ly + nz * lz).coerceIn(0f, 1f).pow(0.9f)
                    val shade = alb * lam
                    val edge = smooth(1f, 0.985f, d)
                    val dark = 1f - lam
                    px[y * lw + x] = pack(
                        shade * 238f * edge + bgR * (1f - edge) + dark * 6f,
                        shade * 236f * edge + bgG * (1f - edge) + dark * 9f,
                        shade * 228f * edge + bgB * (1f - edge) + dark * 20f
                    )
                }
            }
        }
        return toBitmap(px, lw, lh)
    }

    // ---------- Earth ----------
    private fun earthSmall(lw: Int, lh: Int): Bitmap {
        val cx = lw * 0.62f
        val cy = lh * 1.28f
        val rr = lw * 1.25f
        val px = IntArray(lw * lh)
        for (y in 0 until lh) {
            val t = y.toFloat() / lh
            val bgR = 1f + 3f * t
            val bgG = 2f + 6f * t
            val bgB = 7f + 15f * t
            for (x in 0 until lw) {
                val dx = x - cx
                val dy = y - cy
                val d = sqrt(dx * dx + dy * dy) / rr
                if (d >= 1f) {
                    val out = d - 1f
                    val g1 = exp(-out * 34f) * 1.2f
                    val g2 = exp(-out * 8f) * 0.6f
                    px[y * lw + x] = pack(
                        bgR + 60f * g1 + 20f * g2,
                        bgG + 150f * g1 + 60f * g2,
                        bgB + 255f * g1 + 150f * g2
                    )
                } else {
                    val u = x.toFloat() / lw * 3f
                    val v = y.toFloat() / lh * 3f
                    val land = smooth(0.50f, 0.57f, fbm(u * 1.2f + 4f, v * 1.2f + 2f, 31, 5))
                    val cloud = smooth(0.48f, 0.78f, fbm(u * 2.4f + 9f, v * 2.4f + 5f, 41, 5))
                    val depth = ((1f - d) / 0.16f).coerceIn(0f, 1f)
                    val sun = ((x.toFloat() / lw - 0.15f) * 1.3f).coerceIn(0f, 1f)
                    var sr = 8f * (1f - land) + 22f * land
                    var sg = 30f * (1f - land) + 40f * land
                    var sb = 78f * (1f - land) + 36f * land
                    val lit = (0.25f + 0.9f * sun) * (0.55f + 0.45f * (1f - depth))
                    sr *= lit
                    sg *= lit
                    sb *= lit
                    val rim = exp(-(1f - d) * 40f) * (0.5f + 0.8f * sun)
                    sr += 100f * rim
                    sg += 180f * rim
                    sb += 255f * rim
                    val cl = cloud * (0.25f + 0.9f * sun) * (0.5f + 0.5f * (1f - depth))
                    sr += 60f * cl
                    sg += 75f * cl
                    sb += 105f * cl
                    if (hash(x, y, 4) > 0.955f) {
                        val city = smooth(0.60f, 0.78f, fbm(u * 6f + 1f, v * 6f + 8f, 51, 4)) * land
                        val lights = city * (1f - cloud * 0.8f) * smooth(0.05f, 0.3f, depth) * (1f - sun) * 3.2f
                        sr += 255f * lights
                        sg += 195f * lights
                        sb += 100f * lights
                    }
                    px[y * lw + x] = pack(sr, sg, sb)
                }
            }
        }
        return toBitmap(px, lw, lh)
    }

    // ---------- iOS style smooth satin gradients ----------
    class SatinP(
        val seed: Int, val o: Float, val warp: Float, val wm: Float, val bump: Float, val shin: Float,
        val spec: Float, val amb: Float, val dif: Float, val hn: Float,
        val waves: Array<FloatArray>, val cf: Float, val ct: Float, val cw: Float, val cp: Float,
        val stops: Array<IntArray>
    )

    // 0 Bloom, 1 Sunset, 2 Aqua, 3 Midnight (dark), 4 Peach (light)
    val SATIN: Array<SatinP> = arrayOf(
        SatinP(3, 1.0f, 0.6f, 1.2f, 0.09f, 14f, 0.30f, 0.62f, 0.55f, 1.6f,
            arrayOf(floatArrayOf(0.9f, 2.6f, 1.0f, 0.3f), floatArrayOf(0.55f, 4.2f, 2.0f, 1.7f), floatArrayOf(0.25f, 6.5f, 0.5f, 4.0f)),
            2.3f, 1.15f, 1.0f, 0.6f,
            arrayOf(intArrayOf(14, 20, 110), intArrayOf(60, 70, 215), intArrayOf(140, 100, 235), intArrayOf(235, 120, 200), intArrayOf(255, 175, 150))),
        SatinP(7, 2.3f, 0.6f, 1.2f, 0.09f, 16f, 0.30f, 0.60f, 0.55f, 1.6f,
            arrayOf(floatArrayOf(0.9f, 2.4f, 1.2f, 0.9f), floatArrayOf(0.55f, 4.0f, 2.6f, 2.7f), floatArrayOf(0.25f, 6.2f, 0.2f, 1.0f)),
            2.2f, 0.7f, 1.0f, 2.0f,
            arrayOf(intArrayOf(40, 10, 80), intArrayOf(140, 30, 160), intArrayOf(235, 60, 130), intArrayOf(255, 125, 80), intArrayOf(255, 195, 125))),
        SatinP(11, 4.1f, 0.6f, 1.2f, 0.09f, 16f, 0.30f, 0.62f, 0.55f, 1.6f,
            arrayOf(floatArrayOf(0.9f, 2.5f, 0.8f, 2.0f), floatArrayOf(0.55f, 4.1f, 2.1f, 0.4f), floatArrayOf(0.25f, 6.4f, 1.0f, 3.3f)),
            2.4f, 1.3f, 1.0f, 1.2f,
            arrayOf(intArrayOf(5, 35, 90), intArrayOf(10, 115, 185), intArrayOf(50, 190, 210), intArrayOf(130, 150, 245), intArrayOf(195, 135, 245))),
        SatinP(5, 6.2f, 0.6f, 1.2f, 0.09f, 18f, 0.20f, 0.30f, 0.80f, 1.6f,
            arrayOf(floatArrayOf(0.9f, 2.5f, 1.0f, 0.6f), floatArrayOf(0.55f, 4.2f, 2.4f, 2.2f), floatArrayOf(0.25f, 6.3f, 0.3f, 3.5f)),
            2.2f, 0.95f, 1.0f, 0.3f,
            arrayOf(intArrayOf(2, 2, 12), intArrayOf(20, 18, 85), intArrayOf(85, 50, 200), intArrayOf(195, 80, 205), intArrayOf(255, 135, 155))),
        SatinP(9, 3.3f, 0.6f, 1.2f, 0.07f, 14f, 0.06f, 0.85f, 0.25f, 1.6f,
            arrayOf(floatArrayOf(0.9f, 2.8f, 1.1f, 0.5f), floatArrayOf(0.55f, 4.8f, 2.3f, 2.0f), floatArrayOf(0.25f, 7.2f, 0.4f, 3.1f)),
            2.2f, 1.0f, 1.0f, 1.0f,
            arrayOf(intArrayOf(205, 215, 255), intArrayOf(235, 205, 250), intArrayOf(255, 200, 225), intArrayOf(255, 215, 200), intArrayOf(255, 235, 205))),
        // 5 Violet Noir
        SatinP(21, 11.3f, 0.6f, 1.2f, 0.09f, 18f, 0.20f, 0.30f, 0.80f, 1.6f,
            arrayOf(floatArrayOf(0.9f, 2.6f, 0.9f, 0.8f), floatArrayOf(0.55f, 4.2f, 2.3f, 2.0f), floatArrayOf(0.25f, 6.4f, 0.4f, 3.0f)),
            2.2f, 1.0f, 1.0f, 0.9f,
            arrayOf(intArrayOf(2, 1, 6), intArrayOf(24, 10, 52), intArrayOf(72, 32, 135), intArrayOf(142, 72, 205), intArrayOf(215, 155, 245))),
        // 6 Graphite Titanium
        SatinP(23, 12.9f, 0.6f, 1.2f, 0.09f, 18f, 0.28f, 0.34f, 0.80f, 1.6f,
            arrayOf(floatArrayOf(0.9f, 2.5f, 1.2f, 1.4f), floatArrayOf(0.55f, 4.0f, 2.4f, 0.3f), floatArrayOf(0.25f, 6.2f, 0.2f, 2.2f)),
            2.2f, 0.8f, 1.0f, 2.1f,
            arrayOf(intArrayOf(2, 2, 3), intArrayOf(18, 19, 24), intArrayOf(48, 51, 60), intArrayOf(104, 108, 120), intArrayOf(178, 183, 198))),
        // 7 Forest Night
        SatinP(27, 14.1f, 0.6f, 1.2f, 0.09f, 18f, 0.20f, 0.26f, 0.80f, 1.6f,
            arrayOf(floatArrayOf(0.9f, 2.7f, 0.5f, 2.6f), floatArrayOf(0.55f, 4.4f, 2.0f, 1.4f), floatArrayOf(0.25f, 6.5f, 1.1f, 0.2f)),
            2.3f, 1.4f, 1.0f, 0.4f,
            arrayOf(intArrayOf(1, 4, 3), intArrayOf(4, 22, 18), intArrayOf(10, 60, 46), intArrayOf(40, 120, 88), intArrayOf(130, 190, 150))),
        // 8 Rose Noir
        SatinP(31, 15.7f, 0.6f, 1.2f, 0.09f, 18f, 0.20f, 0.30f, 0.80f, 1.6f,
            arrayOf(floatArrayOf(0.9f, 2.6f, 1.1f, 0.1f), floatArrayOf(0.55f, 4.3f, 2.6f, 1.9f), floatArrayOf(0.25f, 6.3f, 0.6f, 3.4f)),
            2.2f, 0.5f, 1.0f, 1.7f,
            arrayOf(intArrayOf(4, 1, 4), intArrayOf(40, 8, 38), intArrayOf(112, 24, 82), intArrayOf(212, 72, 122), intArrayOf(255, 172, 192)))
    )

    private val SAT_TM = floatArrayOf(1f, -1f, 2f)

    private fun satinH(p: SatinP, u: Float, v: Float, t: Float, wc: FloatArray, ws: FloatArray, out: FloatArray): Float {
        val wv = fbm(u * 1.2f + p.o, v * 1.2f + p.o * 0.7f, p.seed, 3) * p.warp
        out[0] = wv
        var h = 0f
        for (k in p.waves.indices) {
            val w = p.waves[k]
            h += w[0] * sin(w[1] * (u * wc[k] + v * ws[k]) + wv * p.wm + w[3] + t * SAT_TM[k])
        }
        return h
    }

    // lw x lh chhota (smooth) image; t = 0..2pi (live me badalta hai, static me 0)
    fun satinPixels(lw: Int, lh: Int, p: SatinP, t: Float): IntArray {
        val px = IntArray(lw * lh)
        val nw = p.waves.size
        val wc = FloatArray(nw)
        val ws = FloatArray(nw)
        for (k in 0 until nw) {
            wc[k] = cos(p.waves[k][2])
            ws[k] = sin(p.waves[k][2])
        }
        val e = 0.004f
        val out = FloatArray(1)
        val lx = -0.4511f
        val ly = -0.5514f
        val lz = 0.7018f
        val hx0 = -0.2445f
        val hy0 = -0.2989f
        val hz0 = 0.9224f
        val cct = cos(p.ct)
        val sct = sin(p.ct)
        val n = p.stops.size
        val fw = lw.toFloat()
        for (y in 0 until lh) {
            val v = y / fw
            val vy = y.toFloat() / lh - 0.5f
            for (x in 0 until lw) {
                val u = x / fw
                val h = satinH(p, u, v, t, wc, ws, out)
                val wv = out[0]
                val hxv = satinH(p, u + e, v, t, wc, ws, out)
                val hyv = satinH(p, u, v + e, t, wc, ws, out)
                val dx = (hxv - h) / e
                val dy = (hyv - h) / e
                val nxr = -dx * p.bump
                val nyr = -dy * p.bump
                val inv = 1f / sqrt(nxr * nxr + nyr * nyr + 1f)
                val nx = nxr * inv
                val ny = nyr * inv
                val nz = inv
                val diff = (nx * lx + ny * ly + nz * lz).coerceIn(0f, 1f)
                val sp = (nx * hx0 + ny * hy0 + nz * hz0).coerceIn(0f, 1f).pow(p.shin)
                val sv = 0.5f + 0.5f * sin(p.cf * (u * cct + v * sct) + wv * p.cw + p.cp + t)
                val sc = (sv * 0.75f + 0.25f * (0.5f + 0.5f * h / p.hn)).coerceIn(0f, 1f)
                val pos = sc * (n - 1)
                val i = min(pos.toInt(), n - 2)
                var f = pos - i
                f = f * f * (3f - 2f * f)
                val a = p.stops[i]
                val b = p.stops[i + 1]
                val lit = p.amb + p.dif * diff
                val vg = 1f - 0.35f * ((u - 0.5f) * (u - 0.5f) * 2f + vy * vy * 1.4f)
                val sa = sp * p.spec * 255f
                val r = ((a[0] * (1f - f) + b[0] * f) * lit + sa) * vg
                val g = ((a[1] * (1f - f) + b[1] * f) * lit + sa) * vg
                val bl = ((a[2] * (1f - f) + b[2] * f) * lit + sa) * vg
                px[y * lw + x] = pack(r, g, bl)
            }
        }
        return px
    }

    fun satinStatic(w: Int, h: Int, index: Int): Bitmap {
        val p = SATIN[index.coerceIn(0, SATIN.size - 1)]
        val lw = w / 4
        val lh = h / 4
        return upscale(toBitmap(satinPixels(lw, lh, p, 0f), lw, lh), w, h)
    }

    // ---------- Design wallpapers: Marble, Topo, Pulse ----------
    private fun vignette(u: Float, v: Float, vy: Float): Float {
        // u, vy = 0..1 screen position; v unused (same pattern as prototype)
        return 1f - 0.45f * ((u - 0.5f) * (u - 0.5f) * 2f + (vy - 0.5f) * (vy - 0.5f) * 1.3f)
    }

    // col = vein ka rang, bg0/bg1 = upar/neeche ka kaala
    fun marbleSmall(lw: Int, lh: Int, col: IntArray, seed: Int, bg0: IntArray, bg1: IntArray): Bitmap {
        val px = IntArray(lw * lh)
        val fw = lw.toFloat()
        for (y in 0 until lh) {
            val v = y / fw
            val vy = y.toFloat() / lh
            for (x in 0 until lw) {
                val u = x / fw
                val q = fbm(u * 1.3f, v * 1.3f, seed, 4)
                val r = fbm(u * 2.0f + q * 2.2f + 3.1f, v * 2.0f + q * 2.2f + 1.7f, seed + 1, 5)
                val f = sin((u * 2.2f + v * 1.1f) * 3.0f + r * 9.0f)
                val vein = exp(-(abs(f) * 9.0f).pow(1.4f))
                val f2 = sin((u * 1.5f - v * 2.0f) * 3.5f + r * 11.0f + 2.0f)
                val vein2 = exp(-(abs(f2) * 14.0f).pow(1.4f)) * 0.45f
                val glow = exp(-abs(f) * 2.2f) * 0.10f * 0.5f
                val k = vein + vein2 + glow
                val vg = vignette(u, v, vy)
                val rr = (bg0[0] * (1f - vy) + bg1[0] * vy + col[0] * k) * vg
                val gg = (bg0[1] * (1f - vy) + bg1[1] * vy + col[1] * k) * vg
                val bb = (bg0[2] * (1f - vy) + bg1[2] * vy + col[2] * k) * vg
                px[y * lw + x] = pack(rr, gg, bb)
            }
        }
        return toBitmap(px, lw, lh)
    }

    private fun topoH(u: Float, v: Float, seed: Int): Float = fbm(u * 1.5f + 2f, v * 1.5f + 5f, seed, 5)

    fun topoSmall(lw: Int, lh: Int, seed: Int, c1: IntArray, c2: IntArray): Bitmap {
        val px = IntArray(lw * lh)
        val fw = lw.toFloat()
        val e = 1f / fw
        val levels = 22f
        for (y in 0 until lh) {
            val v = y / fw
            val vy = y.toFloat() / lh
            for (x in 0 until lw) {
                val u = x / fw
                val hh = topoH(u, v, seed)
                val hx = (topoH(u + e, v, seed) - hh) / e
                val hy = (topoH(u, v + e, seed) - hh) / e
                val g = sqrt(hx * hx + hy * hy) + 1e-6f
                val sc = hh * levels
                val fr = sc - floor(sc)
                val dmin = min(fr, 1f - fr)
                val d = dmin / (g * levels / fw)
                var line = (1.5f - d / 0.9f).coerceIn(0f, 1f)
                val major = (floor(sc + 0.5f).toInt() % 5) == 0
                line *= if (major) 1f else 0.5f
                val t = ((hh - 0.25f) / 0.5f).coerceIn(0f, 1f)
                val vg = vignette(u, v, vy)
                val rr = (3f * (1f - vy) + 8f * vy + line * (c1[0] * (1f - t) + c2[0] * t) * 0.9f) * vg
                val gg = (5f * (1f - vy) + 10f * vy + line * (c1[1] * (1f - t) + c2[1] * t) * 0.9f) * vg
                val bb = (10f * (1f - vy) + 22f * vy + line * (c1[2] * (1f - t) + c2[2] * t) * 0.9f) * vg
                px[y * lw + x] = pack(rr, gg, bb)
            }
        }
        return toBitmap(px, lw, lh)
    }

    // Pulse lines: ek ke upar ek, neeche wali upar wali ko dhakti hai
    fun pulseStatic(w: Int, h: Int): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(0xFF030309.toInt())
        val fw = w.toFloat()
        val fh = h.toFloat()
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        fill.style = Paint.Style.FILL
        fill.color = 0xFF030309.toInt()
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG)
        stroke.style = Paint.Style.STROKE
        stroke.strokeWidth = fw / 270f
        stroke.strokeJoin = Paint.Join.ROUND
        val rows = 58
        val pts = 220
        val y0 = fh * 0.14f
        val y1 = fh * 0.90f
        val cs = floatArrayOf(0.30f, 0.52f, 0.70f)
        val ws = floatArrayOf(0.07f, 0.05f, 0.08f)
        val amps = floatArrayOf(1.0f, 1.4f, 0.9f)
        val path = Path()
        val fillPath = Path()
        val pi = PI.toFloat()
        for (i in 0 until rows) {
            val k = i / (rows - 1f)
            val yb = y0 + (y1 - y0) * k
            val amp = fh * 0.075f * (0.35f + 0.65f * max(0f, sin(k * pi)))
            path.reset()
            for (j in 0..pts) {
                val uu = j.toFloat() / pts
                var bump = 0f
                for (m in 0 until 3) {
                    val cc = cs[m] + 0.05f * sin(k * 6f + m * 2f)
                    val z = (uu - cc) / ws[m]
                    bump += amps[m] * exp(-z * z)
                }
                val n = vnoise(uu * 18f + i * 3.1f, i * 0.7f, 3) - 0.5f
                val y = yb - amp * bump * (0.8f + n) + fh * 0.004f * n
                val x = uu * fw
                if (j == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            fillPath.set(path)
            fillPath.lineTo(fw, fh)
            fillPath.lineTo(0f, fh)
            fillPath.close()
            c.drawPath(fillPath, fill)
            val r: Float
            val g: Float
            val b: Float
            if (k < 0.5f) {
                val t = k / 0.5f
                r = 90f + (220f - 90f) * t
                g = 110f + (90f - 110f) * t
                b = 255f + (230f - 255f) * t
            } else {
                val t = (k - 0.5f) / 0.5f
                r = 220f + (255f - 220f) * t
                g = 90f + (180f - 90f) * t
                b = 230f + (120f - 230f) * t
            }
            stroke.color = pack(r, g, b)
            c.drawPath(path, stroke)
        }
        return bmp
    }

    fun marbleStatic(w: Int, h: Int, kind: Int): Bitmap {
        val lw = w / 2
        val lh = h / 2
        val small = when (kind) {
            0 -> marbleSmall(lw, lh, intArrayOf(255, 205, 120), 4, intArrayOf(4, 4, 6), intArrayOf(14, 13, 18))
            1 -> marbleSmall(lw, lh, intArrayOf(190, 200, 225), 7, intArrayOf(3, 4, 8), intArrayOf(12, 14, 22))
            else -> marbleSmall(lw, lh, intArrayOf(150, 120, 255), 11, intArrayOf(4, 3, 8), intArrayOf(12, 10, 24))
        }
        return upscale(small, w, h)
    }

    fun topoStatic(w: Int, h: Int, ember: Boolean): Bitmap {
        val lw = w / 2
        val lh = h / 2
        val small = if (ember) {
            topoSmall(lw, lh, 8, intArrayOf(255, 150, 90), intArrayOf(255, 70, 140))
        } else {
            topoSmall(lw, lh, 6, intArrayOf(60, 200, 190), intArrayOf(150, 100, 255))
        }
        return upscale(small, w, h)
    }

    // ---------- Stars ----------
    private fun addStars(c: Canvas, w: Int, h: Int, count: Int, seed: Int, skipTop: Float, skipCx: Float, skipCy: Float, skipR: Float) {
        val rnd = Random(seed.toLong())
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val s = w / 1080f
        for (i in 0 until count) {
            val x = rnd.nextFloat() * w
            val y = rnd.nextFloat() * h
            val b = rnd.nextFloat().pow(2.5f)
            if (skipR > 0f) {
                val dx = x - skipCx
                val dy = y - skipCy
                if (sqrt(dx * dx + dy * dy) < skipR) continue
            }
            if (y > skipTop && skipTop > 0f) continue
            p.color = ((60 + (190f * b).toInt()) shl 24) or 0x00FFFFFF
            c.drawCircle(x, y, (0.6f + 1.1f * b) * s * 1.2f, p)
        }
        for (i in 0 until 22) {
            val x = 20f + rnd.nextFloat() * (w - 40f)
            val y = 20f + rnd.nextFloat() * (h - 40f)
            if (skipR > 0f) {
                val dx = x - skipCx
                val dy = y - skipCy
                if (sqrt(dx * dx + dy * dy) < skipR) continue
            }
            if (y > skipTop && skipTop > 0f) continue
            val r = (6f + rnd.nextFloat() * 6f) * s * 1.6f
            val gp = Paint(Paint.ANTI_ALIAS_FLAG)
            gp.shader = RadialGradient(
                x, y, r,
                intArrayOf(0xB0FFFFFF.toInt(), 0x30BFD6FF, 0x00BFD6FF),
                floatArrayOf(0f, 0.35f, 1f),
                Shader.TileMode.CLAMP
            )
            c.drawCircle(x, y, r, gp)
        }
    }

    // ---------- Static wallpapers ----------
    fun nebulaStatic(w: Int, h: Int): Bitmap {
        val big = upscale(nebulaSmall(w / 4, h / 4), w, h)
        addStars(Canvas(big), w, h, 900, 21, 0f, 0f, 0f, 0f)
        return big
    }

    fun moonStatic(w: Int, h: Int): Bitmap {
        val big = upscale(moonSmall(w / 2, h / 2), w, h)
        addStars(Canvas(big), w, h, 700, 22, h * 0.70f, w * 0.5f, h * 0.80f, w * 0.80f)
        return big
    }

    fun earthStatic(w: Int, h: Int): Bitmap {
        val big = upscale(earthSmall(w / 2, h / 2), w, h)
        addStars(Canvas(big), w, h, 900, 23, h * 0.62f, 0f, 0f, 0f)
        return big
    }

    fun ribbonStatic(w: Int, h: Int, light: Boolean): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(if (light) 0xFFECEEF3.toInt() else 0xFF030309.toInt())
        ribbon(c, w, h, 0f, light, Paint(Paint.ANTI_ALIAS_FLAG), Path())
        return bmp
    }

    // ---------- Live ke liye halka ribbon (kam lines, drawLines: GPU par tez) ----------
    private val liveBuf = FloatArray(72 * 4)
    private val livePts = FloatArray(73 * 2)

    fun ribbonLive(c: Canvas, w: Int, h: Int, t: Float, light: Boolean, paint: Paint) {
        val fw = w.toFloat()
        val fh = h.toFloat()
        val s = fw / 540f
        val cols = if (light) RIB_LIGHT else RIB_DARK
        val n = 44
        val seg = 72
        val pi = PI.toFloat()
        val twoPi = 2f * pi
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.xfermode = if (light) null else ADD_MODE
        for (i in 0 until n) {
            val k = i / (n - 1f)
            val ph = k * 1.7f
            for (j in 0..seg) {
                val u = -0.05f + 1.10f * j / seg
                val uc = u.coerceIn(0f, 1f)
                val env = max(0f, sin(uc * pi)).pow(0.6f)
                livePts[j * 2] = u * fw
                livePts[j * 2 + 1] = fh * 0.60f +
                    fh * 0.17f * sin(u * twoPi * 0.85f + ph + 0.5f + t) * (0.5f + 0.5f * env) +
                    fh * 0.07f * sin(u * twoPi * 1.7f + ph * 2f + 1.3f + 2f * t) * (0.35f + 0.65f * k) +
                    (k - 0.5f) * fh * 0.20f * (0.15f + env)
            }
            for (j in 0 until seg) {
                liveBuf[j * 4] = livePts[j * 2]
                liveBuf[j * 4 + 1] = livePts[j * 2 + 1]
                liveBuf[j * 4 + 2] = livePts[j * 2 + 2]
                liveBuf[j * 4 + 3] = livePts[j * 2 + 3]
            }
            val c0 = k * (cols.size - 1)
            val jj = min(c0.toInt(), cols.size - 2)
            val f = c0 - jj
            val r = (cols[jj][0] * (1f - f) + cols[jj + 1][0] * f).toInt()
            val g = (cols[jj][1] * (1f - f) + cols[jj + 1][1] * f).toInt()
            val b = (cols[jj][2] * (1f - f) + cols[jj + 1][2] * f).toInt()
            val a = 0.32f + 0.45f * max(0f, sin(k * pi))
            val rgb = (r shl 16) or (g shl 8) or b
            if (i % 4 == 0) {
                paint.strokeWidth = (if (light) 9f else 11f) * s
                val ga = if (light) 0.06f else 0.16f
                paint.color = (((a * ga * 255f).toInt().coerceIn(1, 255)) shl 24) or rgb
                c.drawLines(liveBuf, 0, seg * 4, paint)
            }
            paint.strokeWidth = 1.9f * s
            val ma = if (light) 0.75f else 1f
            paint.color = (((a * ma * 255f).toInt().coerceIn(1, 255)) shl 24) or rgb
            c.drawLines(liveBuf, 0, seg * 4, paint)
        }
        paint.xfermode = null
    }

    // ---------- Silk Ribbon (static + live dono) ----------
    private val RIB_DARK = arrayOf(
        intArrayOf(60, 110, 255), intArrayOf(120, 80, 255), intArrayOf(225, 80, 205), intArrayOf(255, 130, 110)
    )
    private val RIB_LIGHT = arrayOf(
        intArrayOf(95, 102, 118), intArrayOf(120, 126, 140), intArrayOf(150, 156, 168), intArrayOf(88, 94, 110)
    )
    private val ADD_MODE = PorterDuffXfermode(PorterDuff.Mode.ADD)

    fun ribbon(c: Canvas, w: Int, h: Int, t: Float, light: Boolean, paint: Paint, path: Path) {
        val fw = w.toFloat()
        val fh = h.toFloat()
        val s = fw / 540f
        val cols = if (light) RIB_LIGHT else RIB_DARK
        val n = 70
        val pts = 160
        val pi = PI.toFloat()
        val twoPi = 2f * pi
        paint.style = Paint.Style.STROKE
        paint.strokeJoin = Paint.Join.ROUND
        paint.strokeCap = Paint.Cap.ROUND
        paint.xfermode = if (light) null else ADD_MODE
        for (i in 0 until n) {
            val k = i / (n - 1f)
            val ph = k * 1.7f
            path.reset()
            for (j in 0..pts) {
                val u = -0.05f + 1.10f * j / pts
                val uc = u.coerceIn(0f, 1f)
                val env = max(0f, sin(uc * pi)).pow(0.6f)
                val y = fh * 0.60f +
                    fh * 0.17f * sin(u * twoPi * 0.85f + ph + 0.5f + t) * (0.5f + 0.5f * env) +
                    fh * 0.07f * sin(u * twoPi * 1.7f + ph * 2f + 1.3f + 2f * t) * (0.35f + 0.65f * k) +
                    (k - 0.5f) * fh * 0.20f * (0.15f + env)
                val x = u * fw
                if (j == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            val c0 = k * (cols.size - 1)
            val jj = min(c0.toInt(), cols.size - 2)
            val f = c0 - jj
            val r = (cols[jj][0] * (1f - f) + cols[jj + 1][0] * f).toInt()
            val g = (cols[jj][1] * (1f - f) + cols[jj + 1][1] * f).toInt()
            val b = (cols[jj][2] * (1f - f) + cols[jj + 1][2] * f).toInt()
            val a = 0.30f + 0.45f * max(0f, sin(k * pi))
            if (!light) {
                paint.strokeWidth = 12f * s
                paint.color = (((a * 0.07f * 255f).toInt().coerceIn(1, 255)) shl 24) or (r shl 16) or (g shl 8) or b
                c.drawPath(path, paint)
                paint.strokeWidth = 1.6f * s
                paint.color = (((a * 255f).toInt().coerceIn(1, 255)) shl 24) or (r shl 16) or (g shl 8) or b
                c.drawPath(path, paint)
            } else {
                paint.strokeWidth = 10f * s
                paint.color = (((a * 0.05f * 255f).toInt().coerceIn(1, 255)) shl 24) or (r shl 16) or (g shl 8) or b
                c.drawPath(path, paint)
                paint.strokeWidth = 1.6f * s
                paint.color = (((a * 0.75f * 255f).toInt().coerceIn(1, 255)) shl 24) or (r shl 16) or (g shl 8) or b
                c.drawPath(path, paint)
            }
        }
        paint.xfermode = null
    }
}
