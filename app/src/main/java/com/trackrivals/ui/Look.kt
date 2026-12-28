package com.trackrivals.ui

import com.trackrivals.game.BatteryView
import com.trackrivals.game.Power
import com.trackrivals.sound.Ears
import androidx.compose.foundation.layout.size
import androidx.compose.ui.geometry.Size
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.util.LruCache
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The colours of the theme that is on. What each is for: [Colours]. */
object Ink {
    private val now get() = Themes.now.ink
    val asphalt get() = now.asphalt
    val road get() = now.road
    val well get() = now.well
    val seam get() = now.seam
    val bone get() = now.bone
    val dim get() = now.dim
    val main get() = now.main
    val onMain get() = now.onMain
    val plate get() = now.plate
    val onPlate get() = now.onPlate
    val mark get() = now.mark
    val red get() = now.red
    val yellow get() = now.yellow
    val green get() = now.green
}

private val narrow = FontFamily(Typeface.create("sans-serif-condensed", Typeface.BOLD))

object Type {
    val poster get() = TextStyle(fontFamily = narrow, fontWeight = FontWeight.Black, fontSize = 52.sp, lineHeight = 48.sp, color = Ink.bone)
    val title get() = TextStyle(fontFamily = narrow, fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 28.sp, color = Ink.bone)
    val head get() = TextStyle(fontFamily = narrow, fontWeight = FontWeight.Bold, fontSize = 19.sp, lineHeight = 22.sp, color = Ink.bone)
    val body get() = TextStyle(fontSize = 14.sp, lineHeight = 19.sp, color = Ink.bone)
    val small get() = TextStyle(fontSize = 13.sp, lineHeight = 17.sp, color = Ink.dim)
    val figure get() = TextStyle(fontFamily = narrow, fontWeight = FontWeight.Bold, fontSize = 34.sp, lineHeight = 34.sp, color = Ink.bone, fontFeatureSettings = "tnum")
}

val Plate get() = Themes.now.plate
internal val edge get() = Plate

/** A worn shell plate: flat colour, a lit upper edge, scratches that never move, and a heavy ink outline. */
fun Modifier.plate(colour: Color, wear: Int = 0, line: Dp = 3.dp): Modifier = clip(Plate).drawWithCache {
    val r = kotlin.random.Random(wear * 7919 + 13)
    val dark = if (colour.luminance() > 0.12f) Ink.asphalt.copy(alpha = 0.30f) else Ink.bone.copy(alpha = 0.10f)
    val lit = Color.White.copy(alpha = if (colour.luminance() > 0.12f) 0.45f else 0.10f)
    val nicks = List(if (wear == 0) 0 else 9) { val x = r.nextFloat() * size.width; val y = r.nextFloat() * size.height; val l = (4 + r.nextInt(16)).dp.toPx(); Offset(x, y) to Offset(x + l, y - l * (0.2f + 0.5f * r.nextFloat())) }
    val rim = Plate.createOutline(size, layoutDirection, this)
    onDrawWithContent {
        drawRect(colour)
        drawLine(lit, Offset(0f, line.toPx() * 1.1f), Offset(size.width, line.toPx() * 1.1f), 2.dp.toPx())
        nicks.forEach { (a, b) -> drawLine(dark, a, b, 1.5.dp.toPx(), StrokeCap.Round) }
        drawContent()
        drawOutline(rim, Ink.well, style = Stroke(line.toPx() * 2))
    }
}

@Composable
fun Say(text: String, style: TextStyle = Type.body, modifier: Modifier = Modifier, color: Color = style.color, lines: Int = Int.MAX_VALUE) =
    Text(text, modifier, color = color, style = style, maxLines = lines, overflow = TextOverflow.Ellipsis)

