package com.iphone.launcher

import android.app.PendingIntent
import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ---------------------------------------------------------------
// NOTIFICATION CENTRE
// Top-left corner se neeche swipe karo. Apps ke hisaab se group hote hain.
// Tap = notification kholo, X = hatao, Clear all = sab hatao.
// ---------------------------------------------------------------
class NotifItem(
    val key: String,
    val pkg: String,
    val app: String,
    val title: String,
    val text: String,
    val time: Long,
    val intent: PendingIntent?,
    val icon: ImageBitmap?
)

object NotifStore {
    val items = mutableStateListOf<NotifItem>()
    val iconCache = HashMap<String, ImageBitmap?>()
}

private fun dismissNotif(key: String) {
    try {
        IslandState.service?.cancelNotification(key)
    } catch (e: Exception) {
    }
}

@Composable
fun NotificationCenterOverlay(onClose: () -> Unit) {
    BackHandler(enabled = true) { onClose() }
    val list = NotifStore.items.toList()
    val groups = list.groupBy { it.pkg }.entries.toList()
    val now = System.currentTimeMillis()

    Box(
        Modifier.fillMaxSize()
            .frostedAuto(Color(0xCC000000), Color(0xF2101014))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
    ) {
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Notifications",
                    color = Color.White,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                if (list.isNotEmpty()) {
                    Text(
                        "Clear all",
                        color = Color(0xFFFF453A),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { list.forEach { dismissNotif(it.key) } }.padding(10.dp)
                    )
                }
                Text(
                    "Close",
                    color = Color(0xFF0A84FF),
                    fontSize = 16.sp,
                    modifier = Modifier.clickable { onClose() }.padding(10.dp)
                )
            }
            if (FocusStore.mode.value != "none") {
                Text(
                    "Focus chalu hai: " + focusLabel(),
                    color = Color(0xFF64D2FF),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)
                )
            }
            Spacer(Modifier.height(10.dp))

            if (list.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Koi notification nahi hai", color = Color(0xFFB0B0B5), fontSize = 15.sp)
                }
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    groups.forEach { g ->
                        item(key = "h" + g.key) {
                            Row(
                                Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 6.dp, start = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val ic = g.value.first().icon
                                if (ic != null) {
                                    Image(
                                        bitmap = ic,
                                        contentDescription = null,
                                        modifier = Modifier.size(22.dp).clip(RoundedCornerShape(6.dp))
                                    )
                                }
                                Text(
                                    g.value.first().app.uppercase() + "  \u2022  " + g.value.size,
                                    color = Color(0xFFB0B0B5),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f).padding(start = 8.dp)
                                )
                                Text(
                                    "X",
                                    color = Color(0xFF8E8E93),
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.clickable { g.value.forEach { dismissNotif(it.key) } }
                                        .padding(horizontal = 12.dp, vertical = 4.dp)
                                )
                            }
                        }
                        items(g.value, key = { it.key }) { n ->
                            Row(
                                Modifier.fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .glass(RoundedCornerShape(20.dp), Color(0x33000000), Color(0x44FFFFFF))
                                    .clickable {
                                        try {
                                            n.intent?.send()
                                        } catch (e: Exception) {
                                        }
                                        dismissNotif(n.key)
                                        onClose()
                                    }
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    if (n.title.isNotBlank()) {
                                        Text(
                                            n.title,
                                            color = Color.White,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (n.text.isNotBlank()) {
                                        Text(
                                            n.text,
                                            color = Color(0xFFD0D0D5),
                                            fontSize = 13.sp,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Text(
                                    DateUtils.getRelativeTimeSpanString(n.time, now, DateUtils.MINUTE_IN_MILLIS).toString(),
                                    color = Color(0xFF8E8E93),
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(start = 10.dp)
                                )
                                Text(
                                    "X",
                                    color = Color(0xFF8E8E93),
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.clickable { dismissNotif(n.key) }.padding(start = 10.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
