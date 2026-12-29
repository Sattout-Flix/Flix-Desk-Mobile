package com.flix.deskmobile

import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageInstaller.SessionParams
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.flix.deskmobile.alerts.Alerts
import com.flix.deskmobile.ui.New
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** A version as its release tells of it: latest.json, written by tools/release.js. [must]: the oldest version that may still be used, if it says so. */
class Release(val version: String, val size: Long, val sha256: String, val must: String, private val news: JSONObject?) {
    fun news(s: Store): List<New> = New.all(version, news?.optJSONArray(s.tr("ar", "en")) ?: JSONArray())
}

/**
 * New versions, from the app's releases on GitHub, as in the Windows program: it looks twice a day and tells of each version
 * once. Nothing is fetched before the person presses the button, and only a file that is exactly the one its release names is
 * handed to Android, which in turn takes it only with the same signature. Nothing about the person or the phone is sent.
 */
object Updates {
    private const val HOUR = 3_600_000L
    private const val EVERY = 12 * HOUR
    private const val AWAY = HOUR / 2
    private const val MOST = 100L shl 20
    private const val JOB = 71

    /** "" at rest, "look", "load", "end" (Android is at it), "asked" (Android wants a yes), or what is in the way: net, file, disk, allow, blocked, stuck. */
    var step by mutableStateOf("")
        private set
    var percent by mutableIntStateOf(0)
        private set
    val busy get() = step == "look" || step == "load" || step == "end"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var tried = 0L
    private val turn = Any()

    fun on(s: Store) = s.bool("update_on", true)
    val mine get() = BuildConfig.VERSION_NAME

    private fun number(version: String): List<Int>? = version.split('.').map { it.toIntOrNull() ?: return null }.takeIf { it.size == 3 && it.all { n -> n in 0..9999 } }

    fun newer(version: String, than: String): Boolean {
        val a = number(version) ?: return false
        val b = number(than) ?: return false
        return a.zip(b).firstOrNull { it.first != it.second }?.let { it.first > it.second } ?: false
    }

    fun read(text: String): Release? = runCatching {
        val all = JSONObject(text)
        Release(all.getString("version"), all.getLong("size"), all.getString("sha256"), all.optString("must"), all.optJSONObject("news"))
    }.getOrNull()?.takeIf { number(it.version) != null && it.size in 1..MOST && it.sha256.matches(Regex("[0-9a-fA-F]{64}")) }

    /** The newest version it knows of, and the same if it is newer than this one. */
    fun last(s: Store) = read(s.string("update", ""))
    fun found(s: Store) = last(s)?.takeIf { newer(it.version, mine) }

    /** This version is not to be used any more. Only ever with a newer one to go to. */
    fun required(s: Store) = found(s)?.let { newer(it.must, mine) && !newer(it.must, it.version) } ?: false

    // ---------- Looking ----------

    /** Twice a day, when the phone is up and connected anyway. */
    fun plan(s: Store) {
        val jobs = s.context.getSystemService(JobScheduler::class.java)
        runCatching {
            if (!on(s)) jobs.cancel(JOB)
            else if (jobs.getPendingJob(JOB) == null) jobs.schedule(
                JobInfo.Builder(JOB, ComponentName(s.context, UpdateJob::class.java)).setPeriodic(EVERY)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setRequiresBatteryNotLow(true).setPersisted(true).build(),
            )
        }.onFailure { Log.w("FlixUpdate", "no job", it) }
    }

    /** When the app was last opened. Coming back after a while counts, turning the phone does not. */
    var opening by mutableLongStateOf(0)
        private set
    private var left = -2 * AWAY

    fun opened(anew: Boolean) { SystemClock.elapsedRealtime().let { if (anew || it - left > AWAY) { opening = it; left = it } } }
    fun left() { left = SystemClock.elapsedRealtime() }

    /** On opening, if the last answer is no longer fresh. Without a notification, as the app itself says it. Whoever wants to hear nothing is asked for only once a day, and told only of what is required. */
    fun glance(s: Store) = synchronized(turn) {
        // The look twice a day may be under way just now: then its answer is waited for, and will do.
        val now = System.currentTimeMillis()
        val since = now - s.prefs.getLong("update_at", 0)
        if (!busy && since !in 0 until (if (on(s)) HOUR else 24 * HOUR) && now - tried !in 0 until 5 * 60_000) look(s, quiet = true)
        Unit
    }

