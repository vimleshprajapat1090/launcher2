package com.iphone.launcher

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlinx.coroutines.launch

// Widget Stack: upar/neeche swipe karke widgets badlo (iPhone ke stack jaisa), side me dots dikhte hain
private val WSTACK_ITEMS = listOf("date", "weather", "battery", "rings", "storage", "memory", "music")

@Composable
fun WStackBody(
    data: WidgetData,
    weather: WeatherNow?,
    battery: Int,
    media: MediaWatcher,
    notes: String,
    onNotes: (String) -> Unit,
    onWeatherClick: () -> Unit
) {
    val n = WSTACK_ITEMS.size
    var index by remember { mutableStateOf(0) }
    var heightPx by remember { mutableStateOf(1f) }
    val drag = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val dir by remember {
        derivedStateOf { if (drag.value < 0f) -1 else if (drag.value > 0f) 1 else 0 }
    }

    fun settle() {
        scope.launch {
            val h = heightPx
            val v = drag.value
            if (v < -h * 0.22f) {
                drag.animateTo(-h, tween(180))
                index = (index + 1) % n
                drag.snapTo(0f)
            } else if (v > h * 0.22f) {
                drag.animateTo(h, tween(180))
                index = (index + n - 1) % n
                drag.snapTo(0f)
            } else {
                drag.animateTo(0f, spring(0.7f, 400f))
            }
        }
    }

    Box(
        Modifier.fillMaxSize()
            .clipToBounds()
            .onSizeChanged { heightPx = it.height.toFloat().coerceAtLeast(1f) }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { scope.launch { drag.stop() } },
                    onVerticalDrag = { change, dy ->
                        change.consume()
                        scope.launch { drag.snapTo((drag.value + dy).coerceIn(-heightPx, heightPx)) }
                    },
                    onDragEnd = { settle() },
                    onDragCancel = { settle() }
                )
            }
    ) {
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                val prog = (abs(drag.value) / heightPx).coerceIn(0f, 1f)
                translationY = drag.value
                alpha = 1f - 0.5f * prog
                scaleX = 1f - 0.05f * prog
                scaleY = 1f - 0.05f * prog
            }
        ) {
            WidgetBody(WSTACK_ITEMS[index], data, weather, battery, media, notes, onNotes, onWeatherClick)
        }
        if (dir != 0) {
            val other = if (dir < 0) (index + 1) % n else (index + n - 1) % n
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    val prog = (abs(drag.value) / heightPx).coerceIn(0f, 1f)
                    translationY = if (dir < 0) drag.value + heightPx else drag.value - heightPx
                    alpha = 0.5f + 0.5f * prog
                }
            ) {
                WidgetBody(WSTACK_ITEMS[other], data, weather, battery, media, notes, onNotes, onWeatherClick)
            }
        }
        Column(
            Modifier.align(Alignment.CenterEnd).padding(end = 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            for (i in 0 until n) {
                Box(
                    Modifier.padding(vertical = 2.dp)
                        .size(if (i == index) 6.dp else 4.dp)
                        .clip(CircleShape)
                        .background(if (i == index) Color.White else Color(0x55FFFFFF))
                )
            }
        }
    }
}
