package com.flix.deskmobile

import android.content.Context

data class Saying(val id: Int, val arabic: Boolean, val kind: String, val text: String, val who: String)

val KINDS = listOf(
    Triple("VERSE", "آيات", "Verses"),
    Triple("HADITH", "أحاديث", "Hadith"),
    Triple("PRAYER", "أدعية", "Wishes"),
    Triple("WISDOM", "حِكَم وشعر", "Wisdom"),
    Triple("PROVERB", "أمثال", "Proverbs"),
)

object Sayings {
    private var all: List<Saying>? = null
    fun all(c: Context): List<Saying> = all ?: c.asset("sayings.tsv").mapIndexed { i, line ->
        val f = line.split('\t')
        Saying(i, f[0] == "ar", f[1], f[2], f[3])
    }.also { all = it }

    fun kinds(s: Store) = s.string("kinds", "VERSE,HADITH").split(',').filter { it.isNotEmpty() }.toSet()

    private fun pool(s: Store): List<Saying> {
        val kinds = kinds(s)
        return all(s.context).filter { it.arabic != s.english && it.kind in kinds }
            .ifEmpty { all(s.context).filter { it.arabic != s.english } }
    }

    fun current(s: Store): Saying = all(s.context).getOrNull(s.int(if (s.foreign) "saying_other" else "saying", -1))
        ?.takeIf { it in pool(s) } ?: next(s)

    /** A random one that has not been shown lately: at least two thirds go by before a repeat. */
    fun next(s: Store): Saying {
        val pool = pool(s)
        val seen = s.string("seen", "").split(',').mapNotNull { it.toIntOrNull() }
        val recent = seen.takeLast(pool.size * 2 / 3).toSet()
        val pick = pool.filter { it.id !in recent }.ifEmpty { pool }.random()
        s.set(if (s.foreign) "saying_other" else "saying", pick.id)
        // The widget with a language of its own gets a new one along with the app.
        if (!s.foreign) s.prefs.edit().remove("saying_other").apply()
        s.set("seen", (seen + pick.id).takeLast(200).joinToString(","))
        return pick
    }
}

data class Dhikr(val morning: Boolean, val evening: Boolean, val times: Int, val note: String, val text: String)

object Adhkar {
    fun of(c: Context, morning: Boolean): List<Dhikr> = c.asset("adhkar.tsv").map {
        val f = it.split('\t')
        Dhikr(f[0] != "E", f[0] != "M", f[1].toInt(), f[2], f[3])
    }.filter { if (morning) it.morning else it.evening }
}

data class Surah(val number: Int, val name: String, val english: String, val count: Int, val meccan: Boolean, val start: Int)

object Quran {
    private var verses: List<String>? = null
    private var surahs: List<Surah>? = null
    private var tafsir: List<String>? = null
    private var plain: List<String>? = null

    /** A stop sign belongs above the word before it, so the space between them goes. */
    private val beforeStop = Regex(" (?=[\\u06D6-\\u06DC])")

    // The text writes tanween as a vowel pair plus a small meem; the font wants the mushaf's own
    // signs: an "open" tanween, or for iqlab a single vowel with the meem.
    private val tanween = listOf(
        "\u064B\u06ED" to "\u08F0", "\u064C\u06ED" to "\u08F1", "\u064D\u06E2" to "\u08F2",
        "\u064B\u06E2" to "\u064E\u06E2", "\u064C\u06E2" to "\u064F\u06E2", "\u064D\u06ED" to "\u0650\u06ED",
    )

    private fun shape(verse: String) =
        tanween.fold(verse.replace(beforeStop, "")) { t, (from, to) -> t.replace(from, to) }

    fun verses(c: Context) = verses ?: c.asset("quran.txt").map(::shape).also { verses = it }
    fun tafsir(c: Context) = tafsir ?: c.asset("tafsir.txt").also { tafsir = it }

    fun surahs(c: Context): List<Surah> = surahs ?: run {
        var start = 0
        c.asset("surahs.tsv").map {
            val f = it.split('\t')
            Surah(f[0].toInt(), f[1], f[2], f[3].toInt(), f[4] == "meccan", start).also { s -> start += s.count }
        }
    }.also { surahs = it }

