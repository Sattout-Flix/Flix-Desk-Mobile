package com.flix.deskmobile.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

private val METHOD_NAMES: Map<Method, Pair<String, String>> = mapOf(
    Method.MWL to ("رابطة العالم الإسلامي" to "Muslim World League"),
    Method.TURKEY to ("تركيا وألمانيا (ديانت)" to "Turkey and Germany (Diyanet)"),
    Method.FRANCE to ("فرنسا (اتحاد المنظمات)" to "France (UOIF)"),
    Method.MAKKAH to ("أم القرى، السعودية" to "Umm al-Qura, Saudi Arabia"),
    Method.EGYPT to ("الهيئة المصرية العامة للمساحة" to "Egyptian survey authority"),
    Method.JORDAN to ("وزارة الأوقاف، الأردن" to "Jordan, ministry of Awqaf"),
    Method.DUBAI to ("الإمارات (دبي)" to "Emirates (Dubai)"),
    Method.KUWAIT to ("الكويت" to "Kuwait"),
    Method.QATAR to ("قطر" to "Qatar"),
    Method.GULF to ("منطقة الخليج" to "Gulf region"),
    Method.MOROCCO to ("المغرب" to "Morocco"),
    Method.ALGERIA to ("الجزائر" to "Algeria"),
    Method.TUNISIA to ("تونس" to "Tunisia"),
    Method.KARACHI to ("جامعة العلوم الإسلامية، كراتشي" to "University of Karachi"),
    Method.SOUTHEAST_ASIA to ("سنغافورة وماليزيا وإندونيسيا" to "Singapore, Malaysia, Indonesia"),
    Method.ISNA to ("أمريكا الشمالية (ISNA)" to "North America (ISNA)"),
    Method.RUSSIA to ("روسيا" to "Russia"),
    Method.PORTUGAL to ("البرتغال" to "Portugal"),
    Method.TEHRAN to ("جامعة طهران" to "University of Tehran"),
    Method.JAFARI to ("الجعفري (قم)" to "Jafari (Qom)"),
    Method.CUSTOM to ("زوايا أختارها أنا" to "My own angles"),
)

fun methodName(s: Store, m: Method) = METHOD_NAMES.getValue(m).let { s.tr(it.first, it.second) }

/** In one line where the times come from now. */
fun sourceName(s: Store) = when (Sources.of(s)) {
    Sources.FILE -> s.tr("جدول مسجدي", "My mosque's timetable")
    else -> (if (Sources.of(s) == Sources.ONLINE) s.tr("من الإنترنت: ", "Online: ") else "") + (if (s.methodChoice.isEmpty()) s.tr("تلقائي، ", "automatic, ") else "") + methodName(s, s.method)
}

/** Where the times come from, with today's times of each, so the one like the mosque's is found by looking. */
@Composable
fun SourcesPage(store: Store, version: Int, go: (String) -> Unit) {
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
        Names(store)
        Times(store, today.map { store.clock(it) }, true)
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
        Methods(store, version)
    }
    Line(store.tr("تعديل الدقائق", "Add minutes"), store.tr("لكل صلاة وحدها، ليطابق مسجدك تمامًا", "For each prayer, to match your mosque exactly"), { go("adhan") }) { Glyph("ADHAN", LocalGlass.current.gold, 26.dp) }
}

private val FIVE = Prayer.entries

@Composable
private fun Names(store: Store) = Row(Modifier.fillMaxWidth()) {
    FIVE.forEach { Text(store.label(it), Modifier.weight(1f), fontSize = 13.sp, color = LocalGlass.current.gold, textAlign = TextAlign.Center, maxLines = 1, softWrap = false) }
}

@Composable
private fun Times(store: Store, times: List<String>, strong: Boolean, other: (Int) -> Boolean = { false }) = Row(Modifier.fillMaxWidth()) {
    times.forEachIndexed { i, t -> Text(t, Modifier.weight(1f), fontSize = if (strong) 16.sp else 15.sp, color = if (other(i)) LocalGlass.current.accentText else LocalGlass.current.text,
        fontWeight = if (strong) FontWeight.Bold else FontWeight.Normal, textAlign = TextAlign.Center, maxLines = 1, softWrap = false) }
}

/** Every method with its times for today; where it differs from the one in use, in colour. */
@Composable
private fun Methods(store: Store, version: Int) = Card {
    val g = LocalGlass.current
    val city = store.city
    val rows = remember(version) {
        fun of(m: Method) = PrayerTimes.of(store.today(), city.lat, city.lng, ZoneId.of(city.zone), if (m == Method.CUSTOM) (if (store.method == m) store.rule else m.rule) else m.rule, store.school).map { store.clock(it) }
        METHOD_NAMES.keys.associateWith(::of)
    }
    val now = rows.getValue(store.method)
    Text(store.tr("الطريقة، مع أوقات اليوم", "The method, with today's times"), fontSize = 18.sp, fontWeight = FontWeight.Bold)
    Soft(store.tr("قارنها بجدول مسجدك واختر الأقرب. الملوّن يختلف عن طريقتك الحالية.", "Compare them with your mosque's and pick the nearest. What is coloured differs from yours."))
    Spacer(Modifier.height(10.dp))
    Names(store)
    @Composable fun row(name: String, on: Boolean, times: List<String>?, pick: () -> Unit) = Column(
        Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(16.dp)).background(if (on) g.accent.copy(alpha = 0.22f) else g.text.copy(alpha = 0.04f))
            .clickable(onClick = pick).semantics { role = Role.RadioButton; selected = on }.padding(vertical = 9.dp), Arrangement.spacedBy(4.dp)) {
        Text(if (on) "✓ $name" else name, Modifier.padding(horizontal = 12.dp), fontSize = 16.sp, fontWeight = FontWeight.Bold)
        if (times != null) Times(store, times, false) { times[it] != now[it] }
    }
    val auto = store.methodChoice.isEmpty()
    row(store.tr("تلقائي حسب المدينة: ", "Automatic, by city: ") + methodName(store, city.method), auto, rows.getValue(city.method)) { store.set("method", "") }
    rows.forEach { (m, times) -> row(methodName(store, m), !auto && store.method == m, times) { store.set("method", m.name) } }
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
