package com.flix.deskmobile.ui

import android.os.SystemClock
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.*
import com.flix.deskmobile.Quran
import com.flix.deskmobile.Store
import com.flix.deskmobile.Surah
import com.flix.deskmobile.quran.Khatma
import kotlinx.coroutines.launch
import kotlin.math.sqrt

/** Verses [from]..[to] of one surah on one page; [opens] when the surah begins there. */
private class Piece(val surah: Surah, val from: Int, val to: Int) {
    val opens = from == surah.start
    val basmala = opens && surah.number != 1 && surah.number != 9
}

private fun pieces(store: Store, page: Int): List<Piece> {
    val starts = Quran.pages(store.context)
    val first = starts[page - 1]
    val last = (starts.getOrNull(page) ?: Khatma.WHOLE) - 1
    return Quran.surahs(store.context).filter { it.start <= last && it.start + it.count > first }.map { Piece(it, maxOf(first, it.start), minOf(last, it.start + it.count - 1)) }
}

private val BANNER = 66.dp
private const val SMALLEST = 15
private const val LARGEST = 34
/** Lines stand this far apart, in sizes of the letters; a page with room to spare takes more. */
private const val TIGHT = 1.95f
private const val LOOSE = 2.6f

private fun style(size: Int, line: Float, align: TextAlign = TextAlign.Justify) =
    TextStyle(fontFamily = naskh, fontSize = size.sp, lineHeight = (size * line).sp, textAlign = align, textDirection = TextDirection.Rtl)

/** The mushaf by its pages, turned like those of the book. [spot] is the verse the reader stands at, kept through a change of layout. */
@Composable
fun PageReader(store: Store, version: Int, spot: MutableIntState, mode: String, size: TextSize, onOptions: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val g = LocalGlass.current
    val starts = remember { Quran.pages(context) }
    val pager = rememberPagerState(Quran.page(context, spot.intValue) - 1) { Khatma.PAGES }
    val khatma = remember(version) { Khatma(store) }
    val theme = store.int("read_theme", 0)
    val ink = inkOf(theme, g)
    val gold = goldOf(theme, g)
    var picked by remember { mutableStateOf<Int?>(null) }
    // How it counts is said until a page has been turned once.
    val hint = !store.bool("wird_known", false)
    var jump by remember { mutableStateOf(false) }
    // Where the reader comes in is shown for a moment, when that is in the middle of a page.
    var shown by remember { mutableIntStateOf(if (spot.intValue in starts) -1 else spot.intValue) }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(4000); shown = -1 }

    fun first(page: Int) = starts[page - 1]
    fun after(page: Int) = starts.getOrNull(page) ?: Khatma.WHOLE

    LaunchedEffect(pager) {
        var at = pager.currentPage + 1
        var since = SystemClock.elapsedRealtime()
        snapshotFlow { pager.settledPage + 1 }.collect { page ->
            val now = SystemClock.elapsedRealtime()
            // Turned after reading: the page before counts, if the khatma stood on it. Leafing through does not.
            if (page == at + 1 && now - since >= 2500) Khatma(store).let { if (it.on && it.next in first(at) until after(at)) { it.reach(after(at)); store.set("wird_known", true) } }
            if (page != at || mode == "on") {
                val range = first(page) until after(page)
                if (spot.intValue !in range) spot.intValue = first(page)
                // The exact verse that was marked on this page stays.
                if (mode != "wird" && store.int("last_verse", -1) !in range) store.set("last_verse", first(page))
            }
            if (page != at) { at = page; since = now }
        }
    }

    val page = pager.currentPage + 1
    SideEffect { size.page = page }
    // After another size a word on it, with the way back.
    var told by remember { mutableStateOf(false) }
    LaunchedEffect(size.changes) { if (size.changes > 0) { told = true; kotlinx.coroutines.delay(4000); told = false } }
    val surah = remember(page) { Quran.surahOf(context, after(page) - 1).let { last -> Quran.surahOf(context, first(page)).takeIf { it.number == last.number } ?: last } }
    Column(Modifier.fillMaxSize().padding(top = 6.dp, bottom = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BackMark()
            Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable { jump = true }.padding(horizontal = 4.dp, vertical = 2.dp)) {
                Text(store.tr(alone(surah), surah.english), fontSize = 17.sp, maxLines = 1)
                // The number of the page is always there, however large the phone's letters are.
                BasicText(store.tr("الجزء ${digits(Quran.juz(first(page)))} · الصفحة ${digits(page)} ▾", "Juz ${Quran.juz(first(page))} · page $page ▾"), style = LocalTextStyle.current.copy(color = g.gold, letterSpacing = 0.sp),
                    maxLines = 1, softWrap = false, autoSize = TextAutoSize.StepBased(9.sp, 15.sp, 0.5.sp))
            }
            SizeButtons(store, size)
            LookButton(store, onOptions)
        }
        if (mode == "wird" && khatma.on) Day(store, khatma, Modifier.padding(horizontal = 6.dp, vertical = 4.dp), hint)
        Spacer(Modifier.height(6.dp))
        Box(Modifier.weight(1f).fillMaxWidth().pinch(size)) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1, pageSpacing = 10.dp, key = { it }) { p ->
                    Leaf(store, version, p + 1, ink, gold, theme, shown, khatma, size) { picked = it }
                }
            }
            androidx.compose.animation.AnimatedVisibility(told, Modifier.align(Alignment.BottomCenter).padding(bottom = 34.dp), fadeIn(), fadeOut()) {
                Row(Modifier.clip(RoundedCornerShape(22.dp)).background(if (g.dark) Color(0xF01B2130) else Color(0xF5FFFFFF)).border(1.dp, g.text.copy(alpha = 0.16f), RoundedCornerShape(22.dp)).padding(horizontal = 16.dp, vertical = 8.dp),
                    Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    if (size.whole) Text(store.tr("الصفحة كاملة على الشاشة", "The whole page on the screen"), Modifier.padding(vertical = 8.dp), fontSize = 16.sp)
                    else {
                        Text(store.tr("حجم الخط ${size.now}", "Text size ${size.now}"), fontSize = 16.sp)
                        Chip(store.tr("الصفحة كاملة", "Whole page"), true) { size.fit() }
                    }
                }
            }
        }
        // The khatma stands on another page than the one that is read, or on the last one.
        if (khatma.on && !khatma.done && (mode == "wird" && khatma.page < page || khatma.page == Khatma.PAGES && page == Khatma.PAGES)) {
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                if (page == Khatma.PAGES) { Spacer(Modifier.weight(1f)); Chip(store.tr("ختمت القرآن ✓", "I finished the Quran ✓"), true) { khatma.reach(Khatma.WHOLE) }; Spacer(Modifier.weight(1f)) }
                else {
                    Soft(store.tr("الختمة ما زالت عند الصفحة ${khatma.page}", "The khatma still stands on page ${khatma.page}"), Modifier.weight(1f))
                    Chip(store.tr("قرأت حتى هنا", "Read up to here"), true) { khatma.reach(first(page)) }
                }
            }
        }
    }

    picked?.let { VerseSheet(store, it, mode) { picked = null } }
    if (jump) Sheet({ jump = false }) {
        var words by remember { mutableStateOf("") }
        val wanted = words.toIntOrNull()?.takeIf { it in 1..Khatma.PAGES }
        fun leave() { if (wanted != null) { jump = false; scope.launch { pager.scrollToPage(wanted - 1) } } }
        Text(store.tr("انتقل إلى صفحة", "Go to page"), fontSize = 20.sp, fontWeight = FontWeight.Bold)
        OutlinedTextField(words, { t -> words = t.map { if (it in '٠'..'٩') '0' + (it - '٠') else it }.filter { it.isDigit() }.joinToString("").take(3) }, Modifier.fillMaxWidth(), singleLine = true,
            placeholder = { Text("1 – 604") }, shape = RoundedCornerShape(20.dp),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Go), keyboardActions = KeyboardActions(onGo = { leave() }))
        if (wanted != null) Soft("${place(store, first(wanted))} · ${store.tr("الجزء ${Quran.juz(first(wanted))}", "juz ${Quran.juz(first(wanted))}")}")
        Chip(store.tr("انتقل", "Go"), wanted != null) { leave() }
    }
}

