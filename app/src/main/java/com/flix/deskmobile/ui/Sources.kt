package com.flix.deskmobile.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.flix.deskmobile.Store
import com.flix.deskmobile.prayer.Method
import com.flix.deskmobile.prayer.Prayer
import com.flix.deskmobile.prayer.PrayerTimes
import com.flix.deskmobile.prayer.Sources
import com.flix.deskmobile.prayer.Travel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

/** A method by where it is used, and who set it. */
private class Named(val ar: String, val en: String, val arBy: String = "", val enBy: String = arBy)

private val METHOD_NAMES: Map<Method, Named> = mapOf(
    Method.MWL to Named("رابطة العالم الإسلامي", "Muslim World League"),
    Method.TURKEY to Named("تركيا وألمانيا", "Turkey, Germany", "ديانت", "Diyanet"),
    Method.FRANCE to Named("فرنسا", "France", "اتحاد المنظمات", "UOIF"),
    Method.MAKKAH to Named("السعودية", "Saudi Arabia", "أم القرى", "Umm al-Qura"),
    Method.EGYPT to Named("مصر", "Egypt", "هيئة المساحة", "survey authority"),
    Method.JORDAN to Named("الأردن", "Jordan", "وزارة الأوقاف", "ministry of Awqaf"),
    Method.DUBAI to Named("الإمارات", "Emirates", "دبي", "Dubai"),
    Method.KUWAIT to Named("الكويت", "Kuwait"),
    Method.QATAR to Named("قطر", "Qatar"),
    Method.GULF to Named("منطقة الخليج", "Gulf region"),
    Method.MOROCCO to Named("المغرب", "Morocco"),
    Method.ALGERIA to Named("الجزائر", "Algeria"),
    Method.TUNISIA to Named("تونس", "Tunisia"),
    Method.KARACHI to Named("باكستان", "Pakistan", "جامعة كراتشي", "University of Karachi"),
    Method.SOUTHEAST_ASIA to Named("جنوب شرق آسيا", "Southeast Asia", "سنغافورة وماليزيا وإندونيسيا", "Singapore, Malaysia, Indonesia"),
    Method.ISNA to Named("أمريكا الشمالية", "North America", "ISNA"),
    Method.RUSSIA to Named("روسيا", "Russia"),
    Method.PORTUGAL to Named("البرتغال", "Portugal"),
    Method.TEHRAN to Named("إيران", "Iran", "جامعة طهران", "University of Tehran"),
    Method.JAFARI to Named("الجعفري", "Jafari", "قم", "Qom"),
    Method.CUSTOM to Named("زوايا أختارها أنا", "My own angles"),
)

fun methodName(s: Store, m: Method) = METHOD_NAMES.getValue(m).let { n -> s.tr(n.ar, n.en) + s.tr(n.arBy, n.enBy).let { if (it.isEmpty()) "" else " ($it)" } }

/** In one line where the times come from now. */
fun sourceName(s: Store) = when (Sources.of(s)) {
    Sources.FILE -> s.tr("جدول مسجدي", "My mosque's timetable")
    else -> (if (Sources.of(s) == Sources.ONLINE) s.tr("من الإنترنت: ", "Online: ") else "") + (if (s.methodChoice.isEmpty()) s.tr("تلقائي، ", "automatic, ") else "") + methodName(s, s.method)
}

