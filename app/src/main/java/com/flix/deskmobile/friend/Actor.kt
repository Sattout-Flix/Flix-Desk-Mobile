package com.flix.deskmobile.friend

import android.media.AudioManager
import android.os.BatteryManager
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import com.flix.deskmobile.Store
import com.flix.deskmobile.notch.Forecast
import com.flix.deskmobile.notch.SkyKind
import java.time.Duration
import java.time.LocalTime
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random

/** One frame of what it does: which picture, and where its feet are then, in pixels of the screen. After it nothing happens for [wait] milliseconds. */
class Cue(val clip: Clip, val i: Int, val x: Float, val y: Float, val held: Boolean = false, val words: Words? = null, val wait: Long = 0)

/** Where it lives. */
interface Stage {
    val store: Store
    /** Pixels of the screen for one of its own lengths. */
    val unit: Float
    /** How wide the screen is; how far its feet go to the sides by themselves, and how low they are. */
    val wide: Float
    val from: Float
    val to: Float
    val floor: Float
    /** What carries it down, by its name, if it may come down like that. */
    val chute: String?
    /** Power is saved: whatever it was told, it keeps quiet. */
    val saves: Boolean get() = false
    /** False when it should go. */
    fun stays(): Boolean
    /** What it should write now, if anything. */
    fun paper(): Words?
    fun show(shot: Shot)
    /** The sheet is on the glass now; its middle, in pixels of the screen, and how wide it is. */
    fun pinned(words: Words, x: Float, y: Float, wide: Float)
    /** It has walked out of sight. */
    fun gone()
}

/** What it may do by itself, each with its setting, and the names of that. */
val FRIEND_DOES = listOf(
    Triple("walk", "يتمشّى", "Walk about"), Triple("sleep", "ينام", "Sleep"), Triple("dream", "يحلم", "Dream"), Triple("dance", "يرقص مع الموسيقى", "Dance to music"),
    Triple("think", "يفكّر ويتمنّى", "Think and wish"), Triple("paper", "يلعب بالورق", "Play with paper"), Triple("tricks", "حركات وشقلبات", "Tricks and flips"),
)

/**
 * Mishmish itself: decides what it does and says which picture comes when, much as the one on the computer. Only one
 * picture is read ahead, on a thread of its own, and nothing at all happens while it is stopped or holds still. What it
 * does for the first time is drawn before, a little at a time, while it does something else.
 */
class Actor(private val pack: Pack, private val stage: Stage) {
    private val main = Handler(Looper.getMainLooper())
    private val thread = HandlerThread("mishmish", Process.THREAD_PRIORITY_DISPLAY).apply { start() }
    private val worker = Handler(thread.looper)
    private val shots = Array(3) { Shot() }
    private var turn = 0
    @Volatile private var due = 0L
    /** What is read and waits for its time. */
    private var ready: Runnable? = null
    /** Counts up with every stop, so nothing of before comes through. */
    private var run = 0
    private var going = false

    private var script: Iterator<Cue> = emptyList<Cue>().iterator()
    private var x = 0f
    private var y = 0f
    private var asked: String? = null
    /** It has just been walking, has shown that, and will do this as soon as it is drawn. */
    private var walked = false
    private var showed = ""
    private var later: Wish? = null
    private var patience = 0
    private var touches = ArrayDeque<Long>()

    private val unit get() = stage.unit
    private val store get() = stage.store
    private fun does(what: String) = store.bool("friend_does_$what", true)

    /** Comes in from the side; [greets] when it was just switched on. */
    fun come(greets: Boolean) {
        val middle = (stage.from + stage.to) / 2
        // From the side that is nearer to where it stays, if one is.
        val left = if (abs(middle - stage.wide / 2) < 30 * unit) Random.nextBoolean() else middle < stage.wide / 2
        x = if (left) -60 * unit else stage.wide + 60 * unit
        y = stage.floor
        asked = null
        begin(iterator {
            val room = stage.to - stage.from
            walk(if (left) stage.from + room * between(0.12f, 0.45f) else stage.to - room * between(0.12f, 0.45f))
            if (greets && need("wave")) play("wave")
            live()
        })
    }

