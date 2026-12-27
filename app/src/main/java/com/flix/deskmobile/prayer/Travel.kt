package com.flix.deskmobile.prayer

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import com.flix.deskmobile.Cities
import com.flix.deskmobile.City
import com.flix.deskmobile.Store
import com.flix.deskmobile.alerts.Alerts
import java.time.Instant
import java.time.ZoneId
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The city follows the person on a journey, for those who switch it on. It never searches on its own: while the app is open it
 * asks for the rough place once; otherwise it takes the one the phone knows anyway, and only if that was allowed. A new time zone
 * alone is enough for a first guess. The place stays on the phone.
 */
object Travel {
    /** So far from where it was last, in km, is a journey. */
    private const val FAR = 30.0
    private const val OLD = 3 * 3_600_000L

    fun on(s: Store) = s.bool("travel", false)
    private fun may(c: Context, what: String) = c.checkSelfPermission(what) == PackageManager.PERMISSION_GRANTED
    fun allowed(c: Context) = may(c, Manifest.permission.ACCESS_COARSE_LOCATION)
    /** Also while the app is closed. */
    fun always(c: Context) = may(c, Manifest.permission.ACCESS_BACKGROUND_LOCATION)

    /** The point itself for the times; the nearest city names it and picks the method. */
    fun place(c: Context, lat: Double, lng: Double): City {
        val near = Cities.nearest(c, lat, lng)
        return near.copy(id = "here", ar = "موقعي (قرب ${near.ar})", en = "Here (near ${near.en})", lat = lat, lng = lng, zone = ZoneId.systemDefault().id)
    }

    fun km(aLat: Double, aLng: Double, bLat: Double, bLng: Double): Double {
        val a = Math.toRadians(aLat)
        val b = Math.toRadians(bLat)
        val h = sin((b - a) / 2).let { it * it } + cos(a) * cos(b) * sin(Math.toRadians(bLng - aLng) / 2).let { it * it }
        return 2 * 6371.0 * asin(sqrt(h.coerceIn(0.0, 1.0)))
    }

    /** Whether the person is somewhere else by now. [open] is while the app is in front. */
    @SuppressLint("MissingPermission")
    fun look(context: Context, open: Boolean) {
        val s = Store(context)
        if (!on(s)) return
        runCatching {
            zone(s)
            if (!allowed(context) || !open && !always(context)) return
            val lm = context.getSystemService(LocationManager::class.java)
            val sources = listOf(LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.PASSIVE_PROVIDER).filter { it in lm.allProviders && lm.isProviderEnabled(it) }
            val last = sources.mapNotNull { lm.getLastKnownLocation(it) }.maxByOrNull { it.time }?.takeIf { System.currentTimeMillis() - it.time < OLD }
            if (last != null) return here(s, last)
            if (open) sources.firstOrNull()?.let { lm.getCurrentLocation(it, null, context.mainExecutor) { at -> if (at != null) here(s, at) } }
        }.onFailure { android.util.Log.w("FlixTravel", "no place: ${it.javaClass.simpleName}") }
    }

    private fun here(s: Store, at: Location) {
        val old = s.string("travel_at", "").split(',').mapNotNull { it.toDoubleOrNull() }
        // The first time it is the chosen city that counts. Whoever picks another city later keeps it until the next journey.
        val (lat, lng) = if (old.size == 2) old[0] to old[1] else s.city.lat to s.city.lng
        val moved = km(lat, lng, at.latitude, at.longitude) >= FAR
        if (!moved && old.size == 2) return
        s.set("travel_at", "${at.latitude},${at.longitude}")
        if (moved && km(s.city.lat, s.city.lng, at.latitude, at.longitude) >= FAR) go(s, place(s.context, at.latitude, at.longitude))
    }

    /** Another time zone than last time: some city of it stands in until the place is known. */
    private fun zone(s: Store) {
        val now = ZoneId.systemDefault()
        val before = s.string("travel_zone", "")
        if (before == now.id) return
        s.set("travel_zone", now.id)
        val hour = Instant.now()
        if (before.isNotEmpty() && now.rules.getOffset(hour) != ZoneId.of(s.city.zone).rules.getOffset(hour)) Cities.all(s.context).firstOrNull { it.zone == now.id }?.let { go(s, it) }
    }

    private fun go(s: Store, city: City) {
        s.city = city
        val c = s.context
        Alerts.show(c, 9, Alerts.builder(c, "update", s.tr("تغيّرت مدينتك", "Your city has changed"),
            s.tr("المواقيت والقبلة الآن لـ ${city.ar}. المس لتغييرها.", "The times and the qibla are now for ${city.en}. Touch to change that."), "settings").build())
        Alerts.schedule(c)
    }
}
