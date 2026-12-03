package com.iphone.launcher

import android.content.ComponentName
import android.content.Context
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.telecom.TelecomManager
import android.view.KeyEvent
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

data class MediaInfo(
    val title: String,
    val artist: String,
    val playing: Boolean,
    val art: ImageBitmap?,
    val pkg: String = ""
)

class MediaWatcher(private val context: Context) {
    var info by mutableStateOf<MediaInfo?>(null)
    var dismissed by mutableStateOf(false)

    private var controller: MediaController? = null
    private var started = false
    private val msm = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
    private val cn = ComponentName(context, NotificationListener::class.java)
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())

    // Saare active sessions (widget / koi bhi music app) — sab pe callback lagta hai,
    // taaki title baad me aaye tab bhi island dikhe.
    private var sessions: List<MediaController> = emptyList()
    private val watched = HashMap<android.media.session.MediaSession.Token, MediaController>()

    private var lastRawArt: android.graphics.Bitmap? = null
    private var lastArt: ImageBitmap? = null
    private var lastPkg: String? = null

    private val callback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) {
            reselect()
        }

        override fun onPlaybackStateChanged(state: PlaybackState?) {
            reselect()
        }

        override fun onSessionDestroyed() {
            reselect()
        }
    }

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { list ->
        sync(list)
    }

    // Safety net: kuch apps session late/chupke se active karte hain, to har 3 sec me ek baar recheck.
    private val poll = object : Runnable {
        override fun run() {
            if (!started) return
            try {
                sync(msm.getActiveSessions(cn))
            } catch (e: Exception) {
            }
            handler.postDelayed(this, 3000)
        }
    }

    fun start() {
        if (started) return
        try {
            msm.addOnActiveSessionsChangedListener(sessionsListener, cn)
            started = true
            handler.removeCallbacks(poll)
            handler.postDelayed(poll, 3000)
            sync(msm.getActiveSessions(cn))
        } catch (e: Exception) {
        }
    }

    fun stop() {
        started = false
        handler.removeCallbacks(poll)
        try {
            msm.removeOnActiveSessionsChangedListener(sessionsListener)
        } catch (e: Exception) {
        }
        for (c in watched.values) {
            try {
                c.unregisterCallback(callback)
            } catch (e: Exception) {
            }
        }
        watched.clear()
        sessions = emptyList()
        controller = null
    }

    private fun sync(list: List<MediaController>?) {
        val current = list ?: emptyList()
        for (c in current) {
            val t = c.sessionToken
            if (!watched.containsKey(t)) {
                try {
                    c.registerCallback(callback)
                    watched[t] = c
                } catch (e: Exception) {
                }
            }
        }
        val alive = current.map { it.sessionToken }.toSet()
        val gone = watched.keys.filter { it !in alive }
        for (t in gone) {
            try {
                watched[t]?.unregisterCallback(callback)
            } catch (e: Exception) {
            }
            watched.remove(t)
        }
        sessions = current
        reselect()
    }

    private fun hasTitle(c: MediaController): Boolean {
        val md = c.metadata ?: return false
        return !md.getString(MediaMetadata.METADATA_KEY_TITLE).isNullOrBlank() ||
            !md.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE).isNullOrBlank()
    }

    private fun score(c: MediaController): Int {
        val st = c.playbackState?.state ?: PlaybackState.STATE_NONE
        val t = hasTitle(c)
        return when (st) {
            PlaybackState.STATE_PLAYING -> if (t) 100 else 80
            PlaybackState.STATE_BUFFERING, PlaybackState.STATE_CONNECTING -> if (t) 90 else 70
            PlaybackState.STATE_PAUSED -> if (t) 50 else 0
            else -> if (t) 10 else 0
        }
    }

    private fun reselect() {
        var best: MediaController? = null
        var bestScore = 0
        for (c in sessions) {
            val sc = score(c)
            if (sc > bestScore) {
                best = c
                bestScore = sc
            }
        }
        controller = best
        refresh()
    }

    private fun labelOf(pkg: String): String {
        return try {
            val pm = context.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        } catch (e: Exception) {
            "Music"
        }
    }

    private fun refresh() {
        val c = controller
        if (c != null) {
            val md = c.metadata
            val st = c.playbackState?.state ?: PlaybackState.STATE_NONE
            val playing = st == PlaybackState.STATE_PLAYING ||
                st == PlaybackState.STATE_BUFFERING || st == PlaybackState.STATE_CONNECTING
            val pkg = c.packageName ?: ""
            val title = md?.getString(MediaMetadata.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() }
                ?: md?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)?.takeIf { it.isNotBlank() }
                ?: labelOf(pkg)
            val artist = md?.getString(MediaMetadata.METADATA_KEY_ARTIST)?.takeIf { it.isNotBlank() }
                ?: md?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)?.takeIf { it.isNotBlank() }
                ?: md?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
                ?: ""
            val raw = md?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: md?.getBitmap(MediaMetadata.METADATA_KEY_ART)
                ?: md?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
            if (raw !== lastRawArt) {
                lastRawArt = raw
                lastArt = raw?.asImageBitmap()
            }
            val next = MediaInfo(title, artist, playing, lastArt, pkg)
            if (info != next) {
                info = next
                // sirf tab wapas dikhao jab gaana/state sach me badla (poll se har 3 sec nahi)
                if (playing) dismissed = false
            }
            if (pkg.isNotEmpty() && pkg != lastPkg) {
                lastPkg = pkg
                try {
                    context.getSharedPreferences("launcher", Context.MODE_PRIVATE)
                        .edit().putString("lastmediapkg", pkg).apply()
                } catch (e: Exception) {
                }
            }
        } else {
            val last = info
            if (last != null && last.playing) {
                info = last.copy(playing = false)
            }
        }
    }

    private fun sendKey(code: Int) {
        try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        } catch (e: Exception) {
        }
    }

    // Kisi ek music app ko seedha play key bhejo (jab abhi koi session active nahi)
    private fun sendKeyTo(pkg: String, code: Int) {
        try {
            val down = android.content.Intent(android.content.Intent.ACTION_MEDIA_BUTTON)
            down.setPackage(pkg)
            down.putExtra(android.content.Intent.EXTRA_KEY_EVENT, KeyEvent(KeyEvent.ACTION_DOWN, code))
            context.sendBroadcast(down)
            val up = android.content.Intent(android.content.Intent.ACTION_MEDIA_BUTTON)
            up.setPackage(pkg)
            up.putExtra(android.content.Intent.EXTRA_KEY_EVENT, KeyEvent(KeyEvent.ACTION_UP, code))
            context.sendBroadcast(up)
        } catch (e: Exception) {
        }
    }

    fun dismiss() {
        dismissed = true
    }

    fun playPause() {
        val c = controller
        val state = c?.playbackState?.state
        if (c != null && state != null &&
            state != PlaybackState.STATE_NONE && state != PlaybackState.STATE_STOPPED
        ) {
            if (state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING) {
                c.transportControls.pause()
            } else {
                c.transportControls.play()
            }
        } else {
            // Koi active session nahi: pichhli music app ko seedha PLAY bhejo, 1.5 sec me na chale to system key
            val pkg = lastPkg ?: try {
                context.getSharedPreferences("launcher", Context.MODE_PRIVATE).getString("lastmediapkg", null)
            } catch (e: Exception) {
                null
            }
            if (pkg != null) {
                sendKeyTo(pkg, KeyEvent.KEYCODE_MEDIA_PLAY)
                handler.postDelayed({
                    val st = controller?.playbackState?.state
                    if (st != PlaybackState.STATE_PLAYING && st != PlaybackState.STATE_BUFFERING) {
                        sendKey(KeyEvent.KEYCODE_MEDIA_PLAY)
                    }
                }, 1500)
            } else {
                sendKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            }
        }
        dismissed = false
    }

    fun next() {
        val c = controller
        if (c != null) c.transportControls.skipToNext() else sendKey(KeyEvent.KEYCODE_MEDIA_NEXT)
    }

    fun prev() {
        val c = controller
        if (c != null) c.transportControls.skipToPrevious() else sendKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
    }
}

