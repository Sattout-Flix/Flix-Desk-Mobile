package com.flix.deskmobile.notch

import com.flix.deskmobile.Cities
import com.flix.deskmobile.City
import com.flix.deskmobile.Store
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.net.URL
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale
import javax.net.ssl.HttpsURLConnection
import kotlin.math.roundToInt

enum class SkyKind(val ar: String, val en: String) {
    SUN("مشمس", "Sunny"), MOON("صافي", "Clear"), PARTLY("غيوم خفيفة", "Partly cloudy"), VEILED("غيوم خفيفة", "Partly cloudy"),
    CLOUD("غائم", "Cloudy"), FOG("ضباب", "Fog"), RAIN("مطر", "Rain"), SNOW("ثلج", "Snow"), STORM("عاصفة رعدية", "Thunderstorm")
}

/** For the codes of the weather service, as the Windows program reads them. [SkyKind.VEILED] is a moon behind light clouds. */
fun skyFor(code: Int, day: Boolean) = when (code) {
    0 -> if (day) SkyKind.SUN else SkyKind.MOON
    1, 2 -> if (day) SkyKind.PARTLY else SkyKind.VEILED
    3 -> SkyKind.CLOUD
    in 4..48 -> SkyKind.FOG
    in 71..77, 85, 86 -> SkyKind.SNOW
    in 95..Int.MAX_VALUE -> SkyKind.STORM
    else -> SkyKind.RAIN
}

/** One hour. Degrees are Celsius, [rain] is how likely it is, in percent. */
data class Hour(val time: LocalDateTime, val degrees: Double, val sky: SkyKind, val rain: Int)
data class Day(val date: LocalDate, val sky: SkyKind, val high: Double, val low: Double)

data class Weather(
    /** When it was fetched. */
    val at: Long, val zone: ZoneId, val degrees: Double, val feels: Double, val sky: SkyKind, val day: Boolean,
    val humid: Int, /** In kilometres an hour. */ val wind: Double, val hours: List<Hour>, val days: List<Day>,
)

/**
 * The weather, from Open-Meteo. It is the only thing in the whole app that uses the internet, and it does so only after the
 * person has switched it on ("weather_on"). What is sent is the middle of a city from the list, rounded to a tenth of a degree:
 * never where the phone really is, and nothing about the person or the phone.
 */
object Forecast {
    private const val MINUTE = 60_000L
    /** So long it counts as new, and so long it is shown at all when nothing newer can be had. */
    private const val FRESH = 60 * MINUTE
    private const val OLD = 24 * 60 * MINUTE
    /** After a failure it waits this long before it asks again by itself. */
    private const val AGAIN = 10 * MINUTE
    /** The answer has some five thousand letters; whatever is much longer is none. */
    private const val MOST = 200_000

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private val _asking = MutableStateFlow(false)
    val asking: StateFlow<Boolean> = _asking.asStateFlow()
    @Volatile private var failed = 0L
    @Volatile private var read: Pair<String, Weather?>? = null

    fun on(s: Store) = s.bool("weather_on", false)

    /** The city whose weather it is. For somebody who gave the own place it is the nearest one of the list. */
    fun city(s: Store): City = s.city.let { if (it.id == "here") Cities.nearest(s.context, it.lat, it.lng) else it }

    /** The last one that was fetched for this city, unless it is of yesterday. */
    fun now(s: Store): Weather? {
        if (!on(s) || s.string("weather_city", "") != city(s).id) return null
        val text = s.string("weather", "")
        val w = read?.takeIf { it.first === text || it.first == text }?.second ?: runCatching { parse(text, s.prefs.getLong("weather_at", 0)) }.getOrNull().also { read = text to it }
        return w?.takeIf { System.currentTimeMillis() - it.at in 0..OLD }
    }

    /** How long until it is time to ask again; 0 means now. */
    fun wait(s: Store): Long {
        val now = System.currentTimeMillis()
        val next = maxOf(now(s)?.let { it.at + FRESH } ?: 0, if (failed in 1..now) failed + AGAIN else 0)
        return (next - now).coerceAtLeast(0)
    }

