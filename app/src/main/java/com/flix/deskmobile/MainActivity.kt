package com.flix.deskmobile

import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import android.os.Bundle
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.flix.deskmobile.alerts.Alerts
import com.flix.deskmobile.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private val asked = mutableStateOf("home")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // After a rotation the page that was open stays.
        asked.value = if (savedInstanceState == null) intent.getStringExtra("page") ?: "home" else ""
        val store = Store(this)
        News.settle(store)
        if (savedInstanceState == null) Updates.opened(true)
        setContent { App(store, asked) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        asked.value = intent.getStringExtra("page") ?: "home"
    }

    override fun onResume() {
        super.onResume()
        Alerts.schedule(this)
        com.flix.deskmobile.prayer.Travel.look(this, true)
    }

    override fun onStart() {
        super.onStart()
        Updates.opened(false)
    }

    override fun onStop() {
        super.onStop()
        Updates.left()
        // Whatever was changed in here takes effect now.
        Alerts.schedule(this)
        val app = applicationContext
        kotlin.concurrent.thread { runCatching { com.flix.deskmobile.widgets.Widgets.previews(app) } }
    }
}

@Composable
private fun App(store: Store, asked: MutableState<String>) {
    // Empty after a restart for which nothing was kept, as after an update.
    var page by rememberSaveable { mutableStateOf(asked.value.ifEmpty { "home" }) }
    // The pages passed on the way here; back goes through them.
    var trail by rememberSaveable { mutableStateOf(listOf<String>()) }
    // Keeps each page as it was left: its scroll, its open tab.
    val kept = rememberSaveableStateHolder()
    LaunchedEffect(asked.value) {
        if (asked.value.isNotEmpty()) { if (asked.value != page) kept.removeState(asked.value); page = asked.value; trail = emptyList(); asked.value = "" }
    }
    // Any change of a setting redraws the whole screen.
    var version by remember { mutableIntStateOf(0) }
    DisposableEffect(store) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> version++ }
        store.prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { store.prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    // A changed time or alert counts at once, also while the app stays open.
    LaunchedEffect(version) {
        if (version > 0) { delay(500); withContext(Dispatchers.Default) { Alerts.schedule(store.context) } }
    }
    val direction = version.let { if (store.english) LayoutDirection.Ltr else LayoutDirection.Rtl }

    CompositionLocalProvider(LocalLayoutDirection provides direction) {
        GlassTheme(store, version) {
            val tabs = listOf("home", "quran", "adhkar", "more")
            // This version is not to be used any more. That is settled when the app is opened, never while someone is at something.
            var closed by rememberSaveable { mutableStateOf(Updates.closed(store)) }
            var settled by rememberSaveable { mutableLongStateOf(0) }
            LaunchedEffect(Updates.opening) {
                val opening = Updates.opening
                if (settled == opening) return@LaunchedEffect
                settled = opening
                closed = Updates.closed(store)
                withContext(Dispatchers.IO) { Updates.glance(store) }
                if (page == "home" && android.os.SystemClock.elapsedRealtime() - opening < 5000 && Updates.closed(store)) closed = true
            }
            if (closed && remember(version) { Updates.required(store) }) { RequiredPage(store, version) { closed = false }; return@GlassTheme }

            // After an update the first page tells what is new, once.
            var news by rememberSaveable { mutableStateOf(false) }
            val sounding = com.flix.deskmobile.alerts.AdhanService.sounding.value
            // And before an update, that there is one.
            var offer by rememberSaveable { mutableStateOf(false) }
            val since = remember(page, Updates.opening) { android.os.SystemClock.elapsedRealtime() }
            LaunchedEffect(page, version, sounding, since) {
                if (page != "home" || sounding || news || offer) return@LaunchedEffect
                if (News.due(store)) { delay(300); news = true; News.shown(store) }
                // Only when the page has just come, not into the middle of something.
                else if (android.os.SystemClock.elapsedRealtime() - since < 5000 && Updates.due(store)) { delay(300); offer = true; Updates.offered(store) }
            }
            val go: (String) -> Unit = {
                if (it == "news") news = true
                else if (it != page) {
                    kept.removeState(it)
                    trail = when {
                        it in tabs -> emptyList()
                        // From one surah to the next is still the same reading.
                        it.startsWith("surah_") && page.startsWith("surah_") -> trail
                        else -> trail + page
                    }
                    page = it
                }
            }
            val back = { page = trail.lastOrNull() ?: "home"; trail = trail.dropLast(1) }
            BackHandler(page != "home") { back() }
            CompositionLocalProvider(LocalBack provides if (page in tabs) null else back) {
                key(page) { kept.SaveableStateProvider(page) { Screen(store, version, page, go) } }
            }
            SideEffect { News.open = news }
            if (news) NewsSheet(store, { news = false }, go) else if (offer) UpdateSheet(store, { offer = false }, go)
        }
    }
}