@Composable
fun rememberNowTick(periodMs: Long = 500L): Long {
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(periodMs) {
        while (true) {
            now = System.currentTimeMillis()
            delay(periodMs)
        }
    }
    return now
}

fun timerMs(t: TimerInfo, now: Long): Long = if (t.countDown) t.whenMs - now else now - t.whenMs

fun timerFraction(t: TimerInfo, ms: Long): Float {
    return if (t.countDown) {
        (ms.toFloat() / TimerTotals.total(t.whenMs).toFloat()).coerceIn(0f, 1f)
    } else {
        ((ms / 1000L) % 60L).toFloat() / 60f
    }
}

fun DrawScope.drawRingArc(color: Color, frac: Float, stroke: Float, track: Color = Color(0x33FFFFFF)) {
    val inset = stroke / 2f
    val sz = Size(size.width - stroke, size.height - stroke)
    drawArc(track, 0f, 360f, false, Offset(inset, inset), sz, style = Stroke(stroke))
    if (frac > 0.005f) {
        drawArc(
            color, -90f, 360f * frac.coerceAtMost(1f), false, Offset(inset, inset), sz,
            style = Stroke(stroke, cap = StrokeCap.Round)
        )
    }
}

@Composable
fun rememberCallTime(): String {
    val now = rememberNowTick(1000L)
    val s = IslandCall.startMs
    return if (s > 0L) fmtDur(now - s) else ""
}