    /** Asks if it is time to, or at once when somebody wants it. */
    fun look(s: Store, wanted: Boolean = false) {
        if (!on(s) || !s.chosen || !wanted && wait(s) > 0 || !_asking.compareAndSet(false, true)) return
        scope.launch {
            try {
                val city = city(s)
                val text = ask(city)
                val at = System.currentTimeMillis()
                parse(text, at)
                failed = 0
                // It may have been switched off in the meantime.
                if (on(s)) s.prefs.edit().putString("weather", text).putString("weather_city", city.id).putLong("weather_at", at).apply()
            } catch (e: Exception) {
                failed = System.currentTimeMillis()
            } finally {
                _asking.value = false
            }
        }
    }

    /** Switched off, nothing of it stays. */
    fun turn(s: Store, on: Boolean) {
        failed = 0
        if (on) s.prefs.edit().putBoolean("weather_on", true).apply() else s.prefs.edit().remove("weather_on").remove("weather").remove("weather_city").remove("weather_at").apply()
        look(s)
    }

    private fun ask(city: City): String {
        val place = "latitude=%.1f&longitude=%.1f".format(Locale.ROOT, city.lat, city.lng)
        val c = URL("https://api.open-meteo.com/v1/forecast?$place&current=temperature_2m,apparent_temperature,relative_humidity_2m,is_day,weather_code,wind_speed_10m" +
            "&hourly=temperature_2m,weather_code,is_day,precipitation_probability&daily=weather_code,temperature_2m_max,temperature_2m_min&forecast_days=7&timezone=auto").openConnection() as HttpsURLConnection
        try {
            c.connectTimeout = 10_000
            c.readTimeout = 10_000
            c.instanceFollowRedirects = false
            c.useCaches = false
            // Left alone, Android would write the model of the phone here.
            c.setRequestProperty("User-Agent", "Android")
            check(c.responseCode == 200)
            return c.inputStream.reader().use { r ->
                val all = StringBuilder()
                val part = CharArray(8192)
                while (true) { val n = r.read(part); if (n < 0) break; all.appendRange(part, 0, n); check(all.length < MOST) }
                all.toString()
            }
        } finally {
            c.disconnect()
        }
    }

    private fun parse(text: String, at: Long): Weather {
        val all = JSONObject(text)
        val now = all.getJSONObject("current")
        val hours = all.getJSONObject("hourly")
        val days = all.getJSONObject("daily")
        fun JSONObject.list(name: String): JSONArray = getJSONArray(name)
        val day = now.optInt("is_day", 1) == 1
        return Weather(
            at, ZoneId.of(all.getString("timezone")), now.getDouble("temperature_2m"), now.getDouble("apparent_temperature"), skyFor(now.getInt("weather_code"), day), day,
            now.getDouble("relative_humidity_2m").roundToInt(), now.getDouble("wind_speed_10m"),
            // The last hours of the last day may be empty.
            (0 until hours.list("time").length()).filter { !hours.list("temperature_2m").isNull(it) && !hours.list("weather_code").isNull(it) }.map { i ->
                Hour(LocalDateTime.parse(hours.list("time").getString(i)), hours.list("temperature_2m").getDouble(i), skyFor(hours.list("weather_code").getInt(i), hours.list("is_day").optInt(i, 1) == 1), hours.list("precipitation_probability").optInt(i, 0))
            },
            (0 until days.list("time").length()).filter { !days.list("temperature_2m_max").isNull(it) && !days.list("temperature_2m_min").isNull(it) && !days.list("weather_code").isNull(it) }.map { i ->
                Day(LocalDate.parse(days.list("time").getString(i)), skyFor(days.list("weather_code").getInt(i), true), days.list("temperature_2m_max").getDouble(i), days.list("temperature_2m_min").getDouble(i))
            },
        )
    }
}

/** With the mark that keeps the minus on its left side in Arabic too. */
fun degrees(s: Store, celsius: Double) = "\u200e${(if (s.bool("weather_fahrenheit", false)) celsius * 1.8 + 32 else celsius).roundToInt()}°"

fun wind(s: Store, km: Double) = when (s.string("weather_wind", "km")) {
    "ms" -> "%.1f ".format(Locale.ENGLISH, km / 3.6) + s.tr("م/ث", "m/s")
    "mph" -> "${(km / 1.609344).roundToInt()} " + s.tr("ميل/س", "mph")
    else -> "${km.roundToInt()} " + s.tr("كم/س", "km/h")
}