/** @param dull looks switched off and does nothing, but a controller can still land on it, or it could not scroll past */
@Composable
fun Key(label: String, modifier: Modifier = Modifier, main: Boolean = false, enabled: Boolean = true, start: Boolean = false, dull: Boolean = false, onClick: () -> Unit) {
    val off = !enabled || dull
    val back = if (off) Ink.road else if (main) Ink.main else Ink.plate
    val touch = remember { MutableInteractionSource() }
    Box(
        modifier.squashy(touch).marked(touch).heightIn(min = 48.dp).plate(back, if (off) 0 else label.length).startHere(start).clickable(touch, LocalIndication.current, enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 18.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) { Say(label, Type.head, color = if (off) Ink.dim else if (main) Ink.onMain else Ink.onPlate, lines = 1) }
}

/** A yellow frame around what the controller would press. It is gone as soon as the screen is touched. */
@Composable
fun Modifier.marked(touch: InteractionSource): Modifier {
    val here by touch.collectIsFocusedAsState()
    val show by rememberUpdatedState(here && LocalInputModeManager.current.inputMode == InputMode.Keyboard)
    return drawWithCache {
        val rim = Plate.createOutline(size, layoutDirection, this)
        val inside = Path().apply { addOutline(rim) }
        onDrawWithContent {
            drawContent()
            if (show) clipPath(inside) { drawOutline(rim, Ink.well, style = Stroke(16.dp.toPx())); drawOutline(rim, Ink.yellow, style = Stroke(11.dp.toPx())) }
        }
    }
}

/** Where the controller starts on a screen. */
@Composable
fun Modifier.startHere(on: Boolean): Modifier {
    val me = remember { FocusRequester() }
    val pad = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    LaunchedEffect(pad) { if (pad && on) { withFrameNanos { }; runCatching { me.requestFocus() } } }
    return focusRequester(me)
}

/** Gives way under a finger and springs back. */
@Composable
fun Modifier.squashy(touch: InteractionSource): Modifier {
    val down by touch.collectIsPressedAsState()
    val q by animateFloatAsState(if (down) 1f else 0f, spring(dampingRatio = 0.32f, stiffness = 900f), label = "squash")
    return graphicsLayer { scaleX = 1f + 0.03f * q; scaleY = 1f - 0.09f * q }
}

/** One choice out of a few, side by side. */
@Composable
fun <T> Pick(options: List<Pair<T, String>>, chosen: T, modifier: Modifier = Modifier, start: Boolean = false, onPick: (T) -> Unit) {
    Row(modifier.clip(edge).background(Ink.well), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        options.forEach { (value, label) ->
            val on = value == chosen
            val touch = remember { MutableInteractionSource() }
            Box(
                Modifier.marked(touch).heightIn(min = 44.dp).clip(edge).background(if (on) Ink.main else Color.Transparent).startHere(start && on).selectable(on, touch, LocalIndication.current, role = Role.RadioButton) { onPick(value) }.padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) { Say(label, Type.body.copy(fontWeight = FontWeight.SemiBold), color = if (on) Ink.onMain else Ink.bone, lines = 1) }
        }
    }
}

@Composable
fun Panel(modifier: Modifier = Modifier, marked: Boolean = false, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.plate(Ink.road.copy(alpha = 0.94f)).then(if (marked) Modifier.border(4.dp, Ink.main, edge) else Modifier).padding(16.dp), content = content)

/** Hazard tape. */
@Composable
fun Kerb(modifier: Modifier = Modifier, height: Dp = 8.dp) = Canvas(modifier.fillMaxWidth().height(height).clipToBounds()) {
    val w = size.height * 1.6f
    var x = -w
    var red = true
    while (x < size.width) {
        drawPath(Path().apply { moveTo(x + size.height, 0f); lineTo(x + w + size.height, 0f); lineTo(x + w, size.height); lineTo(x, size.height); close() }, if (red) Ink.yellow else Ink.well)
        x += w
        red = !red
    }
}

@Composable
fun Bar(part: Float, color: Color, modifier: Modifier = Modifier, height: Dp = 8.dp) = Canvas(modifier.height(height).clip(RoundedCornerShape(2.dp))) {
    drawRect(Ink.seam)
    drawRect(color, size = size.copy(width = size.width * part.coerceIn(0f, 1f)))
}

/** A battery: how full it is, or a bolt while it charges. */
@Composable
fun Cell(b: BatteryView, modifier: Modifier = Modifier) = Canvas(modifier.size(38.dp, 18.dp).semantics { contentDescription = b.told }) {
    val line = 2.dp.toPx(); val knob = 4.dp.toPx(); val w = size.width - knob; val h = size.height
    val colour = when { b.onCharger -> Ink.green; b.low -> Ink.red; (b.full ?: 0) < 40 -> Ink.yellow; else -> Ink.green }
    drawRect(Ink.asphalt, size = Size(w, h))
    val part = (b.full ?: 0) / 100f
    if (part > 0) drawRect(colour, Offset(line * 2, line * 2), Size(((w - line * 4) * part).coerceAtLeast(line), h - line * 4))
    drawRect(Ink.bone, Offset(line / 2, line / 2), Size(w - line, h - line), style = Stroke(line))
    drawRect(Ink.bone, Offset(w, h * 0.3f), Size(knob, h * 0.4f))
    if (b.onCharger) drawPath(Path().apply { moveTo(w * 0.56f, h * 0.12f); lineTo(w * 0.34f, h * 0.56f); lineTo(w * 0.48f, h * 0.56f); lineTo(w * 0.42f, h * 0.88f); lineTo(w * 0.66f, h * 0.42f); lineTo(w * 0.52f, h * 0.42f); close() }, if (part > 0.55f) Ink.asphalt else Ink.yellow)
}

@Composable
fun Page(title: String, back: () -> Unit, mood: Mood, dim: Float = 0.45f, actions: @Composable RowScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit) = Box(Modifier.fillMaxSize().background(Ink.asphalt)) {
    Backdrop(mood, Modifier.fillMaxSize(), dim)
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout).padding(horizontal = 20.dp, vertical = 12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Key("Back", onClick = back)
            Spacer(Modifier.width(6.dp))
            Say(title.uppercase(), Type.title)
            Spacer(Modifier.weight(1f))
            actions()
        }
        Spacer(Modifier.height(12.dp))
        content()
    }
}

