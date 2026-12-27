package com.flix.deskmobile.ui

import androidx.compose.foundation.relocation.bringIntoViewRequester
import android.app.NotificationManager
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.currentStateAsState
import com.flix.deskmobile.Alert
import com.flix.deskmobile.Store
import com.flix.deskmobile.alerts.AdhanService
import com.flix.deskmobile.alerts.Alerts
import com.flix.deskmobile.prayer.Prayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private fun adhanName(store: Store, key: String) = when (key.substringBefore('_')) {
    "" -> store.tr("مثل صوت الكل", "Same as the others")
    "1", "2", "3", "4" -> store.tr("أذان $key", "Adhan $key")
    "file" -> store.tr("ملف من جهازي", "My own file")
    else -> store.tr("نغمة المنبه", "Alarm tone")
}

private fun adhanNote(store: Store, key: String) = when (key.substringBefore('_')) {
    "" -> adhanName(store, Alerts.adhanChoice(store))
    "1" -> store.tr("دقيقتان ونصف", "2.5 minutes")
    "2" -> store.tr("3 دقائق", "3 minutes")
    "3" -> store.tr("دقيقة ونصف", "1.5 minutes")
    "4" -> store.tr("قصير، 40 ثانية", "Short, 40 seconds")
    "file" -> store.tr("الملف الذي اخترته", "The file you picked")
    else -> store.tr("30 ثانية", "30 seconds")
}

@Composable
fun Muted(store: Store) {
    if (store.bool("muted", false)) Card(lit = true, onClick = { store.set("muted", false) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Glyph("SILENT", LocalGlass.current.gold, 28.dp)
            Spacer(Modifier.width(14.dp))
            Column {
                Text(store.tr("الأذان مكتوم", "The adhan is muted"), fontSize = 19.sp, fontWeight = FontWeight.Bold)
                Soft(store.tr("المس لتشغيله من جديد", "Tap to turn it on again"))
            }
        }
    }
}

