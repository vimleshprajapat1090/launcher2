package com.iphone.launcher

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Environment
import android.os.StatFs
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

// ---------------------------------------------------------------
// Naye widgets: Rings, Batteries, Stocks, Photo
// ---------------------------------------------------------------

private fun storageUsedFrac(): Float {
    return try {
        val st = StatFs(Environment.getDataDirectory().path)
        val total = st.blockCountLong * st.blockSizeLong
        val free = st.availableBlocksLong * st.blockSizeLong
        if (total > 0L) (total - free).toFloat() / total.toFloat() else 0f
    } catch (e: Exception) {
        0f
    }
}

private fun ramUsedFrac(ctx: Context): Float {
    return try {
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mi)
        if (mi.totalMem > 0L) 1f - mi.availMem.toFloat() / mi.totalMem.toFloat() else 0f
    } catch (e: Exception) {
        0f
    }
}

private fun DrawScope.ringAt(cx: Float, cy: Float, r: Float, stroke: Float, color: Color, frac: Float) {
    if (r <= 0f) return
    val tl = Offset(cx - r, cy - r)
    val sz = Size(r * 2f, r * 2f)
    drawArc(color.copy(alpha = 0.22f), 0f, 360f, false, tl, sz, style = Stroke(stroke))
    drawArc(
        color, -90f, 360f * frac.coerceIn(0.01f, 1f), false, tl, sz,
        style = Stroke(stroke, cap = StrokeCap.Round)
    )
}

@Composable
private fun RingLegend(value: String, label: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = color, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Text(label, color = Color(0xFF8E8E93), fontSize = 10.sp)
    }
}

// 3 gol rings: Battery (bahar), Storage (beech), RAM (andar)
@Composable
fun RingsBody(battery: Int) {
    val ctx = LocalContext.current
    val storage by produceState(initialValue = storageUsedFrac()) {
        while (true) {
            delay(60_000L)
            value = storageUsedFrac()
        }
    }
    val ram by produceState(initialValue = ramUsedFrac(ctx)) {
        while (true) {
            delay(8_000L)
            value = ramUsedFrac(ctx)
        }
    }
    val bat = battery.coerceIn(0, 100) / 100f
    val aB by animateFloatAsState(bat, tween(900), label = "ringB")
    val aS by animateFloatAsState(storage, tween(900), label = "ringS")
    val aR by animateFloatAsState(ram, tween(900), label = "ringR")
    val cBat = if (battery in 0..20) Color(0xFFFF453A) else Color(0xFF30D158)
    val cSto = Color(0xFF0A84FF)
    val cRam = Color(0xFFBF5AF2)
    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Canvas(Modifier.weight(1f).fillMaxWidth()) {
            val d = minOf(size.width, size.height)
            val stroke = d * 0.11f
            val cx = size.width / 2f
            val cy = size.height / 2f
            val r1 = d / 2f - stroke / 2f
            val r2 = r1 - stroke * 1.3f
            val r3 = r2 - stroke * 1.3f
            ringAt(cx, cy, r1, stroke, cBat, aB)
            ringAt(cx, cy, r2, stroke, cSto, aS)
            ringAt(cx, cy, r3, stroke, cRam, aR)
        }
        Spacer(Modifier.size(6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            RingLegend(if (battery >= 0) battery.toString() + "%" else "--", "Battery", cBat)
            RingLegend((storage * 100f).toInt().toString() + "%", "Storage", cSto)
            RingLegend((ram * 100f).toInt().toString() + "%", "RAM", cRam)
        }
    }
}

@Composable
private fun MiniRing(valueText: String, label: String, frac: Float, color: Color) {
    val a by animateFloatAsState(frac.coerceIn(0f, 1f), tween(900), label = "miniRing")
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(54.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) { drawRingArc(color, a, 8f) }
            Text(valueText, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        Text(label, color = Color(0xFF8E8E93), fontSize = 11.sp, maxLines = 1)
    }
}

