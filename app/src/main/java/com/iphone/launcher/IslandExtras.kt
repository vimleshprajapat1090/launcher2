package com.iphone.launcher

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.util.Locale

// Earbuds / headphone connect hone par island me dikhne wala icon
fun headphoneIcon(color: Int): ImageBitmap {
    val s = 96
    val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val bg = Paint(Paint.ANTI_ALIAS_FLAG)
    bg.color = color
    c.drawRoundRect(RectF(0f, 0f, s.toFloat(), s.toFloat()), 22f, 22f, bg)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.color = 0xFFFFFFFF.toInt()
    p.style = Paint.Style.STROKE
    p.strokeWidth = 7f
    p.strokeCap = Paint.Cap.ROUND
    c.drawArc(RectF(24f, 20f, 72f, 68f), 180f, 180f, false, p)
    c.drawLine(24f, 44f, 24f, 56f, p)
    c.drawLine(72f, 44f, 72f, 56f, p)
    p.style = Paint.Style.FILL
    c.drawRoundRect(RectF(17f, 50f, 33f, 76f), 7f, 7f, p)
    c.drawRoundRect(RectF(63f, 50f, 79f, 76f), 7f, 7f, p)
    return bmp.asImageBitmap()
}

// Screen recording chal rahi ho to laal dot + timer
@Composable
fun RecordingContent(startMs: Long) {
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(startMs) {
        while (true) {
            now = System.currentTimeMillis()
            delay(500L)
        }
    }
    val pulse = rememberInfiniteTransition(label = "rec")
    val a by pulse.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "recA"
    )
    val total = ((now - startMs) / 1000L).coerceAtLeast(0L)
    val label = String.format(Locale.US, "%02d:%02d", total / 60L, total % 60L)
    Row(
        Modifier.fillMaxSize().padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(12.dp).alpha(a).clip(CircleShape).background(Color(0xFFFF3B30))
        )
        Text(
            "Recording",
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
        )
        Text(label, color = Color(0xFFFF453A), fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

// Maps / navigation chal raha ho to agla turn island me
@Composable
fun NavContent(nav: NavInfo) {
    Row(
        Modifier.fillMaxSize().padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (nav.icon != null) {
            Image(
                bitmap = nav.icon,
                contentDescription = null,
                modifier = Modifier.size(22.dp).clip(RoundedCornerShape(6.dp))
            )
        }
        Text(
            nav.title,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
        )
        if (nav.text.isNotBlank()) {
            Text(
                nav.text,
                color = Color(0xFF30D158),
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 2.dp)
            )
        }
    }
}
