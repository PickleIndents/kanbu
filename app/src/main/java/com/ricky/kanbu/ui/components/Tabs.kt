package com.ricky.kanbu.ui.components

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.composed
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ricky.kanbu.ui.theme.Kanbu

@Composable
fun KanbuTabs(titles: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val haptics = rememberHaptics()
    ScrollableTabRow(
        selectedTabIndex = selected,
        modifier = modifier,
        containerColor = Kanbu.Background,
        contentColor = Color.White,
        edgePadding = 0.dp,
        divider = {},
        indicator = { positions ->
            if (selected < positions.size) {
                TabRowDefaults.SecondaryIndicator(
                    modifier = Modifier.tabIndicatorOffset(positions[selected]),
                    height = 5.dp,
                    color = Color.White,
                )
            }
        },
    ) {
        titles.forEachIndexed { index, title ->
            Tab(
                selected = index == selected,
                onClick = { if (index != selected) haptics.tick(); onSelect(index) },
                selectedContentColor = Color.White,
                unselectedContentColor = Kanbu.TabInactive,
                text ={ Text(title.uppercase(), fontWeight = FontWeight.Normal, fontSize = 14.sp, letterSpacing = 1.2.sp, maxLines = 1) },
            )
        }
    }
}

/**
 * Swipe left/right on a tab's content to go to the next/previous tab, wrapping around at the ends. Rows that scroll sideways keep their swipes
 * (they take the drag first); only a clear sideways swipe of [SWIPE_THRESHOLD] or more changes tab.
 */
fun Modifier.swipeTabs(count: Int, current: Int, onChange: (Int) -> Unit): Modifier = composed {
    // Changing tab (swipe or tap) slides the new tab in from the side it's on, fading up.
    val slide = remember { Animatable(0f) }
    var shown by remember { mutableStateOf(current) }
    LaunchedEffect(current) {
        if (current == shown) return@LaunchedEffect
        // Wrapping from last to first still slides in from the right (and first to last from the left).
        val forward = current == (shown + 1) % count || (current > shown && !(shown == 0 && current == count - 1))
        val direction = if (forward) 1f else -1f
        shown = current
        slide.snapTo(direction)
        slide.animateTo(0f, tween(260, easing = FastOutSlowInEasing))
    }
    val haptics = rememberHaptics()
    graphicsLayer {
        translationX = slide.value * 64.dp.toPx()
        alpha = 1f - kotlin.math.abs(slide.value) * 0.6f
    }.swipeGesture(count, current) { haptics.tick(); onChange(it) }
}

private fun Modifier.swipeGesture(count: Int, current: Int, onChange: (Int) -> Unit): Modifier = pointerInput(count, current) {
    var total = 0f
    detectHorizontalDragGestures(
        onDragStart = { total = 0f },
        onDragEnd = {
            val threshold = SWIPE_THRESHOLD.toPx()
            // Wraps around: past the last tab comes the first, and before the first the last.
            when {
                count < 2 -> Unit
                total < -threshold -> onChange((current + 1) % count)
                total > threshold -> onChange((current - 1 + count) % count)
            }
        },
    ) { _, dx -> total += dx }
}

private val SWIPE_THRESHOLD = 72.dp
