package com.iphone.launcher

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.provider.MediaStore
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

fun openSettings(context: Context, action: String) {
    try {
        context.startActivity(Intent(action))
    } catch (e: Exception) {
        Toast.makeText(context, "Settings nahi khuli", Toast.LENGTH_SHORT).show()
    }
}

fun expandNotifications(context: Context) {
    try {
        val sbs = context.getSystemService("statusbar")
        val cls = Class.forName("android.app.StatusBarManager")
        cls.getMethod("expandNotificationsPanel").invoke(sbs)
    } catch (e: Exception) {
    }
}

fun readBrightness(context: Context): Float {
    return try {
        Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS) / 255f
    } catch (e: Exception) {
        0.5f
    }
}

fun setBrightness(context: Context, v: Float) {
    try {
        val cr = context.contentResolver
        Settings.System.putInt(
            cr,
            Settings.System.SCREEN_BRIGHTNESS_MODE,
            Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
        )
        Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, (v * 255f).toInt().coerceIn(1, 255))
    } catch (e: Exception) {
    }
}

fun openWriteSettings(context: Context) {
    try {
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + context.packageName))
        )
    } catch (e: Exception) {
        Toast.makeText(context, "Settings nahi khuli", Toast.LENGTH_SHORT).show()
    }
}

fun readWifiOn(context: Context): Boolean {
    return try {
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        wm.isWifiEnabled
    } catch (e: Exception) {
        false
    }
}

fun readGlobal(context: Context, key: String): Boolean {
    return try {
        Settings.Global.getInt(context.contentResolver, key, 0) == 1
    } catch (e: Exception) {
        false
    }
}

fun readAutoRotate(context: Context): Boolean {
    return try {
        Settings.System.getInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 1) == 1
    } catch (e: Exception) {
        true
    }
}

fun readAutoBrightness(context: Context): Boolean {
    return try {
        Settings.System.getInt(
            context.contentResolver,
            Settings.System.SCREEN_BRIGHTNESS_MODE,
            Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
        ) == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
    } catch (e: Exception) {
        false
    }
}

fun setAutoBrightness(context: Context, on: Boolean) {
    try {
        Settings.System.putInt(
            context.contentResolver,
            Settings.System.SCREEN_BRIGHTNESS_MODE,
            if (on) Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC else Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
        )
    } catch (e: Exception) {
    }
}

fun readDnd(context: Context): Boolean {
    return try {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val f = nm.currentInterruptionFilter
        f != NotificationManager.INTERRUPTION_FILTER_ALL && f != NotificationManager.INTERRUPTION_FILTER_UNKNOWN
    } catch (e: Exception) {
        false
    }
}

fun toggleDnd(context: Context) {
    try {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.isNotificationPolicyAccessGranted) {
            val filter = if (readDnd(context)) {
                NotificationManager.INTERRUPTION_FILTER_ALL
            } else {
                NotificationManager.INTERRUPTION_FILTER_PRIORITY
            }
            nm.setInterruptionFilter(filter)
        } else {
            Toast.makeText(context, "DND ke liye ek baar access do", Toast.LENGTH_SHORT).show()
            openSettings(context, Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
        }
    } catch (e: Exception) {
        Toast.makeText(context, "DND badal nahi paaya", Toast.LENGTH_SHORT).show()
    }
}

fun appLabel(context: Context, pkg: String?): String {
    if (pkg.isNullOrBlank()) return ""
    return try {
        val pm = context.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    } catch (e: Exception) {
        ""
    }
}

