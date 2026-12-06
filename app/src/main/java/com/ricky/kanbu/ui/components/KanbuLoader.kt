package com.ricky.kanbu.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The logo's purple; a lighter tint reads better on the app's night-blue pages. */
val KanbuPurple = Color(0xFF8A2BE8)
val KanbuPurpleDeep = Color(0xFF6A0FBF)

/** The logo's strokes in the Canva artwork's own coordinates: stem, upper arm, lower arm (start → end). */
private val STROKES = listOf(
    Offset(168f, 851f) to Offset(168f, 1187f),
    Offset(168f, 1144f) to Offset(394f, 851f),
    Offset(234f, 971f) to Offset(394f, 1187f),
)
private val SHADOW = Offset(168f, 1135f) to Offset(168f, 1187f)
private const val ART_STROKE = 140f
private const val ART_CENTER_X = 280.5f
private const val ART_CENTER_Y = 1019f
/** The K is 476 units tall; leave room for the round caps. */
private const val ART_SPAN = 560f

/**
 * Loading indicator: the logo's "K" draws itself stroke by stroke, holds, then erases in the same order, on a loop.
 * Use [size] 28.dp and up; below that the K doesn't read, so keep a plain spinner there.
 */
@Composable
fun KanbuLoader(size: Dp = 48.dp, modifier: Modifier = Modifier) {
    val t by rememberInfiniteTransition(label = "kanbu-loader").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Restart),
        label = "kanbu-loader-t",
    )
    Canvas(modifier.size(size).semantics { contentDescription = "Loading" }) {
        val scale = this.size.minDimension / ART_SPAN
        val center = Offset(this.size.width / 2f, this.size.height / 2f)
        fun map(p: Offset) = Offset(center.x + (p.x - ART_CENTER_X) * scale, center.y + (p.y - ART_CENTER_Y) * scale)
        val width = ART_STROKE * scale

        STROKES.forEachIndexed { i, (a, b) ->
            // Draw in over 0–0.45 (staggered), hold, erase over 0.6–0.95 in the same order.
            val drawn = phase(t, 0.12f * i, 0.25f)
            val erased = phase(t, 0.6f + 0.1f * i, 0.2f)
            segment(map(a), map(b), erased, drawn, KanbuPurple, width)
        }
        // The stem's shadow shows while the whole K is up.
        val shadowAlpha = (phase(t, 0.45f, 0.08f) - phase(t, 0.6f, 0.08f)).coerceIn(0f, 1f)
        if (shadowAlpha > 0f) segment(map(SHADOW.first), map(SHADOW.second), 0f, 1f, KanbuPurpleDeep.copy(alpha = shadowAlpha), width)
    }
}

/** 0 before [start], 1 after [start] + [length], eased in between. */
private fun phase(t: Float, start: Float, length: Float): Float =
    FastOutSlowInEasing.transform(((t - start) / length).coerceIn(0f, 1f))

/** The part of the line a→b between fractions [from] and [to], with round caps. */
private fun DrawScope.segment(a: Offset, b: Offset, from: Float, to: Float, color: Color, width: Float) {
    if (to - from <= 0.01f) return
    drawLine(color, a + (b - a) * from, a + (b - a) * to, strokeWidth = width, cap = StrokeCap.Round)
}
