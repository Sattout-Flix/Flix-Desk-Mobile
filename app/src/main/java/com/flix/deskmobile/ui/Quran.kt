package com.flix.deskmobile.ui

import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.runtime.saveable.rememberSaveable
import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flix.deskmobile.Quran
import com.flix.deskmobile.Store
import com.flix.deskmobile.Surah
import com.flix.deskmobile.quran.Khatma
import androidx.compose.ui.focus.onFocusChanged
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

val QURAN_LISTS = listOf("قائمة" to "List", "شبكة" to "Grid")
val READ_THEMES = listOf("زجاج" to "Glass", "ورق" to "Paper", "ليل" to "Night")
val READ_LAYOUTS = listOf("آية آية" to "By verse", "السورة كاملة" to "Whole surah", "صفحات المصحف" to "Mushaf pages")
/** Pages unless something else was chosen since there are pages. */
fun readLayout(store: Store) = if (store.bool("read_pages", true)) 2 else store.int("read_layout", 1).coerceIn(0, 1)
fun readLayout(store: Store, layout: Int) { if (layout < 2) store.set("read_layout", layout); store.set("read_pages", layout == 2) }

fun digits(n: Int) = n.toString().map { '٠' + (it - '0') }.joinToString("")
/** Alone, a surah's name does not take the ending it has after "سورة". */
fun alone(s: Surah) = s.name.replace(Regex("[\u064B-\u0652]+$"), "")
private fun num(store: Store, n: Int) = if (store.english) "$n" else digits(n)
const val BASMALA = "بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ"

/** [mode]: "on" goes on reading, "wird" reads today's portion; without one it is only a look and does not move the reading place. */
private fun open(store: Store, verse: Int, go: (String) -> Unit, mode: String = "") {
    val surah = Quran.surahOf(store.context, verse)
    go("surah_${surah.number}_${verse - surah.start}_$mode")
}

fun place(store: Store, verse: Int): String {
    val s = Quran.surahOf(store.context, verse)
    return "${store.tr(alone(s), s.english)} ${num(store, verse - s.start + 1)}"
}

private fun juzName(store: Store, verse: Int) = Quran.juz(verse).let { store.tr("الجزء ${digits(it)}", "Juz $it") }

/** Where the khatma goes on, as a target for [Reader]. */
fun wirdTarget(store: Store): String {
    val k = Khatma(store)
    val verse = (store.int("wird_at", -1).takeIf { readLayout(store) != 2 && it in k.portion.first..k.portion.last } ?: k.next).coerceAtMost(6235)
    val surah = Quran.surahOf(store.context, verse)
    return "${surah.number}_${verse - surah.start}_wird"
}

private fun pagesIn(store: Store, n: Int) = if (store.english) (if (n == 1) "1 page" else "$n pages") else when (n) { 1 -> "صفحة واحدة"; 2 -> "صفحتان"; in 3..10 -> "$n صفحات"; else -> "$n صفحة" }

/** The pages of the part [i], counted from 0. */
private fun juzPages(store: Store, i: Int) = Quran.page(store.context, Quran.JUZ[i])..(if (i == 29) Khatma.PAGES else Quran.page(store.context, Quran.JUZ[i + 1] - 1))

// The cover keeps its deep green in both themes, like a bound mushaf.
private val COVER = listOf(Color(0xFF0E4A3E), Color(0xFF0A2C2C), Color(0xFF081A22))
private val COVER_GOLD = Color(0xFFE8CB87)

@Composable
private fun Cover(store: Store, go: (String) -> Unit) {
    val last = store.int("last_verse", -1)
    val shape = RoundedCornerShape(30.dp)
    Box(Modifier.fillMaxWidth().clip(shape).background(Brush.linearGradient(COVER)).girih(COVER_GOLD.copy(alpha = 0.22f)).border(1.dp, Brush.linearGradient(listOf(COVER_GOLD.copy(alpha = 0.9f), COVER_GOLD.copy(alpha = 0.2f))), shape)) {
        // The thin inner line of a cover.
        Box(Modifier.matchParentSize().padding(7.dp).border(1.dp, COVER_GOLD.copy(alpha = 0.35f), RoundedCornerShape(24.dp)))
        Column(Modifier.fillMaxWidth().padding(20.dp), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
            Glyph("quran", COVER_GOLD, 40.dp)
            if (store.english) Text("The Quran", color = COVER_GOLD, fontSize = 34.sp, fontWeight = FontWeight.Bold) else Naskh("القرآن الكريم", 42, color = COVER_GOLD)
            Rule(color = COVER_GOLD)
            Row(
                Modifier.fillMaxWidth().padding(top = 6.dp).glass(Glass(COVER_GOLD, true), 20).clickable { open(store, last.coerceAtLeast(0), go, "on") }.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(if (last >= 0) store.tr("تابع القراءة", "Continue reading") else store.tr("ابدأ القراءة", "Start reading"), color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text("${place(store, last.coerceAtLeast(0))} · ${juzName(store, last.coerceAtLeast(0))}", color = Color.White.copy(alpha = 0.75f), fontSize = 15.sp)
                }
                Text(store.tr("←", "→"), color = COVER_GOLD, fontSize = 24.sp)
            }
        }
    }
}

