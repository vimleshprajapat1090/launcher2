package com.iphone.launcher

import android.app.ActivityManager
import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ---------------------------------------------------------------
// RECENTS
// 1) Usage access mila ho to Android ke sach me recent apps (last 12 ghante)
// 2) Nahi mila to launcher se kholi gayi apps ki list
// ---------------------------------------------------------------
object Recents {
    var launcherList by mutableStateOf<List<String>>(emptyList())

    fun load(p: SharedPreferences) {
        launcherList = (p.getString("recents", "") ?: "").split(",").filter { it.isNotBlank() }
    }

    fun noteLaunched(p: SharedPreferences, pkg: String) {
        val l = (listOf(pkg) + launcherList.filter { it != pkg }).take(15)
        launcherList = l
        p.edit().putString("recents", l.joinToString(",")).apply()
    }

    fun remove(p: SharedPreferences, pkg: String) {
        val l = launcherList.filter { it != pkg }
        launcherList = l
        p.edit().putString("recents", l.joinToString(",")).apply()
    }

    fun clear(p: SharedPreferences) {
        launcherList = emptyList()
        p.edit().putString("recents", "").apply()
    }

    fun hasUsageAccess(context: Context): Boolean {
        return try {
            val ops = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
            val mode = ops.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                android.os.Process.myUid(),
                context.packageName
            )
            mode == AppOpsManager.MODE_ALLOWED
        } catch (e: Exception) {
            false
        }
    }

    private fun usageRecent(context: Context): List<String> {
        return try {
            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val now = System.currentTimeMillis()
            val ev = usm.queryEvents(now - 12L * 3600L * 1000L, now)
            val last = HashMap<String, Long>()
            val e = UsageEvents.Event()
            while (ev.hasNextEvent()) {
                ev.getNextEvent(e)
                if (e.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND) {
                    last[e.packageName] = e.timeStamp
                }
            }
            last.entries.sortedByDescending { it.value }.map { it.key }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun ordered(context: Context, apps: List<AppItem>): List<AppItem> {
        val usage = if (hasUsageAccess(context)) usageRecent(context) else emptyList()
        val keys = (usage + launcherList).distinct()
        return keys
            .filter { it != context.packageName }
            .mapNotNull { k -> apps.firstOrNull { it.pkg == k } }
            .take(12)
    }

    fun kill(context: Context, pkg: String) {
        try {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            am.killBackgroundProcesses(pkg)
        } catch (e: Exception) {
        }
    }
}

// ---------------------------------------------------------------
// APP SWITCHER
// Cards: tap = app kholo, upar swipe = band karo (background process bhi kill)
// ---------------------------------------------------------------
@Composable
fun AppSwitcher(
    apps: List<AppItem>,
    onOpen: (AppItem) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val prefs = remember { context.getSharedPreferences("launcher", Context.MODE_PRIVATE) }
    val cards = remember { mutableStateListOf<AppItem>() }
    var loaded by remember { mutableStateOf(false) }
    val usageOk = remember { Recents.hasUsageAccess(context) }

    BackHandler(enabled = true) { onClose() }

    LaunchedEffect(Unit) {
        val l = withContext(Dispatchers.IO) { Recents.ordered(context, apps) }
        cards.clear()
        cards.addAll(l)
        loaded = true
    }

    Box(
        Modifier.fillMaxSize()
            .frostedAuto(Color(0xCC000000), Color(0xF2101014))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onClose() }
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val cardH = minOf(maxHeight * 0.6f, 520.dp)
            val cardW = cardH * 0.62f
            val side = (maxWidth - cardW) / 2f

            if (loaded && cards.isEmpty()) {
                Text(
                    "Koi recent app nahi",
                    color = Color(0xFFB0B0B5),
                    fontSize = 16.sp,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            LazyRow(
                modifier = Modifier.fillMaxWidth().align(Alignment.Center),
                contentPadding = PaddingValues(horizontal = side.coerceAtLeast(16.dp)),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(cards, key = { it.pkg }) { app ->
                    SwitcherCard(
                        app = app,
                        w = cardW,
                        h = cardH,
                        onOpen = { onOpen(app) },
                        onDismiss = {
                            cards.remove(app)
                            Recents.remove(prefs, app.pkg)
                            Recents.kill(context, app.pkg)
                            Fx.close(view)
                        }
                    )
                }
            }

            Column(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (!usageOk) {
                    Text(
                        "Asli recents ke liye Usage access do",
                        color = Color(0xFF0A84FF),
                        fontSize = 13.sp,
                        modifier = Modifier
                            .clickable {
                                try {
                                    context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                                } catch (e: Exception) {
                                }
                            }
                            .padding(8.dp)
                    )
                }
                if (cards.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Sab band karo",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color(0x33FFFFFF))
                            .clickable {
                                for (a in cards.toList()) Recents.kill(context, a.pkg)
                                cards.clear()
                                Recents.clear(prefs)
                                Fx.close(view)
                            }
                            .padding(horizontal = 24.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SwitcherCard(
    app: AppItem,
    w: Dp,
    h: Dp,
    onOpen: () -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val offY = remember { Animatable(0f) }
    val hPx = with(LocalDensity.current) { h.toPx() }
    val dismissRef = rememberUpdatedState(onDismiss)
    var bounds by remember { mutableStateOf<Rect?>(null) }

    Column(
        Modifier.width(w)
            .graphicsLayer {
                translationY = offY.value
                alpha = (1f + offY.value / hPx).coerceIn(0f, 1f)
            }
            .onGloballyPositioned { bounds = it.boundsInWindow() }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = {
                        scope.launch {
                            if (offY.value < -hPx * 0.22f) {
                                offY.animateTo(-hPx, tween(160))
                                dismissRef.value()
                            } else {
                                offY.animateTo(0f, spring())
                            }
                        }
                    },
                    onDragCancel = {
                        scope.launch { offY.animateTo(0f, spring()) }
                    },
                    onVerticalDrag = { change, dy ->
                        change.consume()
                        scope.launch { offY.snapTo((offY.value + dy).coerceAtMost(0f)) }
                    }
                )
            }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                val b = bounds
                if (b != null) {
                    LaunchAnchor.x = b.left.toInt()
                    LaunchAnchor.y = b.top.toInt()
                    LaunchAnchor.w = b.width.toInt()
                    LaunchAnchor.h = b.height.toInt()
                    LaunchAnchor.valid = true
                }
                onOpen()
            },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            Modifier.fillMaxWidth().padding(bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconImage(app, Modifier.size(26.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                app.label,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Start
            )
        }
        Box(
            Modifier.width(w).height(h)
                .clip(RoundedCornerShape(28.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF3A3A3C), Color(0xFF1C1C1E))))
                .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(28.dp)),
            contentAlignment = Alignment.Center
        ) {
            IconImage(app, Modifier.size(w * 0.45f))
        }
    }
}
