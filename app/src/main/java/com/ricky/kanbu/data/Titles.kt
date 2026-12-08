package com.ricky.kanbu.data

import android.content.Context
import com.ricky.kanbu.data.jikan.Anime
import com.ricky.kanbu.data.jikan.AnimeRef
import com.ricky.kanbu.data.local.LibraryEntry
import com.ricky.kanbu.ui.theme.Kanbu
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

enum class TitleLanguage(val label: String, val example: String) {
    ROMAJI("Romaji", "Sousou no Frieren"),
    ENGLISH("English", "Frieren: Beyond Journey's End"),
    NATIVE("Japanese", "葬送のフリーレン"),
}

/** [romaji] is always there; the others may be missing. */
data class Titles(val romaji: String, val english: String?, val native: String?) {

    /** Falls back to romaji when that version doesn't exist. */
    fun pick(language: TitleLanguage): String = when (language) {
        TitleLanguage.ROMAJI -> romaji
        TitleLanguage.ENGLISH -> english?.takeIf { it.isNotBlank() } ?: romaji
        TitleLanguage.NATIVE -> native?.takeIf { it.isNotBlank() } ?: romaji
    }

    fun all(): List<Pair<TitleLanguage, String>> = listOfNotNull(
        TitleLanguage.ROMAJI to romaji,
        english?.takeIf { it.isNotBlank() }?.let { TitleLanguage.ENGLISH to it },
        native?.takeIf { it.isNotBlank() }?.let { TitleLanguage.NATIVE to it },
    ).distinctBy { it.second }

    fun matches(query: String): Boolean = all().any { it.second.contains(query, ignoreCase = true) }
}

fun Anime.titles() = Titles(title, titleEnglish, titleNative)
fun AnimeRef.titles() = Titles(title, titleEnglish, titleNative)
fun LibraryEntry.titles() = Titles(title, titleEnglish, titleNative)

class AppSettings(context: Context) {
    private val prefs = context.getSharedPreferences("kanbu_settings", Context.MODE_PRIVATE)

    private val _titleLanguage = MutableStateFlow(
        runCatching { TitleLanguage.valueOf(prefs.getString("title_language", null) ?: "") }.getOrDefault(TitleLanguage.ROMAJI)
    )
    val titleLanguage: StateFlow<TitleLanguage> = _titleLanguage.asStateFlow()

    fun setTitleLanguage(language: TitleLanguage) {
        prefs.edit().putString("title_language", language.name).apply()
        _titleLanguage.value = language
    }

    val firstUsedAt: Long = prefs.getLong("first_used_at", 0L).takeIf { it > 0 }
        ?: System.currentTimeMillis().also { prefs.edit().putLong("first_used_at", it).apply() }

    private val json = Json { ignoreUnknownKeys = true }
    private val _bookmarks = MutableStateFlow(
        runCatching { json.decodeFromString<List<Anime>>(prefs.getString("bookmarks", null) ?: "[]") }.getOrDefault(emptyList())
    )
    /** Newest first. */
    val bookmarks: StateFlow<List<Anime>> = _bookmarks.asStateFlow()

    fun toggleBookmark(anime: Anime) {
        val list = _bookmarks.value
        val next = if (list.any { it.malId == anime.malId }) list.filterNot { it.malId == anime.malId }
            else listOf(anime.copy(streaming = emptyList(), related = emptyList())) + list
        prefs.edit().putString("bookmarks", json.encodeToString(next)).apply()
        _bookmarks.value = next
    }

    /** The Home list's sort order, a HomeSort name. */
    var homeSort: String?
        get() = prefs.getString("home_sort", null)
        set(value) { prefs.edit().putString("home_sort", value).apply() }

    private val _listView = MutableStateFlow(prefs.getBoolean("list_view", false))
    /** Collection pages show anime as a list instead of a cover grid. */
    val listView: StateFlow<Boolean> = _listView.asStateFlow()

    fun setListView(on: Boolean) {
        prefs.edit().putBoolean("list_view", on).apply()
        _listView.value = on
    }

    private val _showAdult = MutableStateFlow(prefs.getBoolean("show_adult", false).also { ContentFilter.showAdult = it })
    val showAdult: StateFlow<Boolean> = _showAdult.asStateFlow()

    fun setShowAdult(on: Boolean) {
        prefs.edit().putBoolean("show_adult", on).apply()
        ContentFilter.showAdult = on
        _showAdult.value = on
    }

    private val _oledTheme = MutableStateFlow(prefs.getBoolean("oled_theme", false).also { Kanbu.oled = it })
    val oledTheme: StateFlow<Boolean> = _oledTheme.asStateFlow()

    fun setOledTheme(on: Boolean) {
        prefs.edit().putBoolean("oled_theme", on).apply()
        Kanbu.oled = on
        _oledTheme.value = on
    }

    var preferredService: String?
        get() = prefs.getString("preferred_service", null)
        set(value) = prefs.edit().putString("preferred_service", value).apply()

    var hideAddedInSearch: Boolean
        get() = prefs.getBoolean("hide_added_in_search", true)
        set(value) = prefs.edit().putBoolean("hide_added_in_search", value).apply()

    /** Package name, or null to ask each time. */
    var castApp: String?
        get() = prefs.getString("cast_app", null)
        set(value) = prefs.edit().putString("cast_app", value).apply()
}
