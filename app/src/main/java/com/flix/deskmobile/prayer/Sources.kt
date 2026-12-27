package com.flix.deskmobile.prayer

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.net.Uri
import com.flix.deskmobile.Store
import com.flix.deskmobile.alerts.Alerts
import org.json.JSONObject
import java.io.File
import java.net.URL
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale
import javax.net.ssl.HttpsURLConnection

/**
 * Where the times come from: worked out on the phone ("", as ever), fetched from aladhan.com ("online"), or a timetable of the
 * person's own mosque ("file"). Whatever a table does not have is worked out, so there is always a time.
 */
object Sources {
    const val ONLINE = "online"
    const val FILE = "file"
    private const val JOB = 72
    private const val MOST = 4 shl 20
    /** Times this close to their end are fetched anew. */
    private const val AHEAD = 10L

    fun of(s: Store) = s.string("source", "")

    /** [key] says for which place and rules it was made. The days are "2026-12-27", with null for a time the table lacks. */
    class Table(val key: String, val days: Map<String, List<LocalTime?>>) {
        val first get() = days.keys.minOrNull()
        val last get() = days.keys.maxOrNull()
    }

    private val kept = HashMap<String, Pair<Long, Table>>()
    private fun file(s: Store, source: String) = File(s.context.filesDir, "times_$source")

    @Synchronized
    fun table(s: Store, source: String): Table? {
        val f = file(s, source)
        val at = f.lastModified()
        if (at == 0L) return null
        kept[source]?.takeIf { it.first == at }?.let { return it.second }
        return runCatching {
            val lines = f.readLines()
            Table(lines[0], lines.drop(1).filter { it.isNotEmpty() }.associate { l -> l.split('\t').let { p -> p[0] to p.drop(1).map { if (it == "-") null else LocalTime.parse(it) } } })
        }.getOrNull()?.also { kept[source] = at to it }
    }

    @Synchronized
    private fun keep(s: Store, source: String, t: Table) {
        val f = file(s, source)
        val new = File(f.path + ".new")
        new.writeText(t.key + "\n" + t.days.toSortedMap().entries.joinToString("\n") { (d, l) -> d + "\t" + l.joinToString("\t") { it?.toString() ?: "-" } })
        new.renameTo(f)
        kept.remove(source)
        // Tells the page, the widgets and the alarms that something has changed.
        s.prefs.edit().putLong("times_new", System.currentTimeMillis()).apply()
    }

    fun forget(s: Store, source: String) { file(s, source).delete(); synchronized(this) { kept.remove(source) } }

    /** The table's times for [date], or null when they have to be worked out. */
    fun found(s: Store, date: LocalDate): List<LocalTime?>? = when (val source = of(s)) {
        ONLINE -> table(s, source)?.takeIf { it.key == key(s) }?.days?.get(date.toString())
        FILE -> table(s, source)?.days?.get(date.toString())
        else -> null
    }

    /** [ours] with the times of the table in their places. */
    fun join(ours: List<ZonedDateTime>, table: List<LocalTime?>, date: LocalDate, zone: ZoneId, adjust: (Prayer) -> Int): List<ZonedDateTime> = Prayer.entries.map { p ->
        val t = table.getOrNull(p.ordinal) ?: return@map ours[p.ordinal]
        // In a northern summer isha can fall after midnight.
        val day = if (p == Prayer.ISHA && t.hour < 6) date.plusDays(1) else date
        day.atTime(t).atZone(zone).plusMinutes(adjust(p).toLong())
    }

    // ---------- Online ----------

    private fun rounded(v: Double) = String.format(Locale.ROOT, "%.2f", v)

    private fun key(s: Store) = s.city.let { c -> listOf(rounded(c.lat), rounded(c.lng), c.zone, s.method.online, s.school.ordinal, if (s.method == Method.CUSTOM) s.rule.sign else "").joinToString("|") }

    /** They have the days that are needed next. */
    fun fresh(s: Store) = table(s, ONLINE)?.let { it.key == key(s) && it.days.containsKey(s.today().toString()) && it.days.containsKey(s.today().plusDays(AHEAD).toString()) } ?: false