@Composable
private fun KhatmaCard(store: Store, version: Int, go: (String) -> Unit) {
    val g = LocalGlass.current
    var choosing by remember { mutableStateOf(false) }
    var moving by remember { mutableStateOf(false) }
    val k = remember(version) { Khatma(store) }
    if (!k.on) Line(store.tr("ابدأ ختمة", "Start a khatma"), store.tr("اختر كم صفحة في اليوم، واقرأها دفعة واحدة أو على مرات", "Choose pages a day; read them at once or a few at a time"), { choosing = true }) { Text("+", fontSize = 28.sp, color = g.gold) }
    else if (k.done) Card(lit = true) {
        Text(store.tr("مبروك، ختمت القرآن. تقبّل الله", "You finished the whole Quran"), fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(store.tr("ختمة جديدة", "Start again"), true) { Khatma.begin(store, k.rate) }
            Chip(store.tr("إغلاق", "Close"), false) { Khatma.stop(store) }
        }
    } else Card {
        val juz = Quran.juz(k.next)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(84.dp), Alignment.Center) {
                Canvas(Modifier.fillMaxSize().padding(5.dp)) {
                    val line = Stroke(7.dp.toPx(), cap = StrokeCap.Round)
                    drawArc(g.text.copy(alpha = 0.12f), 0f, 360f, false, style = line)
                    drawArc(g.gold, -90f, -360f * (k.read / 604f).coerceAtLeast(0.005f), false, style = line)
                }
                Text("${k.read * 100 / Khatma.PAGES}%", fontSize = 19.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(store.tr("قرأت ${juz - 1} من 30 جزءًا", "${juz - 1} of 30 juz read"), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(store.tr("${k.read} من 604 صفحة", "${k.read} of 604 pages"), fontSize = 17.sp, color = g.gold)
                Soft(juzPages(store, juz - 1).let { store.tr("أنت في الجزء $juz، صفحاته من ${it.first} إلى ${it.last}", "You are in juz $juz, pages ${it.first} to ${it.last}") })
            }
        }
        Spacer(Modifier.height(12.dp))
        // One piece for each juz, filled as far as it is read.
        CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Rtl) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(2.dp)) {
                repeat(30) { i ->
                    val p = juzPages(store, i)
                    val part = ((k.read - p.first + 1) / p.count().toFloat()).coerceIn(0f, 1f)
                    Box(Modifier.weight(1f).height(9.dp).clip(RoundedCornerShape(3.dp)).background(g.text.copy(alpha = 0.13f))) { Box(Modifier.fillMaxWidth(part).fillMaxHeight().background(g.gold)) }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Day(store, k)
        Spacer(Modifier.height(6.dp))
        Soft((if (k.next == 0) store.tr("تبدأ من ", "It begins at ") else store.tr("تتابع من ", "It goes on at ")) + place(store, k.next) + store.tr("، الصفحة ${k.page}", ", page ${k.page}") + " · " + store.tr("تختم في نحو ${daysIn(store, k.days)}", "about ${daysIn(store, k.days)} to the end"))
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(if (k.next == 0) store.tr("ابدأ القراءة", "Start") else store.tr("تابع من مكانك", "Go on"), true) { go("wird") }
            Chip(store.tr("عدّل مكانك", "Move your place"), false) { moving = true }
            Chip("⋯", false) { choosing = true }
        }
    }
    if (moving) Sheet({ moving = false }, stays = true) {
        Text(store.tr("إلى أين وصلت؟", "How far are you?"), fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Soft(store.tr("إن قرأت في مصحف ورقي مثلًا. الصفحات بترقيم مصحف المدينة.", "If you read in a printed mushaf, say. Pages are those of the Medina mushaf."))
        val starts = Quran.pages(store.context)
        fun to(page: Int) = k.reach(if (page > Khatma.PAGES) Khatma.WHOLE else starts[page - 1])
        Stepper(store.tr("أتابع من الصفحة", "Go on at page"), k.page, "${k.page}", range = 1..Khatma.PAGES) { to(it) }
        androidx.compose.material3.Slider(k.page.toFloat(), { to(it.toInt()) }, valueRange = 1f..604f, colors = androidx.compose.material3.SliderDefaults.colors(thumbColor = g.accent, activeTrackColor = g.accent, inactiveTrackColor = g.text.copy(alpha = 0.15f)))
        Soft(place(store, k.next.coerceAtMost(6235)) + " · " + juzName(store, k.next.coerceAtMost(6235)))
    }
    if (choosing) Sheet({ choosing = false }, stays = k.on) {
        var wish by remember { mutableIntStateOf(20) }
        // 1: start again, 2: stop. Both lose the progress, so they ask.
        var sure by remember { mutableIntStateOf(0) }
        val rate = if (k.on) k.rate else wish
        val rest = if (k.on) (Khatma.PAGES - k.read).coerceAtLeast(1) else Khatma.PAGES
        fun pick(n: Int) { if (k.on) { store.set("khatma_rate", n); store.set("khatma_left", 0) } else wish = n }
        Text(store.tr("كم صفحة في اليوم؟", "How many pages a day?"), fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Stepper(store.tr("في اليوم", "A day"), rate, pagesIn(store, rate), range = 1..604) { pick(it) }
        Chips(listOf(2, 4, 8, 10, 20, 40).map { it to pagesIn(store, it) }, { it == rate }) { pick(it) }
        Soft(store.tr("الجزء نحو 20 صفحة. بهذا العدد تختم في نحو ${daysIn(store, (rest + rate - 1) / rate)}.", "A juz is about 20 pages. This way it takes about ${daysIn(store, (rest + rate - 1) / rate)}."))
        Text(store.tr("أو اختر المدة", "Or choose how long"), fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Chips(listOf(7, 15, 30, 60, 90, 180, 365).map { it to daysIn(store, it) }, { Khatma.rate(rest, it) == rate }) { pick(Khatma.rate(rest, it)) }
        WirdReminder(store, rate)
        if (!k.on) Chip(store.tr("ابدأ الختمة", "Start"), true) { Khatma.begin(store, wish); choosing = false }
        else if (sure == 0) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(store.tr("ابدأ من جديد", "Start again"), false) { sure = 1 }
            Chip(store.tr("إلغاء الختمة", "Stop"), false) { sure = 2 }
        } else Card(lit = true) {
            Text(store.tr("هل أنت متأكد؟ سيُمحى تقدّمك في هذه الختمة.", "Sure? The progress of this khatma will be lost."), fontSize = 17.sp)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip(if (sure == 1) store.tr("نعم، من جديد", "Yes, start again") else store.tr("نعم، إلغاء", "Yes, stop it"), true) { if (sure == 1) Khatma.begin(store, k.rate) else Khatma.stop(store); choosing = false }
                Chip(store.tr("لا", "No"), false) { sure = 0 }
            }
        }
    }
}

