@file:OptIn(ExperimentalTextApi::class)

package com.ricky.kanbu.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.ricky.kanbu.R
import com.ricky.kanbu.data.ListStatus

/** A theme colour: [accent] for links, outlines and highlights; [primary] fills buttons (white text sits on it). */
enum class ThemeColor(val label: String, val accent: Long, val primary: Long) {
    OCEAN("Ocean", 0xFF42A5F5, 0xFF2196F3),
    WHITE("White", 0xFFF5F5F5, 0xFF5F6670),
    CRIMSON("Crimson", 0xFFE53935, 0xFFC62828),
    VIOLET("Violet", 0xFFAB47BC, 0xFF8E24AA),
    EMERALD("Emerald", 0xFF43A047, 0xFF2E7D32),
    AMBER("Amber", 0xFFFB8C00, 0xFFEF6C00),
    ROSE("Rose", 0xFFEC407A, 0xFFD81B60),
}

object Kanbu {
    /** The theme colour (ARGB). Snapshot state like [oled], so the whole app recolours when it changes. */
    var accentArgb by mutableStateOf(ThemeColor.OCEAN.accent)
    var primaryArgb by mutableStateOf(ThemeColor.OCEAN.primary)

    /** OLED mode: pure black pages and near-black cards. Snapshot state, so every screen recomposes when it flips. */
    var oled by mutableStateOf(false)

    val Background get() = if (oled) Color.Black else Color(0xFF111A29)       // page, toolbar, tabs, bottom bar
    val Card get() = if (oled) Color(0xFF0F1013) else Color(0xFF172233)       // section cards, list rows
    val CardRaised get() = if (oled) Color(0xFF1B1D22) else Color(0xFF1E2C42)
    val Accent get() = Color(accentArgb)    // selected nav item, chip outlines, links
    val Primary get() = Color(primaryArgb)  // filled buttons
    val Secondary = Color(0xFF333D4C)     // the "+1" style button
    val Reddish = Color(0xFFE64263)
    val Heart = Color(0xFFFF5E5C)
    val Badge = Color(0xD3000000)         // badges on covers
    val Text = Color(0xE0FFFFFF)
    val TextDim = Color(0x99FFFFFF)
    val TabInactive = Color(0x90FFFFFF)
    val NavInactive = Color(0xFF606265)
    val Divider = Color(0x50808080)
    val Warning = Color(0xFFF5B042)       // highlight cards
    val OnWarning = Color(0xFF3A2A06)
    val Green = Color(0xFF66BB6A)
    val Amber = Color(0xFFFFCA28)
    val Grey = Color(0xFF90A4AE)

    fun statusColor(status: ListStatus): Color = when (status) {
        ListStatus.WATCHING -> Accent
        ListStatus.COMPLETED -> Green
        ListStatus.ON_HOLD -> Amber
        ListStatus.DROPPED -> Reddish
        ListStatus.PLANNED -> Grey
    }
}

/** Google Sans (SIL OFL 1.1, from github.com/google/fonts); one variable font file. */
val GoogleSans = FontFamily(
    Font(R.font.google_sans, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
    Font(R.font.google_sans, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
    Font(R.font.google_sans, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
    Font(R.font.google_sans, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
)

private fun colors() = darkColorScheme(
    primary = Kanbu.Primary,
    onPrimary = Color.White,
    secondary = Kanbu.Accent,
    onSecondary = Color.White,
    background = Kanbu.Background,
    onBackground = Kanbu.Text,
    surface = Kanbu.Background,
    onSurface = Kanbu.Text,
    surfaceVariant = Kanbu.Card,
    onSurfaceVariant = Kanbu.TextDim,
    surfaceContainer = Kanbu.Card,
    surfaceContainerHigh = Kanbu.CardRaised,
    surfaceContainerHighest = Kanbu.CardRaised,
    outline = Kanbu.Divider,
    error = Kanbu.Reddish,
)

private fun style(size: Int, weight: FontWeight = FontWeight.Normal, line: Int = 0) =
    TextStyle(fontFamily = GoogleSans, fontWeight = weight, fontSize = size.sp, lineHeight = if (line > 0) line.sp else (size * 1.35).sp)

private val typography = Typography(
    displaySmall = style(28, FontWeight.Bold),
    headlineMedium = style(24, FontWeight.Bold),
    headlineSmall = style(22, FontWeight.Bold),
    titleLarge = style(20, FontWeight.Bold),       // toolbar titles, section headers
    titleMedium = style(17, FontWeight.Bold),
    titleSmall = style(14, FontWeight.Bold),
    bodyLarge = style(15),
    bodyMedium = style(14),
    bodySmall = style(12),
    labelLarge = style(14, FontWeight.Bold),
    labelMedium = style(12, FontWeight.Medium),
    labelSmall = style(11, FontWeight.Medium),
)

@Composable
fun KanbuTheme(content: @Composable () -> Unit) {
    val colorScheme = remember(Kanbu.oled, Kanbu.accentArgb, Kanbu.primaryArgb) { colors() }
    MaterialTheme(colorScheme = colorScheme, typography = typography, content = content)
}