/** [start]: the prayer whose choices are open from the beginning. */
@Composable
fun AdhanPage(store: Store, version: Int, start: String = "", go: (String) -> Unit) {
    val g = LocalGlass.current
    val next = remember(version) { store.next().first }
    PicturePage(150.dp, { top ->
        Box(Modifier.fillMaxWidth().height(250.dp)) {
            SkyScene(skyOf(next), Light(next in listOf(Prayer.DHUHR, Prayer.ASR), 0.65f), moonDay(store), g.ground, Modifier.fillMaxSize(), 0.62f)
            Column(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (store.english) Text("Adhan", color = Color.White, fontSize = 38.sp, fontWeight = FontWeight.Bold) else Naskh("الأذان", 46, color = Color.White)
            }
            Box(top.statusBarsPadding().padding(horizontal = 14.dp, vertical = 8.dp)) { BackMark(Color.White) }
        }
    }) {
        NotificationAsk(store)
        Muted(store)
        val context = LocalContext.current
        // The adhan follows the alarm volume, which nobody notices is off.
        val awake by androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle.currentStateAsState()
        if (remember(version, awake) { context.getSystemService(AudioManager::class.java).getStreamVolume(AudioManager.STREAM_ALARM) } == 0) {
            Line(store.tr("صوت المنبه مغلق، ولن يُسمع الأذان", "Alarm volume is off, the adhan will not be heard"), store.tr("المس لفتح إعدادات الصوت", "Tap to open sound settings"), {
                context.startActivity(Intent(android.provider.Settings.ACTION_SOUND_SETTINGS))
            })
        }
        Heading(store.tr("صوت المؤذن", "Voice"))
        Voices(store)

        Heading(store.tr("لكل صلاة", "For each prayer"))
        var open by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(Prayer.entries.find { it.name == start }) }
        val there = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
        LaunchedEffect(Unit) { if (open != null && open?.name == start) { kotlinx.coroutines.delay(150); there.bringIntoView() } }
        Column(Modifier.fillMaxWidth().glass(g, 30).padding(8.dp)) {
            Prayer.entries.forEach { p ->
                Column(Modifier.fillMaxWidth().then(if (open == p) Modifier.bringIntoViewRequester(there).glass(g, 22) else Modifier).clickable { open = if (open == p) null else p }.padding(horizontal = 14.dp, vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Glyph(p.name, g.gold, 24.dp)
                        Spacer(Modifier.width(14.dp))
                        Text(store.label(p), Modifier.weight(1f), fontSize = 19.sp)
                        val alert = store.alert(p)
                        Soft(alertName(store, alert) + store.adjust(p).let { if (it == 0) "" else store.tr(" · تعديل $it د", " · $it min") })
                        Spacer(Modifier.width(10.dp))
                        Glyph(alert.name, if (alert == Alert.SILENT) g.soft else g.gold, 20.dp)
                    }
                    if (open == p) {
                        Spacer(Modifier.height(12.dp))
                        Chips(Alert.entries.filter { p != Prayer.SUNRISE || it != Alert.ADHAN }.map { it to alertName(store, it) }, { it == store.alert(p) }) { store.set("alert_${p.name}", it.name) }
                        Soft(alertNote(store, store.alert(p)), Modifier.padding(top = 8.dp))
                        if (store.alert(p) == Alert.ADHAN) OwnSound(store, p)
                        Spacer(Modifier.height(10.dp))
                        Stepper(store.tr("تعديل الوقت (دقائق)", "Adjust (minutes)"), store.adjust(p), range = -30..30) { store.set("adjust_${p.name}", it) }
                    }
                }
            }
        }

        Heading(store.tr("التنبيه", "Alerts"))
        Line(store.tr("شاشة الأذان", "Adhan screen"), when (Alerts.screenWhen(store)) {
            0 -> store.tr("دائمًا · ", "Always · ") + ADHAN_LOOKS[adhanLook(store, null)].let { store.tr(it.first, it.second) }
            1 -> store.tr("عندما يكون الهاتف مقفلًا · ", "When locked · ") + ADHAN_LOOKS[adhanLook(store, null)].let { store.tr(it.first, it.second) }
            else -> store.tr("متوقفة، الإشعار فقط", "Off, only the notice")
        }, { go("screen") }) { Text(store.tr("تغيير", "Change"), color = g.accentText, fontSize = 17.sp) }
        Choice(store.tr("عند استعمال السماعات", "With headphones on"), listOf(AdhanService.EARS to store.tr("من السماعات", "In the headphones"), AdhanService.BOTH to store.tr("من الاثنين", "Both"), AdhanService.PHONE to store.tr("من الهاتف", "From the phone")), store.int("adhan_out", AdhanService.EARS)) { store.set("adhan_out", it) }
        Toggle(store.tr("قلب الهاتف يوقف الأذان", "Turning the phone over stops the adhan"), store.tr("اقلبه على وجهه أثناء الأذان", "Lay it on its face while it sounds"), store.bool("flip_stop", true)) { store.set("flip_stop", it) }
        if (store.bool("flip_stop", true)) FlipTry(store)
        Toggle(store.tr("تذكير قبل الصلاة", "Reminder before prayer"), store.tr("بدون صوت", "Without sound"), store.bool("before_on", true)) { store.set("before_on", it) }
        if (store.bool("before_on", true)) Card { Stepper(store.tr("قبل الصلاة بكم دقيقة", "Minutes before"), store.before, range = 1..90) { store.set("before", it) } }
        Toggle(store.tr("كتم الأذان", "Mute adhan"), store.tr("يبقى إشعار بلا صوت", "A silent notice instead"), store.bool("muted", false)) {
            store.set("muted", it)
            if (it) context.stopService(Intent(context, AdhanService::class.java))
        }
        TryAdhan(store, next)
        Spacer(Modifier.height(4.dp))
    }
}

