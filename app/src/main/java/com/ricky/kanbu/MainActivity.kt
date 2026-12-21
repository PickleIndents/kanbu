package com.ricky.kanbu

import androidx.compose.foundation.layout.defaultMinSize
import com.ricky.kanbu.data.titles
import kotlinx.coroutines.flow.first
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
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.text.style.TextOverflow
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
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.Sell
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Download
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
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Timeline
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
import com.ricky.kanbu.ui.components.BootAnimation
import com.ricky.kanbu.ui.components.KanbuMark
import com.ricky.kanbu.ui.components.KanbuPurple
import androidx.compose.foundation.border
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.runtime.saveable.rememberSaveable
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
        // The launch screen is plain night blue; the intro below shows the logo.
        installSplashScreen()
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
        // The intro plays when the app is opened from the launcher, not on rotation or from a notification.
        val playIntro = savedInstanceState == null && intent?.action == Intent.ACTION_MAIN
        setContent {
            KanbuTheme {
                var intro by rememberSaveable { mutableStateOf(playIntro) }
                Box(Modifier.fillMaxSize()) {
                    KanbuRoot(pendingAnime.value, { pendingAnime.value = null }, pendingWebStream.value, introDone = !intro) { pendingWebStream.value = null }
                    AnimatedVisibility(intro, enter = EnterTransition.None, exit = fadeOut(tween(250))) {
                        BootAnimation(onDone = { intro = false })
                    }
                }
            }
        }
        handleOAuthRedirect(intent)
        handleAniListRedirect(intent)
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

    override fun onResume() {
        super.onResume()
        // Back from a site's page without its video: there's no next episode to stay in landscape for.
        if (pendingWebStream.value == null) com.ricky.kanbu.ui.screens.PlayerWindow.nextCancelled(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleOAuthRedirect(intent)
        handleAniListRedirect(intent)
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
    /** kanbu://anilist#access_token=...: AniList approved; save the sign-in and start the first sync. */
    private fun handleAniListRedirect(intent: Intent?) {
        val uri = intent?.data ?: return
        if (uri.scheme != "kanbu" || uri.host != "anilist") return
        setIntent(Intent(this, MainActivity::class.java))
        val app = appContainer()
        lifecycleScope.launch {
            val connected = app.aniListAuth.handleRedirect(uri).mapCatching { token ->
                app.catalog.anilist.viewer(token).also { app.aniListAuth.saveUser(it) }
            }
            connected.onSuccess { viewer ->
                Toast.makeText(this@MainActivity, "Connected to AniList as ${viewer.name}. Copying your list…", Toast.LENGTH_LONG).show()
                com.ricky.kanbu.data.anilist.AniListSync.schedule(this@MainActivity, delaySeconds = 0)
            }.onFailure {
                app.aniListAuth.logout()
                Toast.makeText(this@MainActivity, it.message ?: "Couldn't connect AniList", Toast.LENGTH_LONG).show()
            }
        }
    }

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
    introDone: Boolean,
    onWebStreamHandled: () -> Unit,
) {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val titleLanguage by LocalContext.current.appContainer().settings.titleLanguage.collectAsState()
    val scope = rememberCoroutineScope()
    val openAnime: (Int) -> Unit = { id -> nav.navigate("anime/$id") }
    val openCharacter: (Int, String, Int) -> Unit = { id, name, animeId ->
        nav.navigate("character/$id?name=${android.net.Uri.encode(name)}&anime=$animeId")
    }
    com.ricky.kanbu.ui.components.UpdateNotice(introDone, watching = pendingWebStream != null || route?.startsWith("player") == true)
    val rootApp = LocalContext.current.appContainer()
    val blogUnread by rootApp.blog.unread.collectAsState()
    val pendingUpdate by rootApp.updater.pending.collectAsState()
    // Checks for new blog posts once per start, for the menu dots.
    LaunchedEffect(Unit) { runCatching { rootApp.blog.posts() } }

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
            // Titled like debrid episodes ("Show · Episode 5"), not with the site's page title.
            val app = rootActivity?.appContainer()
            val show = if (app != null && p.animeId > 0) {
                app.library.observe(p.animeId).first()?.titles()?.pick(titleLanguage)
                    ?: runCatching { app.catalog.anime(p.animeId).titles().pick(titleLanguage) }.getOrNull()
            } else null
            val title = if (show != null && p.episode > 0) "$show · Episode ${p.episode}" else show ?: s.title
            nav.navigate(
                "player?url=${android.net.Uri.encode(s.url)}&title=${android.net.Uri.encode(title)}" +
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
        // Opens with the menu button (or Back on Home); swiping only closes it. Sideways swipes belong to tabs, and a
        // swipe-to-open that a scrolling row interrupted could leave the menu stuck half-open behind its dark backdrop.
        gesturesEnabled = drawer.isOpen,
        drawerContent = {
            KanbuDrawer(
                onNavigate = { r -> scope.launch { drawer.close() }; if (r in tabs.map { it.route }) goTab(r) else nav.navigate(r) },
                onOpenAnime = { id -> scope.launch { drawer.close() }; openAnime(id) },
            )
        },
    ) {
        CompositionLocalProvider(
            LocalOpenDrawer provides { scope.launch { drawer.open() } },
            com.ricky.kanbu.ui.components.LocalMenuPing provides (blogUnread || pendingUpdate != null),
            LocalTitleLanguage provides titleLanguage,
        ) {
            Scaffold(
                containerColor = Kanbu.Background,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                bottomBar = {
                    // A numbered ping on Stats: sign in (while signed out) and level-ups not seen yet.
                    val statsBadge = com.ricky.kanbu.ui.components.rememberStatsBadge()
                    if (tabs.any { it.route == route }) BottomBar(route, goTab, mapOf("stats" to statsBadge))
                },
            ) { padding ->
                // Without the bottom bar, the screen must keep clear of the system navigation bar itself.
                val showBottomBar = tabs.any { it.route == route }
                // Fixed gap under the hidden status bar; the player stays full-screen.
                val inPlayer = route?.startsWith("player") == true
                val topGap = if (inPlayer) 0.dp else 24.dp
                Box(Modifier.padding(padding).padding(top = topGap).then(if (showBottomBar || inPlayer) Modifier else Modifier.navigationBarsPadding())) {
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
                    composable("home") { HomeScreen(openAnime, onSettings = { nav.navigate("settings") }, onSearch = { nav.navigate("search") }, onSearchList = { nav.navigate("localsearch?search=true") }) }
                    composable("favorites") { FavoritesScreen(openAnime, openCharacter, onLogin = { nav.navigate("settings") }) }
                    composable("discover") {
                        DiscoverScreen(
                            onOpenAnime = openAnime,
                            onSearch = { nav.navigate("search") },
                            onOpenList = { kind, arg -> nav.navigate(if (kind == "recent") "recent" else "list/$kind?arg=${android.net.Uri.encode(arg)}") },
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
                        // One episode replaces another at once: no fade that shows the page behind.
                        enterTransition = { EnterTransition.None },
                        exitTransition = { androidx.compose.animation.ExitTransition.None },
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
                            // Next Episode replaces this player with the next one, so Back still goes where it did.
                            onNext = { nextUrl, nextTitle, nextEp, nextWeb ->
                                nav.navigate(
                                    "player?url=${android.net.Uri.encode(nextUrl)}&title=${android.net.Uri.encode(nextTitle)}" +
                                        "&anime=${args?.getInt("anime") ?: 0}&ep=$nextEp&web=$nextWeb",
                                ) { popUpTo(entry.destination.id) { inclusive = true } }
                            },
                            onLeave = { nav.popBackStack() },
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
                    composable(
                        "character/{id}?name={name}&anime={anime}",
                        arguments = listOf(
                            navArgument("id") { type = NavType.IntType },
                            navArgument("name") { type = NavType.StringType; defaultValue = "" },
                            navArgument("anime") { type = NavType.IntType; defaultValue = 0 },
                        ),
                    ) { entry ->
                        com.ricky.kanbu.ui.screens.CharacterScreen(
                            characterId = entry.arguments?.getInt("id") ?: 0,
                            name = entry.arguments?.getString("name").orEmpty(),
                            animeId = entry.arguments?.getInt("anime") ?: 0,
                            onBack = { nav.popBackStack() },
                            onOpenAnime = openAnime,
                            onLogin = { nav.navigate("settings") },
                        )
                    }
                    composable("activity") { com.ricky.kanbu.ui.screens.ActivityScreen(onBack = { nav.popBackStack() }, onOpenAnime = openAnime, onSettings = { nav.navigate("settings") }) }
                    composable("downloads") {
                        com.ricky.kanbu.ui.screens.DownloadsScreen(
                            onBack = { nav.popBackStack() },
                            onPlay = { path, title, animeId, ep ->
                                val uri = android.net.Uri.fromFile(java.io.File(path)).toString()
                                nav.navigate("player?url=${android.net.Uri.encode(uri)}&title=${android.net.Uri.encode(title)}&anime=$animeId&ep=$ep")
                            },
                        )
                    }
                    composable("about") { com.ricky.kanbu.ui.screens.AboutScreen(onBack = { nav.popBackStack() }) }
                    composable("blog") { com.ricky.kanbu.ui.screens.BlogScreen(onBack = { nav.popBackStack() }) }
                    composable("anime/{id}", arguments = listOf(navArgument("id") { type = NavType.IntType })) { entry ->
                        DetailScreen(
                            animeId = entry.arguments?.getInt("id") ?: 0,
                            onBack = { nav.popBackStack() },
                            onOpenAnime = openAnime,
                            onSettings = { nav.navigate("settings") },
                            onOpenGenre = { g -> nav.navigate("list/genre?arg=${android.net.Uri.encode(g)}") },
                            onOpenStudio = { st -> nav.navigate("list/studio?arg=${android.net.Uri.encode(st)}") },
                            onOpenRecs = { id -> nav.navigate("animerecs/$id") },
                            onOpenCharacter = openCharacter,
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
                            // Pop straight back to Home. goTab would save this page as Home's state and restore it.
                            .clickable { nav.popBackStack("home", inclusive = false) },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Filled.Home, "Home", tint = Color.White, modifier = Modifier.size(26.dp)) }
                }
                }
            }
        }
    }
}

@Composable
private fun BottomBar(route: String?, onSelect: (String) -> Unit, badges: Map<String, Int> = emptyMap()) {
    val haptics = com.ricky.kanbu.ui.components.rememberHaptics()
    Row(
        Modifier.fillMaxWidth().background(Kanbu.Background).navigationBarsPadding().height(60.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEach { tab ->
            val selected = route == tab.route
            val color = if (selected) Kanbu.Accent else Kanbu.NavInactive
            Column(
                Modifier.weight(1f).fillMaxHeight().clickable { haptics.tick(); onSelect(tab.route) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                val badge = badges[tab.route]?.takeIf { it > 0 }
                Box {
                    Icon(if (selected) tab.selectedIcon else tab.icon, contentDescription = null, tint = color, modifier = Modifier.size(26.dp))
                    if (badge != null) {
                        Text(
                            if (badge > 9) "9+" else badge.toString(),
                            color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, lineHeight = 12.sp,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier.align(Alignment.TopEnd).offset(x = 9.dp, y = (-5).dp)
                                .defaultMinSize(minWidth = 17.dp, minHeight = 17.dp)
                                .clip(androidx.compose.foundation.shape.CircleShape).background(Kanbu.Reddish)
                                .border(1.5.dp, Kanbu.Background, androidx.compose.foundation.shape.CircleShape)
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                                .semantics { contentDescription = "$badge new" },
                        )
                    }
                }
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
    val blogUnread by app.blog.unread.collectAsState()
    val pendingUpdate by app.updater.pending.collectAsState()
    var showUpdate by remember { mutableStateOf(false) }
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

    if (showUpdate) pendingUpdate?.let { com.ricky.kanbu.ui.components.UpdateDialog(it, onClose = { showUpdate = false }) }

    ModalDrawerSheet(Modifier.width(314.dp), drawerContainerColor = Kanbu.Background, drawerShape = androidx.compose.foundation.shape.RoundedCornerShape(0.dp)) {
        // Everything scrolls except Settings, which stays pinned to the bottom.
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 8.dp)) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 20.dp, top = 28.dp, bottom = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                KanbuMark(40.dp)
                Spacer(Modifier.weight(1f))
                if (loggedIn) {
                    Box(
                        Modifier.size(40.dp).clip(CircleShape).background(Kanbu.Card)
                            .border(2.dp, KanbuPurple, CircleShape).clickable { onNavigate("settings") },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (avatar != null) {
                            AsyncImage(avatar, "Your MyAnimeList profile", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        } else {
                            Icon(Icons.Filled.Person, "Your MyAnimeList profile", tint = Kanbu.TextDim)
                        }
                    }
                }
            }
            if (!loggedIn) {
                DrawerItem(Icons.Filled.Sync, "Sign in to MyAnimeList", "Sync your list, notes and favorites", Kanbu.Accent) { onNavigate("settings") }
            }
            pendingUpdate?.let { update ->
                DrawerItem(Icons.Filled.SystemUpdate, "Update available", "Kanbu ${update.versionName}", Kanbu.Accent, Kanbu.Accent, dot = true, dotLabel = "New update") { showUpdate = true }
            }
            DrawerItem(Icons.Filled.Favorite, "Favorites", "Shows and Characters") { onNavigate("favorites") }
            DrawerItem(Icons.Filled.Bookmarks, "Bookmarks", "Shows you bookmarked") { onNavigate("list/bookmarks") }
            DrawerItem(Icons.Filled.CloudDownload, "Debrid Play", null) { onNavigate("debrid") }
            DrawerItem(Icons.Filled.Download, "Download Manager", "Episodes saved on this phone") { onNavigate("downloads") }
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
            DrawerItem(Icons.Filled.ThumbUp, "Recommendations", null) { onNavigate("recs") }
            DrawerItem(Icons.Filled.Search, "Anime Search", null) { onNavigate("search") }
            DrawerItem(Icons.Filled.FilterAlt, "Filter my Shows", null) { onNavigate("localsearch") }
            DrawerItem(Icons.Filled.Sell, "Advanced Anime Search", null) { onNavigate("advsearch") }
            DrawerItem(Icons.Filled.DateRange, "Seasonal Anime", null) { onNavigate("seasonal") }
            // The app-wide 18+ switch lives only here; turning it on asks you to confirm your age.
            val toggleAdult: () -> Unit = {
                if (showAdult) {
                    app.settings.setShowAdult(false)
                    Toast.makeText(context, "18+ content hidden", Toast.LENGTH_SHORT).show()
                } else confirmAdult = true
            }
            Row(
                Modifier.fillMaxWidth().height(DRAWER_ROW_HEIGHT).clickable(onClick = toggleAdult).padding(start = 18.dp, end = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // The whole row is one striking red, with an "18+" badge in place of a generic icon.
                val adultRed = Color(0xFFFF1A1A)
                Box(Modifier.size(30.dp).clip(CircleShape).background(adultRed), contentAlignment = Alignment.Center) {
                    Text("18+", color = Color.White, fontWeight = FontWeight.Black, fontSize = 11.sp, letterSpacing = (-0.3).sp, maxLines = 1)
                }
                Spacer(Modifier.width(24.dp))
                Column(Modifier.weight(1f)) {
                    Text("Enable/Disable 18+", color = adultRed, fontWeight = FontWeight.Medium, fontSize = 14.5.sp)
                    Text(if (showAdult) "18+ anime are shown" else "18+ anime are hidden", color = adultRed, fontWeight = FontWeight.Medium, fontSize = 14.5.sp)
                }
                com.ricky.kanbu.ui.components.KanbuToggle(showAdult, onCheckedChange = null, color = adultRed)
            }
            DrawerItem(Icons.Filled.Timeline, "Activity", null) { onNavigate("activity") }
            DrawerItem(Icons.Filled.Newspaper, "Blog", null, dot = blogUnread) { onNavigate("blog") }
            DrawerItem(Icons.Filled.Info, "About", null) { onNavigate("about") }
        }
        // Shadow falling onto the list above, so Settings reads as a separate, pinned bar.
        Box(
            Modifier.fillMaxWidth().height(10.dp)
                .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.45f)))),
        )
        Column(Modifier.fillMaxWidth().background(Kanbu.Card).navigationBarsPadding().padding(vertical = 6.dp)) {
            DrawerItem(Icons.Filled.Settings, "Settings", null) { onNavigate("settings") }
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

/** Every side menu row is this tall, with or without a subtitle, so they sit evenly spaced. */
private val DRAWER_ROW_HEIGHT = 49.dp

@Composable
private fun DrawerItem(icon: ImageVector, title: String, subtitle: String?, titleColor: Color = Color.White, iconTint: Color = Color.White, dot: Boolean = false, dotLabel: String = "New post", onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(DRAWER_ROW_HEIGHT).clickable(onClick = onClick).padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = iconTint, modifier = Modifier.size(26.dp))
        Spacer(Modifier.width(28.dp))
        Column {
            Text(title, color = titleColor, fontWeight = FontWeight.Medium, fontSize = 14.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, color = Color.White, fontWeight = FontWeight.Medium, fontSize = 14.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (dot) {
            Spacer(Modifier.width(10.dp))
            Box(Modifier.size(8.dp).clip(CircleShape).background(Kanbu.Accent).semantics { contentDescription = dotLabel })
        }
    }
}
