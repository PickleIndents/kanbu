package com.ricky.kanbu.data

import android.net.Uri
import com.ricky.kanbu.data.jikan.StreamLink

/** Sites shown on every show in the Watch picker's "More" tab. Each one opens a search for the show's title. */
object ExtraSites {
    private data class Site(val name: String, val searchUrl: String, val color: String? = null)

    private val sites = listOf(
        Site("AnimePahe", "https://animepahe.ch/?s="),
    )

    val names: Set<String> = sites.map { it.name }.toSet()

    fun forTitle(title: String): List<StreamLink> = sites.map {
        StreamLink(name = it.name, url = it.searchUrl + Uri.encode(title), notes = "Searches for \"$title\"", color = it.color)
    }
}