/** Once a day, or every few hours with a few pages each time. */
@Composable
private fun WirdReminder(store: Store, rate: Int) {
    val on = store.bool("wird_on", false)
    val every = store.int("wird_every", 0)
    Toggle(store.tr("تذكير بالورد", "Reminder"), store.tr("يتوقف وحده عندما تكمل ورد اليوم", "It stops once the day's pages are read"), on) { store.set("wird_on", it) }
    if (!on) return
    Chips(listOf(0 to store.tr("مرة في اليوم", "Once a day"), 1 to store.tr("كل ساعة", "Every hour"), 2 to store.tr("كل ساعتين", "Every 2 hours"), 3 to store.tr("كل 3 ساعات", "Every 3 hours")), { it == every }) { store.set("wird_every", it) }
    val from = store.int("wird_hour", 20)
    val until = store.int("wird_until", 22)
    Stepper(if (every == 0) store.tr("الساعة", "At") else store.tr("من الساعة", "From"), from, "$from:00", range = 0..23) { store.set("wird_hour", it) }
    if (every > 0) {
        Stepper(store.tr("حتى الساعة", "Until"), until, "$until:00", range = 0..23) { store.set("wird_until", it) }
        val times = Khatma.hours(store).size
        if (times > 1) Soft(store.tr("$times مرات في اليوم، نحو ${pagesIn(store, Khatma.rate(rate, times))} في كل مرة", "$times times a day, about ${pagesIn(store, Khatma.rate(rate, times))} each time"))
    }
}

/** One line of the index: star, name, and a hairline under it. */
@Composable
private fun IndexRow(number: String, name: String, sub: String, end: String, english: Boolean, onClick: () -> Unit) {
    val g = LocalGlass.current
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable(onClick = onClick).padding(horizontal = 6.dp)) {
        Row(Modifier.padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Medallion(number, 48.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                if (english) Text(name, fontSize = 20.sp) else Naskh(name, 25)
                Soft(sub)
            }
            Soft(end)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Brush.horizontalGradient(listOf(Color.Transparent, g.gold.copy(alpha = 0.35f), Color.Transparent))))
    }
}

