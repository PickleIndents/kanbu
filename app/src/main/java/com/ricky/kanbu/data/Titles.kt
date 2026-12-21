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

/** Whether the player gets the next episode ready before this one ends. */
enum class PrefetchNext(val label: String) { ON("On"), WIFI("Wi-Fi only"), OFF("Off") }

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

    private val _seenLevel = MutableStateFlow(prefs.getInt("seen_level", -1))
    /** The level last seen on the Stats tab (-1 before the first time); higher levels since then show as a badge. */
    val seenLevel: StateFlow<Int> = _seenLevel.asStateFlow()

    fun setSeenLevel(level: Int) {
        if (level == _seenLevel.value) return
        prefs.edit().putInt("seen_level", level).apply()
        _seenLevel.value = level
    }

    private val _prefetchNext = MutableStateFlow(
        runCatching { PrefetchNext.valueOf(prefs.getString("prefetch_next", null) ?: "") }.getOrDefault(PrefetchNext.ON)
    )
    val prefetchNext: StateFlow<PrefetchNext> = _prefetchNext.asStateFlow()

    fun setPrefetchNext(choice: PrefetchNext) {
        prefs.edit().putString("prefetch_next", choice.name).apply()
        _prefetchNext.value = choice
    }

    /** Advanced Search hides shows marked Not Interested (MarksRepository) unless this is off. */
    var hideNotInterested: Boolean
        get() = prefs.getBoolean("hide_not_interested", true)
        set(value) = prefs.edit().putBoolean("hide_not_interested", value).apply()

    /** Per-show streaming choice (MAL ID to a site or debrid service name); beats [preferredService] for that show. */
    fun serviceFor(malId: Int): String? = prefs.getString("service_$malId", null)
    fun setServiceFor(malId: Int, name: String?) = prefs.edit().putString("service_$malId", name).apply()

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

    /** A ThemeColor name, or "CUSTOM" with [customThemeColor]. */
    private val _themeColor = MutableStateFlow(prefs.getString("theme_color", null) ?: com.ricky.kanbu.ui.theme.ThemeColor.OCEAN.name)
    val themeColor: StateFlow<String> = _themeColor.asStateFlow()
    val customThemeColor: Long get() = prefs.getLong("theme_custom", 0xFFEC407A)

    init { applyThemeColor(_themeColor.value) }

    fun setThemeColor(name: String, custom: Long? = null) {
        prefs.edit().putString("theme_color", name).apply { if (custom != null) putLong("theme_custom", custom) }.apply()
        _themeColor.value = name
        applyThemeColor(name)
    }

    private fun applyThemeColor(name: String) {
        val preset = com.ricky.kanbu.ui.theme.ThemeColor.entries.firstOrNull { it.name == name }
        if (preset != null) { Kanbu.accentArgb = preset.accent; Kanbu.primaryArgb = preset.primary; return }
        // Custom: the picked colour for accents, a darker shade of it for buttons so white text stays readable.
        val c = customThemeColor
        Kanbu.accentArgb = c
        val hsv = FloatArray(3).also { android.graphics.Color.colorToHSV(c.toInt(), it) }
        hsv[2] = (hsv[2] * 0.8f).coerceAtMost(0.75f)
        Kanbu.primaryArgb = android.graphics.Color.HSVToColor(hsv).toLong() and 0xFFFFFFFFL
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
