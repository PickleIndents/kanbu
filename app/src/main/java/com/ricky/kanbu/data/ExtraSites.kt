package com.ricky.kanbu.data

import android.net.Uri
import com.ricky.kanbu.data.jikan.StreamLink

/** Sites shown on every show in the Watch picker's "More" tab. Each starts as a search link for the show; AnimePahe is resolved to the show page on tap. */
object ExtraSites {
    const val ANIMEPAHE = "AnimePahe"

    private data class Site(val name: String, val searchUrl: String, val color: String? = null)

    private val sites = listOf(
        Site(ANIMEPAHE, "https://animepahe.ch/?s="),
    )

    val names: Set<String> = sites.map { it.name }.toSet()

    fun forTitle(title: String): List<StreamLink> = sites.map {
        StreamLink(name = it.name, url = it.searchUrl + Uri.encode(title), notes = "Opens \"$title\"", color = it.color)
    }
}
