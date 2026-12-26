package com.flix.deskmobile.qibla

import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

object Qibla {
    private const val KAABA_LAT = 21.4225241
    private const val KAABA_LNG = 39.8261818

    /** Degrees clockwise from true north, along the shortest way to the Kaaba. */
    fun bearing(latitude: Double, longitude: Double): Double {
        val a = Math.toRadians(latitude)
        val b = Math.toRadians(KAABA_LAT)
        val d = Math.toRadians(KAABA_LNG - longitude)
        val y = sin(d) * cos(b)
        val x = cos(a) * sin(b) - sin(a) * cos(b) * cos(d)
        return Math.toDegrees(atan2(y, x)).mod(360.0)
    }

    fun distanceKm(latitude: Double, longitude: Double): Double {
        val a = Math.toRadians(latitude)
        val b = Math.toRadians(KAABA_LAT)
        val h = sin((b - a) / 2).let { it * it } +
            cos(a) * cos(b) * sin(Math.toRadians(KAABA_LNG - longitude) / 2).let { it * it }
        return 2 * 6371.0 * asin(sqrt(h))
    }
}
