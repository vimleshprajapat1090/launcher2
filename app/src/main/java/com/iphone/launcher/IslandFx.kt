package com.iphone.launcher

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.media.AudioRecordingConfiguration
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin

// ---------------------------------------------------------------
// ISLAND EVENTS: Silent / Ring / Airplane / Focus / Call Ended
// Chhoti si 2-3 sec ki animation, phir Island apne aap wapas chhoti ho jati hai.
// ---------------------------------------------------------------
class IslandEvent(val kind: Int, val title: String, val sub: String, val stamp: Long)

// Live Activity: delivery / cab / download jaisi chalti hui cheezein
class LiveInfo(
    val key: String,
    val pkg: String,
    val title: String,
    val text: String,
    val progress: Float,
    val intent: PendingIntent?,
    val icon: ImageBitmap?
)

object IslandEvents {
    const val SILENT = 1
    const val RING = 2
    const val PLANE_ON = 3
    const val PLANE_OFF = 4
    const val FOCUS_ON = 5
    const val FOCUS_OFF = 6
    const val CALL_END = 7
    const val UNLOCK = 8
    const val BT = 9

    var current by mutableStateOf<IslandEvent?>(null)
    var live by mutableStateOf<LiveInfo?>(null)
    var micOn by mutableStateOf(false)
    var camOn by mutableStateOf(false)

    private val btLast = HashMap<String, Long>()
    private var camCb: CameraManager.AvailabilityCallback? = null
    private var micCb: AudioManager.AudioRecordingCallback? = null
    private val camBusy = HashSet<String>()

    private val handler = Handler(Looper.getMainLooper())
    private var clearTask: Runnable? = null
    private var receiver: BroadcastReceiver? = null

    fun post(kind: Int, title: String, sub: String, ms: Long = 2600L) {
        val e = IslandEvent(kind, title, sub, System.currentTimeMillis())
        handler.post {
            current = e
            val old = clearTask
            if (old != null) handler.removeCallbacks(old)
            val t = Runnable {
                if (current === e) current = null
            }
            clearTask = t
            handler.postDelayed(t, ms)
        }
    }

