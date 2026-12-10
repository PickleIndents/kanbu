package com.ricky.kanbu.data

data class Level(val level: Int, val rank: String, val xpIntoLevel: Int, val xpForLevel: Int, val totalXp: Int) {
    val progress: Float get() = if (xpForLevel == 0) 0f else xpIntoLevel.toFloat() / xpForLevel

    companion object {
        fun xpFor(level: Int) = 50 + 3 * level

        /** Each rank and the level it ends below; the last has no end. */
        val RANKS: List<Pair<Int?, String>> = listOf(
            5 to "Noob",
            10 to "Casual",
            20 to "Otaku",
            30 to "Weeb",
            40 to "Moe",
            60 to "Senpai",
            80 to "Sensei",
            null to "Kami",
        )

        fun rankFor(level: Int): String = RANKS.first { (below, _) -> below == null || level < below }.second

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