@Composable
fun DynamicIsland(
    media: MediaWatcher,
    call: CallInfo?,
    hasAccess: Boolean,
    onNeedAccess: () -> Unit,
    toast: ToastInfo? = null,
    showIdle: Boolean = true,
    timer: TimerInfo? = null
) {
    val ctx = LocalContext.current
    val info = if (media.dismissed) null else media.info
    var expanded by remember { mutableStateOf(false) }
    // Message padhte waqt island us notification ko pakad ke rakhta hai (auto-hide nahi hota)
    var heldToast by remember { mutableStateOf<ToastInfo?>(null) }
    val shownToast: ToastInfo? = heldToast ?: toast
    val lastTap = remember { longArrayOf(0L) }
    val dragSum = remember { floatArrayOf(0f) }
    val lastSec = remember { intArrayOf(1) }
    val recStart = IslandState.recording
    val nav = IslandState.nav
    val live = IslandEvents.live
    val event = IslandEvents.current
    val ringing = call != null && IslandCall.isRinging(call)
    val hiddenCall = call != null && IslandCall.hidden && !IslandCall.peek

    // 2 call, 8 event, 3 toast, 9 upar chhupa hua call, 5 recording, 4 timer, 6 nav, 7 live, 1 music
    val mode = when {
        call != null && ringing && !hiddenCall -> 2
        event != null -> 8
        shownToast != null -> 3
        hiddenCall -> 9
        call != null -> 2
        recStart > 0L -> 5
        timer != null -> 4
        nav != null -> 6
        live != null -> 7
        info != null -> 1
        else -> 0
    }
    if (mode == 0 && !showIdle) return

    val callBig = mode == 2 && (ringing || expanded || IslandCall.peek)
    val big = when (mode) {
        2 -> callBig
        1, 4, 7 -> expanded
        else -> false
    }

    LaunchedEffect(mode) { expanded = false }
    LaunchedEffect(expanded, mode) {
        if (expanded) {
            delay(if (mode == 2 || mode == 3) 8000L else 5000L)
            expanded = false
        }
    }
    LaunchedEffect(IslandCall.peek, IslandCall.touchStamp) {
        if (IslandCall.peek) {
            delay(7000L)
            IslandCall.peek = false
        }
    }

    LaunchedEffect(toast?.key) {
        val hk = heldToast?.key
        if (toast != null && hk != null && toast.key != hk) {
            heldToast = null
            expanded = false
        }
    }
    LaunchedEffect(expanded) {
        if (!expanded && heldToast != null) heldToast = null
    }

    val pulse = remember { Animatable(1f) }
    LaunchedEffect(shownToast?.key, event?.stamp) {
        if (shownToast != null || event != null) {
            pulse.snapTo(0.9f)
            pulse.animateTo(1f, spring(0.38f, 420f))
        }
    }

    // Naya state aate hi island halka sa "jelly" ki tarah dabke wapas aata hai (jaise iPhone)
    LaunchedEffect(mode) {
        if (mode != 0) {
            pulse.snapTo(0.94f)
            pulse.animateTo(1f, spring(0.42f, 380f))
        }
    }

    val targetW: Dp = when (mode) {
        1 -> if (expanded) 320.dp else 200.dp
        2 -> if (callBig) 340.dp else 214.dp
        3 -> if (expanded) 340.dp else 320.dp
        4 -> if (expanded) 330.dp else 200.dp
        5 -> 168.dp
        6 -> 230.dp
        7 -> if (expanded) 330.dp else 214.dp
        8 -> 216.dp
        9 -> 64.dp
        else -> 112.dp
    }
    val targetH: Dp = when (mode) {
        1 -> if (expanded) 124.dp else 36.dp
        2 -> if (callBig) 132.dp else 36.dp
        3 -> if (expanded) 158.dp else 88.dp
        4 -> if (expanded) 118.dp else 36.dp
        5 -> 34.dp
        6 -> 36.dp
        7 -> if (expanded) 120.dp else 36.dp
        8 -> 38.dp
        9 -> 9.dp
        else -> 32.dp
    }

    // Size ek spring se badhti hai (halka bounce, jaise iPhone), chhupe hue tab ke liye bada touch area alag
    val w by animateDpAsState(targetW, spring<Dp>(0.62f, 380f), label = "islandW")
    val h by animateDpAsState(targetH, spring<Dp>(0.62f, 380f), label = "islandH")
    val ow by animateDpAsState(if (mode == 9) 124.dp else targetW, spring<Dp>(0.62f, 380f), label = "islandOW")
    val oh by animateDpAsState(if (mode == 9) 34.dp else targetH, spring<Dp>(0.62f, 380f), label = "islandOH")
    val pw = minOf(w, ow).coerceAtLeast(0.dp)
    val ph = minOf(h, oh).coerceAtLeast(0.dp)
    val radius = minOf(ph / 2, 36.dp)

    // Do cheezein ek saath chal rahi hon to chhota gola (iPhone ki tarah) side me aata hai
    val present = ArrayList<Int>()
    if (call != null) present.add(2)
    if (recStart > 0L) present.add(5)
    if (timer != null) present.add(4)
    if (nav != null) present.add(6)
    if (live != null) present.add(7)
    if (info != null) present.add(1)
    val canSplit = !big && (mode == 1 || mode == 2 || mode == 4 || mode == 5 || mode == 6 || mode == 7)
    val myIdx = present.indexOf(mode)
    val secondary: Int? = if (canSplit && myIdx >= 0 && myIdx + 1 < present.size) present[myIdx + 1] else null
    if (secondary != null) lastSec[0] = secondary
    val side by animateDpAsState(if (secondary != null) 44.dp else 0.dp, spring<Dp>(0.7f, 400f), label = "islandSide")

    val sendIntent: (android.app.PendingIntent?) -> Unit = { pi ->
        try {
            pi?.send()
        } catch (e: Exception) {
        }
    }

    val openToast: () -> Unit = {
        sendIntent(shownToast?.intent)
        heldToast = null
        expanded = false
        IslandState.toast = null
    }
    val closeToast: () -> Unit = {
        heldToast = null
        expanded = false
        IslandState.toast = null
    }

    val onTap: () -> Unit = {
        when (mode) {
            0 -> if (!hasAccess) onNeedAccess()
            1 -> expanded = !expanded
            2 -> {
                IslandCall.touch()
                if (!ringing && !IslandCall.peek) expanded = !expanded
            }
            3 -> {
                // 1 tap = poora message padho (island bada), 2 tap (jaldi) = app/chat seedha khol do
                val now = System.currentTimeMillis()
                if (now - lastTap[0] < 380L) {
                    lastTap[0] = 0L
                    openToast()
                } else {
                    lastTap[0] = now
                    if (!expanded) {
                        heldToast = shownToast
                        expanded = true
                    }
                }
            }
            4 -> {
                if (expanded) {
                    sendIntent(timer?.intent)
                    expanded = false
                } else {
                    expanded = true
                }
            }
            6 -> sendIntent(nav?.intent)
            7 -> {
                if (expanded) {
                    sendIntent(live?.intent)
                    expanded = false
                } else {
                    expanded = true
                }
            }
            8 -> IslandEvents.current = null
            9 -> {
                IslandCall.peek = true
                IslandCall.touch()
            }
            else -> {}
        }
        Unit
    }

    // dir: -1 = upar swipe, +1 = neeche swipe
    val onSwipe: (Int) -> Unit = { dir ->
        if (dir < 0) {
            when (mode) {
                1 -> if (expanded) expanded = false else media.dismiss()
                2 -> {
                    if (IslandCall.peek) {
                        IslandCall.peek = false
                    } else if (expanded && !ringing) {
                        expanded = false
                    } else {
                        IslandCall.hidden = true
                        IslandCall.peek = false
                    }
                }
                3 -> closeToast()
                4, 7 -> if (expanded) expanded = false
                8 -> IslandEvents.current = null
                else -> {}
            }
        } else {
            when (mode) {
                1, 4, 7 -> expanded = true
                2 -> if (!ringing) expanded = true
                9 -> {
                    IslandCall.peek = true
                    IslandCall.touch()
                }
                else -> {}
            }
        }
        Unit
    }

    val onLong: () -> Unit = {
        if (mode == 0 && showIdle) SiriGlow.trigger(ctx)
        Unit
    }

    val tapRef by rememberUpdatedState(onTap)
    val swipeRef by rememberUpdatedState(onSwipe)
    val longRef by rememberUpdatedState(onLong)

    Row(verticalAlignment = Alignment.Top) {
        Spacer(Modifier.width(side))
        Box(
            Modifier.width(ow).height(oh)
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragStart = { dragSum[0] = 0f },
                        onDragEnd = {
                            val d = dragSum[0]
                            dragSum[0] = 0f
                            if (d < -30f) swipeRef(-1) else if (d > 30f) swipeRef(1)
                        },
                        onDragCancel = { dragSum[0] = 0f },
                        onVerticalDrag = { _, dy -> dragSum[0] += dy }
                    )
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onLongPress = { longRef() },
                        onTap = { tapRef() }
                    )
                },
            contentAlignment = Alignment.TopCenter
        ) {
            Box(
                Modifier.width(pw).height(ph)
                    .graphicsLayer {
                        scaleX = pulse.value
                        scaleY = pulse.value
                    }
                    .clip(RoundedCornerShape(radius))
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                // Content hamesha final size par bichha rehta hai; island badhte waqt wo andar se khulta dikhta hai
                Box(Modifier.requiredSize(targetW, targetH)) {
                    Crossfade(
                        targetState = mode * 10 + (if (big) 1 else 0),
                        modifier = Modifier.fillMaxSize(),
                        animationSpec = tween(220),
                        label = "islandContent"
                    ) { key ->
                        val m = key / 10
                        val b = key % 10 == 1
                        when (m) {
                            1 -> if (info != null) {
                                if (b) ExpandedMusic(info, media) else CompactMusic(info)
                            }
                            2 -> if (call != null) {
                                if (b) CallBig(call, ringing) else CallCompact(call)
                            }
                            3 -> if (shownToast != null) ToastContent(shownToast, expanded, openToast, closeToast)
                            4 -> if (timer != null) {
                                if (b) TimerBig(timer) else TimerContent(timer)
                            }
                            5 -> RecordingContent(recStart)
                            6 -> if (nav != null) NavContent(nav)
                            7 -> if (live != null) {
                                if (b) LiveBig(live) else LiveCompact(live)
                            }
                            8 -> if (event != null) EventContent(event)
                            9 -> TabContent()
                            else -> {}
                        }
                    }
                }
            }
        }
        Box(Modifier.width(side).height(36.dp)) {
            androidx.compose.animation.AnimatedVisibility(
                visible = secondary != null,
                modifier = Modifier.padding(start = 8.dp),
                enter = scaleIn(spring(0.55f, 380f)) + fadeIn(tween(160)),
                exit = scaleOut(tween(160)) + fadeOut(tween(160))
            ) {
                SplitBubble(lastSec[0], info, timer, nav, live)
            }
        }
    }
}

