package com.flix.deskmobile.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flix.deskmobile.Release
import com.flix.deskmobile.Store
import com.flix.deskmobile.Updates

/** How large the download is, never called nothing. */
fun megas(new: Release) = "%.0f".format(java.util.Locale.ENGLISH, (new.size / 1e6).coerceAtLeast(1.0))

/** On the first page: there is a new version, how far it has come, or some of the news are still waiting. */
@Composable
fun UpdateNote(store: Store, version: Int, go: (String) -> Unit) {
    val required = remember(version) { Updates.required(store) }
    // Whoever wants to hear nothing of updates hears only of one that has to be.
    val new = remember(version) { Updates.found(store)?.takeIf { required || Updates.on(store) || Updates.step.isNotEmpty() } }
    val rest = remember(version, News.open) { News.rest(store) }
    if (new == null && !rest) return
    val (title, text) = when {
        new == null -> store.tr("تابع بقية الجديد", "See the rest of what is new") to store.tr("في النسخة ${plain(Updates.mine)}", "In version ${Updates.mine}")
        Updates.step == "load" -> store.tr("جارٍ تنزيل التحديث… ${plain("${Updates.percent}%")}", "Downloading the update… ${Updates.percent}%") to store.tr("النسخة ${plain(new.version)}", "Version ${new.version}")
        required -> store.tr("التحديث ما زال ضروريًا", "The update is still required") to store.tr("المس لتحدّث إلى ${plain(new.version)}", "Tap to update to ${new.version}")
        Updates.failed -> store.tr("لم يكتمل التحديث", "The update didn't finish") to store.tr("المس لترى السبب وتحاول مرة أخرى", "Tap to see why, and try again")
        else -> store.tr("يوجد تحديث جديد: ${plain(new.version)}", "Update available: ${new.version}") to store.tr("المس لترى الجديد وتحدّث التطبيق", "Tap to see what is new, and update")
    }
    Card(lit = true, onClick = { go(if (new != null) "update" else "news") }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Glyph("update", LocalGlass.current.gold, 30.dp)
            Column {
                Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Soft(text)
            }
        }
    }
}

/** What the button for the update says and does now; null while there is nothing to press. */
@Composable
private fun updateButton(store: Store): Pair<String, () -> Unit>? {
    val context = androidx.compose.ui.platform.LocalContext.current
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { Updates.allowed(store) }
    return when (Updates.step) {
        "load", "end", "look" -> null
        "allow" -> store.tr("السماح", "Allow") to { permission.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))) }
        else -> (if (trouble(store, Updates.step) == null) store.tr("حدّث الآن", "Update now") else store.tr("حاول مرة أخرى", "Try again")) to { Updates.install(store) }
    }
}

/** How far the update has come, or what is in its way. */
@Composable
private fun UpdateSteps(store: Store) {
    val g = LocalGlass.current
    val step = Updates.step
    when (step) {
        "load", "end" -> {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Text(if (step == "load") store.tr("جارٍ تنزيل التحديث…", "Downloading the update…") else store.tr("جارٍ التثبيت…", "Installing…"), fontSize = 17.sp)
                if (step == "load") Text(plain("${Updates.percent}%"), fontSize = 17.sp)
            }
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(g.text.copy(alpha = 0.15f))) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(if (step == "end") 1f else Updates.percent / 100f).clip(CircleShape).background(g.accent))
            }
            if (step == "end") { Spacer(Modifier.height(8.dp)); Soft(store.tr("يُغلق التطبيق وحده، ويصلك إشعار عند الانتهاء.", "The app closes by itself, and a notification tells you when it is done.")) }
        }
        "allow" -> Text(store.tr("لتثبيت التحديث يحتاج التطبيق إلى إذن «تثبيت التطبيقات غير المعروفة». مرة واحدة فقط، ويستعمله لتحديث نفسه لا غير.",
            "To install the update, the app needs “Install unknown apps”. Only once, and it uses it for nothing but its own updates."), fontSize = 16.sp)
        else -> trouble(store, step)?.let { Text(it, fontSize = 16.sp) }
    }
}

/**
 * In place of the whole app, when this version is not to be used any more. Only its pages are closed: the adhan, the reminders
 * and the widgets go on, so the adhan can also be muted here. [onPass]: the update could not be done, and the app opens for a day.
 */
@Composable
fun RequiredPage(store: Store, version: Int, onPass: () -> Unit) {
    val new = remember(version) { Updates.found(store) } ?: return
    val button = updateButton(store)
    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        Box(Modifier.weight(1f).fade(0.dp, 18.dp)) {
            PicturePage(330.dp, { top -> NextHead(store, version, top) }) {
                Card(lit = true) {
                    Text(store.tr("حدّث التطبيق للمتابعة", "Update to continue"), Modifier.semantics { heading() }, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text(store.tr("النسخة ${plain(new.version)} ضرورية، ولا يُفتح أوّاب بدونها. حجمها ${megas(new)} ميغا، وتبقى إعداداتك كما هي.",
                        "Version ${new.version} is required, and Awwab won't open without it. It is ${megas(new)} MB, and your settings stay."), fontSize = 16.sp)
                    if (Updates.step.isNotEmpty()) { Spacer(Modifier.height(14.dp)); UpdateSteps(store) }
                    if (Updates.failed) QuietButton(store.tr("افتح التطبيق ليوم واحد", "Open the app for one day"), Modifier.padding(top = 6.dp).fillMaxWidth()) { Updates.pass(store); onPass() }
                }
                Soft(store.tr("الأذان والتذكيرات والويدجت تعمل كالمعتاد.", "The adhan, reminders and widgets go on as usual."), Modifier.padding(horizontal = 6.dp))
                MuteAdhan(store)
                Spacer(Modifier.height(4.dp))
            }
        }
        if (button != null) WideButton(button.first, Modifier.padding(horizontal = 14.dp, vertical = 10.dp), button.second)
    }
}