    /** Stands there already: for a phone on which nothing should move. */
    fun appear(at: Float) {
        x = at; asked = null
        begin(iterator {
            while (stage.stays()) {
                y = stage.floor
                asked = null
                stage.paper()?.let { stage.pinned(it, x, y - 40 * unit, 0.52f * SHEET * unit) }
                yield(Cue(pack["stand"], 0, x, y, wait = 30_000))
            }
        })
    }

    /** "touch", "note", "leave", or something it can do by its name. */
    fun ask(what: String) {
        asked = what
        // It may hold still for a while: not now.
        due = minOf(due, SystemClock.uptimeMillis())
        ready?.let { main.removeCallbacks(it); it.run() }
    }

    fun stop() { run++; going = false; ready = null; main.removeCallbacksAndMessages(null) }

    fun resume() { if (going) return; going = true; due = 0; next() }

    fun end() { stop(); thread.quitSafely() }

    private fun begin(what: Iterator<Cue>) { stop(); script = what; resume() }

    private fun next() {
        val mine = run
        if (!script.hasNext()) { stop(); stage.gone(); return }
        val cue = script.next()
        val shot = shots[turn++ % shots.size]
        due = maxOf(due + (1000 / cue.clip.fps).toLong(), SystemClock.uptimeMillis())
        worker.post {
            shot.read(pack, cue)
            main.post {
                if (mine != run) return@post
                val show = Runnable { ready = null; stage.show(shot); due = maxOf(due, SystemClock.uptimeMillis() - 100) + cue.wait; next() }
                ready = show
                main.postAtTime(show, due)
            }
        }
    }

    // In somebody's hand.

    fun grab() {
        asked = null
        carry(true)
        begin(iterator { val c = pack["held"]; while (true) { for (i in 0 until c.n) yield(Cue(c, i, 0f, 0f, held = true)); for (i in c.n - 2 downTo 1) yield(Cue(c, i, 0f, 0f, held = true)) } })
    }

    /** What will carry it down the next time: drawn long before, so it is there when it falls. */
    private var carrier: String? = null

    private fun carry(soon: Boolean) {
        val kind = stage.chute?.let { carrier ?: it }
        if (kind != null && (soon || carrier == null)) { pack.make(listOf("fall_$kind"), soon); pack.make(listOf("high_$kind"), false) }
        carrier = kind
    }

    /** Let go with its feet at [x], [y]. */
    fun drop(x: Float, y: Float) {
        this.x = x.coerceIn(EDGE * unit, maxOf(EDGE * unit, stage.wide - EDGE * unit))
        this.y = minOf(y, stage.floor)
        begin(iterator { fall(); rest("stand", between(3f, 7f)); live() })
    }

    private suspend fun SequenceScope<Cue>.fall() {
        val high = (stage.floor - y) / unit
        val carried = carrier?.let { listOf("fall_$it", "high_$it") }?.let { if (high < 640) it else it.reversed() }?.firstOrNull { pack.has(listOf(it)) }
        carrier = null
        val name = if (high >= 250 && carried != null) carried else "drop"
        if (high > 1.5f) { note("flying"); play(name, by = high / pack[name].dy.sum()) }
        y = stage.floor
    }

    // What it does by itself.

    private fun between(a: Float, b: Float) = a + (b - a) * Random.nextFloat()

    private suspend fun SequenceScope<Cue>.cue(c: Clip, i: Int, by: Float = 1f, words: Words? = null) {
        x += c.dx[i] * unit
        y = minOf(y + c.dy[i] * unit * by, stage.floor)
        yield(Cue(c, i, x, y, words = words))
    }

    private suspend fun SequenceScope<Cue>.play(name: String, by: Float = 1f) {
        val c = pack[name]
        for (i in 0 until c.n) cue(c, i, by)
    }

    /** Sixteen beats, or until somebody wants something else. */
    private suspend fun SequenceScope<Cue>.dance() { val c = pack["dance"]; for (i in 0 until c.n) { if (asked != null) return; cue(c, i) } }

    /** One breath after the other and, between them, nothing at all, until somebody wants something. */
    private suspend fun SequenceScope<Cue>.rest(name: String, seconds: Float, still: ClosedFloatingPointRange<Float> = 1.5f..5f) {
        val c = pack[name]
        var left = seconds
        while (true) {
            for (i in 0 until c.n) { if (asked != null) return; cue(c, i) }
            left -= c.n / c.fps
            if (left <= 0 || asked != null) return
            val pause = between(still.start, still.endInclusive)
            yield(Cue(c, 0, x, y, wait = (pause * 1000).toLong()))
            left -= pause
        }
    }

