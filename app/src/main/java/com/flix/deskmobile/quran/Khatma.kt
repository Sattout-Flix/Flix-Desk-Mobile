package com.flix.deskmobile.quran

import com.flix.deskmobile.Quran
import com.flix.deskmobile.Store

/** What is still meant to be read today: verses [first]..[last], numbered 0 to 6235 through the whole Quran. */
data class Portion(val first: Int, val last: Int)

/**
 * The reading of the whole Quran, counted in pages of the mushaf. The person chooses how many pages make a day and reads them in
 * one go or a few at a time; what is kept is only the verse to go on from, exact to the verse.
 */
class Khatma(private val s: Store) {
    private val starts = Quran.pages(s.context)
    /** The verse to go on from; [WHOLE] when all is read. */
    val next = s.int("khatma_next", 0).coerceIn(0, WHOLE)
    /** The page that verse is on, 1 to 604, and 605 when all is read. */
    val page = page(starts, next)
    /** Whole pages behind. */
    val read = page - 1
    /** Pages a day. Earlier versions kept the days that were left instead. */
    val rate = s.int("khatma_rate", 0).takeIf { it > 0 } ?: s.int("khatma_left", 0).let { if (it > 0) rate(PAGES - read, it) else 0 }
    val on = rate > 0
    val done = next >= WHOLE

    private val began = s.string("khatma_today", "").split(',').mapNotNull { it.toLongOrNull() }.takeIf { it.size == 2 && it[0] == s.today().toEpochDay() }?.get(1)?.toInt()?.coerceIn(0, next) ?: next
    /** Pages finished today. */
    val today = page - page(starts, began)
    val left = (rate - today).coerceAtLeast(0)
    /** Today's reading; once that is done, as much again for whoever goes on. */
    val portion get() = (if (left > 0) page + left else page + rate).let { Portion(next, (starts.getOrNull(it - 1) ?: WHOLE) - 1) }
    /** Days to the end at this pace. */
    val days = if (on) (PAGES - read + rate - 1) / rate else 0

    /** Everything before [verse] is read; going back is possible too. */
    fun reach(verse: Int) {
        val to = verse.coerceIn(0, WHOLE)
        s.prefs.edit().putInt("khatma_next", to).putInt("khatma_rate", rate).putInt("khatma_left", 0)
            .putString("khatma_today", "${s.today().toEpochDay()},${minOf(began, to)}").apply()
    }

    companion object {
        const val WHOLE = Mushaf.WHOLE
        const val PAGES = Mushaf.PAGES

        fun page(starts: IntArray, verse: Int) = Mushaf.page(starts, verse)
        fun rate(pages: Int, days: Int) = Mushaf.rate(pages, days)

        fun begin(s: Store, rate: Int) = s.prefs.edit().putInt("khatma_next", 0).putInt("khatma_rate", rate).putInt("khatma_left", 0).remove("khatma_today").remove("khatma_undo").remove("wird_at").apply()
        fun stop(s: Store) = begin(s, 0)

        /** The hours of a day at which it may remind, from the first on, every so many hours. */
        fun hours(s: Store): List<Int> {
            val first = s.int("wird_hour", 20)
            val every = s.int("wird_every", 0)
            return if (every <= 0) listOf(first) else (first..s.int("wird_until", 22).coerceAtLeast(first) step every).toList()
        }
    }
}