@Composable
fun QuranIndex(store: Store, version: Int, go: (String) -> Unit) {
    val context = LocalContext.current
    val surahs = remember { Quran.surahs(context) }
    var words by remember { mutableStateOf("") }
    // Null while it is being looked up, away from the drawing thread.
    val found by produceState<List<Int>?>(null, words) { value = null; value = withContext(Dispatchers.Default) { Quran.search(context, words) } }
    var focused by remember { mutableStateOf(false) }
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    var tab by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }
    val searching = words.trim().length >= 2
    val seeking = focused || searching
    androidx.activity.compose.BackHandler(seeking) { words = ""; focus.clearFocus() }
    val grid = store.int("quran_list", 0) == 1 && tab == 0 && !searching
    val whole: androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(maxLineSpan) }

    LazyVerticalGrid(
        GridCells.Fixed(if (grid) 3 else 1),
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 10.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(if (grid) 10.dp else 0.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(span = whole) {
            Column(Modifier.padding(bottom = 6.dp), Arrangement.spacedBy(12.dp)) {
                // The field moves to the top once it is used, so the results have the screen.
                if (!seeking) { Cover(store, go); KhatmaCard(store, version, go) }
                OutlinedTextField(words, { words = it }, Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }, singleLine = true,
                    trailingIcon = if (seeking) ({ Box(Modifier.size(48.dp).clickable { words = ""; focus.clearFocus() }, Alignment.Center) { Text("✕", fontSize = 18.sp) } }) else null,
                    placeholder = { Text(store.tr("ابحث في الآيات", "Search the verses")) }, shape = RoundedCornerShape(20.dp))
                if (!searching) Chips(listOf(0 to store.tr("السور", "Surahs"), 1 to store.tr("الأجزاء", "Juz"), 2 to store.tr("العلامات", "Bookmarks")), { it == tab }) { tab = it }
            }
        }
        if (searching) {
            val list = found
            item(span = whole) { Soft(when { list == null -> store.tr("جارٍ البحث…", "Searching…"); list.isEmpty() -> store.tr("لا توجد نتائج", "Nothing found"); else -> store.tr("النتائج: ${list.size} آية", "Results: ${list.size}") }) }
            items(list.orEmpty(), span = { GridItemSpan(maxLineSpan) }) { i -> VerseCard(store, i, go) }
        } else when (tab) {
            1 -> items(30) { i ->
                val start = Quran.JUZ[i]
                IndexRow(num(store, i + 1), store.tr("الجزء ${digits(i + 1)}", "Juz ${i + 1}"), Quran.bareStart(context, start), juzPages(store, i).let { place(store, start) + "\n" + store.tr("ص ${digits(it.first)} – ${digits(it.last)}", "p. ${it.first} – ${it.last}") }, store.english) { open(store, start, go) }
            }
            2 -> {
                val marks = store.string("marks", "").split(',').mapNotNull { it.toIntOrNull() }.filter { it in 0..6235 }.sorted()
                if (marks.isEmpty()) item(span = whole) { Soft(store.tr("المس أي آية أثناء القراءة لتضع عليها علامة", "Tap a verse while reading to bookmark it"), Modifier.padding(12.dp)) }
                items(marks, span = { GridItemSpan(maxLineSpan) }) { i -> VerseCard(store, i, go) }
            }
            else -> items(surahs, key = { it.number }) { s: Surah ->
                if (grid) SurahTile(store, s) { go("surah_${s.number}_0") } else SurahRow(store, s) { go("surah_${s.number}_0") }
            }
        }
    }
}

@Composable
private fun VerseCard(store: Store, i: Int, go: (String) -> Unit) {
    Card(Modifier.padding(vertical = 5.dp), onClick = { open(store, i, go) }) {
        Text(Quran.verses(store.context)[i], Modifier.fillMaxWidth(), fontFamily = naskh, fontSize = 22.sp, lineHeight = 46.sp, style = TextStyle(textDirection = TextDirection.Rtl))
        Text(place(store, i), color = LocalGlass.current.gold, fontSize = 15.sp)
    }
}

