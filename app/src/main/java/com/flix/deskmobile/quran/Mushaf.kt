package com.flix.deskmobile.quran

/** The counting of pages, apart from the app so that tools/compare can check it. */
object Mushaf {
    const val WHOLE = 6236
    const val PAGES = 604

    /** The page of a verse, 1 to 604, and 605 for what comes after the last; [starts] is the first verse of each page. */
    fun page(starts: IntArray, verse: Int): Int = if (verse >= WHOLE) PAGES + 1 else starts.binarySearch(verse).let { if (it >= 0) it + 1 else -it - 1 }

    /** Pages a day to be through [pages] in [days]. */
    fun rate(pages: Int, days: Int) = ((pages + days - 1) / days).coerceAtLeast(1)
}
