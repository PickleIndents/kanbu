package com.ricky.kanbu.ui.player

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.view.View
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.DefaultTimeBar
import androidx.media3.ui.PlayerView
import com.ricky.kanbu.data.search.SkipTimes

/**
 * Shades the opening and ending on the player's seek bar. Drawn in the time bar's overlay, matching
 * DefaultTimeBar's default geometry: the bar runs between the paddings, inset by the scrubber's
 * radius (8dp), and sits centred vertically.
 */
@UnstableApi
class SeekBarMarks private constructor(private val bar: View, private val player: Player) : Drawable() {
    var times: SkipTimes? = null
        set(value) { field = value; bar.invalidate() }

    private val density = bar.resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = MARK_COLOR }

    override fun draw(canvas: Canvas) {
        val t = times ?: return
        val duration = player.duration.takeIf { it > 0 } ?: return
        val inset = SCRUBBER_RADIUS_DP * density
        val left = bar.paddingLeft + inset
        val right = bar.width - bar.paddingRight - inset
        if (right <= left) return
        val half = MARK_HEIGHT_DP * density / 2
        val cy = bar.height / 2f
        val radius = half
        listOfNotNull(t.opening, t.ending).forEach { range ->
            val start = left + (right - left) * (range.first.coerceIn(0, duration).toFloat() / duration)
            val end = left + (right - left) * (range.last.coerceIn(0, duration).toFloat() / duration)
            if (end > start) canvas.drawRoundRect(start, cy - half, end, cy + half, radius, radius, paint)
        }
    }

    override fun setAlpha(alpha: Int) { paint.alpha = alpha }
    override fun setColorFilter(colorFilter: ColorFilter?) { paint.colorFilter = colorFilter }
    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    companion object {
        private const val SCRUBBER_RADIUS_DP = 8f
        private const val MARK_HEIGHT_DP = 6f
        private const val MARK_COLOR = 0xCCFFC107.toInt() // amber, readable over both played and unplayed parts

        /** Null when the PlayerView's layout has no DefaultTimeBar. */
        fun attach(view: PlayerView, player: Player): SeekBarMarks? {
            val bar = view.findViewById<View>(androidx.media3.ui.R.id.exo_progress) as? DefaultTimeBar ?: return null
            val marks = SeekBarMarks(bar, player)
            bar.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ -> marks.setBounds(0, 0, v.width, v.height) }
            marks.setBounds(0, 0, bar.width, bar.height)
            bar.overlay.add(marks)
            return marks
        }
    }
}
