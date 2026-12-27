package com.flix.deskmobile.ui

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.text.font.FontWeight
import android.Manifest
import android.annotation.SuppressLint
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.location.LocationManager
import android.net.Uri
import android.os.PowerManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flix.deskmobile.*
import com.flix.deskmobile.alerts.Alerts
import com.flix.deskmobile.prayer.Method
import com.flix.deskmobile.prayer.Prayer
import com.flix.deskmobile.widgets.Kind
import com.flix.deskmobile.widgets.*
import androidx.compose.foundation.background
import com.flix.deskmobile.widgets.Widgets

@SuppressLint("MissingPermission")
@Composable
fun CitySheet(store: Store, onClose: () -> Unit) {
    val context = LocalContext.current
    var words by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    val locate = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) { note = store.tr("لم يُمنح الإذن، اختر المدينة من القائمة", "Not allowed; pick a city"); return@rememberLauncherForActivityResult }
        note = store.tr("جارٍ تحديد موقعك…", "Locating…")
        val lm = context.getSystemService(LocationManager::class.java)
        val provider = listOf(LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
            .firstOrNull { it in lm.allProviders && lm.isProviderEnabled(it) }
        if (provider == null) note = store.tr("شغّل الموقع من إعدادات الهاتف", "Turn location on")
        else lm.getCurrentLocation(provider, null, context.mainExecutor) { at ->
            if (at == null) note = store.tr("لم أستطع تحديد الموقع", "Could not locate")
            else {
                store.city = com.flix.deskmobile.prayer.Travel.place(context, at.latitude, at.longitude)
                onClose()
            }
        }
    }
    Sheet(onClose) {
        Text(store.tr("موقعك يبقى على الجهاز ولا يُرسل إلى أي مكان.", "Your location stays on the phone."), fontSize = 15.sp)
        Chip(store.tr("📍 استخدم موقعي", "📍 Use my location"), true) { locate.launch(Manifest.permission.ACCESS_COARSE_LOCATION) }
        if (note.isNotEmpty()) Soft(note)
        OutlinedTextField(words, { words = it }, Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text(store.tr("ابحث عن مدينة", "Search a city")) })
        val wanted = plainName(words)
        val found = Cities.all(context).filter { wanted in plainName(it.ar) || wanted in plainName(it.en) }.take(30)
        if (found.isEmpty()) Soft(store.tr("لم أجدها. اكتب أقرب مدينة كبيرة، أو استخدم موقعي.", "Not found. Try the nearest big city, or use my location."))
        found.forEach { c -> Line(store.tr(c.ar, c.en), null, { store.city = c; onClose() }) }
    }
}

@SuppressLint("BatteryLife")
@Composable
fun Settings(store: Store, version: Int, go: (String) -> Unit) {
    val context = LocalContext.current
    var city by remember { mutableStateOf(false) }
    val g = LocalGlass.current

    Title(store.tr("الإعدادات", "Settings"))
    Line(store.tr("المدينة", "City"), store.city.let { store.tr(it.ar, it.en) }, { city = true }) { Text(store.tr("تغيير", "Change"), color = g.accentText) }
    TravelPart(store)
    Line(store.tr("مصدر المواقيت وطريقة الحساب", "Source and method"), sourceName(store), { go("sources") }) { Text(store.tr("تغيير", "Change"), color = g.accentText) }
    Choice(store.tr("المذهب (وقت العصر)", "Asr school"),
        listOf(false to store.tr("شافعي ومالكي وحنبلي", "Standard"), true to store.tr("حنفي", "Hanafi")),
        store.bool("hanafi", false)) { store.set("hanafi", it) }

    Line(store.tr("الأذان والتنبيهات", "Adhan and alerts"), store.tr("الصوت، وكل صلاة وحدها، والتذكير", "Voice, each prayer, reminder"), { go("adhan") }) { Glyph("ADHAN", g.gold, 26.dp) }

    val power = context.getSystemService(PowerManager::class.java)
    Card(lit = !power.isIgnoringBatteryOptimizations(context.packageName)) {
        Text(store.tr("سامسونج توقف التطبيقات لتوفير البطارية", "Samsung puts apps to sleep"), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Soft(store.tr("ليصل الأذان في وقته: البطارية ← غير مقيّد. وفي إعدادات البطارية تأكد أن التطبيق ليس ضمن التطبيقات النائمة.", "For on-time alerts set Battery to Unrestricted, and keep the app out of sleeping apps."))
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val pkg = Uri.parse("package:${context.packageName}")
            if (!power.isIgnoringBatteryOptimizations(context.packageName)) Chip(store.tr("إبقاؤه يعمل دائمًا", "Keep it running"), true) {
                context.startActivity(Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkg))
            }
            Chip(store.tr("معلومات التطبيق", "App info"), false) {
                context.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg))
            }
        }
    }

    Heading(store.tr("آيات وأحاديث", "Sayings"))
    Card {
        Soft(store.tr("اختر نوعًا أو أكثر", "Pick one or more"))
        val kinds = Sayings.kinds(store)
        Chips(KINDS.map { it.first to store.tr(it.second, it.third) }, { it in kinds }) {
            val next = if (it in kinds) kinds - it else kinds + it
            if (next.isNotEmpty()) { store.set("kinds", next.joinToString(",")); Alerts.newSaying(context, notify = false) }
        }
    }
    Toggle(store.tr("إشعار دوري", "Periodic notification"), null, store.bool("saying_on", false)) { store.set("saying_on", it) }
    if (store.bool("saying_on", false)) Choice(store.tr("كل كم", "How often"), listOf(
        30 to store.tr("نصف ساعة", "30 minutes"), 60 to store.tr("ساعة", "1 hour"), 180 to store.tr("3 ساعات", "3 hours"),
        360 to store.tr("6 ساعات", "6 hours"), 720 to store.tr("12 ساعة", "12 hours"), 1440 to store.tr("كل يوم", "Every day"),
    ), store.int("saying_every", 180)) { store.set("saying_every", it) }

    Line(store.tr("المظهر", "Appearance"), store.tr("الأشكال بالصور، واللون، واللغة", "Styles with pictures, colour, language"), { go("look") }) { Glyph("look", g.gold, 26.dp) }
    val new = remember(version) { com.flix.deskmobile.Updates.found(store) }
    Line(store.tr("التحديثات", "Updates"), if (new != null) store.tr("يوجد تحديث جديد: \u200e${new.version}\u200e", "Update available: ${new.version}") else store.tr("نسختك \u200e${com.flix.deskmobile.Updates.mine}\u200e", "Version ${com.flix.deskmobile.Updates.mine}"),
        { go("update") }) { Glyph("update", if (new != null) g.accentText else g.gold, 26.dp) }
    Spacer(Modifier.height(4.dp))

    if (city) CitySheet(store) { city = false }
}

