package com.iphone.launcher

import android.content.Context
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlin.math.abs
import kotlinx.coroutines.launch

// Widget Stack me kaun se widgets rahenge (apni pasand se chuno), phone me save rehta hai
object WStackStore {
    private val DEFAULT = listOf("date", "weather", "battery", "rings", "storage", "memory", "music")
    var items by mutableStateOf(DEFAULT)
    private var loaded = false

    fun load(ctx: Context) {
        if (loaded) return
        loaded = true
        val s = ctx.getSharedPreferences("launcher", Context.MODE_PRIVATE).getString("wstack_items", null)
        if (!s.isNullOrBlank()) {
            val l = s.split(",").filter { it.isNotBlank() }
            if (l.size >= 2) items = l
        }
    }

    fun save(ctx: Context) {
        ctx.getSharedPreferences("launcher", Context.MODE_PRIVATE)
            .edit().putString("wstack_items", items.joinToString(",")).apply()
    }
}

// Widget Stack: upar/neeche swipe karke widgets badlo (iPhone ke stack jaisa), side me dots dikhte hain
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
    val ctx = LocalContext.current
    remember { WStackStore.load(ctx) }
    val items = WStackStore.items
    val n = items.size.coerceAtLeast(1)
    var index by remember { mutableStateOf(0) }
    val cur = if (index >= items.size) 0 else index
    var heightPx by remember { mutableStateOf(1f) }
    val drag = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val dir by remember {
        derivedStateOf { if (drag.value < 0f) -1 else if (drag.value > 0f) 1 else 0 }
    }

    // NOTE: pointerInput(Unit) ek hi baar banta hai, isliye yahan purani "cur" nahi, har baar taza index padhte hain
    fun settle() {
        scope.launch {
            val h = heightPx
            val v = drag.value
            val count = WStackStore.items.size.coerceAtLeast(1)
            val now = if (index >= count) 0 else index
            if (v < -h * 0.22f) {
                drag.animateTo(-h, tween(180))
                index = (now + 1) % count
                drag.snapTo(0f)
            } else if (v > h * 0.22f) {
                drag.animateTo(h, tween(180))
                index = (now + count - 1) % count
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
            WidgetBody(items[cur], data, weather, battery, media, notes, onNotes, onWeatherClick)
        }
        if (dir != 0) {
            val other = if (dir < 0) (cur + 1) % n else (cur + n - 1) % n
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    val prog = (abs(drag.value) / heightPx).coerceIn(0f, 1f)
                    translationY = if (dir < 0) drag.value + heightPx else drag.value - heightPx
                    alpha = 0.5f + 0.5f * prog
                }
            ) {
                WidgetBody(items[other], data, weather, battery, media, notes, onNotes, onWeatherClick)
            }
        }
        Column(
            Modifier.align(Alignment.CenterEnd).padding(end = 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            for (i in 0 until n) {
                Box(
                    Modifier.padding(vertical = 2.dp)
                        .size(if (i == cur) 6.dp else 4.dp)
                        .clip(CircleShape)
                        .background(if (i == cur) Color.White else Color(0x55FFFFFF))
                )
            }
        }
    }
}

// Stack ke widgets chunne ka dialog (widget chuno -> bar me "Stack" dabao)
@Composable
fun WStackPicker(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val options = WIDGET_CATALOG.filter { it.first != "stack" && it.first != "wstack" }
    Dialog(onDismissRequest = onClose) {
        Column(
            Modifier.clip(RoundedCornerShape(22.dp)).background(Color(0xFF1C1C1E)).padding(16.dp)
        ) {
            Text("Stack me kaun se widgets rahenge?", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(
                "Kam se kam 2 chuno",
                color = Color(0xFF8E8E93),
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 2.dp, bottom = 8.dp)
            )
            Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                options.forEach { opt ->
                    val id = opt.first
                    val label = opt.second
                    val on = id in WStackStore.items
                    Row(
                        Modifier.fillMaxWidth()
                            .clickable {
                                val curItems = WStackStore.items
                                val next = if (on) {
                                    curItems - id
                                } else {
                                    options.map { it.first }.filter { it in curItems || it == id }
                                }
                                if (next.size < 2) {
                                    Toast.makeText(ctx, "Kam se kam 2 widgets chahiye", Toast.LENGTH_SHORT).show()
                                } else {
                                    WStackStore.items = next
                                    WStackStore.save(ctx)
                                }
                            }
                            .padding(vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier.size(22.dp).clip(CircleShape)
                                .background(if (on) Color(0xFF0A84FF) else Color(0x33FFFFFF)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (on) Text("\u2713", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(label, color = Color.White, fontSize = 14.sp)
                    }
                }
            }
            Box(
                Modifier.padding(top = 12.dp).align(Alignment.End)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF0A84FF))
                    .clickable { onClose() }
                    .padding(horizontal = 26.dp, vertical = 8.dp)
            ) {
                Text("Done", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
