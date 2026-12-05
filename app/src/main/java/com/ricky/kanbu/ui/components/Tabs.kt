package com.ricky.kanbu.ui.components

import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ricky.kanbu.ui.theme.Kanbu

/**
 * AnYme 11's tab bar: 40dp tall, upper-case letter-spaced labels, white when selected,
 * faded otherwise, and a thick white indicator the full width of the tab.
 */
@Composable
fun KanbuTabs(titles: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    ScrollableTabRow(
        selectedTabIndex = selected,
        modifier = modifier,
        containerColor = Kanbu.Background,
        contentColor = Color.White,
        edgePadding = 0.dp,
        divider = {},
        indicator = { positions ->
            if (selected < positions.size) {
                TabRowDefaults.SecondaryIndicator(
                    modifier = Modifier.tabIndicatorOffset(positions[selected]),
                    height = 5.dp,
                    color = Color.White,
                )
            }
        },
    ) {
        titles.forEachIndexed { index, title ->
            Tab(
                selected = index == selected,
                onClick = { onSelect(index) },
                selectedContentColor = Color.White,
                unselectedContentColor = Kanbu.TabInactive,
                text ={ Text(title.uppercase(), fontWeight = FontWeight.Bold, fontSize = 15.sp, letterSpacing = 1.2.sp, maxLines = 1) },
            )
        }
    }
}
