package com.flix.deskmobile.friend

import android.content.SharedPreferences
import com.flix.deskmobile.Store
import java.time.LocalDate
import java.util.Locale
import kotlin.math.exp
import kotlin.math.roundToInt

/** How long and how dirty its fur is, and how old it is, each from 0 to 1 and in thirds: with every step it is drawn anew. */
data class Lived(val hair: Float, val dirt: Float, val old: Float) {
    companion object { val NEW = Lived(0f, 0f, 0f) }
    override fun toString() = "%.2f %.2f %.2f".format(Locale.ROOT, hair, dirt, old)
}

/**
 * How it is: as in the Windows program, from 0 to 1, and 1 is good. Nothing runs for this. It is reckoned from the time
 * that went by whenever somebody asks. It is never ill and it never dies.
 */
class Needs(private val s: Store) {
    var food = s.prefs.getFloat("friend_food", 0.8f); private set
    var energy = s.prefs.getFloat("friend_energy", 0.9f); private set
    var clean = s.prefs.getFloat("friend_clean", 1f); private set
    var joy = s.prefs.getFloat("friend_joy", 0.8f); private set
    /** How much its fur has grown since it was cut. */
    var hair = s.prefs.getFloat("friend_hair", 0f); private set
    private val born: Long
    private val today = LocalDate.now().toEpochDay()

    init {
        val now = System.currentTimeMillis()
        val at = s.prefs.getLong("friend_at", 0)
        val hours = if (at in 1..now) (now - at) / 3_600_000f else 0f
        food = sink(food, hours / 18, 0.15f)
        clean = sink(clean, hours / GROWS, 0.1f)
        hair = (hair + hours / GROWS).coerceAtMost(1f)
        // Alone it rests.
        if (hours > 0.15f) energy = up(energy, hours / 0.75f)
        // Its mood goes slowly to where the rest of it is.
        joy += (0.35f + 0.4f * minOf(food, clean, 0.8f) + 0.2f * energy - joy) * (1 - exp(-hours / 3))
        born = s.prefs.getLong("friend_born", 0).takeIf { it in 1..today } ?: today
    }

    /** Days with you, and the first is 1. */
    val age get() = (today - born).toInt() + 1
    /** 0 while it is young, and 1 after two weeks, if it may grow old at all. */
    val old get() = if (s.bool("friend_ages", true)) ((age - 5) / 10f).coerceIn(0f, 1f) else 0f
    val dirt get() = ((0.80f - clean) / 0.65f).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

    private fun sink(x: Float, by: Float, low: Float) = maxOf(x - by, minOf(x, low))
    private fun up(x: Float, by: Float) = (x + by).coerceIn(0f, 1f)

    /** It ate, was washed, had its fur cut, played, was stroked, or did something that makes tired. */
    fun did(what: String): Needs {
        when {
            what.startsWith("eat_") -> { food = up(food, 0.3f); joy = up(joy, 0.08f) }
            what == "wash" -> { clean = 1f; joy = up(joy, 0.05f) }
            what == "trim" -> { hair = 0f; joy = up(joy, 0.08f) }
            what == "ball" -> { joy = up(joy, 0.2f); energy = sink(energy, 0.04f, 0.05f) }
            what == "touch" -> joy = up(joy, 0.03f)
            else -> energy = sink(energy, 0.012f, 0.05f)
        }
        keep()
        return this
    }

    /** Three quarters of an hour of sleep are enough. */
    fun slept(seconds: Float) { energy = up(energy, seconds / 2700); keep() }

    fun keep() {
        val lived = lived().toString()
        s.prefs.edit().putFloat("friend_food", food).putFloat("friend_energy", energy).putFloat("friend_clean", clean).putFloat("friend_joy", joy).putFloat("friend_hair", hair)
            .putLong("friend_at", System.currentTimeMillis()).putLong("friend_born", born).apply { if (s.string("friend_lived", "") != lived) putString("friend_lived", lived) }.apply()
    }

    fun lived() = Lived(step(hair), step(dirt), step(old))
    private fun step(x: Float) = (x * 3).roundToInt() / 3f

    companion object {
        /** In so many hours its fur has grown as long, and is as dirty, as it gets. */
        private const val GROWS = 72f

        /** Its first day once more. */
        fun anew(s: Store) {
            val e: SharedPreferences.Editor = s.prefs.edit()
            for (key in listOf("friend_food", "friend_energy", "friend_clean", "friend_joy", "friend_hair", "friend_at", "friend_born")) e.remove(key)
            e.apply()
            Needs(s).keep()
        }
    }
}
