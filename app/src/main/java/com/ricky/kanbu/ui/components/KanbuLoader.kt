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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The logo's purple; a lighter tint reads better on the app's night-blue pages. */
val KanbuPurple = Color(0xFF8A2BE8)

// The logo K in the Canva artwork's own units (a 2000px canvas): a purple stem and lower arm,
// and a white upper arm that runs into the stem and stops at its outline.
internal const val K_STROKE = 140f
internal val K_CENTER = Offset(281f, 1019f)
/** The K is 476 units tall; leave room around it. */
private const val ART_SPAN = 560f

private val STEM = Offset(168f, 851f) to Offset(168f, 1187f)
private val LEG = Offset(234f, 971f) to Offset(394f, 1187f)
/** Drawn from the round top tip down past the stem; the clip trims its lower end. */
private val ARM = Offset(394f, 851f) to Offset(60f, 1284f)

private fun polygon(vararg points: Pair<Float, Float>) = Path().apply {
    points.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(x, y) else lineTo(x, y) }
    close()
}

/** The white arm stops at the stem's left edge and rounded bottom. */
private val ARM_CLIP by lazy {
    Path().apply {
        addRoundRect(RoundRect(Rect(98f, 781f, 238f, 1257f), CornerRadius(70f)))
        addRect(Rect(238f, 700f, 638f, 1320f))
    }
}
/** The stem stops at the white arm's lower edge. */
private val STEM_CLIP by lazy { polygon(571.6f to 735.4f, 21.7f to 1448f, 0f to 1448f, 0f to 600f, 700f to 600f) }
/** The lower arm comes out from under the white arm, with nothing showing above it. */
private val LEG_CLIP by lazy { polygon(521.9f to 570.6f, -28f to 1283.4f, -28f to 1500f, 700f to 1500f, 700f to 570.6f) }

/**
 * Draws the logo K in artwork units, each stroke showing only its part between the given
 * fractions (0..1 from its start), so callers can draw it in and erase it.
 */
internal fun DrawScope.drawKanbuK(
    stem: ClosedFloatingPointRange<Float> = 0f..1f,
    arm: ClosedFloatingPointRange<Float> = 0f..1f,
    leg: ClosedFloatingPointRange<Float> = 0f..1f,
    alpha: Float = 1f,
) {
    val purple = KanbuPurple.copy(alpha = alpha)
    val white = Color.White.copy(alpha = alpha)
    clipPath(STEM_CLIP) { segment(STEM, stem, purple) }
    clipPath(LEG_CLIP) { segment(LEG, leg, purple) }
    clipPath(ARM_CLIP) { segment(ARM, arm, white) }
}

/** The part of the line between fractions [range], with round caps. */
private fun DrawScope.segment(line: Pair<Offset, Offset>, range: ClosedFloatingPointRange<Float>, color: Color) {
    if (range.endInclusive - range.start <= 0.01f) return
    val (a, b) = line
    drawLine(color, a + (b - a) * range.start, a + (b - a) * range.endInclusive, strokeWidth = K_STROKE, cap = StrokeCap.Round)
}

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
        // Stem, then the white arm, then the lower arm: draw in over 0–0.45 (staggered), hold, erase over 0.6–0.95.
        fun range(i: Int) = phase(t, 0.6f + 0.1f * i, 0.2f)..phase(t, 0.12f * i, 0.25f)
        // Scale artwork units to fit, centred on the K.
        withTransform({
            translate(this.size.width / 2f - K_CENTER.x * scale, this.size.height / 2f - K_CENTER.y * scale)
            scale(scale, scale, Offset.Zero)
        }) {
            drawKanbuK(stem = range(0), arm = range(1), leg = range(2))
        }
    }
}

/** 0 before [start], 1 after [start] + [length], eased in between. */
private fun phase(t: Float, start: Float, length: Float): Float =
    FastOutSlowInEasing.transform(((t - start) / length).coerceIn(0f, 1f))

/** The logo K on its own, still: [size] is its height. */
@Composable
fun KanbuMark(size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size).semantics { contentDescription = "Kanbu" }) {
        // The K is 476 units tall (stem top to bottom, caps included).
        val scale = this.size.height / 476f
        withTransform({
            translate(this.size.width / 2f - K_CENTER.x * scale, this.size.height / 2f - K_CENTER.y * scale)
            scale(scale, scale, Offset.Zero)
        }) { drawKanbuK() }
    }
}