    fun start(ctx: Context) {
        if (receiver != null) return
        val app = ctx.applicationContext
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) {
                if (i == null) return
                try {
                    when (i.action) {
                        AudioManager.RINGER_MODE_CHANGED_ACTION -> {
                            val am = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                            when (am.ringerMode) {
                                AudioManager.RINGER_MODE_SILENT -> post(SILENT, "Silent", "Mode on")
                                AudioManager.RINGER_MODE_VIBRATE -> post(SILENT, "Vibrate", "Mode on")
                                else -> post(RING, "Ring", "")
                            }
                        }
                        Intent.ACTION_AIRPLANE_MODE_CHANGED -> {
                            val on = i.getBooleanExtra("state", false)
                            if (on) post(PLANE_ON, "Airplane", "Mode on") else post(PLANE_OFF, "Airplane", "Mode off")
                        }
                        Intent.ACTION_USER_PRESENT -> post(UNLOCK, "Unlocked", "", 1600L)
                        "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED" -> {
                            val lvl = i.getIntExtra("android.bluetooth.device.extra.BATTERY_LEVEL", -1)
                            if (lvl in 0..100) {
                                var name = "Earbuds"
                                var addr = "x"
                                try {
                                    val d = i.getParcelableExtra<android.bluetooth.BluetoothDevice>(
                                        android.bluetooth.BluetoothDevice.EXTRA_DEVICE
                                    )
                                    if (d != null) {
                                        addr = d.address ?: "x"
                                        name = d.name ?: "Earbuds"
                                    }
                                } catch (e: Exception) {
                                }
                                val now = System.currentTimeMillis()
                                val last = btLast[addr] ?: 0L
                                if (now - last > 60_000L) {
                                    btLast[addr] = now
                                    post(BT, name, lvl.toString() + "%", 3200L)
                                }
                            }
                        }
                    }
                } catch (e: Exception) {
                }
            }
        }
        val f = IntentFilter()
        f.addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
        f.addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED)
        f.addAction(Intent.ACTION_USER_PRESENT)
        f.addAction("android.bluetooth.device.action.BATTERY_LEVEL_CHANGED")
        try {
            ContextCompat.registerReceiver(app, r, f, ContextCompat.RECEIVER_NOT_EXPORTED)
            receiver = r
        } catch (e: Exception) {
            receiver = null
        }
        startPrivacy(app)
    }

    // Privacy dots: camera (hara) aur mic (narangi) use ho raha ho to chhota dot
    private fun startPrivacy(app: Context) {
        val main = Handler(Looper.getMainLooper())
        try {
            val cm = app.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cb = object : CameraManager.AvailabilityCallback() {
                override fun onCameraUnavailable(cameraId: String) {
                    camBusy.add(cameraId)
                    camOn = camBusy.isNotEmpty()
                }

                override fun onCameraAvailable(cameraId: String) {
                    camBusy.remove(cameraId)
                    camOn = camBusy.isNotEmpty()
                }
            }
            cm.registerAvailabilityCallback(cb, main)
            camCb = cb
        } catch (e: Exception) {
        }
        try {
            val am = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val cb = object : AudioManager.AudioRecordingCallback() {
                override fun onRecordingConfigChanged(configs: MutableList<AudioRecordingConfiguration>?) {
                    micOn = configs != null && configs.isNotEmpty()
                }
            }
            am.registerAudioRecordingCallback(cb, main)
            micCb = cb
        } catch (e: Exception) {
        }
    }

    private fun stopPrivacy(app: Context) {
        try {
            val c = camCb
            if (c != null) {
                (app.getSystemService(Context.CAMERA_SERVICE) as CameraManager).unregisterAvailabilityCallback(c)
            }
        } catch (e: Exception) {
        }
        try {
            val c = micCb
            if (c != null) {
                (app.getSystemService(Context.AUDIO_SERVICE) as AudioManager).unregisterAudioRecordingCallback(c)
            }
        } catch (e: Exception) {
        }
        camCb = null
        micCb = null
        camBusy.clear()
        camOn = false
        micOn = false
    }

    fun stop(ctx: Context) {
        stopPrivacy(ctx.applicationContext)
        val r = receiver ?: return
        try {
            ctx.applicationContext.unregisterReceiver(r)
        } catch (e: Exception) {
        }
        receiver = null
    }
}

// ---------------------------------------------------------------
// CALL STATE: kab connect hui, Island upar (hidden) hai ya nahi
// ---------------------------------------------------------------
object IslandCall {
    var startMs by mutableStateOf(0L)
    var hidden by mutableStateOf(false)
    var peek by mutableStateOf(false)
    var touchStamp by mutableStateOf(0L)

    private var had = false
    private var lastTitle = ""

    fun isRinging(c: CallInfo): Boolean {
        if (c.ringing) return true
        val t = c.text.lowercase()
        if (t.contains("incoming") || t.contains("ringing")) return true
        return c.actions.any {
            val a = it.title.lowercase()
            a.contains("answer") || a.contains("accept")
        }
    }

    fun touch() {
        touchStamp = System.currentTimeMillis()
    }

    // NotificationListener se har update par bulao (main thread)
    fun sync(call: CallInfo?) {
        val now = System.currentTimeMillis()
        if (call != null) {
            val ringing = isRinging(call)
            if (!had) {
                had = true
                hidden = false
                peek = false
                startMs = if (ringing) 0L else now
            } else if (startMs == 0L && !ringing) {
                startMs = now
            }
            lastTitle = call.title
        } else if (had) {
            had = false
            val dur = if (startMs > 0L) now - startMs else 0L
            val sub = if (dur > 0L) fmtDur(dur) else lastTitle
            startMs = 0L
            hidden = false
            peek = false
            IslandEvents.post(IslandEvents.CALL_END, "Call Ended", sub, 3000L)
        }
    }
}

fun fmtDur(ms: Long): String {
    val total = (ms / 1000L).coerceAtLeast(0L)
    val h = total / 3600L
    val m = (total % 3600L) / 60L
    val s = total % 60L
    return if (h > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%02d:%02d", m, s)
    }
}

// Countdown timer ka total (ring ke liye): pehli baar dekhte waqt ka bacha hua time
object TimerTotals {
    private val map = HashMap<Long, Long>()
    fun total(whenMs: Long): Long {
        for ((k, tv) in map) {
            if (k - whenMs in -2500L..2500L) return tv
        }
        val t = (whenMs - System.currentTimeMillis()).coerceAtLeast(1000L)
        if (map.size > 20) map.clear()
        map[whenMs] = t
        return t
    }
}

