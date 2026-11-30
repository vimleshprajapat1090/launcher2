package com.iphone.launcher

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.pager.PagerState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.abs

// Har page ko apna GPU layer milta hai: swipe me icons dobara draw nahi hote, layer bas khiskti hai.
// 0 Normal, 1 Cube, 2 Depth, 3 Coverflow  (sab halke: koi blur / shadow nahi)
val PageFxNames = listOf("Normal (sabse smooth)", "Cube", "Depth", "Coverflow")

@OptIn(ExperimentalFoundationApi::class)
fun Modifier.pageFx(mode: Int, state: PagerState, page: Int): Modifier {
    return this.graphicsLayer {
        if (mode <= 0) return@graphicsLayer
        val c = ((state.currentPage - page) + state.currentPageOffsetFraction).coerceIn(-1f, 1f)
        val a = abs(c)
        when (mode) {
            1 -> {
                transformOrigin = TransformOrigin(if (c > 0f) 1f else 0f, 0.5f)
                rotationY = c * 60f
                cameraDistance = 14f * density
            }
            2 -> {
                val s = 1f - 0.16f * a
                scaleX = s
                scaleY = s
                alpha = 1f - 0.7f * a
                compositingStrategy = CompositingStrategy.ModulateAlpha
            }
            else -> {
                rotationY = c * 38f
                val s = 1f - 0.12f * a
                scaleX = s
                scaleY = s
                alpha = 1f - 0.35f * a
                cameraDistance = 14f * density
                compositingStrategy = CompositingStrategy.ModulateAlpha
            }
        }
    }
}
