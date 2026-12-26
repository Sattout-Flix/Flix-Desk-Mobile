package com.flix.deskmobile.ui

import androidx.compose.foundation.clickable
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.flix.deskmobile.Store
import com.flix.deskmobile.widgets.Kind
import com.flix.deskmobile.widgets.Look
import com.flix.deskmobile.widgets.Widgets

/**
 * A choice shown as pictures. [sample] draws the real thing at [w] by [h] dp, and it is
 * shrunk to fit, so what is picked is what one gets.
 */
@Composable
fun <T> Pictures(title: String, options: List<Pair<T, String>>, value: T, across: Int, w: Int, h: Int, onPick: (T) -> Unit, sample: @Composable (T) -> Unit) {
    val g = LocalGlass.current
    Card {
        Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            options.chunked(across).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { (option, label) ->
                        val on = option == value
                        val shape = RoundedCornerShape(16.dp)
                        Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
                            BoxWithConstraints(Modifier.fillMaxWidth().clip(shape).border(if (on) 2.5.dp else 1.dp, if (on) g.accent else g.text.copy(alpha = 0.18f), shape)) {
                                val scale = maxWidth / w.dp
                                Box(Modifier.fillMaxWidth().height(h.dp * scale)) {
                                    Box(Modifier.wrapContentSize(AbsoluteAlignment.TopLeft, unbounded = true).requiredSize(w.dp, h.dp)
                                        .graphicsLayer { scaleX = scale; scaleY = scale; transformOrigin = TransformOrigin(0f, 0f) }
                                        .clearAndSetSemantics { }) { sample(option) }
                                    // On top, so a touch picks the picture and not something inside it.
                                    Box(Modifier.matchParentSize().selectable(on, role = Role.RadioButton) { onPick(option) })
                                }
                            }
                            Text(if (on) "✓ $label" else label, Modifier.clickable { onPick(option) }.padding(horizontal = 8.dp, vertical = 2.dp), color = if (on) g.accentText else g.text, fontSize = 14.sp,
                                fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, textAlign = TextAlign.Center, maxLines = 2)
                        }
                    }
                    repeat(across - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** [content] drawn at [w] by [h] dp and made smaller where it would not fit. */
@Composable
fun Shrunk(w: Int, h: Int, most: Int, tallest: Int, content: @Composable () -> Unit) {
    val scale = minOf(1f, most / w.toFloat(), tallest / h.toFloat())
    Box(Modifier.size((w * scale).dp, (h * scale).dp)) {
        Box(Modifier.wrapContentSize(AbsoluteAlignment.TopLeft, unbounded = true).requiredSize(w.dp, h.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale; transformOrigin = TransformOrigin(0f, 0f) }) { content() }
    }
}

/** One widget exactly as the home screen draws it. */
@Composable
fun WidgetPicture(kind: Kind, look: Look, w: Int, h: Int, version: Any, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val views = remember(kind, look, w, h, version) { Widgets.build(context, kind, w, h, look) }
    AndroidView({ FrameLayout(it) }, modifier.size(w.dp, h.dp)) { frame ->
        if (frame.tag !== views) {
            frame.tag = views
            frame.removeAllViews()
            frame.addView(views.apply(context, frame))
        }
    }
}

/** Everything about how the app looks, each choice with its picture. */
@Composable
fun LookPage(store: Store) {
    val g = LocalGlass.current
    Title(store.tr("المظهر", "Appearance"))
    val home = store.int("home_style", 0)
    Pictures(store.tr("شكل قسم الصلاة", "Prayer screen"), PRAYER_STYLES.mapIndexed { i, n -> i to store.tr(n.first, n.second) }, home, 3, 360, 600, { store.set("home_style", it) }) { HomePicture(store, it) }
    Pictures(store.tr("شكل فهرس القرآن", "Quran index"), QURAN_LISTS.mapIndexed { i, n -> i to store.tr(n.first, n.second) }, store.int("quran_list", 0), 2, 360, 340, { store.set("quran_list", it) }) { IndexPicture(store, it == 1) }
    ReadingPictures(store)
    Pictures(store.tr("الوضع", "Mode"), listOf(0 to store.tr("تلقائي", "Auto"), 1 to store.tr("فاتح", "Light"), 2 to store.tr("غامق", "Dark")), store.int("theme", 0), 3, 360, 600, { store.set("theme", it) }) { mode ->
        when (mode) {
            1 -> Themed(false) { HomePicture(store, home) }
            2 -> Themed(true) { HomePicture(store, home) }
            // Follows the phone: a half of each.
            else -> Box {
                Themed(false) { HomePicture(store, home) }
                Box(Modifier.matchParentSize().clip(androidx.compose.foundation.shape.GenericShape { size, _ ->
                    moveTo(size.width, 0f); lineTo(size.width, size.height); lineTo(0f, size.height); close()
                })) { Themed(true) { HomePicture(store, home) } }
            }
        }
    }
    Card {
        Text(store.tr("لون الأزرار والتحديد", "Accent colour"), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        Colors(store, store.int("accent", ACCENT.toInt())) { store.set("accent", it) }
    }
    Choice("اللغة · Language", listOf("ar" to "العربية", "en" to "English"), store.string("lang", "ar")) { store.set("lang", it) }
    Toggle(store.tr("ساعة 24", "24-hour clock"), null, store.bool("h24", true)) { store.set("h24", it) }
    Spacer(Modifier.height(4.dp))
}

/** The reading page's background and layout, used here and from the page itself. */
@Composable
fun ReadingPictures(store: Store) {
    val theme = store.int("read_theme", 0)
    val layout = store.int("read_layout", 1)
    Pictures(store.tr("خلفية القراءة", "Reading background"), READ_THEMES.mapIndexed { i, n -> i to store.tr(n.first, n.second) }, theme, 3, 360, 500, { store.set("read_theme", it) }) { ReaderPicture(store, it, layout) }
    Pictures(store.tr("ترتيب الآيات", "Verse layout"), READ_LAYOUTS.mapIndexed { i, n -> i to store.tr(n.first, n.second) }, layout, 2, 360, 400, { store.set("read_layout", it) }) { ReaderPicture(store, theme, it) }
}

@Composable
private fun Themed(dark: Boolean, content: @Composable () -> Unit) {
    val glass = Glass(LocalGlass.current.accent, dark)
    CompositionLocalProvider(LocalGlass provides glass, LocalContentColor provides glass.text) {
        Box(Modifier.fillMaxSize().background(glass.ground)) { content() }
    }
}