@Composable
fun MiniChip(label: String, on: Boolean, onClick: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    Box(
        Modifier.clip(RoundedCornerShape(12.dp))
            .background(if (on) Color(0xFF0A84FF) else Color(0x55FFFFFF))
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onClick()
            }
            .padding(horizontal = 10.dp, vertical = 3.dp)
    ) {
        Text(label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun CCCircle(label: String, on: Boolean, onClick: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    Box(
        Modifier.size(56.dp)
            .clip(CircleShape)
            .background(if (on) Color(0xFF0A84FF) else Color(0x55FFFFFF))
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun CCCard(modifier: Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier = modifier
            .glass(RoundedCornerShape(28.dp), Color(0x66000000), Color(0xCC2C2C2E)),
        content = content
    )
}

@Composable
fun ControlCenter(media: MediaWatcher, onClose: () -> Unit) {
    val context = LocalContext.current
    BackHandler(enabled = true) { onClose() }
    val audio = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxVol = remember { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).toFloat() }
    var volume by remember { mutableStateOf(audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()) }
    var preMute by remember { mutableStateOf(0f) }
    var bright by remember { mutableStateOf(readBrightness(context).coerceIn(0.05f, 1f)) }
    var autoBright by remember { mutableStateOf(readAutoBrightness(context)) }
    var asked by remember { mutableStateOf(false) }
    var torch by remember { mutableStateOf(false) }
    var rotateOn by remember { mutableStateOf(readAutoRotate(context)) }
    var timeout by remember { mutableStateOf(readTimeout(context)) }
    var wifiOn by remember { mutableStateOf(readWifiOn(context)) }
    var btOn by remember { mutableStateOf(readGlobal(context, "bluetooth_on")) }
    var airOn by remember { mutableStateOf(readGlobal(context, Settings.Global.AIRPLANE_MODE_ON)) }
    var dataOn by remember { mutableStateOf(readGlobal(context, "mobile_data")) }
    var dndOn by remember { mutableStateOf(readDnd(context)) }
    var showFocus by remember { mutableStateOf(false) }
    var lastTouch by remember { mutableStateOf(0L) }
    val info = media.info
    val sourceName = remember(info?.pkg) { appLabel(context, info?.pkg) }

    // Hardware volume buttons, brightness aur toggles ko live sync rakhta hai
    LaunchedEffect(Unit) {
        while (true) {
            val now = System.currentTimeMillis()
            if (now - lastTouch > 1200L) {
                volume = audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()
                bright = readBrightness(context).coerceIn(0.05f, 1f)
            }
            autoBright = readAutoBrightness(context)
            wifiOn = readWifiOn(context)
            btOn = readGlobal(context, "bluetooth_on")
            airOn = readGlobal(context, Settings.Global.AIRPLANE_MODE_ON)
            dataOn = readGlobal(context, "mobile_data")
            dndOn = readDnd(context)
            rotateOn = readAutoRotate(context)
            timeout = readTimeout(context)
            delay(700L)
        }
    }

    // Torch ki asli state sync (kisi aur jagah se on/off ho to bhi)
    DisposableEffect(Unit) {
        var manager: CameraManager? = null
        var callback: CameraManager.TorchCallback? = null
        try {
            val m = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cb = object : CameraManager.TorchCallback() {
                override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                    torch = enabled
                }
            }
            m.registerTorchCallback(cb, null)
            manager = m
            callback = cb
        } catch (e: Exception) {
        }
        onDispose {
            try {
                val cb2 = callback
                if (cb2 != null) manager?.unregisterTorchCallback(cb2)
            } catch (e: Exception) {
            }
        }
    }

    Box(
        Modifier.fillMaxSize()
            .background(Color.Black.copy(alpha = 0.5f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onClose() },
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            Modifier.statusBarsPadding()
                .padding(top = 56.dp)
                .padding(16.dp)
                .widthIn(max = 420.dp)
                .verticalScroll(rememberScrollState())
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { },
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CCCard(Modifier.fillMaxWidth().height(90.dp)) {
                Column(
                    Modifier.fillMaxSize().padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Brightness", color = Color.White, fontSize = 12.sp, modifier = Modifier.weight(1f))
                        MiniChip("Auto", autoBright) {
                            if (Settings.System.canWrite(context)) {
                                val next = !autoBright
                                setAutoBrightness(context, next)
                                autoBright = next
                            } else {
                                openWriteSettings(context)
                            }
                        }
                    }
                    Slider(
                        value = bright,
                        onValueChange = { v ->
                            lastTouch = System.currentTimeMillis()
                            if (Settings.System.canWrite(context)) {
                                bright = v
                                autoBright = false
                                setBrightness(context, v)
                            } else if (!asked) {
                                asked = true
                                openWriteSettings(context)
                            }
                        },
                        valueRange = 0.05f..1f,
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = Color.White,
                            inactiveTrackColor = Color(0x55FFFFFF)
                        )
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CCCard(Modifier.weight(1f).aspectRatio(1f)) {
                    Column(
                        Modifier.fillMaxSize().padding(14.dp),
                        verticalArrangement = Arrangement.SpaceEvenly
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            CCCircle("Wi-Fi", wifiOn) { openSettings(context, Settings.ACTION_WIFI_SETTINGS) }
                            CCCircle("BT", btOn) { openSettings(context, Settings.ACTION_BLUETOOTH_SETTINGS) }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            CCCircle("Plane", airOn) { openSettings(context, Settings.ACTION_AIRPLANE_MODE_SETTINGS) }
                            CCCircle("Data", dataOn) { openSettings(context, Settings.ACTION_WIRELESS_SETTINGS) }
                        }
                    }
                }
                CCCard(Modifier.weight(1f).aspectRatio(1f)) {
                    Column(
                        Modifier.fillMaxSize().padding(14.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            if (info != null && sourceName.isNotBlank()) {
                                Text(
                                    sourceName,
                                    color = Color(0xFF0A84FF),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                if (info != null) info.title else "Not Playing",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (info != null) {
                                Text(
                                    info.artist,
                                    color = Color(0xFFB0B0B5),
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            PlayerIcon(0) { media.prev() }
                            PlayerIcon(if (info?.playing == true) 2 else 1) { media.playPause() }
                            PlayerIcon(3) { media.next() }
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CCCard(Modifier.size(90.dp)) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CCCircle("Camera", false) { openCamera(context) }
                    }
                }
                CCCard(Modifier.size(90.dp)) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CCCircle("Calc", false) { openCalculator(context) }
                    }
                }
                CCCard(Modifier.size(90.dp)) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CCCircle("DND", dndOn) {
                            toggleDnd(context)
                            dndOn = readDnd(context)
                        }
                    }
                }
            }
            CCCard(Modifier.fillMaxWidth().height(64.dp)) {
                Row(
                    Modifier.fillMaxSize().clickable { showFocus = true }.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Focus", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text(
                        focusLabel(),
                        color = if (FocusStore.mode.value != "none") Color(0xFF0A84FF) else Color(0xFFB0B0B5),
                        fontSize = 13.sp
                    )
                }
                if (showFocus) FocusDialog(onDismiss = { showFocus = false })
            }
            CCCard(Modifier.fillMaxWidth().height(90.dp)) {
                Column(
                    Modifier.fillMaxSize().padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text("Screen timeout", color = Color.White, fontSize = 12.sp)
                    Row(
                        Modifier.padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(15000 to "15s", 30000 to "30s", 60000 to "1m", 120000 to "2m", 300000 to "5m").forEach { opt ->
                            TimeoutChip(opt.second, timeout == opt.first) {
                                if (Settings.System.canWrite(context)) {
                                    try {
                                        Settings.System.putInt(
                                            context.contentResolver,
                                            Settings.System.SCREEN_OFF_TIMEOUT,
                                            opt.first
                                        )
                                        timeout = opt.first
                                    } catch (e: Exception) {
                                    }
                                } else {
                                    openWriteSettings(context)
                                }
                            }
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CCCard(Modifier.size(90.dp)) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CCCircle("Torch", torch) {
                            try {
                                val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
                                val id = cm.cameraIdList.firstOrNull {
                                    cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                                }
                                if (id != null) {
                                    cm.setTorchMode(id, !torch)
                                } else {
                                    Toast.makeText(context, "Is device me flash nahi hai", Toast.LENGTH_SHORT).show()
                                }
                            } catch (e: Exception) {
                                Toast.makeText(context, "Torch chalu nahi hui", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }
                CCCard(Modifier.size(90.dp)) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CCCircle("Rotate", rotateOn) {
                            if (Settings.System.canWrite(context)) {
                                val next = !rotateOn
                                rotateOn = next
                                try {
                                    Settings.System.putInt(
                                        context.contentResolver,
                                        Settings.System.ACCELEROMETER_ROTATION,
                                        if (next) 1 else 0
                                    )
                                } catch (e: Exception) {
                                }
                            } else {
                                openWriteSettings(context)
                            }
                        }
                    }
                }
                CCCard(Modifier.weight(1f).height(90.dp)) {
                    Column(
                        Modifier.fillMaxSize().padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("Volume", color = Color.White, fontSize = 12.sp, modifier = Modifier.weight(1f))
                            MiniChip(if (volume <= 0f) "Unmute" else "Mute", volume <= 0f) {
                                lastTouch = System.currentTimeMillis()
                                try {
                                    if (volume <= 0f) {
                                        val back = if (preMute > 0f) preMute else (maxVol / 3f).coerceAtLeast(1f)
                                        volume = back
                                        audio.setStreamVolume(AudioManager.STREAM_MUSIC, back.toInt(), 0)
                                    } else {
                                        preMute = volume
                                        volume = 0f
                                        audio.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0)
                                    }
                                } catch (e: Exception) {
                                }
                            }
                        }
                        Slider(
                            value = volume,
                            onValueChange = { v ->
                                lastTouch = System.currentTimeMillis()
                                volume = v
                                try {
                                    audio.setStreamVolume(AudioManager.STREAM_MUSIC, v.toInt(), 0)
                                } catch (e: Exception) {
                                }
                            },
                            valueRange = 0f..maxVol,
                            colors = SliderDefaults.colors(
                                thumbColor = Color.White,
                                activeTrackColor = Color.White,
                                inactiveTrackColor = Color(0x55FFFFFF)
                            )
                        )
                    }
                }
            }
        }
    }
}

fun readTimeout(context: Context): Int {
    return try {
        Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, 60000)
    } catch (e: Exception) {
        60000
    }
}

fun openCamera(context: Context) {
    try {
        context.startActivity(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
    } catch (e: Exception) {
        Toast.makeText(context, "Camera nahi khula", Toast.LENGTH_SHORT).show()
    }
}

fun openCalculator(context: Context) {
    try {
        context.startActivity(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALCULATOR))
    } catch (e: Exception) {
        Toast.makeText(context, "Calculator nahi mila", Toast.LENGTH_SHORT).show()
    }
}

@Composable
fun TimeoutChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    Box(
        Modifier.clip(RoundedCornerShape(14.dp))
            .background(if (selected) Color(0xFF0A84FF) else Color(0x55FFFFFF))
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onClick()
            }
            .padding(horizontal = 14.dp, vertical = 6.dp)
    ) {
        Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}
