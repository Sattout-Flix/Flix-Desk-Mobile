package com.flix.deskmobile.friend

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Handler
import android.os.Looper
import android.os.Process
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.PriorityBlockingQueue
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlin.math.max

/** Pictures of the same clip with its feet at [x], [y]. [frames] has four numbers for each: its corner, where it begins in the file, how long it is. */
class Layer(val w: Int, val h: Int, val x: Float, val y: Float, val frames: IntArray)

/** Where the yellow sheet is while it writes, in its own lengths from between its feet, and which line the pencil is on. */
class Sheet(val t: FloatArray, val x: FloatArray, val y: FloatArray, val by: FloatArray, val turn: FloatArray, val row: FloatArray, val pencil: FloatArray)

/** Something it does. [dx] and [dy] are how far it goes with each frame, in its own lengths. [front] is what is before the words of the sheet. */
class Clip(val name: String, val fps: Float, val n: Int, val body: Layer, val front: Layer?, val dx: FloatArray, val dy: FloatArray, val sheet: Sheet?, private val data: ByteBuffer, private val base: Int, private val most: Int) {
    /** How much room it takes around its feet, in pixels of the pictures. */
    val room = listOfNotNull(body, front).map { Room(max(it.x, it.w - it.x), it.y, it.h - it.y) }.reduce(Room::with)

    /** Reads one picture into [plate], in the room the last one had. */
    fun read(layer: Layer, i: Int, plate: Plate) {
        val long = layer.frames[i * 4 + 3]
        plate.empty = long == 0
        if (long == 0) return
        if (plate.bytes.size < long) plate.bytes = ByteArray(long * 3 / 2)
        data.duplicate().apply { position(base + layer.frames[i * 4 + 2]) }.get(plate.bytes, 0, long)
        val into = plate.picture?.takeIf { it.allocationByteCount >= most * 4 } ?: Bitmap.createBitmap(most, 1, Bitmap.Config.ARGB_8888)
        val how = BitmapFactory.Options().apply { inMutable = true; inScaled = false; inBitmap = into }
        plate.picture = try { BitmapFactory.decodeByteArray(plate.bytes, 0, long, how) } catch (_: IllegalArgumentException) {
            BitmapFactory.decodeByteArray(plate.bytes, 0, long, how.apply { inBitmap = null })
        }
        plate.x = layer.frames[i * 4].toFloat()
        plate.y = layer.frames[i * 4 + 1].toFloat()
    }

    companion object {
        private fun numbers(a: JSONArray) = FloatArray(a.length()) { a.getDouble(it).toFloat() }

        private fun layer(a: JSONArray): Layer {
            val f = IntArray(a.length()) { a.getInt(it) }
            val seen = (f.indices step 6).filter { f[it + 3] > 0 }
            val (left, top) = (seen.minOfOrNull { f[it] } ?: 0) to (seen.minOfOrNull { f[it + 1] } ?: 0)
            val (right, bottom) = (seen.maxOfOrNull { f[it] + f[it + 4] } ?: 1) to (seen.maxOfOrNull { f[it + 1] + f[it + 5] } ?: 1)
            return Layer(right - left, bottom - top, -left.toFloat(), -top.toFloat(), IntArray(f.size / 6 * 4) { f[it / 4 * 6 + it % 4] })
        }

        /** The file begins with a list and has the pictures one after the other. */
        fun open(file: File): Clip = FileInputStream(file).use { stream ->
            val data = stream.channel.map(FileChannel.MapMode.READ_ONLY, 0, file.length())
            val long = data.getInt(0)
            val o = JSONObject(String(ByteArray(long).also { data.duplicate().apply { position(4) }.get(it) }))
            fun list(key: String) = numbers(o.getJSONArray(key))
            val layers = o.getJSONArray("layers")
            val sizes = (0 until layers.length()).flatMap { l -> layers.getJSONArray(l).let { a -> (0 until a.length() step 6).map { a.getInt(it + 4) * a.getInt(it + 5) } } }
            Clip(file.name, o.getDouble("fps").toFloat(), o.getInt("n"), layer(layers.getJSONArray(0)), if (layers.length() > 1) layer(layers.getJSONArray(1)) else null, list("dx"), list("dy"),
                if (o.has("row")) Sheet(list("t"), list("sx"), list("sy"), list("by"), list("turn"), list("row"), list("px")) else null, data, 4 + long, max(1, sizes.max()))
        }
    }
}

/** How much room something takes around its feet. */
data class Room(val half: Float, val up: Float, val down: Float) {
    fun with(o: Room) = Room(max(half, o.half), max(up, o.up), max(down, o.down))
}

/**
 * All it can do in one of its looks, [fine] pixels being one of its own lengths: it is about 104 of them high. The
 * phone draws each clip once, when it is needed for the first time, and keeps the pictures. From then on they are only
 * shown, which takes next to nothing.
 */
