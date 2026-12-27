package com.flix.deskmobile.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import android.util.LruCache
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.flix.deskmobile.KINDS
import com.flix.deskmobile.R
import com.flix.deskmobile.Store
import com.flix.deskmobile.friend.*
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.nio.ByteBuffer
import java.util.concurrent.Executors
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun FriendSettings(store: Store, version: Int) {
    val context = LocalContext.current
    val on = store.bool("friend_on", false)
    var seen by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(on) { seen++; FriendService.sync(context); onPauseOrDispose { } }
    val allowed = remember(seen) { FriendService.allowed(context) }
    // Why it is not on the screen, should it not be: nobody has to guess that.
    val owner = LocalLifecycleOwner.current
    val away by produceState<Int?>(null, on, owner) { owner.repeatOnLifecycle(Lifecycle.State.RESUMED) { while (true) { value = if (on) FriendService.away(context) else null; delay(3_000) } } }
    val yard = remember { Yard(context.applicationContext, store) }
    val dress = remember(version) { friendDress(store) }
    Column(Modifier.fillMaxSize().padding(top = 14.dp), Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Title(store.string("friend_name", "").ifBlank { store.tr("مشمش", "Mishmish") })
            Soft(store.tr("المسه، أو اسحبه وارمه", "Touch him, or pick him up"), Modifier.weight(1f))
        }
        Preview(store, yard, version)
        val parts = listOf(store.tr("العناية به", "Care"), store.tr("الشكل", "Look"), store.tr("الملابس", "Clothes"), store.tr("السلوك", "Behaviour"), store.tr("الورقة الصفراء", "Yellow notes"))
        var part by rememberSaveable { mutableIntStateOf(0) }
        val seat = remember { parts.map { BringIntoViewRequester() } }
        LaunchedEffect(part) { seat[part].bringIntoView() }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { parts.forEachIndexed { i, name -> Box(Modifier.bringIntoViewRequester(seat[i])) { Chip(name, i == part) { part = i } } } }
        Box(Modifier.weight(1f).fade(8.dp, 0.dp)) { key(part) { Page {
            when (part) {
                0 -> {
                    Toggle(store.tr("تشغيل مشمش", "Mishmish on"), if (on && !allowed) store.tr("ينقصه إذن", "A permission is missing") else if (on) awayText(store, away) else store.tr("يعيش على شاشتك فوق كل التطبيقات", "He lives on your screen, over every app"), on) { store.set("friend_on", it) }
                    if (on && !allowed) Ask(store, store.tr("ليمشي فوق التطبيقات يحتاج إلى إذن «الظهور في الأعلى».", "To walk over other apps he needs “appear on top”."),
                        store.tr("اختر «${context.getString(R.string.app_name)}»، ثم فعّل الإذن.", "Choose ${context.getString(R.string.app_name)} (Awwab), then switch it on.")) {
                        context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")))
                    }
                    CarePart(store, yard, version)
                    if (on && allowed) Notice(store, seen)
                }
                1 -> BodyPart(store, dress)
                2 -> ClothesPart(store, dress, yard)
                3 -> WaysPart(store)
                else -> NotesPart(store, yard)
            }
            Spacer(Modifier.height(10.dp))
        } } }
    }
}

private fun awayText(s: Store, away: Int?) = when (away) {
    null -> s.tr("يظهر على الشاشة عندما تترك هذه الصفحة", "He is on your screen once you leave this page")
    0 -> s.tr("البطارية ضعيفة، وسيعود بعد الشحن", "The battery is low: he is back once you charge")
    1 -> s.tr("ذهب في مشوار، ويعود بعد دقيقة", "He is out, and back in a minute")
    2 -> s.tr("ذهب في مشوار، ويعود بعد دقيقتين", "He is out, and back in 2 minutes")
    else -> s.tr("ذهب في مشوار، ويعود بعد $away ${if (away <= 10) "دقائق" else "دقيقة"}", "He is out, and back in $away minutes")
}

