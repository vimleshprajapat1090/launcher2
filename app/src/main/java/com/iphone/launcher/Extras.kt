package com.iphone.launcher

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntSize
import java.io.File
import org.json.JSONObject

class LockAdmin : DeviceAdminReceiver()

fun isLockReady(context: Context): Boolean {
    val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
    return dpm.isAdminActive(ComponentName(context, LockAdmin::class.java))
}

fun requestLockAdmin(context: Context) {
    try {
        val admin = ComponentName(context, LockAdmin::class.java)
        val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
            .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin)
            .putExtra(
                DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                "Double tap se screen lock karne ke liye ye permission chahiye"
            )
        context.startActivity(intent)
    } catch (e: Exception) {
        Toast.makeText(context, "Device admin screen nahi khuli", Toast.LENGTH_SHORT).show()
    }
}

fun lockScreen(context: Context) {
    if (isLockReady(context)) {
        try {
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
            dpm.lockNow()
        } catch (e: Exception) {
        }
    } else {
        requestLockAdmin(context)
    }
}

class WallpaperImages(val full: ImageBitmap, val blurred: ImageBitmap)

fun saveWallpaper(context: Context, uri: Uri): Boolean {
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        var sample = 1
        while (bounds.outWidth / sample > 2200 || bounds.outHeight / sample > 2200) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val bmp = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        }
        if (bmp == null) {
            false
        } else {
            File(context.filesDir, "wallpaper.jpg").outputStream().use {
                bmp.compress(Bitmap.CompressFormat.JPEG, 92, it)
            }
            true
        }
    } catch (e: Exception) {
        false
    }
}

fun deleteWallpaper(context: Context) {
    File(context.filesDir, "wallpaper.jpg").delete()
}

fun loadWallpaper(context: Context): WallpaperImages? {
    val f = File(context.filesDir, "wallpaper.jpg")
    if (!f.exists()) return null
    val bmp = BitmapFactory.decodeFile(f.path) ?: return null
    val w = (bmp.width / 14).coerceAtLeast(16)
    val h = (bmp.height / 14).coerceAtLeast(16)
    val small = Bitmap.createScaledBitmap(bmp, w, h, true)
    return WallpaperImages(bmp.asImageBitmap(), small.asImageBitmap())
}

private val GlassSaturation = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(1.5f) })

fun Modifier.frosted(
    blurred: ImageBitmap?,
    screenW: Float,
    screenH: Float,
    pos: State<Offset>,
    tint: Color
): Modifier = this.drawBehind {
    if (blurred != null && size.width > 0f && size.height > 0f) {
        val p = pos.value
        val scale = maxOf(screenW / blurred.width, screenH / blurred.height)
        val offX = (screenW - blurred.width * scale) / 2f
        val offY = (screenH - blurred.height * scale) / 2f
        var sx = (p.x - offX) / scale
        var sy = (p.y - offY) / scale
        var sw = size.width / scale
        var sh = size.height / scale
        // lens jaisa halka zoom: glass ke andar peeche ka hissa thoda bada dikhta hai
        sx += sw * 0.04f
        sy += sh * 0.04f
        sw *= 0.92f
        sh *= 0.92f
        sx = sx.coerceIn(0f, blurred.width - 1f)
        sy = sy.coerceIn(0f, blurred.height - 1f)
        sw = sw.coerceIn(1f, blurred.width - sx)
        sh = sh.coerceIn(1f, blurred.height - sy)
        drawImage(
            image = blurred,
            srcOffset = IntOffset(sx.toInt(), sy.toInt()),
            srcSize = IntSize(sw.toInt().coerceAtLeast(1), sh.toInt().coerceAtLeast(1)),
            dstSize = IntSize(size.width.toInt(), size.height.toInt()),
            colorFilter = GlassSaturation,
            filterQuality = FilterQuality.Low
        )
    }
    drawRect(tint)
}

class FrostInfo(val blurred: ImageBitmap?, val w: Float, val h: Float)