    // ---------- Telling ----------

    /** To be offered over the first page: twice for each version, three days apart, and not on the same day as other news. */
    fun due(s: Store): Boolean {
        val new = found(s)?.takeIf { on(s) && s.chosen && !busy && !required(s) } ?: return false
        val now = System.currentTimeMillis()
        if (now - s.prefs.getLong("sheet_at", 0) in 0 until 24 * HOUR) return false
        val (version, times) = s.string("update_offered", "").split(' ').let { it[0] to (it.getOrNull(1)?.toIntOrNull() ?: 0) }
        return version != new.version || times < 2 && now - s.prefs.getLong("sheet_at", 0) !in 0 until 3 * 24 * HOUR
    }

    fun offered(s: Store) {
        val new = found(s)?.version ?: return
        val times = s.string("update_offered", "").split(' ').let { if (it[0] == new) it.getOrNull(1)?.toIntOrNull() ?: 0 else 0 }
        s.prefs.edit().putString("update_offered", "$new ${times + 1}").putLong("sheet_at", System.currentTimeMillis()).apply()
        // The notice that says the same.
        s.context.getSystemService(NotificationManager::class.java).cancel(6)
    }

    /** The app's pages stay closed until it is updated. What it does by itself, the adhan above all, goes on. */
    fun closed(s: Store) = required(s) && s.prefs.getLong("update_pass", 0) - System.currentTimeMillis() !in 0..24 * HOUR

    /** It was tried, and something was in the way that is not up to the person: nobody is kept from the Quran for that. */
    val failed get() = step in setOf("net", "file", "disk", "blocked", "stuck")
    fun pass(s: Store) { if (failed) s.prefs.edit().putLong("update_pass", System.currentTimeMillis() + 24 * HOUR).apply() }

    /** The person asks. */
    fun ask(s: Store) {
        if (busy) return
        step = "look"
        scope.launch { step = if (look(s, quiet = true)) "" else "net" }
    }

    /** [quiet]: the person is on the page already, so there is no notification. */
    fun look(s: Store, quiet: Boolean = false): Boolean = synchronized(turn) { try {
        tried = System.currentTimeMillis()
        val text = get("latest/download/latest.json") { words(it) }
        val new = read(text) ?: throw IOException("not a release")
        val tell = newer(new.version, mine) && s.string("update_told", "") != new.version
        s.prefs.edit().putString("update", text).putLong("update_at", System.currentTimeMillis()).apply { if (tell) putString("update_told", new.version) }.commit()
        if (tell && !quiet) say(s, if (required(s)) s.tr("تحديث ضروري: \u200e${new.version}\u200e", "Required update: ${new.version}") else s.tr("يوجد تحديث جديد: \u200e${new.version}\u200e", "Update available: ${new.version}"), new, s.tr("المس لترى الجديد وتحدّث التطبيق", "Tap to see what is new"))
        true
    } catch (e: Exception) {
        Log.i("FlixUpdate", "no answer: $e")
        false
    } }

    private fun say(s: Store, title: String, r: Release, otherwise: String, page: String = "update") {
        Alerts.channels(s.context)
        Alerts.show(s.context, 6, Alerts.builder(s.context, "update", title, r.news(s).joinToString("\n") { "• ${it.title}" }.ifEmpty { otherwise }, page).build())
    }

