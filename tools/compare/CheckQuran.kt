// Checks the qibla against api.aladhan.com and the khatma plan against the real text.
import com.flix.deskmobile.qibla.Qibla
import com.flix.deskmobile.quran.Khatma
import java.io.File
import java.net.URI

fun main(args: Array<String>) {
    val places = listOf(33.5138 to 36.2765, 31.9539 to 35.9106, 30.0444 to 31.2357, 51.5074 to -0.1278, 40.7128 to -74.006, -6.2088 to 106.8456)
    for ((lat, lng) in places) {
        val theirs = Regex("\"direction\":([0-9.]+)").find(URI("https://api.aladhan.com/v1/qibla/$lat/$lng").toURL().readText())!!.groupValues[1].toDouble()
        println("qibla %.4f,%.4f ours=%.2f aladhan=%.2f".format(lat, lng, Qibla.bearing(lat, lng), theirs))
        Thread.sleep(400)
    }
    val lengths = File(args[0]).readLines().map { it.length }.toIntArray()
    println("verses=${lengths.size}")
    for (days in listOf(7, 29, 30, 60, 365, 6236, 9000)) {
        for (from in listOf(0, 3000, 6235)) {
            val p = Khatma.plan(lengths, days, from)
            check(p.first().first == from && p.last().last == lengths.lastIndex) { "ends $days $from" }
            check(p.all { it.first <= it.last } && p.zipWithNext().all { (a, b) -> b.first == a.last + 1 }) { "gaps $days $from" }
        }
    }
    val month = Khatma.plan(lengths, 30).map { d -> (d.first..d.last).sumOf { lengths[it] } }
    println("khatma ok; 30 days: smallest=${month.min()} largest=${month.max()} letters")
}
