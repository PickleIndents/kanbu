package com.ricky.kanbu.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.ricky.kanbu.ui.theme.Kanbu

/**
 * Kanbu's switch: small and squared-off. On, it fills with [color] and the knob turns white; off, it's an
 * outline in [color]. With [onCheckedChange] null it only shows the state (a surrounding row handles taps).
 */
@Composable
fun KanbuToggle(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    color: Color = Kanbu.Accent,
) {
    val shift by animateDpAsState(if (checked) 18.dp else 0.dp, label = "kanbu-toggle")
    val shape = RoundedCornerShape(5.dp)
    val tap = if (onCheckedChange != null) Modifier.toggleable(checked, role = Role.Switch, onValueChange = onCheckedChange) else Modifier
    // A 48dp tap area around the 38×20 switch.
    Box(modifier.then(tap).padding(horizontal = 5.dp, vertical = 14.dp)) {
        Box(
            Modifier.size(width = 38.dp, height = 20.dp).clip(shape)
                .background(if (checked) color else Kanbu.Card).border(1.5.dp, color, shape).padding(3.dp),
        ) {
            Box(Modifier.offset(x = shift).size(14.dp).clip(RoundedCornerShape(3.dp)).background(if (checked) Color.White else color))
        }
    }
}
