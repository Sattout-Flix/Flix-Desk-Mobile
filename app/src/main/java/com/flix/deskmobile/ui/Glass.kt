package com.flix.deskmobile.ui

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Path
import androidx.compose.foundation.Canvas
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.BlendMode
import android.view.WindowManager
import androidx.compose.foundation.*
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogWindowProvider
import com.flix.deskmobile.Store

data class Glass(val accent: Color, val dark: Boolean, private val quiet: Float = 0.72f) {
    val text = if (dark) Color.White else Color(0xFF1B1A17)
    val soft = text.copy(alpha = quiet)
    val ground = if (dark) Color(0xFF0A0D14) else Color(0xFFF5F1E8)

    /** The accent as writing: moved toward black or white until it can be read on every card. */
    val accentText = (0..25).map { lerp(accent, if (dark) Color.White else Color.Black, it * 0.04f) }
        .first { contrast(it, if (dark) Color(0xFF4E413F) else Color(0xFFF1E1D2)) >= 4.5f }

    /** Writing on the accent. */
    val onAccent = Color(0xFF1A1206).let { if (contrast(it, accent) > contrast(Color.White, accent)) it else Color.White }
}

const val ACCENT = 0xFFE87722

private fun contrast(a: Color, b: Color): Float {
    val x = a.luminance() + 0.05f
    val y = b.luminance() + 0.05f
    return maxOf(x, y) / minOf(x, y)
}

val LocalGlass = staticCompositionLocalOf { Glass(Color(ACCENT), true) }

@Composable
fun GlassTheme(store: Store, version: Int, content: @Composable () -> Unit) {
    val system = isSystemInDarkTheme()
    val glass = remember(version, system) {
        val dark = when (store.int("theme", 0)) { 1 -> false; 2 -> true; else -> system }
        Glass(Color(store.int("accent", ACCENT.toInt())), dark)
    }
    val view = LocalView.current
    LaunchedEffect(glass.dark) {
        (view.context as? android.app.Activity)?.window?.insetsController?.let {
            val light = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            it.setSystemBarsAppearance(if (glass.dark) 0 else light, light)
        }
    }
    val scheme = (if (glass.dark) darkColorScheme() else lightColorScheme()).copy(
        primary = glass.accent, onPrimary = glass.onAccent, background = glass.ground, onBackground = glass.text,
        surface = glass.ground, onSurface = glass.text,
    )
    CompositionLocalProvider(LocalGlass provides glass, LocalContentColor provides glass.text) {
        MaterialTheme(colorScheme = scheme) {
            // Two soft lights behind everything give the glass something to show.
            Box(Modifier.fillMaxSize().background(glass.ground).drawBehind {
                // In light the page keeps to ivory, gold and teal, whatever accent is chosen.
                val (warm, cool) = if (glass.dark) glass.accent.copy(alpha = 0.30f) to Color(0xFF2C5C9E).copy(alpha = 0.40f) else Color(0xFFE3B565).copy(alpha = 0.42f) to Color(0xFF2F7F86).copy(alpha = 0.24f)
                drawRect(Brush.radialGradient(listOf(warm, Color.Transparent), Offset(size.width, 0f), size.width))
                drawRect(Brush.radialGradient(listOf(cool, Color.Transparent), Offset(0f, size.height * 0.75f), size.width * 1.1f))
            }) {
                Box(Modifier.fillMaxWidth().height(340.dp).girih(glass.gold.copy(alpha = if (glass.dark) 0.10f else 0.16f)))
                // In English an Arabic text still runs from the right.
                if (!store.english) content()
                else CompositionLocalProvider(LocalTextStyle provides LocalTextStyle.current.copy(textDirection = androidx.compose.ui.text.style.TextDirection.Content), content = content)
            }
        }
    }
}

