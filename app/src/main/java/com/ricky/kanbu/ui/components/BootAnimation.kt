package com.ricky.kanbu.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ricky.kanbu.ui.theme.Kanbu
import kotlinx.coroutines.delay

// The wordmark in the logo artwork's units, traced from the Canva file at a slightly different scale and offset from the K.
private const val LETTER_WIDTH = 59f
private const val LETTER_SCALE = 1.035f
private val LETTER_OFFSET = Offset(-28f, -27f)
/** The whole mark: the K's left edge to the U's right edge, the K's top to its bottom. */
private val MARK = Rect(98f, 781f, 1548f, 1257f)

/** One of A N B U: its round-capped strokes, a flat-ended crossbar if any, and how far left (inside the K) it starts. */
private class Letter(val strokes: List<Path>, val bar: Path?, val startDx: Float, val pivot: Offset)

private fun svg(d: String): Path = PathParser().parsePathString(d).toPath()

private val LETTERS by lazy {
    listOf(
        Letter(listOf(svg("M540,1211 V1070 C540,1010 565,982 615,982 C665,982 691,1010 691,1070 V1211")), svg("M540,1136 H691"), -320f, Offset(615f, 1211f)),
        Letter(listOf(svg("M806,1211 V1070 C806,1010 831,982 881,982 C931,982 958,1010 958,1070 V1211")), null, -585f, Offset(881f, 1211f)),
        Letter(
            listOf(
                svg("M1078,982 H1176 C1210,982 1232,1008 1232,1040 C1232,1072 1208,1096 1178,1096 C1210,1096 1234,1122 1234,1154 C1234,1186 1210,1211 1178,1211 H1078 Z"),
                svg("M1078,1096 H1178"),
            ),
            null, -860f, Offset(1156f, 1211f),
        ),
        Letter(listOf(svg("M1340,982 V1126 C1340,1181 1365,1211 1416,1211 C1467,1211 1492,1181 1492,1126 V982")), null, -1120f, Offset(1416f, 1211f)),
    )
}

private val SPIN = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)
private val SLIDE = CubicBezierEasing(0.2f, 0.9f, 0.25f, 1.08f)

private const val SPIN_MS = 1000f
private const val LETTER_DELAY_MS = 800f
private const val LETTER_STAGGER_MS = 90f
private const val LETTER_MS = 550f
private const val TOTAL_MS = 1620
private const val HOLD_MS = 250L

/**
 * Cold-start intro: the K spins once into place, then A N B U slide out from behind it to spell the name.
 * Calls [onDone] once the word has settled, about 1.9 seconds in.
 */
@Composable
fun BootAnimation(onDone: () -> Unit, modifier: Modifier = Modifier) {
    val done by rememberUpdatedState(onDone)
    val time = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        time.animateTo(TOTAL_MS.toFloat(), tween(TOTAL_MS, easing = LinearEasing))
        delay(HOLD_MS)
        done()
    }
    Box(modifier.fillMaxSize().background(Kanbu.Background).semantics { contentDescription = "Kanbu" }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.width(240.dp).height(80.dp)) {
            val s = size.width / MARK.width
            withTransform({
                translate(size.width / 2f - MARK.center.x * s, size.height / 2f - MARK.center.y * s)
                scale(s, s, Offset.Zero)
            }) {
                // Letters first, so they start hidden behind the K.
                drawLetters(time.value)
                drawSpinningK(time.value)
            }
        }
    }
}

private fun progress(t: Float, start: Float, length: Float) = ((t - start) / length).coerceIn(0f, 1f)

private fun DrawScope.drawLetters(t: Float) {
    val round = Stroke(LETTER_WIDTH, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val flat = Stroke(LETTER_WIDTH, cap = StrokeCap.Butt)
    withTransform({
        translate(LETTER_OFFSET.x, LETTER_OFFSET.y)
        scale(LETTER_SCALE, LETTER_SCALE, Offset.Zero)
    }) {
        LETTERS.forEachIndexed { i, letter ->
            val raw = progress(t, LETTER_DELAY_MS + i * LETTER_STAGGER_MS, LETTER_MS)
            if (raw <= 0f) return@forEachIndexed
            val p = SLIDE.transform(raw)
            val color = Color.White.copy(alpha = (raw / 0.2f).coerceAtMost(1f))
            val grow = 0.4f + 0.6f * p
            withTransform({
                translate(letter.startDx * (1f - p), 0f)
                scale(grow, grow, letter.pivot)
            }) {
                letter.strokes.forEach { drawPath(it, color, style = round) }
                letter.bar?.let { drawPath(it, color, style = flat) }
            }
        }
    }
}

private fun DrawScope.drawSpinningK(t: Float) {
    val raw = progress(t, 0f, SPIN_MS)
    val e = SPIN.transform(raw)
    val grow = 0.6f + 0.4f * e
    withTransform({
        rotate(-360f * (1f - e), K_CENTER)
        scale(grow, grow, K_CENTER)
    }) {
        drawKanbuK(alpha = (raw / 0.25f).coerceAtMost(1f))
    }
}
