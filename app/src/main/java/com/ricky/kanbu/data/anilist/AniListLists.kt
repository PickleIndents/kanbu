package com.ricky.kanbu.data.anilist

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** The signed-in AniList user. */
@Serializable
data class AlViewer(val id: Int = 0, val name: String = "", val avatar: AlCover? = null)

@Serializable
internal data class AlViewerData(@SerialName("Viewer") val viewer: AlViewer? = null)

/** One show on the user's AniList list. [score] is out of 100. */
@Serializable
data class AlListEntry(
    val id: Int = 0,
    val mediaId: Int = 0,
    val status: String? = null,
    val progress: Int = 0,
    val score: Double = 0.0,
    val media: AlIdMal? = null,
)

@Serializable
data class AlIdMal(val id: Int = 0, val idMal: Int? = null)

@Serializable
internal data class AlListCollectionData(@SerialName("MediaListCollection") val collection: AlListCollection? = null)

@Serializable
internal data class AlListCollection(val lists: List<AlListGroup> = emptyList(), val hasNextChunk: Boolean = false)

@Serializable
internal data class AlListGroup(val entries: List<AlListEntry> = emptyList())

@Serializable
internal data class AlIdPage(@SerialName("Page") val page: AlIdPageMedia = AlIdPageMedia())

@Serializable
internal data class AlIdPageMedia(val media: List<AlIdMal> = emptyList())

@Serializable
internal data class AlSaveData(@SerialName("SaveMediaListEntry") val saved: AlListEntry? = null)

@Serializable
internal data class AlDeleteData(@SerialName("DeleteMediaListEntry") val deleted: AlDeleted? = null)

@Serializable
internal data class AlDeleted(val deleted: Boolean = false)