// Chaudi wali strip: Phone battery, Storage bacha, RAM bacha
@Composable
fun BatteriesBody(battery: Int) {
    val ctx = LocalContext.current
    val storage by produceState(initialValue = storageUsedFrac()) {
        while (true) {
            delay(60_000L)
            value = storageUsedFrac()
        }
    }
    val ram by produceState(initialValue = ramUsedFrac(ctx)) {
        while (true) {
            delay(8_000L)
            value = ramUsedFrac(ctx)
        }
    }
    val pct = battery.coerceIn(0, 100)
    val cBat = if (battery in 0..20) Color(0xFFFF453A) else Color(0xFF30D158)
    Column(
        Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Text("BATTERIES", color = Color(0xFF30D158), fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            MiniRing(
                if (battery >= 0) pct.toString() + "%" else "--",
                if (LiveBattery.charging) "Phone \u26A1" else "Phone",
                pct / 100f, cBat
            )
            MiniRing(
                ((1f - storage) * 100f).toInt().toString() + "%",
                "Storage free", 1f - storage, Color(0xFF0A84FF)
            )
            MiniRing(
                ((1f - ram) * 100f).toInt().toString() + "%",
                "RAM free", 1f - ram, Color(0xFFBF5AF2)
            )
        }
    }
}

// ---------------- STOCKS ----------------
class StockQuote(val name: String, val price: Double, val chgPct: Double, val spark: List<Float>)

object StocksCache {
    var quotes by mutableStateOf<List<StockQuote>>(emptyList())
    var failed by mutableStateOf(false)
    var stamp = 0L
}

private val STOCK_LIST = listOf(
    "^NSEI" to "NIFTY 50",
    "^BSESN" to "SENSEX",
    "BTC-USD" to "Bitcoin"
)

private fun fetchQuote(sym: String, name: String): StockQuote? {
    return try {
        val u = java.net.URL(
            "https://query1.finance.yahoo.com/v8/finance/chart/" +
                java.net.URLEncoder.encode(sym, "UTF-8") + "?range=1d&interval=15m"
        )
        val c = u.openConnection() as java.net.HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 8000
        c.setRequestProperty("User-Agent", "Mozilla/5.0")
        val txt = c.inputStream.bufferedReader().use { it.readText() }
        c.disconnect()
        val res = org.json.JSONObject(txt).getJSONObject("chart").getJSONArray("result").getJSONObject(0)
        val meta = res.getJSONObject("meta")
        val price = meta.getDouble("regularMarketPrice")
        val prev = when {
            meta.has("chartPreviousClose") -> meta.getDouble("chartPreviousClose")
            meta.has("previousClose") -> meta.getDouble("previousClose")
            else -> price
        }
        val closes = res.getJSONObject("indicators").getJSONArray("quote").getJSONObject(0).getJSONArray("close")
        val sp = ArrayList<Float>()
        for (i in 0 until closes.length()) {
            if (!closes.isNull(i)) sp.add(closes.getDouble(i).toFloat())
        }
        val chg = if (prev != 0.0) (price - prev) / prev * 100.0 else 0.0
        StockQuote(name, price, chg, sp)
    } catch (e: Exception) {
        null
    }
}

@Composable
private fun Sparkline(points: List<Float>, color: Color, modifier: Modifier) {
    Canvas(modifier) {
        if (points.size < 2) return@Canvas
        val mn = points.minOrNull() ?: 0f
        val mx = points.maxOrNull() ?: 1f
        val span = if (mx - mn < 0.0001f) 1f else mx - mn
        val path = Path()
        for (i in points.indices) {
            val x = size.width * i / (points.size - 1).toFloat()
            val y = size.height - (points[i] - mn) / span * size.height
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, color, style = Stroke(width = 3f, cap = StrokeCap.Round))
    }
}