fun Modifier.glass(g: Glass, radius: Int = 26, lit: Boolean = false): Modifier {
    val shape = RoundedCornerShape(radius.dp)
    val fill = when {
        // Nearly solid, so what shines behind cannot muddy its colour.
        lit -> (if (g.dark) lerp(g.ground, g.accent, 0.33f) else lerp(Color.White, g.accent, 0.25f)).let { listOf(it.copy(alpha = 0.95f), it.copy(alpha = 0.8f)) }
        g.dark -> listOf(Color.White.copy(alpha = 0.13f), Color.White.copy(alpha = 0.05f))
        else -> listOf(Color.White.copy(alpha = 0.80f), Color.White.copy(alpha = 0.50f))
    }
    val edge = listOf(Color.White.copy(alpha = if (g.dark) 0.34f else 1f), Color.White.copy(alpha = if (g.dark) 0.08f else 0.6f))
    return clip(shape).background(Brush.linearGradient(fill)).border(1.dp, Brush.linearGradient(edge), shape)
}

@Composable
fun Card(modifier: Modifier = Modifier, lit: Boolean = false, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val g = LocalGlass.current
    Column(
        modifier.fillMaxWidth().glass(g, lit = lit)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(16.dp),
        content = content,
    )
}

/** Leads back to the page before; null on the four main pages. */
val LocalBack = staticCompositionLocalOf<(() -> Unit)?> { null }

@Composable
fun BackMark(color: Color = LocalGlass.current.text) {
    val back = LocalBack.current ?: return
    val right = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    val label = if (right) "رجوع" else "Back"
    Box(Modifier.size(44.dp).clip(CircleShape).background(color.copy(alpha = 0.10f)).clickable(onClickLabel = label, onClick = back).semantics { contentDescription = label }, Alignment.Center) {
        Canvas(Modifier.size(20.dp)) {
            fun x(v: Float) = size.width * (if (right) v else 1 - v)
            val path = Path().apply { moveTo(x(0.34f), size.height * 0.16f); lineTo(x(0.70f), size.height * 0.5f); lineTo(x(0.34f), size.height * 0.84f) }
            drawPath(path, color, style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable
fun Title(text: String) = Row(verticalAlignment = Alignment.CenterVertically) {
    if (LocalBack.current != null) { BackMark(); Spacer(Modifier.width(12.dp)) }
    Text(text, fontSize = 28.sp, fontWeight = FontWeight.Bold)
}

@Composable
fun Soft(text: String, modifier: Modifier = Modifier) = Text(text, modifier, fontSize = 15.sp, color = LocalGlass.current.soft)

@Composable
fun Line(title: String, sub: String? = null, onClick: (() -> Unit)? = null, end: @Composable () -> Unit = {}) {
    Card(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 20.sp)
                if (sub != null) Soft(sub)
            }
            end()
        }
    }
}

@Composable
fun Toggle(title: String, sub: String?, value: Boolean, onChange: (Boolean) -> Unit) =
    Line(title, sub, { onChange(!value) }) { Switch(value, null, Modifier.semantics { toggleableState = ToggleableState(value); role = Role.Switch }, colors = LocalGlass.current.let { SwitchDefaults.colors(checkedThumbColor = Color.White, uncheckedThumbColor = it.soft, uncheckedTrackColor = it.text.copy(alpha = 0.08f), uncheckedBorderColor = it.text.copy(alpha = 0.3f)) }) }

@Composable
fun Chip(text: String, on: Boolean, onClick: () -> Unit) {
    val g = LocalGlass.current
    val shape = RoundedCornerShape(14.dp)
    Text(
        text,
        Modifier.clip(shape).background(if (on) g.accent else g.text.copy(alpha = 0.07f))
            .border(1.dp, g.text.copy(alpha = 0.14f), shape).clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        color = if (on) g.onAccent else g.text, fontSize = 16.sp,
    )
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun <T> Chips(options: List<Pair<T, String>>, isOn: (T) -> Boolean, onPick: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, label) -> Chip(label, isOn(value)) { onPick(value) } }
    }
}

@Composable
fun <T> Choice(title: String, options: List<Pair<T, String>>, value: T, onPick: (T) -> Unit) {
    Card {
        Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        Chips(options, { it == value }, onPick)
    }
}

@Composable
fun Stepper(title: String, value: Int, label: String = "$value", step: Int = 1, range: IntRange, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), fontSize = 17.sp)
        RoundButton("−") { onChange((value - step).coerceIn(range)) }
        Text(label, Modifier.widthIn(min = 70.dp).padding(horizontal = 8.dp), fontSize = 17.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        RoundButton("+") { onChange((value + step).coerceIn(range)) }
    }
}