// ---------------------------------------------------------------
// ICONS (sab code se bane, koi image file nahi)
// ---------------------------------------------------------------
fun DrawScope.iconPhone(color: Color) {
    val w = size.width
    val h = size.height
    drawArc(
        color, 200f, 140f, false,
        Offset(w * 0.08f, h * 0.18f), Size(w * 0.84f, w * 0.84f),
        style = Stroke(w * 0.2f, cap = StrokeCap.Round)
    )
    drawRoundRect(color, Offset(w * 0.04f, h * 0.5f), Size(w * 0.26f, h * 0.22f), CornerRadius(w * 0.06f))
    drawRoundRect(color, Offset(w * 0.70f, h * 0.5f), Size(w * 0.26f, h * 0.22f), CornerRadius(w * 0.06f))
}

fun DrawScope.iconBell(color: Color) {
    val w = size.width
    val h = size.height
    drawArc(color, 180f, 180f, true, Offset(w * 0.22f, h * 0.14f), Size(w * 0.56f, w * 0.56f))
    drawRect(color, Offset(w * 0.22f, h * 0.42f), Size(w * 0.56f, h * 0.24f))
    drawRoundRect(color, Offset(w * 0.12f, h * 0.64f), Size(w * 0.76f, h * 0.1f), CornerRadius(h * 0.05f))
    drawCircle(color, w * 0.09f, Offset(w * 0.5f, h * 0.86f))
}

fun DrawScope.iconSlash(color: Color) {
    val w = size.width
    val h = size.height
    drawLine(Color.Black, Offset(w * 0.1f, h * 0.1f), Offset(w * 0.9f, h * 0.9f), w * 0.22f, StrokeCap.Round)
    drawLine(color, Offset(w * 0.1f, h * 0.1f), Offset(w * 0.9f, h * 0.9f), w * 0.1f, StrokeCap.Round)
}

fun DrawScope.iconPlane(color: Color) {
    val w = size.width
    val h = size.height
    rotate(45f, Offset(w * 0.5f, h * 0.5f)) {
        drawRoundRect(color, Offset(w * 0.44f, h * 0.06f), Size(w * 0.12f, h * 0.88f), CornerRadius(w * 0.06f))
        val wing = Path().apply {
            moveTo(w * 0.5f, h * 0.34f)
            lineTo(w * 0.96f, h * 0.62f)
            lineTo(w * 0.96f, h * 0.72f)
            lineTo(w * 0.5f, h * 0.58f)
            lineTo(w * 0.04f, h * 0.72f)
            lineTo(w * 0.04f, h * 0.62f)
            close()
        }
        drawPath(wing, color)
        val tail = Path().apply {
            moveTo(w * 0.5f, h * 0.78f)
            lineTo(w * 0.74f, h * 0.93f)
            lineTo(w * 0.74f, h * 0.98f)
            lineTo(w * 0.5f, h * 0.9f)
            lineTo(w * 0.26f, h * 0.98f)
            lineTo(w * 0.26f, h * 0.93f)
            close()
        }
        drawPath(tail, color)
    }
}

fun DrawScope.iconLock(color: Color, open: Float) {
    val w = size.width
    val h = size.height
    drawRoundRect(color, Offset(w * 0.2f, h * 0.45f), Size(w * 0.6f, h * 0.45f), CornerRadius(w * 0.1f))
    rotate(-28f * open, Offset(w * 0.32f, h * 0.45f)) {
        translate(0f, -h * 0.1f * open) {
            drawArc(
                color, 180f, 180f, false, Offset(w * 0.32f, h * 0.1f), Size(w * 0.36f, w * 0.36f),
                style = Stroke(w * 0.1f, cap = StrokeCap.Round)
            )
            drawLine(color, Offset(w * 0.32f, h * 0.28f), Offset(w * 0.32f, h * 0.46f), w * 0.1f)
            drawLine(color, Offset(w * 0.68f, h * 0.28f), Offset(w * 0.68f, h * 0.46f), w * 0.1f)
        }
    }
}