    private fun <T> get(path: String, take: (InputStream) -> T): T {
        val c = URL("${BuildConfig.RELEASES}/$path").openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15_000
            c.readTimeout = 20_000
            c.useCaches = false
            // Left alone, Android would write the model of the phone here.
            c.setRequestProperty("User-Agent", "Android")
            if (c.responseCode != 200) throw IOException("answer ${c.responseCode}")
            return c.inputStream.use(take)
        } finally {
            c.disconnect()
        }
    }

    /** Not more than a release's few lines can be. */
    private fun words(from: InputStream): String {
        val all = java.io.ByteArrayOutputStream()
        val part = ByteArray(8192)
        while (true) {
            val n = from.read(part)
            if (n < 0) return all.toString("UTF-8")
            all.write(part, 0, n)
            if (all.size() > 1 shl 16) throw IOException("too long")
        }
    }

    // ---------- Installing ----------

    private class Trouble(val what: String) : Exception(what)

    fun install(s: Store) {
        if (busy || found(s) == null) return
        if (!s.context.packageManager.canRequestPackageInstalls()) { step = "allow"; return }
        percent = 0
        step = "load"
        scope.launch {
            try {
                // It may have been days: what the release says now counts, and there may be a newer one.
                if (!look(s, quiet = true)) throw Trouble("net")
                val new = found(s)
                if (new == null) step = "" else load(s, new)
            } catch (e: Exception) {
                Log.w("FlixUpdate", "not installed", e)
                step = (e as? Trouble)?.what ?: "net"
            }
        }
    }

    /** Straight into the installer of Android, so no file stays behind. It gets the word only once all of it is right. */
    private fun load(s: Store, new: Release) {
        val c = s.context
        val installer = c.packageManager.packageInstaller
        // What an earlier try left.
        installer.mySessions.forEach { runCatching { installer.abandonSession(it.sessionId) } }
        val session = try {
            installer.openSession(installer.createSession(SessionParams(SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(c.packageName)
                setSize(new.size)
                // The person has just pressed the button here; where Android agrees, it doesn't ask once more.
                setRequireUserAction(SessionParams.USER_ACTION_NOT_REQUIRED)
            }))
        } catch (e: IOException) { throw Trouble("disk") }
        try {
            val hash = MessageDigest.getInstance("SHA-256")
            var done = 0L
            session.openWrite("flix", 0, new.size).use { out ->
                get("download/v${new.version}/Flix-Desk.apk") { from ->
                    val part = ByteArray(1 shl 16)
                    while (true) {
                        val n = from.read(part)
                        if (n < 0) break
                        done += n
                        if (done > new.size) throw Trouble("file")
                        hash.update(part, 0, n)
                        try { out.write(part, 0, n) } catch (e: IOException) { throw Trouble("disk") }
                        percent = (done * 100 / new.size).toInt()
                    }
                }
                session.fsync(out)
            }
            if (done != new.size || !hash.digest().joinToString("") { "%02x".format(it) }.equals(new.sha256, true)) throw Trouble("file")
            s.prefs.edit().putString("update_from", mine).commit()
            step = "end"
            session.commit(PendingIntent.getBroadcast(c, JOB, Intent(c, UpdateReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE).intentSender)
        } catch (e: Exception) {
            runCatching { session.abandon() }
            throw e
        } finally {
            session.close()
        }
    }

    fun answered(c: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        Log.i("FlixUpdate", "installer: $status ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}")
        if (status == PackageInstaller.STATUS_SUCCESS) return
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            @Suppress("DEPRECATION") val question = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
            runCatching { c.startActivity(question.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            step = "asked"
            return
        }
        Store(c).prefs.edit().remove("update_from").apply()
        step = when (status) {
            // The person said no to Android's own question.
            PackageInstaller.STATUS_FAILURE_ABORTED -> ""
            PackageInstaller.STATUS_FAILURE_BLOCKED -> "blocked"
            PackageInstaller.STATUS_FAILURE_STORAGE -> "disk"
            else -> "stuck"
        }
    }

    /** The permission was given on Android's page: on with it. */
    fun allowed(s: Store) { if (step == "allow" && s.context.packageManager.canRequestPackageInstalls()) { step = ""; install(s) } }

    // ---------- Afterwards ----------

    /** Runs in the new version, right after it replaced the old one. */
    fun arrived(s: Store) {
        val from = s.string("update_from", "")
        if (from.isEmpty()) return
        s.prefs.edit().remove("update_from").remove("update_new").apply { if (newer(mine, from) && !s.prefs.contains("news_read")) putString("news_read", from) }.commit()
        val r = last(s)?.takeIf { it.version == mine } ?: return
        if (newer(mine, from)) say(s, s.tr("تم التحديث إلى \u200e$mine\u200e", "Updated to $mine"), r, s.tr("إعداداتك كما كانت", "Your settings are as they were"), "home")
    }
}

class UpdateJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        val s = Store(this)
        if (!Updates.on(s)) return false
        Thread { jobFinished(params, !Updates.look(s)) }.start()
        return true
    }

    override fun onStopJob(params: JobParameters) = true
}

/** What Android's installer says. */
class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Updates.answered(context, intent)
}
