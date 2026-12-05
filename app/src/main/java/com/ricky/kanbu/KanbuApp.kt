package com.ricky.kanbu

import android.app.Application
import android.content.Context
import androidx.room.Room
import com.ricky.kanbu.data.Catalog
import com.ricky.kanbu.data.KanonRepository
import com.ricky.kanbu.data.LibraryRepository
import com.ricky.kanbu.data.anilist.AniListApi
import com.ricky.kanbu.data.jikan.JikanApi
import com.ricky.kanbu.data.local.KanbuDatabase
import com.ricky.kanbu.data.local.MIGRATION_1_2
import com.ricky.kanbu.data.mal.MalApi
import com.ricky.kanbu.data.mal.MalAuth
import com.ricky.kanbu.data.mal.MalCatalog
import com.ricky.kanbu.data.sync.SyncApi
import com.ricky.kanbu.data.sync.SyncRepository
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class KanbuApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // Pick up notes and favourites changed on other devices.
        container.sync.requestSync(immediate = true)
    }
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
        .addMigrations(MIGRATION_1_2)
        .build()

    val auth = MalAuth(context, http, json)
    val catalog = Catalog(AniListApi(http, json), JikanApi(http, json), MalCatalog(http, json, auth.clientId))
    val mal = MalApi(http, json, auth)
    val library = LibraryRepository(db.libraryDao(), mal, auth)
    val sync = SyncRepository(context, SyncApi(http, json, BuildConfig.SYNC_BASE_URL), auth, db.noteDao(), db.favoriteDao())
    val kanon = KanonRepository(db.noteDao(), db.favoriteDao(), sync)
}

fun Context.appContainer(): AppContainer = (applicationContext as KanbuApp).container
