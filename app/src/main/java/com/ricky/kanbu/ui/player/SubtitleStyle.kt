package com.ricky.kanbu.ui.player

import android.content.Context
import android.graphics.Color
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.SubtitleView

enum class SubSize(val label: String, val scale: Float) { SMALL("S", 0.8f), MEDIUM("M", 1f), LARGE("L", 1.25f), XLARGE("XL", 1.55f) }
enum class SubColor(val label: String, val argb: Int) { WHITE("White", Color.WHITE), YELLOW("Yellow", 0xFFFFE14D.toInt()), CYAN("Cyan", 0xFF7FE7FF.toInt()) }
enum class SubBackground(val label: String) { OUTLINE("Outline"), SHADOW("Shadow"), BOX("Box"), NONE("None") }
enum class SubPosition(val label: String, val bottomFraction: Float) { LOW("Low", 0.03f), NORMAL("Normal", 0.08f), HIGH("High", 0.18f) }

data class SubtitleStyle(
    val size: SubSize = SubSize.MEDIUM,
    val color: SubColor = SubColor.WHITE,
    val background: SubBackground = SubBackground.OUTLINE,
    val position: SubPosition = SubPosition.NORMAL,
) {
    /** Our style wins over the file's own (ASS fonts, colours, sizes), so every release looks the same. */
    @OptIn(UnstableApi::class)
    fun applyTo(view: SubtitleView) {
        view.setApplyEmbeddedStyles(false)
        view.setApplyEmbeddedFontSizes(false)
        view.setFractionalTextSize(SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * size.scale)
        view.setBottomPaddingFraction(position.bottomFraction)
        val edge = when (background) {
            SubBackground.OUTLINE -> CaptionStyleCompat.EDGE_TYPE_OUTLINE
            SubBackground.SHADOW -> CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW
            else -> CaptionStyleCompat.EDGE_TYPE_NONE
        }
        val box = if (background == SubBackground.BOX) 0xB0000000.toInt() else Color.TRANSPARENT
        view.setStyle(CaptionStyleCompat(color.argb, box, Color.TRANSPARENT, edge, Color.BLACK, null))
    }

    fun save(context: Context) {
        prefs(context).edit()
            .putString("sub_size", size.name).putString("sub_color", color.name)
            .putString("sub_background", background.name).putString("sub_position", position.name)
            .apply()
    }

    companion object {
        private fun prefs(context: Context) = context.getSharedPreferences("kanbu_player", Context.MODE_PRIVATE)

        fun load(context: Context): SubtitleStyle {
            val p = prefs(context)
            fun <T : Enum<T>> read(key: String, values: Array<T>, default: T) = values.firstOrNull { it.name == p.getString(key, null) } ?: default
            return SubtitleStyle(
                read("sub_size", SubSize.entries.toTypedArray(), SubSize.MEDIUM),
                read("sub_color", SubColor.entries.toTypedArray(), SubColor.WHITE),
                read("sub_background", SubBackground.entries.toTypedArray(), SubBackground.OUTLINE),
                read("sub_position", SubPosition.entries.toTypedArray(), SubPosition.NORMAL),
            )
        }
    }
}