val LocalFrost = compositionLocalOf<FrostInfo?> { null }

fun Modifier.frostedAuto(tint: Color, fallback: Color): Modifier = composed {
    val info = LocalFrost.current
    val pos = remember { mutableStateOf(Offset.Zero) }
    this
        .onGloballyPositioned { pos.value = it.positionInWindow() }
        .frosted(
            info?.blurred,
            info?.w ?: 1f,
            info?.h ?: 1f,
            pos,
            if (info?.blurred != null) tint else fallback
        )
}

fun decodeForPreview(context: Context, uri: Uri): Bitmap? {
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        var sample = 1
        while (bounds.outWidth / sample > 2200 || bounds.outHeight / sample > 2200) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        }
    } catch (e: Exception) {
        null
    }
}

fun renderWallpaper(src: Bitmap, sw: Int, sh: Int, zoom: Float, tx: Float, ty: Float): Bitmap {
    val out = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    val s0 = maxOf(sw.toFloat() / src.width, sh.toFloat() / src.height)
    val m = Matrix()
    m.postScale(s0, s0)
    m.postTranslate((sw - src.width * s0) / 2f, (sh - src.height * s0) / 2f)
    m.postScale(zoom, zoom, sw / 2f, sh / 2f)
    m.postTranslate(tx, ty)
    canvas.drawBitmap(src, m, Paint(Paint.FILTER_BITMAP_FLAG))
    return out
}

fun saveWallpaperBitmap(context: Context, bmp: Bitmap): Boolean {
    return try {
        File(context.filesDir, "wallpaper.jpg").outputStream().use {
            bmp.compress(Bitmap.CompressFormat.JPEG, 92, it)
        }
        true
    } catch (e: Exception) {
        false
    }
}

fun setLockWallpaper(context: Context, bmp: Bitmap): Boolean {
    return try {
        val wm = android.app.WallpaperManager.getInstance(context)
        wm.setBitmap(bmp, null, true, android.app.WallpaperManager.FLAG_LOCK)
        true
    } catch (e: Exception) {
        false
    }
}

fun exportPrefs(context: Context, prefs: SharedPreferences, uri: Uri): Boolean {
    return try {
        val obj = JSONObject()
        for ((k, v) in prefs.all) {
            if (v is String || v is Int || v is Boolean || v is Long || v is Float) {
                obj.put(k, v)
            }
        }
        context.contentResolver.openOutputStream(uri)?.use {
            it.write(obj.toString().toByteArray())
        }
        true
    } catch (e: Exception) {
        false
    }
}

fun importPrefs(context: Context, prefs: SharedPreferences, uri: Uri): Boolean {
    return try {
        val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            ?: return false
        val obj = JSONObject(text)
        val e = prefs.edit()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val v = obj.get(k)
            if (v is String) {
                e.putString(k, v)
            } else if (v is Int) {
                e.putInt(k, v)
            } else if (v is Boolean) {
                e.putBoolean(k, v)
            } else if (v is Long) {
                e.putLong(k, v)
            } else if (v is Double) {
                e.putFloat(k, v.toFloat())
            }
        }
        e.apply()
        true
    } catch (e: Exception) {
        false
    }
}

fun Modifier.glassOld(shape: Shape, tint: Color = Color(0x40000000), fallback: Color = Color(0x4DFFFFFF)): Modifier =
    this.clip(shape)
        .frostedAuto(tint, fallback)
        .background(
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = 0.24f),
                    Color.White.copy(alpha = 0.04f),
                    Color.Black.copy(alpha = 0.10f)
                )
            )
        )
        .border(
            1.dp,
            Brush.linearGradient(
                listOf(
                    Color.White.copy(alpha = 0.85f),
                    Color.White.copy(alpha = 0.08f),
                    Color.White.copy(alpha = 0.45f)
                )
            ),
            shape
        )

val PRESET_NAMES = listOf(
    "Silk", "Mountains", "Night Sky", "Hex Grid", "Contour", "Stripes",
    "Orbs", "Ripples", "Carbon", "Dots", "Marble", "Ember", "Black"
)

