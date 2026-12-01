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

// Lock screen wallpaper: sirf tab true jab system ne sach me naya wallpaper le liya (id badli).
// Kai phones (Samsung/Xiaomi/Oppo...) setBitmap ko chupchap ignore kar dete hain — tab false aata hai.
fun setLockWallpaper(context: Context, bmp: Bitmap): Boolean {
    return try {
        val wm = android.app.WallpaperManager.getInstance(context)
        if (!wm.isWallpaperSupported || !wm.isSetWallpaperAllowed) return false
        val before = wm.getWallpaperId(android.app.WallpaperManager.FLAG_LOCK)
        val r = wm.setBitmap(bmp, null, true, android.app.WallpaperManager.FLAG_LOCK)
        val after = wm.getWallpaperId(android.app.WallpaperManager.FLAG_LOCK)
        r > 0 && after > 0 && after != before
    } catch (e: Exception) {
        false
    }
}

// Fallback: image ko Pictures me save karo, phir system ka "Set as / Wallpaper" chooser kholo.
fun saveWallpaperToGallery(context: Context, bmp: Bitmap): Uri? {
    return try {
        val values = android.content.ContentValues()
        values.put(
            android.provider.MediaStore.Images.Media.DISPLAY_NAME,
            "lock_wallpaper_" + System.currentTimeMillis() + ".jpg"
        )
        values.put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            values.put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/iLauncher")
        }
        val uri = context.contentResolver.insert(
            android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values
        ) ?: return null
        val out = context.contentResolver.openOutputStream(uri) ?: return null
        out.use { bmp.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        uri
    } catch (e: Exception) {
        null
    }
}