/** The framed heading a mushaf opens each surah with. */
@Composable
fun SurahBanner(store: Store, surah: Surah, gold: Color, ink: Color, height: androidx.compose.ui.unit.Dp = 92.dp) {
    Box(Modifier.fillMaxWidth().height(height), Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            drawRoundRect(gold.copy(alpha = 0.10f), cornerRadius = CornerRadius(10.dp.toPx()))
            drawRoundRect(gold, cornerRadius = CornerRadius(10.dp.toPx()), style = Stroke(1.6.dp.toPx()))
            // The name's own frame, pointed at both ends.
            val m = 8.dp.toPx()
            val tip = 22.dp.toPx()
            val side = 58.dp.toPx()
            val frame = Path().apply {
                moveTo(side, h / 2)
                quadraticTo(side + tip * 0.7f, h / 2 - m, side + tip, m)
                lineTo(w - side - tip, m)
                quadraticTo(w - side - tip * 0.7f, h / 2 - m, w - side, h / 2)
                quadraticTo(w - side - tip * 0.7f, h / 2 + m, w - side - tip, h - m)
                lineTo(side + tip, h - m)
                quadraticTo(side + tip * 0.7f, h / 2 + m, side, h / 2)
                close()
            }
            drawPath(frame, gold.copy(alpha = 0.12f))
            drawPath(frame, gold, style = Stroke(1.2.dp.toPx()))
            for (x in listOf(side / 2 + 2.dp.toPx(), w - side / 2 - 2.dp.toPx())) {
                drawPath(starPath(Offset(x, h / 2), minOf(25.dp.toPx(), h * 0.42f)), gold.copy(alpha = 0.14f))
                drawPath(starPath(Offset(x, h / 2), minOf(25.dp.toPx(), h * 0.42f)), gold, style = Stroke(1.2.dp.toPx()))
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.width(52.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(num(store, surah.count), color = ink, fontSize = 13.sp, lineHeight = 15.sp)
                Text(store.tr("آية", "verses"), color = ink, fontSize = 11.sp, lineHeight = 13.sp)
            }
            Naskh("سورة ${surah.name}", if (height < 80.dp) 25 else 30, Modifier.weight(1f), ink, TextAlign.Center)
            Text(store.tr(if (surah.meccan) "مكية" else "مدنية", if (surah.meccan) "Meccan" else "Medinan"), Modifier.width(52.dp), color = ink, fontSize = if (store.english) 9.sp else 12.sp, textAlign = TextAlign.Center, maxLines = 1)
        }
    }
}

fun inkOf(theme: Int, g: Glass) = when (theme) { 1 -> Color(0xFF2B2414); 2 -> Color(0xFFD9D4C5); else -> g.text }
fun goldOf(theme: Int, g: Glass) = when (theme) { 1 -> Color(0xFF7A5510); 2 -> Color(0xFFC9A95F); else -> g.gold }

/** A page with the double gold line of a mushaf. */
fun Modifier.leaf(theme: Int, g: Glass): Modifier {
    val shape = RoundedCornerShape(22.dp)
    val gold = goldOf(theme, g)
    return clip(shape).then(
        when (theme) { 1 -> Modifier.background(Color(0xFFF8F1DD)); 2 -> Modifier.background(Color.Black); else -> Modifier.glass(g, 22) }
    ).border(2.dp, gold.copy(alpha = 0.75f), shape).padding(6.dp).border(1.dp, gold.copy(alpha = 0.45f), RoundedCornerShape(17.dp)).padding(1.dp).clip(RoundedCornerShape(16.dp))
}

/** The reading page in small, with the opening of al-Baqarah. */
@Composable
fun ReaderPicture(store: Store, theme: Int, layout: Int) {
    val g = LocalGlass.current
    val surah = Quran.surahs(store.context)[1]
    val verses = Quran.verses(store.context)
    fun text(range: IntRange) = buildAnnotatedString {
        for (v in range) {
            append(verses[surah.start + v] + "\u00A0")
            withStyle(SpanStyle(color = goldOf(theme, g))) { append("\u06DD" + digits(v + 1) + " ") }
        }
    }
    Box(Modifier.fillMaxSize().background(g.ground).background(Brush.linearGradient(listOf(g.accent.copy(alpha = 0.3f), Color(0xFF4C6FE0).copy(alpha = 0.3f)))).padding(8.dp).leaf(theme, g)) {
        if (layout == 2) {
            Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp)) {
                SurahBanner(store, surah, goldOf(theme, g), inkOf(theme, g), 66.dp)
                Text(text(0..4), Modifier.fillMaxWidth().weight(1f), color = inkOf(theme, g), fontFamily = naskh, fontSize = 23.sp, lineHeight = 48.sp, textAlign = TextAlign.Justify, style = TextStyle(textDirection = TextDirection.Rtl), overflow = androidx.compose.ui.text.style.TextOverflow.Clip)
                Text("﴿ ${digits(2)} ﴾", Modifier.fillMaxWidth(), color = goldOf(theme, g), fontSize = 18.sp, textAlign = TextAlign.Center)
            }
            return@Box
        }
        Column(Modifier.padding(12.dp)) {
            SurahBanner(store, surah, goldOf(theme, g), inkOf(theme, g))
            Spacer(Modifier.height(10.dp))
            (if (layout == 1) listOf(0..5) else listOf(0..0, 1..1, 2..2, 3..3)).forEach { range ->
                Text(text(range), Modifier.fillMaxWidth(), color = inkOf(theme, g), fontFamily = naskh, fontSize = 27.sp, lineHeight = 56.sp, textAlign = TextAlign.Justify, style = TextStyle(textDirection = TextDirection.Rtl))
                if (layout != 1) Box(Modifier.fillMaxWidth().padding(vertical = 5.dp).height(2.dp).background(goldOf(theme, g).copy(alpha = 0.5f)))
            }
        }
    }
}

