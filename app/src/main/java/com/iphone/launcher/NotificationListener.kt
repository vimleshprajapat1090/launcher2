package com.iphone.launcher

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap

data class CallAction(val title: String, val intent: PendingIntent?)

data class CallInfo(
    val title: String,
    val text: String,
    val actions: List<CallAction>,
    val ringing: Boolean = false
)

class TimerInfo(
    val title: String,
    val whenMs: Long,
    val countDown: Boolean,
    val intent: PendingIntent?,
    val actions: List<CallAction> = emptyList()
)

class ToastInfo(
    val key: String,
    val pkg: String,
    val title: String,
    val text: String,
    val intent: PendingIntent?,
    val icon: ImageBitmap?
)

class NavInfo(
    val title: String,
    val text: String,
    val intent: PendingIntent?,
    val icon: ImageBitmap?
)

object IslandState {
    var call by mutableStateOf<CallInfo?>(null)
    var recording by mutableStateOf(0L)
    var nav by mutableStateOf<NavInfo?>(null)
    var badges by mutableStateOf<Map<String, Int>>(emptyMap())
    var toast by mutableStateOf<ToastInfo?>(null)
    var timer by mutableStateOf<TimerInfo?>(null)
    var launcherVisible by mutableStateOf(true)
    var service: NotificationListener? = null
    var launcherView: java.lang.ref.WeakReference<android.view.View>? = null

    // Launcher ki window sach me screen pe dikh rahi hai ya nahi (floating / split window me bhi sahi)
    fun launcherReallyVisible(): Boolean {
        val v = launcherView?.get() ?: return false
        return v.isAttachedToWindow &&
            v.windowVisibility == android.view.View.VISIBLE &&
            v.visibility == android.view.View.VISIBLE
    }

    private var mediaInstance: MediaWatcher? = null

    fun media(context: Context): MediaWatcher {
        val m = mediaInstance
        if (m != null) return m
        val n = MediaWatcher(context.applicationContext)
        mediaInstance = n
        return n
    }
}

