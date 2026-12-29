package com.flix.deskmobile.ui

import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.flix.deskmobile.Alert
import com.flix.deskmobile.Store
import com.flix.deskmobile.alerts.AdhanService
import com.flix.deskmobile.alerts.Alerts
import com.flix.deskmobile.prayer.Prayer
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** The adhan and its samples use the alarm sound, so a sample is as loud as the real one. */
val ALARM: AudioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()

/**
 * How loud each adhan is, all five under each other so that they can be compared. Letting go of one plays a few seconds of it.
 * [onChange]: this prayer has no adhan, and the person wants to change that.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Loudness(store: Store, version: Int, onChange: (Prayer) -> Unit) {
    val g = LocalGlass.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val owner = LocalLifecycleOwner.current
    // One player for all, so there are never two at once.
    val player = remember { MediaPlayer() }
    var heard by remember { mutableStateOf<Prayer?>(null) }
    var sample by remember { mutableStateOf<Job?>(null) }
    fun hush() { sample?.cancel(); runCatching { player.reset() }; heard = null }
    DisposableEffect(owner) {
        val leaving = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) hush() }
        owner.lifecycle.addObserver(leaving)
        onDispose { owner.lifecycle.removeObserver(leaving); hush(); player.release() }
    }
    fun play(p: Prayer, percent: Int) {
        hush()
        if (AdhanService.sounding.value) return
        sample = scope.launch {
            // Whoever moves it step by step hears only where it stops.
            delay(350)
            runCatching {
                player.setAudioAttributes(ALARM)
                player.setDataSource(context, Alerts.adhanUri(context, Alerts.adhanChoice(store, p)))
                Alerts.strength(percent).let { player.setVolume(it, it) }
                player.prepare()
                player.start()
            }.onSuccess { heard = p; delay(5000) }
            hush()
        }
    }

    val scale = LocalDensity.current.fontScale
    Column(Modifier.fillMaxWidth().glass(g, 30).padding(14.dp)) {
        Soft(store.tr("حرّك الشريط ثم ارفع إصبعك لتسمع.", "Move a slider and let go to listen."))
        Spacer(Modifier.height(4.dp))
        (Prayer.entries - Prayer.SUNRISE).forEach { p ->
            val alert = store.alert(p)
            val at = remember(p, version) { SliderState(value = store.volume(p).toFloat(), steps = 18, trackRange = 5f..100f) }
            val volume = at.value.roundToInt()
            val slider = @Composable { room: Modifier ->
                Slider(
                    at, { at.value = it }, room.semantics { contentDescription = store.tr("قوة صوت أذان ", "Loudness of the adhan, ") + store.label(p) },
                    onValueChangeFinished = { at.value.roundToInt().let { store.set("volume_${p.name}", it); play(p, it) } },
                    thumb = { Box(Modifier.size(22.dp).clip(CircleShape).background(g.accent).border(2.dp, Color.White, CircleShape)) },
                    // Five of the usual thick ones would be a wall of colour.
                    track = { SliderDefaults.Track(it, Modifier.height(6.dp), colors = SliderDefaults.colors(activeTrackColor = g.accent, inactiveTrackColor = g.text.copy(alpha = 0.18f)), drawStopIndicator = null, drawTick = { _, _ -> }, thumbTrackGapSize = 0.dp) },
                )
            }
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Glyph(p.name, if (alert == Alert.ADHAN) g.gold else g.soft, 24.dp)
                Spacer(Modifier.width(10.dp))
                Text(store.label(p), Modifier.width(66.dp * scale.coerceIn(1f, 2f)), color = if (alert == Alert.ADHAN) g.text else g.soft, fontSize = 17.sp, maxLines = 1)
                if (alert != Alert.ADHAN) {
                    Soft(alertName(store, alert), Modifier.weight(1f).padding(horizontal = 8.dp))
                    Text(store.tr("تغيير", "Change"), Modifier.clip(CircleShape).clickable { onChange(p) }.padding(horizontal = 10.dp, vertical = 12.dp), color = g.accentText, fontSize = 16.sp)
                } else {
                    if (scale <= 1.3f) slider(Modifier.weight(1f).padding(start = 4.dp, end = 10.dp)) else Spacer(Modifier.weight(1f))
                    Box(Modifier.widthIn(min = 48.dp).heightIn(min = 48.dp), Alignment.Center) {
                        if (heard == p) Box(Modifier.size(40.dp).clip(CircleShape).background(g.accent).clickable(onClickLabel = store.tr("إيقاف", "Stop")) { hush() }, Alignment.Center) { Glyph("stop", g.onAccent, 18.dp) }
                        else Text("\u200e$volume%", fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1, softWrap = false)
                    }
                }
            }
            if (alert == Alert.ADHAN && scale > 1.3f) slider(Modifier.fillMaxWidth())
        }
        // What a hundred means is the phone's to say.
        val awake by owner.lifecycle.currentStateAsState()
        val alarm = remember(awake, heard) { context.getSystemService(AudioManager::class.java).run { getStreamVolume(AudioManager.STREAM_ALARM) * 100 / getStreamMaxVolume(AudioManager.STREAM_ALARM).coerceAtLeast(1) } }
        Box(Modifier.padding(top = 6.dp, bottom = 2.dp).fillMaxWidth().height(1.dp).background(g.text.copy(alpha = 0.12f)))
        Row(Modifier.fillMaxWidth().clickable { context.startActivity(Intent(android.provider.Settings.ACTION_SOUND_SETTINGS)) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Soft(store.tr("أقصاه صوت المنبه في هاتفك: الآن \u200e$alarm%\u200e", "At most the phone's alarm volume: now $alarm%"), Modifier.weight(1f))
            Spacer(Modifier.width(12.dp))
            Text(store.tr("تغيير", "Change"), Modifier.padding(horizontal = 10.dp), color = g.accentText, fontSize = 16.sp)
        }
    }
}
