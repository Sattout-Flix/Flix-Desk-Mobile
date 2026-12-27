// Compares our prayer times with api.aladhan.com for a few cities and dates.
import com.flix.deskmobile.prayer.*
import java.net.URI
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs

private data class City(val name: String, val lat: Double, val lng: Double, val zone: String, val method: Method, val id: Int, val school: AsrSchool = AsrSchool.STANDARD)

fun main() {
    val cities = listOf(
        City("Makkah", 21.4225, 39.8262, "Asia/Riyadh", Method.MAKKAH, 4),
        City("Amman", 31.9539, 35.9106, "Asia/Amman", Method.JORDAN, 23),
        City("Damascus", 33.5138, 36.2765, "Asia/Damascus", Method.MWL, 3),
        City("Cairo", 30.0444, 31.2357, "Africa/Cairo", Method.EGYPT, 5),
        City("Dubai", 25.2048, 55.2708, "Asia/Dubai", Method.DUBAI, 16),
        City("Istanbul", 41.0082, 28.9784, "Europe/Istanbul", Method.TURKEY, 13),
        City("Karachi Hanafi", 24.8607, 67.0011, "Asia/Karachi", Method.KARACHI, 1, AsrSchool.HANAFI),
        City("London", 51.5074, -0.1278, "Europe/London", Method.MWL, 3),
        City("New York", 40.7128, -74.0060, "America/New_York", Method.ISNA, 2),
    )
    val dates = listOf("2026-03-01", "2026-06-21", "2026-09-23", "2026-12-25", "2027-02-15").map(LocalDate::parse)
    val names = listOf("Fajr", "Sunrise", "Dhuhr", "Asr", "Maghrib", "Isha")
    var total = 0
    var exact = 0
    var within1 = 0
    for (c in cities) {
        var worst = 0L
        var note = ""
        for (d in dates) {
            val day = d.format(DateTimeFormatter.ofPattern("dd-MM-yyyy"))
            val url = "https://api.aladhan.com/v1/timings/$day?latitude=${c.lat}&longitude=${c.lng}&method=${c.id}&school=${c.school.factor - 1}&iso8601=true&timezonestring=${c.zone}"
            val json = URI(url).toURL().readText()
            val ours = PrayerTimes.of(d, c.lat, c.lng, ZoneId.of(c.zone), c.method.rule, c.school)
            names.forEachIndexed { i, n ->
                val theirs = OffsetDateTime.parse(Regex("\"$n\":\"([^\" ]+)").find(json)!!.groupValues[1]).toInstant()
                val diff = (ours[i].toEpochSecond() - theirs.epochSecond) / 60
                total++
                if (diff == 0L) exact++
                if (abs(diff) <= 1) within1++
                if (abs(diff) > abs(worst)) { worst = diff; note = "$n $d" }
            }
            Thread.sleep(400)
        }
        println("%-16s %-8s worst %+d min %s".format(c.name, c.method, worst, note))
    }
    println("total=$total exact=$exact within1=$within1")
}
