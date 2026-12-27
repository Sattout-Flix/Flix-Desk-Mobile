// Checks the qibla against api.aladhan.com and the pages of the mushaf that the khatma counts by.
import com.flix.deskmobile.qibla.Qibla
import com.flix.deskmobile.quran.Mushaf
import java.io.File
import java.net.URI

fun main(args: Array<String>) {
    val places = listOf(33.5138 to 36.2765, 31.9539 to 35.9106, 30.0444 to 31.2357, 51.5074 to -0.1278, 40.7128 to -74.006, -6.2088 to 106.8456)
    for ((lat, lng) in places) {
        val theirs = Regex("\"direction\":([0-9.]+)").find(URI("https://api.aladhan.com/v1/qibla/$lat/$lng").toURL().readText())!!.groupValues[1].toDouble()
        println("qibla %.4f,%.4f ours=%.2f aladhan=%.2f".format(lat, lng, Qibla.bearing(lat, lng), theirs))
        Thread.sleep(400)
    }
    // args: quran.txt and pages.txt
    val verses = File(args[0]).readLines().size
    val starts = File(args[1]).readLines().filter { it.isNotBlank() && it[0] != '#' }.map { it.trim().toInt() }.toIntArray()
    check(verses == Mushaf.WHOLE && starts.size == Mushaf.PAGES && starts[0] == 0 && starts.asList().zipWithNext().all { (a, b) -> a < b } && starts.last() < verses)
    // Every verse is on the page whose first verse is the last one not after it.
    for (v in 0 until verses) check(Mushaf.page(starts, v) == starts.count { it <= v }) { "verse $v" }
    check(Mushaf.page(starts, verses) == Mushaf.PAGES + 1)
    for (days in 1..700) Mushaf.rate(Mushaf.PAGES, days).let { r -> check(r * days >= Mushaf.PAGES && (r == 1 || (r - 1) * days < Mushaf.PAGES)) { "$days days" } }
    println("pages and khatma ok")
}
