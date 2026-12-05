package com.ricky.kanbu.data

import android.content.Context
import com.ricky.kanbu.data.jikan.Anime
import com.ricky.kanbu.data.jikan.AnimeRef
import com.ricky.kanbu.data.local.LibraryEntry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Which version of a show's title Kanbu shows. AniList, Jikan and MAL all provide the three. */
enum class TitleLanguage(val label: String, val example: String) {
    ROMAJI("Romaji", "Sousou no Frieren"),
    ENGLISH("English", "Frieren: Beyond Journey's End"),
    NATIVE("Japanese", "葬送のフリーレン"),
}

/** The three versions of one title; [romaji] is always there, the others may be missing. */
data class Titles(val romaji: String, val english: String?, val native: String?) {

    /** The title in [language], falling back to romaji when that version doesn't exist. */
    fun pick(language: TitleLanguage): String = when (language) {
        TitleLanguage.ROMAJI -> romaji
        TitleLanguage.ENGLISH -> english?.takeIf { it.isNotBlank() } ?: romaji
        TitleLanguage.NATIVE -> native?.takeIf { it.isNotBlank() } ?: romaji
    }

    /** Every version that exists, with its language, skipping duplicates. */
    fun all(): List<Pair<TitleLanguage, String>> = listOfNotNull(
        TitleLanguage.ROMAJI to romaji,
        english?.takeIf { it.isNotBlank() }?.let { TitleLanguage.ENGLISH to it },
        native?.takeIf { it.isNotBlank() }?.let { TitleLanguage.NATIVE to it },
    ).distinctBy { it.second }

    /** True if [query] appears in any version (for searching your own list). */
    fun matches(query: String): Boolean = all().any { it.second.contains(query, ignoreCase = true) }
}

fun Anime.titles() = Titles(title, titleEnglish, titleNative)
fun AnimeRef.titles() = Titles(title, titleEnglish, titleNative)
fun LibraryEntry.titles() = Titles(title, titleEnglish, titleNative)

/** Small app-wide preferences. */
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

    /** When Kanbu was first opened on this phone ("Kanbu User Since" on the Stats tab). */
    val firstUsedAt: Long = prefs.getLong("first_used_at", 0L).takeIf { it > 0 }
        ?: System.currentTimeMillis().also { prefs.edit().putLong("first_used_at", it).apply() }

    private val json = Json { ignoreUnknownKeys = true }
    private val _bookmarks = MutableStateFlow(
        runCatching { json.decodeFromString<List<Anime>>(prefs.getString("bookmarks", null) ?: "[]") }.getOrDefault(emptyList())
    )
    /** Shows saved with the Bookmark button on an anime page, newest first. */
    val bookmarks: StateFlow<List<Anime>> = _bookmarks.asStateFlow()

    fun toggleBookmark(anime: Anime) {
        val list = _bookmarks.value
        val next = if (list.any { it.malId == anime.malId }) list.filterNot { it.malId == anime.malId }
            else listOf(anime.copy(streaming = emptyList(), related = emptyList())) + list
        prefs.edit().putString("bookmarks", json.encodeToString(next)).apply()
        _bookmarks.value = next
    }

    private val _showAdult = MutableStateFlow(prefs.getBoolean("show_adult", false).also { ContentFilter.showAdult = it })
    /** The 18+ switch in the side menu. Off by default. */
    val showAdult: StateFlow<Boolean> = _showAdult.asStateFlow()

    fun setShowAdult(on: Boolean) {
        prefs.edit().putBoolean("show_adult", on).apply()
        ContentFilter.showAdult = on
        _showAdult.value = on
    }

    /** Streaming service picked with "Remember For All Anime" (its name, e.g. "Crunchyroll"), or null. */
    var preferredService: String?
        get() = prefs.getString("preferred_service", null)
        set(value) = prefs.edit().putString("preferred_service", value).apply()

    /** Title search's "Hide Already Added" checkbox, remembered between searches. */
    var hideAddedInSearch: Boolean
        get() = prefs.getBoolean("hide_added_in_search", true)
        set(value) = prefs.edit().putBoolean("hide_added_in_search", value).apply()

    /** Casting app remembered with "Remember Casting App" (package name), or null to ask each time. */
    var castApp: String?
        get() = prefs.getString("cast_app", null)
        set(value) = prefs.edit().putString("cast_app", value).apply()
}
