package com.flix.deskmobile.ui

import android.animation.ValueAnimator
import android.app.NotificationManager
import android.view.WindowInsetsController
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.flix.deskmobile.Store
import com.flix.deskmobile.Updates
import kotlinx.coroutines.launch
import org.json.JSONObject

/** One thing that is new. [page]: where to try it, if there is such a place. */
class New(val id: String, val title: String, val text: String, val glyph: String, val page: String)

/**
 * What is new, from the file that also goes into each release. The app has it with it, so it can tell without the internet, and
 * however the new version came to the phone.
 * news_read: the version up to which the news were read. news_shown: the version that has already shown them by itself.
 */
object News {
    const val MOST = 6
    private var file: JSONObject? = null

    /** The sheet stands open, so the first page behind it need not speak of them. */
    var open by mutableStateOf(false)

    private fun file(s: Store) = file ?: runCatching { JSONObject(s.context.assets.open("news.json").bufferedReader().use { it.readText() }) }.getOrDefault(JSONObject()).also { file = it }

    /** From the newest, this one, to the oldest. */
    fun versions(s: Store): List<String> = file(s).keys().asSequence().filter { !Updates.newer(it, Updates.mine) }.toList()
        .sortedWith { a, b -> if (Updates.newer(a, b)) -1 else if (Updates.newer(b, a)) 1 else 0 }

    fun of(s: Store, version: String): List<New> {
        val all = file(s).optJSONObject(version)?.optJSONArray(s.tr("ar", "en")) ?: return emptyList()
        return (0 until all.length()).mapNotNull { i -> all.optJSONArray(i)?.let { New("$version/$i", it.optString(0), it.optString(1), it.optString(2, "update"), it.optString(3)) } }
    }

    /** Before the first page: someone new has nothing to catch up on, and someone from an older version has. */
    fun settle(s: Store) {
        if (s.prefs.contains("news_read")) return
        val p = s.context.packageManager.getPackageInfo(s.context.packageName, 0)
        val from = s.string("update_from", "")
        s.set("news_read", when {
            p.firstInstallTime == p.lastUpdateTime -> Updates.mine
            Updates.newer(Updates.mine, from) -> from
            // Nobody knows which it was: the news of this one.
            else -> versions(s).firstOrNull { Updates.newer(Updates.mine, it) } ?: Updates.mine
        })
    }

    fun since(s: Store) = s.string("news_read", Updates.mine)
    fun unread(s: Store): List<New> = since(s).let { read -> versions(s).filter { Updates.newer(it, read) } }.flatMap { of(s, it) }
    fun tried(s: Store) = s.string("news_tried", "").split(' ').toSet()

    /** To be shown by itself, once for each version. */
    fun due(s: Store) = s.chosen && s.string("news_shown", "") != Updates.mine && unread(s).isNotEmpty()

    /** Something was tried, and the rest is still waiting. */
    fun rest(s: Store) = !open && s.string("news_shown", "") == Updates.mine && unread(s).isNotEmpty()

    fun shown(s: Store) {
        s.set("news_shown", Updates.mine)
        // The notice that says the same.
        if (Updates.found(s) == null) s.context.getSystemService(NotificationManager::class.java).cancel(6)
    }

    fun read(s: Store) { if (since(s) != Updates.mine || s.prefs.contains("news_tried")) s.prefs.edit().putString("news_read", Updates.mine).putString("news_shown", Updates.mine).remove("news_tried").apply() }

    fun tried(s: Store, one: New) {
        val now = tried(s) + one.id
        if (unread(s).none { it.page.isNotEmpty() && it.id !in now }) read(s) else s.set("news_tried", now.joinToString(" ").trim())
    }
}

/** A version number stays as it is within Arabic. */
fun plain(version: String) = "\u200e$version\u200e"

