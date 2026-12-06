package com.ricky.kanbu

import com.ricky.kanbu.ui.screens.ScoredShowsScreen
import com.ricky.kanbu.ui.components.LocalTitleLanguage
import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.Sell
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Explicit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import coil.compose.AsyncImage
import com.ricky.kanbu.data.ListStatus
import com.ricky.kanbu.data.alerts.EpisodeAlerts
import com.ricky.kanbu.data.sync.BackgroundSync
import com.ricky.kanbu.ui.components.LocalOpenDrawer
import com.ricky.kanbu.ui.screens.AnimeListScreen
import com.ricky.kanbu.ui.screens.CalendarScreen
import com.ricky.kanbu.ui.screens.DetailScreen
import com.ricky.kanbu.ui.screens.DiscoverScreen
import com.ricky.kanbu.ui.screens.FavoritesScreen
import com.ricky.kanbu.ui.screens.HomeScreen
import com.ricky.kanbu.ui.screens.ProfileScreen
import com.ricky.kanbu.ui.screens.PlayerScreen
import com.ricky.kanbu.ui.screens.DebridScreen
import com.ricky.kanbu.ui.screens.AdvancedSearchScreen
import com.ricky.kanbu.ui.screens.LocalSearchScreen
import com.ricky.kanbu.ui.screens.RecommendationsScreen
import com.ricky.kanbu.ui.screens.SearchChooserDialog
import com.ricky.kanbu.ui.screens.SearchScreen
import com.ricky.kanbu.ui.screens.SeasonalScreen
import com.ricky.kanbu.ui.screens.StatsScreen
import com.ricky.kanbu.ui.theme.Kanbu
import com.ricky.kanbu.ui.theme.KanbuTheme
import kotlinx.coroutines.launch

class MainActivity : androidx.fragment.app.FragmentActivity() {

    /** Set when a new-episode notification is tapped; the root navigates to that show. */
    private val pendingAnime = mutableStateOf<Int?>(null)
    /** Set when the in-app browser hands over a page's video; the root opens it in the player. */
    private val pendingWebStream = mutableStateOf<PendingWebStream?>(null)

    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        // The launch screen's K finishes drawing, then fades and grows away into the app.
        installSplashScreen().setOnExitAnimationListener { splash ->
            // A fast start would cut the K off mid-stroke: wait out the rest of its animation (0 on older Android).
            val left = (splash.iconAnimationStartMillis + splash.iconAnimationDurationMillis - System.currentTimeMillis())
                .coerceIn(0L, 900L)
            splash.view.animate().setStartDelay(left).alpha(0f).scaleX(1.08f).scaleY(1.08f).setDuration(220L)
                .withEndAction { splash.remove() }.start()
        }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.statusBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        // Reading settings loads the saved theme before the first frame; also keep the window behind Compose in step.
        val settings = appContainer().settings
        lifecycleScope.launch {
            settings.oledTheme.collect { oled ->
                window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(if (oled) android.graphics.Color.BLACK else 0xFF111A29.toInt()))
            }
        }
        setContent {
            KanbuTheme {
                KanbuRoot(pendingAnime.value, { pendingAnime.value = null }, pendingWebStream.value) { pendingWebStream.value = null }
            }
        }
        handleOAuthRedirect(intent)
        handleNotificationTap(intent)
        handleWebStream(intent)

        // Android 13+ needs runtime permission for notifications; ask once.
        if (Build.VERSION.SDK_INT >= 33 && EpisodeAlerts.isEnabled(this) && !EpisodeAlerts.canNotify(this) && !EpisodeAlerts.permissionAsked(this)) {
            EpisodeAlerts.markPermissionAsked(this)
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // Pressing Home while a video plays shrinks it into a picture-in-picture window.
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (com.ricky.kanbu.ui.player.PipState.canEnter) enterPip()
    }

    fun enterPip() {
        runCatching {
            enterPictureInPictureMode(android.app.PictureInPictureParams.Builder().setAspectRatio(android.util.Rational(16, 9)).build())
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        com.ricky.kanbu.ui.player.PipState.inPip.value = isInPictureInPictureMode
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleOAuthRedirect(intent)
        handleNotificationTap(intent)
        handleWebStream(intent)
    }

    private fun handleWebStream(intent: Intent?) {
        val id = intent?.getStringExtra(com.ricky.kanbu.ui.browser.WebStreams.EXTRA_ID) ?: return
        intent.removeExtra(com.ricky.kanbu.ui.browser.WebStreams.EXTRA_ID)
        pendingWebStream.value = PendingWebStream(
            id,
            intent.getIntExtra(com.ricky.kanbu.ui.browser.WebStreams.EXTRA_ANIME, 0),
            intent.getIntExtra(com.ricky.kanbu.ui.browser.WebStreams.EXTRA_EPISODE, 0),
        )
    }

    private fun handleNotificationTap(intent: Intent?) {
        val animeId = intent?.getIntExtra(EpisodeAlerts.EXTRA_ANIME_ID, 0) ?: 0
        if (animeId > 0) {
            intent?.removeExtra(EpisodeAlerts.EXTRA_ANIME_ID)
            pendingAnime.value = animeId
        }
    }

    /** MyAnimeList sends the browser to kanbu://oauth?code=... once the user approves. */
    private fun handleOAuthRedirect(intent: Intent?) {
        val uri = intent?.data ?: return
        if (uri.scheme != "kanbu" || uri.host != "oauth") return
        setIntent(Intent(this, MainActivity::class.java)) // don't handle the same code twice
        val app = appContainer()
        lifecycleScope.launch {
            app.auth.handleRedirect(uri)
                .onSuccess {
                    Toast.makeText(this@MainActivity, "Signed in. Bringing in your list…", Toast.LENGTH_SHORT).show()
                    val sync = app.library.sync()
                    // Starts a fresh notes/favourites session for this account (also pulls notes from other devices).
                    val notes = app.sync.onMalSignIn()
                    BackgroundSync.schedulePeriodic(this@MainActivity)
                    val message = sync.fold(
                        { count -> notes.exceptionOrNull()?.let { "Synced $count shows. Notes sync: ${it.message}" } ?: "Synced $count shows, notes and favourites" },
                        { it.message ?: "Sync failed" },
                    )
                    Toast.makeText(this@MainActivity, message, Toast.LENGTH_LONG).show()
                }
                .onFailure { Toast.makeText(this@MainActivity, it.message ?: "Sign-in failed", Toast.LENGTH_LONG).show() }
        }
    }
}

