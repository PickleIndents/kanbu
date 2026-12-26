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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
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
import com.ricky.kanbu.data.debrid.DebridService
import com.ricky.kanbu.data.ExtraSites
import com.ricky.kanbu.data.siteLogo
import com.ricky.kanbu.data.jikan.StreamLink
import com.ricky.kanbu.ui.theme.Kanbu

/** How a debrid service is stored as the remembered "service" choice: "debrid:TORBOX". */
const val DEBRID_CHOICE_PREFIX = "debrid:"

/** The filter pills above the Sites list, in order; ones no site offers are left out. */
private val SITE_FILTERS = listOf("1080p", "HD", "Dub", "Sub", "Soft subs", "Hard subs")

/** "Sub" covers soft and hard subs too, and "HD" covers 1080p. */
private fun StreamLink.offers(feature: String): Boolean = feature in features || when (feature) {
    "Sub" -> features.any { it.endsWith("subs") }
    "HD" -> "1080p" in features
    else -> false
}

/** Picking a debrid service makes the Watch button play episodes through it; picking a site opens it. */
@Composable
fun ServicePickerDialog(
    services: List<StreamLink>,
    preferred: String?,
    onPick: (StreamLink, rememberForAll: Boolean) -> Unit,
    onDismiss: () -> Unit,
    debrid: List<DebridService> = emptyList(),
    pickedDebrid: DebridService? = null,
    onPickDebrid: (DebridService, rememberForAll: Boolean) -> Unit = { _, _ -> },
    onConnectDebrid: () -> Unit = {},
    extra: List<StreamLink> = emptyList(),
    current: String? = null,
) {
    var rememberAll by remember { mutableStateOf(preferred != null) }
    var tab by remember {
        mutableStateOf(
            // Sites first, unless a debrid service or a paid site is the current choice.
            when {
                pickedDebrid != null -> 1
                extra.none { it.name == current } && services.any { it.name == current } -> 0
                extra.isNotEmpty() -> 2
                services.isNotEmpty() -> 0
                else -> 1
            }
        )
    }
    var language by remember { mutableStateOf<String?>(null) }
    var feature by remember { mutableStateOf<String?>(null) }
    val languages = services.mapNotNull { it.language?.takeIf { l -> l.isNotBlank() } }.distinct().sorted()
    val shown = services.filter { language == null || it.language == language }
    val recommended = services.firstOrNull { it.name == preferred }?.name ?: services.firstOrNull()?.name

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.padding(horizontal = 18.dp, vertical = 40.dp).fillMaxWidth()
                .clip(RoundedCornerShape(4.dp)).background(Kanbu.Background),
        ) {
            Text(
                "Select Your Preferred Host",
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
            // Shown order: Sites (other sources), Debrid, Paid (official streaming). Internal ids: 2, 1, 0.
            val tabs = buildList {
                if (extra.isNotEmpty()) add(2 to "Sites")
                add(1 to "Debrid")
                add(0 to "Paid")
            }
            KanbuTabs(tabs.map { it.second }, tabs.indexOfFirst { it.first == tab }.coerceAtLeast(0), { tab = tabs[it].first }, Modifier.fillMaxWidth())
            if (tab == 2) {
                // Outlined pills that narrow the list to sites offering that; tap again to show them all.
                val features = SITE_FILTERS.filter { f -> extra.any { it.offers(f) } }
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, top = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    features.forEach { f -> OutlineChip(f, { feature = if (feature == f) null else f }, selected = feature == f, pill = true) }
                }
                LazyColumn(
                    Modifier.fillMaxWidth().weight(1f, fill = false),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(extra.filter { s -> feature?.let(s::offers) ?: true }, key = { it.name }) { s ->
                        ServiceCard(s, recommended = s.name in ExtraSites.recommended, selected = s.name == current) { onPick(s, rememberAll) }
                    }
                }
                return@Column
            }
            if (tab == 1) {
                DebridTab(debrid, pickedDebrid, onPick = { onPickDebrid(it, rememberAll) }, onConnect = onConnectDebrid)
                return@Column
            }
            if (services.isEmpty()) {
                Text(
                    "No official streaming sites are listed for this show.",
                    color = Color.White, fontSize = 16.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                )
                return@Column
            }
            if (languages.isNotEmpty()) Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlineChip("All", { language = null }, selected = language == null, pill = true)
                languages.forEach { l -> OutlineChip(l, { language = if (language == l) null else l }, selected = language == l, pill = true) }
            }
            LazyColumn(
                Modifier.fillMaxWidth().weight(1f, fill = false),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = if (languages.isEmpty()) 12.dp else 0.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(shown, key = { it.name + it.url }) { s ->
                    ServiceCard(s, recommended = s.name == recommended, selected = s.name == current) { onPick(s, rememberAll) }
                }
            }
        }
    }
}

