package com.ricky.kanbu

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.ricky.kanbu.ui.screens.DetailScreen
import com.ricky.kanbu.ui.screens.ExploreScreen
import com.ricky.kanbu.ui.screens.FavoritesScreen
import com.ricky.kanbu.ui.screens.HomeScreen
import com.ricky.kanbu.ui.screens.ProfileScreen
import com.ricky.kanbu.ui.screens.SearchScreen
import com.ricky.kanbu.ui.theme.Kanbu
import com.ricky.kanbu.ui.theme.KanbuTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        setContent { KanbuTheme { KanbuRoot() } }
        handleOAuthRedirect(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleOAuthRedirect(intent)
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
                    // Fresh notes/favourites session for this MAL account (also pulls notes from other devices).
                    val notes = app.sync.onMalSignIn()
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

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("home", "Home", Icons.Filled.Home),
    Tab("explore", "Explore", Icons.Outlined.Explore),
    Tab("search", "Search", Icons.Filled.Search),
    Tab("favorites", "Favourites", Icons.Filled.Favorite),
    Tab("profile", "Profile", Icons.Filled.Person),
)

@Composable
private fun KanbuRoot() {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val openAnime: (Int) -> Unit = { id -> nav.navigate("anime/$id") }

    Scaffold(
        containerColor = Kanbu.Background,
        bottomBar = {
            if (tabs.any { it.route == route }) BottomBar(nav, route)
        },
    ) { padding ->
        NavHost(nav, startDestination = "home", modifier = Modifier.padding(padding)) {
            composable("home") { HomeScreen(openAnime) }
            composable("explore") { ExploreScreen(openAnime) }
            composable("search") { SearchScreen(openAnime) }
            composable("favorites") { FavoritesScreen(openAnime) }
            composable("profile") { ProfileScreen() }
            composable("anime/{id}", arguments = listOf(navArgument("id") { type = NavType.IntType })) { entry ->
                DetailScreen(
                    animeId = entry.arguments?.getInt("id") ?: 0,
                    onBack = { nav.popBackStack() },
                    onOpenAnime = openAnime,
                )
            }
        }
    }
}

@Composable
private fun BottomBar(nav: NavHostController, route: String?) {
    NavigationBar(containerColor = Kanbu.Background, tonalElevation = 0.dp) {
        tabs.forEach { tab ->
            NavigationBarItem(
                selected = route == tab.route,
                onClick = {
                    nav.navigate(tab.route) {
                        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                icon = { Icon(tab.icon, contentDescription = null) },
                label = { Text(tab.label) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = Color.White,
                    selectedTextColor = Color.White,
                    indicatorColor = Kanbu.Accent.copy(alpha = 0.25f),
                    unselectedIconColor = Kanbu.TabInactive,
                    unselectedTextColor = Kanbu.TabInactive,
                ),
            )
        }
    }
}
