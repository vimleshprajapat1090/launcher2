package com.iphone.launcher

import android.content.Intent
import android.os.BatteryManager
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

// ---------------------------------------------------------------
// LIVE DATA: ek hi jagah se time aur battery (widgets sab yahin se padhte hain)
// ---------------------------------------------------------------

// Time: har minute, screen on, unlock aur time/date badalne par turant update
object LiveClock {
    var now by mutableStateOf(System.currentTimeMillis())
    fun refresh() {
        now = System.currentTimeMillis()
    }
}

object LiveBattery {
    var level by mutableStateOf(-1)
    var charging by mutableStateOf(false)
    fun update(i: Intent?) {
        if (i == null) return
        val lv = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val sc = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        if (lv >= 0 && sc > 0) level = lv * 100 / sc
        val st = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        charging = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL
    }
}

// ---------------------------------------------------------------
// WEATHER: animated background + live temperature + forecast
// ---------------------------------------------------------------

fun weatherEmoji(code: Int, isDay: Boolean): String = when (code) {
    0 -> if (isDay) "\u2600\uFE0F" else "\uD83C\uDF19"
    1, 2 -> if (isDay) "\uD83C\uDF24\uFE0F" else "\u2601\uFE0F"
    3 -> "\u2601\uFE0F"
    45, 48 -> "\uD83C\uDF2B\uFE0F"
    51, 53, 55, 56, 57 -> "\uD83C\uDF26\uFE0F"
    61, 63, 65, 66, 67, 80, 81, 82 -> "\uD83C\uDF27\uFE0F"
    71, 73, 75, 77, 85, 86 -> "\u2744\uFE0F"
    95, 96, 99 -> "\u26C8\uFE0F"
    else -> "\uD83C\uDF21\uFE0F"
}

// 0 clear, 1 cloudy, 2 fog, 3 rain, 4 snow, 5 thunder
private fun skyKind(code: Int): Int = when (code) {
    0, 1 -> 0
    2, 3 -> 1
    45, 48 -> 2
    51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82 -> 3
    71, 73, 75, 77, 85, 86 -> 4
    95, 96, 99 -> 5
    else -> 1
}

private fun skyTop(kind: Int, day: Boolean): Color = when (kind) {
    0 -> if (day) Color(0xFF2F80ED) else Color(0xFF080C20)
    1 -> if (day) Color(0xFF4E6A8A) else Color(0xFF111826)
    2 -> if (day) Color(0xFF8A98A5) else Color(0xFF2A323A)
    3 -> if (day) Color(0xFF2C3E50) else Color(0xFF0C141C)
    4 -> if (day) Color(0xFF7F98B4) else Color(0xFF1A2430)
    else -> Color(0xFF151827)
}

private fun skyBottom(kind: Int, day: Boolean): Color = when (kind) {
    0 -> if (day) Color(0xFF6DC8FF) else Color(0xFF1C2B5E)
    1 -> if (day) Color(0xFF9DB4CC) else Color(0xFF2A3548)
    2 -> if (day) Color(0xFFC9D2DA) else Color(0xFF4A555F)
    3 -> if (day) Color(0xFF58728C) else Color(0xFF26384A)
    4 -> if (day) Color(0xFFDCE7F3) else Color(0xFF4A6078)
    else -> Color(0xFF383D5A)
}

private class SkySeeds {
    val rx = FloatArray(44)
    val ry = FloatArray(44)
    val rs = FloatArray(44)

    init {
        val r = kotlin.random.Random(11)
        for (i in 0 until 44) {
            rx[i] = r.nextFloat()
            ry[i] = r.nextFloat()
            rs[i] = r.nextFloat()
        }
    }
}