private fun argb(v: Long): Int = v.toInt()

private fun wpUnit(w: Float): Float = maxOf(1f, w / 1080f)

private fun wpStroke(color: Int, width: Float): Paint {
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.style = Paint.Style.STROKE
    p.strokeWidth = width
    p.color = color
    return p
}

private fun wpFill(color: Int): Paint {
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.style = Paint.Style.FILL
    p.color = color
    return p
}

private fun wpGradient(c: Canvas, w: Float, h: Float, top: Int, bottom: Int) {
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.shader = android.graphics.LinearGradient(0f, 0f, 0f, h, top, bottom, android.graphics.Shader.TileMode.CLAMP)
    c.drawRect(0f, 0f, w, h, p)
}

private fun wpGlow(c: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.shader = android.graphics.RadialGradient(
        cx, cy, r, color, color and 0x00FFFFFF, android.graphics.Shader.TileMode.CLAMP
    )
    c.drawCircle(cx, cy, r, p)
}

private fun wpVignette(c: Canvas, w: Float, h: Float) {
    val m = maxOf(w, h)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.shader = android.graphics.RadialGradient(
        w * 0.5f, h * 0.5f, m * 0.8f,
        intArrayOf(0x00000000, argb(0x99000000)), floatArrayOf(0.55f, 1f),
        android.graphics.Shader.TileMode.CLAMP
    )
    c.drawRect(0f, 0f, w, h, p)
}

// 1. Silk: bahti hui resham jaisi lehren
private fun wpSilk(c: Canvas, w: Float, h: Float) {
    val u = wpUnit(w)
    wpGradient(c, w, h, argb(0xFF0B0B0E), argb(0xFF1B1B21))
    wpGlow(c, w * 0.3f, h * 0.22f, maxOf(w, h) * 0.7f, argb(0x33FFFFFF))
    for (i in 0 until 9) {
        val base = h * (0.28f + i * 0.075f)
        val amp = h * (0.03f + 0.006f * i)
        val path = android.graphics.Path()
        path.moveTo(0f, h)
        path.lineTo(0f, base)
        val step = w / 80f
        var x = 0f
        while (x <= w + step) {
            path.lineTo(x, base + amp * kotlin.math.sin((x / w) * 7.5f + i * 0.8f))
            x += step
        }
        path.lineTo(w + step, h)
        path.close()
        c.drawPath(path, wpFill(((10 + i * 4) shl 24) or 0x00FFFFFF))
        c.drawPath(path, wpStroke(((26 + i * 2) shl 24) or 0x00FFFFFF, 1.5f * u))
    }
}

// 2. Mountains: parat dar parat pahad
private fun wpMountains(c: Canvas, w: Float, h: Float) {
    wpGradient(c, w, h, argb(0xFF05070B), argb(0xFF18202A))
    wpGlow(c, w * 0.72f, h * 0.2f, w * 0.55f, argb(0x2CFFFFFF))
    val colors = intArrayOf(argb(0xFF1E2833), argb(0xFF17202A), argb(0xFF10161D), argb(0xFF080B10))
    for (i in 0 until 4) {
        val base = h * (0.52f + i * 0.1f)
        val amp = h * (0.07f - i * 0.008f)
        val path = android.graphics.Path()
        path.moveTo(0f, h)
        path.lineTo(0f, base)
        val step = w / 90f
        var x = 0f
        while (x <= w + step) {
            val t = x / w
            val y = base - amp * (
                0.55f * kotlin.math.abs(kotlin.math.sin(t * 5f + i * 1.7f)) +
                    0.3f * kotlin.math.sin(t * 11f + i) +
                    0.15f * kotlin.math.sin(t * 23f + i * 2f)
                )
            path.lineTo(x, y)
            x += step
        }
        path.lineTo(w + step, h)
        path.close()
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        fill.style = Paint.Style.FILL
        fill.shader = android.graphics.LinearGradient(
            0f, base - amp, 0f, h, colors[i], argb(0xFF05080C), android.graphics.Shader.TileMode.CLAMP
        )
        c.drawPath(path, fill)
    }
}

