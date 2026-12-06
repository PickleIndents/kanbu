package com.ricky.kanbu.data.anilist

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** One entry in an activity feed, as AniList's Activity tab shows it: who did what to which show, and when. */
data class ActivityItem(
    val id: Long,
    val userName: String,
    val avatarUrl: String?,
    /** "Watched episode 5 of", "Completed", "Plans to watch"... the show's title follows. */
    val action: String,
    val animeMalId: Int?,
    val animeTitle: String,
    val coverUrl: String?,
    val createdAt: Long,
    val likes: Int = 0,
    val replies: Int = 0,
)

@Serializable
internal data class AlActivityData(@SerialName("Page") val page: AlActivityPage = AlActivityPage())

@Serializable
internal data class AlActivityPage(val activities: List<AlListActivity?> = emptyList())

/** Only list activities are asked for, so every entry has this shape (or is empty). */
@Serializable
internal data class AlListActivity(
    val id: Long = 0,
    val status: String? = null,
    val progress: String? = null,
    val createdAt: Long = 0,
    val likeCount: Int = 0,
    val replyCount: Int = 0,
    val user: AlActivityUser? = null,
    val media: AlMedia? = null,
)

@Serializable
internal data class AlActivityUser(val name: String = "", val avatar: AlCover? = null)

/** "watched episode" + "3 - 5" → "Watched episode 3 - 5 of"; "completed" → "Completed". */
internal fun activityAction(status: String?, progress: String?): String {
    val s = status.orEmpty().trim().replaceFirstChar { it.uppercase() }
    return if (!progress.isNullOrBlank()) "$s $progress of" else s
}