private fun DrawScope.drawSky(kind: Int, day: Boolean, t: Float, s: SkySeeds) {
    val w = size.width
    val h = size.height
    val u = size.minDimension / 100f
    val twoPi = (2.0 * PI).toFloat()
    drawRect(Brush.verticalGradient(listOf(skyTop(kind, day), skyBottom(kind, day))))

    // saaf din: dhoop ki chamak
    if (kind == 0 && day) {
        val pulse = 0.88f + 0.12f * sin(t * twoPi)
        val c = Offset(w * 0.82f, h * 0.2f)
        drawCircle(
            Brush.radialGradient(listOf(Color(0xAAFFF2B0), Color.Transparent), center = c, radius = w * 0.6f * pulse),
            radius = w * 0.6f * pulse,
            center = c
        )
        drawCircle(Color(0xFFFFE9A0), radius = u * 8f, center = c)
    }

    // saaf raat: taare aur chaand
    if (kind == 0 && !day) {
        for (i in 0 until 40) {
            val a = 0.25f + 0.75f * (0.5f + 0.5f * sin((t + s.rs[i]) * twoPi))
            drawCircle(
                Color.White.copy(alpha = a),
                radius = u * (0.35f + s.rs[i] * 0.6f),
                center = Offset(s.rx[i] * w, s.ry[i] * h * 0.8f)
            )
        }
        val m = Offset(w * 0.82f, h * 0.2f)
        drawCircle(
            Brush.radialGradient(listOf(Color(0x55BFD0FF), Color.Transparent), center = m, radius = u * 24f),
            radius = u * 24f,
            center = m
        )
        drawCircle(Color(0xFFEFF3FF), radius = u * 6.5f, center = m)
    }

    // badal (halke se bahte hue)
    if (kind != 0) {
        val alpha = when (kind) {
            1 -> if (day) 0.30f else 0.12f
            2 -> 0.22f
            3, 5 -> 0.20f
            else -> 0.25f
        }
        val col = if (kind == 3 || kind == 5) Color(0xFF9AA7B5) else Color.White
        for (i in 0 until 4) {
            val speed = 1f
            val cx = (((s.rx[i] + t * speed) % 1f) * 1.5f - 0.25f) * w
            val cy = h * (0.12f + 0.2f * s.ry[i])
            val r = u * (11f + 7f * s.rs[i])
            drawCircle(col.copy(alpha = alpha), radius = r, center = Offset(cx, cy))
            drawCircle(col.copy(alpha = alpha), radius = r * 0.8f, center = Offset(cx + r * 0.9f, cy + r * 0.15f))
            drawCircle(col.copy(alpha = alpha), radius = r * 0.75f, center = Offset(cx - r * 0.9f, cy + r * 0.2f))
        }
    }

    // baarish / toofan: tirchhi boondein
    if (kind == 3 || kind == 5) {
        val line = Color(0xAAC8E4FF)
        for (i in 0 until 44) {
            val sp = 2 + (s.rs[i] * 2f).toInt()
            val x = s.rx[i] * w
            val y = ((s.ry[i] + t * sp) % 1f) * h
            drawLine(line, Offset(x, y), Offset(x - u * 1.4f, y + u * 6f), strokeWidth = u * 0.55f)
        }
    }

    // thunder ki chamak
    if (kind == 5) {
        val f = (t * 2f) % 1f
        if (f < 0.05f) drawRect(Color.White.copy(alpha = 0.35f * (1f - f / 0.05f)))
    }

    // barf
    if (kind == 4) {
        for (i in 0 until 40) {
            val sp = 1 + (s.rs[i] * 2f).toInt()
            val x = s.rx[i] * w + sin((t * sp + s.rs[i]) * twoPi) * u * 2.5f
            val y = ((s.ry[i] + t * sp) % 1f) * h
            drawCircle(Color.White.copy(alpha = 0.85f), radius = u * (0.7f + s.rs[i] * 0.9f), center = Offset(x, y))
        }
    }

    // kohra
    if (kind == 2) {
        for (i in 0 until 3) {
            val y = h * (0.25f + 0.25f * i) + sin((t + i * 0.33f) * twoPi) * u * 3f
            drawRect(Color.White.copy(alpha = 0.10f), topLeft = Offset(0f, y), size = androidx.compose.ui.geometry.Size(w, h * 0.22f))
        }
    }
}

@Composable
fun WeatherBody(weather: WeatherNow?, onClick: () -> Unit) {
    val inf = rememberInfiniteTransition(label = "wx")
    val t = inf.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(8000, easing = LinearEasing), RepeatMode.Restart),
        label = "wxt"
    )
    val code = weather?.code ?: 3
    val day = weather?.isDay ?: true
    val kind = skyKind(code)
    val seeds = remember { SkySeeds() }

    BoxWithConstraints(
        Modifier.fillMaxSize()
            .drawBehind { drawSky(kind, day, t.value, seeds) }
            .clickable { onClick() }
    ) {
        val tall = maxHeight
        val wide = maxWidth
        Column(
            Modifier.fillMaxSize().padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            if (weather == null) {
                Text("WEATHER", color = Color.White.copy(alpha = 0.9f), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text("--", color = Color.White, fontSize = 46.sp, fontWeight = FontWeight.Light)
                Text("Sheher set karne ke liye tap karo", color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
            } else {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(weather.city.uppercase(), color = Color.White.copy(alpha = 0.92f), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(weather.temp.toString() + "\u00B0", color = Color.White, fontSize = 46.sp, fontWeight = FontWeight.Light)
                    Text(
                        weatherEmoji(weather.code, weather.isDay) + " " + weather.desc,
                        color = Color.White,
                        fontSize = 14.sp
                    )
                    Text(
                        "H:" + weather.high + "\u00B0  L:" + weather.low + "\u00B0" +
                            (if (tall >= 170.dp) "  \u00B7  Feels " + weather.feels + "\u00B0" else ""),
                        color = Color.White.copy(alpha = 0.78f),
                        fontSize = 12.sp
                    )
                }
                if (tall >= 190.dp && weather.hours.isNotEmpty()) {
                    val n = ((wide - 28.dp) / 46.dp).toInt().coerceIn(2, 6)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        weather.hours.take(n).forEach { hp ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(hp.label, color = Color.White.copy(alpha = 0.8f), fontSize = 10.sp)
                                Text(weatherEmoji(hp.code, true), fontSize = 16.sp)
                                Text(hp.temp.toString() + "\u00B0", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                if (tall >= 300.dp && weather.days.isNotEmpty()) {
                    val rows = ((tall - 250.dp) / 30.dp).toInt().coerceIn(1, 4)
                    Column {
                        weather.days.drop(1).take(rows).forEach { dpt ->
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(dpt.label, color = Color.White, fontSize = 12.sp, modifier = Modifier.width(48.dp))
                                Text(weatherEmoji(dpt.code, true), fontSize = 14.sp)
                                Spacer(Modifier.weight(1f))
                                Text(
                                    dpt.lo.toString() + "\u00B0  " + dpt.hi.toString() + "\u00B0",
                                    color = Color.White.copy(alpha = 0.9f),
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