fun DrawScope.iconHeadphones(color: Color) {
    val w = size.width
    val h = size.height
    drawArc(
        color, 180f, 180f, false, Offset(w * 0.16f, h * 0.12f), Size(w * 0.68f, w * 0.68f),
        style = Stroke(w * 0.1f, cap = StrokeCap.Round)
    )
    drawRoundRect(color, Offset(w * 0.08f, h * 0.46f), Size(w * 0.2f, h * 0.38f), CornerRadius(w * 0.08f))
    drawRoundRect(color, Offset(w * 0.72f, h * 0.46f), Size(w * 0.2f, h * 0.38f), CornerRadius(w * 0.08f))
}

fun DrawScope.iconMoon(color: Color) {
    val w = size.width
    val h = size.height
    drawCircle(color, w * 0.36f, Offset(w * 0.5f, h * 0.5f))
    drawCircle(Color.Black, w * 0.32f, Offset(w * 0.67f, h * 0.36f))
}

// ---------------------------------------------------------------
// EQUALIZER: music / call chalte waqt 4 naachti hui bars
// ---------------------------------------------------------------
@Composable
fun EqBars(playing: Boolean, color: Color, modifier: Modifier = Modifier.size(width = 18.dp, height = 14.dp)) {
    val inf = rememberInfiniteTransition(label = "eq")
    val a by inf.animateFloat(
        0.25f, 1f,
        infiniteRepeatable(tween(520, easing = LinearEasing), RepeatMode.Reverse), label = "eqA"
    )
    val b by inf.animateFloat(
        0.3f, 1f,
        infiniteRepeatable(tween(380, easing = LinearEasing), RepeatMode.Reverse), label = "eqB"
    )
    val c by inf.animateFloat(
        0.2f, 1f,
        infiniteRepeatable(tween(640, easing = LinearEasing), RepeatMode.Reverse), label = "eqC"
    )
    val d by inf.animateFloat(
        0.35f, 1f,
        infiniteRepeatable(tween(450, easing = LinearEasing), RepeatMode.Reverse), label = "eqD"
    )
    Canvas(modifier) {
        val bw = size.width / 7f
        val vals = floatArrayOf(a, b, c, d)
        for (i in 0..3) {
            val f = if (playing) vals[i] else 0.2f
            val bh = size.height * f
            drawRoundRect(
                color,
                Offset(i * 2f * bw, size.height - bh),
                Size(bw, bh),
                CornerRadius(bw / 2f)
            )
        }
    }
}

