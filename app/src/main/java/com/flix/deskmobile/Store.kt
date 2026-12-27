package com.flix.deskmobile

import android.content.Context
import android.content.SharedPreferences
import android.icu.text.SimpleDateFormat
import android.icu.util.ULocale
import com.flix.deskmobile.prayer.AsrSchool
import com.flix.deskmobile.prayer.Method
import com.flix.deskmobile.prayer.Prayer
import com.flix.deskmobile.prayer.PrayerTimes
import com.flix.deskmobile.prayer.Rule
import com.flix.deskmobile.prayer.Sources
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Date

data class City(
    val id: String, val ar: String, val en: String,
    val lat: Double, val lng: Double, val zone: String, val method: Method,
)

enum class Alert { ADHAN, VIBRATE, NOTIFY, SILENT }

private val methodKeys = mapOf(
    "mwl" to Method.MWL, "makkah" to Method.MAKKAH, "jordan" to Method.JORDAN, "egypt" to Method.EGYPT,
    "karachi" to Method.KARACHI, "isna" to Method.ISNA, "dubai" to Method.DUBAI, "kuwait" to Method.KUWAIT,
    "qatar" to Method.QATAR, "turkey" to Method.TURKEY, "morocco" to Method.MOROCCO,
    "sea" to Method.SOUTHEAST_ASIA, "france" to Method.FRANCE, "algeria" to Method.ALGERIA, "tunisia" to Method.TUNISIA,
    "russia" to Method.RUSSIA, "tehran" to Method.TEHRAN,
)

fun Context.asset(name: String): List<String> =
    assets.open(name).bufferedReader().use { it.readText() }.trimEnd('\n').split('\n')

object Cities {
    private var all: List<City>? = null
    fun all(c: Context): List<City> = all ?: c.asset("cities.tsv").map {
        val f = it.split('\t')
        City(f[0], f[1], f[2], f[3].toDouble(), f[4].toDouble(), f[5], methodKeys[f[6]] ?: Method.MWL)
    }.also { all = it }

    fun nearest(c: Context, lat: Double, lng: Double): City = all(c).minBy {
        val dx = (it.lng - lng) * Math.cos(Math.toRadians(lat))
        val dy = it.lat - lat
        dx * dx + dy * dy
    }

    /** Before the person chooses: the first city in the phone's time zone. */
    fun guess(c: Context): City {
        val zone = ZoneId.systemDefault().id
        return all(c).firstOrNull { it.zone == zone } ?: all(c).first()
    }
}

/** All settings. Kept in device-protected storage so alarms work right after a restart. */
/** [tongue] is for a widget with a language of its own; empty means the app's. */
class Store(context: Context, private val tongue: String = "") {
    val context: Context = context.applicationContext.createDeviceProtectedStorageContext()
    val prefs: SharedPreferences = this.context.getSharedPreferences("flix", Context.MODE_PRIVATE)

    fun string(k: String, d: String) = prefs.getString(k, d) ?: d
    fun int(k: String, d: Int) = prefs.getInt(k, d)
    fun bool(k: String, d: Boolean) = prefs.getBoolean(k, d)
    fun set(k: String, v: Any) {
        val e = prefs.edit()
        when (v) {
            is String -> e.putString(k, v)
            is Int -> e.putInt(k, v)
            is Boolean -> e.putBoolean(k, v)
            is Float -> e.putFloat(k, v)
        }
        e.apply()
    }

    val english get() = tongue.ifEmpty { string("lang", "ar") } == "en"
    /** It speaks another language than the app does. */
    val foreign get() = english != (string("lang", "ar") == "en")
    fun tr(ar: String, en: String) = if (english) en else ar

    val chosen get() = prefs.contains("city")
    var city: City
        get() {
            val v = string("city", "")
            if (v.isEmpty()) return Cities.guess(context)
            val f = v.split('\t')
            return City(f[0], f[1], f[2], f[3].toDouble(), f[4].toDouble(), f[5], Method.valueOf(f[6]))
        }
        set(c) = set("city", listOf(c.id, c.ar, c.en, c.lat, c.lng, c.zone, c.method.name).joinToString("\t"))

