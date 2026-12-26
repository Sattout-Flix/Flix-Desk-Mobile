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
import com.flix.deskmobile.quran.Portion
import androidx.compose.ui.focus.onFocusChanged
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

val QURAN_LISTS = listOf("قائمة" to "List", "شبكة" to "Grid")
val READ_THEMES = listOf("زجاج" to "Glass", "ورق" to "Paper", "ليل" to "Night")
val READ_LAYOUTS = listOf("آية آية" to "By verse", "متصل كالمصحف" to "Flowing")

private fun digits(n: Int) = n.toString().map { '٠' + (it - '0') }.joinToString("")
/** Alone, a surah's name does not take the ending it has after "سورة". */
private fun alone(s: Surah) = s.name.replace(Regex("[\u064B-\u0652]+$"), "")
private fun num(store: Store, n: Int) = if (store.english) "$n" else digits(n)
private const val BASMALA = "بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ"

/** [mode]: "on" goes on reading, "wird" reads today's portion; without one it is only a look and does not move the reading place. */
private fun open(store: Store, verse: Int, go: (String) -> Unit, mode: String = "") {
    val surah = Quran.surahOf(store.context, verse)
    go("surah_${surah.number}_${verse - surah.start}_$mode")
}

private fun place(store: Store, verse: Int): String {
    val s = Quran.surahOf(store.context, verse)
    return "${store.tr(alone(s), s.english)} ${num(store, verse - s.start + 1)}"
}

private fun juzName(store: Store, verse: Int) = Quran.juz(verse).let { store.tr("الجزء ${digits(it)}", "Juz $it") }

/** The portion is read. What was before is kept, for a tap by mistake. */
private fun finish(store: Store, today: Portion) {
    store.set("khatma_undo", "${store.today().toEpochDay()},${store.int("khatma_next", 0)},${store.int("khatma_left", 0)}")
    val whole = today.last >= 6235
    store.set("khatma_next", if (whole) 0 else today.last + 1)
    store.set("khatma_left", if (whole) 0 else (store.int("khatma_left", 1) - 1).coerceAtLeast(1))
}

