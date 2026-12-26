package com.flix.deskmobile.friend

import com.flix.deskmobile.Store
import org.json.JSONArray
import org.json.JSONObject
import java.nio.ByteBuffer

/** Draws Mishmish: the drawing of Flix Desk itself, built for the phone from `native/`. */
object Studio {
    /** False on a phone it was not built for. */
    val works = runCatching { System.loadLibrary("mishmish") }.isSuccess

    external fun wardrobe(): ByteArray?
    /** Standing there, or coming down with what carries it: red, green, blue and how solid, for each pixel. */
    external fun portrait(look: ByteArray, wide: Int, high: Int, falls: Boolean): ByteArray?
    /** One thread at a time may use it, and it has to be closed. 0 is none. */
    external fun open(look: ByteArray, fine: Float): Long
    external fun close(studio: Long)
    external fun clip(studio: Long, name: ByteArray): ByteArray?
    /** The number of bytes, 0 for an empty picture, or below 0 how many are needed. */
    external fun picture(studio: Long, n: Int, layer: Int, room: ByteBuffer): Int
}

/** One kind of a piece, with its names in Arabic and in English and its usual colours. */
class Kind(val key: String, val ar: String, val en: String, val color: String, val second: String)
class Shelf(val key: String, val ar: String, val en: String, val noneAr: String, val noneEn: String, val kinds: List<Kind>)
class Outfit(val key: String, val ar: String, val en: String, val clothes: JSONObject)

/** All there is to wear, as the drawing itself knows it. */
object Closet {
    private val all by lazy { JSONObject(Studio.wardrobe()?.decodeToString() ?: "{}") }
    private fun <T> JSONArray.each(what: (JSONObject) -> T) = (0 until length()).map { what(getJSONObject(it)) }
    private fun JSONObject.name(key: String, i: Int) = getJSONArray(key).getString(i)

    val shelves by lazy {
        all.getJSONArray("pieces").each { p ->
            Shelf(p.getString("key"), p.name("names", 0), p.name("names", 1), p.name("none", 0), p.name("none", 1),
                p.getJSONArray("kinds").each { Kind(it.getString("key"), it.name("names", 0), it.name("names", 1), it.getString("color"), it.getString("second")) })
        }
    }
    val outfits by lazy { all.getJSONArray("outfits").each { Outfit(it.getString("key"), it.name("names", 0), it.name("names", 1), it.getJSONObject("clothes")) } }

    /** A new copy of how it looks at first, without clothes. */
    fun usual() = JSONObject(usual)
    private val usual by lazy { all.getJSONObject("usual").toString() }
}

/** Puts what [new] says over it. What it does not know it leaves out, so an old choice never spoils it. */
fun JSONObject.lay(new: JSONObject): JSONObject {
    for (key in new.keys()) {
        if (!has(key)) continue
        val (old, value) = get(key) to new.get(key)
        if (old is JSONObject) { if (value is JSONObject) old.lay(value) } else if (value !is JSONObject) put(key, value)
    }
    return this
}

fun JSONObject.at(path: String): Any? = path.split('.').fold(this as Any?) { o, k -> (o as? JSONObject)?.opt(k) }

/** The ready-made ones of the Windows program: what each leaves out is as at first. */
val FRIEND_READY: List<Triple<String, String, String>> = listOf(
    Triple("المعتاد", "Usual", "{}"),
    Triple("كراميل", "Caramel", """{"fur":{"color":"#E2CBAA","second":"#F6E8D2","length":30,"belly":false},"skin":"#F3D9B8","hair":{"style":"none"},"nose":{"on":false},"eyes":{"shape":"bead","color":"#2E2522"}}"""),
    Triple("ورقة", "Leaf", """{"fur":{"color":"#EDAA7C","second":"#FBDDBD","length":55,"belly":false},"hair":{"style":"leaf","color":"#7DB35A"}}"""),
    Triple("دبدوب", "Bear", """{"fur":{"color":"#C99A66","second":"#F0DBB8","belly":true,"length":45},"skin":"#F2D3AC","hair":{"style":"tuft"},"ears":{"shape":"round","size":110},"eyes":{"shape":"bead","color":"#3A2A20"}}"""),
    Triple("بسبوس", "Kitty", """{"fur":{"color":"#F0C98F","second":"#FFF1DA","belly":true,"length":50},"skin":"#FBE3C4","hair":{"style":"wave"},"ears":{"shape":"pointed"},"tail":"bushy","eyes":{"shape":"bright","color":"#6E9A4A"}}"""),
    Triple("أرنوب", "Bunny", """{"fur":{"color":"#F3E9DC","second":"#F7C9C2","length":45,"belly":false},"skin":"#FBE0CF","hair":{"style":"none"},"ears":{"shape":"long"},"tail":"puff","eyes":{"shape":"oval","color":"#3B2B2B"}}"""),
    Triple("بندق", "Hazel", """{"fur":{"color":"#A97952","second":"#E9CDA8","length":60,"belly":false},"skin":"#EFCDA5","hair":{"style":"fringe"},"ears":{"shape":"floppy"},"tail":"puff","eyes":{"shape":"bead","color":"#33231B"}}"""),
    Triple("غيمة", "Cloud", """{"fur":{"color":"#F5EFE6","second":"#FFFFFF","length":100,"belly":false},"skin":"#F6D8BE","hair":{"style":"curl"},"eyes":{"shape":"bead","color":"#3A3030"}}"""),
    Triple("ثعلوب", "Foxy", """{"fur":{"color":"#C4754A","second":"#F8E2C4","belly":true,"length":60},"skin":"#F8DDBC","hair":{"style":"tuft"},"ears":{"shape":"pointed","size":80},"tail":"bushy","eyes":{"shape":"oval","color":"#33221A"}}"""),
    Triple("ثلج", "Snow", """{"fur":{"color":"#B9CBD8","second":"#EEF5F9","belly":true,"length":80},"skin":"#F1DCCB","hair":{"style":"wave"},"ears":{"shape":"round","size":80},"eyes":{"shape":"bright","color":"#4C86B8"}}"""),
    Triple("ليلك", "Lilac", """{"fur":{"color":"#CDB6DE","second":"#F3E6F8","length":55,"belly":false},"skin":"#F8DDD0","hair":{"style":"curl"},"ears":{"shape":"floppy","size":80},"eyes":{"shape":"bright","color":"#8A5FB0"}}"""),
)

/** The look somebody chose, whole. Before there were so many, it was one of four by its name. */
fun friendDress(s: Store): JSONObject {
    val kept = s.string("friend_dress", "").ifEmpty { FRIEND_READY[when (s.string("friend_look", "usual")) { "bear" -> 3; "kitty" -> 4; "cloud" -> 7; else -> 0 }].third }
    return Closet.usual().lay(runCatching { JSONObject(kept) }.getOrDefault(JSONObject()))
}

/** What the drawing is told: the look, and what its days have done to it. */
fun friendTold(look: JSONObject, lived: Lived = Lived.NEW) = """{"look":$look,"hair":${lived.hair},"dirt":${lived.dirt},"old":${lived.old}}""".toByteArray()