class Pack private constructor(private val folder: File, private val look: ByteArray, val fine: Float) {
    private val clips = ConcurrentHashMap<String, Clip>()
    private val asked = ConcurrentHashMap<String, Boolean>()
    @Volatile private var over = false

    fun has(names: Collection<String>) = names.all { clips.containsKey(it) }
    operator fun get(name: String) = clips.getValue(name)

    /** Enough for nearly all of it, so its window rarely changes its size. */
    val usual by lazy { listOf("stand", "walk_l", "walk_r").map { this[it].room }.reduce(Room::with) }

    /** Has them drawn, or read if they were drawn before. [soon] is for what somebody waits for. */
    fun make(names: Collection<String>, soon: Boolean) {
        val new = names.filter { !clips.containsKey(it) && (asked.put(it, soon) != soon || soon) }
        if (new.isEmpty() || over) return
        jobs.add(Job(this, new, if (soon) 0 else 1, count.incrementAndGet()))
        work()
    }

    /** Nobody looks at it any more. */
    fun end() { over = true }

    private fun make(name: String, soon: Boolean) {
        if (over || clips.containsKey(name)) return
        val file = File(folder, name)
        val clip = runCatching { if (file.exists()) Clip.open(file) else null }.getOrNull() ?: runCatching { film(name, if (soon) 4 else 2, soon); Clip.open(file) }.getOrNull()
        if (clip != null) clips[name] = clip else asked.remove(name)
    }

    private class Frame(val x: Int, val y: Int, val w: Int, val h: Int, val bytes: ByteArray)

    /** Several hands take the pictures, each with a studio of its own. */
    private fun film(name: String, hands: Int, soon: Boolean) {
        val told = arrayOfNulls<JSONObject>(1)
        val next = AtomicInteger()
        val broken = AtomicBoolean()
        val frames = ConcurrentHashMap<Int, Frame>()
        fun hand(first: Boolean, ready: () -> Unit) {
            val studio = Studio.open(look, fine)
            try {
                val text = if (studio == 0L) null else Studio.clip(studio, name.toByteArray())
                if (text == null) { broken.set(true); ready(); return }
                if (first) told[0] = JSONObject(String(text))
                ready()
                val o = told[0]!!
                val (n, layers) = o.getInt("n") to if (o.has("row")) 2 else 1
                var room = ByteBuffer.allocateDirect(1 shl 21).order(ByteOrder.nativeOrder())
                while (!broken.get() && !over) {
                    val i = next.getAndIncrement()
                    if (i >= n * layers) break
                    val layer = if (layers == 1) 0 else 1 + i / n
                    var long = Studio.picture(studio, i % n, layer, room)
                    if (long < 0) { room = ByteBuffer.allocateDirect(-long).order(ByteOrder.nativeOrder()); long = Studio.picture(studio, i % n, layer, room) }
                    if (long <= 16) continue
                    room.clear()
                    val (x, y) = room.getInt() to room.getInt()
                    val (w, h) = room.getInt() to room.getInt()
                    room.limit(long)
                    val picture = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    picture.copyPixelsFromBuffer(room.slice())
                    val out = ByteArrayOutputStream(16_384)
                    picture.compress(Bitmap.CompressFormat.WEBP_LOSSY, 82, out)
                    picture.recycle()
                    frames[i] = Frame(x, y, w, h, out.toByteArray())
                }
            } catch (_: Throwable) { broken.set(true) } finally { Studio.close(studio) }
        }
        // The first one says what there is to do, and then the others help.
        val helpers = ArrayList<Thread>()
        hand(true) {
            if (!broken.get()) repeat(hands - 1) { helpers += thread(name = "mishmish-hand", priority = if (soon) Thread.NORM_PRIORITY else Thread.MIN_PRIORITY) { hand(false) {} } }
        }
        helpers.forEach { it.join() }
        val o = told[0]
        check(!broken.get() && !over && o != null)
        val n = o.getInt("n")
        val layers = JSONArray()
        var at = 0
        val order = ArrayList<Frame>()
        for (l in 0 until if (o.has("row")) 2 else 1) {
            val list = JSONArray()
            for (i in 0 until n) {
                val f = frames[l * n + i]
                for (k in if (f == null) intArrayOf(0, 0, 0, 0, 0, 0) else intArrayOf(f.x, f.y, at, f.bytes.size, f.w, f.h)) list.put(k)
                if (f != null) { at += f.bytes.size; order += f }
            }
            layers.put(list)
        }
        val head = o.put("layers", layers).toString().toByteArray()
        folder.mkdirs()
        val new = File(folder, "$name.new")
        RandomAccessFile(new, "rw").use { file ->
            file.setLength(0)
            file.writeInt(head.size); file.write(head)
            file.write(ByteArrayOutputStream(at).also { all -> order.forEach { f -> all.write(f.bytes) } }.toByteArray())
        }
        check(new.renameTo(File(folder, name)))
    }