    private fun address(s: Store, month: LocalDate): String {
        val c = s.city
        val own = s.rule.let { "${it.fajr},null,${it.ishaAngle ?: "${it.ishaAfter.first} min"}" }
        // A place rounded to about a kilometre, and nothing about the person or the phone.
        return "https://api.aladhan.com/v1/calendar/${month.year}/${month.monthValue}?latitude=${rounded(c.lat)}&longitude=${rounded(c.lng)}&method=${s.method.online}&school=${s.school.ordinal}&timezonestring=${Uri.encode(c.zone)}" +
            if (s.method == Method.CUSTOM) "&methodSettings=${Uri.encode(own)}" else ""
    }

    private fun read(address: String): String {
        val c = URL(address).openConnection() as HttpsURLConnection
        try {
            c.connectTimeout = 15_000
            c.readTimeout = 20_000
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
        } finally { c.disconnect() }
    }

    private val NAMES = listOf("Fajr", "Sunrise", "Dhuhr", "Asr", "Maghrib", "Isha")

    /** A month as the service sends it. */
    fun month(json: String): Map<String, List<LocalTime?>> {
        val data = JSONObject(json).getJSONArray("data")
        return (0 until data.length()).associate { i ->
            val day = data.getJSONObject(i)
            val (d, m, y) = day.getJSONObject("date").getJSONObject("gregorian").getString("date").split('-').map { it.toInt() }
            val t = day.getJSONObject("timings")
            LocalDate.of(y, m, d).toString() to NAMES.map { LocalTime.parse(t.getString(it).take(5)) }
        }
    }

    /** Fetches this month and the next. Not on the main thread. */
    fun fetch(s: Store): Boolean = runCatching {
        val key = key(s)
        val now = s.today()
        val days = HashMap<String, List<LocalTime?>>()
        for (m in 0L..1L) days += month(read(address(s, now.withDayOfMonth(1).plusMonths(m))))
        check(days.size >= 56 && days.containsKey(now.toString()))
        // Changed while it was on its way: then this one is of no use.
        if (key == key(s)) keep(s, ONLINE, Table(key, days))
    }.onFailure { android.util.Log.w("FlixTimes", "not fetched: ${it.javaClass.simpleName}") }.isSuccess

    /** Sees to it that the days ahead are there, when that is what the person wants. */
    fun plan(s: Store) = runCatching {
        if (of(s) == FILE) ending(s)
        val jobs = s.context.getSystemService(JobScheduler::class.java)
        if (of(s) != ONLINE || fresh(s)) { if (jobs.getPendingJob(JOB) != null) jobs.cancel(JOB); return@runCatching }
        if (jobs.getPendingJob(JOB) == null) jobs.schedule(JobInfo.Builder(JOB, ComponentName(s.context, TimesJob::class.java))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setBackoffCriteria(30 * 60_000L, JobInfo.BACKOFF_POLICY_EXPONENTIAL).build())
    }

    // ---------- A timetable of one's own ----------

    /** Says once that the timetable has come to its last day. */
    private fun ending(s: Store) {
        val last = table(s, FILE)?.last ?: return
        if (last > s.today().toString() || s.string("times_ended", "") == last) return
        s.set("times_ended", last)
        Alerts.show(s.context, 10, Alerts.builder(s.context, "update", s.tr("انتهى جدول مسجدك", "Your mosque's timetable has ended"),
            s.tr("آخر يوم فيه $last. المس لإضافة الجديد، وحتى ذلك الحين يحسب الهاتف المواقيت.", "Its last day is $last. Touch to add the new one; until then the phone works the times out."), "sources").build())
    }

    private val ISO = Regex("""(?<!\d)(\d{4})[-./](\d{1,2})[-./](\d{1,2})(?!\d)""")
    private val DAY = Regex("""(?<!\d)(\d{1,2})([./-])(\d{1,2})(?:\2(\d{4}|\d{2}))?(?![\d:])""")
    private val TIME = Regex("""(?<!\d)(\d{1,2})[:.](\d{2})(?::\d{2})?(?!\d)\s*([AaPp][Mm])?""")

