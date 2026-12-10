package com.ricky.kanbu.ui.screens

import androidx.compose.runtime.LaunchedEffect
import com.ricky.kanbu.ui.components.MenuTarget
import com.ricky.kanbu.ui.components.AnimeMenuKind
import com.ricky.kanbu.ui.components.rememberAnimeMenu
import com.ricky.kanbu.ui.components.ScoreBarChart
import com.ricky.kanbu.data.titles
import com.ricky.kanbu.ui.components.shown
import com.ricky.kanbu.ui.components.CardBadge
import com.ricky.kanbu.ui.components.CoverCard
import com.ricky.kanbu.ui.components.CardGrid
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ricky.kanbu.appContainer
import com.ricky.kanbu.data.Level
import com.ricky.kanbu.data.ListStatus
import com.ricky.kanbu.ui.components.EmptyState
import com.ricky.kanbu.ui.components.KanbuTopBar
import com.ricky.kanbu.ui.components.SectionCard
import com.ricky.kanbu.ui.components.ToolbarTextAction
import com.ricky.kanbu.ui.theme.GoogleSans
import com.ricky.kanbu.ui.theme.Kanbu
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.sin

@Composable
fun StatsScreen(
    onSettings: () -> Unit,
    onOpenFavorites: () -> Unit = {},
    onOpenHome: () -> Unit = {},
    /** Shows you scored [score]; 0 means unranked (no score yet). */
    onOpenScore: (score: Int) -> Unit = {},
) {
    val context = LocalContext.current
    val app = remember { context.appContainer() }
    val library by app.library.observeAll().collectAsState(initial = emptyList())
    val loggedIn by app.auth.loggedIn.collectAsState()
    val favorites by app.kanon.allFavorites().collectAsState(initial = emptyList())
    val notes by app.kanon.allNotes().collectAsState(initial = emptyList())
    var info by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        KanbuTopBar("Stats") { ToolbarTextAction("Info") { info = true } }
        // Nothing from a previous sign-in (or kept on the phone) shows while signed out.
        if (!loggedIn) {
            com.ricky.kanbu.ui.components.SignInToSync("Your stats, level, notes and favourites", onSettings)
            return@Column
        }
        if (library.isEmpty()) {
            EmptyState("", "Your list is empty. Add some shows and your stats show up here.")
            return@Column
        }

        val episodes = library.sumOf { it.watched }
        val completed = library.count { it.status == ListStatus.COMPLETED.key }
        val scored = library.filter { it.score > 0 }
        val mean = if (scored.isEmpty()) null else scored.sumOf { it.score }.toDouble() / scored.size
        // ~24 minutes per episode, MAL's usual figure.
        val days = episodes * 24 / 60.0 / 24.0
        val level = Level.from(Level.xpOf(episodes, completed, notes.size, favorites.size))
        // Opening Stats counts the level-ups as seen, which clears their number on the tab.
        LaunchedEffect(level.level) { app.settings.setSeenLevel(level.level) }
        val since = remember { SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.US).format(Date(app.settings.firstUsedAt)) }

        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 6.dp)) {
            LevelCard(level)

            TileRow(
                { StatTile("Kanbu User Since:", since, Modifier.weight(1f)) },
                { StatTile("Favorites Added:", favorites.size.toString(), Modifier.weight(1f), onClick = onOpenFavorites) },
            )
            TileRow(
                { StatTile("Notes Written:", notes.size.toString(), Modifier.weight(1f), onClick = onOpenFavorites) },
                { StatTile("Shows on List:", library.size.toString(), Modifier.weight(1f), onClick = onOpenHome) },
            )
            TileRow(
                { StatTile("Episodes Watched:", "%,d".format(episodes), Modifier.weight(1f), onClick = onOpenHome) },
                { StatTile("Days Wasted:", String.format(Locale.US, "%.1f", days), Modifier.weight(1f)) },
            )
            TileRow(
                { StatTile("Shows Completed:", completed.toString(), Modifier.weight(1f), onClick = onOpenHome) },
                { StatTile("Mean Score:", mean?.let { String.format(Locale.US, "%.2f", it) } ?: "–", Modifier.weight(1f)) },
            )

            ScoreDistribution(
                counts = (1..10).map { s -> scored.count { it.score == s } },
                // Unranked = started but not scored; Plan to Watch shows can't be scored yet.
                unranked = library.count { it.score == 0 && it.status != ListStatus.PLANNED.key },
                onOpenScore = onOpenScore,
            )

            SectionCard("Status") {
                val max = ListStatus.entries.maxOf { s -> library.count { it.status == s.key } }.coerceAtLeast(1)
                ListStatus.entries.forEach { s ->
                    val count = library.count { it.status == s.key }
                    BarRow(s.label, count, count.toFloat() / max, Kanbu.statusColor(s))
                }
            }
            SectionCard("Types") {
                val byType = library.groupBy { it.type ?: "Unknown" }.mapValues { it.value.size }.toList().sortedByDescending { it.second }
                val max = byType.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1
                byType.forEach { (t, c) -> BarRow(t, c, c.toFloat() / max, Kanbu.Primary) }
            }
            Spacer(Modifier.height(12.dp))
        }
    }

    if (info) {
        AlertDialog(
            onDismissRequest = { info = false },
            containerColor = Kanbu.Card,
            title = { Text("Level Info", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    // "< 5: Noob" for each rank, and "+ 80: Kami" for the last, which has no end.
                    val last = Level.RANKS.dropLast(1).lastOrNull()?.first
                    Level.RANKS.forEach { (below, name) ->
                        Text(if (below != null) "< $below: $name" else "+ $last: $name", color = Kanbu.Text, fontSize = 17.sp, lineHeight = 26.sp)
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(
                        "Everything you do earns XP:\n" +
                            "• 1 XP per episode watched\n" +
                            "• 10 XP per completed show\n" +
                            "• 5 XP per episode note\n" +
                            "• 3 XP per favorite character\n\n" +
                            "Each level needs a little more XP than the last. Days Wasted assumes about 24 minutes per episode.",
                        color = Kanbu.TextDim, fontSize = 14.sp, lineHeight = 20.sp,
                    )
                }
            },
            confirmButton = { TextButton(onClick = { info = false }) { Text("OK", color = Kanbu.Accent) } },
        )
    }
}