/** Where the times come from, with today's times of each, so the one like the mosque's is found by looking. */
@Composable
fun SourcesPage(store: Store, version: Int, scroll: ScrollState, go: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val source = Sources.of(store)
    var note by remember { mutableStateOf("") }
    fun choose(s: String) { note = ""; store.set("source", s) }

    Title(store.tr("مصدر المواقيت", "Source of the times"))
    Card {
        Text(store.city.let { store.tr(it.ar, it.en) } + " · " + store.tr("اليوم", "Today"), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        val today = remember(version) { store.times() }
        Times(store, today.map { store.clock(it, false) })
        if (Prayer.entries.any { store.adjust(it) != 0 }) Soft(store.tr("مع الدقائق التي عدّلتها أنت.", "With the minutes you have added."))
    }
    Choice(store.tr("من أين؟", "From where?"), listOf(
        "" to store.tr("حساب على الهاتف", "Worked out here"), Sources.ONLINE to store.tr("من الإنترنت", "Online"), Sources.FILE to store.tr("جدول مسجدي", "My mosque's timetable"),
    ), source, ::choose)

    if (source == Sources.ONLINE) Card {
        val table = remember(version) { Sources.table(store, Sources.ONLINE) }
        var busy by remember { mutableStateOf(false) }
        Text(when {
            busy -> store.tr("جارٍ الجلب…", "Fetching…")
            Sources.found(store, store.today()) != null -> store.tr("محفوظة على الهاتف حتى ${table?.last?.let { store.date(LocalDate.parse(it)) }}", "Kept on the phone until ${table?.last?.let { store.date(LocalDate.parse(it)) }}")
            else -> store.tr("لم تصل بعد، والأوقات الآن من حساب الهاتف", "Not here yet; for now the phone works them out")
        }, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Soft(store.tr("من موقع AlAdhan المجاني، مرة في الشهر تقريبًا، بالطريقة التي تختارها في الأسفل. يُرسل إليه مكان مدينتك بالتقريب (نحو كيلومتر) ولا شيء غيره. بلا إنترنت يحسبها الهاتف.",
            "From AlAdhan, a free service, about once a month, by the method you choose below. It is sent the place of your city, rounded to about a kilometre, and nothing else. Without a network the phone works them out."))
        if (note.isNotEmpty()) { Spacer(Modifier.height(6.dp)); Text(note, fontSize = 16.sp) }
        Spacer(Modifier.height(10.dp))
        Chip(store.tr("اجلبها الآن", "Fetch now"), true) {
            if (!busy) { busy = true; note = ""; scope.launch {
                val fine = withContext(Dispatchers.IO) { Sources.fetch(store) }
                busy = false
                note = if (fine) store.tr("✓ وصلت", "✓ Here they are") else store.tr("لم تصل. تأكد من الإنترنت، وسأحاول وحدي لاحقًا.", "They did not come. Check the network; it tries again by itself.")
            } }
        }
    }

    if (source == Sources.FILE) Card {
        val table = remember(version) { Sources.table(store, Sources.FILE) }
        val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) scope.launch {
                val read = withContext(Dispatchers.IO) { Sources.take(context, store, uri) }
                note = if (read != null && !read.good && read.wide) store.tr("في كل سطر أكثر من ستة أوقات، ربما أوقات الإقامة أيضًا. احذف الأعمدة الزائدة ثم حاول من جديد.", "There are more than six times on a line, perhaps those of the iqama too. Take out the extra columns and try again.")
                else if (read == null || !read.good) store.tr("لم أفهم هذا الملف. راجع المثال في الأسفل.", "I could not make sense of this file. See the example below.")
                else store.tr("✓ قرأت ${read.days.size} يومًا", "✓ Read ${read.days.size} days") + if (read.odd > 0) store.tr("، وتركت ${read.odd} سطرًا غير مفهوم", ", left out ${read.odd} lines") else ""
            }
        }
        val last = table?.last
        val over = last != null && last < store.today().toString()
        Text(when {
            table == null -> store.tr("لا يوجد جدول بعد، والأوقات الآن من حساب الهاتف", "No timetable yet; for now the phone works them out")
            over -> store.tr("انتهى الجدول في $last، والأوقات الآن من حساب الهاتف", "The timetable ended on $last; for now the phone works them out")
            else -> store.tr("${table.days.size} يومًا، من ${table.first} إلى $last", "${table.days.size} days, from ${table.first} to $last")
        }, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        if (note.isNotEmpty()) { Spacer(Modifier.height(6.dp)); Text(note, fontSize = 16.sp) }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(store.tr("اختر ملفًا", "Choose a file"), true) { pick.launch(arrayOf("text/*", "application/csv", "application/vnd.ms-excel", "application/octet-stream")) }
            if (table != null) Chip(store.tr("حذف الجدول", "Remove it"), false) { note = ""; Sources.forget(store, Sources.FILE); store.set("source", "") }
        }
        Spacer(Modifier.height(10.dp))
        Soft(store.tr("ملف نصي أو CSV، كل سطر يوم: التاريخ ثم الفجر والشروق والظهر والعصر والمغرب والعشاء. مثال:", "A text or CSV file, one day a line: the date, then fajr, sunrise, dhuhr, asr, maghrib, isha. For example:"))
        Text("\u200e28.12.2026; 06:10; 08:10; 12:13; 13:48; 16:07; 18:00", Modifier.fillMaxWidth().padding(top = 4.dp), fontSize = 14.sp, textAlign = TextAlign.Center)
        Soft(store.tr("كثير من المساجد ينشر جدوله على موقعه. ملفات PDF والصور لا تُقرأ.", "Many mosques put theirs on their website. PDF files and pictures cannot be read."))
    }

    if (source != Sources.FILE) {
        if (store.method == Method.CUSTOM) Card {
            Text(methodName(store, Method.CUSTOM), fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            val fajr = store.int("own_fajr", 180)
            val isha = store.int("own_isha", 170)
            val after = store.int("own_after", 0)
            fun degrees(v: Int) = "\u200e${v / 10}.${v % 10}°"
            Stepper(store.tr("زاوية الفجر", "Angle of fajr"), fajr, degrees(fajr), 5, 90..220) { store.set("own_fajr", it) }
            Spacer(Modifier.height(6.dp))
            if (after == 0) Stepper(store.tr("زاوية العشاء", "Angle of isha"), isha, degrees(isha), 5, 90..220) { store.set("own_isha", it) }
            else Stepper(store.tr("العشاء بعد المغرب", "Isha after maghrib"), after, minutesText(store, after.toLong()), 5, 30..150) { store.set("own_after", it) }
            Spacer(Modifier.height(8.dp))
            Chips(listOf(0 to store.tr("بالزاوية", "By angle"), 90 to store.tr("بالدقائق", "By minutes")), { (it == 0) == (after == 0) }) { store.set("own_after", it) }
        }
        Methods(store, version, scroll)
    }
    Line(store.tr("تعديل الدقائق", "Add minutes"), store.tr("لكل صلاة وحدها، ليطابق مسجدك تمامًا", "For each prayer, to match your mosque exactly"), { go("adhan") }) { Glyph("ADHAN", LocalGlass.current.gold, 26.dp) }
}

/** The size with which each of [texts] has [room] pixels, whatever size the phone gives its letters; [most] at the most. */
@Composable
private fun fitting(texts: List<String>, room: Float, most: Float): TextUnit {
    val measurer = rememberTextMeasurer(0)
    val density = LocalDensity.current
    val style = LocalTextStyle.current.merge(TextStyle(fontSize = most.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.sp))
    return remember(texts, room, density.density, density.fontScale) {
        val widest = texts.distinct().maxOf { measurer.measure(it, style, softWrap = false).size.width }
        (most * minOf(1f, room / widest)).sp
    }
}

/** The times of the day beside each other, under their names. */
@Composable
private fun Times(store: Store, times: List<String>) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val room = constraints.maxWidth / times.size - with(LocalDensity.current) { 6.dp.toPx() }
    val names = Prayer.entries.map { store.label(it) }
    val small = fitting(names, room, 14f)
    val large = fitting(times, room, 17f)
    Row(Modifier.fillMaxWidth()) {
        times.forEachIndexed { i, t ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(names[i], fontSize = small, letterSpacing = 0.sp, color = LocalGlass.current.gold, maxLines = 1, softWrap = false)
                Text(t, fontSize = large, letterSpacing = 0.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            }
        }
    }
}