@Composable
fun StocksBody() {
    LaunchedEffect(Unit) {
        while (true) {
            val stale = System.currentTimeMillis() - StocksCache.stamp > 5 * 60_000L
            if (stale) {
                val list = withContext(Dispatchers.IO) {
                    STOCK_LIST.mapNotNull { fetchQuote(it.first, it.second) }
                }
                if (list.isNotEmpty()) {
                    StocksCache.quotes = list
                    StocksCache.failed = false
                    StocksCache.stamp = System.currentTimeMillis()
                } else {
                    if (StocksCache.quotes.isEmpty()) StocksCache.failed = true
                    // 1 minute baad dobara koshish
                    StocksCache.stamp = System.currentTimeMillis() - 4 * 60_000L
                }
            }
            delay(60_000L)
        }
    }
    val quotes = StocksCache.quotes
    Column(
        Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Text("STOCKS", color = Color(0xFFFFD60A), fontSize = 13.sp, fontWeight = FontWeight.Bold)
        if (quotes.isEmpty()) {
            Text(
                if (StocksCache.failed) "Data nahi mila (internet check karo)" else "Load ho raha hai...",
                color = Color(0xFF8E8E93),
                fontSize = 13.sp
            )
        } else {
            quotes.forEach { q ->
                val up = q.chgPct >= 0.0
                val col = if (up) Color(0xFF30D158) else Color(0xFFFF453A)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        q.name,
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Sparkline(q.spark, col, Modifier.width(58.dp).size(width = 58.dp, height = 18.dp))
                    Column(Modifier.width(78.dp), horizontalAlignment = Alignment.End) {
                        Text(
                            if (q.price >= 1000.0) String.format(Locale.US, "%,.0f", q.price)
                            else String.format(Locale.US, "%.2f", q.price),
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        Text(
                            String.format(Locale.US, "%+.2f%%", q.chgPct),
                            color = col,
                            fontSize = 11.sp,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

// ---------------- PHOTO ----------------
private fun loadWidgetPhoto(ctx: Context): ImageBitmap? {
    return try {
        val f = File(ctx.filesDir, "widget_photo.jpg")
        if (!f.exists()) null else BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap()
    } catch (e: Exception) {
        null
    }
}

private fun saveWidgetPhoto(ctx: Context, uri: Uri): Boolean {
    return try {
        val cr = ctx.contentResolver
        val o = BitmapFactory.Options()
        o.inJustDecodeBounds = true
        cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
        var sample = 1
        val maxSide = maxOf(o.outWidth, o.outHeight)
        while (maxSide / sample > 1400) sample *= 2
        val o2 = BitmapFactory.Options()
        o2.inSampleSize = sample
        var bmp: Bitmap = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o2) } ?: return false
        val rot: Float = try {
            cr.openInputStream(uri)?.use { st ->
                when (android.media.ExifInterface(st).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1)) {
                    6 -> 90f
                    3 -> 180f
                    8 -> 270f
                    else -> 0f
                }
            } ?: 0f
        } catch (e: Exception) {
            0f
        }
        if (rot != 0f) {
            val m = Matrix()
            m.postRotate(rot)
            bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        }
        File(ctx.filesDir, "widget_photo.jpg").outputStream().use {
            bmp.compress(Bitmap.CompressFormat.JPEG, 88, it)
        }
        true
    } catch (e: Exception) {
        false
    }
}

// Apni ek tasveer widget me: tap karo aur gallery se chuno
@Composable
fun PhotosBody() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var version by remember { mutableStateOf(0) }
    val bmp by produceState<ImageBitmap?>(initialValue = null, version) {
        value = withContext(Dispatchers.IO) { loadWidgetPhoto(ctx) }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) { saveWidgetPhoto(ctx, uri) }
                if (ok) {
                    version += 1
                } else {
                    Toast.makeText(ctx, "Photo khul nahi payi", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
    Box(
        Modifier.fillMaxSize().clip(RoundedCornerShape(26.dp)).clickable { pick.launch("image/*") },
        contentAlignment = Alignment.Center
    ) {
        val b = bmp
        if (b != null) {
            Image(
                bitmap = b,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Column(
                Modifier.fillMaxSize().padding(16.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(Color(0xFFFF375F)))
                Spacer(Modifier.size(8.dp))
                Text(
                    "PHOTO",
                    color = Color(0xFFFF375F),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Tap karke apni tasveer chuno",
                    color = Color(0xFF8E8E93),
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
