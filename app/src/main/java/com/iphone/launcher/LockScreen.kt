package com.iphone.launcher

import android.content.Context
import android.content.Intent
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// Screen band hone ke baad launcher dikh raha tha -> agli baar unlock par Lock Screen dikhao
object LockFx {
    var armed = false
}

private fun setTorch(context: Context, on: Boolean): Boolean {
    return try {
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as android.hardware.camera2.CameraManager
        var id: String? = null
        for (cid in cm.cameraIdList) {
            val ch = cm.getCameraCharacteristics(cid)
            val flash = ch.get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            val back = ch.get(android.hardware.camera2.CameraCharacteristics.LENS_FACING) ==
                android.hardware.camera2.CameraCharacteristics.LENS_FACING_BACK
            if (flash && back) {
                id = cid
                break
            }
        }
        if (id == null) {
            false
        } else {
            cm.setTorchMode(id, on)
            true
        }
    } catch (e: Exception) {
        false
    }
}

// ---------------------------------------------------------------
// LOCK SCREEN (launcher ka apna): bada clock, date, weather, notifications,
// neeche torch + camera. Upar swipe karo ya "Upar swipe karo" tap karo.
// ---------------------------------------------------------------
@Composable
fun LockScreenOverlay(
    wallpaper: WallpaperImages?,
    weather: WeatherNow?,
    onUnlock: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val offY = remember { Animatable(0f) }
    var unlocking by remember { mutableStateOf(false) }
    var torch by remember { mutableStateOf(false) }
    val now = LiveClock.now
    val is24 = android.text.format.DateFormat.is24HourFormat(context)
    val timeText = remember(now, is24) {
        SimpleDateFormat(if (is24) "HH:mm" else "h:mm", Locale.getDefault()).format(Date(now))
    }
    val dateText = remember(now) {
        SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date(now))
    }
    val notifs = NotifStore.items.toList().sortedByDescending { it.time }.take(3)

    val inf = rememberInfiniteTransition(label = "lsBob")
    val bob by inf.animateFloat(
        initialValue = 0f,
        targetValue = -12f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "lsBobV"
    )

    BackHandler(enabled = true) { onUnlock() }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val hPx = with(LocalDensity.current) { maxHeight.toPx() }
        val doUnlock: () -> Unit = {
            if (!unlocking) {
                unlocking = true
                if (torch) setTorch(context, false)
                Fx.unlock(view)
                scope.launch {
                    offY.animateTo(-hPx, tween(220))
                    onUnlock()
                }
            }
        }
        val unlockRef = rememberUpdatedState(doUnlock)

        Box(
            Modifier.fillMaxSize()
                .graphicsLayer {
                    translationY = offY.value
                    alpha = (1f + offY.value / hPx * 1.2f).coerceIn(0f, 1f)
                }
                .background(Color.Black)
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragEnd = {
                            if (offY.value < -hPx * 0.18f) {
                                unlockRef.value()
                            } else {
                                scope.launch { offY.animateTo(0f, spring()) }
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
        ) {
            if (wallpaper != null) {
                Image(
                    bitmap = wallpaper.full,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    Modifier.fillMaxSize()
                        .background(Brush.verticalGradient(listOf(Color(0xFF1E2A4A), Color(0xFF0B0B12))))
                )
            }
            Box(Modifier.fillMaxSize().background(Color(0x55000000)))

            Column(
                Modifier.fillMaxSize().statusBarsPadding().padding(top = 72.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    dateText,
                    color = Color.White.copy(alpha = 0.92f),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    timeText,
                    color = Color.White,
                    fontSize = 108.sp,
                    fontWeight = FontWeight.Light
                )
                if (weather != null) {
                    Text(
                        weatherEmoji(weather.code, weather.isDay) + " " + weather.temp + "\u00B0  " + weather.city,
                        color = Color.White.copy(alpha = 0.9f),
                        fontSize = 16.sp
                    )
                }
                if (LiveBattery.charging) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "\u26A1 Charging " + LiveBattery.level + "%",
                        color = Color(0xFF30D158),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(Modifier.height(22.dp))
                notifs.forEach { n -> LockNotifCard(n) }
            }

            Box(
                Modifier.align(Alignment.BottomStart)
                    .navigationBarsPadding()
                    .padding(start = 44.dp, bottom = 64.dp)
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(if (torch) Color(0xFFFFFFFF) else Color(0x77000000))
                    .clickable {
                        val n = !torch
                        if (setTorch(context, n)) {
                            torch = n
                            Fx.pop(view)
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Text("\uD83D\uDD26", fontSize = 22.sp)
            }

            Box(
                Modifier.align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 44.dp, bottom = 64.dp)
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(Color(0x77000000))
                    .clickable {
                        try {
                            val i = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
                            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            context.startActivity(i)
                            unlockRef.value()
                        } catch (e: Exception) {
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Text("\uD83D\uDCF7", fontSize = 22.sp)
            }

            Text(
                "Upar swipe karke kholo",
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 30.dp)
                    .graphicsLayer { translationY = bob }
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        unlockRef.value()
                    }
                    .padding(12.dp)
            )
        }
    }
}

@Composable
private fun LockNotifCard(n: NotifItem) {
    Row(
        Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            .widthIn(max = 520.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0x77202024))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val ic = n.icon
        if (ic != null) {
            Image(
                bitmap = ic,
                contentDescription = null,
                modifier = Modifier.size(30.dp).clip(RoundedCornerShape(8.dp))
            )
            Spacer(Modifier.width(10.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                n.app,
                color = Color(0xFFB0B0B5),
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                n.title,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (n.text.isNotBlank()) {
                Text(
                    n.text,
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 13.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

// ---------------------------------------------------------------
// STANDBY: charging + landscape + kuch der kuch na chhuo -> bada clock, date, weather, music.
// Raat (10 baje se 6 baje) me lal rang. Tap karke hatao.
// ---------------------------------------------------------------
@Composable
fun StandByOverlay(
    media: MediaWatcher,
    weather: WeatherNow?,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    BackHandler(enabled = true) { onDismiss() }

    val now = LiveClock.now
    val is24 = android.text.format.DateFormat.is24HourFormat(context)
    val cal = remember(now) {
        val c = Calendar.getInstance()
        c.timeInMillis = now
        c
    }
    val hour = cal.get(Calendar.HOUR_OF_DAY)
    val night = hour >= 22 || hour < 6
    val main = if (night) Color(0xFFFF453A) else Color.White
    val sub = if (night) Color(0xFFB03028) else Color(0xFFB0B0B5)
    val timeText = remember(now, is24) {
        SimpleDateFormat(if (is24) "HH:mm" else "h:mm", Locale.getDefault()).format(Date(now))
    }
    val ampm = remember(now) { SimpleDateFormat("a", Locale.getDefault()).format(Date(now)) }
    val weekday = remember(now) { SimpleDateFormat("EEEE", Locale.getDefault()).format(Date(now)).uppercase() }
    val monthText = remember(now) { SimpleDateFormat("MMMM", Locale.getDefault()).format(Date(now)) }
    val dayNum = cal.get(Calendar.DAY_OF_MONTH).toString()
    val mi = media.info

    Box(
        Modifier.fillMaxSize()
            .background(Color.Black)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                onDismiss()
            }
    ) {
        Row(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                .padding(horizontal = 40.dp, vertical = 20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(timeText, color = main, fontSize = 120.sp, fontWeight = FontWeight.Light, maxLines = 1)
                if (!is24) {
                    Text(ampm, color = sub, fontSize = 20.sp, fontWeight = FontWeight.Medium)
                }
            }
            Spacer(Modifier.width(24.dp))
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    weekday,
                    color = if (night) Color(0xFFFF453A) else Color(0xFFFF453A),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(dayNum, color = main, fontSize = 96.sp, fontWeight = FontWeight.Light)
                Text(monthText, color = sub, fontSize = 18.sp)
                if (weather != null) {
                    Spacer(Modifier.height(14.dp))
                    Text(
                        weatherEmoji(weather.code, weather.isDay) + " " + weather.temp + "\u00B0  " + weather.city,
                        color = main,
                        fontSize = 16.sp
                    )
                }
                if (mi != null && mi.playing && !media.dismissed) {
                    Spacer(Modifier.height(14.dp))
                    Text(
                        "\u266A " + mi.title + (if (mi.artist.isNotBlank()) " \u2014 " + mi.artist else ""),
                        color = sub,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
