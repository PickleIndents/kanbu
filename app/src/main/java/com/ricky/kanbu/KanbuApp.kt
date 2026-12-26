package com.ricky.kanbu

import com.ricky.kanbu.data.AppSettings
import android.app.Application
import android.content.Context
import androidx.room.Room
import com.ricky.kanbu.data.Catalog
import com.ricky.kanbu.data.KanonRepository
import com.ricky.kanbu.data.LibraryRepository
import com.ricky.kanbu.data.alerts.EpisodeAlerts
import com.ricky.kanbu.data.anilist.AniListApi
import com.ricky.kanbu.data.jikan.JikanApi
import com.ricky.kanbu.data.local.KanbuDatabase
import com.ricky.kanbu.data.local.MIGRATION_1_2
import com.ricky.kanbu.data.local.MIGRATION_2_3
import com.ricky.kanbu.data.mal.MalApi
import com.ricky.kanbu.data.mal.MalAuth
import com.ricky.kanbu.data.mal.MalCatalog
import com.ricky.kanbu.data.sync.BackgroundSync
import com.ricky.kanbu.data.sync.SyncApi
import com.ricky.kanbu.data.sync.SyncRepository
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class KanbuApp : Application(), coil.ImageLoaderFactory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // Pick up notes and favourites changed on other devices.
        container.sync.requestSync(immediate = true)
        EpisodeAlerts.createChannel(this)
        // Periodic work: new-episode alerts, plus MAL sync when signed in.
        BackgroundSync.schedulePeriodic(this)
        // Keep saved API answers under 50 MB and drop month-old ones.
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch { container.catalog.cache.trim() }
    }

    /** One image loader for the whole app: a 250 MB disk cache, and covers kept even when servers say not to (they never change). */
    override fun newImageLoader(): coil.ImageLoader = coil.ImageLoader.Builder(this)
        .memoryCache { coil.memory.MemoryCache.Builder(this).maxSizePercent(0.25).build() }
        .diskCache { coil.disk.DiskCache.Builder().directory(cacheDir.resolve("image_cache")).maxSizeBytes(250L * 1024 * 1024).build() }
        .respectCacheHeaders(false)
        .crossfade(true)
        .build()
}

/** Hand-rolled dependency container: one instance of each service for the whole app. */
class AppContainer(context: Context) {
    private val http = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        explicitNulls = false
        isLenient = true
    }

    private val db = Room.databaseBuilder(context, KanbuDatabase::class.java, "kanbu.db")
        .addMigrations(MIGRATION_1_2, MIGRATION_2_3, com.ricky.kanbu.data.local.MIGRATION_3_4, com.ricky.kanbu.data.local.MIGRATION_4_5)
        .build()

    val settings = AppSettings(context)
    val auth = MalAuth(context, http, json)
    /** Top YouTube result for a search: theme song videos and the Songs tab player. */
    val youtube = com.ricky.kanbu.data.search.YouTubeSearch(http)
    val catalog = Catalog(AniListApi(http, json), JikanApi(http, json), MalCatalog(http, json, auth.clientId), com.ricky.kanbu.data.ApiCache(context.cacheDir, json), youtube, com.ricky.kanbu.data.AniZip(http, json))
    val mal = MalApi(http, json, auth)
    private val appContext = context.applicationContext
    private val catchUp: () -> Unit = { if (auth.loggedIn.value) BackgroundSync.scheduleCatchUp(appContext) }

    val aniListAuth = com.ricky.kanbu.data.anilist.AniListAuth(context)
    val sync = SyncRepository(context, SyncApi(http, json, BuildConfig.SYNC_BASE_URL), auth, db.noteDao(), db.favoriteDao(), db.showMarkDao())
    /** Move To Top, Not Interested and Dropped records, synced through kanbu-sync. */
    val marks = com.ricky.kanbu.data.MarksRepository(context, db.showMarkDao(), sync)
    val library = LibraryRepository(
        db.libraryDao(), mal, auth, onUnsentChange = catchUp,
        onChanged = { if (aniListAuth.loggedIn.value) com.ricky.kanbu.data.anilist.AniListSync.schedule(appContext) },
        marks = marks,
    )
    val kanon = KanonRepository(db.noteDao(), db.favoriteDao(), sync, onChange = catchUp)
    val alerts = EpisodeAlerts(context, http, json)
    val debrid = com.ricky.kanbu.data.debrid.DebridManager(context, http, json)
    val episodes = com.ricky.kanbu.data.search.EpisodeSearch(context, http, json, debrid, auth)
    /** Episode downloads from debrid services (Kanbu's own segmented download engine). */
    val downloads = com.ricky.kanbu.data.download.Downloads(context.applicationContext, http, json, debrid, db.downloadDao())
    val aniSkip = com.ricky.kanbu.data.search.AniSkip(http, json)
    val animePahe = com.ricky.kanbu.data.search.AnimePahe(context, http, json)
    val aniStream = com.ricky.kanbu.data.search.AniStream(context, catalog.anilist)
    val animeSuge = com.ricky.kanbu.data.search.AnimeSuge(context, http, json)
    val aniXo = com.ricky.kanbu.data.search.AniXo(aniStream)
    val justAnime = com.ricky.kanbu.data.search.JustAnime(aniStream)
    val kuroko = com.ricky.kanbu.data.search.Kuroko(aniStream)
    val animeX = com.ricky.kanbu.data.search.AnimeX(aniStream)
    val aniPm = com.ricky.kanbu.data.search.AniPm(aniStream)
    val yomi = com.ricky.kanbu.data.search.Yomi(aniStream)
    val nextEpisode = com.ricky.kanbu.data.search.NextEpisode(episodes, debrid, catalog, animePahe, aniStream, animeSuge, aniXo, justAnime, kuroko, animeX, aniPm, yomi)
    val pendingEdits = com.ricky.kanbu.data.PendingEdits()
    val openSubtitles = com.ricky.kanbu.data.subs.OpenSubtitles(context, http, json)
    val updater = com.ricky.kanbu.data.update.AppUpdater(context, http, json)
    val blog = com.ricky.kanbu.data.blog.Blog(context, http, json)
    val aniListSync = com.ricky.kanbu.data.anilist.AniListSync(context, catalog.anilist, aniListAuth, library, json)
}

fun Context.appContainer(): AppContainer = (applicationContext as KanbuApp).container