    /** Somebody waits for that: it stands there until it is drawn, but not for ever. */
    private suspend fun SequenceScope<Cue>.need(vararg names: String): Boolean {
        val all = names.asList()
        if (pack.has(all)) return true
        pack.make(all, true)
        val ends = SystemClock.uptimeMillis() + 12_000
        while (!pack.has(all) && SystemClock.uptimeMillis() < ends) yield(Cue(pack["stand"], 0, x, y, wait = 60))
        return pack.has(all)
    }

    private suspend fun SequenceScope<Cue>.walk(goal: Float) {
        val way = if (goal > x) "r" else "l"
        val step = abs(pack["walk_$way"].dx.sum()) * unit
        val ends = abs(pack["start_$way"].dx.sum() + pack["stop_$way"].dx.sum()) * unit
        val steps = ((abs(goal - x) - ends) / step).roundToInt()
        if (steps < 1) return
        play("start_$way")
        for (n in 0 until steps) { play("walk_$way"); if (asked != null && asked != "leave" && x in stage.from..stage.to) break }
        play("stop_$way")
    }

    private suspend fun SequenceScope<Cue>.live() {
        pack.make(OFTEN, false)
        while (true) {
            // The phone may have been turned meanwhile, or somebody wants it somewhere else.
            y = stage.floor
            carry(false)
            val want = asked
            asked = null
            if (want == "leave" || !stage.stays()) return walk(if (x < stage.wide / 2) -70 * unit else stage.wide + 70 * unit)
            val words = if (want == "note" || want == null) stage.paper() else null
            when {
                words != null -> write(words)
                want == "touch" -> touched()
                want != null -> obey(want)
                else -> something()
            }
            if (asked == null) rest("stand", between(3f, 9f) * calm)
        }
    }

    private val mood get() = if (stage.saves) 0 else store.int("friend_lively", 1)

    /** From 0.6 for a lively one to 1.7 for a quiet one. */
    private val calm get() = when (mood) { 0 -> 1.7f; 1 -> 1f; else -> 0.6f }

    private suspend fun SequenceScope<Cue>.touched() {
        val now = SystemClock.uptimeMillis()
        touches.addLast(now)
        while (touches.first() < now - 15_000) touches.removeFirst()
        note("heart")
        if (touches.size > 5) { touches.clear(); if (need("sulk")) play("sulk"); return }
        val all = TOUCHED.filter { it != showed }
        val name = all.filter { pack.has(listOf(it)) }.randomOrNull() ?: "wave"
        pack.make(listOf(all.random()), false)
        if (need(name)) { showed = name; play(name) }
        Needs(store).did("touch")
    }

    private suspend fun SequenceScope<Cue>.obey(what: String) {
        when (what) {
            "sleep" -> { if (need("lie_down", "sleep", "wake")) sleep(90f) }
            "dance" -> if (need("dance")) dance()
            // From above the screen, to see how it comes down.
            "fly" -> stage.chute?.let { kind -> if (need("fall_$kind")) { y = stage.floor - 420 * unit; play("fall_$kind"); y = stage.floor } }
            "wash", "trim" -> if (need(what, "shake")) { play(what); play("shake"); Needs(store).did(what) }
            else -> if (need(what)) {
                aside(what)
                play(what)
                if (what.startsWith("eat_")) note(what.drop(4)) else if (what == "ball") note("ball")
                Needs(store).did(what)
            }
        }
    }

    /** Whether there is room for all of that on the screen. */
    private fun fits(name: String): Boolean {
        var (at, least, most) = Triple(0f, 0f, 0f)
        for (d in pack[name].dx) { at += d; least = minOf(least, at); most = maxOf(most, at) }
        return x + least * unit >= EDGE * unit && x + most * unit <= stage.wide - EDGE * unit
    }

    private suspend fun SequenceScope<Cue>.aside(name: String) {
        if (fits(name)) return
        val way = pack[name].dx.sum() * unit
        walk(if (way > 0) stage.wide - EDGE * unit - way - 10 * unit else EDGE * unit - way + 10 * unit)
    }

    private class Wish(val weight: Float, val clips: List<String>, val act: suspend SequenceScope<Cue>.() -> Unit)

