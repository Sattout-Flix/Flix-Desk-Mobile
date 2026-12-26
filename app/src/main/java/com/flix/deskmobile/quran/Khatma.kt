package com.flix.deskmobile.quran

/** A day's reading: verses [first]..[last], numbered 0 to 6235 through the whole Quran. */
data class Portion(val first: Int, val last: Int)

object Khatma {
    /**
     * Splits the Quran into [days] portions of about the same amount of text,
     * never cutting a verse. [lengths] is the length of every verse, in order.
     * With [from] above 0 it re-plans only what is left, for someone who fell behind.
     */
    fun plan(lengths: IntArray, days: Int, from: Int = 0): List<Portion> {
        require(days > 0 && from in lengths.indices)
        val count = minOf(days, lengths.size - from)
        var left = (from until lengths.size).sumOf { lengths[it].toLong() }
        var next = from
        return List(count) { day ->
            val daysLeft = count - day
            val target = left.toDouble() / daysLeft
            val first = next
            var taken = 0L
            // Leave at least one verse for every later day.
            val limit = lengths.size - (daysLeft - 1)
            while (next < limit && (next == first || daysLeft == 1 || taken + lengths[next] / 2.0 <= target)) {
                taken += lengths[next]
                next++
            }
            left -= taken
            Portion(first, next - 1)
        }
    }
}