    private class Job(val pack: Pack, val names: List<String>, val late: Int, val n: Int) : Comparable<Job> { override fun compareTo(other: Job) = compareValuesBy(this, other, { it.late }, { it.n }) }

    companion object {
        /** Changes when the drawing does, so nothing old is shown. */
        private const val EDITION = 1
        /** What there has to be before it can come at all. */
        val FIRST = listOf("stand", "start_r", "walk_r", "stop_r", "start_l", "walk_l", "stop_l", "held", "drop")

        private val count = AtomicInteger()
        private val jobs = PriorityBlockingQueue<Job>()
        private val busy = AtomicBoolean()

        /** One after the other, and the thread goes when there is nothing left. */
        private fun work() {
            if (!busy.compareAndSet(false, true)) return
            thread(name = "mishmish-draw") {
                try {
                    while (true) {
                        val job = jobs.poll() ?: break
                        Process.setThreadPriority(if (job.late == 0) Process.THREAD_PRIORITY_DEFAULT else Process.THREAD_PRIORITY_BACKGROUND)
                        // What somebody waits for goes first, also in the middle of the rest.
                        job.pack.make(job.names.first(), job.late == 0)
                        if (job.names.size > 1) jobs.add(Job(job.pack, job.names.drop(1), job.late, job.n))
                    }
                } finally { busy.set(false) }
                if (jobs.isNotEmpty()) work()
            }
        }

        /** Calls [ready] on the main thread with one that has all of [FIRST], or with null if that can't be. */
        fun open(c: Context, look: ByteArray, fine: Float, soon: Boolean = true, ready: (Pack?) -> Unit): Pack? {
            val main = Handler(Looper.getMainLooper())
            if (!Studio.works) { main.post { ready(null) }; return null }
            val name = MessageDigest.getInstance("SHA-256").run { update("$EDITION $fine ".toByteArray()); digest(look) }.take(10).joinToString("") { "%02x".format(it) }
            val all = File(c.cacheDir, "mishmish")
            val pack = Pack(File(all, name), look, fine)
            pack.make(FIRST, soon)
            thread(name = "mishmish-wait") {
                var left = if (soon) 1200 else 12_000
                while (!pack.has(FIRST) && !pack.over && --left > 0) Thread.sleep(25)
                // Only the last few looks are kept.
                pack.folder.setLastModified(System.currentTimeMillis())
                all.listFiles().orEmpty().sortedByDescending { it.lastModified() }.drop(KEEPS).forEach { if (it != pack.folder) it.deleteRecursively() }
                if (!pack.over) main.post { ready(pack.takeIf { it.has(FIRST) }) }
            }
            return pack
        }

        private const val KEEPS = 3
    }
}

/** Room for one picture that is used again and again. */
class Plate {
    var picture: Bitmap? = null
    var bytes = ByteArray(0)
    var x = 0f
    var y = 0f
    var empty = true
}

/** One moment of it: the pictures, and where on the screen its feet are. */
class Shot {
    lateinit var clip: Clip
    var i = 0
    var x = 0f
    var y = 0f
    /** Held by a finger, which knows better where it is. */
    var held = false
    var words: Words? = null
    private var fine = 1f
    private val body = Plate()
    private val front = Plate()

    fun read(pack: Pack, cue: Cue) {
        clip = cue.clip; i = cue.i; x = cue.x; y = cue.y; held = cue.held; words = cue.words
        fine = pack.fine
        clip.read(clip.body, i, body)
        clip.front?.let { clip.read(it, i, front) }
    }

    /** With its feet at [x], [y], one of its own lengths being [unit] pixels. */
    fun draw(canvas: Canvas, x: Float, y: Float, unit: Float) {
        val before = canvas.save()
        canvas.translate(x, y)
        val scale = unit / fine
        if (scale !in 0.995f..1.005f) canvas.scale(scale, scale)
        put(canvas, body)
        val sheet = clip.sheet
        if (sheet != null) {
            words?.let {
                val at = canvas.save()
                canvas.translate(sheet.x[i] * fine, sheet.y[i] * fine)
                canvas.rotate(Math.toDegrees(sheet.turn[i].toDouble()).toFloat())
                canvas.scale(sheet.by[i] * fine, sheet.by[i] * fine)
                it.draw(canvas, sheet.t[i], sheet.row[i], sheet.pencil[i])
                canvas.restoreToCount(at)
            }
            put(canvas, front)
        }
        canvas.restoreToCount(before)
    }

    private fun put(canvas: Canvas, plate: Plate) { if (!plate.empty) plate.picture?.let { canvas.drawBitmap(it, plate.x, plate.y, SMOOTH) } }

    private companion object { val SMOOTH = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG) }
}