    /** "" means: the method that goes with the city. */
    val methodChoice get() = string("method", "")
    val method get() = Method.entries.firstOrNull { it.name == methodChoice } ?: city.method
    /** What [method] says, or the angles the person has entered. */
    val rule get() = if (method != Method.CUSTOM) method.rule else int("own_after", 0).let { Rule(int("own_fajr", 180) / 10.0, if (it > 0) null else int("own_isha", 170) / 10.0, it to it) }
    val school get() = if (bool("hanafi", false)) AsrSchool.HANAFI else AsrSchool.STANDARD
    fun adjust(p: Prayer) = int("adjust_${p.name}", 0)
    fun alert(p: Prayer) = Alert.valueOf(string("alert_${p.name}", if (p == Prayer.SUNRISE) "SILENT" else "ADHAN"))
    /** Loudness of this prayer's adhan, in percent of the phone's alarm volume. */
    fun volume(p: Prayer?) = if (p == null) 100 else int("volume_${p.name}", 100)
    val before get() = int("before", 10)

    fun times(date: LocalDate = today()): List<ZonedDateTime> = city.let { c ->
        val zone = ZoneId.of(c.zone)
        val ours = PrayerTimes.of(date, c.lat, c.lng, zone, rule, school, Prayer.entries.associateWith(::adjust))
        Sources.found(this, date)?.let { Sources.join(ours, it, date, zone, ::adjust) } ?: ours
    }

    fun now(): ZonedDateTime = ZonedDateTime.now(ZoneId.of(city.zone))
    fun today(): LocalDate = now().toLocalDate()

    /** The next prayer (sunrise is not one). */
    fun next(): Pair<Prayer, ZonedDateTime> {
        val now = now()
        // From yesterday: in a northern summer isha can fall after midnight.
        for (day in -1L..1L) {
            val t = times(now.toLocalDate().plusDays(day))
            Prayer.entries.firstOrNull { it != Prayer.SUNRISE && t[it.ordinal].isAfter(now) }
                ?.let { return it to t[it.ordinal] }
        }
        return Prayer.FAJR to times(now.toLocalDate().plusDays(1))[0]
    }

    /** How much of the wait from the last prayer to the next has passed, 0 to 1. */
    fun waited(): Float {
        val now = now()
        val all = (-1L..1L).flatMap { d -> times(now.toLocalDate().plusDays(d)).filterIndexed { i, _ -> i != Prayer.SUNRISE.ordinal } }.map { it.toEpochSecond() }.sorted()
        val t = now.toEpochSecond()
        val from = all.last { it <= t }
        val to = all.first { it > t }
        return (t - from).toFloat() / (to - from)
    }

    fun name(p: Prayer, date: LocalDate = today()): String {
        if (p == Prayer.DHUHR && date.dayOfWeek == java.time.DayOfWeek.FRIDAY) return tr("الجمعة", "Jumu'ah")
        return if (english) listOf("Fajr", "Sunrise", "Dhuhr", "Asr", "Maghrib", "Isha")[p.ordinal]
        else listOf("الفجر", "الشروق", "الظهر", "العصر", "المغرب", "العشاء")[p.ordinal]
    }

    /** The name in settings, where it stands for every day of the week. */
    fun label(p: Prayer) = name(p, LocalDate.of(2026, 1, 1))

    /** [half] adds morning or evening on the 12-hour clock; rows that show the whole day leave it out. */
    fun clock(t: ZonedDateTime, half: Boolean = true): String {
        if (bool("h24", true)) return "%02d:%02d".format(java.util.Locale.ENGLISH, t.hour, t.minute)
        val time = "%d:%02d".format(java.util.Locale.ENGLISH, (t.hour + 11) % 12 + 1, t.minute)
        return if (!half) time else time + if (t.hour < 12) tr(" ص", " AM") else tr(" م", " PM")
    }

    private fun locale(calendar: String) =
        ULocale((if (english) "en" else "ar") + "@calendar=$calendar;numbers=latn")

    fun date(date: LocalDate = today()): String =
        SimpleDateFormat("EEEE d MMMM yyyy", locale("gregorian")).format(noon(date))

    /** One piece of the date, such as the weekday. */
    fun part(pattern: String, date: LocalDate = today()): String = SimpleDateFormat(pattern, locale("gregorian")).format(noon(date))

    fun hijri(date: LocalDate = today()): String =
        SimpleDateFormat("d MMMM yyyy", locale("islamic-umalqura"))
            .format(noon(date.plusDays(int("hijri_shift", 0).toLong())))

    private fun noon(d: LocalDate) = Date.from(d.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant())
}
