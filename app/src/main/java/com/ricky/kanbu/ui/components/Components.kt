@file:OptIn(ExperimentalMaterial3Api::class)

package com.ricky.kanbu.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.ricky.kanbu.ui.theme.Kanbu
import kotlinx.coroutines.CancellationException

sealed interface Load<out T> {
    data object Loading : Load<Nothing>
    data class Ok<T>(val value: T) : Load<T>
    data class Err(val message: String) : Load<Nothing>
}

class LoadState<T>(val load: Load<T>, val retry: () -> Unit)

/** Runs [block] whenever [keys] change (or on retry) and exposes loading / result / error. */
@Composable
fun <T> rememberLoad(vararg keys: Any?, block: suspend () -> T): LoadState<T> {
    var attempt by remember { mutableIntStateOf(0) }
    var state by remember(*keys) { mutableStateOf<Load<T>>(Load.Loading) }
    LaunchedEffect(*keys, attempt) {
        state = Load.Loading
        state = try {
            Load.Ok(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Load.Err(e.message ?: "Something went wrong")
        }
    }
    return LoadState(state) { attempt++ }
}

/** [fullScreen]: a whole screen's first load, shown as the logo loader in the middle of the page. */
@Composable
fun <T> LoadContent(state: LoadState<T>, modifier: Modifier = Modifier, fullScreen: Boolean = false, content: @Composable (T) -> Unit) {
    when (val load = state.load) {
        Load.Loading -> if (fullScreen) ScreenLoader(modifier) else LoadingBox(modifier)
        is Load.Err -> ErrorBox(load.message, state.retry, modifier)
        is Load.Ok -> content(load.value)
    }
}

@Composable
fun LoadingBox(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        KanbuLoader()
    }
}

@Composable
fun ErrorBox(message: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(message, color = Color.White, fontSize = 15.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(12.dp))
        AccentButton("Retry", onRetry)
    }
}

@Composable
fun EmptyState(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    action: String? = null,
    onAction: () -> Unit = {},
) {
    Column(
        modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (title.isNotBlank()) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White, textAlign = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
        }
        Text(body, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, lineHeight = 21.sp)
        if (action != null) {
            Spacer(Modifier.height(16.dp))
            AccentButton(action, onAction)
        }
    }
}

@Composable
fun AccentButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = Kanbu.Primary, enabled: Boolean = true) {
    Button(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shape = RoundedCornerShape(4.dp),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = Color.White),
    ) { Text(text.uppercase(), fontWeight = FontWeight.Bold, letterSpacing = 1.sp, fontSize = 14.sp) }
}

@Composable
fun OutlineAccentButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(4.dp),
        border = BorderStroke(2.dp, Kanbu.Accent),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
    ) {
        if (leading != null) {
            leading(); Spacer(Modifier.width(8.dp))
        }
        Text(text.uppercase(), fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp, fontSize = 15.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
    }
}

/** Opens the side menu; provided by the root so every screen's hamburger works. */
val LocalOpenDrawer = staticCompositionLocalOf<() -> Unit> { {} }

@Composable
fun KanbuTopBar(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val openDrawer = LocalOpenDrawer.current
    Row(
        modifier.fillMaxWidth().height(56.dp).background(Kanbu.Background),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = { onBack?.invoke() ?: openDrawer() }, modifier = Modifier.size(56.dp)) {
            Icon(
                if (onBack != null) Icons.AutoMirrored.Filled.ArrowBack else Icons.Filled.Menu,
                contentDescription = if (onBack != null) "Back" else "Open menu",
                tint = Color.White,
            )
        }
        Spacer(Modifier.width(16.dp))
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        actions()
    }
}

