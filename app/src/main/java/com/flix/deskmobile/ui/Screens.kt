package com.flix.deskmobile.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flix.deskmobile.Store

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Screen(store: Store, version: Int, page: String, go: (String) -> Unit) {
    // These two draw their sky under the status bar.
    val picture = page == "home" || page.startsWith("adhan")
    // A page of the Quran has the screen to itself.
    val reading = page == "wird" || page.startsWith("surah_")
    Column(Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
        Box(Modifier.weight(1f).fillMaxWidth().then(if (reading) Modifier else Modifier.fade(if (picture) 0.dp else 10.dp, 18.dp)).then(if (picture) Modifier else Modifier.statusBarsPadding().padding(horizontal = 14.dp))) {
            run {
                when {
                    page == "quran" -> QuranIndex(store, version, go)
                    page == "wird" -> Reader(store, version, remember { wirdTarget(store) }, go)
                    page.startsWith("surah_") -> Reader(store, version, page.removePrefix("surah_"), go)
                    page == "adhkar" -> Page { AdhkarMenu(store, go) }
                    page.startsWith("adhkar_") -> AdhkarCounter(store, page == "adhkar_morning")
                    page == "more" -> Page { More(store, go) }
                    page == "qibla" -> Page { QiblaPage(store) }
                    page == "tasbih" -> Tasbih(store)
                    page == "imsakiya" -> Imsakiya(store)
                    page == "calendar" -> Page { HijriPage(store) }
                    page.startsWith("widgets") -> WidgetSettings(store, version, page.substringAfter('_', ""))
                    page == "settings" -> Page { Settings(store, version, go) }
                    page == "sources" -> rememberScrollState().let { Page(it) { SourcesPage(store, version, it, go) } }
                    page == "screen" -> Page { AdhanLookPage(store, version) }
                    page == "update" -> Page { UpdatePage(store, version, go) }
                    page == "look" -> Page { LookPage(store) }
                    page == "notch" -> NotchSettings(store, version, go)
                    page == "friend" -> FriendSettings(store, version)
                    page.startsWith("adhan") -> AdhanPage(store, version, page.substringAfter('_', ""), go)
                    else -> Home(store, version, go)
                }
            }
        }
        val tab = when {
            page == "quran" || reading -> "quran"
            page.startsWith("adhkar") -> "adhkar"
            picture || page in listOf("screen", "qibla", "tasbih", "imsakiya") -> "home"
            else -> "more"
        }
        val g = LocalGlass.current
        // While typing the room belongs to the results.
        if (!WindowInsets.isImeVisible && !reading) Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp).glass(g, 30).padding(6.dp)) {
            listOf(
                Triple("home", "mosque", store.tr("الصلاة", "Prayer")), Triple("quran", "quran", store.tr("القرآن", "Quran")),
                Triple("adhkar", "dua", store.tr("الأذكار", "Adhkar")), Triple("more", "more", store.tr("المزيد", "More")),
            ).forEach { (id, icon, label) ->
                val on = id == tab
                Column(Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).background(if (on) g.accent.copy(alpha = 0.2f) else Color.Transparent).clickable { go(id) }.padding(vertical = 8.dp),
                    Arrangement.spacedBy(3.dp), Alignment.CenterHorizontally) {
                    Glyph(icon, if (on) g.accentText else g.soft, 25.dp)
                    Text(label, color = if (on) g.accentText else g.soft, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, fontSize = 13.sp)
                }
            }
        }
    }
}

/** What a page leaves free above its first card. */
val PAGE_TOP = 14.dp

/** A scrolling page of cards. */
@Composable
fun Page(scroll: ScrollState = rememberScrollState(), content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(scroll).padding(top = PAGE_TOP),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

/** Asks for the notification permission, saying why, only while it is missing. */
@Composable
fun NotificationAsk(store: Store) {
    val context = LocalContext.current
    fun granted() = context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    var ok by remember { mutableStateOf(android.os.Build.VERSION.SDK_INT < 33 || granted()) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok = it }
    if (ok) return
    Card(lit = true) {
        Text(store.tr("ليصلك الأذان والتذكير يحتاج التطبيق إلى إذن الإشعارات.", "To deliver the adhan and reminders, the app needs the notification permission."), fontSize = 17.sp)
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Chip(store.tr("السماح", "Allow"), true) { ask.launch(Manifest.permission.POST_NOTIFICATIONS) }
        }
    }
}
