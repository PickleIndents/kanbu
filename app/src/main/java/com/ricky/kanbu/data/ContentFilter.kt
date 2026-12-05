package com.ricky.kanbu.data

/**
 * The app-wide 18+ switch (side menu → Enable/Disable 18+). Off by default: adult (hentai / Rx) shows are
 * left out of every list, search, recommendation and alert. Set from [AppSettings].
 */
object ContentFilter {
    @Volatile
    var showAdult: Boolean = false

    /** True if a show with this adult flag may be shown. */
    fun allows(isAdult: Boolean): Boolean = showAdult || !isAdult
}
