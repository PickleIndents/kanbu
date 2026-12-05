package com.ricky.kanbu.ui.components

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.ricky.kanbu.data.jikan.StreamLink
import com.ricky.kanbu.ui.theme.Kanbu

/** "#F88B24" -> Color, or null. */
private fun parseColor(hex: String?): Color? = runCatching {
    Color(android.graphics.Color.parseColor(hex ?: return null))
}.getOrNull()

/**
 * AnYme's "Select Your Preferred Host" dialog, for the official services Kanbu links to:
 * a "Remember For All Anime" checkbox, filter chips (languages AniList lists for the links),
 * then one card per service. Picking one opens it.
 */
@Composable
fun ServicePickerDialog(
    services: List<StreamLink>,
    preferred: String?,
    onPick: (StreamLink, rememberForAll: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var rememberAll by remember { mutableStateOf(preferred != null) }
    var language by remember { mutableStateOf<String?>(null) }
    val languages = services.mapNotNull { it.language?.takeIf { l -> l.isNotBlank() } }.distinct().sorted()
    val shown = services.filter { language == null || it.language == language }
    // Your remembered service is the recommended one; otherwise the first listed.
    val recommended = services.firstOrNull { it.name == preferred }?.name ?: services.firstOrNull()?.name

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.padding(horizontal = 18.dp, vertical = 40.dp).fillMaxWidth()
                .clip(RoundedCornerShape(4.dp)).background(Kanbu.Background),
        ) {
            Text(
                "Select Your Preferred Service",
                color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().background(Kanbu.Card).padding(vertical = 12.dp),
            )
            Row(
                Modifier.fillMaxWidth().background(Kanbu.Card).clickable { rememberAll = !rememberAll }.padding(start = 2.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(rememberAll, { rememberAll = it }, colors = CheckboxDefaults.colors(checkedColor = Kanbu.Accent, checkmarkColor = Kanbu.Background, uncheckedColor = Kanbu.TextDim))
                Text("Remember For All Anime", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
            if (languages.isNotEmpty()) Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlineChip("All", { language = null }, selected = language == null)
                languages.forEach { l -> OutlineChip(l, { language = if (language == l) null else l }, selected = language == l) }
            }
            LazyColumn(
                Modifier.fillMaxWidth().weight(1f, fill = false),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = if (languages.isEmpty()) 12.dp else 0.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(shown, key = { it.name + it.url }) { s ->
                    ServiceCard(s, recommended = s.name == recommended) { onPick(s, rememberAll) }
                }
            }
        }
    }
}

@Composable
private fun ServiceCard(service: StreamLink, recommended: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(Kanbu.Card).clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (service.icon != null) {
                Box(
                    Modifier.size(30.dp).clip(RoundedCornerShape(6.dp)).background(parseColor(service.color) ?: Kanbu.CardRaised),
                    contentAlignment = Alignment.Center,
                ) { AsyncImage(service.icon, null, modifier = Modifier.size(20.dp)) }
                Spacer(Modifier.width(10.dp))
            }
            Text(service.name, color = Kanbu.Accent, fontSize = 25.sp, fontWeight = FontWeight.Bold)
        }
        service.notes?.let {
            Spacer(Modifier.height(4.dp))
            Text(it, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        }
        service.language?.let {
            Spacer(Modifier.height(4.dp))
            Text("Language: $it", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
        Text(
            Uri.parse(service.url).host?.removePrefix("www.") ?: service.url,
            color = Kanbu.Accent.copy(alpha = 0.75f), fontSize = 15.sp, fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(top = 2.dp),
        )
        if (recommended) {
            Spacer(Modifier.height(12.dp))
            Text(
                "Recommended", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(Kanbu.Accent).padding(horizontal = 16.dp, vertical = 7.dp),
            )
        }
    }
}