@Composable
fun WidgetSettings(store: Store, version: Int, start: String = "") {
    val context = LocalContext.current
    var which by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(Kind.entries.find { it.name == start.substringBefore('_') } ?: Kind.CLOCK) }
    // Which of them on the home screen: 0 for all of the kind. From the home screen's own settings it is the one held there.
    var one by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableIntStateOf(start.substringAfter('_', "").toIntOrNull() ?: 0) }
    val copies = remember(version, which) { Widgets.ids(context, which).toList() }
    if (one != 0 && one !in copies) one = 0
    val look = remember(version, which, one) { look(store, which, one) }
    fun put(name: String, value: Int) {
        if (one == 0) {
            // For all means for all: a copy with an own choice of this gives it up.
            store.prefs.edit().apply { copies.forEach { remove("w_${it}_$name") } }.apply()
            store.set("w_${which}_$name", value)
        } else store.set("w_${one}_$name", value)
        Widgets.update(context, which)
    }

    // The preview and the pictures are the widget itself, drawn the way the home screen draws it.
    val accent = store.int("accent", 0)
    val shown = "${store.int("saying", 0)} $accent"
    val (w, h) = Widgets.usual(which, look.style)
    // While the finger slides only the preview at the top follows; the rest is drawn once it lets go.
    var clear by remember(look) { mutableFloatStateOf(100f - look.alpha) }
    // The preview stays in sight while the cards below it scroll.
    Column(Modifier.fillMaxSize().padding(top = 14.dp), Arrangement.spacedBy(10.dp)) {
    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { Title(store.tr("الويدجت", "Widgets")) }
        val manager = AppWidgetManager.getInstance(context)
        if (manager.isRequestPinAppWidgetSupported) Chip(store.tr("+ أضفه إلى الشاشة", "+ Add to home"), true) {
            manager.requestPinAppWidget(ComponentName(context, which.provider), null, null)
        }
    }
    val kinds = rememberScrollState()
    LaunchedEffect(which, kinds.maxValue) { if (kinds.maxValue < Int.MAX_VALUE) kinds.animateScrollTo(kinds.maxValue * which.ordinal / Kind.entries.lastIndex) }
    Row(Modifier.fillMaxWidth().horizontalScroll(kinds), Arrangement.spacedBy(8.dp)) {
        Kind.entries.forEach { Chip(store.tr(it.ar, it.en), it == which) { which = it; one = 0 } }
    }
    Box(Modifier.fillMaxWidth(), androidx.compose.ui.Alignment.Center) {
        Shrunk(w, h, 340, 132) { WidgetPicture(which, look.copy(alpha = 100 - clear.toInt()), w, h, shown) }
    }
    Box(Modifier.weight(1f).fade(8.dp, 0.dp)) { Page {
    val g = LocalGlass.current
    @Composable fun Sample(l: Look) = Box(
        Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(g.accent.copy(alpha = 0.55f), androidx.compose.ui.graphics.Color(0xFF4C6FE0).copy(alpha = 0.6f)))),
        androidx.compose.ui.Alignment.Center,
    ) { Widgets.usual(which, l.style).let { (a, b) -> WidgetPicture(which, l, a, b, shown) } }
    if (copies.size > 1 || one != 0) Card {
        Text(store.tr("أي نسخة؟", "Which one?"), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Soft(store.tr("لكل نسخة على شاشتك شكلها إن أردت. ولتعرف أيها: اضغط مطوّلًا على الويدجت نفسه ثم الإعدادات.", "Each one on your home screen can look different. To get to a certain one hold it there and choose its settings."))
        Spacer(Modifier.height(10.dp))
        Chips(listOf(0 to store.tr("كل النسخ", "All")) + copies.mapIndexed { i, id -> id to store.tr("النسخة ${i + 1}", "No. ${i + 1}") }, { it == one }) { one = it }
        if (one != 0 && remember(version, one) { Widgets.own(store, one) }) { Spacer(Modifier.height(10.dp)); Chip(store.tr("إعادتها مثل الكل", "As the others"), false) { Widgets.forget(store, intArrayOf(one)); Widgets.update(context, which) } }
    }
    val tall = which.styles.indices.maxOf { Widgets.usual(which, it).second } + 20
    val wide = which.styles.indices.maxOf { Widgets.usual(which, it).first } + 20
    Pictures(store.tr("الشكل", "Style"), which.styles.mapIndexed { i, n -> i to store.tr(n.first, n.second) }, look.style, 2, wide, tall, { put("style", it) }) { Sample(look.copy(style = it)) }
    if (remember(version, which) { Widgets.tooSmall(context, which) }) Soft(store.tr("الويدجت على شاشتك أصغر من هذا الشكل. كبّره من الشاشة الرئيسية ليظهر.", "The widget on your home screen is too small for this style. Make it bigger there."))
    // A note and a book page have a background of their own.
    if (which != Kind.SAYING || look.style == 0 || look.style == 3) {
        Pictures(store.tr("خلفية زجاج", "Glass background"), listOf(
            GLASS to store.tr("شفاف", "Clear"), FROST to store.tr("مثلّج", "Frosted"), TINT to store.tr("ملوّن", "Tinted"),
        ), look.frame, 3, w + 20, h + 20, { put("frame", it) }) { Sample(look(store, which, one, it)) }
        Pictures(store.tr("خلفيات أخرى", "Other backgrounds"), listOf(
            SKY to store.tr("سماء ومسجد", "Sky and mosque"), ORNAMENT to store.tr("زخرفة", "Ornament"),
            FLAT to store.tr("سادة", "Flat"), OUTLINE to store.tr("خط فقط", "Outline"),
        ), look.frame, 2, w + 20, h + 20, { put("frame", it) }) { Sample(look(store, which, one, it)) }
    }
    Card { Text(store.tr("اللون", "Colour"), fontSize = 18.sp, fontWeight = FontWeight.Bold); Spacer(Modifier.height(10.dp)); Colors(store, look.color) { put("color", it) } }
    Card {
        Text(store.tr("الشفافية: ${clear.toInt()}%", "Transparency: ${clear.toInt()}%"), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Slider(clear, { clear = it }, valueRange = 0f..100f, onValueChangeFinished = { put("alpha", 100 - clear.toInt()) })
    }
    Measure(store.tr("استدارة الزوايا", "Round corners"), look.round, 0..60, look) { put("round", it) }
    Measure(store.tr("حجم الكتابة", "Size of the writing"), look.text, if (which == Kind.SAYING) 60..130 else 70..130, look, "%") { put("text", it) }
    Card {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text(store.tr("لون الكتابة", "Colour of the writing"), Modifier.weight(1f), fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Chip(store.tr("تلقائي", "Auto"), look.ink == 0) { put("ink", 0) }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(store.tr("أبيض", "White"), look.ink == -1) { put("ink", -1) }
            Chip(store.tr("أسود", "Black"), look.ink == 0xFF101010.toInt()) { put("ink", 0xFF101010.toInt()) }
        }
        Spacer(Modifier.height(10.dp))
        Colors(store, look.ink) { put("ink", it) }
    }
    PARTS[which]?.let { parts -> Card {
        Text(store.tr("ماذا يظهر", "What it shows"), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        Chips(parts.mapIndexed { i, n -> i to store.tr(n.first, n.second) }, { !look.hides(it) }) { put("hide", look.hide xor (1 shl it)) }
    } }
    Choice(store.tr("لغة الويدجت", "Language of the widget"), listOf(0 to store.tr("مثل التطبيق", "As the app"), 1 to "العربية", 2 to "English"), when (look.lang) { "ar" -> 1; "en" -> 2; else -> 0 }) { put("lang", it) }
    Spacer(Modifier.height(10.dp))
    } }
    }
}

/** A number on a bar; the widget is drawn anew once the finger lets go. */
@Composable
private fun Measure(title: String, value: Int, range: IntRange, key: Any, unit: String = "", onPick: (Int) -> Unit) = Card {
    var now by remember(key) { mutableFloatStateOf(value.toFloat()) }
    Text("$title: ${now.toInt()}$unit", fontSize = 18.sp, fontWeight = FontWeight.Bold)
    Slider(now, { now = it }, valueRange = range.first.toFloat()..range.last.toFloat(), onValueChangeFinished = { onPick(now.toInt()) })
}
