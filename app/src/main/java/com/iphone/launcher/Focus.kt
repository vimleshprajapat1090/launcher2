package com.iphone.launcher

import android.app.NotificationManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// ---------------------------------------------------------------
// FOCUS MODES
// Off / Do Not Disturb / Work / Sleep
// - DND aur Sleep: kisi bhi app ka notification island, badge ya Notification Centre me nahi aata
// - Work: sirf tumhare chune hue apps ke notification aate hain
// - Phone ka system DND bhi saath me badalta hai (agar Policy access diya ho)
// Calls hamesha dikhte hain.
// ---------------------------------------------------------------
val FOCUS_MODES = listOf(
    "none" to "Off",
    "dnd" to "Do Not Disturb",
    "work" to "Work",
    "sleep" to "Sleep"
)

fun focusLabel(): String = FOCUS_MODES.firstOrNull { it.first == FocusStore.mode.value }?.second ?: "Off"

object FocusStore {
    val mode = mutableStateOf("none")
    val workApps = mutableStateOf<Set<String>>(emptySet())
    private var loaded = false
    private val timerHandler = Handler(Looper.getMainLooper())
    private var autoOffTask: Runnable? = null

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("launcher", Context.MODE_PRIVATE)

    fun setAutoOff(ctx: Context, minutes: Int) {
        autoOffTask?.let(timerHandler::removeCallbacks)
        autoOffTask = null
        if (minutes <= 0 || mode.value == "none") return
        val expectedMode = mode.value
        val appCtx = ctx.applicationContext
        val task = Runnable {
            if (mode.value == expectedMode) setMode(appCtx, "none")
            autoOffTask = null
        }
        autoOffTask = task
        timerHandler.postDelayed(task, minutes * 60_000L)
    }

    fun ensureLoaded(ctx: Context) {
        if (loaded) return
        loaded = true
        val p = prefs(ctx)
        mode.value = p.getString("focus", "none") ?: "none"
        workApps.value = (p.getString("focusapps", "") ?: "").split(",").filter { it.isNotBlank() }.toSet()
    }

    fun allows(pkg: String?): Boolean {
        return when (mode.value) {
            "none" -> true
            "work" -> pkg != null && pkg in workApps.value
            else -> false
        }
    }

    fun setMode(ctx: Context, m: String) {
        autoOffTask?.let(timerHandler::removeCallbacks)
        autoOffTask = null
        mode.value = m
        prefs(ctx).edit().putString("focus", m).apply()
        try {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.isNotificationPolicyAccessGranted) {
                val f = when (m) {
                    "none" -> NotificationManager.INTERRUPTION_FILTER_ALL
                    "sleep" -> NotificationManager.INTERRUPTION_FILTER_ALARMS
                    else -> NotificationManager.INTERRUPTION_FILTER_PRIORITY
                }
                nm.setInterruptionFilter(f)
            }
        } catch (e: Exception) {
        }
        try {
            IslandState.service?.refresh()
        } catch (e: Exception) {
        }
        Toast.makeText(ctx, "Focus: " + focusLabel(), Toast.LENGTH_SHORT).show()
        if (m == "none") {
            IslandEvents.post(IslandEvents.FOCUS_OFF, "Focus", "Off")
        } else {
            IslandEvents.post(IslandEvents.FOCUS_ON, focusLabel(), "On")
        }
    }

    fun toggleWorkApp(ctx: Context, pkg: String) {
        val cur = workApps.value
        val n = if (pkg in cur) cur - pkg else cur + pkg
        workApps.value = n
        prefs(ctx).edit().putString("focusapps", n.joinToString(",")).apply()
        try {
            IslandState.service?.refresh()
        } catch (e: Exception) {
        }
    }
}