// 3. Night Sky: taare aur halka chaand
private fun wpNightSky(c: Canvas, w: Float, h: Float) {
    val u = wpUnit(w)
    wpGradient(c, w, h, argb(0xFF030305), argb(0xFF0E1116))
    wpGlow(c, w * 0.75f, h * 0.15f, w * 0.5f, argb(0x26FFFFFF))
    val rnd = kotlin.random.Random(42)
    val count = (w * h / 9000f).toInt()
    for (k in 0 until count) {
        val x = rnd.nextFloat() * w
        val y = rnd.nextFloat() * h
        val r = (0.6f + rnd.nextFloat() * 1.6f) * u
        val a = 0x30 + rnd.nextInt(0x90)
        c.drawCircle(x, y, r, wpFill((a shl 24) or 0x00FFFFFF))
    }
    for (k in 0 until 12) {
        val x = rnd.nextFloat() * w
        val y = rnd.nextFloat() * h * 0.7f
        wpGlow(c, x, y, 10f * u, argb(0x55FFFFFF))
    }
    c.drawCircle(w * 0.75f, h * 0.15f, 22f * u, wpFill(argb(0xDDEDEDF2)))
}

private fun wpHex(cx: Float, cy: Float, s: Float): android.graphics.Path {
    val p = android.graphics.Path()
    for (k in 0 until 6) {
        val ang = (60f * k - 30f) * 0.0174533f
        val px = cx + s * kotlin.math.cos(ang)
        val py = cy + s * kotlin.math.sin(ang)
        if (k == 0) p.moveTo(px, py) else p.lineTo(px, py)
    }
    p.close()
    return p
}

// 4. Hex Grid: shatkon jaal
private fun wpHexGrid(c: Canvas, w: Float, h: Float) {
    val u = wpUnit(w)
    wpGradient(c, w, h, argb(0xFF08090B), argb(0xFF15171B))
    val s = 78f * u
    val dx = 1.7320508f * s
    val dy = 1.5f * s
    val fx = w * 0.5f
    val fy = h * 0.35f
    val maxD = maxOf(w, h) * 0.8f
    var row = 0
    while (row * dy < h + s) {
        var col = 0
        while (col * dx < w + dx) {
            val cx = col * dx + (if (row % 2 == 1) dx / 2f else 0f)
            val cy = row * dy
            val d = kotlin.math.sqrt((cx - fx) * (cx - fx) + (cy - fy) * (cy - fy))
            val a = (0x46 * (1f - d / maxD)).toInt().coerceIn(0x0A, 0x46)
            c.drawPath(wpHex(cx, cy, s * 0.94f), wpStroke((a shl 24) or 0x00FFFFFF, 1.6f * u))
            col++
        }
        row++
    }
    wpGlow(c, fx, fy, w * 0.7f, argb(0x1EFFFFFF))
}

// 5. Contour: nakshe jaisi lahrdaar rekhayen
private fun wpContour(c: Canvas, w: Float, h: Float) {
    val u = wpUnit(w)
    wpGradient(c, w, h, argb(0xFF07080A), argb(0xFF121418))
    val cx = w * 0.72f
    val cy = h * 0.3f
    val step = maxOf(w, h) * 0.034f
    for (k in 1..30) {
        val r = k * step
        val path = android.graphics.Path()
        var a = 0f
        var first = true
        while (a <= 6.2832f) {
            val rr = r + 16f * u * kotlin.math.sin(a * 3f + k * 0.45f) + 9f * u * kotlin.math.sin(a * 5f - k * 0.3f)
            val x = cx + rr * kotlin.math.cos(a)
            val y = cy + rr * kotlin.math.sin(a)
            if (first) {
                path.moveTo(x, y)
                first = false
            } else {
                path.lineTo(x, y)
            }
            a += 0.05f
        }
        path.close()
        val al = (0x34 - k).coerceIn(0x0C, 0x34)
        c.drawPath(path, wpStroke((al shl 24) or 0x00FFFFFF, 1.6f * u))
    }
}