private fun boltIcon(color: Int): ImageBitmap {
    val bmp = android.graphics.Bitmap.createBitmap(96, 96, android.graphics.Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(bmp)
    val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    p.color = color
    c.drawRoundRect(android.graphics.RectF(0f, 0f, 96f, 96f), 24f, 24f, p)
    p.color = 0xFFFFFFFF.toInt()
    val path = android.graphics.Path()
    path.moveTo(54f, 12f)
    path.lineTo(24f, 54f)
    path.lineTo(46f, 54f)
    path.lineTo(40f, 84f)
    path.lineTo(72f, 40f)
    path.lineTo(50f, 40f)
    path.close()
    c.drawPath(path, p)
    return bmp.asImageBitmap()
}

class NotificationListener : NotificationListenerService() {
    private val handler = Handler(Looper.getMainLooper())
    private var overlay: IslandOverlay? = null

    // Menu ka "Doosre apps ke upar Island" switch yahin se asli me chalta / band hota hai
    private val launcherPrefs: SharedPreferences by lazy {
        getSharedPreferences("launcher", Context.MODE_PRIVATE)
    }

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "overlayisland") handler.post { ensureOverlay() }
    }

    private fun overlayWanted(): Boolean = launcherPrefs.getBoolean("overlayisland", true)

    private var lastPlugged = false
    private var lastLevel = -1

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent != null) handleBattery(intent, false)
        }
    }

    private fun handleBattery(i: Intent, silent: Boolean) {
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        if (level < 0 || scale <= 0) return
        val pct = level * 100 / scale
        val plugged = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        if (!silent) {
            if (plugged && !lastPlugged) {
                showBatteryToast("Charging", pct.toString() + "% battery", 0xFF30D158.toInt())
            } else if (plugged && pct >= 100 && lastLevel in 0..99) {
                showBatteryToast("Fully charged", "Battery 100%", 0xFF30D158.toInt())
            } else if (!plugged && pct <= 20 && lastLevel > 20) {
                showBatteryToast("Battery low", pct.toString() + "% bacha hai", 0xFFFF453A.toInt())
            }
        }
        lastPlugged = plugged
        lastLevel = pct
    }

    private fun showBatteryToast(title: String, text: String, color: Int) {
        val icon: ImageBitmap? = try {
            boltIcon(color)
        } catch (e: Exception) {
            null
        }
        val info = ToastInfo("battery" + System.currentTimeMillis(), packageName, title, text, null, icon)
        handler.post { IslandState.toast = info }
        handler.postDelayed({
            if (IslandState.toast?.key == info.key) IslandState.toast = null
        }, 4000L)
    }

    override fun onCreate() {
        super.onCreate()
        IslandState.service = this
        FocusStore.ensureLoaded(this)
        registerAudio()
        try {
            launcherPrefs.registerOnSharedPreferenceChangeListener(prefListener)
        } catch (e: Exception) {
        }
        try {
            val sticky = registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            if (sticky != null) handleBattery(sticky, true)
        } catch (e: Exception) {
        }
    }

    override fun onDestroy() {
        try {
            launcherPrefs.unregisterOnSharedPreferenceChangeListener(prefListener)
        } catch (e: Exception) {
        }
        try {
            unregisterReceiver(batteryReceiver)
        } catch (e: Exception) {
        }
        try {
            overlay?.hide()
        } catch (e: Exception) {
        }
        overlay = null
        unregisterAudio()
        IslandEvents.stop(this)
        IslandState.service = null
        super.onDestroy()
    }

    override fun onListenerConnected() {
        try {
            IslandState.media(this).start()
        } catch (e: Exception) {
        }
        IslandEvents.start(this)
        ensureOverlay()
        update()
    }

    // Switch OFF ho to overlay window poori tarah hata do (Android ka "display over other apps"
    // wala indicator bhi hat jata hai). ON ho aur permission ho to wapas laga do.
    fun ensureOverlay() {
        try {
            if (!overlayWanted()) {
                overlay?.hide()
                return
            }
            if (Settings.canDrawOverlays(this)) {
                if (overlay == null) overlay = IslandOverlay(this)
                overlay?.show()
            }
        } catch (e: Exception) {
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        update()
        maybeToast(sbn)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        update()
    }

    override fun onListenerDisconnected() {
        handler.post {
            IslandState.call = null
            IslandState.badges = emptyMap()
            IslandState.toast = null
            IslandState.timer = null
            IslandState.recording = 0L
            IslandState.nav = null
            IslandEvents.live = null
            IslandCall.sync(null)
            NotifStore.items.clear()
        }
    }

    private fun maybeToast(sbn: StatusBarNotification?) {
        if (sbn == null) return
        try {
            val n = sbn.notification
            if (sbn.packageName == packageName) return
            if (sbn.isOngoing) return
            if (!FocusStore.allows(sbn.packageName)) return
            if ((n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
            val cat = n.category
            if (cat == Notification.CATEGORY_CALL ||
                cat == Notification.CATEGORY_TRANSPORT ||
                cat == Notification.CATEGORY_PROGRESS ||
                cat == Notification.CATEGORY_SERVICE
            ) return
            val title = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
            val text = (n.extras.getCharSequence(Notification.EXTRA_TEXT)
                ?: n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT))?.toString() ?: ""
            if (title.isBlank() && text.isBlank()) return
            try {
                val r = Ranking()
                if (currentRanking.getRanking(sbn.key, r) && r.importance < NotificationManager.IMPORTANCE_DEFAULT) {
                    return
                }
            } catch (e: Exception) {
            }
            val icon: ImageBitmap? = try {
                packageManager.getApplicationIcon(sbn.packageName).toBitmap(96, 96).asImageBitmap()
            } catch (e: Exception) {
                null
            }
            val info = ToastInfo(sbn.key + sbn.postTime, sbn.packageName, title, text, n.contentIntent, icon)
            handler.post { IslandState.toast = info }
            handler.postDelayed({
                if (IslandState.toast?.key == info.key) IslandState.toast = null
            }, 6000L)
        } catch (e: Exception) {
        }
    }

    private fun isCallNotification(sbn: StatusBarNotification): Boolean {
        val n = sbn.notification
        val byType = n.category == Notification.CATEGORY_CALL ||
            (n.extras.getString(Notification.EXTRA_TEMPLATE) ?: "").endsWith("CallStyle")
        val p = sbn.packageName
        val byApp = p.contains("incallui") || p == "com.android.server.telecom"
        val live = sbn.isOngoing || n.fullScreenIntent != null
        return (byType || byApp) && live
    }

    private fun update() {
        val info: CallInfo? = try {
            activeNotifications
                ?.firstOrNull { isCallNotification(it) }
                ?.let { sbn ->
                    val n = sbn.notification
                    CallInfo(
                        title = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: "Call",
                        text = n.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: "",
                        actions = (n.actions ?: emptyArray()).map {
                            CallAction(it.title?.toString() ?: "", it.actionIntent)
                        },
                        ringing = n.fullScreenIntent != null ||
                            (n.actions ?: emptyArray()).any {
                                val at = (it.title?.toString() ?: "").lowercase()
                                at.contains("answer") || at.contains("accept")
                            }
                    )
                }
        } catch (e: Exception) {
            null
        }

        val timerInfo: TimerInfo? = if (info != null) {
            null
        } else {
            try {
                activeNotifications
                    ?.firstOrNull { sbn ->
                        val nn = sbn.notification
                        sbn.packageName != packageName &&
                            sbn.isOngoing &&
                            nn.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER) &&
                            nn.category != Notification.CATEGORY_CALL &&
                            nn.category != Notification.CATEGORY_TRANSPORT &&
                            !isCallNotification(sbn)
                    }
                    ?.let { sbn ->
                        val nn = sbn.notification
                        TimerInfo(
                            title = nn.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: "Timer",
                            whenMs = nn.`when`,
                            countDown = nn.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN),
                            intent = nn.contentIntent,
                            actions = (nn.actions ?: emptyArray()).map {
                                CallAction(it.title?.toString() ?: "", it.actionIntent)
                            }
                        )
                    }
                    ?: activeNotifications?.firstNotNullOfOrNull { clockTimerFrom(it) }
            } catch (e: Exception) {
                null
            }
        }

        val counts = HashMap<String, Int>()
        try {
            activeNotifications?.forEach { sbn ->
                val isSummary = (sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0
                if (!sbn.isOngoing && !isSummary && FocusStore.allows(sbn.packageName)) {
                    counts[sbn.packageName] = (counts[sbn.packageName] ?: 0) + 1
                }
            }
        } catch (e: Exception) {
        }

        val recStart: Long = try {
            activeNotifications?.firstOrNull { isScreenRecord(it) }?.let {
                if (it.notification.`when` > 0L) it.notification.`when` else it.postTime
            } ?: 0L
        } catch (e: Exception) {
            0L
        }

        val navInfo: NavInfo? = try {
            activeNotifications?.firstOrNull { isNavigation(it) }?.let { sbn ->
                val nn = sbn.notification
                val ic: ImageBitmap? = try {
                    packageManager.getApplicationIcon(sbn.packageName).toBitmap(48, 48).asImageBitmap()
                } catch (e: Exception) {
                    null
                }
                NavInfo(
                    title = nn.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: "Navigation",
                    text = nn.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: "",
                    intent = nn.contentIntent,
                    icon = ic
                )
            }
        } catch (e: Exception) {
            null
        }

        val liveInfo: LiveInfo? = if (info != null) {
            null
        } else {
            try {
                activeNotifications?.firstOrNull { isLiveActivity(it) }?.let { sbn ->
                    val nn = sbn.notification
                    val max = nn.extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0)
                    val cur = nn.extras.getInt(Notification.EXTRA_PROGRESS, 0)
                    val indet = nn.extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false)
                    val title = nn.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
                    val text = (nn.extras.getCharSequence(Notification.EXTRA_TEXT)
                        ?: nn.extras.getCharSequence(Notification.EXTRA_SUB_TEXT))?.toString() ?: ""
                    if (title.isBlank() && text.isBlank()) {
                        null
                    } else {
                        LiveInfo(
                            key = sbn.key,
                            pkg = sbn.packageName,
                            title = title,
                            text = text,
                            progress = if (max > 0 && !indet) (cur.toFloat() / max.toFloat()).coerceIn(0f, 1f) else -1f,
                            intent = nn.contentIntent,
                            icon = iconFor(sbn.packageName)
                        )
                    }
                }
            } catch (e: Exception) {
                null
            }
        }

        val list = buildNotifList()

        handler.post {
            IslandCall.sync(info)
            IslandEvents.live = liveInfo
            IslandState.call = info
            IslandState.badges = counts
            IslandState.timer = timerInfo
            IslandState.recording = recStart
            IslandState.nav = navInfo
            NotifStore.items.clear()
            NotifStore.items.addAll(list)
        }
    }

    // Focus mode badalne par list dobara banao
    fun refresh() {
        update()
    }

    private fun isScreenRecord(sbn: StatusBarNotification): Boolean {
        return try {
            val n = sbn.notification
            if (!sbn.isOngoing) return false
            val p = sbn.packageName.lowercase()
            val ch = (n.channelId ?: "").lowercase()
            val t = (n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: "").lowercase()
            val byApp = p.contains("screenrecord")
            val bySystem = p.contains("systemui") &&
                (ch.contains("record") || t.contains("screen record") || t.contains("recording screen"))
            byApp || bySystem
        } catch (e: Exception) {
            false
        }
    }

    private val liveApps = setOf(
        "com.application.zomato", "in.swiggy.android", "com.ubercab", "com.olacabs.customer",
        "com.rapido.passenger", "com.dunzo.user", "com.zeptoconsumerapp", "com.grofers.customerapp",
        "com.grabtaxi.passenger", "com.bigbasket.mobileapp",
        "com.cricbuzz.android", "com.july.cricinfo", "com.flightradar24free", "com.ixigo",
        "com.google.android.apps.recorder", "com.android.soundrecorder", "com.android.bbksoundrecorder",
        "com.coloros.soundrecorder", "com.sec.android.app.voicenote", "com.miui.soundrecorder"
    )

    // Delivery / cab / download jaisi chalti cheezein (progress wali ya jaane-pehchane apps)
    private fun isLiveActivity(sbn: StatusBarNotification): Boolean {
        return try {
            val n = sbn.notification
            if (!sbn.isOngoing) return false
            if (sbn.packageName == packageName) return false
            if (isCallNotification(sbn) || isScreenRecord(sbn) || isNavigation(sbn)) return false
            val cat = n.category
            if (cat == Notification.CATEGORY_TRANSPORT || cat == Notification.CATEGORY_CALL) return false
            if (n.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER)) return false
            val max = n.extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0)
            val indet = n.extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false)
            (max > 0 && !indet) || sbn.packageName in liveApps
        } catch (e: Exception) {
            false
        }
    }

    private val clockNum = Regex("(\\d{1,2}):(\\d{2})(?::(\\d{2}))?")

    private fun parseClockMs(s: String): Long? {
        val m = clockNum.find(s) ?: return null
        val a = m.groupValues[1].toLong()
        val b = m.groupValues[2].toLong()
        val c = m.groupValues[3]
        return if (c.isEmpty()) {
            (a * 60L + b) * 1000L
        } else {
            ((a * 60L + b) * 60L + c.toLong()) * 1000L
        }
    }

    // Jin Clock apps ki notification me chronometer flag nahi hota (Vivo, Oppo, Xiaomi...), unka
    // timer / stopwatch notification ke text se (jaise 04:59) padh lo
    private fun clockTimerFrom(sbn: StatusBarNotification): TimerInfo? {
        return try {
            val nn = sbn.notification
            val pkg = sbn.packageName.lowercase()
            if (sbn.packageName == packageName) return null
            if (!(pkg.contains("clock") || pkg.contains("timer") || pkg.contains("stopwatch") || pkg.contains("alarm"))) {
                return null
            }
            if (nn.category == Notification.CATEGORY_CALL || nn.category == Notification.CATEGORY_TRANSPORT) return null
            val ex = nn.extras
            val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
            val text = ex.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: ""
            val sub = ex.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString() ?: ""
            val big = ex.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString() ?: ""
            val ticker = nn.tickerText?.toString() ?: ""
            val all = title + " " + text + " " + sub + " " + big + " " + ticker
            val low = all.lowercase()
            val hasWord = low.contains("timer") || low.contains("stopwatch") || low.contains("countdown")
            if (!sbn.isOngoing && !hasWord) return null
            if (low.contains("alarm") && !hasWord) return null
            if (low.contains(" am") || low.contains(" pm")) return null
            val ms = parseClockMs(all) ?: return null
            if (ms <= 0L) return null
            val up = low.contains("stopwatch")
            val now = System.currentTimeMillis()
            val end = ((now + ms + 500L) / 1000L) * 1000L
            TimerInfo(
                title = if (title.isNotBlank()) title else if (up) "Stopwatch" else "Timer",
                whenMs = if (up) now - ms else end,
                countDown = !up,
                intent = nn.contentIntent,
                actions = (nn.actions ?: emptyArray()).map {
                    CallAction(it.title?.toString() ?: "", it.actionIntent)
                }
            )
        } catch (e: Exception) {
            null
        }
    }

    private fun isNavigation(sbn: StatusBarNotification): Boolean {
        return try {
            sbn.isOngoing &&
                (sbn.notification.category == "navigation" || sbn.packageName == "com.google.android.apps.maps")
        } catch (e: Exception) {
            false
        }
    }

    private fun iconFor(pkg: String): ImageBitmap? {
        if (NotifStore.iconCache.containsKey(pkg)) return NotifStore.iconCache[pkg]
        val b: ImageBitmap? = try {
            packageManager.getApplicationIcon(pkg).toBitmap(64, 64).asImageBitmap()
        } catch (e: Exception) {
            null
        }
        NotifStore.iconCache[pkg] = b
        return b
    }

    private fun buildNotifList(): List<NotifItem> {
        val out = ArrayList<NotifItem>()
        try {
            val all = activeNotifications ?: return out
            for (sbn in all) {
                val n = sbn.notification
                if (sbn.packageName == packageName) continue
                if (sbn.isOngoing || (n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) continue
                if (!FocusStore.allows(sbn.packageName)) continue
                val title = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
                val text = (n.extras.getCharSequence(Notification.EXTRA_TEXT)
                    ?: n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT))?.toString() ?: ""
                if (title.isBlank() && text.isBlank()) continue
                out.add(
                    NotifItem(
                        sbn.key, sbn.packageName, appLabel(this, sbn.packageName),
                        title, text, sbn.postTime, n.contentIntent, iconFor(sbn.packageName)
                    )
                )
            }
        } catch (e: Exception) {
        }
        out.sortByDescending { it.time }
        return if (out.size > 100) out.subList(0, 100).toList() else out
    }

    // ----- Earbuds / headphones connect hone par island popup -----
    private var audioReady = false

    private val audioCb = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            if (!audioReady || addedDevices == null) return
            for (d in addedDevices) {
                if (!d.isSink) continue
                val t = d.type
                val bt = t == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                    t == AudioDeviceInfo.TYPE_BLUETOOTH_SCO || t == 26
                val wired = t == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                    t == AudioDeviceInfo.TYPE_WIRED_HEADPHONES || t == AudioDeviceInfo.TYPE_USB_HEADSET
                if (bt || wired) {
                    val name = d.productName?.toString() ?: ""
                    showDeviceToast(if (bt) "Earbuds connected" else "Headphones connected", name)
                    break
                }
            }
        }
    }

    private fun registerAudio() {
        try {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.registerAudioDeviceCallback(audioCb, handler)
            handler.postDelayed({ audioReady = true }, 2500L)
        } catch (e: Exception) {
        }
    }

    private fun unregisterAudio() {
        try {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.unregisterAudioDeviceCallback(audioCb)
        } catch (e: Exception) {
        }
    }

    private fun showDeviceToast(title: String, text: String) {
        val icon: ImageBitmap? = try {
            headphoneIcon(0xFF0A84FF.toInt())
        } catch (e: Exception) {
            null
        }
        val info = ToastInfo("audio" + System.currentTimeMillis(), packageName, title, text, null, icon)
        handler.post { IslandState.toast = info }
        handler.postDelayed({
            if (IslandState.toast?.key == info.key) IslandState.toast = null
        }, 4000L)
    }
}