@Composable
private fun LevelCard(level: Level) {
    Box(
        Modifier.padding(horizontal = 12.dp, vertical = 6.dp).fillMaxWidth().height(100.dp)
            .clip(RoundedCornerShape(4.dp)).background(Kanbu.Card),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            fun wave(base: Float, amp: Float, phase: Float, color: Color) {
                val path = Path().apply {
                    moveTo(0f, 0f)
                    lineTo(0f, base)
                    var x = 0f
                    while (x <= w) {
                        lineTo(x, base + amp * sin((x / w) * 2 * PI.toFloat() * 1.1f + phase))
                        x += 6f
                    }
                    lineTo(w, 0f)
                    close()
                }
                drawPath(path, color)
            }
            wave(h * 0.48f, h * 0.10f, 2.2f, Color(0xFF1F5F94))
            wave(h * 0.30f, h * 0.12f, 0.4f, Kanbu.Accent)
            drawRect(Color(0x33FFFFFF), Offset(0f, h - 4.dp.toPx()), Size(w, 4.dp.toPx()))
            drawRect(Kanbu.Accent, Offset(0f, h - 4.dp.toPx()), Size(w * level.progress, 4.dp.toPx()))
        }
        Column(Modifier.align(Alignment.CenterStart).padding(start = 12.dp, top = 4.dp)) {
            Text("Level: ${level.level}", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold, lineHeight = 38.sp)
            Text("${level.rank} (${level.xpIntoLevel}/${level.xpForLevel} XP)", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun TileRow(left: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit, right: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(
        Modifier.padding(horizontal = 12.dp, vertical = 6.dp).fillMaxWidth().height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        left(); right()
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier, onClick: (() -> Unit)? = null) {
    Column(
        modifier.fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(Kanbu.Card)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 16.dp),
    ) {
        Text(label, color = Kanbu.Accent, fontSize = 16.sp, fontWeight = FontWeight.Medium, textDecoration = TextDecoration.Underline, lineHeight = 20.sp)
        Spacer(Modifier.height(4.dp))
        Text(
            value, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1,
            textDecoration = if (onClick != null) TextDecoration.Underline else null,
        )
    }
}

@Composable
private fun ScoreDistribution(counts: List<Int>, unranked: Int, onOpenScore: (Int) -> Unit) {

    Column(
        Modifier.padding(horizontal = 12.dp, vertical = 6.dp).fillMaxWidth()
            .clip(RoundedCornerShape(4.dp)).background(Kanbu.Card).padding(12.dp),
    ) {
        Text("Score Distribution", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Text(
            "$unranked unranked shows", color = Kanbu.Accent, fontSize = 15.sp, fontWeight = FontWeight.Medium,
            textDecoration = TextDecoration.Underline,
            modifier = Modifier.clickable(enabled = unranked > 0) { onOpenScore(0) }.padding(vertical = 2.dp),
        )
        Spacer(Modifier.height(10.dp))
        ScoreBarChart(counts, onBarClick = onOpenScore)
    }
}

@Composable
private fun BarRow(label: String, count: Int, fraction: Float, color: Color) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.width(96.dp))
        Box(Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(5.dp)).background(Kanbu.Background)) {
            Box(Modifier.fillMaxWidth(fraction.coerceIn(0.02f, 1f)).height(10.dp).clip(RoundedCornerShape(5.dp)).background(color))
        }
        Text(count.toString(), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(44.dp).padding(start = 8.dp))
    }
}

/** Your shows with one score; score 0 lists the ones started but not scored. */
@Composable
fun ScoredShowsScreen(score: Int, onBack: () -> Unit, onOpenAnime: (Int) -> Unit) {
    val animeMenu = rememberAnimeMenu(AnimeMenuKind.LIBRARY, onOpenAnime)
    val context = LocalContext.current
    val app = remember { context.appContainer() }
    val library by app.library.observeAll().collectAsState(initial = emptyList())
    val shows = library.filter { it.score == score && (score > 0 || it.status != ListStatus.PLANNED.key) }.sortedWith(compareBy({ ListStatus.of(it.status).ordinal }, { it.title.lowercase() }))
    Column(Modifier.fillMaxSize()) {
        KanbuTopBar(if (score == 0) "Unranked (${shows.size})" else "Scored $score (${shows.size})", onBack = onBack)
        if (shows.isEmpty()) {
            EmptyState("", if (score == 0) "Every show on your list has a score." else "No shows with this score.")
        } else {
            CardGrid(shows, key = { it.animeId }) { e ->
                val status = ListStatus.of(e.status)
                CoverCard(
                    title = e.titles().shown(),
                    imageUrl = e.imageUrl,
                    onClick = { onOpenAnime(e.animeId) },
                    onLongClick = e.titles().shown().let { t -> { animeMenu(MenuTarget(e.animeId, t)) } },
                    width = null,
                    type = e.type,
                    bottomBadge = CardBadge(status.label, Kanbu.statusColor(status)),
                    score = e.score.takeIf { it > 0 }?.toString(),
                    footer = com.ricky.kanbu.ui.components.episodeFooter(e.watched, e.totalEpisodes),
                )
            }
        }
    }
}
