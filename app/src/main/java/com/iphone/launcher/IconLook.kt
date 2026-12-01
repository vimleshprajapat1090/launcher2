package com.iphone.launcher

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ---------------------------------------------------------------
// LOOK v3 "Glass Tile"
// - icon ke asli rang bilkul nahi bigadte (koi tint / saturation nahi)
// - jin icons me sirf glyph hai (transparent), unke peeche ek hi jaisa neutral glass tile:
//   glyph halka ho to dark tile, gehra ho to light tile (rangbirange background gaya)
// - chamak + kinara drawWithCache se (ek baar banta hai, scroll me lag nahi)
// ---------------------------------------------------------------

// Widgets / dock ka glass kitna transparent ho: 0 gehra, 1 normal, 2 transparent
object GlassLevel {
    var v by mutableStateOf(2)
}

fun glassTint(): Color = when (GlassLevel.v) {
    0 -> Color(0x66000000)
    2 -> Color(0x14000000)
    else -> Color(0x40000000)
}

fun glassFallback(): Color = when (GlassLevel.v) {
    0 -> Color(0x99000000)
    2 -> Color(0x3A000000)
    else -> Color(0x66000000)
}

fun glassDockTint(): Color = when (GlassLevel.v) {
    0 -> Color(0x44FFFFFF)
    2 -> Color(0x0DFFFFFF)
    else -> Color(0x22FFFFFF)
}

fun glassDockFallback(): Color = when (GlassLevel.v) {
    0 -> Color(0x99FFFFFF)
    2 -> Color(0x33FFFFFF)
    else -> Color(0x66FFFFFF)
}

private val DarkTile = Brush.verticalGradient(listOf(Color(0xFF34373E), Color(0xFF16181D)))
private val LightTile = Brush.verticalGradient(listOf(Color(0xFFFAFAFC), Color(0xFFD9DBE2)))

private fun isLight(argb: Int): Boolean {
    val r = (argb shr 16) and 0xFF
    val g = (argb shr 8) and 0xFF
    val b = argb and 0xFF
    return (0.299f * r + 0.587f * g + 0.114f * b) > 165f
}

@Composable
fun IconShine(modifier: Modifier) {
    Box(
        modifier.drawWithCache {
            val h = size.height
            val gloss = Brush.verticalGradient(
                0f to Color.White.copy(alpha = 0.20f),
                0.45f to Color.White.copy(alpha = 0.02f),
                1f to Color.Black.copy(alpha = 0.12f),
                startY = 0f,
                endY = h
            )
            val rim = Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = 0.50f),
                    Color.White.copy(alpha = 0.05f),
                    Color.Black.copy(alpha = 0.22f)
                ),
                startY = 0f,
                endY = h
            )
            val outline = IconShape.createOutline(size, layoutDirection, this)
            val sw = 0.8.dp.toPx()
            onDrawBehind {
                drawRect(gloss)
                drawOutline(outline, rim, style = Stroke(sw))
            }
        }
    )
}

@Composable
fun IconImage(app: AppItem, modifier: Modifier) {
    val kind = remember(app.pkg) { iosKind(app.pkg) }

    Box(modifier.clip(IconShape)) {
        if (kind == 20) {
            CalendarIcon(Modifier.fillMaxSize())
        } else if (kind != 0) {
            IosIcon(kind, Modifier.fillMaxSize())
        } else if (app.opaque) {
            Image(
                bitmap = app.icon,
                contentDescription = app.label,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            val tile = remember(app.tint) { if (isLight(app.tint)) DarkTile else LightTile }
            Box(Modifier.fillMaxSize().background(tile)) {
                Image(
                    bitmap = app.icon,
                    contentDescription = app.label,
                    modifier = Modifier.fillMaxSize().graphicsLayer {
                        scaleX = 0.74f
                        scaleY = 0.74f
                    }
                )
            }
        }

        IconShine(Modifier.matchParentSize())
    }
}

@Composable
fun BadgeDot(count: Int, modifier: Modifier) {
    Box(
        modifier.defaultMinSize(minWidth = 20.dp, minHeight = 20.dp)
            .clip(CircleShape)
            .background(Brush.verticalGradient(listOf(Color(0xFFFF6B5E), Color(0xFFFF3B30))))
            .border(1.dp, Color.White.copy(alpha = 0.55f), CircleShape)
            .padding(horizontal = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            if (count > 99) "99+" else count.toString(),
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

// Liquid Glass: frosted blur + sheen + chamakta kinara (drawWithCache, halka)
fun Modifier.glass(
    shape: Shape,
    tint: Color = Color(0x40000000),
    fallback: Color = Color(0x4DFFFFFF)
): Modifier =
    this.clip(shape)
        .frostedAuto(tint, fallback)
        .drawWithCache {
            val body = Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = 0.26f),
                    Color.White.copy(alpha = 0.05f),
                    Color.Black.copy(alpha = 0.12f)
                )
            )
            val sheen = Brush.radialGradient(
                colors = listOf(Color.White.copy(alpha = 0.20f), Color.Transparent),
                center = Offset(size.width * 0.18f, 0f),
                radius = size.maxDimension * 0.9f
            )
            val rim = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.90f),
                    Color.White.copy(alpha = 0.10f),
                    Color.White.copy(alpha = 0.40f),
                    Color.White.copy(alpha = 0.70f)
                ),
                start = Offset.Zero,
                end = Offset(size.width, size.height)
            )
            val outline = shape.createOutline(size, layoutDirection, this)
            val sw = 1.2.dp.toPx()
            onDrawWithContent {
                drawRect(body)
                drawRect(sheen)
                drawContent()
                drawOutline(outline, rim, style = Stroke(sw))
            }
        }
