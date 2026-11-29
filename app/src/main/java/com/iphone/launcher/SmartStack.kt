@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.iphone.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// ---------------------------------------------------------------
// SMART STACK: ek widget me kai widgets, upar-neeche swipe karke badlo.
// Music chalu ho to apne aap Music wala page aa jata hai.
// (Widget ko kheenchne ke liye pehle long-press karke chuno.)
// ---------------------------------------------------------------
private val STACK_PAGES = listOf("clock", "date", "weather", "battery", "music")

@Composable
fun SmartStackBody(
    data: WidgetData,
    weather: WeatherNow?,
    battery: Int,
    media: MediaWatcher,
    notes: String,
    onNotes: (String) -> Unit,
    onWeatherClick: () -> Unit
) {
    val pager = rememberPagerState { STACK_PAGES.size }
    val playing = media.info?.playing == true
    LaunchedEffect(playing) {
        if (playing) pager.animateScrollToPage(STACK_PAGES.indexOf("music"))
    }
    Box(Modifier.fillMaxSize()) {
        VerticalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
            WidgetBody(
                id = STACK_PAGES[page],
                data = data,
                weather = weather,
                battery = battery,
                media = media,
                notes = notes,
                onNotes = onNotes,
                onWeatherClick = onWeatherClick
            )
        }
        Column(Modifier.align(Alignment.CenterEnd).padding(end = 7.dp)) {
            for (i in STACK_PAGES.indices) {
                Box(
                    Modifier.padding(vertical = 2.dp)
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(if (i == pager.currentPage) Color.White else Color(0x66FFFFFF))
                )
            }
        }
    }
}