@Composable
private fun DebridTab(services: List<DebridService>, picked: DebridService?, onPick: (DebridService) -> Unit, onConnect: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (services.isEmpty()) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(Kanbu.Card).clickable(onClick = onConnect)
                    .padding(horizontal = 14.dp, vertical = 14.dp),
            ) {
                Text("Connect a debrid service", color = Kanbu.Accent, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Real-Debrid, AllDebrid, Premiumize or TorBox. Then the Watch button finds and plays episodes for you.",
                    color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium,
                )
                Text("Open Settings", color = Kanbu.Accent.copy(alpha = 0.75f), fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 6.dp))
            }
            return@Column
        }
        services.forEach { s ->
            Column(
                Modifier.optionCard(selected = s == picked).clickable { onPick(s) }
                    .padding(horizontal = 14.dp, vertical = 14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SiteLogo(siteLogo(s.domain))
                    Text(s.label, color = if (s == picked) Color.White else Kanbu.Accent, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(4.dp))
                Text("Finds each episode on Nyaa and plays it with your ${s.label} account", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                if (s == picked) {
                    Spacer(Modifier.height(12.dp))
                    SelectedTick()
                }
            }
        }
    }
}

/** A picker card; the selected one is solid blue, with white text. */
private fun Modifier.optionCard(selected: Boolean): Modifier {
    return fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(if (selected) Kanbu.Primary else Kanbu.Card)
}

/** Marks the selected (blue) card: a blue tick on a white pill, as tall as the "Recommended" one beside it. */
@Composable
private fun SelectedTick() {
    Box(Modifier.height(BADGE_HEIGHT).clip(RoundedCornerShape(50)).background(Color.White).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
        Icon(Icons.Filled.Check, "Selected", tint = Kanbu.Primary, modifier = Modifier.size(24.dp))
    }
}

private val BADGE_HEIGHT = 38.dp

/** Colours swap on the selected (blue) card so it stands out. */
@Composable
private fun RecommendedBadge(onBlue: Boolean) {
    Box(
        Modifier.height(BADGE_HEIGHT).clip(RoundedCornerShape(50)).background(if (onBlue) Color.White else Kanbu.Accent).padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) { Text("Recommended", color = if (onBlue) Kanbu.Primary else Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold) }
}

@Composable
fun SiteLogo(url: String, background: Color? = null) {
    Box(
        Modifier.size(22.dp).clip(RoundedCornerShape(5.dp)).background(background ?: Kanbu.CardRaised),
        contentAlignment = Alignment.Center,
    ) { AsyncImage(url, null, modifier = Modifier.size(15.dp)) }
    Spacer(Modifier.width(8.dp))
}

@Composable
private fun ServiceCard(service: StreamLink, recommended: Boolean, selected: Boolean = false, onClick: () -> Unit) {
    Column(
        Modifier.optionCard(selected).clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
    ) {
        Text(service.name, color = if (selected) Color.White else Kanbu.Accent, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        service.notes?.let {
            Spacer(Modifier.height(4.dp))
            Text(it, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        service.language?.let {
            Spacer(Modifier.height(4.dp))
            Text("Language: $it", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
        // What the site offers ("Soft subs, Dub, 1080p"), or its address when that isn't known.
        Text(
            service.features.joinToString(", ").ifEmpty { Uri.parse(service.url).host?.removePrefix("www.") ?: service.url },
            color = if (selected) Color.White else Kanbu.Accent.copy(alpha = 0.75f), fontSize = 15.sp, fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(top = 4.dp),
        )
        if (recommended || selected) {
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (selected) SelectedTick()
                if (recommended) RecommendedBadge(onBlue = selected)
            }
        }
    }
}