/** The index in small. */
@Composable
fun IndexPicture(store: Store, grid: Boolean) {
    val g = LocalGlass.current
    val surahs = Quran.surahs(store.context)
    Column(Modifier.fillMaxSize().background(g.ground).padding(12.dp), Arrangement.spacedBy(if (grid) 10.dp else 0.dp)) {
        if (grid) surahs.take(12).chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { row.forEach { s -> Box(Modifier.weight(1f)) { SurahTile(store, s) {} } } }
        } else surahs.take(6).forEach { SurahRow(store, it) {} }
    }
}

@Composable
private fun SurahTile(store: Store, s: Surah, onClick: () -> Unit) = Card(onClick = onClick) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Medallion(num(store, s.number), 42.dp)
        if (store.english) Text(s.english, fontSize = 15.sp, maxLines = 1) else Naskh(alone(s), 21)
    }
}

@Composable
private fun SurahRow(store: Store, s: Surah, onClick: () -> Unit) = IndexRow(
    num(store, s.number), store.tr(alone(s), s.english), store.tr("${if (s.meccan) "مكية" else "مدنية"} · ${digits(s.count)} آية", "${if (s.meccan) "Meccan" else "Medinan"} · ${s.count} verses"),
    Quran.page(store.context, s.start).let { store.tr("ص ${digits(it)}", "p. $it") }, store.english, onClick,
)

/** [target] is "surah_verse_mode", the verse counted from 0 within the surah; for the mode see [open]. */
@Composable
fun Reader(store: Store, version: Int, target: String, go: (String) -> Unit) {
    val parts = target.split('_')
    val mode = parts.getOrElse(2) { "" }
    val pages = readLayout(store) == 2
    // The verse one stands at, counted through the whole Quran, so that a change of layout stays there.
    val spot = rememberSaveable { mutableIntStateOf(Quran.surahs(store.context)[parts[0].toInt() - 1].let { it.start + (parts.getOrNull(1)?.toIntOrNull() ?: 0).coerceIn(0, it.count - 1) }) }
    var options by remember { mutableStateOf(false) }
    val size = remember(pages) { TextSize(store, pages) }
    if (pages) PageReader(store, version, spot, mode, size) { options = true }
    else {
        val from = remember { spot.intValue }
        val surah = Quran.surahOf(store.context, from)
        SurahReader(store, version, "${surah.number}_${from - surah.start}_$mode", size, go, { spot.intValue = it }) { options = true }
    }
    if (options) Sheet({ options = false }, stays = true) {
        ReadingPictures(store)
        if (pages) Toggle(store.tr("الصفحة كاملة على الشاشة", "The whole page on the screen"), store.tr("حجم الخط يضبط نفسه. بدونه تختار الحجم وتمرّر الصفحة", "The text sizes itself. Without it you choose the size and scroll"), store.bool("read_fit", true)) { store.set("read_fit", it) }
        Stepper(store.tr("حجم الخط", "Text size"), size.now, if (size.whole) store.tr("تلقائي", "By itself") else "${size.now}", 2, 1..99) { size.set(it) }
        Soft(store.tr("أو قرّب إصبعين على الصفحة وأبعدهما.", "Or pinch the page with two fingers."))
    }
}