/** The five prayers; the sunrise is the same by nearly every method. */
private val COLUMNS = Prayer.entries - Prayer.SUNRISE
/** How much wider than the column of a prayer that of the names is. */
private const val NAMES = 1.95f

/** Every method with its times for today as a table; what is as by the method in use is paler. The heads of the columns stay in sight. */
@Composable
private fun Methods(store: Store, version: Int, scroll: ScrollState) {
    val g = LocalGlass.current
    val city = store.city
    val rows = remember(version) {
        fun of(m: Method) = PrayerTimes.of(store.today(), city.lat, city.lng, ZoneId.of(city.zone), if (m == Method.CUSTOM) (if (store.method == m) store.rule else m.rule) else m.rule, store.school)
            .filterIndexed { i, _ -> Prayer.entries[i] in COLUMNS }.map { store.clock(it, false) }
        METHOD_NAMES.keys.associateWith(::of)
    }
    val now = rows.getValue(store.method)
    val line = g.text.copy(alpha = 0.09f)
    val head = if (g.dark) lerp(g.ground, Color.White, 0.13f) else lerp(Color.White, g.gold, 0.16f)
    // Where the heads stand on the page, and how far they may go along with it.
    var table by remember { mutableFloatStateOf(0f) }
    var top by remember { mutableFloatStateOf(Float.MAX_VALUE) }
    var way by remember { mutableFloatStateOf(0f) }

    BoxWithConstraints(Modifier.fillMaxWidth().onGloballyPositioned { table = it.positionInParent().y }) {
        val one = with(LocalDensity.current) { (constraints.maxWidth - 12.dp.toPx()) / (NAMES + COLUMNS.size) }
        val room = one - with(LocalDensity.current) { 9.dp.toPx() }
        val size = fitting(rows.values.flatten(), room, 17f)
        val small = fitting(COLUMNS.map { store.label(it) }, room, 14f)
        // No word of a name is torn apart.
        val named = fitting((METHOD_NAMES.values.map { store.tr(it.ar, it.en) } + store.tr("تلقائي", "Automatic")).flatMap { it.split(' ') }, one * NAMES - with(LocalDensity.current) { 18.dp.toPx() }, 15f)
        Column(Modifier.fillMaxWidth().glass(g)) {
            Column(Modifier.padding(16.dp)) {
                Text(store.tr("الطريقة، مع أوقات اليوم", "The method, with today's times"), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Soft(store.tr("قارنها بجدول مسجدك والمس الأقرب. الباهت مثل طريقتك الحالية.", "Compare them with your mosque's and touch the nearest. What is pale is the same as yours."))
            }
            Row(Modifier.zIndex(1f).onGloballyPositioned { c ->
                top = c.positionInParent().y
                way = (c.parentLayoutCoordinates?.size?.height ?: 0) - top - c.size.height * 2f
            }.graphicsLayer { translationY = (scroll.value - PAGE_TOP.toPx() - table - top).coerceIn(0f, way.coerceAtLeast(0f)) }
                .fillMaxWidth().background(head).padding(top = 9.dp, bottom = 7.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(store.tr("الطريقة", "Method"), Modifier.weight(NAMES).padding(start = 16.dp), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = g.gold, maxLines = 1)
                COLUMNS.forEach { p ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Glyph(p.name, g.gold, 20.dp)
                        Text(store.label(p), fontSize = small, letterSpacing = 0.sp, lineHeight = small * 1.45f, color = g.gold, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                }
            }
            @Composable fun row(i: Int, name: String, by: String, on: Boolean, times: List<String>, pick: () -> Unit) {
                if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(line))
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).heightIn(min = 54.dp)
                    .background(when { on -> g.accent.copy(alpha = 0.24f); i % 2 == 1 -> g.text.copy(alpha = 0.035f); else -> Color.Transparent })
                    .clickable(onClick = pick).semantics { role = Role.RadioButton; selected = on }.padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(4.dp).fillMaxHeight().background(if (on) g.accent else Color.Transparent))
                    Column(Modifier.weight(NAMES).padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)) {
                        Text(name, fontSize = named, letterSpacing = 0.sp, lineHeight = named * 1.35f, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium)
                        if (by.isNotEmpty()) Text(by, fontSize = named * 0.87f, letterSpacing = 0.sp, lineHeight = named * 1.2f, color = g.soft)
                    }
                    times.forEachIndexed { k, t ->
                        Text(t, Modifier.weight(1f), fontSize = size, letterSpacing = 0.sp, textAlign = TextAlign.Center, maxLines = 1, softWrap = false,
                            color = if (on || t != now[k]) g.text else g.soft.copy(alpha = 0.5f), fontWeight = if (on) FontWeight.Bold else FontWeight.Normal)
                    }
                }
            }
            val auto = store.methodChoice.isEmpty()
            row(0, store.tr("تلقائي", "Automatic"), METHOD_NAMES.getValue(city.method).let { store.tr(it.ar, it.en) }, auto, rows.getValue(city.method)) { store.set("method", "") }
            rows.entries.forEachIndexed { i, (m, times) -> row(i + 1, METHOD_NAMES.getValue(m).let { store.tr(it.ar, it.en) }, METHOD_NAMES.getValue(m).let { store.tr(it.arBy, it.enBy) }, !auto && store.method == m, times) { store.set("method", m.name) } }
        }
    }
}