/** One prayer's own voice and loudness. */
@Composable
private fun OwnSound(store: Store, p: Prayer) {
    val g = LocalGlass.current
    val context = LocalContext.current
    var choosing by remember { mutableStateOf(false) }
    val key = store.string("adhan_sound_${p.name}", "")
    Row(Modifier.fillMaxWidth().padding(top = 8.dp).clickable { choosing = true }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(store.tr("صوت المؤذن", "Voice"), Modifier.weight(1f), fontSize = 17.sp)
        Text(adhanName(store, key), color = g.accentText, fontSize = 17.sp)
    }
    var volume by remember(p, store.volume(p)) { mutableFloatStateOf(store.volume(p).toFloat()) }
    val player = remember { MediaPlayer() }
    val scope = rememberCoroutineScope()
    var sample by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    DisposableEffect(Unit) { onDispose { player.release() } }
    Text(store.tr("قوة الصوت: ${volume.toInt()}%", "Loudness: ${volume.toInt()}%"), fontSize = 17.sp)
    // Letting go plays a few seconds at that loudness.
    Slider(volume, { volume = it }, valueRange = 5f..100f, onValueChangeFinished = {
        store.set("volume_${p.name}", volume.toInt())
        sample?.cancel()
        sample = scope.launch {
            runCatching {
                player.reset()
                player.setAudioAttributes(ALARM)
                player.setDataSource(context, Alerts.adhanUri(context, Alerts.adhanChoice(store, p)))
                Alerts.strength(volume.toInt()).let { player.setVolume(it, it) }
                player.prepare()
                player.start()
                kotlinx.coroutines.delay(5000)
                player.reset()
            }
        }
    })
    Soft(store.tr("100% تعني قوة صوت المنبه في الهاتف", "100% is the phone's alarm volume"))
    Spacer(Modifier.height(6.dp))
    if (choosing) Sheet({ choosing = false }, stays = true) {
        Text(store.tr("صوت أذان ", "Voice for ") + store.label(p), fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        Voices(store, p)
    }
}

/** The adhan and its samples use the alarm sound, so a sample is as loud as the real one. */
private val ALARM = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()

fun alertNote(store: Store, a: Alert) = when (a) {
    Alert.ADHAN -> store.tr("يؤذّن بصوت حتى لو كان الهاتف صامتًا", "Sounds even when the phone is on silent")
    Alert.VIBRATE -> store.tr("اهتزاز نصف دقيقة بلا صوت", "Vibrates for half a minute, no sound")
    Alert.NOTIFY -> store.tr("إشعار عادي بصوت الإشعارات", "An ordinary notification")
    Alert.SILENT -> store.tr("لا يظهر شيء", "Nothing at all")
}

fun alertName(store: Store, a: Alert) = when (a) {
    Alert.VIBRATE -> store.tr("اهتزاز", "Vibrate")
    Alert.ADHAN -> store.tr("أذان", "Adhan")
    Alert.NOTIFY -> store.tr("إشعار", "Notify")
    Alert.SILENT -> store.tr("صامت", "Silent")
}

/** The recordings; the button at the end lets the person hear one first. */
@Composable
private fun Voices(store: Store, own: Prayer? = null) {
    val setting = if (own == null) "adhan_sound" else "adhan_sound_${own.name}"
    val file = if (own == null) "file" else "file_${own.name}"
    val context = LocalContext.current
    val g = LocalGlass.current
    val scope = rememberCoroutineScope()
    var note by remember { mutableStateOf("") }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        // Tried out beside the old one first, so a bad file replaces nothing.
        if (uri != null) scope.launch {
            note = withContext(Dispatchers.IO) {
                val fresh = File(store.context.filesDir, "adhan_new")
                runCatching {
                    context.contentResolver.openInputStream(uri)!!.use { input -> fresh.outputStream().use(input::copyTo) }
                    MediaPlayer().run { try { setDataSource(fresh.path); prepare() } finally { release() } }
                    check(fresh.renameTo(Alerts.adhanFile(context, own)))
                    store.set(setting, file)
                    store.tr("تم حفظ صوت الأذان", "Adhan sound saved")
                }.getOrElse { fresh.delete(); store.tr("هذا الملف لا يعمل، وبقي الصوت السابق", "This file does not play, the old sound stays") }
            }
        }
    }
    var playing by remember { mutableStateOf<String?>(null) }
    val player = remember { MediaPlayer() }
    // The preview stops when the page closes or the app is left.
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val leaving = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && playing != null) { player.reset(); playing = null }
        }
        owner.lifecycle.addObserver(leaving)
        onDispose { owner.lifecycle.removeObserver(leaving); player.release() }
    }
    // Whoever tries the voices tries this with them.
    if (playing != null && store.bool("flip_stop", true)) DisposableEffect(Unit) {
        val flip = com.flix.deskmobile.alerts.Flip(context) { player.reset(); playing = null }
        flip.start()
        onDispose { flip.stop() }
    }
    fun preview(key: String) {
        player.reset()
        if (playing == key) { playing = null; return }
        playing = runCatching {
            player.setAudioAttributes(ALARM)
            Alerts.strength(store.volume(own)).let { player.setVolume(it, it) }
            player.setDataSource(context, Alerts.adhanUri(context, key.ifEmpty { Alerts.adhanChoice(store) }))
            player.setOnCompletionListener { playing = null }
            player.prepare()
            player.start()
            key
        }.getOrNull()
    }
    val chosen = if (own == null) Alerts.adhanChoice(store) else store.string(setting, "")
    val keys = listOfNotNull("".takeIf { own != null }) + Alerts.adhans.keys + listOfNotNull(file.takeIf { Alerts.adhanFile(context, own).exists() }, "tone")
    Column(Modifier.fillMaxWidth().glass(g, 30).padding(8.dp)) {
        keys.forEach { key ->
            val on = key == chosen
            Row(
                Modifier.fillMaxWidth().then(if (on) Modifier.glass(g, 22, lit = true) else Modifier).clickable { store.set(setting, key) }.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Medallion(if (on) "✓" else "", 34.dp, if (on) g.accentText else g.gold.copy(alpha = 0.6f))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(adhanName(store, key), fontSize = 19.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal)
                    Soft(adhanNote(store, key))
                }
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(if (playing == key) g.accent else g.text.copy(alpha = 0.08f)).border(1.dp, g.text.copy(alpha = 0.16f), CircleShape).clickable { preview(key) },
                    Alignment.Center,
                ) { Glyph(if (playing == key) "stop" else "play", if (playing == key) g.onAccent else g.text, 20.dp) }
            }
        }
        Row(Modifier.fillMaxWidth().clickable { pick.launch(arrayOf("audio/*")) }.padding(horizontal = 14.dp, vertical = 14.dp)) {
            Text(store.tr("+ اختر ملفًا من جهازي", "+ Pick a file from my phone"), color = g.accentText, fontSize = 17.sp)
        }
        if (note.isNotEmpty()) Soft(note, Modifier.padding(start = 14.dp, bottom = 10.dp))
    }
}