// ---- pictures ----

private val pictures = object : LruCache<String, ImageBitmap>(48 * 1024) { override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4 / 1024 }

fun picture(c: Context, path: String): ImageBitmap? = pictures.get(path) ?: try {
    c.assets.open(path).use { BitmapFactory.decodeStream(it) }?.asImageBitmap()?.also { pictures.put(path, it) }
} catch (_: Exception) { null }

/** @param view "side", "front" or "top" */
fun carPicture(c: Context, car: String, view: String) = picture(c, "cars/${car}_$view.webp") ?: picture(c, "cars/car_unknown_$view.webp")

/** The hero: the crash test dummy you play as. Shows him from the top down, as much as fits, or [whole], standing on the lower edge. */
@Composable
fun HeroPicture(modifier: Modifier = Modifier, whole: Boolean = false) {
    val c = LocalContext.current
    val img = remember { picture(c, "people/hero.webp") } ?: return
    Image(img, "You", modifier.clipToBounds(), alignment = if (whole) Alignment.BottomCenter else Alignment.TopCenter, contentScale = if (whole) ContentScale.Fit else ContentScale.Crop, filterQuality = FilterQuality.Medium)
}

/** Lets [who] say [text] out loud while it is on the screen. */
@Composable
fun Aloud(who: String, text: String?, after: Long = 0) = Aloud(listOfNotNull(text?.let { who to it }), after)

/** Lets them speak one after the other, as who and text, while it is all on the screen. */
@Composable
fun Aloud(lines: List<Pair<String, String>>, after: Long = 0) = DisposableEffect(lines) {
    if (lines.isNotEmpty()) Ears.say(lines, after)
    onDispose { if (lines.isNotEmpty()) Ears.hush(lines) }
}

/** What someone says, on a plate beside them. */
@Composable
fun Speech(text: String, modifier: Modifier = Modifier, small: Boolean = false) =
    Say(text, if (small) Type.small.copy(color = Ink.asphalt, fontWeight = FontWeight.SemiBold) else Type.head, modifier.plate(Ink.bone, line = 2.dp).padding(horizontal = if (small) 8.dp else 14.dp, vertical = if (small) 5.dp else 10.dp), color = Ink.asphalt)

@Composable
fun CarPicture(car: String, view: String, modifier: Modifier = Modifier, describe: String? = null) {
    val c = LocalContext.current
    val img = remember(car, view) { carPicture(c, car, view) }
    if (img != null) Image(img, describe, modifier, contentScale = ContentScale.Fit) else Box(modifier)
}

fun clock(ms: Long): String = "%d:%02d.%d".format(ms / 60_000, ms / 1000 % 60, ms / 100 % 10)