    private fun pick(all: List<Wish>): Wish {
        var left = Random.nextFloat() * all.sumOf { it.weight.toDouble() }.toFloat()
        return all.firstOrNull { left -= it.weight; left <= 0 } ?: all.last()
    }

    /** What the computer's one would do now, and how likely each of it is. */
    private fun wishes(): List<Wish> {
        val n = Needs(store)
        val lively = when (mood) { 0 -> 0.15f; 1 -> 0.45f; else -> 0.9f }
        val night = LocalTime.now().hour.let { it >= 23 || it < 6 }
        val walks = does("walk")
        val go = (1 - 0.6f * n.old) * (0.25f + 1.5f * lively) * (0.4f + 0.6f * n.energy) * (0.6f + 0.4f * n.joy)
        val rest = (2.4f - 1.9f * lively) * (1 + 0.8f * n.old)
        val all = ArrayList<Wish>()
        fun add(weight: Float, vararg clips: String, act: suspend SequenceScope<Cue>.() -> Unit) { if (weight > 0) all += Wish(weight, clips.asList(), act) }
        fun show(weight: Float, name: String) { if (name != showed) add(weight, name) { if (fits(name)) { showed = name; play(name); Needs(store).did(name) } } }

        add(3.4f * rest, "sit_down", "sit", "get_up") { play("sit_down"); rest("sit", between(20f, 70f) * calm); play("get_up") }
        add(1.0f * rest, "stand") { rest("stand", between(6f, 16f) * calm) }
        if (walks && !walked) add(3.2f * go, "stand") { stroll() }
        show(0.8f, "look"); show(0.3f, "stretch")
        show(if (n.clean < 0.4f) 1.4f else 0.2f, "scratch")
        show(if (n.energy < 0.35f) 0.9f else 0.35f * n.old, "yawn")
        show(0.9f * n.old, "ache")
        show(if (n.joy > 0.75f) 0.4f * go * (1 - n.old) else 0f, "hop")
        show(if (n.hair > 0.4f) 1.3f * n.hair else 0f, "blow")
        show(if (n.clean < 0.7f) 0.7f else 0.25f, "groom")
        show(if (n.clean < 0.5f) 1f else 0f, "dust")
        show(if (n.joy > 0.5f) 0.25f else 0f, "peekaboo"); show(if (n.joy > 0.5f) 0.2f else 0f, "bubbles"); show(if (n.joy > 0.6f) 0.2f else 0f, "wave")
        show(if (n.food > 0.6f) 0.18f else 0f, "drum")
        show(if (night) 0f else 0.22f, "butterfly")
        if (does("tricks") && n.joy > 0.55f && n.energy > 0.3f) {
            for (name in listOf("bow", "clap", "spin", "flip", "kiss")) show(0.08f * go, name)
            for (name in listOf("joy", "whirl", "pushUps", "moonwalk", "balance", "juggle", "sneeze")) show(0.13f * go, name)
            for (name in listOf("front", "back", "wheel", "roll")) {
                // It does not always work.
                val lands = if (Random.nextFloat() < 0.72f - 0.25f * n.old) "feet" else listOf("seat", "belly", "head").random()
                show(0.18f * go * (1 - 0.9f * n.old), "${name}_$lands")
            }
        }
        if (does("paper")) {
            val one = PAPERS.filter { it != folded && (it != "hat" || !hatted) }.random()
            add(0.45f, "rummage", "fold_$one") { folded = one; play("rummage"); play("fold_$one"); Needs(store).did("fold") }
        }
        if (does("think")) thought(n, night).let { (weight, what) -> add(weight, "think_$what") { play("think_$what"); thinks = SystemClock.elapsedRealtime() } }
        if (does("sleep") && n.energy < if (night) 0.75f else 0.22f) add(6f, "lie_down", "sleep", "wake") { sleep(if (night) 300f else 150f) }
        if (does("dance") && store.context.getSystemService(AudioManager::class.java).isMusicActive) { note("music"); add(5f + 6f * lively, "dance") { dance(); Needs(store).did("dance") } }
        if (Forecast.on(store) && Forecast.now(store)?.sky == SkyKind.SNOW) { show(0.9f, "snow"); show(0.6f, "shiver"); show(0.5f, "fire") }
        return all
    }

    private val hatted by lazy { friendDress(store).at("clothes.hat.kind").let { it != null && it != "none" } }

