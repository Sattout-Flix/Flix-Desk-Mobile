package com.flix.deskmobile.prayer

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

// Ported from Flix Desk (src/prayer.rs): the PrayTimes.org method. Works offline.

enum class Prayer { FAJR, SUNRISE, DHUHR, ASR, MAGHRIB, ISHA }

/** Shadow length that starts Asr: Hanafi is 2, the other three schools are 1. */
enum class AsrSchool(val factor: Int) { STANDARD(1), HANAFI(2) }

/** How an authority works out the times. */
class Rule(
    val fajr: Double,
    val ishaAngle: Double?,
    /** Minutes after maghrib when there is no angle: usual, and in Ramadan. */
    val ishaAfter: Pair<Int, Int> = 0 to 0,
    /** The authority's own minutes for each of the six. */
    val tune: IntArray = IntArray(6),
    /** How far the sun has sunk at maghrib; most take its setting. */
    val maghrib: Double = 0.833,
) {
    val sign get() = "$fajr,$ishaAngle,${ishaAfter.first}"
}

/** [online] is its number at aladhan.com. */
enum class Method(val rule: Rule, val online: Int) {
    MWL(Rule(18.0, 17.0), 3),
    MAKKAH(Rule(18.5, null, 90 to 120), 4),
    JORDAN(Rule(18.0, 18.0, tune = intArrayOf(0, 0, 0, 0, 5, 0)), 23),
    EGYPT(Rule(19.5, 17.5), 5),
    KARACHI(Rule(18.0, 18.0), 1),
    ISNA(Rule(15.0, 15.0), 2),
    DUBAI(Rule(18.2, 18.2, tune = intArrayOf(0, 0, 3, 1, 3, 0)), 16),
    KUWAIT(Rule(18.0, 17.5), 9),
    QATAR(Rule(18.0, null, 90 to 90), 10),
    GULF(Rule(19.5, null, 90 to 90), 8),
    TURKEY(Rule(18.0, 17.0, tune = intArrayOf(0, -7, 5, 4, 7, 0)), 13),
    MOROCCO(Rule(19.0, 17.0, tune = intArrayOf(0, 0, 5, 0, 5, 0)), 21),
    ALGERIA(Rule(18.0, 17.0), 19),
    TUNISIA(Rule(18.0, 18.0), 18),
    SOUTHEAST_ASIA(Rule(20.0, 18.0), 11),
    RUSSIA(Rule(16.0, 15.0), 14),
    FRANCE(Rule(12.0, 12.0), 12),
    PORTUGAL(Rule(18.0, null, 77 to 77, tune = intArrayOf(0, 0, 5, 0, 3, 3)), 22),
    TEHRAN(Rule(17.7, 14.0, maghrib = 4.5), 7),
    JAFARI(Rule(16.0, 14.0, maghrib = 4.0), 0),
    /** The person's own angles, see [com.flix.deskmobile.Store.rule]. */
    CUSTOM(Rule(18.0, 17.0), 99),
}

object PrayerTimes {
    private fun rad(d: Double) = Math.toRadians(d)
    private fun deg(r: Double) = Math.toDegrees(r)
    private fun julian(date: LocalDate) = date.toEpochDay() + 2440587.5

    /** The sun's declination in degrees, and the equation of time in hours. */
    private fun sun(jd: Double): Pair<Double, Double> {
        val d = jd - 2451545.0
        val g = rad((357.529 + 0.98560028 * d).mod(360.0))
        val q = (280.459 + 0.98564736 * d).mod(360.0)
        val l = rad((q + 1.915 * sin(g) + 0.020 * sin(2 * g)).mod(360.0))
        val e = rad(23.439 - 0.00000036 * d)
        val ra = (deg(atan2(cos(e) * sin(l), cos(l))) / 15.0).mod(24.0)
        return deg(asin(sin(e) * sin(l))) to q / 15.0 - ra
    }

    /**
     * The six times of [date] at a place, indexed by [Prayer.ordinal].
     * [adjust] is the person's own minutes for each prayer.
     */
    fun of(
        date: LocalDate,
        latitude: Double,
        longitude: Double,
        zone: ZoneId,
        method: Rule,
        school: AsrSchool = AsrSchool.STANDARD,
        adjust: Map<Prayer, Int> = emptyMap(),
    ): List<ZonedDateTime> {
        // Nearer the poles the sun can stay up or down for days; the times of 65 degrees stand in.
        val lat = latitude.coerceIn(-65.0, 65.0)
        val jd = julian(date) - longitude / 360.0
        fun noon(t: Double) = (12.0 - sun(jd + t).second).mod(24.0)
        fun angle(a: Double, t: Double, before: Boolean): Double {
            val decl = rad(sun(jd + t).first)
            val v = (-sin(rad(a)) - sin(decl) * sin(rad(lat))) / (cos(decl) * cos(rad(lat)))
            if (abs(v) > 1.0) return Double.NaN
            return noon(t) + deg(acos(v)) / 15.0 * if (before) -1 else 1
        }
        fun asr(t: Double): Double {
            val shadow = school.factor + tan(rad(abs(lat - sun(jd + t).first)))
            return angle(-deg(atan(1.0 / shadow)), t, false)
        }

        val guess = doubleArrayOf(5.0, 6.0, 12.0, 13.0, 18.0, 18.0)
        var t = guess.copyOf()
        repeat(2) {
            t = doubleArrayOf(
                angle(method.fajr, guess[0] / 24, true),
                angle(0.833, guess[1] / 24, true),
                noon(guess[2] / 24),
                asr(guess[3] / 24),
                angle(method.maghrib, guess[4] / 24, false),
                method.ishaAngle?.let { angle(it, guess[5] / 24, false) } ?: Double.NaN,
            )
            for (i in t.indices) if (!t[i].isNaN()) guess[i] = t[i]
        }

        val middle = date.atTime(LocalTime.NOON).toInstant(ZoneOffset.UTC)
        val ahead = zone.rules.getOffset(middle).totalSeconds / 3600.0
        for (i in t.indices) t[i] += ahead - longitude / 15.0

        if (method.ishaAngle == null) {
            val ramadan = HijrahDate.from(date).get(ChronoField.MONTH_OF_YEAR) == 9
            val after = if (ramadan) method.ishaAfter.second else method.ishaAfter.first
            t[5] = t[4] + after / 60.0
        }

        // Far from the equator the sun doesn't sink far enough: a share of the night.
        val night = (t[1] - t[4]).mod(24.0)
        val dawnShare = method.fajr / 60.0 * night
        if (t[0].isNaN() || t[1] - t[0] > dawnShare) t[0] = t[1] - dawnShare
        method.ishaAngle?.let {
            val share = it / 60.0 * night
            if (t[5].isNaN() || t[5] - t[4] > share) t[5] = t[4] + share
        }

        val midnightUtc = date.atStartOfDay(ZoneOffset.UTC).toInstant().epochSecond - (ahead * 3600).toLong()
        return Prayer.entries.map { p ->
            val i = p.ordinal
            val minutes = floor(t[i] * 60 + 0.5).toLong() + method.tune[i] + (adjust[p] ?: 0)
            java.time.Instant.ofEpochSecond(midnightUtc + minutes * 60).atZone(zone)
        }
    }
}