@Composable
fun NewItem(store: Store, one: New, tried: Boolean = false, onTry: (New) -> Unit) {
    val g = LocalGlass.current
    val label = store.tr("جرّبها", "Try it")
    Row(
        Modifier.fillMaxWidth().glass(g, 22).then(if (one.page.isNotEmpty()) Modifier.clickable(onClickLabel = label) { onTry(one) } else Modifier.semantics(mergeDescendants = true) {}).padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // With very large letters the words need the room.
        if (LocalDensity.current.fontScale <= 1.5f) Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(g.gold.copy(alpha = 0.12f)), Alignment.Center) {
            if (tried) Text("✓", color = g.gold, fontSize = 20.sp, fontWeight = FontWeight.Bold) else Glyph(one.glyph, g.gold, 26.dp)
        }
        Column(Modifier.weight(1f)) {
            Text(one.title, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            if (one.text.isNotEmpty()) Soft(one.text)
            if (one.page.isNotEmpty()) Text(label, Modifier.padding(top = 6.dp), color = g.accentText, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/** After an update, over the first page: what is new. The next prayer above it stays in sight. */
@Composable
fun NewsSheet(store: Store, onClose: () -> Unit, go: (String) -> Unit) {
    val g = LocalGlass.current
    val direction = LocalLayoutDirection.current
    // As it was when it opened, whatever is noted meanwhile.
    val all = remember { News.unread(store) }
    val since = remember { News.since(store) }
    val tried = remember { News.tried(store) }
    val moves = remember { ValueAnimator.areAnimatorsEnabled() }
    val there = remember { Animatable(if (moves) 0f else 1f) }
    val scope = rememberCoroutineScope()
    val born = remember { android.os.SystemClock.uptimeMillis() }
    var leaving by remember { mutableStateOf(false) }
    fun leave(then: () -> Unit) {
        if (leaving) return
        leaving = true
        scope.launch { if (moves) there.animateTo(0f, tween(160)); onClose(); then() }
    }
    val done = { leave { News.read(store) } }
    LaunchedEffect(Unit) { if (moves) there.animateTo(1f, tween(260)) }

    Dialog(done, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            // Its own shade, so that it comes and goes with the sheet.
            window?.setDimAmount(0f)
            window?.setWindowAnimations(0)
            // Behind it is the sky of the first page.
            window?.insetsController?.setSystemBarsAppearance(0, WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS)
        }
        CompositionLocalProvider(LocalLayoutDirection provides direction, LocalContentColor provides g.text) {
            BoxWithConstraints(
                Modifier.fillMaxSize().drawBehind { drawRect(Color.Black, alpha = 0.35f * there.value) }
                    // A touch that was meant for the page before does not close it.
                    .pointerInput(Unit) { detectTapGestures { if (android.os.SystemClock.uptimeMillis() - born > 700) done() } },
                Alignment.BottomCenter,
            ) {
                val shape = RoundedCornerShape(30.dp)
                Column(
                    Modifier.navigationBarsPadding().padding(start = 14.dp, end = 14.dp, bottom = 10.dp).widthIn(max = 560.dp).fillMaxWidth().heightIn(max = maxHeight * if (maxHeight < 480.dp) 0.86f else 0.62f)
                        .graphicsLayer { alpha = there.value; translationY = (1 - there.value) * 40.dp.toPx() }
                        .clip(shape).background(g.ground.copy(alpha = 0.98f)).border(1.dp, g.text.copy(alpha = 0.16f), shape)
                        .pointerInput(Unit) { detectTapGestures { } }
                        .semantics { paneTitle = store.tr("الجديد في أوّاب", "New in Awwab") },
                ) {
                    Column(Modifier.fillMaxWidth().girih(g.gold.copy(alpha = if (g.dark) 0.10f else 0.16f)).padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 12.dp)) {
                        Text(store.tr("الجديد في أوّاب", "New in Awwab"), Modifier.semantics { heading() }, color = g.gold, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        // More than one version since the last time.
                        val several = remember { News.versions(store).count { Updates.newer(it, since) } > 1 }
                        Soft(if (several) store.tr("من النسخة ${plain(since)} إلى ${plain(Updates.mine)}", "From version $since to ${Updates.mine}") else store.tr("النسخة ${plain(Updates.mine)}", "Version ${Updates.mine}"))
                    }
                    val scroll = rememberScrollState()
                    Column(
                        Modifier.weight(1f, fill = false).then(if (scroll.canScrollForward) Modifier.fade(0.dp, 28.dp) else Modifier).verticalScroll(scroll).padding(horizontal = 14.dp),
                        Arrangement.spacedBy(10.dp),
                    ) {
                        all.take(News.MOST).forEach { one -> NewItem(store, one, one.id in tried) { leave { News.tried(store, it); go(it.page) } } }
                        if (all.size > News.MOST) Text(store.tr("كل الجديد", "Everything new"), Modifier.clip(RoundedCornerShape(14.dp)).clickable { leave { go("update") } }.padding(horizontal = 14.dp, vertical = 12.dp), color = g.accentText, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        store.tr("حسنًا", "Got it"),
                        Modifier.fillMaxWidth().padding(14.dp).clip(RoundedCornerShape(18.dp)).background(g.accent).clickable(onClick = done).padding(vertical = 13.dp),
                        color = g.onAccent, fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}