@Composable
fun SplitBubble(kind: Int, info: MediaInfo?, timer: TimerInfo?, nav: NavInfo?, live: LiveInfo?) {
    Box(
        Modifier.size(36.dp).clip(CircleShape).background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        when (kind) {
            1 -> if (info != null) {
                if (info.art != null) ArtImage(info, 24) else EqBars(info.playing, Color(0xFFFF9F0A))
            }
            2 -> Canvas(Modifier.size(18.dp)) { iconPhone(Color(0xFF30D158)) }
            4 -> if (timer != null) TimerRing(timer, 22)
            5 -> RecDot()
            6 -> if (nav != null && nav.icon != null) {
                Image(
                    bitmap = nav.icon,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp).clip(RoundedCornerShape(7.dp))
                )
            }
            7 -> if (live != null) LiveIcon(live, 26)
            else -> {}
        }
    }
}

@Composable
fun RecDot() {
    val inf = rememberInfiniteTransition(label = "recdot")
    val a by inf.animateFloat(
        0.3f, 1f,
        infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "recdotA"
    )
    Box(
        Modifier.size(12.dp).graphicsLayer { alpha = a }.clip(CircleShape).background(Color(0xFFFF3B30))
    )
}

@Composable
fun TimerRing(t: TimerInfo, sizeDp: Int) {
    val now = rememberNowTick(1000L)
    val frac = timerFraction(t, timerMs(t, now))
    Canvas(Modifier.size(sizeDp.dp)) { drawRingArc(Color(0xFFFF9F0A), frac, 4f) }
}

