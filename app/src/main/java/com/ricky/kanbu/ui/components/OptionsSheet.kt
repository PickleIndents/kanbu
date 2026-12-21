package com.ricky.kanbu.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ricky.kanbu.ui.theme.Kanbu
import kotlinx.coroutines.launch

private const val SLIDE_IN_MS = 320
private const val SLIDE_OUT_MS = 200
private const val ROW_LAG = 0.07f

data class OptionItem(val icon: ImageVector, val label: String, val accent: Boolean = false, val gapAfter: Boolean = false, val onClick: () -> Unit)

/**
 * The app's options panel: slides in from the right over a dimming page, its rows just behind it, and back out when closed.
 * [title] heads the list when given.
 */
@Composable
fun OptionsSheet(items: List<OptionItem>, onDismiss: () -> Unit, title: String? = null, footer: (@Composable () -> Unit)? = null) {
    // Drawn over the page, not in a dialog window, so it runs the full screen height.
    val shown = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var closing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown.animateTo(1f, tween(SLIDE_IN_MS, easing = LinearOutSlowInEasing)) }
    // Slides out first; [onDismiss] then takes the panel away.
    fun close() {
        if (closing) return
        closing = true
        scope.launch {
            shown.animateTo(0f, tween(SLIDE_OUT_MS, easing = FastOutLinearInEasing))
            onDismiss()
        }
    }
    BackHandler(onBack = ::close)
    Box(
        Modifier.fillMaxSize().drawBehind { drawRect(Color.Black, alpha = 0.6f * shown.value) }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = ::close),
    ) {
        Column(
            Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(0.74f)
                .graphicsLayer { translationX = (1f - shown.value) * size.width }.background(Kanbu.Card)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        ) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 24.dp, bottom = 24.dp)) {
            if (title != null) {
                Text(
                    title, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 14.dp),
                )
            }
            items.forEachIndexed { i, item ->
                Row(
                    Modifier.fillMaxWidth().height(54.dp).graphicsLayer {
                        // Each row trails the one above a little (only on the way in).
                        if (!closing) {
                            val lag = ROW_LAG * i.coerceAtMost(8)
                            val row = ((shown.value - lag) / (1f - lag)).coerceIn(0f, 1f)
                            alpha = row
                            translationX = (1f - row) * 48.dp.toPx()
                        }
                    }.clickable { if (!closing) { close(); item.onClick() } }.padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(item.icon, null, tint = Color.White, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(26.dp))
                    Text(item.label, color = if (item.accent) Kanbu.Accent else Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (item.gapAfter) Spacer(Modifier.height(18.dp))
            }
        }
        if (footer != null) Column(Modifier.fillMaxWidth().background(Kanbu.Background.copy(alpha = 0.35f)).navigationBarsPadding()) { footer() }
        }
    }
}

/** A footer row in an [OptionsSheet]: same look as its items, without closing the sheet on tap. */
@Composable
fun OptionsSheetRow(icon: ImageVector?, label: String, sublabel: String? = null, onClick: () -> Unit, trailing: (@Composable () -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(26.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(label, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sublabel != null) Text(sublabel, color = Kanbu.TextDim, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        trailing?.invoke()
    }
}

/** [OptionsSheet] in its own full-screen window, for screens that can't draw it over themselves. */
@Composable
fun OptionsSheetWindow(items: List<OptionItem>, onDismiss: () -> Unit, title: String? = null, footer: (@Composable () -> Unit)? = null) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        OptionsSheet(items, onDismiss, title, footer)
    }
}
