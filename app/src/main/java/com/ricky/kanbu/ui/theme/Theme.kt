package com.ricky.kanbu.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.ricky.kanbu.data.ListStatus

/** Night-blue palette taken from AnYme's AppThemeDark (res/values/colors.xml of the original app). */
object Kanbu {
    val Background = Color(0xFF111A29)   // custom_background
    val Card = Color(0xFF172233)         // card_background
    val CardRaised = Color(0xFF1E2C42)
    val Accent = Color(0xFF42A5F5)       // theme_NightBlue_accent
    val Reddish = Color(0xFFE64263)      // reddish
    val Heart = Color(0xFFFF5E5C)        // textview_anime_fav
    val Badge = Color(0xD3000000)        // textview_user_score
    val Text = Color(0xE0FFFFFF)         // textColor_light_mode
    val TextDim = Color(0x99FFFFFF)
    val TabInactive = Color(0x90FFFFFF)
    val Divider = Color(0x50808080)      // line_separator_dark_mode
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

private val colors = darkColorScheme(
    primary = Kanbu.Accent,
    onPrimary = Color.White,
    secondary = Kanbu.Reddish,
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

private val typography = Typography(
    headlineSmall = TextStyle(fontWeight = FontWeight.Bold, fontSize = 22.sp),
    titleLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 20.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.Bold, fontSize = 16.sp),
    titleSmall = TextStyle(fontWeight = FontWeight.Bold, fontSize = 14.sp),
    bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 14.sp),
)

@Composable
fun KanbuTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, typography = typography, content = content)
}
