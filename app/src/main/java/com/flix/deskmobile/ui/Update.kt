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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flix.deskmobile.Store
import com.flix.deskmobile.Updates

/** On the first page: there is a new version, or some of the news are still waiting. */
@Composable
fun UpdateNote(store: Store, version: Int, go: (String) -> Unit) {
    val new = remember(version) { Updates.found(store) }
    val rest = remember(version, News.open) { News.rest(store) }
    if (new == null && !rest) return
    Card(lit = true, onClick = { go(if (new != null) "update" else "news") }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Glyph("update", LocalGlass.current.gold, 30.dp)
            Column {
                Text(if (new != null) store.tr("يوجد تحديث جديد: ${plain(new.version)}", "Update available: ${new.version}") else store.tr("تابع بقية الجديد", "See the rest of what is new"),
                    fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Soft(if (new != null) store.tr("المس لترى الجديد وتحدّث التطبيق", "Tap to see what is new, and update") else store.tr("في النسخة ${plain(Updates.mine)}", "In version ${Updates.mine}"))
            }
        }
    }
}

@Composable
private fun Told(all: List<Pair<String, String>>) = Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    all.forEach { (title, text) ->
        Column {
            Text(title, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            if (text.isNotEmpty()) Soft(text)
        }
    }
}

@Composable
fun UpdatePage(store: Store, version: Int, go: (String) -> Unit) {
    val g = LocalGlass.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val new = remember(version) { Updates.found(store) }
    val step = Updates.step
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { Updates.allowed(store) }
    // They all stand here too, so the first page need not say it any more.
    LaunchedEffect(Unit) { News.read(store) }

    Title(store.tr("التحديثات", "Updates"))
    if (new != null) Card(lit = true) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Glyph("update", g.gold, 32.dp)
            Column {
                Text(store.tr("يوجد تحديث جديد: ${plain(new.version)}", "Update available: ${new.version}"), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                val size = "%.0f".format(java.util.Locale.ENGLISH, (new.size / 1e6).coerceAtLeast(1.0))
                Soft(store.tr("نسختك ${plain(Updates.mine)} · حجم التحديث $size ميغا", "You have ${Updates.mine} · $size MB"))
            }
        }
        Spacer(Modifier.height(14.dp))
        Told(new.news(store))
        Spacer(Modifier.height(14.dp))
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
            "allow" -> {
                Text(store.tr("لتثبيت التحديث يحتاج التطبيق إلى إذن «تثبيت التطبيقات غير المعروفة». مرة واحدة فقط، ويستعمله لتحديث نفسه لا غير.",
                    "To install the update, the app needs “Install unknown apps”. Only once, and it uses it for nothing but its own updates."), fontSize = 16.sp)
                Spacer(Modifier.height(10.dp))
                Row { Chip(store.tr("السماح", "Allow"), true) { permission.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))) } }
            }
            else -> {
                val trouble = trouble(store, step)
                if (trouble != null) { Text(trouble, fontSize = 16.sp); Spacer(Modifier.height(10.dp)) }
                Row { Chip(if (trouble == null) store.tr("حدّث الآن", "Update now") else store.tr("حاول مرة أخرى", "Try again"), true) { Updates.install(store) } }
            }
        }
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
    Toggle(store.tr("أخبرني عند وجود تحديث", "Tell me about updates"), store.tr("يفحص مرتين في اليوم. ولا ينزّل شيئًا قبل أن تضغط.", "It looks twice a day. Nothing is downloaded before you press the button."), Updates.on(store)) {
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
                if (open != v) Soft(all.joinToString(store.tr("، ", ", ")) { it.title }) else { Spacer(Modifier.height(10.dp)); Told(all.map { it.title to it.text }) }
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