@Composable
private fun RoundButton(sign: String, onClick: () -> Unit) {
    val g = LocalGlass.current
    Box(Modifier.size(48.dp).clip(CircleShape).background(g.text.copy(alpha = 0.08f)).border(1.dp, g.text.copy(alpha = 0.16f), CircleShape).clickable(onClick = onClick), Alignment.Center) {
        Text(sign, fontSize = 24.sp)
    }
}

/** A section's heading, the same on every page. */
@Composable
fun Heading(text: String) = Text(text, Modifier.padding(top = 6.dp), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = LocalGlass.current.gold)

/** What scrolls thins out at the edges, so nothing is cut off in a straight line. */
fun Modifier.fade(top: Dp, bottom: Dp) = graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen).drawWithContent {
    drawContent()
    if (top > 0.dp) drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black), 0f, top.toPx()), size = Size(size.width, top.toPx()), blendMode = BlendMode.DstIn)
    val b = bottom.toPx()
    drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), size.height - b, size.height), Offset(0f, size.height - b), Size(size.width, b), blendMode = BlendMode.DstIn)
}

private val presets = listOf(ACCENT, 0xFFFF8A1F, 0xFFEAB308, 0xFF10B981, 0xFF14B8A6, 0xFF3B82F6, 0xFFA855F7, 0xFFEC4899, 0xFFEF4444, 0xFF141828)
    .map { it.toInt() }

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun Colors(store: Store, value: Int, onPick: (Int) -> Unit) {
    val g = LocalGlass.current
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp), maxItemsInEachRow = 5) {
        presets.forEach {
            Box(Modifier.size(48.dp).clip(CircleShape).background(Color(it))
                .border(if (it == value) 3.dp else 1.dp, g.text.copy(alpha = if (it == value) 1f else 0.3f), CircleShape)
                .clickable { onPick(it) })
        }
    }
    var hue by remember(value) { mutableFloatStateOf(FloatArray(3).also { android.graphics.Color.colorToHSV(value, it) }[0]) }
    fun shade(h: Float) = android.graphics.Color.HSVToColor(floatArrayOf(h, 0.85f, 0.95f))
    Spacer(Modifier.height(14.dp))
    Text(store.tr("أو اسحب لأي لون تاني", "Or slide to any other colour"), fontSize = 15.sp, color = g.soft)
    val hues = List(13) { Color(shade(it * 30f % 360)) }
        .let { if (androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl) it.reversed() else it }

    Box(Modifier.fillMaxWidth(), Alignment.Center) {
        Box(Modifier.fillMaxWidth().height(18.dp).clip(CircleShape).background(Brush.horizontalGradient(hues)))
        Slider(
            hue, { hue = it }, valueRange = 0f..359f, onValueChangeFinished = { onPick(shade(hue)) },
            colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.Transparent, inactiveTrackColor = Color.Transparent),
        )
    }
}

/** A sheet of glass over the screen, blurring what is behind it where the phone allows. [stays]: open after a choice, so it gets a button to close it. */
@Composable
fun Sheet(onDismiss: () -> Unit, stays: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val g = LocalGlass.current
    val direction = androidx.compose.ui.platform.LocalLayoutDirection.current
    Dialog(onDismissRequest = onDismiss) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            window?.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            window?.attributes = window?.attributes?.apply { blurBehindRadius = 60 }
        }
        CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides direction, LocalContentColor provides g.text) {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 640.dp).clip(RoundedCornerShape(30.dp))
                    .background(g.ground.copy(alpha = 0.94f)).border(1.dp, g.text.copy(alpha = 0.16f), RoundedCornerShape(30.dp)),
            ) {
                Column(
                    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    content = content,
                )
                if (stays) Text(
                    if (direction == androidx.compose.ui.unit.LayoutDirection.Rtl) "تم" else "Done",
                    Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, bottom = 16.dp, top = 4.dp).clip(RoundedCornerShape(18.dp)).background(g.accent).clickable(onClick = onDismiss).padding(vertical = 13.dp),
                    color = g.onAccent, fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
    }
}