private data class Tab(val route: String, val label: String, val icon: ImageVector, val selectedIcon: ImageVector)

private val tabs = listOf(
    Tab("home", "Home", Icons.Outlined.Home, Icons.Filled.Home),
    Tab("favorites", "Favorites", Icons.Outlined.FavoriteBorder, Icons.Filled.Favorite),
    Tab("discover", "Discover", Icons.Outlined.Explore, Icons.Filled.Explore),
    Tab("calendar", "Calendar", Icons.Outlined.CalendarToday, Icons.Filled.CalendarMonth),
    Tab("stats", "Stats", Icons.Outlined.BarChart, Icons.Outlined.BarChart),
)

private data class PendingWebStream(val id: String, val animeId: Int, val episode: Int)

@Composable
private fun KanbuRoot(
    pendingAnime: Int?,
    onPendingHandled: () -> Unit,
    pendingWebStream: PendingWebStream?,
    onWebStreamHandled: () -> Unit,
) {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val titleLanguage by LocalContext.current.appContainer().settings.titleLanguage.collectAsState()
    val scope = rememberCoroutineScope()
    val openAnime: (Int) -> Unit = { id -> nav.navigate("anime/$id") }
    var chooser by remember { mutableStateOf(false) }
    if (chooser) SearchChooserDialog(onPick = { mode -> chooser = false; nav.navigate(mode.route) }, onDismiss = { chooser = false })
    com.ricky.kanbu.ui.components.UpdateNotice()

    val goTab: (String) -> Unit = { r ->
        nav.navigate(r) {
            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    // On Home: first Back opens the side menu, a second Back soon after exits.
    val rootActivity = LocalContext.current as? android.app.Activity
    var homeBackAt by remember { mutableStateOf(0L) }
    BackHandler(enabled = drawer.isOpen) {
        if (route == "home" && System.currentTimeMillis() - homeBackAt < 2500) rootActivity?.finish()
        else scope.launch { drawer.close() }
    }
    BackHandler(enabled = !drawer.isOpen && route == "home") {
        homeBackAt = System.currentTimeMillis()
        scope.launch { drawer.open() }
        Toast.makeText(rootActivity, "Press back again to exit", Toast.LENGTH_SHORT).show()
    }

    LaunchedEffect(pendingWebStream) {
        val p = pendingWebStream ?: return@LaunchedEffect
        com.ricky.kanbu.ui.browser.WebStreams.get(p.id)?.let { s ->
            nav.navigate(
                "player?url=${android.net.Uri.encode(s.url)}&title=${android.net.Uri.encode(s.title)}" +
                    "&anime=${p.animeId}&ep=${p.episode}&web=${p.id}",
            )
        }
        onWebStreamHandled()
    }

    LaunchedEffect(pendingAnime) {
        if (pendingAnime != null) {
            nav.navigate("anime/$pendingAnime")
            onPendingHandled()
        }
    }

    ModalNavigationDrawer(
        drawerState = drawer,
        // Swipe right anywhere to open the menu; not in the player, where swipes belong to the video.
        gesturesEnabled = drawer.isOpen || route?.startsWith("player") != true,
        drawerContent = {
            KanbuDrawer(
                onNavigate = { r -> scope.launch { drawer.close() }; if (r in tabs.map { it.route }) goTab(r) else nav.navigate(r) },
                onOpenAnime = { id -> scope.launch { drawer.close() }; openAnime(id) },
            )
        },
    ) {
        CompositionLocalProvider(
            LocalOpenDrawer provides { scope.launch { drawer.open() } },
            LocalTitleLanguage provides titleLanguage,
        ) {
            Scaffold(
                containerColor = Kanbu.Background,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                bottomBar = { if (tabs.any { it.route == route }) BottomBar(route, goTab) },
            ) { padding ->
                // Without the bottom bar, the screen must keep clear of the system navigation bar itself.
                val showBottomBar = tabs.any { it.route == route }
                // Fixed gap under the hidden status bar; the player stays full-screen.
                val topGap = if (route?.startsWith("player") == true) 0.dp else 24.dp
                Box(Modifier.padding(padding).padding(top = topGap).then(if (showBottomBar) Modifier else Modifier.navigationBarsPadding())) {
                val offline by LocalContext.current.appContainer().catalog.cache.offline.collectAsState()
                Column(Modifier.fillMaxSize()) {
                if (offline && route?.startsWith("player") != true) {
                    Text(
                        "Offline · showing saved data",
                        color = Kanbu.TextDim, fontSize = 12.sp, fontWeight = FontWeight.Medium,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().background(Kanbu.Card).padding(vertical = 3.dp),
                    )
                }
                NavHost(nav, startDestination = "home", modifier = Modifier.fillMaxSize()) {
                    composable("home") { HomeScreen(openAnime, onSettings = { nav.navigate("settings") }, onSearch = { chooser = true }, onSearchList = { nav.navigate("localsearch?search=true") }) }
                    composable("favorites") { FavoritesScreen(openAnime) }
                    composable("discover") {
                        DiscoverScreen(
                            onOpenAnime = openAnime,
                            onSearch = { chooser = true },
                            onOpenList = { kind, arg -> nav.navigate(if (kind == "recent") "recent" else "list/$kind?arg=${android.net.Uri.encode(arg)}") },
                            onSettings = { nav.navigate("settings") },
                        )
                    }
                    composable("calendar") { CalendarScreen(openAnime) }
                    composable("stats") {
                        StatsScreen(
                            onSettings = { nav.navigate("settings") },
                            onOpenFavorites = { goTab("favorites") },
                            onOpenHome = { goTab("home") },
                            onOpenScore = { score -> nav.navigate("scored/$score") },
                        )
                    }
                    composable("scored/{score}", arguments = listOf(navArgument("score") { type = NavType.IntType })) { entry ->
                        ScoredShowsScreen(entry.arguments?.getInt("score") ?: 0, onBack = { nav.popBackStack() }, onOpenAnime = openAnime)
                    }
                    composable("search?q={q}", arguments = listOf(navArgument("q") { defaultValue = "" })) { entry ->
                        SearchScreen(
                            openAnime, onBack = { nav.popBackStack() },
                            onOpenGenre = { g -> nav.navigate("list/genre?arg=${android.net.Uri.encode(g)}") },
                            initialQuery = entry.arguments?.getString("q").orEmpty(),
                        )
                    }
                    composable("advsearch") { AdvancedSearchScreen(onBack = { nav.popBackStack() }, onOpenAnime = openAnime) }
                    composable("seasonal") { SeasonalScreen(onBack = { nav.popBackStack() }, onOpenAnime = openAnime) }
                    composable("recs") { RecommendationsScreen(onBack = { nav.popBackStack() }, onOpenAnime = openAnime, onSettings = { nav.navigate("settings") }) }
                    composable("localsearch?search={search}", arguments = listOf(navArgument("search") { type = NavType.BoolType; defaultValue = false })) { entry ->
                        LocalSearchScreen(
                            onBack = { nav.popBackStack() }, onOpenAnime = openAnime, onSettings = { nav.navigate("settings") },
                            startSearching = entry.arguments?.getBoolean("search") == true,
                            onGlobalSearch = { q -> nav.navigate("search?q=${android.net.Uri.encode(q)}") },
                        )
                    }
                    composable("settings") { ProfileScreen(onBack = { nav.popBackStack() }) }
                    composable("debrid") {
                        DebridScreen(
                            onBack = { nav.popBackStack() },
                            onSettings = { nav.navigate("settings") },
                            onPlay = { url, title -> nav.navigate("player?url=${android.net.Uri.encode(url)}&title=${android.net.Uri.encode(title)}") },
                        )
                    }
                    composable(
                        "player?url={url}&title={title}&anime={anime}&ep={ep}&web={web}",
                        arguments = listOf(
                            navArgument("url") { defaultValue = "" },
                            navArgument("title") { defaultValue = "" },
                            navArgument("anime") { type = NavType.IntType; defaultValue = 0 },
                            navArgument("ep") { type = NavType.IntType; defaultValue = 0 },
                            navArgument("web") { defaultValue = "" },
                        ),
                    ) { entry ->
                        val args = entry.arguments
                        val webId = args?.getString("web").orEmpty()
                        val context = LocalContext.current
                        PlayerScreen(
                            url = args?.getString("url").orEmpty(),
                            title = args?.getString("title").orEmpty(),
                            animeId = args?.getInt("anime") ?: 0,
                            episode = args?.getInt("ep") ?: 0,
                            webStream = webId,
                            onBack = {
                                nav.popBackStack()
                                // A video from a website: go back to its page, ready for the next episode.
                                com.ricky.kanbu.ui.browser.WebStreams.get(webId)?.let { s ->
                                    com.ricky.kanbu.ui.components.openInAppBrowser(context, s.pageUrl, args?.getInt("anime") ?: 0)
                                }
                            },
                        )
                    }
                    composable(
                        "list/{kind}?arg={arg}",
                        arguments = listOf(navArgument("kind") { type = NavType.StringType }, navArgument("arg") { type = NavType.StringType; defaultValue = "" }),
                    ) { entry ->
                        AnimeListScreen(
                            kind = entry.arguments?.getString("kind").orEmpty(),
                            arg = entry.arguments?.getString("arg").orEmpty(),
                            onBack = { nav.popBackStack() },
                            onOpenAnime = openAnime,
                        )
                    }
                    composable("recent") { com.ricky.kanbu.ui.screens.RecentlyAiredScreen(onBack = { nav.popBackStack() }, onOpenAnime = openAnime) }
                    composable("animerecs/{id}", arguments = listOf(navArgument("id") { type = NavType.IntType })) { entry ->
                        com.ricky.kanbu.ui.screens.AnimeRecsScreen(entry.arguments?.getInt("id") ?: 0, onBack = { nav.popBackStack() }, onOpenAnime = openAnime)
                    }
                    composable("anime/{id}", arguments = listOf(navArgument("id") { type = NavType.IntType })) { entry ->
                        DetailScreen(
                            animeId = entry.arguments?.getInt("id") ?: 0,
                            onBack = { nav.popBackStack() },
                            onOpenAnime = openAnime,
                            onSettings = { nav.navigate("settings") },
                            onOpenGenre = { g -> nav.navigate("list/genre?arg=${android.net.Uri.encode(g)}") },
                            onOpenStudio = { st -> nav.navigate("list/studio?arg=${android.net.Uri.encode(st)}") },
                            onOpenRecs = { id -> nav.navigate("animerecs/$id") },
                            onPlay = { url, title, animeId, ep ->
                                nav.navigate("player?url=${android.net.Uri.encode(url)}&title=${android.net.Uri.encode(title)}&anime=$animeId&ep=$ep")
                            },
                        )
                    }
                }
                }
                // Floating Home button on inner pages; the main tabs have the bottom bar, and the player stays clear.
                if (route != null && !showBottomBar && !route.startsWith("player")) {
                    Box(
                        Modifier.align(Alignment.BottomStart).padding(start = 16.dp, bottom = 16.dp)
                            .size(48.dp).clip(CircleShape).background(Kanbu.Primary)
                            .clickable { goTab("home") },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Filled.Home, "Home", tint = Color.White, modifier = Modifier.size(26.dp)) }
                }
                }
            }
        }
    }
}

@Composable
private fun BottomBar(route: String?, onSelect: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Kanbu.Background).navigationBarsPadding().height(60.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEach { tab ->
            val selected = route == tab.route
            val color = if (selected) Kanbu.Accent else Kanbu.NavInactive
            Column(
                Modifier.weight(1f).fillMaxHeight().clickable { onSelect(tab.route) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(if (selected) tab.selectedIcon else tab.icon, contentDescription = null, tint = color, modifier = Modifier.size(26.dp))
                Spacer(Modifier.height(3.dp))
                Text(tab.label, color = color, fontSize = 13.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun KanbuDrawer(onNavigate: (String) -> Unit, onOpenAnime: (Int) -> Unit) {
    val context = LocalContext.current
    val app = remember { context.appContainer() }
    val scope = rememberCoroutineScope()
    val loggedIn by app.auth.loggedIn.collectAsState()
    val library by app.library.observeAll().collectAsState(initial = emptyList())
    val showAdult by app.settings.showAdult.collectAsState()
    var confirmAdult by remember { mutableStateOf(false) }
    var avatar by remember { mutableStateOf(app.auth.avatarUrl) }
    LaunchedEffect(loggedIn) {
        if (!loggedIn) { avatar = null; return@LaunchedEffect }
        runCatching { app.mal.me() }.onSuccess { me ->
            app.auth.username = me.name
            app.auth.avatarUrl = me.picture
            avatar = me.picture
        }
    }

    ModalDrawerSheet(Modifier.width(314.dp), drawerContainerColor = Kanbu.Background, drawerShape = androidx.compose.foundation.shape.RoundedCornerShape(0.dp)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 20.dp, top = 28.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(Color.White), contentAlignment = Alignment.Center) {
                    Image(painterResource(R.drawable.ic_launcher_foreground), "Kanbu", modifier = Modifier.size(72.dp))
                }
                Spacer(Modifier.width(14.dp))
                Text("Kanbu", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 24.sp)
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(52.dp).clip(CircleShape).background(Kanbu.Card), contentAlignment = Alignment.Center) {
                    if (avatar != null) {
                        AsyncImage(avatar, "Profile picture", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    } else {
                        Icon(Icons.Filled.Person, null, tint = Kanbu.TextDim)
                    }
                }
                Spacer(Modifier.width(16.dp))
                Column {
                    Text(if (loggedIn) app.auth.username ?: "Signed in" else "Kanbu", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(if (loggedIn) "MyAnimeList" else "Not signed in", color = Kanbu.TextDim, fontSize = 13.sp)
                }
            }
            if (!loggedIn) {
                DrawerItem(Icons.Filled.Sync, "Sign in to MyAnimeList", "Sync your list, notes and favorites", Kanbu.Accent) { onNavigate("settings") }
            }
            DrawerItem(Icons.Filled.Favorite, "Favorites", "Shows and Characters") { onNavigate("favorites") }
            DrawerItem(Icons.Filled.Bookmarks, "Bookmarks", "Shows you bookmarked") { onNavigate("list/bookmarks") }
            DrawerItem(Icons.Filled.CloudDownload, "Debrid", "Play files from your debrid account") { onNavigate("debrid") }
            DrawerItem(Icons.Filled.Shuffle, "Random Anime", "From your Plan to Watch") {
                val planned = library.filter { it.status == ListStatus.PLANNED.key }
                if (planned.isNotEmpty()) onOpenAnime(planned.random().animeId)
                else scope.launch {
                    runCatching { app.catalog.random() }.onSuccess { onOpenAnime(it.malId) }
                        .onFailure { Toast.makeText(context, "Couldn't pick a random show", Toast.LENGTH_SHORT).show() }
                }
            }
            DrawerItem(Icons.AutoMirrored.Filled.ArrowForward, "Continue Watching", null) {
                val next = library.filter { it.status == ListStatus.WATCHING.key }.maxByOrNull { it.updatedAt }
                if (next != null) onOpenAnime(next.animeId) else Toast.makeText(context, "Nothing in Watching yet", Toast.LENGTH_SHORT).show()
            }
            Spacer(Modifier.height(12.dp))
            DrawerItem(Icons.Filled.ThumbUp, "Recommendations", null) { onNavigate("recs") }
            Spacer(Modifier.height(12.dp))
            DrawerItem(Icons.Filled.Search, "Anime Search", null) { onNavigate("search") }
            DrawerItem(Icons.Filled.FilterAlt, "Filter my Shows", null) { onNavigate("localsearch") }
            DrawerItem(Icons.Filled.Sell, "Advanced Anime Search", null) { onNavigate("advsearch") }
            DrawerItem(Icons.Filled.DateRange, "Seasonal Anime", null) { onNavigate("seasonal") }
            Spacer(Modifier.height(12.dp))
            // The app-wide 18+ switch lives only here; turning it on asks you to confirm your age.
            val toggleAdult: () -> Unit = {
                if (showAdult) {
                    app.settings.setShowAdult(false)
                    Toast.makeText(context, "18+ content hidden", Toast.LENGTH_SHORT).show()
                } else confirmAdult = true
            }
            Row(
                Modifier.fillMaxWidth().clickable(onClick = toggleAdult).padding(start = 18.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Explicit, null, tint = Kanbu.Reddish, modifier = Modifier.size(26.dp))
                Spacer(Modifier.width(28.dp))
                Column(Modifier.weight(1f)) {
                    Text("Enable/Disable 18+", color = Kanbu.Reddish, fontWeight = FontWeight.Medium, fontSize = 14.5.sp)
                    Text(if (showAdult) "18+ anime are shown" else "18+ anime are hidden", color = Color.White, fontWeight = FontWeight.Medium, fontSize = 14.5.sp)
                }
                Switch(
                    checked = showAdult,
                    onCheckedChange = { toggleAdult() },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White, checkedTrackColor = Kanbu.Reddish,
                        uncheckedThumbColor = Kanbu.TextDim, uncheckedTrackColor = Kanbu.Card, uncheckedBorderColor = Kanbu.Reddish,
                    ),
                )
            }
            DrawerItem(Icons.Filled.Settings, "Settings", "Account, sync and notifications") { onNavigate("settings") }
        }
    }
    if (confirmAdult) {
        AlertDialog(
            onDismissRequest = { confirmAdult = false },
            containerColor = Kanbu.Card,
            title = { Text("Show adult content?", color = Color.White) },
            text = { Text("This shows anime rated 18+, including explicit cover images. Only turn it on if you're 18 or older.", color = Kanbu.Text) },
            confirmButton = {
                TextButton(onClick = {
                    confirmAdult = false
                    app.settings.setShowAdult(true)
                    Toast.makeText(context, "18+ content shown", Toast.LENGTH_SHORT).show()
                }) { Text("I'm 18 or older", color = Kanbu.Accent) }
            },
            dismissButton = { TextButton(onClick = { confirmAdult = false }) { Text("Cancel", color = Kanbu.TextDim) } },
        )
    }
}

@Composable
private fun DrawerItem(icon: ImageVector, title: String, subtitle: String?, titleColor: Color = Color.White, iconTint: Color = Color.White, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = iconTint, modifier = Modifier.size(26.dp))
        Spacer(Modifier.width(28.dp))
        Column {
            Text(title, color = titleColor, fontWeight = FontWeight.Medium, fontSize = 14.5.sp)
            if (subtitle != null) Text(subtitle, color = Color.White, fontWeight = FontWeight.Medium, fontSize = 14.5.sp)
        }
    }
}
