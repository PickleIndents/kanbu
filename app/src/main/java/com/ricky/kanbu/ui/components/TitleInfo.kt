package com.ricky.kanbu.ui.components

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ricky.kanbu.data.TitleLanguage
import com.ricky.kanbu.data.Titles
import com.ricky.kanbu.ui.theme.Kanbu

/** The title language picked in Settings; provided once at the root. */
val LocalTitleLanguage = staticCompositionLocalOf { TitleLanguage.ROMAJI }

/** Shorthand for "this title in the language picked in Settings". */
@Composable
fun Titles.shown(): String = pick(LocalTitleLanguage.current)

private fun TitleLanguage.otherLabel() = when (this) {
    TitleLanguage.ROMAJI -> "Original"
    TitleLanguage.ENGLISH -> "English"
    TitleLanguage.NATIVE -> "Japanese"
}

/**
 * The ▼ next to a title (as in AnYme's toolbar). It opens a small "Titles" panel with the other
 * versions of the title, e.g. "Original: Fullmetal Alchemist: Brotherhood"; tapping one copies it.
 */
@Composable
fun TitleInfoButton(titles: Titles, modifier: Modifier = Modifier, size: Dp = 24.dp, tint: Color = Color.White) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val shown = titles.pick(LocalTitleLanguage.current)
    val others = titles.all().filter { it.second != shown }
    var open by remember { mutableStateOf(false) }

    Box(modifier) {
        IconButton(onClick = { open = true }, modifier = Modifier.size(size + 12.dp)) {
            Icon(Icons.Filled.ArrowDropDown, contentDescription = "Other titles", tint = tint, modifier = Modifier.size(size + 4.dp))
        }
        DropdownMenu(open, onDismissRequest = { open = false }, containerColor = Kanbu.Card) {
            Column(Modifier.widthIn(min = 260.dp, max = 340.dp).padding(horizontal = 20.dp, vertical = 10.dp)) {
                Text("Titles", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 14.dp))
                if (others.isEmpty()) {
                    Text("No other title listed for this show.", color = Kanbu.TextDim, fontSize = 15.sp)
                }
                others.forEach { (lang, text) ->
                    Text(
                        "${lang.otherLabel()}: $text",
                        color = Color(0xFFB8BEC8),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 21.sp,
                        modifier = Modifier
                            .clickable {
                                clipboard.setText(AnnotatedString(text))
                                Toast.makeText(context, "Copied: $text", Toast.LENGTH_SHORT).show()
                                open = false
                            }
                            .padding(vertical = 6.dp),
                    )
                }
            }
        }
    }
}