    /** What was read, and how many lines with a date made no sense. */
    class Read(val days: Map<String, List<LocalTime?>>, val odd: Int, val wide: Boolean) {
        /** Enough of it made sense to go by it. */
        val good get() = days.isNotEmpty() && odd <= days.size / 5
    }

    /**
     * One day a line: the date, then fajr, sunrise, dhuhr, asr, maghrib and isha, or those without sunrise; whatever stands between
     * them. A date without a year is of [year].
     */
    fun parse(text: String, year: Int): Read {
        val western = text.map { if (it in '٠'..'٩') '0' + (it - '٠') else it }.joinToString("")
        val lines = western.lines().filter { it.any(Char::isDigit) }
        // 12/31 can only be a month first; then all of them are.
        val monthFirst = lines.any { l -> ISO.find(l) == null && DAY.find(l)?.let { it.groupValues[3].toInt() > 12 } == true }
        val days = LinkedHashMap<String, List<LocalTime?>>()
        var odd = 0
        var wide = false
        for (l in lines) {
            val iso = ISO.find(l)
            val any = iso ?: DAY.find(l) ?: continue
            val date = runCatching {
                val v = any.groupValues
                if (iso != null) LocalDate.of(v[1].toInt(), v[2].toInt(), v[3].toInt())
                else LocalDate.of(v[4].toIntOrNull()?.let { if (it < 100) 2000 + it else it } ?: year, v[if (monthFirst) 1 else 3].toInt(), v[if (monthFirst) 3 else 1].toInt())
            }.getOrNull()
            val found = TIME.findAll(l.removeRange(any.range)).toList()
            if (found.isEmpty()) continue
            if (found.size > 6) wide = true
            val minutes = found.mapNotNull { m -> (m.groupValues[1].toInt() % 24 * 60 + m.groupValues[2].toInt()).takeIf { m.groupValues[2].toInt() < 60 }?.let { t ->
                when (m.groupValues[3].lowercase()) { "pm" -> if (t < 720) t + 720 else t; "am" -> if (t >= 720) t - 720 else t; else -> t } } }
            if (date == null || minutes.size !in 5..6) { odd++; continue }
            // Written with twelve hours: from noon on they would seem to go backwards.
            val t = minutes.toMutableList()
            for (i in 1 until t.size) if (t[i] < t[i - 1] && t[i] < 720 && t[i] + 720 > t[i - 1] && i < t.size - 1) t[i] += 720
            val end = t.last().let { if (it < t[t.size - 2] && it in 360 until 720) it + 720 else it }
            t[t.size - 1] = end
            val fine = (1 until t.size - 1).all { t[it] > t[it - 1] } && (end > t[t.size - 2] || end < 6 * 60)
            if (!fine) { odd++; continue }
            val all = t.map { LocalTime.of(it / 60 % 24, it % 60) }
            days[date.toString()] = if (all.size == 6) all else listOf(all[0], null) + all.drop(1)
        }
        return Read(days, odd, wide)
    }

    /** Takes the timetable in, if it is a good one; else the one there was stays. Null when the file cannot be read at all. */
    fun take(c: Context, s: Store, from: Uri): Read? = runCatching {
        val bytes = c.contentResolver.openInputStream(from)!!.use { i -> i.readNBytes(1 shl 20) }
        val text = String(bytes, Charsets.UTF_8).let { if ('\uFFFD' in it) String(bytes, Charsets.ISO_8859_1) else it }
        parse(text, s.today().year)
    }.getOrNull()?.also { if (it.good) keep(s, FILE, Table("own", it.days)) }
}

/** Fetches the coming weeks once there is a network. */
class TimesJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        val s = Store(this)
        if (Sources.of(s) != Sources.ONLINE) return false
        Thread {
            val fine = Sources.fetch(s)
            if (fine) Alerts.schedule(applicationContext)
            jobFinished(params, !fine)
        }.start()
        return true
    }

    override fun onStopJob(params: JobParameters) = true
}