/** A surah from beginning to end, to scroll through. */
@Composable
private fun SurahReader(store: Store, version: Int, target: String, sizes: TextSize, go: (String) -> Unit, onPlace: (Int) -> Unit, onOptions: () -> Unit) {
    val context = LocalContext.current
    val g = LocalGlass.current
    val parts = target.split('_')
    val surah = Quran.surahs(context)[parts[0].toInt() - 1]
    val mode = parts.getOrElse(2) { "" }
    val khatma = remember(version) { Khatma(store) }
    val today = if (mode == "wird" && khatma.on && !khatma.done) khatma.portion else null
    val verses = Quran.verses(context)
    val theme = store.int("read_theme", 0)
    val layout = store.int("read_layout", 1)
    val flowing = layout == 1
    val size = sizes.now
    val chunk = if (flowing) 8 else 1
    val startVerse = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, surah.count - 1) ?: 0
    // The portion's last verse ends its item, so that its button can stand right after it.
    val stop = today?.let { it.last - surah.start }?.takeIf { it in 0 until surah.count }
    val groups = remember(chunk, stop) {
        (0 until surah.count).chunked(chunk).flatMap { group -> if (stop != null && stop in group && stop != group.last()) group.partition { it <= stop }.toList() else listOf(group) }
    }
    // Item 0 is the heading, so a verse sits one further down.
    val state = rememberLazyListState(if (startVerse == 0) 0 else groups.indexOfFirst { startVerse in it } + 1)
    var picked by remember { mutableStateOf<Int?>(null) }

    val ink = inkOf(theme, g)
    val gold = goldOf(theme, g)
    val marked = remember(version) { store.string("marks", "").split(',').mapNotNull { it.toIntOrNull() }.toSet() }
    val marker = when (theme) { 1 -> Color(0xFFB23A0A); 2 -> Color(0xFFFFA552); else -> g.accentText }

    // In the flowing layout one item holds several verses; its drawn text tells where each begins.
    val laid = remember(layout, size) { mutableStateMapOf<Int, Pair<TextLayoutResult, IntArray>>() }
    // The verse to stand at, and where the list came to rest on it.
    val spot = rememberSaveable { mutableIntStateOf(startVerse) }
    var landed by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    // Only looked at, a verse does not move the reading place; reading on for a screen does.
    var reading by rememberSaveable { mutableStateOf(mode == "on") }
    val watch = remember {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            var way = 0f
            override fun onPostScroll(consumed: Offset, available: Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): Offset {
                way += kotlin.math.abs(consumed.y)
                if (way > state.layoutInfo.viewportSize.height) reading = true
                return Offset.Zero
            }
        }
    }
    // The verse that was asked for is shown for a moment.
    var shown by remember { mutableIntStateOf(if (mode == "" && startVerse > 0) startVerse else -1) }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(3500); shown = -1 }

    fun here(): Int {
        val row = state.firstVisibleItemIndex - 1
        if (row < 0) return surah.start
        // Not moved since: the very verse that was opened, also when others share its line.
        if (landed == state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset) return surah.start + spot.intValue
        val first = groups.getOrNull(row)?.first() ?: return surah.start + surah.count - 1
        val (text, ends) = laid[row]?.takeIf { flowing } ?: return surah.start + first
        val line = text.getLineForVerticalPosition(state.firstVisibleItemScrollOffset + text.size.height / text.lineCount * 0.4f)
        val end = text.getLineEnd(line)
        // The first verse that begins on the top line, or else the one it is in the middle of.
        val at = ends.indices.firstOrNull { i -> (if (i == 0) 0 else ends[i - 1]) in text.getLineStart(line) until end } ?: ends.indexOfFirst { text.getLineStart(line) < it }
        return surah.start + (first + at.coerceAtLeast(0)).coerceAtMost(surah.count - 1)
    }

    // On opening, and when the layout or the text size changes under the reader.
    LaunchedEffect(layout, size) {
        val verse = spot.intValue
        if (verse == 0) return@LaunchedEffect
        val row = groups.indexOfFirst { verse in it }
        val within = verse - groups[row].first()
        state.scrollToItem(row + 1)
        if (flowing && within > 0) {
            val (text, ends) = snapshotFlow { laid[row] }.filterNotNull().first()
            state.scrollToItem(row + 1, text.getLineTop(text.getLineForOffset(ends[within - 1])).toInt())
        }
        landed = state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset
    }
    // Kept on leaving the page, on leaving the app from it, and through a rotation.
    fun keep() {
        val verse = here()
        spot.intValue = verse - surah.start
        landed = state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset
        onPlace(verse)
        if (mode == "wird") store.set("wird_at", verse) else if (reading) store.set("last_verse", verse)
    }
    DisposableEffect(surah.number, layout, size) {
        val life = (context as androidx.activity.ComponentActivity).lifecycle
        val leaving = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_STOP) keep() }
        life.addObserver(leaving)
        onDispose {
            life.removeObserver(leaving)
            keep()
            landed = null
        }
    }

    Column(Modifier.fillMaxSize().padding(top = 6.dp, bottom = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BackMark()
            Spacer(Modifier.width(10.dp))
            Text(store.tr(alone(surah), surah.english), Modifier.weight(1f), color = g.soft, fontSize = 16.sp, maxLines = 1)
            val juz by remember(surah.number, layout, size) { derivedStateOf { Quran.juz(here()) } }
            Text(store.tr("الجزء ${digits(juz)}", "Juz $juz"), color = g.gold, fontSize = 16.sp)
            Spacer(Modifier.width(10.dp))
            SizeButtons(store, sizes)
            Spacer(Modifier.width(8.dp))
            LookButton(store, onOptions)
        }
        if (today != null) Text(store.tr("ورد اليوم حتى ", "Today's portion ends at ") + place(store, today.last), Modifier.fillMaxWidth().padding(top = 2.dp), color = g.gold, fontSize = 15.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Box(Modifier.weight(1f).fillMaxWidth().pinch(sizes).nestedScroll(watch).leaf(theme, g)) {
            LazyColumn(Modifier.fillMaxSize(), state, contentPadding = PaddingValues(horizontal = 13.dp, vertical = 12.dp)) {
                item {
                    Column {
                        SurahBanner(store, surah, gold, ink)
                        if (surah.number != 1 && surah.number != 9) Text(BASMALA, Modifier.fillMaxWidth().padding(vertical = 8.dp), color = ink, fontFamily = naskh, fontSize = size.coerceAtMost(34).sp, textAlign = TextAlign.Center, maxLines = 1)
                        else Spacer(Modifier.height(12.dp))
                    }
                }
                items(groups.size) { row ->
                    val group = groups[row]
                    val ends = IntArray(group.size)
                    val text = buildAnnotatedString {
                        group.forEachIndexed { i, v ->
                            if (v == shown) withStyle(SpanStyle(background = gold.copy(alpha = 0.25f))) { append(verses[surah.start + v]) } else append(verses[surah.start + v])
                            append('\u00A0')
                            // U+06DD draws its rosette around the digits that follow it.
                            withStyle(SpanStyle(color = if (surah.start + v in marked) marker else gold)) { append("\u06DD" + digits(v + 1)) }
                            append(' ')
                            ends[i] = length
                        }
                    }
                    var drawn by remember { mutableStateOf<TextLayoutResult?>(null) }
                    Text(text, Modifier.fillMaxWidth().pointerInput(surah.number, chunk) {
                        detectTapGestures { at ->
                            val offset = drawn?.getOffsetForPosition(at) ?: 0
                            picked = surah.start + group[ends.indexOfFirst { offset < it }.let { if (it < 0) group.lastIndex else it }]
                        }
                    }, color = ink, fontFamily = naskh, fontSize = size.sp, lineHeight = (size * 2.1f).sp,
                        // Few large words on a line would be torn apart.
                        textAlign = if (size > 38) TextAlign.Start else TextAlign.Justify,
                        onTextLayout = { drawn = it; laid[row] = it to ends }, style = TextStyle(textDirection = TextDirection.Rtl))
                    if (today != null && group.last() == stop) Column(Modifier.fillMaxWidth().padding(vertical = 14.dp), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
                        Rule(color = gold)
                        Text(store.tr("هنا ينتهي ورد اليوم", "Today's portion ends here"), color = ink, fontSize = 17.sp)
                        Chip(store.tr("تمّ الورد ✓", "Done ✓"), true) { khatma.reach(today.last + 1); go("quran") }
                        Rule(color = gold)
                    } else if (!flowing) Box(Modifier.fillMaxWidth().padding(vertical = 6.dp).height(1.dp).background(gold.copy(alpha = 0.25f)))
                }
                item {
                    // Going from one surah to the next is reading on.
                    val next = if (mode == "wird") mode else "on"
                    Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        if (surah.number > 1) Chip(store.tr("السورة السابقة", "Previous"), false) { keep(); go("surah_${surah.number - 1}_0_$next") } else Spacer(Modifier)
                        if (surah.number < 114) Chip(store.tr("السورة التالية", "Next"), true) { keep(); go("surah_${surah.number + 1}_0_$next") }
                    }
                }
            }
        }
    }

    picked?.let { VerseSheet(store, it, mode) { picked = null } }
}

