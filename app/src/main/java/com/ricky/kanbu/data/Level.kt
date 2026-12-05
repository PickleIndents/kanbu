package com.ricky.kanbu.data

data class Level(val level: Int, val rank: String, val xpIntoLevel: Int, val xpForLevel: Int, val totalXp: Int) {
    val progress: Float get() = if (xpForLevel == 0) 0f else xpIntoLevel.toFloat() / xpForLevel

    companion object {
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
