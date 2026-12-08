package com.ricky.kanbu.data

import com.ricky.kanbu.data.local.LibraryEntry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * List changes (status, episodes, score, removal) waiting for the anime page's Update button.
 * Kept in memory per show, so the player and the anime page share them; nothing is saved until Update.
 */
class PendingEdits {
    /** [entry] is the show as it will be saved; null means it will be removed from the list. */
    data class Edit(val entry: LibraryEntry?)

    private val _edits = MutableStateFlow<Map<Int, Edit>>(emptyMap())
    val edits: StateFlow<Map<Int, Edit>> = _edits.asStateFlow()

    fun get(animeId: Int): Edit? = _edits.value[animeId]

    fun set(animeId: Int, edit: Edit?) = _edits.update { if (edit == null) it - animeId else it + (animeId to edit) }
}