fun openWallpaperChooser(context: Context, uri: Uri): Boolean {
    return try {
        val i = android.content.Intent(android.content.Intent.ACTION_ATTACH_DATA)
        i.addCategory(android.content.Intent.CATEGORY_DEFAULT)
        i.setDataAndType(uri, "image/jpeg")
        i.putExtra("mimeType", "image/jpeg")
        i.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val chooser = android.content.Intent.createChooser(i, "Wallpaper lagao")
        chooser.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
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
    "Silk", "Mountains", "Midnight Aurora", "Neon Night", "Dark Ocean", "Moonlit",
    "Orbs", "Deep Space", "Dark Mesh", "Obsidian", "Marble", "Ember", "Black"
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

// 7. Orbs: narm roshni ke gole (chandi, ret, slate)
private fun wpOrbs(c: Canvas, w: Float, h: Float) {
    wpGradient(c, w, h, argb(0xFF09090B), argb(0xFF131316))
    wpGlow(c, w * 0.15f, h * 0.18f, w * 0.9f, argb(0x30FFFFFF))
    wpGlow(c, w * 0.9f, h * 0.55f, w * 0.8f, argb(0x26B8A07A))
    wpGlow(c, w * 0.3f, h * 0.9f, w * 0.9f, argb(0x2A7A8896))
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

// ================= DARK WALLPAPERS =================

private fun wpStars(c: Canvas, w: Float, h: Float, seed: Int, count: Int, maxY: Float, strong: Int) {
    val u = wpUnit(w)
    val rnd = kotlin.random.Random(seed)
    for (k in 0 until count) {
        val a = 0x22 + rnd.nextInt(strong)
        c.drawCircle(
            rnd.nextFloat() * w, rnd.nextFloat() * h * maxY,
            (0.5f + rnd.nextFloat() * 1.3f) * u, wpFill((a shl 24) or 0x00FFFFFF)
        )
    }
}

private fun wpRidge(c: Canvas, w: Float, h: Float, base: Float, amp: Float, phase: Float, color: Int) {
    val path = android.graphics.Path()
    path.moveTo(0f, h)
    path.lineTo(0f, base)
    val step = w / 90f
    var x = 0f
    while (x <= w + step) {
        val t = x / w
        val y = base - amp * (
            0.55f * kotlin.math.abs(kotlin.math.sin(t * 5f + phase)) +
                0.30f * kotlin.math.sin(t * 11f + phase * 1.3f) +
                0.15f * kotlin.math.sin(t * 23f + phase * 2f)
            )
        path.lineTo(x, y)
        x += step
    }
    path.lineTo(w + step, h)
    path.close()
    c.drawPath(path, wpFill(color))
}

// 1. Midnight Aurora: gehre aasman me dheemi harri-jamuni roshni
private fun wpMidnightAurora(c: Canvas, w: Float, h: Float) {
    wpGradient(c, w, h, argb(0xFF02040A), argb(0xFF07101C))
    wpStars(c, w, h, 21, 90, 0.55f, 0x60)
    val cols = intArrayOf(argb(0x3830E8A0), argb(0x3040C8FF), argb(0x2CA060FF), argb(0x2630E8A0))
    for (i in 0 until 4) {
        for (k in 0 until 9) {
            val t = k / 8f
            val cx = w * (0.02f + 0.96f * t)
            val cy = h * (0.30f + 0.07f * i) + h * 0.05f * kotlin.math.sin(t * 6f + i * 1.3f)
            wpGlow(c, cx, cy, w * 0.34f, cols[i])
        }
    }
    wpRidge(c, w, h, h * 0.86f, h * 0.05f, 1.2f, argb(0xFF04070C))
    wpRidge(c, w, h, h * 0.93f, h * 0.04f, 3.1f, argb(0xFF010204))
}

// 2. Neon Night: dheema neon suraj aur magenta grid, kaala aasman
private fun wpNeonNight(c: Canvas, w: Float, h: Float) {
    val u = wpUnit(w)
    val hz = h * 0.64f
    val sky = Paint(Paint.ANTI_ALIAS_FLAG)
    sky.shader = android.graphics.LinearGradient(
        0f, 0f, 0f, hz,
        intArrayOf(argb(0xFF030108), argb(0xFF14042A), argb(0xFF4A0F5C)),
        floatArrayOf(0f, 0.7f, 1f),
        android.graphics.Shader.TileMode.CLAMP
    )
    c.drawRect(0f, 0f, w, hz, sky)
    wpStars(c, w, h, 33, 60, 0.4f, 0x50)
    val cx = w * 0.5f
    val cy = hz - w * 0.01f
    val r = w * 0.21f
    val sun = Paint(Paint.ANTI_ALIAS_FLAG)
    sun.shader = android.graphics.LinearGradient(
        0f, cy - r, 0f, cy + r, argb(0xFFD8336F), argb(0xFF6A1280), android.graphics.Shader.TileMode.CLAMP
    )
    val layer = c.saveLayer(0f, 0f, w, hz, null)
    c.drawCircle(cx, cy, r, sun)
    val clear = Paint(Paint.ANTI_ALIAS_FLAG)
    clear.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR)
    for (i in 0 until 6) {
        val y = cy + r * (0.02f + i * 0.15f)
        c.drawRect(cx - r, y, cx + r, y + r * (0.02f + i * 0.014f), clear)
    }
    c.restoreToCount(layer)
    wpGlow(c, cx, hz, w * 0.8f, argb(0x33FF2E93))
    val floor = Paint(Paint.ANTI_ALIAS_FLAG)
    floor.shader = android.graphics.LinearGradient(
        0f, hz, 0f, h, argb(0xFF160327), argb(0xFF04010A), android.graphics.Shader.TileMode.CLAMP
    )
    c.drawRect(0f, hz, w, h, floor)
    val line = wpStroke(argb(0x88B21FCB), 1.5f * u)
    for (i in 1..14) {
        val t = i / 14f
        val y = hz + (h - hz) * t * t
        c.drawLine(0f, y, w, y, line)
    }
    for (i in -10..10) {
        c.drawLine(cx + i * w * 0.012f, hz, cx + i * w * 0.17f, h, line)
    }
    c.drawLine(0f, hz, w, hz, wpStroke(argb(0xAAFF6AC8), 2f * u))
}

// 3. Dark Ocean: raat ka gehra samundar
private fun wpDarkOcean(c: Canvas, w: Float, h: Float) {
    val u = wpUnit(w)
    wpGradient(c, w, h, argb(0xFF01060D), argb(0xFF06202F))
    wpGlow(c, w * 0.78f, h * 0.16f, w * 0.65f, argb(0x2280D8FF))
    wpStars(c, w, h, 14, 40, 0.3f, 0x40)
    val fills = intArrayOf(
        argb(0xFF08384B), argb(0xFF062E3F), argb(0xFF052434),
        argb(0xFF031B27), argb(0xFF021019), argb(0xFF010609)
    )
    for (i in 0 until 6) {
        val base = h * (0.42f + i * 0.095f)
        val amp = h * (0.02f + 0.004f * i)
        val path = android.graphics.Path()
        path.moveTo(0f, h)
        path.lineTo(0f, base)
        val step = w / 70f
        var x = 0f
        while (x <= w + step) {
            path.lineTo(x, base + amp * kotlin.math.sin((x / w) * 9f + i * 1.1f))
            x += step
        }
        path.lineTo(w + step, h)
        path.close()
        c.drawPath(path, wpFill(fills[i]))
        c.drawPath(path, wpStroke(argb(0x338FE3FF), 1.4f * u))
    }
}

// 4. Moonlit: chaand ki roshni me kaali pahadiyan
private fun wpMoonlit(c: Canvas, w: Float, h: Float) {
    val u = wpUnit(w)
    wpGradient(c, w, h, argb(0xFF02030A), argb(0xFF0B1426))
    wpStars(c, w, h, 5, 110, 0.6f, 0x70)
    val mx = w * 0.7f
    val my = h * 0.2f
    wpGlow(c, mx, my, w * 0.6f, argb(0x2AA8C4FF))
    wpGlow(c, mx, my, w * 0.28f, argb(0x44D0E0FF))
    c.drawCircle(mx, my, w * 0.09f, wpFill(argb(0xFFE8EEF7)))
    c.drawCircle(mx - w * 0.025f, my - w * 0.012f, w * 0.018f, wpFill(argb(0x22809AB8)))
    c.drawCircle(mx + w * 0.03f, my + w * 0.02f, w * 0.012f, wpFill(argb(0x22809AB8)))
    c.drawCircle(mx + w * 0.005f, my - w * 0.04f, w * 0.009f, wpFill(argb(0x1A809AB8)))
    wpGlow(c, w * 0.5f, h * 0.78f, w * 0.9f, argb(0x2A3A5A8A))
    wpRidge(c, w, h, h * 0.70f, h * 0.07f, 0.6f, argb(0xFF0E1726))
    wpRidge(c, w, h, h * 0.78f, h * 0.06f, 2.2f, argb(0xFF080E19))
    wpRidge(c, w, h, h * 0.87f, h * 0.05f, 4.0f, argb(0xFF03060C))
}

// 5. Deep Space: kaale antariksh me halka nebula
private fun wpDeepSpace(c: Canvas, w: Float, h: Float) {
    val u = wpUnit(w)
    wpGradient(c, w, h, argb(0xFF010103), argb(0xFF05030C))
    wpGlow(c, w * 0.28f, h * 0.25f, w * 0.85f, argb(0x3A7A3CFF))
    wpGlow(c, w * 0.88f, h * 0.58f, w * 0.75f, argb(0x302F6BFF))
    wpGlow(c, w * 0.45f, h * 0.88f, w * 0.80f, argb(0x26C02890))
    for (k in 0..10) {
        val t = k / 10f
        wpGlow(c, w * (0.05f + 0.9f * t), h * (0.12f + 0.78f * t), w * 0.22f, argb(0x0EFFFFFF))
    }
    wpStars(c, w, h, 9, 230, 1f, 0xA0)
    val rnd = kotlin.random.Random(77)
    for (k in 0 until 7) {
        val x = rnd.nextFloat() * w
        val y = rnd.nextFloat() * h
        wpGlow(c, x, y, 16f * u, argb(0x77FFFFFF))
        c.drawCircle(x, y, 1.6f * u, wpFill(argb(0xFFFFFFFF)))
    }
}

// 6. Dark Mesh: kaale par naram jamuni-neela gradient
private fun wpDarkMesh(c: Canvas, w: Float, h: Float) {
    wpGradient(c, w, h, argb(0xFF040408), argb(0xFF08080F))
    wpGlow(c, w * 0.18f, h * 0.18f, w * 0.95f, argb(0x666D3BFF))
    wpGlow(c, w * 0.92f, h * 0.38f, w * 0.90f, argb(0x553B82FF))
    wpGlow(c, w * 0.35f, h * 0.68f, w * 0.90f, argb(0x55D12BB0))
    wpGlow(c, w * 0.88f, h * 0.96f, w * 0.80f, argb(0x4430C8B0))
}

// 7. Obsidian: kaala sheesha, tirchhi chamakti dharayen
private fun wpObsidian(c: Canvas, w: Float, h: Float) {
    val u = wpUnit(w)
    wpGradient(c, w, h, argb(0xFF050506), argb(0xFF131318))
    wpGlow(c, w * 0.9f, h * 0.05f, w * 0.8f, argb(0x1CFFFFFF))
    wpGlow(c, w * 0.05f, h * 0.95f, w * 0.8f, argb(0x246A3CFF))
    c.save()
    c.rotate(-24f, w * 0.5f, h * 0.5f)
    val band = floatArrayOf(0.10f, 0.22f, 0.06f, 0.14f, 0.04f)
    val start = floatArrayOf(-0.35f, -0.05f, 0.30f, 0.52f, 0.85f)
    for (i in 0 until 5) {
        val x0 = w * start[i]
        val bw = w * band[i]
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = android.graphics.LinearGradient(
            x0, 0f, x0 + bw, 0f,
            intArrayOf(0x00FFFFFF, argb(0x16FFFFFF), 0x00FFFFFF),
            floatArrayOf(0f, 0.5f, 1f),
            android.graphics.Shader.TileMode.CLAMP
        )
        c.drawRect(x0, -h * 0.3f, x0 + bw, h * 1.3f, p)
        c.drawRect(x0 + bw * 0.5f - 0.7f * u, -h * 0.3f, x0 + bw * 0.5f + 0.7f * u, h * 1.3f, wpFill(argb(0x14FFFFFF)))
    }
    c.restore()
}

fun makePresetWallpaper(index: Int, w: Int, h: Int): Bitmap {
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val wf = w.toFloat()
    val hf = h.toFloat()
    when (index) {
        0 -> wpSilk(c, wf, hf)
        1 -> wpMountains(c, wf, hf)
        2 -> wpMidnightAurora(c, wf, hf)
        3 -> wpNeonNight(c, wf, hf)
        4 -> wpDarkOcean(c, wf, hf)
        5 -> wpMoonlit(c, wf, hf)
        6 -> wpOrbs(c, wf, hf)
        7 -> wpDeepSpace(c, wf, hf)
        8 -> wpDarkMesh(c, wf, hf)
        9 -> wpObsidian(c, wf, hf)
        10 -> wpMarble(c, wf, hf)
        11 -> wpEmber(c, wf, hf)
        else -> wpBlack(c, wf, hf)
    }
    wpVignette(c, wf, hf)
    return bmp
}
