package com.iphone.launcher

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.border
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ---------------------------------------------------------------
// LOOK PACK v2: "Graphite Duotone" unique icon style + halki Liquid Glass
// - saare icons ek hi rang-scheme me (dark graphite + silver), rangbirange nahi
// - shine / kinara / glass sab drawWithCache se (ek baar banta hai, lag nahi)
// ---------------------------------------------------------------

// 0 = Graphite Duotone (naya, unique)   1 = Asli rang (purana)
object IconStyle {
    var mode by mutableStateOf(0)
}

private val IconSaturation = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(1.12f) })

// luminance ko lo..hi rang ke beech map karta hai (duotone)
private fun duoMatrix(lo: Color, hi: Color, gain: Float, bias: Float): ColorFilter {
    fun row(l: Float, h: Float): FloatArray {
        val a = (h - l) * gain
        return floatArrayOf(a * 0.213f, a * 0.715f, a * 0.072f, 0f, (l + (h - l) * bias) * 255f)
    }
    val m = ColorMatrix(
        floatArrayOf(
            *row(lo.red, hi.red),
            *row(lo.green, hi.green),
            *row(lo.blue, hi.blue),
            0f, 0f, 0f, 1f, 0f
        )
    )
    return ColorFilter.colorMatrix(m)
}

// poore icon (full bleed) ke liye
private val DuoFull = duoMatrix(Color(0xFF0E1015), Color(0xFFDDE1E8), 1.25f, -0.10f)

// graphite tile ke upar glyph ke liye (andhera hissa bhi dikhe)
private val DuoGlyph = duoMatrix(Color(0xFF727887), Color(0xFFF4F5F8), 1.30f, -0.15f)

private val TileBrush = Brush.verticalGradient(listOf(Color(0xFF30333B), Color(0xFF15171C)))

// Content ko offscreen layer me colorFilter ke saath draw karta hai
private fun Modifier.duotone(cf: ColorFilter): Modifier = this.drawWithCache {
    val paint = Paint().apply { colorFilter = cf }
    onDrawWithContent {
        drawIntoCanvas { c ->
            c.saveLayer(Rect(0f, 0f, size.width, size.height), paint)
            drawContent()
            c.restore()
        }
    }
}

// Icon ke upar chamak + patla kinara (ek hi baar bana kar cache hota hai)
@Composable
fun IconShine(modifier: Modifier) {
    Box(
        modifier.drawWithCache {
            val h = size.height
            val gloss = Brush.verticalGradient(
                0f to Color.White.copy(alpha = 0.24f),
                0.5f to Color.White.copy(alpha = 0.03f),
                1f to Color.Black.copy(alpha = 0.14f),
                startY = 0f,
                endY = h
            )
            val rim = Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = 0.55f),
                    Color.White.copy(alpha = 0.06f),
                    Color.Black.copy(alpha = 0.25f)
                ),
                startY = 0f,
                endY = h
            )
            val outline = IconShape.createOutline(size, layoutDirection, this)
            val sw = 0.9.dp.toPx()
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
    val duo = IconStyle.mode == 0
    val inner = if (duo) Modifier.fillMaxSize().duotone(DuoFull) else Modifier.fillMaxSize()

    Box(modifier.clip(IconShape)) {
        if (kind == 20) {
            CalendarIcon(inner)
        } else if (kind != 0) {
            IosIcon(kind, inner)
        } else if (app.opaque) {
            Image(
                bitmap = app.icon,
                contentDescription = app.label,
                contentScale = ContentScale.Crop,
                colorFilter = if (duo) DuoFull else IconSaturation,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            val bg = remember(app.tint, duo) {
                if (duo) {
                    TileBrush
                } else {
                    val base = Color(app.tint)
                    Brush.verticalGradient(
                        listOf(
                            lerp(Color.White, base, 0.35f),
                            base,
                            lerp(base, Color.Black, 0.25f)
                        )
                    )
                }
            }
            Box(Modifier.fillMaxSize().background(bg)) {
                Image(
                    bitmap = app.icon,
                    contentDescription = app.label,
                    colorFilter = if (duo) DuoGlyph else null,
                    modifier = Modifier.fillMaxSize().graphicsLayer {
                        scaleX = 0.72f
                        scaleY = 0.72f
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

// Liquid Glass: frosted blur + sheen + chamakta kinara (ab drawWithCache, halka)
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
