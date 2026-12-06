package com.ricky.kanbu.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ricky.kanbu.ui.theme.Kanbu
import kotlinx.coroutines.delay

/** Waits that end sooner than this (usually cache hits) never show the overlay, so nothing flickers. */
private const val SHOW_AFTER_MS = 150L

/** A whole screen's first load: the logo loader in the middle of the page. */
@Composable
fun ScreenLoader(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { KanbuLoader(72.dp) }
}

/** [content] with, while [busy], the logo loader (and [label]) centred over a tint that keeps the page behind out of the way. */
@Composable
fun LoadingOverlay(busy: Boolean, modifier: Modifier = Modifier, label: String? = null, content: @Composable () -> Unit) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(busy) {
        if (busy) { delay(SHOW_AFTER_MS); shown = true } else shown = false
    }
    Box(modifier) {
        content()
        AnimatedVisibility(shown, Modifier.matchParentSize(), enter = fadeIn(), exit = fadeOut()) {
            Column(
                Modifier.fillMaxSize().background(Kanbu.Background.copy(alpha = 0.85f)),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                KanbuLoader(72.dp)
                if (label != null) {
                    Spacer(Modifier.height(14.dp))
                    Text(label, color = Color.White, fontSize = 15.sp)
                }
            }
        }
    }
}