@Composable
fun TabContent() {
    val inf = rememberInfiniteTransition(label = "tab")
    val a by inf.animateFloat(
        0.35f, 1f,
        infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "tabA"
    )
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Box(
            Modifier.width(26.dp).height(3.dp)
                .graphicsLayer { alpha = a }
                .clip(RoundedCornerShape(2.dp))
                .background(Color(0xFF30D158))
        )
    }
}

@Composable
fun RingGlow() {
    val inf = rememberInfiniteTransition(label = "ringglow")
    val a by inf.animateFloat(
        0.1f, 0.9f,
        infiniteRepeatable(tween(650), RepeatMode.Reverse), label = "ringglowA"
    )
    Canvas(Modifier.fillMaxSize()) {
        drawRoundRect(
            Color(0xFF30D158),
            Offset(2f, 2f),
            Size(size.width - 4f, size.height - 4f),
            CornerRadius(36.dp.toPx()),
            style = Stroke(4f),
            alpha = a
        )
    }
}

@Composable
fun TimerContent(t: TimerInfo) {
    val now = rememberNowTick(500L)
    val ms = timerMs(t, now)
    val frac by animateFloatAsState(timerFraction(t, ms), tween(500, easing = LinearEasing), label = "timerFrac")
    val urgent = t.countDown && ms > 0L && ms <= 10000L
    val urgentTr = rememberInfiniteTransition(label = "timerUrgent")
    val urgentScale by urgentTr.animateFloat(
        1f,
        if (urgent) 1.16f else 1f,
        infiniteRepeatable(tween(450), RepeatMode.Reverse),
        label = "timerUrgentScale"
    )
    val orange = if (urgent) Color(0xFFFF453A) else Color(0xFFFF9F0A)
    Row(
        Modifier.fillMaxSize().padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Canvas(
            Modifier.size(20.dp).graphicsLayer {
                scaleX = urgentScale
                scaleY = urgentScale
            }
        ) { drawRingArc(orange, frac, 4f) }
        Text(
            t.title,
            color = Color.White,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
        )
        Text(fmtDur(ms), color = orange, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun TimerBig(t: TimerInfo) {
    val now = rememberNowTick(500L)
    val ms = timerMs(t, now)
    val frac by animateFloatAsState(timerFraction(t, ms), tween(500, easing = LinearEasing), label = "timerFracBig")
    val urgent = t.countDown && ms > 0L && ms <= 10000L
    val urgentTr = rememberInfiniteTransition(label = "timerUrgentBig")
    val urgentScale by urgentTr.animateFloat(
        1f,
        if (urgent) 1.08f else 1f,
        infiniteRepeatable(tween(450), RepeatMode.Reverse),
        label = "timerUrgentBigScale"
    )
    val orange = if (urgent) Color(0xFFFF453A) else Color(0xFFFF9F0A)
    Row(
        Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Text(
                t.title,
                color = Color(0xFF8E8E93),
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(fmtDur(ms), color = orange, fontSize = 36.sp, fontWeight = FontWeight.Light)
            Text("Tap karke app kholo", color = Color(0xFF636366), fontSize = 11.sp)
        }
        Canvas(
            Modifier.size(64.dp).graphicsLayer {
                scaleX = urgentScale
                scaleY = urgentScale
            }
        ) { drawRingArc(orange, frac, 9f) }
    }
}

@Composable
fun LiveIcon(l: LiveInfo, sizeDp: Int) {
    Box(Modifier.size(sizeDp.dp), contentAlignment = Alignment.Center) {
        if (l.icon != null) {
            Image(
                bitmap = l.icon,
                contentDescription = null,
                modifier = Modifier.size((sizeDp - 6).dp).clip(RoundedCornerShape(7.dp))
            )
        } else {
            Box(Modifier.size((sizeDp - 6).dp).clip(RoundedCornerShape(7.dp)).background(Color(0xFF3A3A3C)))
        }
        if (l.progress >= 0f) {
            Canvas(Modifier.fillMaxSize()) { drawRingArc(Color(0xFF30D158), l.progress, 3f) }
        }
    }
}

@Composable
fun LiveCompact(l: LiveInfo) {
    Row(
        Modifier.fillMaxSize().padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LiveIcon(l, 26)
        Text(
            if (l.title.isNotBlank()) l.title else l.text,
            color = Color.White,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
        )
        if (l.progress >= 0f) {
            Text(
                (l.progress * 100f).toInt().toString() + "%",
                color = Color(0xFF30D158),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        } else {
            EqBars(true, Color(0xFF30D158))
        }
    }
}

@Composable
fun LiveBig(l: LiveInfo) {
    Column(
        Modifier.fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LiveIcon(l, 46)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(
                    l.title,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    l.text,
                    color = Color(0xFF8E8E93),
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (l.progress >= 0f) {
            Box(
                Modifier.fillMaxWidth().height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color(0x33FFFFFF))
            ) {
                Box(
                    Modifier.fillMaxWidth(l.progress.coerceIn(0.03f, 1f)).fillMaxHeight()
                        .background(Color(0xFF30D158))
                )
            }
        } else {
            Text("Tap karke app kholo", color = Color(0xFF636366), fontSize = 11.sp)
        }
    }
}

@Composable
fun CompactMusic(info: MediaInfo) {
    Row(
        Modifier.fillMaxSize().padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ArtImage(info, 24)
        Crossfade(
            targetState = info.title,
            animationSpec = tween(300),
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
            label = "songTitle"
        ) { tt ->
            Text(
                tt,
                color = Color.White,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        EqBars(info.playing, if (info.playing) Color(0xFFFF9F0A) else Color(0xFF8E8E93))
    }
}

@Composable
fun CallCompact(call: CallInfo) {
    val dur = rememberCallTime()
    val green = Color(0xFF30D158)
    val ringingNow = IslandCall.isRinging(call)
    val ringTr = rememberInfiniteTransition(label = "callRing")
    val ringRot by ringTr.animateFloat(
        if (ringingNow) -12f else 0f,
        if (ringingNow) 12f else 0f,
        infiniteRepeatable(tween(110), RepeatMode.Reverse),
        label = "callRot"
    )
    val ringPulse by ringTr.animateFloat(
        1f,
        if (ringingNow) 1.18f else 1f,
        infiniteRepeatable(tween(500), RepeatMode.Reverse),
        label = "callPulse"
    )
    Row(
        Modifier.fillMaxSize().padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Canvas(
            Modifier.size(18.dp).graphicsLayer {
                rotationZ = ringRot
                scaleX = ringPulse
                scaleY = ringPulse
            }
        ) { iconPhone(green) }
        Text(
            call.title,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
        )
        if (dur.isNotEmpty()) {
            Text(dur, color = green, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        EqBars(true, green, Modifier.padding(start = 6.dp).size(width = 14.dp, height = 12.dp))
    }
}

@Composable
fun CallPill(color: Color, label: String, icon: Int, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(color).clickable { onClick() }
            .padding(horizontal = 18.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != 0) {
            Canvas(Modifier.size(16.dp)) {
                rotate(if (icon == 2) -135f else 0f, center) { iconPhone(Color.White) }
            }
            Spacer(Modifier.width(6.dp))
        }
        Text(label, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
fun CallBig(call: CallInfo, ringing: Boolean) {
    val ctx = LocalContext.current
    val dur = rememberCallTime()
    val green = Color(0xFF30D158)
    val red = Color(0xFFFF3B30)
    val initial = call.title.trim().firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "#"
    val avTr = rememberInfiniteTransition(label = "avatar")
    val avScale by avTr.animateFloat(
        1f,
        if (ringing) 1.10f else 1f,
        infiniteRepeatable(tween(650), RepeatMode.Reverse),
        label = "avatarScale"
    )
    Box(Modifier.fillMaxSize()) {
        if (ringing) RingGlow()
        Column(
            Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(40.dp)
                        .graphicsLayer {
                            scaleX = avScale
                            scaleY = avScale
                        }
                        .clip(CircleShape).background(Color(0xFF3A3A3C)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(initial, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(
                        call.title,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        if (ringing) {
                            if (call.text.isNotBlank()) call.text else "Incoming call"
                        } else {
                            if (dur.isNotEmpty()) dur else "Connecting..."
                        },
                        color = if (ringing) Color(0xFF8E8E93) else green,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!ringing) EqBars(true, green)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                if (call.actions.isEmpty()) {
                    if (ringing) {
                        CallPill(red, "Decline", 1) { endCall(ctx) }
                        CallPill(green, "Answer", 2) { answerCall(ctx) }
                    } else {
                        CallPill(red, "End call", 1) { endCall(ctx) }
                    }
                } else {
                    call.actions.take(3).forEach { a ->
                        val t = a.title.lowercase()
                        val bad = t.contains("decline") || t.contains("reject") || t.contains("hang") ||
                            t.contains("end") || t.contains("disconnect") || t.contains("cut")
                        val good = t.contains("answer") || t.contains("accept")
                        CallPill(if (bad) red else green, a.title, if (bad) 1 else if (good) 2 else 0) {
                            try {
                                a.intent?.send()
                            } catch (e: Exception) {
                            }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                Box(
                    Modifier.width(36.dp).height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color(0x44FFFFFF))
                )
            }
        }
    }
}

@Composable
fun ToastContent(t: ToastInfo, open: Boolean, onOpen: () -> Unit, onClose: () -> Unit) {
    if (!open) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (t.icon != null) {
                Image(
                    bitmap = t.icon,
                    contentDescription = null,
                    modifier = Modifier.size(38.dp).clip(RoundedCornerShape(10.dp))
                )
            }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(
                    t.title,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    t.text,
                    color = Color(0xFFB0B0B5),
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    } else {
        Column(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (t.icon != null) {
                    Image(
                        bitmap = t.icon,
                        contentDescription = null,
                        modifier = Modifier.size(30.dp).clip(RoundedCornerShape(8.dp))
                    )
                    Spacer(Modifier.width(10.dp))
                }
                Text(
                    t.title,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                t.text,
                color = Color(0xFFD1D1D6),
                fontSize = 13.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(top = 6.dp)
            )
            Row(Modifier.fillMaxWidth().height(34.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier.weight(1f).fillMaxHeight()
                        .clip(RoundedCornerShape(17.dp))
                        .background(Color(0xFF2C2C2E))
                        .clickable { onClose() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("Hatao", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                Box(
                    Modifier.weight(1f).fillMaxHeight()
                        .clip(RoundedCornerShape(17.dp))
                        .background(Color(0xFF30D158))
                        .clickable { onOpen() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("Kholo", color = Color.Black, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun ArtImage(info: MediaInfo, sizeDp: Int) {
    // Music rukne par art chhota ho jata hai, chalne par wapas bada (jaise iPhone)
    val artScale by animateFloatAsState(
        if (info.playing) 1f else 0.86f,
        spring(0.55f, 260f),
        label = "artScale"
    )
    if (info.art != null) {
        Image(
            bitmap = info.art,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(sizeDp.dp)
                .graphicsLayer {
                    scaleX = artScale
                    scaleY = artScale
                }
                .clip(RoundedCornerShape(8.dp))
        )
    } else {
        Box(
            Modifier.size(sizeDp.dp)
                .graphicsLayer {
                    scaleX = artScale
                    scaleY = artScale
                }
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF3A3A3C))
        )
    }
}

@Composable
fun ExpandedMusic(info: MediaInfo, media: MediaWatcher) {
    Column(
        Modifier.fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ArtImage(info, 48)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Crossfade(targetState = info.title, animationSpec = tween(300), label = "songTitleBig") { tt ->
                    Text(
                        tt,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    info.artist,
                    color = Color(0xFF8E8E93),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                "X",
                color = Color(0xFF8E8E93),
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { media.dismiss() }.padding(8.dp)
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            PlayerIcon(0) { media.prev() }
            PlayerIcon(if (info.playing) 2 else 1) { media.playPause() }
            PlayerIcon(3) { media.next() }
        }
    }
}

@Composable
fun PlayerIcon(kind: Int, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        if (pressed) 0.78f else 1f,
        spring(0.5f, 500f),
        label = "iconPress"
    )
    Canvas(
        Modifier.size(36.dp)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clickable(interactionSource = src, indication = null) { onClick() }
            .padding(6.dp)
    ) {
        val w = size.width
        val h = size.height
        when (kind) {
            0 -> {
                drawRect(Color.White, Offset(0f, 0f), Size(w * 0.15f, h))
                val p = Path().apply {
                    moveTo(w, 0f)
                    lineTo(w * 0.2f, h / 2f)
                    lineTo(w, h)
                    close()
                }
                drawPath(p, Color.White)
            }
            1 -> {
                val p = Path().apply {
                    moveTo(w * 0.1f, 0f)
                    lineTo(w, h / 2f)
                    lineTo(w * 0.1f, h)
                    close()
                }
                drawPath(p, Color.White)
            }
            2 -> {
                drawRect(Color.White, Offset(w * 0.12f, 0f), Size(w * 0.28f, h))
                drawRect(Color.White, Offset(w * 0.6f, 0f), Size(w * 0.28f, h))
            }
            else -> {
                drawRect(Color.White, Offset(w * 0.85f, 0f), Size(w * 0.15f, h))
                val p = Path().apply {
                    moveTo(0f, 0f)
                    lineTo(w * 0.8f, h / 2f)
                    lineTo(0f, h)
                    close()
                }
                drawPath(p, Color.White)
            }
        }
    }
}

fun answerCall(context: Context) {
    try {
        val tm = context.getSystemService(Context.TELECOM_SERVICE) as TelecomManager
        tm.acceptRingingCall()
    } catch (e: SecurityException) {
        Toast.makeText(context, "Home menu me Island aur Calls se call permission do", Toast.LENGTH_LONG).show()
    } catch (e: Exception) {
    }
}

fun endCall(context: Context) {
    try {
        if (Build.VERSION.SDK_INT >= 28) {
            val tm = context.getSystemService(Context.TELECOM_SERVICE) as TelecomManager
            tm.endCall()
        }
    } catch (e: SecurityException) {
        Toast.makeText(context, "Home menu me Island aur Calls se call permission do", Toast.LENGTH_LONG).show()
    } catch (e: Exception) {
    }
}
