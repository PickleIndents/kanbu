package com.ricky.kanbu.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ricky.kanbu.ui.theme.GoogleSans
import com.ricky.kanbu.ui.theme.Kanbu
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.log10
import kotlin.math.pow

/** 950 -> "950", 12345 -> "12.3k", 2_400_000 -> "2.4M" */
fun compactNumber(n: Int): String = when {
    n < 1_000 -> n.toString()
    n < 1_000_000 -> String.format(Locale.US, if (n < 10_000) "%.1fk" else "%.0fk", n / 1_000.0).replace(".0k", "k")
    else -> String.format(Locale.US, "%.1fM", n / 1_000_000.0).replace(".0M", "M")
}

/** A "nice" axis step (1, 2, 5, 10, 20, 50...) so five steps cover [max]. */
private fun niceStep(max: Int): Int {
    val raw = ceil(max.coerceAtLeast(5) / 5.0)
    if (raw <= 5) return raw.toInt()
    val magnitude = 10.0.pow(kotlin.math.floor(log10(raw)))
    val nice = listOf(1.0, 2.0, 2.5, 5.0, 10.0).first { it * magnitude >= raw } * magnitude
    return nice.toInt()
}

/**
 * AnYme's score chart: scores 1-10 along the top, gridlines, one bar per score with its count above.
 * [highlight] (1-10) draws that bar in a second colour, e.g. your own score. Bars are tappable when
 * [onBarClick] is given.
 */
@Composable
fun ScoreBarChart(
    counts: List<Int>,
    modifier: Modifier = Modifier,
    height: Dp = 340.dp,
    highlight: Int? = null,
    onBarClick: ((score: Int) -> Unit)? = null,
) {
    val measurer = rememberTextMeasurer()
    val label = TextStyle(fontFamily = GoogleSans, color = Color.White, fontSize = 13.sp)
    val small = TextStyle(fontFamily = GoogleSans, color = Color.White, fontSize = 10.sp)
    val axis = TextStyle(fontFamily = GoogleSans, color = Color(0xCCFFFFFF), fontSize = 11.sp)
    val max = counts.maxOrNull() ?: 0
    val step = niceStep(max)
    val top = step * 5
    val leftPad = if (top >= 1000) 34.dp else 24.dp

    Canvas(
        modifier.fillMaxWidth().height(height).then(
            if (onBarClick == null) Modifier
            else Modifier.pointerInput(counts) {
                detectTapGestures { tap ->
                    val left = leftPad.toPx()
                    val col = (size.width - left - 8.dp.toPx()) / 10f
                    val index = ((tap.x - left) / col).toInt()
                    if (tap.x >= left && index in 0..9 && counts[index] > 0) onBarClick(index + 1)
                }
            }
        ),
    ) {
        val left = leftPad.toPx()
        val topPad = 26.dp.toPx()
        val bottom = size.height - 8.dp.toPx()
        val chartW = size.width - left - 8.dp.toPx()
        val chartH = bottom - topPad
        val col = chartW / 10f
        val grid = Color(0x40FFFFFF)

        for (i in 0..5) {
            val v = step * i
            val y = bottom - chartH * v / top
            drawLine(grid, Offset(left, y), Offset(left + chartW, y), 1.dp.toPx())
            val t = measurer.measure(compactNumber(v), axis)
            drawText(t, topLeft = Offset(left - t.size.width - 4.dp.toPx(), y - t.size.height / 2f))
        }
        counts.forEachIndexed { i, c ->
            val cx = left + col * (i + 0.5f)
            drawLine(grid, Offset(cx, topPad), Offset(cx, bottom), 1.dp.toPx())
            val n = measurer.measure((i + 1).toString(), label)
            drawText(n, topLeft = Offset(cx - n.size.width / 2f, 0f))
            val barH = chartH * c / top
            val color = if (highlight == i + 1) Kanbu.Amber else Kanbu.Accent
            if (c > 0) drawRect(color, Offset(cx - col * 0.4f, bottom - barH), Size(col * 0.8f, barH))
            val text = compactNumber(c)
            val v = measurer.measure(text, if (text.length > 3) small else label)
            drawText(v, topLeft = Offset(cx - v.size.width / 2f, bottom - barH - v.size.height - 2.dp.toPx()))
        }
    }
}
