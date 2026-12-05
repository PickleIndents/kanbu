package com.ricky.kanbu.data

/**
 * AnYme-style level: everything you do in Kanbu earns XP, and each level needs a bit more than the last.
 *  - 1 XP per episode watched
 *  - 10 XP per completed show
 *  - 5 XP per episode note
 *  - 3 XP per favourite character
 */
data class Level(val level: Int, val rank: String, val xpIntoLevel: Int, val xpForLevel: Int, val totalXp: Int) {
    val progress: Float get() = if (xpForLevel == 0) 0f else xpIntoLevel.toFloat() / xpForLevel

    companion object {
        /** XP needed to go from [level] to the next one: 50 at level 1, about 150 by level 34. */
        fun xpFor(level: Int) = 50 + 3 * level

        fun rankFor(level: Int) = when {
            level < 5 -> "Newcomer"
            level < 10 -> "Casual"
            level < 20 -> "Otaku"
            level < 30 -> "Weeb"
            level < 40 -> "Moe"
            level < 60 -> "Senpai"
            level < 80 -> "Sensei"
            else -> "Kami"
        }

        fun xpOf(episodes: Int, completed: Int, notes: Int, favorites: Int) =
            episodes + completed * 10 + notes * 5 + favorites * 3

        fun from(totalXp: Int): Level {
            var level = 1
            var rest = totalXp
            while (rest >= xpFor(level)) {
                rest -= xpFor(level)
                level++
            }
            return Level(level, rankFor(level), rest, xpFor(level), totalXp)
        }
    }
}