    private suspend fun SequenceScope<Cue>.something() {
        if (x !in stage.from - unit..stage.to + unit) return stroll()
        val all = wishes()
        var wish = later?.takeIf { pack.has(it.clips) }
        if (wish != null || ++patience > 8) { later = null; patience = 0 }
        if (wish == null) {
            wish = pick(all)
            if (!pack.has(wish.clips)) {
                if (later == null) { later = wish; pack.make(wish.clips, false) }
                wish = pick(all.filter { pack.has(it.clips) })
            }
        }
        walked = false
        val act = wish.act
        act()
    }

    /** Not only a step or two, and away from the end it is at. */
    private suspend fun SequenceScope<Cue>.stroll() {
        val room = stage.to - stage.from
        val far = room * between(0.22f, 0.7f)
        val right = if (x - stage.from < far) true else if (stage.to - x < far) false else Random.nextBoolean()
        walk((if (right) maxOf(x, stage.from) + far else minOf(x, stage.to) - far).coerceIn(stage.from, stage.to))
        walked = true
    }

    /** It lies there and dreams now and then. */
    private suspend fun SequenceScope<Cue>.sleep(seconds: Float) {
        play("lie_down")
        val began = SystemClock.elapsedRealtime()
        var left = seconds
        while (left > 0 && asked == null && stage.stays()) {
            val part = between(20f, 45f)
            rest("sleep", part, 0.8f..3f)
            left -= part
            if (does("dream") && asked == null) {
                val dream = "dream_" + dream()
                if (pack.has(listOf(dream))) play(dream) else pack.make(listOf(dream), false)
            }
        }
        Needs(store).slept((SystemClock.elapsedRealtime() - began) / 1000f)
        play("wake")
        walked = false
    }

    /** What it would like, or what is on its mind. */
    private fun thought(n: Needs, night: Boolean): Pair<Float, String> {
        val since = (SystemClock.elapsedRealtime() - thinks) / 60_000f
        val short = listOfNotNull(if (n.food < 0.3f) "apricot" else null, if (n.clean < 0.3f) "bath" else null, if (n.hair > 0.7f) "scissors" else null, if (n.joy < 0.3f) "ball" else null)
        val battery = store.context.getSystemService(BatteryManager::class.java)
        val prays = runCatching { Duration.between(store.now(), store.next().second).toMinutes() }.getOrDefault(99)
        return when {
            prays in 0..12 && since > 6 -> 2.5f to "mosque"
            !battery.isCharging && battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) in 1..28 && since > 6 -> 2f to "battery"
            short.isNotEmpty() && since > 4 -> 1.6f to short.random()
            since > 9 -> 0.6f to if (night) "moon" else dream("sheep")
            else -> 0f to "stars"
        }
    }

    private suspend fun SequenceScope<Cue>.write(words: Words) {
        // All of the sheet has to be on the screen.
        val edge = 76 * unit
        val near = if (stage.wide < 2 * edge) x else x.coerceIn(edge, stage.wide - edge)
        if (abs(near - x) > 20 * unit) walk(near)
        if (y > 150 * unit && need("note")) {
            val c = pack["note"]
            val sheet = c.sheet!!
            for (i in 0 until c.n) {
                if (sheet.t[i] >= HANGS) break
                if (words.uses(sheet.row[i])) cue(c, i, words = words)
            }
        }
        stage.pinned(words, x, y - 40 * unit, 0.52f * SHEET * unit)
    }

    companion object {
        /** When the sheet stays on the glass without its hands. */
        private const val HANGS = 12.95f
        /** How near to the edge of the screen its feet may be, in its own lengths. */
        const val EDGE = 46f
        private val OFTEN = listOf("sit_down", "sit", "get_up", "wave", "look")
        private val TOUCHED = listOf("wave", "hop", "laugh", "love", "spin", "flip", "peekaboo", "kiss", "clap", "joy")
        private val PAPERS = listOf("plane", "flower", "boat", "hat", "bird", "heart")

        private var folded = ""
        private var thinks = 0L

        /** What its day was like: it dreams of that. */
        private val day = HashMap<String, Int>()
        private fun note(what: String) { day.merge(what, 1) { a, b -> minOf(a + b, 5) } }
        private fun dream(not: String? = null): String {
            val all = (listOf("stars", "sheep") + day.flatMap { (what, times) -> List(1 + times) { what } }).filter { it != not }
            return all.random()
        }
    }
}