@Composable
fun FocusDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    remember {
        FocusStore.ensureLoaded(ctx)
        0
    }
    var picking by remember { mutableStateOf(false) }
    var autoOffMinutes by remember { mutableStateOf(0) }
    val mode = FocusStore.mode.value
    val allowed = FocusStore.workApps.value
    val apps by produceState(initialValue = emptyList<AppItem>(), picking) {
        if (picking) value = withContext(Dispatchers.Default) { loadApps(ctx) }
    }
    val policyOk = try {
        (ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).isNotificationPolicyAccessGranted
    } catch (e: Exception) {
        false
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.clip(RoundedCornerShape(26.dp))
                .background(Color(0xF21C1C1E))
                .padding(18.dp)
        ) {
            if (!picking) {
                Text("Focus", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                FOCUS_MODES.forEach { m ->
                    val on = mode == m.first
                    Row(
                        Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (on) Color(0x330A84FF) else Color.Transparent)
                            .clickable { autoOffMinutes = 0; FocusStore.setMode(ctx, m.first) }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(m.second, color = Color.White, fontSize = 16.sp, modifier = Modifier.weight(1f))
                        if (on) Text("\u2713", color = Color(0xFF0A84FF), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(8.dp))
                val hint = when (mode) {
                    "dnd" -> "Koi notification nahi aayegi. Calls aati rahengi."
                    "work" -> "Sirf chune hue apps ki notification aayengi."
                    "sleep" -> "Raat ke liye: sirf alarm aur calls."
                    else -> "Sab notifications normal aa rahi hain."
                }
                Text(hint, color = Color(0xFFB0B0B5), fontSize = 12.sp)
                if (mode != "none") {
                    Spacer(Modifier.height(12.dp))
                    Text("Auto turn off", color = Color(0xFFB0B0B5), fontSize = 12.sp)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)) {
                        listOf(0 to "Off", 30 to "30 min", 60 to "1 hour", 120 to "2 hours").forEach { option ->
                            Text(
                                option.second,
                                color = if (autoOffMinutes == option.first) Color.White else Color(0xFFB0B0B5),
                                fontSize = 11.sp,
                                modifier = Modifier.clip(RoundedCornerShape(10.dp))
                                    .background(if (autoOffMinutes == option.first) Color(0xFF0A84FF) else Color(0x22FFFFFF))
                                    .clickable { autoOffMinutes = option.first; FocusStore.setAutoOff(ctx, option.first) }
                                    .padding(horizontal = 8.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
                if (mode == "work") {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0x22FFFFFF))
                            .clickable { picking = true }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Work ke allowed apps: " + allowed.size,
                            color = Color.White,
                            fontSize = 14.sp,
                            modifier = Modifier.weight(1f)
                        )
                        Text("\u203A", color = Color(0xFF8E8E93), fontSize = 18.sp)
                    }
                }
                if (!policyOk) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Phone ka DND bhi saath me chalane ke liye yahan tap karke access do",
                        color = Color(0xFF0A84FF),
                        fontSize = 12.sp,
                        modifier = Modifier.clickable {
                            openSettings(ctx, Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                        }
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    "Done",
                    color = Color(0xFF0A84FF),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { onDismiss() }.padding(vertical = 6.dp)
                )
            } else {
                Text("Work me kaunse apps allowed", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                LazyColumn(Modifier.height(380.dp)) {
                    items(apps) { app ->
                        Row(
                            Modifier.fillMaxWidth()
                                .clickable { FocusStore.toggleWorkApp(ctx, app.pkg) }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconImage(app, Modifier.size(36.dp))
                            Text(
                                app.label,
                                color = Color.White,
                                fontSize = 15.sp,
                                maxLines = 1,
                                modifier = Modifier.weight(1f).padding(horizontal = 12.dp)
                            )
                            if (app.pkg in allowed) {
                                Text("\u2713", color = Color(0xFF0A84FF), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Done",
                    color = Color(0xFF0A84FF),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { picking = false }.padding(vertical = 6.dp)
                )
            }
        }
    }
}