// How it is, and what one can do for it.

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CarePart(store: Store, yard: Yard, version: Int) {
    val g = LocalGlass.current
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(30_000); tick++ } }
    val n = remember(version, tick) { Needs(store) }
    Card {
        Text(store.tr("أطعمه", "Feed him"), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        Chips(listOf("eat_apricot" to store.tr("🍑 مشمش", "🍑 Apricot"), "eat_cookie" to store.tr("🍪 بسكويت", "🍪 Cookie"), "eat_milk" to store.tr("🥛 حليب", "🥛 Milk"), "eat_candy" to store.tr("🍬 سكّرة", "🍬 Candy")), { false }) { yard.ask(it) }
        Spacer(Modifier.height(16.dp))
        Text(store.tr("اعتنِ به", "Look after him"), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        Chips(listOf("wash" to store.tr("🛁 حمّمه", "🛁 Wash"), "trim" to store.tr("✂️ قصّ شعره", "✂️ Cut his fur"), "ball" to store.tr("⚽ العب معه", "⚽ Play"), "dance" to store.tr("🎵 دعه يرقص", "🎵 Let him dance"), "sleep" to store.tr("😴 دعه ينام", "😴 Put him to sleep")), { false }) { yard.ask(it) }
        Spacer(Modifier.height(12.dp))
        Soft(store.tr("وعندما يكون على الشاشة: المسه مطوّلًا لتظهر لك الأشياء نفسها.", "While he is on the screen, hold him for the same things."))
    }
    Card {
        Text(when (val age = n.age) { 1 -> store.tr("يومه الأول معك", "His first day with you"); 2 -> store.tr("يومه الثاني معك", "His second day with you"); else -> store.tr("معك منذ $age ${if (age <= 10) "أيام" else "يومًا"}", "With you for $age days") } + if (n.old > 0.7f) store.tr(" · كبر في العمر", " · grown old") else "",
            fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        listOf(store.tr("الشبع", "Fed") to n.food, store.tr("الطاقة", "Energy") to n.energy, store.tr("النظافة", "Clean") to n.clean, store.tr("الشعر", "Fur") to 1 - n.hair, store.tr("المزاج", "Mood") to n.joy).forEach { (name, much) ->
            Row(Modifier.padding(vertical = 5.dp).semantics(mergeDescendants = true) { }, verticalAlignment = Alignment.CenterVertically) {
                Text(name, Modifier.width(74.dp), fontSize = 16.sp)
                Box(Modifier.weight(1f).height(10.dp).clip(CircleShape).background(g.text.copy(alpha = 0.10f))) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(much.coerceIn(0.03f, 1f)).clip(CircleShape).background(if (much < 0.25f) Color(0xFFE5574F) else g.accent))
                }
                Text("\u200e${(much * 100).roundToInt()}%", Modifier.width(52.dp).padding(start = 8.dp), fontSize = 14.sp, color = g.soft)
            }
        }
    }
    Card {
        Text(store.tr("اسمه", "His name"), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        var name by remember { mutableStateOf(store.string("friend_name", "")) }
        val shape = RoundedCornerShape(16.dp)
        BasicTextField(name, { name = it.take(20); store.set("friend_name", name.trim()) }, Modifier.fillMaxWidth().clip(shape).background(g.text.copy(alpha = 0.08f)).border(1.dp, g.text.copy(alpha = 0.16f), shape).padding(14.dp),
            textStyle = TextStyle(color = g.text, fontSize = 17.sp), singleLine = true, cursorBrush = SolidColor(g.accentText), decorationBox = { inner -> Box { if (name.isEmpty()) Text(store.tr("مشمش", "Mishmish"), fontSize = 17.sp, color = g.soft); inner() } })
    }
    Toggle(store.tr("يكبر في العمر", "He grows old"), store.tr("بعد أسبوعين يصير بطيئًا ويمشي بعكاز", "After two weeks he is slow and walks with a cane"), store.bool("friend_ages", true)) { store.set("friend_ages", it); Needs(store).keep() }
    var sure by remember { mutableStateOf(false) }
    Line(store.tr("ابدأ عمره من جديد", "Start his age over"), if (sure) store.tr("المس مرة أخرى للتأكيد. شكله ولباسه يبقيان.", "Touch again to confirm. His look and clothes stay.") else store.tr("يعود إلى يومه الأول", "Back to his first day"), { if (sure) Needs.anew(store); sure = !sure }) {
        if (sure) Text(store.tr("هل أنت متأكد؟", "Sure?"), color = g.accentText, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

// How it looks.

/** Pictures of it are drawn on the side, a few at once, and those of a moment ago are kept. */
private object Portraits {
    private val hands = Executors.newFixedThreadPool(3) { Thread(it, "portraits").apply { priority = Thread.NORM_PRIORITY - 1; isDaemon = true } }.asCoroutineDispatcher()
    private val kept = object : LruCache<String, ImageBitmap>(18 shl 20) { override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4 }

    fun had(key: String): ImageBitmap? = kept.get(key)

    suspend fun of(key: String, look: JSONObject, w: Int, h: Int, falls: Boolean): ImageBitmap? = kept.get(key) ?: withContext(hands) {
        if (!Studio.works) return@withContext null
        Studio.portrait(friendTold(look), w, h, falls)?.let { Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { copyPixelsFromBuffer(ByteBuffer.wrap(it)) }.asImageBitmap() }
    }?.also { kept.put(key, it) }
}

private const val WIDE = 84
private const val HIGH = 96

@Composable
private fun Portrait(look: JSONObject, falls: Boolean = false) {
    val (w, h) = with(LocalDensity.current) { WIDE.dp.roundToPx() to HIGH.dp.roundToPx() }
    val key = remember(look) { "$falls $look" }
    val picture by produceState(Portraits.had(key), key) { value = Portraits.of(key, look, w, h, falls) }
    Box(Modifier.size(WIDE.dp, HIGH.dp)) { picture?.let { Image(it, null, Modifier.fillMaxSize()) } }
}

private fun JSONObject.copy() = JSONObject(toString())
private fun JSONObject.with(path: String, value: Any): JSONObject = copy().also { all ->
    val keys = path.split('.')
    keys.dropLast(1).fold(all) { o, k -> o.getJSONObject(k) }.put(keys.last(), value)
}

@Composable
private fun BodyPart(store: Store, dress: JSONObject) {
    val clothes = dress.getJSONObject("clothes").toString()
    fun put(path: String, value: Any) = store.set("friend_dress", friendDress(store).with(path, value).toString())
    fun ready(i: Int) = Closet.usual().lay(JSONObject(FRIEND_READY[i].third))
    val bare = remember(dress) { dress.copy().put("clothes", 0).toString() }
    val now = FRIEND_READY.indices.firstOrNull { i -> remember(i) { ready(i).put("clothes", 0).toString() } == bare } ?: -1
    Pictures(store.tr("أشكال جاهزة", "Ready-made looks"), FRIEND_READY.mapIndexed { i, l -> i to store.tr(l.first, l.second) }, now, 4, WIDE, HIGH, { store.set("friend_dress", ready(it).put("clothes", JSONObject(clothes)).toString()) }) { i -> Portrait(remember(i) { ready(i) }) }

    fun text(path: String) = dress.at(path) as? String ?: ""
    fun flag(path: String) = dress.at(path) as? Boolean ?: false
    val size = store.tr("الحجم", "Size")
    @Composable fun kinds(title: String, path: String, all: List<Pair<String, String>>) { Name(title); Chips(all, { it == text(path) }) { put(path, it) } }
    @Composable fun much(title: String, path: String, range: IntRange) = Much(title, (dress.at(path) as? Number)?.toInt() ?: range.first, range) { put(path, it) }
    @Composable fun shades(title: String, path: String, some: List<String>, auto: String? = null) = Shades(store, title, text(path), some, auto) { put(path, it) }
    val none = store.tr("بدون", "None")

    Card {
        shades(store.tr("الفرو", "Fur"), "fur.color", FURS)
        Gap()
        shades(store.tr("اللون الثاني", "Second colour"), "fur.second", listOf("#FFF8EE", "#F6E8D2", "#E9CDA8", "#F7C9C2"))
        Soft(store.tr("للبطن وداخل الأذنين وطرف الذيل", "For the belly, inside the ears and the tip of the tail"))
        Gap()
        Name(store.tr("بطن بلون ثانٍ", "Belly in the second colour"))
        Chips(listOf(true to store.tr("نعم", "Yes"), false to store.tr("لا", "No")), { it == flag("fur.belly") }) { put("fur.belly", it) }
        Gap()
        much(store.tr("طول الفرو", "Length of the fur"), "fur.length", 0..100)
    }
    Card {
        shades(store.tr("الوجه", "Face"), "skin", SKINS)
        Gap()
        shades(store.tr("اليدان", "Hands"), "hands", SKINS, text("skin"))
        Gap()
        shades(store.tr("القدمان", "Feet"), "feet", SKINS, text("skin"))
    }
    Card {
        kinds(store.tr("الشعر", "Hair"), "hair.style", listOf("curl" to store.tr("لفّة", "A curl"), "wave" to store.tr("موجة", "A wave"), "fringe" to store.tr("غرّة", "A fringe"), "tuft" to store.tr("خصلة واقفة", "A tuft"), "leaf" to store.tr("ورقة شجر", "A leaf"), "none" to none))
        if (text("hair.style") != "none") {
            Gap(); shades(store.tr("لون الشعر", "Hair colour"), "hair.color", listOf("#7DB35A", "#A97952", "#FFF8EE"), text("fur.color"))
            Gap(); much(size, "hair.size", 50..160)
        }
    }
    Card {
        kinds(store.tr("العيون", "Eyes"), "eyes.shape", listOf("bead" to store.tr("مستديرة", "Round"), "oval" to store.tr("بيضوية", "Oval"), "bright" to store.tr("ملوّنة", "Coloured")))
        Gap(); shades(store.tr("لون العيون", "Colour of the eyes"), "eyes.color", listOf("#6B4030", "#2E2522", "#4C86B8", "#6E9A4A", "#8A5FB0"))
        Gap(); much(size, "eyes.size", 60..150)
    }
    Card {
        Name(store.tr("الأنف", "Nose")); Chips(listOf(true to store.tr("موجود", "Shown"), false to none), { it == flag("nose.on") }) { put("nose.on", it) }
        if (flag("nose.on")) { Gap(); shades(store.tr("لون الأنف", "Its colour"), "nose.color", listOf("#C67F62", "#4A3A34")) }
        Gap()
        Name(store.tr("الخدود", "Cheeks")); Chips(listOf(true to store.tr("محمّرة", "Rosy"), false to none), { it == flag("cheeks.on") }) { put("cheeks.on", it) }
        if (flag("cheeks.on")) { Gap(); shades(store.tr("لون الخدود", "Their colour"), "cheeks.color", listOf("#F58F7C", "#F2A7B8")); Gap(); much(store.tr("قوة الحمرة", "Blush"), "cheeks.strength", 0..100) }
    }
    Card {
        kinds(store.tr("الأذنان", "Ears"), "ears.shape", listOf("none" to store.tr("مخفيتان", "Hidden"), "round" to store.tr("مستديرتان", "Round"), "pointed" to store.tr("مدبّبتان", "Pointed"), "long" to store.tr("طويلتان", "Long"), "floppy" to store.tr("متدلّيتان", "Floppy")))
        if (text("ears.shape") != "none") { Gap(); much(size, "ears.size", 50..160) }
        Gap()
        kinds(store.tr("الذيل", "Tail"), "tail", listOf("none" to none, "puff" to store.tr("كتلة فرو", "A puff"), "bushy" to store.tr("كثيف", "Bushy")))
    }
}

private val FURS = listOf("#EDAA7C", "#E2CBAA", "#C99A66", "#A97952", "#F5EFE6", "#B9CBD8", "#CDB6DE")
private val SKINS = listOf("#F4CFA8", "#FBE3C4", "#EFCDA5", "#D9A57C")

@Composable private fun Gap() = Spacer(Modifier.height(18.dp))
@Composable private fun Name(text: String) { Text(text, fontSize = 18.sp, fontWeight = FontWeight.Bold); Spacer(Modifier.height(10.dp)) }

@Composable
private fun Much(title: String, value: Int, range: IntRange, onPick: (Int) -> Unit) {
    var now by remember(value) { mutableFloatStateOf(value.toFloat()) }
    Text("$title: ${now.roundToInt()}", fontSize = 18.sp, fontWeight = FontWeight.Bold)
    Slider(now, { now = it }, valueRange = range.first.toFloat()..range.last.toFloat(), onValueChangeFinished = { onPick(now.roundToInt()) })
}

private fun shade(text: String) = runCatching { Color(android.graphics.Color.parseColor(text)) }.getOrDefault(Color.Gray)

/** A few colours that suit it, and any other. With [auto], no colour of its own is one of them, and then it has that one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Shades(store: Store, title: String, value: String, some: List<String>, auto: String? = null, onPick: (String) -> Unit) {
    val g = LocalGlass.current
    var opens by remember { mutableStateOf(false) }
    Name(title)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (auto != null) Chip(store.tr("تلقائي", "Automatic"), value.isEmpty()) { onPick("") }
        some.forEach { c ->
            val on = c.equals(value, true)
            Box(Modifier.size(44.dp).clip(CircleShape).background(shade(c)).border(if (on) 3.dp else 1.dp, g.text.copy(alpha = if (on) 1f else 0.3f), CircleShape).clickable { onPick(c) }.semantics { contentDescription = c })
        }
        val own = value.isNotEmpty() && some.none { it.equals(value, true) }
        val any = store.tr("أي لون آخر", "Any other colour")
        Box(Modifier.size(44.dp).clip(CircleShape).background(Brush.sweepGradient(List(7) { Color.hsv(it * 60f % 360, 0.75f, 0.95f) })).border(if (own) 3.dp else 1.dp, g.text.copy(alpha = if (own) 1f else 0.3f), CircleShape)
            .clickable { opens = true }.semantics { contentDescription = any }, Alignment.Center) { if (own) Box(Modifier.size(24.dp).clip(CircleShape).background(shade(value)).border(1.dp, Color.White, CircleShape)) }
    }
    if (opens) AnyColor(store, title, value.ifEmpty { auto ?: some.first() }, onPick) { opens = false }
}

@Composable
private fun AnyColor(store: Store, title: String, value: String, onPick: (String) -> Unit, onDone: () -> Unit) {
    val first = remember { FloatArray(3).also { runCatching { android.graphics.Color.colorToHSV(android.graphics.Color.parseColor(value), it) } } }
    var hue by remember { mutableFloatStateOf(first[0]) }
    var full by remember { mutableFloatStateOf(first[1]) }
    var light by remember { mutableFloatStateOf(first[2]) }
    val now = Color.hsv(hue.coerceIn(0f, 360f), full, light)
    fun pick() = onPick("#%06X".format(android.graphics.Color.HSVToColor(floatArrayOf(hue, full, light)) and 0xFFFFFF))
    Sheet(onDone, stays = true) {
        Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(16.dp)).background(now))
        Spacer(Modifier.height(12.dp))
        Text(store.tr("اللون", "Hue"), fontSize = 16.sp); Slider(hue, { hue = it }, valueRange = 0f..359f, onValueChangeFinished = { pick() })
        Text(store.tr("شدّته", "Strength"), fontSize = 16.sp); Slider(full, { full = it }, onValueChangeFinished = { pick() })
        Text(store.tr("الإضاءة", "Brightness"), fontSize = 16.sp); Slider(light, { light = it }, onValueChangeFinished = { pick() })
    }
}

// What it wears.

@Composable
private fun ClothesPart(store: Store, dress: JSONObject, yard: Yard) {
    val clothes = dress.getJSONObject("clothes")
    fun put(new: JSONObject) = store.set("friend_dress", friendDress(store).put("clothes", new).toString())
    val chute = clothes.getJSONObject("chute").toString()
    // What carries it down is no part of an outfit.
    fun whole(o: Outfit) = o.clothes.copy().put("chute", JSONObject(chute))
    fun same(c: JSONObject) = Closet.shelves.joinToString { s -> c.getJSONObject(s.key).let { "${it.get("kind")}${if (it.get("kind") == "none") "" else "${it.get("color")}${it.get("second")}"}" } }
    val worn = remember(dress) { same(clothes) }
    val body = remember(dress) { dress.copy().put("clothes", 0).toString() }
    var all by rememberSaveable { mutableStateOf(false) }
    val outfit = Closet.outfits.firstOrNull { same(whole(it)) == worn }?.key ?: ""
    val shown = if (all) Closet.outfits else Closet.outfits.take(12).let { some -> if (outfit.isEmpty() || some.any { it.key == outfit }) some else some.dropLast(1) + Closet.outfits.first { it.key == outfit } }
    Pictures(store.tr("أطقم جاهزة", "Ready-made outfits"), shown.map { it.key to store.tr(it.ar, it.en) }, outfit, 4, WIDE, HIGH, { key -> put(whole(Closet.outfits.first { it.key == key })) }) { key ->
        Portrait(remember(key, body) { JSONObject(body).put("clothes", Closet.outfits.first { it.key == key }.clothes) })
    }
    if (!all) Line(store.tr("كل الأطقم", "All outfits"), store.tr("${Closet.outfits.size} طقم", "${Closet.outfits.size} of them"), { all = true }) { Text(store.tr("اعرضها", "Show"), color = LocalGlass.current.accentText, fontSize = 17.sp, fontWeight = FontWeight.Bold) }

    Heading(store.tr("قطعة قطعة", "Piece by piece"))
    var open by rememberSaveable { mutableStateOf("hat") }
    val shelves = Closet.shelves
    Chips(shelves.filter { it.key != "chute" }.map { it.key to store.tr(it.ar, it.en) + if (clothes.getJSONObject(it.key).get("kind") == "none") "" else " •" }, { it == open }) { open = it }
    key(open) { ShelfPart(store, clothes, body, shelves.first { it.key == open }) { put(it) } }

    Heading(store.tr("عندما يقع من الأعلى", "When he falls from high up"))
    ShelfPart(store, clothes, body, shelves.first { it.key == "chute" }) { put(it) }
    Line(store.tr("جرّبها الآن", "Try it now"), store.tr("ينزل أمامك في الأعلى", "He comes down in the picture above"), { yard.ask("fly") }) { Text("🪂", fontSize = 22.sp) }
    Soft(store.tr("تعمل المظلة عندما تختار «ينزل إلى الأسفل» من السلوك.", "He uses it when “comes down” is chosen under Behaviour."))
}

@Composable
private fun ShelfPart(store: Store, clothes: JSONObject, body: String, shelf: Shelf, put: (JSONObject) -> Unit) {
    val now = clothes.getJSONObject(shelf.key)
    val kind = now.getString("kind")
    val falls = shelf.key == "chute"
    val nothing = remember { Closet.usual().getJSONObject("clothes").toString() }
    fun one(kind: String) = JSONObject().put("kind", kind).put("color", "").put("second", "")
    Pictures(store.tr(shelf.ar, shelf.en), listOf("none" to store.tr(shelf.noneAr, shelf.noneEn)) + shelf.kinds.map { it.key to store.tr(it.ar, it.en) }, kind, 4, WIDE, HIGH, { put(JSONObject(clothes.toString()).put(shelf.key, one(it))) }) { k ->
        Portrait(remember(k, body) { JSONObject(body).put("clothes", JSONObject(nothing).put(shelf.key, one(k))) }, falls && k != "none")
    }
    val model = shelf.kinds.firstOrNull { it.key == kind } ?: return
    Card {
        fun dye(part: String, value: String) = put(JSONObject(clothes.toString()).also { it.getJSONObject(shelf.key).put(part, value) })
        Shades(store, store.tr("اللون: ${model.ar}", "Colour: ${model.en}"), now.getString("color"), DYES, model.color) { dye("color", it) }
        if (model.second.isNotEmpty()) { Gap(); Shades(store, store.tr("اللون الثاني", "Second colour"), now.getString("second"), DYES, model.second) { dye("second", it) } }
    }
}

private val DYES = listOf("#D9534F", "#E9C46A", "#6FA8A0", "#5B8DB8", "#8A5FB0", "#F4F1EA", "#34405C", "#2B2422")

// What it does.

@Composable
private fun WaysPart(store: Store) {
    Choice(store.tr("الحجم", "Size"), listOf(4 to store.tr("صغير جدًا", "Tiny"), 0 to store.tr("صغير", "Small"), 1 to store.tr("وسط", "Medium"), 2 to store.tr("كبير", "Large"), 3 to store.tr("كبير جدًا", "Very large")), store.int("friend_size", 1)) { store.set("friend_size", it) }
    Card {
        Name(store.tr("عندما تحمله وتتركه", "When you carry him somewhere"))
        val stays = store.int("friend_stays", FriendService.NEARBY)
        Chips(listOf(FriendService.NEARBY to store.tr("يبقى في مكانه", "He stays about there"), FriendService.LEVEL to store.tr("يتمشّى على الارتفاع نفسه", "He walks along that height"), FriendService.FALLS to store.tr("ينزل إلى الأسفل", "He comes down")), { it == stays }) { store.set("friend_stays", it) }
        Spacer(Modifier.height(10.dp))
        Soft(store.tr("اسحبه بإصبعك إلى أي مكان على الشاشة. وإذا سحبته خارج الشاشة يذهب نصف ساعة.", "Drag him wherever you like on the screen. Over the edge, he is gone for half an hour."))
    }
    Choice(store.tr("نشاطه", "How lively"), listOf(0 to store.tr("هادئ", "Calm"), 1 to store.tr("عادي", "Usual"), 2 to store.tr("نشيط", "Lively")), store.int("friend_lively", 1)) { store.set("friend_lively", it) }
    Choice(store.tr("كم مرة يظهر", "How often he comes"), listOf(0 to store.tr("دائمًا معي", "Always there"), 1 to store.tr("من وقت لآخر", "Now and then"), 2 to store.tr("نادرًا", "Rarely")), store.int("friend_often", 1)) { store.set("friend_often", it) }
    Card {
        Name(store.tr("ما المسموح له", "What he may do"))
        Chips(FRIEND_DOES.map { it.first to store.tr(it.second, it.third) }, { store.bool("friend_does_$it", true) }) { store.set("friend_does_$it", !store.bool("friend_does_$it", true)) }
    }
    Toggle(store.tr("اللمس يمرّ من تحته", "Touches pass through him"), store.tr("يصير شفافًا قليلًا، ولا يحسّ بلمستك", "He turns a little see-through and no longer feels your touch"), store.bool("friend_through", false)) { store.set("friend_through", it) }
    Card { Soft(store.tr("للحفاظ على البطارية: يتوقف عند إطفاء الشاشة، ويختفي في ملء الشاشة والألعاب وأثناء الكتابة، ويذهب وحده إذا نزلت البطارية عن 20%. ومع توفير الطاقة يبقى، لكنه يهدأ. و«هادئ» هو الأخفّ.",
        "To save the battery he stops when the screen is off, hides in full screen, in games and while you type, and leaves by himself below 20%. While your phone saves power he stays, only calmer. “Calm” uses the least.")) }
}

@Composable
private fun NotesPart(store: Store, yard: Yard) {
    val notes = store.bool("friend_note", true)
    Toggle(store.tr("الورقة الصفراء", "Yellow notes"), store.tr("يكتب مقولة ويثبّتها بدبوس أحمر", "He writes a saying and pins it to the screen"), notes) { store.set("friend_note", it) }
    if (notes) Card {
        val chip = store.tr("جرّبها الآن", "Try one now")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(store.tr("كل كم", "How often"), Modifier.weight(1f), fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Chip(chip, true) { yard.write() }
        }
        Spacer(Modifier.height(10.dp))
        Chips(listOf(30 to store.tr("نصف ساعة", "30 minutes"), 60 to store.tr("ساعة", "1 hour"), 180 to store.tr("3 ساعات", "3 hours"), 360 to store.tr("6 ساعات", "6 hours")), { it == store.int("friend_note_every", 60) }) { store.set("friend_note_every", it) }
        Gap()
        Name(store.tr("كم تبقى معلّقة", "How long it stays"))
        Chips(listOf(1 to store.tr("دقيقة", "1 minute"), 5 to store.tr("5 دقائق", "5 minutes"), 0 to store.tr("حتى أزيلها", "Until I take it down")), { it == store.int("friend_note_stays", 5) }) { store.set("friend_note_stays", it) }
        Gap()
        Name(store.tr("ماذا يكتب", "What he writes"))
        val kinds = store.string("friend_kinds", FRIEND_KINDS).split(',').toSet()
        Chips(KINDS.map { it.first to store.tr(it.second, it.third) }, { it in kinds }) {
            val next = if (it in kinds) kinds - it else kinds + it
            if (next.isNotEmpty()) store.set("friend_kinds", next.joinToString(","))
        }
        Spacer(Modifier.height(10.dp))
        Soft(store.tr("المس الورقة لتذهب، أو اسحبها إلى أي مكان.", "Touch the note and it goes; drag it wherever you like."))
    }
}

// The picture at the top, in which it lives.

@Composable
private fun Preview(store: Store, yard: Yard, version: Int) {
    val shape = RoundedCornerShape(28.dp)
    val density = LocalDensity.current.density
    val told = remember(version) { String(friendTold(friendDress(store), Needs(store).lived())) }
    val unit = friendUnit(store, density)
    LaunchedEffect(told, unit) { if (yard.shot != null) delay(150); yard.dress(told, unit) }
    LifecycleResumeEffect(yard) { yard.live(true); FriendService.visited = true; onPauseOrDispose { yard.live(false); FriendService.visited = false } }
    DisposableEffect(yard) { onDispose { yard.end() } }
    val label = store.tr("مشمش يمشي", "Mishmish walking about")
    Box(Modifier.fillMaxWidth().height(190.dp).clip(shape).border(1.dp, Color.White.copy(alpha = 0.25f), shape).semantics { contentDescription = label }) {
        SkyScene(SUNSET, Light(false, 0.3f), moonDay(store), Color(0xFF0B0D14), Modifier.fillMaxSize(), 0.62f, 0.7f)
        AndroidView({ YardView(it, yard) }, Modifier.fillMaxSize())
    }
}

/** It lives in there as it does on the screen. */
private class Yard(private val app: Context, override val store: Store) : Stage {
    var view: YardView? = null
    private var actor: Actor? = null
    private var pack: Pack? = null
    private var coming: Pack? = null
    private var on = false
    private var inside = false
    private var wants = false
    var shot: Shot? = null
    var sheet: Hung? = null
    private val density = app.resources.displayMetrics.density

    class Hung(val words: Words, val x: Float, val y: Float, val wide: Float, val since: Long)

    override val unit get() = pack?.fine ?: 1f
    override val wide get() = (view?.width ?: 0).toFloat()
    override val from get() = Actor.EDGE * unit
    override val to get() = wide - Actor.EDGE * unit
    override val floor get() = (view?.height ?: 0) - 9 * density
    override val chute get() = friendChute(store)
    override fun stays() = true
    override fun paper(): Words? = if (wants) { wants = false; Words(app, pick(store)) } else null
    override fun show(shot: Shot) { this.shot = shot; view?.invalidate() }
    override fun pinned(words: Words, x: Float, y: Float, wide: Float) { sheet = Hung(words, x, y, wide, SystemClock.uptimeMillis()); view?.invalidate() }
    override fun gone() {}

    fun dress(told: String, unit: Float) {
        coming?.takeIf { it !== pack }?.end()
        coming = Pack.open(app, told.toByteArray(), unit) { new ->
            if (new == null || new !== coming) return@open
            val at = shot?.x
            actor?.end()
            pack?.end()
            pack = new
            actor = Actor(new, this)
            if (inside && at != null) actor?.drop(at, floor).also { if (!on) actor?.stop() } else start()
        }
    }

    fun live(value: Boolean) { on = value; if (!value) actor?.stop() else if (inside) actor?.resume() else start() }

    /** As soon as there is a place, the pictures, and somebody to see it. */
    fun start() {
        if (inside || !on || (view?.width ?: 0) == 0) return
        val a = actor ?: return
        inside = true
        if (android.animation.ValueAnimator.areAnimatorsEnabled()) a.come(true) else a.appear((from + to) / 2)
    }

    fun ask(what: String) { actor?.ask(what) }
    fun write() { wants = true; ask("note") }
    fun grab() { actor?.grab() }
    fun drop(x: Float, y: Float) { actor?.drop(x, y) }
    fun end() { actor?.end(); actor = null; pack?.end(); coming?.end() }
}

@SuppressLint("ViewConstructor")
private class YardView(context: Context, private val yard: Yard) : View(context) {
    private val paper = BitmapFactory.decodeResource(resources, R.drawable.friend_sheet, BitmapFactory.Options().apply { inScaled = false })
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private var x0 = 0f
    private var y0 = 0f
    private var dx = 0f
    private var dy = 0f
    private var hx = 0f
    private var hy = 0f
    private var held = false

    init { yard.view = this }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { super.onSizeChanged(w, h, ow, oh); yard.start() }

    override fun onDraw(canvas: Canvas) {
        yard.shot?.let { if (it.held) { if (held) it.draw(canvas, hx, hy, yard.unit) } else it.draw(canvas, it.x, it.y, yard.unit) }
        yard.sheet?.let { hung(canvas, it) }
    }

    /** The sheet goes up to where it is out of the way, hangs there for a while, and falls. */
    private fun hung(canvas: Canvas, s: Yard.Hung) {
        val t = (SystemClock.uptimeMillis() - s.since) / 1000f
        val up = (t / 0.6f).coerceAtMost(1f).let { 1 - (1 - it) * (1 - it) }
        val falls = ((t - 9f) / 0.4f).coerceIn(0f, 1f)
        if (falls == 1f) { yard.sheet = null; return }
        val d = resources.displayMetrics.density
        val wide = s.wide + (min(128 * d, width * 0.5f) - s.wide) * up
        val high = wide * 0.86f
        canvas.save()
        canvas.translate(s.x.coerceIn(high * 0.65f, width - high * 0.65f), s.y + (8 * d + high / 2 - s.y) * up + falls * 30 * d)
        canvas.rotate(falls * 14)
        canvas.scale(wide / SHEET, wide / SHEET)
        if (falls > 0) canvas.saveLayerAlpha(-SHEET, -SHEET, SHEET, SHEET, ((1 - falls) * 255).toInt()) else canvas.save()
        val k = SHEET / 600f
        canvas.save(); canvas.scale(k, k); canvas.drawBitmap(paper, -paper.width / 2f, -paper.height / 2f, paint); canvas.restore()
        canvas.rotate(-2f)
        s.words.draw(canvas)
        canvas.restore()
        canvas.restore()
        if (up < 1f || falls > 0f) postInvalidateOnAnimation() else postInvalidateDelayed((9000 - t * 1000).toLong().coerceAtLeast(16))
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val s = yard.shot ?: return false
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val u = yard.unit
                if (kotlin.math.abs(e.x - s.x) > 56 * u || e.y < s.y - 118 * u) return false
                parent.requestDisallowInterceptTouchEvent(true)
                x0 = e.x; y0 = e.y; dx = s.x - e.x; dy = s.y - e.y; held = false
            }
            MotionEvent.ACTION_MOVE -> {
                if (!held && hypot(e.x - x0, e.y - y0) > ViewConfiguration.get(context).scaledTouchSlop) { held = true; yard.grab() }
                if (held) { hx = (e.x + dx).coerceIn(0f, width.toFloat()); hy = minOf(e.y + dy, yard.floor); invalidate() }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (held) { held = false; yard.drop(hx, hy) } else if (e.actionMasked == MotionEvent.ACTION_UP) yard.ask("touch")
        }
        return true
    }
}