/** The switch for journeys, with what it still needs. */
@Composable
fun TravelPart(store: Store) {
    val context = LocalContext.current
    val on = Travel.on(store)
    var seen by remember { mutableIntStateOf(0) }
    val rough = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { seen++; Travel.look(context, true) }
    val always = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { seen++ }
    Toggle(store.tr("تغيير المدينة تلقائيًا عند السفر", "Change the city on a journey"),
        store.tr("إذا ابتعدت أكثر من 30 كم أو تغيّرت المنطقة الزمنية، ويصلك إشعار بذلك", "When you are more than 30 km away or in another time zone; a notice tells you"), on) {
        store.set("travel", it)
        if (it) { store.prefs.edit().remove("travel_at").putString("travel_zone", ZoneId.systemDefault().id).apply(); if (Travel.allowed(context)) Travel.look(context, true) else rough.launch(Manifest.permission.ACCESS_COARSE_LOCATION) }
    }
    if (!on) return
    val (near, far) = remember(seen) { Travel.allowed(context) to Travel.always(context) }
    if (!near) Line(store.tr("ينقصه إذن الموقع التقريبي", "It lacks the rough location"), store.tr("بدونه يلاحظ تغيّر المنطقة الزمنية فقط. المس لمنحه", "Without it only a new time zone is noticed. Touch to allow it"), { rough.launch(Manifest.permission.ACCESS_COARSE_LOCATION) })
    else if (!far) Line(store.tr("ليعمل والتطبيق مغلق أيضًا", "Also while the app is closed"), store.tr("اختر «السماح طوال الوقت». بدونه تتغيّر المدينة عندما تفتح التطبيق. موقعك لا يخرج من الهاتف.", "Choose “Allow all the time”. Without it the city changes when you open the app. Your place never leaves the phone."), { always.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION) })
}