@Composable
private fun Told(all: List<New>) = Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    all.forEach {
        Column {
            Text(it.title, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            if (it.text.isNotEmpty()) Soft(it.text)
        }
    }
}

@Composable
fun UpdatePage(store: Store, version: Int, go: (String) -> Unit) {
    val g = LocalGlass.current
    val new = remember(version) { Updates.found(store) }
    val step = Updates.step
    // They all stand here too, so the first page need not say it any more.
    LaunchedEffect(Unit) { News.read(store) }

    Title(store.tr("التحديثات", "Updates"))
    if (new != null) Card(lit = true) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Glyph("update", g.gold, 32.dp)
            Column {
                Text(store.tr("يوجد تحديث جديد: ${plain(new.version)}", "Update available: ${new.version}"), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Soft(store.tr("نسختك ${plain(Updates.mine)} · حجم التحديث ${megas(new)} ميغا", "You have ${Updates.mine} · ${megas(new)} MB"))
            }
        }
        Spacer(Modifier.height(14.dp))
        Told(new.news(store))
        Spacer(Modifier.height(14.dp))
        if (step.isNotEmpty()) { UpdateSteps(store); Spacer(Modifier.height(10.dp)) }
        updateButton(store)?.let { (text, press) -> Row { Chip(text, true, press) } }
    } else Card {
        Text(store.tr("نسختك ${plain(Updates.mine)}", "Version ${Updates.mine}"), fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Soft(when {
            step == "look" -> store.tr("جارٍ البحث…", "Looking…")
            step == "net" -> store.tr("لم أستطع الوصول إلى صفحة التحديث. تأكد من الإنترنت وجرّب لاحقًا.", "Couldn't reach the update page. Check your internet and try later.")
            store.prefs.contains("update_at") -> store.tr("لديك آخر نسخة", "You have the latest version")
            else -> store.tr("لم يبحث عن تحديث بعد", "Haven't looked for an update yet")
        })
        Spacer(Modifier.height(12.dp))
        Row { Chip(store.tr("ابحث عن تحديث", "Look for an update"), false) { Updates.ask(store) } }
    }
    Toggle(store.tr("أخبرني عند وجود تحديث", "Tell me about updates"), if (Updates.on(store)) store.tr("يفحص مرتين في اليوم وعند فتح التطبيق. ولا ينزّل شيئًا قبل أن تضغط.", "It looks twice a day and when you open the app. Nothing is downloaded before you press the button.") else store.tr("يفحص مرة في اليوم على الأكثر، عن التحديثات الضرورية فقط.", "It looks once a day at most, only for updates that are required."), Updates.on(store)) {
        store.set("update_on", it); Updates.plan(store)
    }
    Soft(store.tr("يتصل الفحص بـ github.com فقط، ولا يُرسل شيء عنك. وتبقى إعداداتك كما هي بعد التحديث.", "It only asks github.com, and sends nothing about you. Your settings stay as they are after an update."))

    val versions = remember { News.versions(store) }
    var open by rememberSaveable { mutableStateOf("") }
    if (new == null) News.of(store, Updates.mine).takeIf { it.isNotEmpty() }?.let { all ->
        Heading(store.tr("الجديد في هذه النسخة", "What is new in this version"))
        all.forEach { one -> NewItem(store, one) { go(it.page) } }
    }
    (versions - Updates.mine).takeIf { it.isNotEmpty() }?.let { older ->
        Heading(store.tr("النسخ السابقة", "Earlier versions"))
        older.forEach { v ->
            Card(onClick = { open = if (open == v) "" else v }) {
                Text(store.tr("النسخة ${plain(v)}", "Version $v"), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                val all = News.of(store, v)
                if (open != v) Soft(all.joinToString(store.tr("، ", ", ")) { it.title }) else { Spacer(Modifier.height(10.dp)); Told(all) }
            }
        }
    }
}

private fun trouble(store: Store, step: String): String? = when (step) {
    "net" -> store.tr("لم ينزل التحديث. تأكد من الإنترنت.", "The update didn't download. Check your internet.")
    "file" -> store.tr("لم يصل الملف كاملًا، فلم يُثبَّت شيء.", "The file didn't arrive whole, so nothing was installed.")
    "disk" -> store.tr("لا توجد مساحة كافية على الهاتف.", "There is not enough free space on the phone.")
    "blocked" -> store.tr("منع الهاتف التثبيت. على سامسونج: الأمان والخصوصية ← أداة الحظر التلقائي، أوقفها، ثم شغّلها بعد التحديث.",
        "The phone blocked it. On Samsung: Security and privacy → Auto Blocker, off, and on again after the update.")
    "asked" -> store.tr("وافق على سؤال أندرويد ليبدأ التثبيت.", "Say yes to Android's question to install it.")
    "stuck" -> store.tr("لم يكتمل التثبيت. نسختك كما كانت.", "The update didn't finish. Your version is as it was.")
    else -> null
}