/** How much of today's pages is read. */
@Composable
fun Day(store: Store, k: Khatma, modifier: Modifier = Modifier, hint: Boolean = false) = Column(modifier, Arrangement.spacedBy(5.dp)) {
    val g = LocalGlass.current
    Text(if (k.left == 0) store.tr("اكتمل ورد اليوم ✓ (${k.today} صفحة) تقبّل الله", "Today's pages are done ✓ (${k.today})") else store.tr("ورد اليوم: ${k.today} من ${k.rate} صفحة", "Today: ${k.today} of ${k.rate} pages"), fontSize = 16.sp)
    Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(g.text.copy(alpha = 0.12f))) {
        Box(Modifier.fillMaxWidth((k.today / k.rate.toFloat()).coerceIn(0f, 1f)).fillMaxHeight().background(g.gold))
    }
    if (hint) Soft(store.tr("تُحسب الصفحة عندما تقلبها. وإذا توقفت في وسطها، المس آخر آية قرأتها.", "A page counts once you turn it. Stopping in the middle, touch the last verse you read."))
}

@Composable
private fun Leaf(store: Store, version: Int, page: Int, ink: Color, gold: Color, theme: Int, shown: Int, khatma: Khatma, sizes: TextSize, onPick: (Int) -> Unit) {
    val g = LocalGlass.current
    val parts = remember(page) { pieces(store, page) }
    val marked = remember(version) { store.string("marks", "").split(',').mapNotNull { it.toIntOrNull() }.toSet() }
    val stop = if (khatma.on && !khatma.done) khatma.next - 1 else -1
    val marker = when (theme) { 1 -> Color(0xFFB23A0A); 2 -> Color(0xFFFFA552); else -> g.accentText }
    // The size that was chosen, or 0: what makes the page whole.
    val own = if (sizes.whole) 0 else sizes.now
    val measurer = rememberTextMeasurer(0)
    val density = LocalDensity.current

    Column(Modifier.fillMaxSize().leaf(theme, g).padding(horizontal = 11.dp)) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp)) {
            val wide = constraints.maxWidth
            val high = constraints.maxHeight
            val (size, line) = remember(page, wide, high, density.density, density.fontScale, own) {
                if (own > 0) return@remember own to 2.1f
                val texts = parts.map { words(store, it, ink, ink, emptySet(), -1, -1).first }
                val room = high - with(density) { BANNER.roundToPx() } * parts.count { it.opens }
                val opening = AnnotatedString(BASMALA)
                fun tall(size: Int, line: Float) = Constraints(maxWidth = wide).let { c ->
                    texts.sumOf { measurer.measure(it, style(size, line), constraints = c).size.height } +
                        parts.count { it.basmala } * if (parts.any { it.basmala }) measurer.measure(opening, style(size, line, TextAlign.Center), maxLines = 1, constraints = c).size.height else 0
                }
                // The largest letters with which the page is whole, whatever size the phone gives its own; the first guess is mostly right.
                var fits = (SMALLEST / density.fontScale).toInt()
                var not = (LARGEST / density.fontScale).toInt() + 1
                var size = (21 / density.fontScale).toInt()
                var h = 0
                while (not - fits > 1) {
                    size = size.coerceIn(fits + 1, not - 1)
                    val t = tall(size, TIGHT)
                    if (t <= room - 6) { fits = size; h = t } else not = size
                    size = (size * sqrt(room / t.toFloat())).toInt()
                }
                if (h == 0) h = tall(fits, TIGHT)
                // What is left over goes between the lines; the height grows evenly with their distance.
                val more = (tall(fits, LOOSE) - h).coerceAtLeast(1)
                fits to (TIGHT + (LOOSE - TIGHT) * (room - 12 - h) / more).coerceIn(TIGHT, LOOSE)
            }
            if (own == 0) SideEffect { sizes.fitted[page] = size }
            val roll = rememberScrollState()
            // Another size leaves the reader at the same lines, unless at the very top.
            val was = remember { intArrayOf(0, 0) }
            LaunchedEffect(size) {
                val (value, more) = was
                if (value > 0) {
                    withFrameNanos { }
                    val eye = high / 3f
                    roll.scrollTo(((roll.maxValue + high) * (value + eye) / (more + high) - eye).toInt().coerceAtLeast(0))
                }
                snapshotFlow { roll.value to roll.maxValue }.collect { was[0] = it.first; was[1] = it.second }
            }
            Column(Modifier.fillMaxSize().verticalScroll(roll).heightIn(min = maxHeight), Arrangement.Center) {
                parts.forEach { part ->
                    if (part.opens) SurahBanner(store, part.surah, gold, ink, BANNER)
                    if (part.basmala) Text(BASMALA, Modifier.fillMaxWidth(), color = ink, maxLines = 1, style = style(size, line, TextAlign.Center))
                    val (text, ends) = words(store, part, gold, marker, marked, stop, shown)
                    var drawn by remember { mutableStateOf<TextLayoutResult?>(null) }
                    Text(text, Modifier.fillMaxWidth().pointerInput(page) {
                        detectTapGestures { at ->
                            val offset = drawn?.getOffsetForPosition(at) ?: 0
                            onPick(part.from + ends.indexOfFirst { offset < it }.let { if (it < 0) ends.lastIndex else it })
                        }
                    }, color = ink, onTextLayout = { drawn = it }, style = style(size, line, if (size > 38) TextAlign.Start else TextAlign.Justify))
                }
            }
        }
        Text("﴿ ${digits(page)} ﴾", Modifier.fillMaxWidth().padding(bottom = 5.dp), color = gold, fontSize = 15.sp, textAlign = TextAlign.Center)
    }
}

/** The verses as one text, and where each ends. The one the khatma stopped at has its number on a coloured ground. */
private fun words(store: Store, part: Piece, gold: Color, marker: Color, marked: Set<Int>, stop: Int, shown: Int): Pair<AnnotatedString, IntArray> {
    val verses = Quran.verses(store.context)
    val ends = IntArray(part.to - part.from + 1)
    val text = buildAnnotatedString {
        for (v in part.from..part.to) {
            if (v == shown) withStyle(SpanStyle(background = gold.copy(alpha = 0.25f))) { append(verses[v]) } else append(verses[v])
            append('\u00A0')
            // U+06DD draws its rosette around the digits that follow it.
            withStyle(SpanStyle(color = if (v in marked || v == stop) marker else gold, background = if (v == stop) marker.copy(alpha = 0.28f) else Color.Unspecified)) { append("\u06DD" + digits(v - part.surah.start + 1)) }
            append(' ')
            ends[v - part.from] = length
        }
    }
    return text to ends
}