/** Today's part of the khatma, or null when none is running. */
private fun portion(store: Store): Portion? {
    val days = store.int("khatma_left", 0)
    if (days <= 0) return null
    val lengths = Quran.verses(store.context).map { it.length }.toIntArray()
    return Khatma.plan(lengths, days, store.int("khatma_next", 0).coerceIn(0, lengths.lastIndex)).first()
}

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
private fun KhatmaCard(store: Store, go: (String) -> Unit) {
    val g = LocalGlass.current
    var choosing by remember { mutableStateOf(false) }
    val today = portion(store)
    if (today == null) {
        Line(store.tr("ابدأ ختمة", "Start a khatma"), store.tr("اختر المدة والتطبيق بيقسّم الورد", "Pick how long; the app splits it"), { choosing = true }) { Text("+", fontSize = 28.sp, color = g.gold) }
    } else {
        val done = store.int("khatma_next", 0) / 6236f
        Card {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(84.dp), Alignment.Center) {
                    Canvas(Modifier.fillMaxSize().padding(5.dp)) {
                        val line = Stroke(7.dp.toPx(), cap = StrokeCap.Round)
                        drawArc(g.text.copy(alpha = 0.12f), 0f, 360f, false, style = line)
                        drawArc(g.gold, -90f, -360f * done.coerceAtLeast(0.005f), false, style = line)
                    }
                    Text("${(done * 100).toInt()}%", fontSize = 19.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(store.tr("ورد اليوم", "Today's portion"), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text("${place(store, today.first)} ${store.tr("←", "→")} ${place(store, today.last)}", fontSize = 16.sp)
                    Soft(store.tr("باقي للختمة: ", "Left: ") + daysIn(store, store.int("khatma_left", 0)))
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // Goes on where the portion was left.
                Chip(store.tr("اقرأ", "Read"), true) { open(store, store.int("wird_at", -1).takeIf { it in today.first..today.last } ?: today.first, go, "wird") }
                Chip(store.tr("تمّ الورد ✓", "Done ✓"), false) { finish(store, today) }
                Chip("⋯", false) { choosing = true }
            }
        }
    }
    val undo = store.string("khatma_undo", "").split(',').mapNotNull { it.toIntOrNull() }
    if (undo.size == 3 && undo[0].toLong() == store.today().toEpochDay()) Row(verticalAlignment = Alignment.CenterVertically) {
        Soft(if (today == null) store.tr("مبروك، ختمت القرآن. الله يتقبّل", "You finished the whole Quran") else store.tr("تمّ ورد اليوم، الله يتقبّل", "Today's portion is done"), Modifier.weight(1f))
        Chip(store.tr("تراجع", "Undo"), false) { store.set("khatma_next", undo[1]); store.set("khatma_left", undo[2]); store.set("khatma_undo", "") }
    }
    if (choosing) Sheet({ choosing = false }, stays = today != null) {
        var length by remember { mutableIntStateOf(30) }
        // 1: start again, 2: stop. Both lose the progress, so they ask.
        var sure by remember { mutableIntStateOf(0) }
        Text(if (today == null) store.tr("مدة الختمة", "Khatma length") else store.tr("خلّص الباقي خلال", "Finish the rest in"), fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Chips(listOf(7, 15, 30, 60, 90, 180, 365).map { it to daysIn(store, it) }, { it == if (today == null) length else store.int("khatma_left", 0) }) {
            if (today == null) length = it else store.set("khatma_left", it)
        }
        if (today != null) Soft(store.tr("تقدّمك بيضل، وبس الورد بيتغيّر", "Your progress stays; only the portion changes"))
        Toggle(store.tr("تذكير يومي", "Daily reminder"), null, store.bool("wird_on", false)) { store.set("wird_on", it) }
        Stepper(store.tr("ساعة التذكير", "Reminder hour"), store.int("wird_hour", 20), "${store.int("wird_hour", 20)}:00", range = 0..23) { store.set("wird_hour", it) }
        if (today == null) Chip(store.tr("ابدأ الختمة", "Start"), true) {
            store.set("khatma_undo", ""); store.set("khatma_next", 0); store.set("khatma_left", length); choosing = false
        } else if (sure == 0) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(store.tr("ابدأ من جديد", "Start again"), false) { sure = 1 }
            Chip(store.tr("إلغاء الختمة", "Stop"), false) { sure = 2 }
        } else Card(lit = true) {
            Text(store.tr("أكيد؟ تقدّمك بهالختمة بينمسح.", "Sure? The progress of this khatma will be lost."), fontSize = 17.sp)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip(if (sure == 1) store.tr("إي، من جديد", "Yes, start again") else store.tr("إي، إلغيها", "Yes, stop it"), true) {
                    store.set("khatma_undo", ""); store.set("khatma_next", 0); if (sure == 2) store.set("khatma_left", 0); choosing = false
                }
                Chip(store.tr("لا", "No"), false) { sure = 0 }
            }
        }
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
                if (!seeking) { Cover(store, go); KhatmaCard(store, go) }
                OutlinedTextField(words, { words = it }, Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }, singleLine = true,
                    trailingIcon = if (seeking) ({ Box(Modifier.size(48.dp).clickable { words = ""; focus.clearFocus() }, Alignment.Center) { Text("✕", fontSize = 18.sp) } }) else null,
                    placeholder = { Text(store.tr("ابحث في الآيات", "Search the verses")) }, shape = RoundedCornerShape(20.dp))
                if (!searching) Chips(listOf(0 to store.tr("السور", "Surahs"), 1 to store.tr("الأجزاء", "Juz"), 2 to store.tr("العلامات", "Bookmarks")), { it == tab }) { tab = it }
            }
        }
        if (searching) {
            val list = found
            item(span = whole) { Soft(when { list == null -> store.tr("عم ندوّر…", "Searching…"); list.isEmpty() -> store.tr("ما في نتائج", "Nothing found"); else -> store.tr("النتائج: ${list.size} آية", "Results: ${list.size}") }) }
            items(list.orEmpty(), span = { GridItemSpan(maxLineSpan) }) { i -> VerseCard(store, i, go) }
        } else when (tab) {
            1 -> items(30) { i ->
                val start = Quran.JUZ[i]
                IndexRow(num(store, i + 1), store.tr("الجزء ${digits(i + 1)}", "Juz ${i + 1}"), Quran.bareStart(context, start), place(store, start), store.english) { open(store, start, go) }
            }
            2 -> {
                val marks = store.string("marks", "").split(',').mapNotNull { it.toIntOrNull() }.filter { it in 0..6235 }.sorted()
                if (marks.isEmpty()) item(span = whole) { Soft(store.tr("المس أي آية وأنت بتقرأ لتحط عليها علامة", "Tap a verse while reading to bookmark it"), Modifier.padding(12.dp)) }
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
private fun SurahBanner(store: Store, surah: Surah, gold: Color, ink: Color) {
    Box(Modifier.fillMaxWidth().height(92.dp), Alignment.Center) {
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
                drawPath(starPath(Offset(x, h / 2), 25.dp.toPx()), gold.copy(alpha = 0.14f))
                drawPath(starPath(Offset(x, h / 2), 25.dp.toPx()), gold, style = Stroke(1.2.dp.toPx()))
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.width(52.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(num(store, surah.count), color = ink, fontSize = 13.sp, lineHeight = 15.sp)
                Text(store.tr("آية", "verses"), color = ink, fontSize = 11.sp, lineHeight = 13.sp)
            }
            Naskh("سورة ${surah.name}", 30, Modifier.weight(1f), ink, TextAlign.Center)
            Text(store.tr(if (surah.meccan) "مكية" else "مدنية", if (surah.meccan) "Meccan" else "Medinan"), Modifier.width(52.dp), color = ink, fontSize = if (store.english) 9.sp else 12.sp, textAlign = TextAlign.Center, maxLines = 1)
        }
    }
}

private fun inkOf(theme: Int, g: Glass) = when (theme) { 1 -> Color(0xFF2B2414); 2 -> Color(0xFFD9D4C5); else -> g.text }
private fun goldOf(theme: Int, g: Glass) = when (theme) { 1 -> Color(0xFF7A5510); 2 -> Color(0xFFC9A95F); else -> g.gold }

/** A page with the double gold line of a mushaf. */
private fun Modifier.leaf(theme: Int, g: Glass): Modifier {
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
    num(store, s.number), store.tr(alone(s), s.english), store.tr(if (s.meccan) "مكية" else "مدنية", if (s.meccan) "Meccan" else "Medinan"),
    store.tr("${digits(s.count)} آية", "${s.count} verses"), store.english, onClick,
)

/** [target] is "surah_verse_mode", the verse counted from 0 within the surah; for the mode see [open]. */
@Composable
fun Reader(store: Store, version: Int, target: String, go: (String) -> Unit) {
    val context = LocalContext.current
    val g = LocalGlass.current
    val parts = target.split('_')
    val surah = Quran.surahs(context)[parts[0].toInt() - 1]
    val mode = parts.getOrElse(2) { "" }
    val today = remember(version) { if (mode == "wird") portion(store) else null }
    val verses = Quran.verses(context)
    val theme = store.int("read_theme", 0)
    val layout = store.int("read_layout", 1)
    val flowing = layout == 1
    val size = store.int("read_size", 28)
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
    var options by remember { mutableStateOf(false) }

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

    Column(Modifier.fillMaxSize().padding(top = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BackMark()
            Spacer(Modifier.width(10.dp))
            Text(store.tr(alone(surah), surah.english), Modifier.weight(1f), color = g.soft, fontSize = 16.sp, maxLines = 1)
            val juz by remember(surah.number, layout, size) { derivedStateOf { Quran.juz(here()) } }
            Text(store.tr("الجزء ${digits(juz)}", "Juz $juz"), color = g.gold, fontSize = 16.sp)
            Row(Modifier.weight(1.5f), Arrangement.End) { Chip(store.tr("الخط والخلفية", "Text and page"), false) { options = true } }
        }
        if (today != null) Text(store.tr("ورد اليوم حتى ", "Today's portion ends at ") + place(store, today.last), Modifier.fillMaxWidth().padding(top = 2.dp), color = g.gold, fontSize = 15.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Box(Modifier.weight(1f).fillMaxWidth().nestedScroll(watch).leaf(theme, g)) {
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
                        Text(store.tr("هون بيخلص ورد اليوم", "Today's portion ends here"), color = ink, fontSize = 17.sp)
                        Chip(store.tr("تمّ الورد ✓", "Done ✓"), true) { finish(store, today); go("quran") }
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

    if (options) Sheet({ options = false }, stays = true) {
        ReadingPictures(store)
        Stepper(store.tr("حجم الخط", "Text size"), size, step = 2, range = 20..48) { store.set("read_size", it) }
    }

    picked?.let { verse ->
        val marks = store.string("marks", "").split(',').mapNotNull { it.toIntOrNull() }
        Sheet({ picked = null }, stays = true) {
            Text(verses[verse], Modifier.fillMaxWidth(), fontFamily = naskh, fontSize = 24.sp, lineHeight = 52.sp, textAlign = TextAlign.Center)
            Text("${place(store, verse)} · ${juzName(store, verse)}", color = g.gold, fontSize = 15.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip(if (verse in marks) store.tr("شيل العلامة", "Unmark") else store.tr("حط علامة", "Bookmark"), verse in marks) {
                    store.set("marks", (if (verse in marks) marks - verse else marks + verse).joinToString(","))
                }
                Chip(store.tr("مشاركة", "Share"), false) {
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "﴿${verses[verse]}﴾ [${place(store, verse)}]")
                    context.startActivity(Intent.createChooser(send, null))
                }
            }
            Rule()
            Text(store.tr("التفسير الميسر", "Al-Muyassar tafsir"), fontSize = 18.sp, color = g.gold)
            Text(Quran.tafsir(context)[verse], fontSize = 18.sp, lineHeight = 32.sp)
        }
    }
}