/** A verse that was touched: to stop at, to mark, to share, and what it means. */
@Composable
fun VerseSheet(store: Store, verse: Int, mode: String, onClose: () -> Unit) {
    val context = LocalContext.current
    val g = LocalGlass.current
    val marks = store.string("marks", "").split(',').mapNotNull { it.toIntOrNull() }
    val khatma = Khatma(store)
    var said by remember { mutableStateOf("") }
    Sheet(onClose, stays = true) {
        Text(Quran.verses(context)[verse], Modifier.fillMaxWidth(), fontFamily = naskh, fontSize = 24.sp, lineHeight = 52.sp, textAlign = TextAlign.Center)
        Text("${place(store, verse)} · ${juzName(store, verse)} · ${Quran.page(context, verse).let { store.tr("الصفحة ${digits(it)}", "page $it") }}", color = g.gold, fontSize = 15.sp)
        if (said.isNotEmpty()) Text(said, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Chips(buildList {
            add(0 to store.tr("توقفت هنا", "I stopped here"))
            // Reading something else while a khatma runs, both places can be meant.
            if (khatma.on && mode != "wird") add(1 to store.tr("الختمة وصلت إلى هنا", "The khatma is here"))
            add(2 to if (verse in marks) store.tr("إزالة العلامة", "Unmark") else store.tr("وضع علامة", "Bookmark"))
            add(3 to store.tr("مشاركة", "Share"))
        }, { it == 0 || it == 2 && verse in marks }) {
            when (it) {
                0, 1 -> {
                    if (it == 1 || mode == "wird" && khatma.on) khatma.reach(verse + 1) else store.set("last_verse", (verse + 1).coerceAtMost(6235))
                    said = store.tr("✓ حُفظ مكانك. ستتابع من الآية التي بعدها.", "✓ Kept. You will go on at the next verse.")
                }
                2 -> store.set("marks", (if (verse in marks) marks - verse else marks + verse).joinToString(","))
                else -> {
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "﴿${Quran.verses(context)[verse]}﴾ [${place(store, verse)}]")
                    context.startActivity(Intent.createChooser(send, null))
                }
            }
        }
        Rule()
        Text(store.tr("التفسير الميسر", "Al-Muyassar tafsir"), fontSize = 18.sp, color = g.gold)
        Text(Quran.tafsir(context)[verse], fontSize = 18.sp, lineHeight = 32.sp)
    }
}