// ---------------------------------------------------------------
// EVENT CONTENT (Silent / Airplane / Focus / Call Ended)
// ---------------------------------------------------------------
@Composable
fun EventContent(ev: IslandEvent) {
    val t = remember(ev.stamp) { Animatable(0f) }
    val shake = remember(ev.stamp) { Animatable(0f) }
    LaunchedEffect(ev.stamp) {
        t.snapTo(0f)
        t.animateTo(1f, spring(0.45f, 200f))
    }
    LaunchedEffect(ev.stamp) {
        shake.snapTo(0f)
        delay(180)
        shake.animateTo(1f, tween(800, easing = LinearEasing))
    }
    val kind = ev.kind
    val tint = when (kind) {
        IslandEvents.SILENT -> Color(0xFFFF453A)
        IslandEvents.RING -> Color.White
        IslandEvents.PLANE_ON -> Color(0xFFFF9F0A)
        IslandEvents.PLANE_OFF -> Color(0xFF8E8E93)
        IslandEvents.FOCUS_ON -> Color(0xFFBF5AF2)
        IslandEvents.FOCUS_OFF -> Color(0xFF8E8E93)
        IslandEvents.UNLOCK -> Color.White
        IslandEvents.BT -> Color(0xFF0A84FF)
        else -> Color(0xFFFF3B30)
    }
    Row(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Canvas(
            Modifier.size(24.dp).graphicsLayer {
                val s = t.value.coerceAtLeast(0f)
                scaleX = s
                scaleY = s
            }
        ) {
            when (kind) {
                IslandEvents.SILENT, IslandEvents.RING -> {
                    val ang = (sin(shake.value * PI.toFloat() * 7f) * 22f * (1f - shake.value))
                    rotate(ang, Offset(size.width * 0.5f, size.height * 0.12f)) {
                        iconBell(tint)
                    }
                    if (kind == IslandEvents.SILENT) iconSlash(tint)
                }
                IslandEvents.PLANE_ON, IslandEvents.PLANE_OFF -> {
                    val dx = (1f - t.value.coerceIn(0f, 1f)) * -size.width
                    translate(dx, 0f) {
                        iconPlane(tint)
                    }
                }
                IslandEvents.FOCUS_ON, IslandEvents.FOCUS_OFF -> {
                    rotate((1f - t.value.coerceIn(0f, 1f)) * -60f, center) {
                        iconMoon(tint)
                    }
                }
                IslandEvents.UNLOCK -> {
                    iconLock(tint, t.value.coerceIn(0f, 1f))
                }
                IslandEvents.BT -> {
                    iconHeadphones(tint)
                }
                else -> {
                    rotate(135f * t.value.coerceIn(0f, 1f), center) {
                        iconPhone(tint)
                    }
                }
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                ev.title,
                color = if (kind == IslandEvents.CALL_END) Color(0xFFFF453A) else Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (ev.sub.isNotBlank()) {
                Text(
                    ev.sub,
                    color = Color(0xFF8E8E93),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

// ---------------------------------------------------------------
// SIRI GLOW: screen ke kinaaron par ghoomti rangeen roshni
// Island par long-press karo: glow aata hai aur voice assistant khulta hai.
// ---------------------------------------------------------------
object SiriGlow {
    var active by mutableStateOf(false)
    var stamp by mutableStateOf(0L)

    fun trigger(ctx: Context, openAssistant: Boolean = true) {
        stamp = System.currentTimeMillis()
        active = true
        if (!openAssistant) return
        val app = ctx.applicationContext
        Handler(Looper.getMainLooper()).postDelayed({
            var ok = false
            try {
                val i = Intent(Intent.ACTION_ASSIST)
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                app.startActivity(i)
                ok = true
            } catch (e: Exception) {
            }
            if (!ok) {
                try {
                    val i = Intent(Intent.ACTION_VOICE_COMMAND)
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    app.startActivity(i)
                    ok = true
                } catch (e: Exception) {
                }
            }
            if (!ok) Toast.makeText(app, "Voice assistant nahi mila", Toast.LENGTH_SHORT).show()
        }, 650L)
    }
}

@Composable
fun SiriGlowLayer() {
    if (SiriGlow.active) SiriGlowContent()
}

@Composable
private fun SiriGlowContent() {
    val appear = remember { Animatable(0f) }
    LaunchedEffect(SiriGlow.stamp) {
        appear.snapTo(0f)
        appear.animateTo(1f, tween(450))
        delay(2300)
        appear.animateTo(0f, tween(600))
        SiriGlow.active = false
    }
    val inf = rememberInfiniteTransition(label = "siri")
    val rot by inf.animateFloat(
        0f, 360f,
        infiniteRepeatable(tween(2600, easing = LinearEasing)), label = "siriRot"
    )
    Canvas(Modifier.fillMaxSize()) {
        val a = appear.value
        if (a <= 0.01f) return@Canvas
        val cx = size.width / 2f
        val cy = size.height / 2f
        val cols = intArrayOf(
            0xFFFF375F.toInt(), 0xFFFF9F0A.toInt(), 0xFFFFD60A.toInt(),
            0xFF30D158.toInt(), 0xFF0A84FF.toInt(), 0xFFBF5AF2.toInt(), 0xFFFF375F.toInt()
        )
        val sg = android.graphics.SweepGradient(cx, cy, cols, null)
        val m = android.graphics.Matrix()
        m.postRotate(rot, cx, cy)
        sg.setLocalMatrix(m)
        val brush = ShaderBrush(sg)
        val widths = floatArrayOf(46f, 28f, 15f, 6f)
        val alphas = floatArrayOf(0.12f, 0.2f, 0.4f, 0.95f)
        val corner = 56f
        for (i in 0..3) {
            val sw = widths[i]
            drawRoundRect(
                brush = brush,
                topLeft = Offset(sw / 2f, sw / 2f),
                size = Size(size.width - sw, size.height - sw),
                cornerRadius = CornerRadius(corner),
                alpha = alphas[i] * a,
                style = Stroke(width = sw)
            )
        }
    }
}