    private var pages: IntArray? = null
    /** The first verse of each of the 604 pages of the Medina mushaf. */
    fun pages(c: Context): IntArray = pages ?: c.asset("pages.txt").filter { it.isNotBlank() && it[0] != '#' }.map { it.trim().toInt() }.toIntArray().also { check(it.size == 604 && it[0] == 0); pages = it }
    /** 1 to 604. */
    fun page(c: Context, verse: Int) = com.flix.deskmobile.quran.Khatma.page(pages(c), verse.coerceIn(0, 6235))

    /** The first verse of each of the thirty parts. */
    val JUZ = intArrayOf(0, 148, 259, 385, 516, 640, 750, 899, 1041, 1200, 1327, 1478, 1648, 1802, 2029, 2214, 2483, 2673, 2875,
        3214, 3385, 3563, 3732, 4089, 4264, 4510, 4705, 5104, 5241, 5672)
    fun juz(verse: Int) = JUZ.count { it <= verse }

    /** The opening words of a verse, without marks, for a one-line label. */
    fun bareStart(c: Context, verse: Int) = verses(c)[verse].replace("\u06DE", "").replace(marks, "").replace('ٱ', 'ا').trim().split(' ').take(4).joinToString(" ") + "…"

    fun surahOf(c: Context, verse: Int) = surahs(c).last { it.start <= verse }

    private val marks = Regex("[\\p{Mn}ـۥۦ]")

    // The mushaf spells many words its own way (صلوٰة, يَٰٓأَيُّهَا, ٱلَّيْل). Both the verses and what is typed
    // are brought to one plain spelling; • stands for the small alif, which typing may leave out.
    private fun rules(vararg r: Pair<String, String>) = r.map { Regex(it.first) to it.second }
    private fun List<Pair<Regex, String>>.on(t: String) = fold(t) { x, (from, to) -> x.replace(from, to) }

    private val letters = rules(
        "[أإآٱ]" to "ا", "ى" to "ي", "ة" to "ه", "ؤ" to "و", "[ءئ]" to "",
        "[•ا]*ا[•ا]*" to "ا", "و{2,}" to "و", "ي{2,}" to "ي", " +" to " ",
    )
    private val mushaf = rules(
        "[\u06DE\u06E9]" to "", "و\u0670" to "ا", "ى\u0670(?=[\\p{Mn}\u0640]*\\p{L})" to "ا", "ى\u0670" to "ى",
        "\u06E7" to "ي", "\u06E8" to "ن", "\u0670" to "•", "[\\p{Mn}\u0640\u06E5\u06E6]" to "",
    )
    private val typed = rules("الل(?=[يذ])" to "ال", "اللا(?=[تئ])" to "الا", "[\\p{Mn}\u0640]" to "", "[^\\p{L} ]" to " ")
    private val joined = Regex("(^| )([وف]?(?:يا|ها)) ")

    private fun plainVerse(verse: String) = letters.on(mushaf.on(verse)).trim()
    private fun plainQuery(words: String) = letters.on(typed.on(words)).trim().replace(joined, "$1$2").replace("اا", "ا")

    /** Verse numbers that contain the words, whatever marks, hamzas or spelling were typed. */
    fun search(c: Context, words: String): List<Int> {
        val q = plainQuery(words)
        if (q.length < 2) return emptyList()
        val all = plain ?: verses(c).map(::plainVerse).also { plain = it }
        val wanted = Regex(q.map { if (it == 'ا') "[ا•]" else "•?$it" }.joinToString(""))
        return all.indices.filter { wanted.containsMatchIn(all[it]) }
    }
}

/** Arabic or Latin names without hamzas, shaddas and accents, for finding a city however it is typed. */
fun plainName(t: String) = java.text.Normalizer.normalize(t, java.text.Normalizer.Form.NFD).replace(Regex("[\\p{Mn}\u0640]"), "")
    .replace('ٱ', 'ا').replace('ى', 'ي').replace('ة', 'ه').lowercase().trim()