// 6. Stripes: tirchhi patli patti
private fun wpStripes(c: Canvas, w: Float, h: Float) {
    val u = wpUnit(w)
    wpGradient(c, w, h, argb(0xFF09090B), argb(0xFF17171B))
    val thin = wpStroke(argb(0x12FFFFFF), 2f * u)
    val bold = wpStroke(argb(0x26FFFFFF), 3f * u)
    val gap = 40f * u
    c.save()
    c.rotate(-30f, w / 2f, h / 2f)
    var x = -h
    var n = 0
    while (x < w + h) {
        c.drawLine(x, -h, x, h * 2f, if (n % 5 == 0) bold else thin)
        x += gap
        n++
    }
    c.restore()
    wpGlow(c, w * 0.5f, h * 0.15f, w * 0.9f, argb(0x22FFFFFF))
}

// 7. Orbs: narm roshni ke gole (chandi, ret, slate)
private fun wpOrbs(c: Canvas, w: Float, h: Float) {
    wpGradient(c, w, h, argb(0xFF09090B), argb(0xFF131316))
    wpGlow(c, w * 0.15f, h * 0.18f, w * 0.9f, argb(0x30FFFFFF))
    wpGlow(c, w * 0.9f, h * 0.55f, w * 0.8f, argb(0x26B8A07A))
    wpGlow(c, w * 0.3f, h * 0.9f, w * 0.9f, argb(0x2A7A8896))
}

// 8. Ripples: neeche se uthti lehron ke gole
private fun wpRipples(c: Canvas, w: Float, h: Float) {
    val u = wpUnit(w)
    wpGradient(c, w, h, argb(0xFF050507), argb(0xFF111116))
    val cx = w * 0.5f
    val cy = h * 0.85f
    for (k in 1..32) {
        val a = (0x3A - k * 2).coerceIn(0x06, 0x3A)
        c.drawCircle(cx, cy, k * 62f * u, wpStroke((a shl 24) or 0x00FFFFFF, 2f * u))
    }
    wpGlow(c, cx, cy, w * 0.6f, argb(0x28FFFFFF))
}

// 9. Carbon: carbon fibre jaisi bunawat
private fun wpCarbon(c: Canvas, w: Float, h: Float) {
    val u = wpUnit(w)
    wpGradient(c, w, h, argb(0xFF0A0A0C), argb(0xFF16161A))
    val s = 14f * u
    val light = wpFill(argb(0x0CFFFFFF))
    val dark = wpFill(argb(0x40000000))
    var j = 0
    while (j * s < h) {
        var i = 0
        while (i * s < w) {
            c.drawRect(i * s, j * s, i * s + s, j * s + s, if ((i + j) % 2 == 0) light else dark)
            i++
        }
        j++
    }
    wpGlow(c, w * 0.5f, h * 0.2f, w * 0.9f, argb(0x22FFFFFF))
}

// 10. Dots: bindiyon ki jaali, beech me tez, kinaro pe halki
private fun wpDots(c: Canvas, w: Float, h: Float) {
    val u = wpUnit(w)
    wpGradient(c, w, h, argb(0xFF08080A), argb(0xFF141417))
    val sp = 46f * u
    val fx = w * 0.5f
    val fy = h * 0.4f
    val maxD = maxOf(w, h) * 0.7f
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    var j = 0
    while (j * sp < h + sp) {
        var i = 0
        while (i * sp < w + sp) {
            val cx = i * sp + sp / 2f
            val cy = j * sp + sp / 2f
            val d = kotlin.math.sqrt((cx - fx) * (cx - fx) + (cy - fy) * (cy - fy))
            val a = (0x5A * (1f - d / maxD)).toInt().coerceIn(0x10, 0x5A)
            paint.color = (a shl 24) or 0x00FFFFFF
            c.drawCircle(cx, cy, 2.6f * u, paint)
            i++
        }
        j++
    }
}