/** Full-width checkbox strip under a toolbar, e.g. "Hide Already Added": the app's style for show/hide filters. */
@Composable
fun CheckboxBar(label: String, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().background(Kanbu.Card).clickable { onChange(!checked) }.padding(start = 4.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.material3.Checkbox(
            checked, onChange,
            colors = androidx.compose.material3.CheckboxDefaults.colors(checkedColor = Kanbu.Accent, checkmarkColor = Kanbu.Background, uncheckedColor = Kanbu.TextDim),
        )
        Text(label, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun ToolbarTextAction(text: String, onClick: () -> Unit) {
    Text(
        text.uppercase(),
        color = Color.White,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        letterSpacing = 0.5.sp,
        modifier = Modifier.clip(RoundedCornerShape(4.dp)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 14.dp),
    )
}

@Composable
fun SectionCard(
    title: String,
    modifier: Modifier = Modifier,
    link: String? = null,
    onLink: () -> Unit = {},
    horizontalMargin: Dp = 12.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .padding(horizontal = horizontalMargin, vertical = 6.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(Kanbu.Card)
            .padding(bottom = 12.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.weight(1f))
            if (link != null) LinkText(link, onLink)
        }
        content()
    }
}

@Composable
fun LinkText(text: String, onClick: () -> Unit, color: Color = Color.White) {
    Text(
        text,
        color = color,
        fontSize = 14.sp,
        fontWeight = FontWeight.Medium,
        textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline,
        modifier = Modifier.clickable(onClick = onClick).padding(vertical = 4.dp),
    )
}

@Composable
fun OutlineChip(text: String, onClick: () -> Unit, selected: Boolean = false, small: Boolean = false, logo: String? = null) {
    val modifier = Modifier
        .height(if (small) 30.dp else 32.dp)
        .clip(RoundedCornerShape(4.dp))
        .background(if (selected) Kanbu.Accent.copy(alpha = 0.25f) else Color.Transparent)
        .border(2.dp, Kanbu.Accent, RoundedCornerShape(4.dp))
        .clickable(onClick = onClick)
    val label = @Composable { m: Modifier ->
        Text(text, color = Color.White, fontWeight = FontWeight.Bold, fontSize = if (small) 14.sp else 16.sp, modifier = m)
    }
    if (logo == null) {
        label(modifier.padding(horizontal = 14.dp, vertical = if (small) 4.dp else 5.dp))
        return
    }
    Row(modifier.padding(start = 10.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        AsyncImage(logo, null, modifier = Modifier.size(if (small) 14.dp else 16.dp).clip(RoundedCornerShape(3.dp)))
        Spacer(Modifier.width(6.dp))
        label(Modifier)
    }
}

data class CardBadge(val text: String, val color: Color = Kanbu.Badge)

@Composable
fun CoverCard(
    title: String,
    imageUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp? = 105.dp,
    badge: CardBadge? = null,
    bottomBadge: CardBadge? = null,
    score: String? = null,
    footer: String? = null,
    favorite: Boolean = false,
) {
    Column(
        (if (width != null) modifier.width(width) else modifier.fillMaxWidth())
            .clip(RoundedCornerShape(4.dp))
            .clickable(onClick = onClick),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(105f / 165f).clip(RoundedCornerShape(4.dp)).background(Kanbu.CardRaised)) {
            AsyncImage(imageUrl, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            if (badge != null) {
                Text(
                    badge.text,
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.TopEnd).padding(3.dp)
                        .clip(RoundedCornerShape(6.dp)).background(badge.color)
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                )
            }
            if (bottomBadge != null) {
                Text(
                    bottomBadge.text,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.BottomStart).padding(4.dp)
                        .clip(RoundedCornerShape(3.dp)).background(bottomBadge.color)
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                )
            }
            if (favorite) {
                OutlinedHeart(Modifier.align(Alignment.TopStart).padding(5.dp).size(20.dp), "Favorite")
            }
        }
        Text(
            title,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = Color.White,
            maxLines = 2,
            minLines = 2,
            lineHeight = 18.sp,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 3.dp, end = 3.dp, top = 6.dp),
        )
        if (score != null || footer != null) {
            Row(Modifier.padding(start = 3.dp, top = 4.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                if (score != null) {
                    Icon(Icons.Filled.Star, null, tint = Color.White, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(3.dp))
                    Text(score, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                if (footer != null) {
                    if (score != null) Spacer(Modifier.width(8.dp))
                    Text(footer, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
    }
}

@Composable
fun <T> CoverRow(items: List<T>, key: (T) -> Any, card: @Composable (T) -> Unit) {
    LazyRow(contentPadding = PaddingValues(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(items, key = key) { card(it) }
    }
}

@Composable
fun AnimeCard(
    title: String,
    imageUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    score: String? = null,
    badge: CardBadge? = null,
    subtitle: String? = null,
    favorite: Boolean = false,
) = CoverCard(
    title = title, imageUrl = imageUrl, onClick = onClick, modifier = modifier, width = null,
    badge = badge, score = score, footer = subtitle, favorite = favorite,
)

@Composable
fun <T> CardGrid(
    items: List<T>,
    key: (T) -> Any,
    modifier: Modifier = Modifier,
    header: (@Composable () -> Unit)? = null,
    /** Called when the last few cards come into view, to load the next page. */
    onEndReached: (() -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
    card: @Composable (T) -> Unit,
) {
    val state = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    if (onEndReached != null) {
        val nearEnd by remember(items.size) {
            androidx.compose.runtime.derivedStateOf {
                val last = state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                items.isNotEmpty() && last >= state.layoutInfo.totalItemsCount - 8
            }
        }
        androidx.compose.runtime.LaunchedEffect(nearEnd, items.size) { if (nearEnd) onEndReached() }
    }
    LazyVerticalGrid(
        state = state,
        columns = GridCells.Adaptive(minSize = 105.dp),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (header != null) item(span = { GridItemSpan(maxLineSpan) }) { header() }
        items(items, key = key) { card(it) }
        if (footer != null) item(span = { GridItemSpan(maxLineSpan) }) { footer() }
    }
}

@Composable
fun ScreenTitle(text: String, modifier: Modifier = Modifier, actions: @Composable RowScope.() -> Unit = {}) =
    KanbuTopBar(text, modifier, actions = actions)

fun progressText(watched: Int, total: Int?): String =
    if (total != null && total > 0) "$watched/$total (${watched * 100 / total}%)" else "$watched/?"

/** Two decimals for MAL/Jikan ("9.13"), one for AniList's whole-percent scores ("9.0"). */
fun formatScore(score: Double?): String? = score?.let {
    val two = String.format(java.util.Locale.US, "%.2f", it)
    if (two.endsWith("0")) two.dropLast(1) else two
}

fun timeAgo(epochSeconds: Long): String {
    val minutes = (System.currentTimeMillis() / 1000 - epochSeconds).coerceAtLeast(0) / 60
    return when {
        minutes < 1 -> "just now"
        minutes < 60 -> "${minutes}m ago"
        minutes < 48 * 60 -> "${minutes / 60}h ago"
        else -> "${minutes / 1440}d ago"
    }
}

/** "2d 4h 12m" before [epochSeconds], "3h 5m ago" after. */
fun countdown(epochSeconds: Long): String {
    var diff = epochSeconds - System.currentTimeMillis() / 1000
    val past = diff < 0
    if (past) diff = -diff
    val d = diff / 86400
    val h = diff % 86400 / 3600
    val m = diff % 3600 / 60
    val text = buildString {
        if (d > 0) append("${d}d ")
        if (d > 0 || h > 0) append("${h}h ")
        append("${m}m")
    }
    return if (past) "$text ago" else "in $text"
}

/** The favourite heart: red with a white outline, so it reads on any cover. */
@Composable
fun OutlinedHeart(modifier: Modifier = Modifier, contentDescription: String? = null) {
    Box(modifier) {
        Icon(Icons.Filled.Favorite, contentDescription, tint = Kanbu.Heart, modifier = Modifier.fillMaxSize())
        Icon(Icons.Outlined.FavoriteBorder, null, tint = Color.White, modifier = Modifier.fillMaxSize())
    }
}
