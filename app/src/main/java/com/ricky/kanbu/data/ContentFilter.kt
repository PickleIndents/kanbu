package com.ricky.kanbu.data

/** App-wide 18+ switch; off by default, which hides adult shows from every list, search, recommendation and alert. */
object ContentFilter {
    @Volatile
    var showAdult: Boolean = false

    fun allows(isAdult: Boolean): Boolean = showAdult || !isAdult
}