// 11. Marble: kaale sangmarmar ki nasen
private fun wpMarble(c: Canvas, w: Float, h: Float) {
    val u = wpUnit(w)
    wpGradient(c, w, h, argb(0xFF0C0C0F), argb(0xFF1A1A1F))
    val rnd = kotlin.random.Random(11)
    val blur = wpStroke(argb(0x0CFFFFFF), 16f * u)
    blur.maskFilter = android.graphics.BlurMaskFilter(14f * u, android.graphics.BlurMaskFilter.Blur.NORMAL)
    for (k in 0 until 7) {
        val path = android.graphics.Path()
        val x0 = rnd.nextFloat() * w
        path.moveTo(x0, -20f)
        val mx = rnd.nextFloat() * w
        val my = h * (0.35f + rnd.nextFloat() * 0.25f)
        path.cubicTo(rnd.nextFloat() * w, h * 0.3f, rnd.nextFloat() * w, h * 0.65f, rnd.nextFloat() * w, h + 20f)
        c.drawPath(path, blur)
        val a = 0x22 + rnd.nextInt(26)
        c.drawPath(path, wpStroke((a shl 24) or 0x00FFFFFF, (1f + rnd.nextFloat() * 2f) * u))
        val branch = android.graphics.Path()
        branch.moveTo(mx, my)
        branch.quadTo(mx + (rnd.nextFloat() - 0.5f) * w * 0.5f, my + h * 0.1f, mx + (rnd.nextFloat() - 0.5f) * w * 0.7f, my + h * 0.25f)
        c.drawPath(branch, wpStroke(((a / 2) shl 24) or 0x00FFFFFF, 1f * u))
    }
}

// 12. Ember: neeche se halki garm angaar jaisi chamak
private fun wpEmber(c: Canvas, w: Float, h: Float) {
    val u = wpUnit(w)
    wpGradient(c, w, h, argb(0xFF040404), argb(0xFF130B07))
    wpGlow(c, w * 0.5f, h * 1.02f, w * 1.1f, argb(0x55B8641F))
    wpGlow(c, w * 0.2f, h * 0.95f, w * 0.6f, argb(0x33FFA050))
    val rnd = kotlin.random.Random(5)
    for (k in 0 until 60) {
        val x = rnd.nextFloat() * w
        val y = h * (0.35f + rnd.nextFloat() * 0.6f)
        val a = 0x30 + rnd.nextInt(0x70)
        c.drawCircle(x, y, (1f + rnd.nextFloat() * 2f) * u, wpFill((a shl 24) or 0x00F0A060))
    }
}

// 13. Black: saada kaala
private fun wpBlack(c: Canvas, w: Float, h: Float) {
    c.drawRect(0f, 0f, w, h, wpFill(argb(0xFF000000)))
    wpGlow(c, w * 0.5f, h * 0.15f, w * 0.8f, argb(0x14FFFFFF))
}

fun makePresetWallpaper(index: Int, w: Int, h: Int): Bitmap {
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val wf = w.toFloat()
    val hf = h.toFloat()
    when (index) {
        0 -> wpSilk(c, wf, hf)
        1 -> wpMountains(c, wf, hf)
        2 -> wpNightSky(c, wf, hf)
        3 -> wpHexGrid(c, wf, hf)
        4 -> wpContour(c, wf, hf)
        5 -> wpStripes(c, wf, hf)
        6 -> wpOrbs(c, wf, hf)
        7 -> wpRipples(c, wf, hf)
        8 -> wpCarbon(c, wf, hf)
        9 -> wpDots(c, wf, hf)
        10 -> wpMarble(c, wf, hf)
        11 -> wpEmber(c, wf, hf)
        else -> wpBlack(c, wf, hf)
    }
    wpVignette(c, wf, hf)
    return bmp
}