/** What fills the screen while the adhan sounds, over the lock screen too. */
class AdhanActivity : ComponentActivity() {
    companion object {
        /** Notchi keeps quiet while this fills the screen. */
        val shown = mutableStateOf(false)

        fun intent(c: android.content.Context, p: Prayer): Intent =
            Intent(c, AdhanActivity::class.java).putExtra("prayer", p.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }

    private val prayer = mutableStateOf(Prayer.FAJR)

    override fun onStart() { super.onStart(); shown.value = true }
    override fun onStop() { super.onStop(); shown.value = false }

    private fun take(intent: Intent) {
        prayer.value = runCatching { Prayer.valueOf(intent.getStringExtra("prayer")!!) }.getOrDefault(Prayer.FAJR)
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    /** The last prayer's screen was still there. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        take(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        take(intent)
        // The volume keys change the adhan, not the media.
        volumeControlStream = AudioManager.STREAM_ALARM
        enableEdgeToEdge()
        val store = Store(this)
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides if (store.english) LayoutDirection.Ltr else LayoutDirection.Rtl) {
                GlassTheme(store, 0) { AdhanScreen(store, prayer.value) { finish() } }
            }
        }
    }
}

@Composable
private fun AdhanScreen(store: Store, prayer: Prayer, close: () -> Unit) {
    val context = LocalContext.current
    val sounding = AdhanService.sounding.value
    StatusIcons(white = true)
    // Once it is over the screen may sleep again, and later nobody should find an old adhan on it.
    LaunchedEffect(sounding) {
        if (sounding) return@LaunchedEffect
        kotlinx.coroutines.delay(2000)
        (context as ComponentActivity).window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        kotlinx.coroutines.delay(90_000)
        close()
    }
    AdhanFace(store, prayer, adhanLook(store, prayer), sounding) {
        if (sounding) context.startService(Intent(context, AdhanService::class.java).setAction("stop"))
        close()
    }
}

/** When the screen comes and what it looks like, for all prayers or for each. */
@Composable
fun AdhanLookPage(store: Store, version: Int) {
    val g = LocalGlass.current
    val context = LocalContext.current
    val awake by androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    Title(store.tr("شاشة الأذان", "Adhan screen"))
    val shown = Alerts.screenWhen(store)
    Card {
        Text(store.tr("متى تظهر", "When it comes"), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        Chips(listOf(0 to store.tr("دائمًا", "Always"), 1 to store.tr("عندما يكون الهاتف مقفلًا فقط", "Only when locked"), 2 to store.tr("لا، الإشعار يكفي", "Never, a notice is enough")), { it == shown }) { store.set("adhan_show", it) }
        Spacer(Modifier.height(10.dp))
        Soft(when (shown) {
            0 -> store.tr("تملأ الشاشة وقت الأذان، حتى وأنت تستعمل الهاتف، إلا إذا كنت في مكالمة.", "It fills the screen at prayer time, also while you use the phone. Not during a call.")
            1 -> store.tr("فوق شاشة القفل فقط. وإذا كنت تستعمل الهاتف يصلك إشعار فيه زر إيقاف.", "Over the lock screen only. While you use the phone you get a notice with a stop button.")
            else -> store.tr("بلا شاشة: يؤذّن ومعه إشعار فيه زر إيقاف.", "No screen: the adhan sounds with a notice that has a stop button.")
        })
    }
    val full = remember(version, awake) { Build.VERSION.SDK_INT < 34 || context.getSystemService(NotificationManager::class.java).canUseFullScreenIntent() }
    if (shown != 2 && !full) Line(store.tr("يلزم إذن الشاشة الكاملة", "Full-screen permission needed"), store.tr("بدونه لا تظهر فوق شاشة القفل. المس لفتح الإعداد", "Without it nothing shows over the lock screen. Tap to open the setting"), {
        context.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${context.packageName}")))
    })
    if (shown == 0 && !remember(version, awake) { android.provider.Settings.canDrawOverlays(context) }) Line(store.tr("يلزم إذن «الظهور في الأعلى»", "“Appear on top” needed"),
        store.tr("لا يسمح أندرويد لتطبيق أن يفتح شاشته وأنت تستعمل الهاتف بدون هذا الإذن. بدونه يصلك إشعار فقط. المس لمنحه", "Without it Android shows only a notice while the phone is in use. Tap to allow"), {
        context.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")))
    })
    if (shown == 2) return

    var which by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<Prayer?>(null) }
    Card {
        Text(store.tr("الشكل", "Look"), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Soft(store.tr("شكل واحد للكل، أو شكل لكل صلاة", "One for all, or each prayer its own"))
        Spacer(Modifier.height(10.dp))
        Chips(listOf<Pair<Prayer?, String>>(null to store.tr("كل الصلوات", "All prayers")) + (Prayer.entries - Prayer.SUNRISE).map { it to store.label(it) + if (store.int("adhan_look_${it.name}", -1) >= 0) " •" else "" }, { it == which }) { which = it }
    }
    val p = which
    val seen = p ?: remember(version) { store.next().first }
    Pictures(if (p == null) store.tr("لكل الصلوات", "For all prayers") else store.tr("لصلاة ", "For ") + store.label(p), ADHAN_LOOKS.mapIndexed { i, n -> i to store.tr(n.first, n.second) }, adhanLook(store, p), 2, 384, 790,
        { store.set(if (p == null) "adhan_look" else "adhan_look_${p.name}", it) }) { AdhanFace(store, seen, it, sounding = true, small = true) {} }
    if (p != null && store.int("adhan_look_${p.name}", -1) >= 0) Chip(store.tr("إعادتها مثل الكل", "Same as the others again"), false) { store.prefs.edit().remove("adhan_look_${p.name}").apply() }
    TryAdhan(store, seen)
    Spacer(Modifier.height(4.dp))
}

@Composable
private fun TryAdhan(store: Store, p: Prayer) {
    val context = LocalContext.current
    Card(lit = true, onClick = {
        context.startForegroundService(Intent(context, AdhanService::class.java).putExtra("title", store.tr("تجربة الأذان", "Adhan test")).putExtra("prayer", p.name).putExtra("test", true))
        context.startActivity(AdhanActivity.intent(context, p))
    }) { Text(store.tr("جرّب شاشة الأذان", "Try the adhan screen"), Modifier.fillMaxWidth(), fontSize = 19.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) }
}

/** Shows at once whether this phone feels being turned over, without waiting for a prayer. */
@Composable
private fun FlipTry(store: Store) {
    val g = LocalGlass.current
    val context = LocalContext.current
    var on by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    var none by remember { mutableStateOf(false) }
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    if (on) DisposableEffect(owner) {
        val flip = com.flix.deskmobile.alerts.Flip(context) {
            done = true; on = false
            context.getSystemService(android.os.VibratorManager::class.java).defaultVibrator.vibrate(android.os.VibrationEffect.createOneShot(180, android.os.VibrationEffect.DEFAULT_AMPLITUDE))
        }
        if (!flip.start()) { none = true; on = false }
        onDispose { flip.stop() }
    }
    Card(lit = done, onClick = { on = !on; done = false }) {
        Text(when { on -> store.tr("اقلبه الآن على وجهه…", "Turn it over now…"); done -> store.tr("✓ ممتاز، أحسّ بالقلب", "✓ It felt that"); else -> store.tr("جرّب القلب", "Try turning it over") }, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Soft(when { none -> store.tr("لا يوجد حسّاس حركة في هذا الهاتف", "This phone has no motion sensor"); on -> store.tr("يهتزّ قليلًا عندما يحسّ بالقلب", "It buzzes once when it feels it"); else -> store.tr("بدون أن تنتظر الأذان", "Without waiting for the adhan") })
    }
}
