package com.trackrivals.ui

import android.content.Context
import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.trackrivals.fx.HitStop
import com.trackrivals.fx.Particles
import com.trackrivals.fx.Speck
import com.trackrivals.fx.Spring
import com.trackrivals.fx.Wind
import com.trackrivals.game.Bump
import com.trackrivals.game.CarView
import com.trackrivals.game.GameView
import com.trackrivals.game.Item
import com.trackrivals.game.Kind
import com.trackrivals.game.Role
import com.trackrivals.game.Shape
import com.trackrivals.game.Smash
import com.trackrivals.game.Use
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

// ---- a car as the hero of a screen ----

class Lamp(val x: Float, val y: Float, val r: Float, val colour: Color) { val core = glow(colour, 1f, 0.28f); val beam = glow(colour, 1f, 0.4f) }
private var lampTable: Map<String, List<Lamp>>? = null

/** Where each car's lamps are in its pictures, measured when the pictures were made. */
private fun lamps(c: Context, car: String, view: String): List<Lamp> {
    val t = lampTable ?: try {
        val a = JSONObject(c.assets.open("car_art.json").bufferedReader().use { it.readText() }).getJSONArray("cars")
        (0 until a.length()).map { a.getJSONObject(it) }.flatMap { o ->
            val l = o.optJSONObject("lamps") ?: JSONObject()
            l.keys().asSequence().map { v -> "${o.getString("id")}/$v" to l.getJSONArray(v).let { q -> (0 until q.length()).map { i -> q.getJSONArray(i).let { Lamp(it.getDouble(0).toFloat(), it.getDouble(1).toFloat(), it.getDouble(2).toFloat(), Color(android.graphics.Color.parseColor(it.getString(3)))) } } } }.toList()
        }.toMap()
    } catch (_: Exception) { emptyMap() }.also { lampTable = it }
    return t["$car/$view"] ?: emptyList()
}

/** A car standing in a scene: engine tremble, glowing lamps with beams in the haze, dust blowing past. Tap it and it hops. */
@Composable
fun HeroCar(car: String, view: String, m: Mood, name: String, modifier: Modifier = Modifier, dust: Boolean = true, hops: Boolean = true) {
    val c = LocalContext.current
    val img = remember(car, view) { carPicture(c, car, view) } ?: return
    val lamps = remember(car, view) { lamps(c, car, view) }
    val lift = remember(car) { Spring(1f, 210f, 11f) }                               // drops in when it appears
    val specks = remember { Particles(60, Random(9)) }
    val time = rememberFrames { t, dt ->
        lift.step(0f, dt)
        if (dust && Random.nextFloat() < dt * 14 * m.wind) specks.emit(1, Speck.DUST, -0.05f, 0.80f + Random.nextFloat() * 0.18f, 0xD9C9B4, 0.05f, 0.010f, 2.6f, pushX = 0.25f)
        specks.step(dt, 0f, Wind.at(t) * m.wind * 1.4f)
    }
    val touch = remember { MutableInteractionSource() }
    Box(modifier.semantics { contentDescription = name }.then(if (hops) Modifier.focusProperties { canFocus = false }.clickable(touch, null) { lift.kick(9f) } else Modifier)) {
        fun DrawScope.placed(f: DrawScope.(Offset, Size) -> Unit) {
            val s = minOf(size.width / img.width, size.height / img.height)
            val w = Size(img.width * s, img.height * s)
            val o = Offset((size.width - w.width) / 2, size.height - w.height)
            val up = lift.value * size.height * 0.10f
            // Falling stretches it, landing squashes it; the volume stays the same.
            val sy = (1f + lift.speed.coerceIn(-6f, 6f) * -0.012f - (if (lift.value < 0) -lift.value * 0.5f else 0f)).coerceIn(0.86f, 1.12f)
            val tremble = sin(time.floatValue * 47f) * 0.35f + sin(time.floatValue * 2.1f) * 0.8f
            translate(0f, -up.coerceAtLeast(0f) + tremble) { scale(1f / sy, sy, Offset(size.width / 2, size.height)) { f(o, w) } }
        }
        Canvas(Modifier.fillMaxSize()) {
            time.floatValue
            placed { o, w -> drawImage(img, dstOffset = IntOffset(o.x.roundToInt(), o.y.roundToInt()), dstSize = IntSize(w.width.roundToInt(), w.height.roundToInt())) }
            specks(specks, false, size.height) { x, y -> Offset(x * size.width, y * size.height) }
        }
        if (lamps.isNotEmpty()) Bloom(Modifier.fillMaxSize(), 12.dp) {
            val t = time.floatValue
            placed { o, w ->
                lamps.forEach { l ->
                    val at = Offset(o.x + l.x * w.width, o.y + l.y * w.height)
                    val r = l.r * w.width
                    val a = 0.80f + 0.06f * sin(t * 9f) + 0.05f * sin(t * 23f)
                    glowAt(l.core, at, r * 3.2f, a)
                    if (view == "front" && l.colour.red > 0.8f && l.colour.green > 0.8f) {
                        for (k in 1..6) {
                            val u = k / 6f
                            val o2 = Offset(at.x + w.width * 0.20f * u, at.y + w.height * 0.20f * u)
                            val wide = r * (0.9f + 3.4f * u)
                            glowAt(l.beam, o2, wide * 1.5f, 0.17f * (1 - u))
                        }
                    }
                }
            }
        }
    }
}

/** Paper falling over a win. */
@Composable
fun Confetti(m: Mood, modifier: Modifier = Modifier) {
    val p = remember { Particles(170, Random(4)) }
    val time = rememberFrames { t, dt ->
        if (t < 5f && Random.nextFloat() < dt * 45) p.emit(1, Speck.PAPER, Random.nextFloat(), -0.04f, listOf(0xFF4B2B, 0xF4EFE6, 0xFFC72C, 0x58B7FF)[Random.nextInt(4)], 0.12f, 0.010f, 6f)
        p.step(dt, 0.55f, (Wind.at(t) - 0.4f) * m.wind * 0.35f)
    }
    Canvas(modifier) { time.floatValue; specks(p, false, size.height) { x, y -> Offset(x * size.width, y * size.height) } }
}

// ---- the race seen from above ----

private class Shown {
    var x = 0f; var y = 0f; var h = 0f; var set = false
    var energy = 1f; var out = false; var lane = -1; var speed = 0
    val squash = Spring(0f, 300f, 13f)
    val wait = FloatArray(8); val charge = FloatArray(8); val fired = FloatArray(8) { -9f }
}

/** A word that flies off the page when something breaks. */
private class Burst(val text: String, val x: Float, val y: Float, val colour: Color, val at: Float, val lean: Float, val size: Float) { companion object { const val LASTS = 0.95f } }
private val CRASHES = listOf("WRECKED!", "KRAK!", "BLAM!", "KRUNCH!", "THUD!")
private fun smash(b: Bump, n: Int) = when (b.how) { Smash.BEHIND -> listOf("KRUNCH!", "THUD!", "BAM!")[n % 3]; Smash.HEAD_ON -> listOf("KRAK!", "BLAM!")[n % 2]; Smash.SIDE -> "SKRRT!"; Smash.WRECK -> "CLANG!"; Smash.STRIP -> null }

private fun DrawScope.burst(f: Fit, b: Burst, t: Float) {
    val age = (t - b.at) / Burst.LASTS
    if (age !in 0f..1f) return
    // Too big at first, then right, then gone.
    val grow = if (age < 0.12f) age / 0.12f * 1.25f else 1f + 0.25f * (1 - ((age - 0.12f) / 0.12f).coerceAtMost(1f))
    val fade = (1 - (age - 0.75f) / 0.25f).coerceIn(0f, 1f)
    val high = 26.dp.toPx() * b.size * grow
    val rx = high * (0.62f + b.text.length * 0.30f); val ry = high * 1.25f
    val o = f.at(b.x, b.y).let { Offset(it.x.coerceIn(rx.coerceAtMost(size.width / 2), size.width - rx.coerceAtMost(size.width / 2)), (it.y - 16.dp.toPx()).coerceIn(ry.coerceAtMost(size.height / 2), size.height - ry.coerceAtMost(size.height / 2))) }
    val star = Path().apply { for (k in 0 until 28) { val a = k * PI.toFloat() / 14; val r = if (k % 2 == 0) 1f + 0.16f * sin(k * 2.7f) else 0.72f; val p = Offset(o.x + cos(a) * rx * r, o.y + sin(a) * ry * r); if (k == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }; close() }
    rotate(b.lean, o) {
        drawPath(star, Ink.well.copy(alpha = fade), style = Stroke(7.dp.toPx(), join = androidx.compose.ui.graphics.StrokeJoin.Round))
        drawPath(star, b.colour.copy(alpha = fade)); lettering(b.text, o, high, Ink.bone, 0f, 0.26f, fade)
    }
}

/** Everything that moves on the map. It is fed with what the race engine shows and gives nothing back. */
private class Show {
    val cars = HashMap<String, Shown>()
    val specks = Particles(320, Random(5))
    val stop = HitStop()
    val shake = Spring(0f, 420f, 12f)
    var stripAt = 0L
    var stripGlow = 0f
    var bumpAt = 0L
    val bursts = ArrayList<Burst>()
    private var word = 0

    private fun burst(text: String, x: Float, y: Float, colour: Color, t: Float, size: Float = 1f) { bursts.add(Burst(text, x, y, colour, t, if (word++ % 2 == 0) -9f else 7f, size)) }

    fun step(v: GameView, t: Float, dt: Float, now: Long) {
        val track = v.track ?: return
        v.cars.forEach { c ->
            val s = cars.getOrPut(c.id) { Shown() }
            val p = c.pose ?: return@forEach
            if (!s.set) { s.x = p.x.toFloat(); s.y = p.y.toFloat(); s.h = p.heading.toFloat(); s.set = true; s.energy = c.energy; s.lane = c.lane }
            val mine = c.role.person
            if (c.out && !s.out) {
                stop.hit(now, if (mine) 100 else 80)
                shake.kick(if (mine) 26f else 14f); s.squash.kick(-11f)
                burst(CRASHES[word % CRASHES.size], s.x, s.y, if (mine) Ink.red else Ink.yellow, t)
                specks.emit(46, Speck.SPARK, s.x, s.y, 0xFFC72C, 1.1f, 0.010f, 0.55f); specks.emit(12, Speck.SPARK, s.x, s.y, 0xFFFFFF, 0.6f, 0.014f, 0.35f)
                specks.emit(14, Speck.SMOKE, s.x, s.y, 0x9A9CA4, 0.22f, 0.022f, 1.5f)
            } else if (c.energy < s.energy - 0.012f && !c.out && s.energy <= 1f && c.slowed.not()) {
                val drop = s.energy - c.energy
                if (v.cars.any { o -> o.id != c.id && o.items.any { it.item.attack && it.held || (it.item.attack && it.wait > 0.6f) } }) { specks.emit((6 + drop * 60).toInt().coerceAtMost(22), Speck.SPARK, s.x, s.y, 0xFF8A3D, 0.8f, 0.007f, 0.35f); s.squash.kick(-3f * drop.coerceAtMost(0.6f) - 1f) }
            }
            if (c.out && Random.nextFloat() < dt * 12) specks.emit(1, Speck.SMOKE, s.x, s.y, 0x70737C, 0.08f, 0.018f, 1.3f)
            if (s.lane != c.lane && s.lane >= 0) { specks.emit(7, Speck.DUST, s.x, s.y, 0xB9B3A8, 0.18f, 0.012f, 0.6f); s.squash.kick(2.2f) }
            if (c.speed > s.speed + 250) { s.squash.kick(3f); specks.emit(8, Speck.DUST, s.x - cos(s.h) * 0.05f, s.y - sin(s.h) * 0.05f, 0xB9B3A8, 0.3f, 0.014f, 0.7f, s.h + PI.toFloat(), 0.9f) }
            if (c.boosted) specks.emit(2, Speck.SPARK, s.x - cos(s.h) * 0.05f, s.y - sin(s.h) * 0.05f, 0x62D28F, 0.9f, 0.009f, 0.25f, s.h + PI.toFloat(), 0.5f)
            c.items.forEachIndexed { i, it ->
                if (i >= 8) return@forEachIndexed
                if (it.item.attack && ((it.item.use == Use.TAP && it.wait > s.wait[i] + 0.4f) || (it.item.use == Use.CHARGE && s.charge[i] > 0.02f && it.charge == 0f))) { s.fired[i] = t; s.squash.kick(-2f) }
                s.wait[i] = it.wait; s.charge[i] = it.charge
            }
            s.energy = c.energy; s.out = c.out; s.lane = c.lane; s.speed = c.speed
        }
        v.bumps.filter { it.at > bumpAt }.forEach { b ->
            bumpAt = b.at
            val mine = v.cars.any { it.role.person && (it.id == b.car || it.id == b.by) }
            val x = b.pose.x.toFloat(); val y = b.pose.y.toFloat()
            stop.hit(now, (30 + 50 * b.hard).toInt().toLong()); shake.kick((4f + 14f * b.hard) * if (mine) 1f else 0.5f)
            for (id in listOf(b.car, b.by)) cars[id]?.squash?.kick(-3f - 6f * b.hard)
            // A wreck gets its own, bigger word at the same moment.
            if (v.cars.none { it.id == b.car && it.out && cars[it.id]?.out == false }) smash(b, word)?.let { burst(it, x, y, if (mine) Ink.red else Ink.yellow, t, 0.6f + 0.4f * b.hard) }
            specks.emit((10 + 26 * b.hard).toInt(), Speck.SPARK, x, y, 0xFFC72C, 0.9f, 0.009f, 0.45f); specks.emit((4 + 8 * b.hard).toInt(), Speck.SMOKE, x, y, 0x9A9CA4, 0.18f, 0.018f, 1.1f)
        }
        if (v.stripAt != 0L && v.stripAt != stripAt) {
            stripAt = v.stripAt; stripGlow = 1f; stop.hit(now, 45); shake.kick(6f)
            // Small: it comes on every lap and must not hide the cars. A hit gets its own big word.
            track.pieces.indices.firstOrNull { track.pieces[it].kind == Kind.STRIP }?.let { val p = track.pose(it, 0.5, 0f); burst("ZZAP!", p.x.toFloat(), p.y.toFloat(), Color(0xFF9CE4FF), t, 0.55f) }
            track.pieces.indices.filter { track.pieces[it].kind == Kind.STRIP }.forEach { i -> repeat(8) { k -> val p = track.pose(i, k / 8.0, (Random.nextFloat() - 0.5f) * 170); specks.emit(4, Speck.SPARK, p.x.toFloat(), p.y.toFloat(), if (k % 2 == 0) 0xFFC72C else 0xFFFFFF, 0.7f, 0.007f, 0.4f) } }
        }
        bursts.removeAll { t - it.at > Burst.LASTS }
        val held = stop.holds(now)
        val d = if (held) dt * 0.06f else dt
        stripGlow = (stripGlow - d * 1.8f).coerceAtLeast(0f)
        shake.step(0f, dt)
        specks.step(d, 0f, Wind.at(t) * 0.12f)
        if (held) return
        // The engine reports twenty times a second; the picture glides between the reports.
        val pull = 1 - exp(-dt * 16f)
        v.cars.forEach { c ->
            val s = cars[c.id] ?: return@forEach
            val p = c.pose ?: return@forEach
            if (kotlin.math.hypot(p.x - s.x, p.y - s.y) > 0.8) { s.x = p.x.toFloat(); s.y = p.y.toFloat() }
            s.x += (p.x.toFloat() - s.x) * pull; s.y += (p.y.toFloat() - s.y) * pull
            var turn = (p.heading.toFloat() - s.h) % (2 * PI.toFloat())
            if (turn > PI) turn -= 2 * PI.toFloat(); if (turn < -PI) turn += 2 * PI.toFloat()
            s.h += turn * pull
            s.squash.step(0f, dt)
        }
    }
}

/** The track with everything on it, in three heights: road, cars, light and sparks. They slide apart when the phone tilts. */
@Composable
fun RaceStage(v: GameView, m: Mood, modifier: Modifier = Modifier) {
    val track = v.track ?: return
    val context = LocalContext.current
    val fx = LocalEffects.current
    val latest by rememberUpdatedState(v)
    val show = remember(track) { Show() }
    val tilt = rememberTilt()
    val time = rememberFrames { t, dt -> show.step(latest, t, dt, SystemClock.elapsedRealtime()) }
    val teams = remember(v.cars.map { it.rgb }) { v.cars.associate { it.id to glow(Color(0xFF000000 or it.rgb.toLong())) } }
    val tops = remember(v.cars.map { it.model.id }) { v.cars.associate { it.id to carPicture(context, it.model.id, "top") } }
    fun shift(height: Float) = Modifier.fillMaxSize().graphicsLayer {
        val t = time.floatValue
        val s = if (fx.level == 0) 0f else show.shake.value
        translationX = (s * sin(t * 71f) - tilt.x * height * 5f).dp.toPx(); translationY = (s * cos(t * 53f) - tilt.y * height * 4f).dp.toPx()
    }
    Box(modifier) {
        TrackMap(track, shift(0f))
        Canvas(shift(0.6f).semantics { contentDescription = "Cars on the track" }) {
            time.floatValue
            val f = Fit(track, size.width, size.height)
            latest.mines.forEach { drawCircle(Color.Black.copy(alpha = 0.4f), 0.03f * f.scale, f.at(it) + Offset(4f, 6f)); drawCircle(Ink.red, 0.03f * f.scale, f.at(it)); drawCircle(Ink.bone, 0.012f * f.scale, f.at(it)) }
            specks(show.specks, false, f.scale) { x, y -> f.at(x, y) }
            val sun = Offset(m.sunX - 0.5f, m.sunY - 0.5f)
            latest.cars.forEach { c ->
                val s = show.cars[c.id]?.takeIf { it.set && c.pose != null } ?: return@forEach
                val still = fx.level == 0
                val o = if (still) f.at(c.pose!!) else f.at(s.x, s.y)
                val len = (c.model.lengthM * 1.75 * f.scale).toFloat()
                val img = tops[c.id] ?: return@forEach
                val q = s.squash.value.coerceIn(-0.45f, 0.45f)
                val w = len * img.width / img.height
                val turn = f.degrees(if (still) c.pose!!.heading else s.h.toDouble())
                // The shadow falls away from the light.
                rotate(turn, o - sun * len * 0.22f) { drawRoundRect(Color.Black.copy(alpha = 0.42f), (o - sun * len * 0.22f) - Offset(w * 0.42f, len * 0.46f), Size(w * 0.84f, len * 0.92f), androidx.compose.ui.geometry.CornerRadius(w * 0.3f)) }
                rotate(turn, o) { scale(1 / (1 + q), 1 + q, o) {
                    drawImage(img, dstOffset = IntOffset((o.x - w / 2).roundToInt(), (o.y - len / 2).roundToInt()), dstSize = IntSize(w.roundToInt(), len.roundToInt()), alpha = if (c.lost || c.linkDown) 0.4f else if (c.out) 0.55f else 1f)
                } }
            }
        }
        Bloom(shift(1f), 9.dp) {
            val t = time.floatValue
            val f = Fit(track, size.width, size.height)
            track.pieces.indices.filter { track.pieces[it].kind == Kind.STRIP }.forEach { i -> stripGlow(f, track, i, t, show.stripGlow) }
            latest.cars.forEach { c -> show.cars[c.id]?.takeIf { it.set && c.pose != null }?.let { carGlow(f, c, it, t, teams[c.id]) } }
            specks(show.specks, true, f.scale) { x, y -> f.at(x, y) }
        }
        Canvas(shift(1.4f)) { val t = time.floatValue; val f = Fit(track, size.width, size.height)
            // With two people driving, everybody has to find their own car at a glance.
            if (latest.cars.any { it.role == Role.FRIEND }) latest.cars.forEach { c -> show.cars[c.id]?.takeIf { it.set && c.role.person && c.pose != null }?.let { lettering("${c.role.number}", f.at(it.x, it.y) - Offset(0f, (c.model.lengthM * 1.75 * f.scale).toFloat() * 0.74f + 12.dp.toPx()), 20.dp.toPx(), c.role.tint) } }
            show.bursts.forEach { burst(f, it, t) }
        }
    }
}

/** Light running along the strip in the driving direction. */
private fun DrawScope.stripGlow(f: Fit, t: com.trackrivals.game.Track, i: Int, time: Float, flash: Float) {
    for (k in 0..3) {
        val u = ((k / 4f + time * 0.55f) % 1f).toDouble()
        val a = (sin(u * PI).toFloat() * 0.55f + flash).coerceAtMost(1f)
        val tip = f.at(t.pose(i, (u + 0.05).coerceAtMost(1.0), 0f)); val l = f.at(t.pose(i, (u - 0.06).coerceAtLeast(0.0), -72f)); val r = f.at(t.pose(i, (u - 0.06).coerceAtLeast(0.0), 72f))
        val c = if (flash > 0.3f) Ink.yellow else Ink.red
        drawLine(c.copy(alpha = a), l, tip, 0.012f * f.scale, StrokeCap.Round); drawLine(c.copy(alpha = a), r, tip, 0.012f * f.scale, StrokeCap.Round)
    }
}

private val BLUE = Color(0xFF58B7FF)

private fun DrawScope.carGlow(f: Fit, c: CarView, s: Shown, t: Float, team: Brush?) {
    val o = f.at(s.x, s.y)
    val mine = c.role.person
    val len = (c.model.lengthM * 1.75 * f.scale).toFloat()
    if (!c.out && team != null) glowAt(team, o, len * 0.85f, 0.5f)
    // Your own car always carries a ring, so you never lose it.
    if (mine) drawCircle(c.role.tint.copy(alpha = 0.75f), len * 0.74f, o, style = Stroke(2.5f))
    if (c.shielded) { drawCircle(BLUE.copy(alpha = 0.20f + 0.08f * sin(t * 13f)), len * 0.70f, o); drawCircle(BLUE, len * (0.70f + 0.02f * sin(t * 13f)), o, style = Stroke(len * 0.06f)) }
    c.items.forEachIndexed { i, it ->
        if (i >= 8) return@forEachIndexed
        val since = t - s.fired[i]
        val colour = if (!it.item.attack) BLUE else if (mine) Ink.yellow else Ink.red
        val nose = f.at(s.x + cos(s.h) * 0.05f, s.y + sin(s.h) * 0.05f)
        if (it.charge > 0) drawCircle(colour, len * (0.08f + 0.22f * it.charge) * (1 + 0.1f * sin(t * 40f)), nose)
        if (it.held && it.charge == 0f && it.item.use == Use.HOLD && it.item.shape != Shape.SELF) shot(f, s, it.item, colour, (t * 3.2f) % 1f, 0.75f)
        else if (since in 0f..0.28f) shot(f, s, it.item, colour, since / 0.28f, 1f - since / 0.28f)
    }
}

/** The shape a weapon really reaches, with light running through it. */
private fun DrawScope.shot(f: Fit, s: Shown, i: Item, c: Color, run: Float, power: Float) {
    val h = s.h + if (i.behind) PI.toFloat() else 0f
    fun at(ahead: Float, side: Float) = f.at(s.x + cos(h) * ahead + sin(h) * side, s.y + sin(h) * ahead - cos(h) * side)
    val far = i.reach.toFloat().coerceAtMost(2.2f)
    val start = at(0.05f, 0f)
    when (i.shape) {
        Shape.BOX -> {
            val w = i.halfWidth.toFloat().coerceIn(0.012f, 0.12f)
            val p = Path().apply { at(0.05f, -w * 0.4f).let { moveTo(it.x, it.y) }; at(far, -w).let { lineTo(it.x, it.y) }; at(far, w).let { lineTo(it.x, it.y) }; at(0.05f, w * 0.4f).let { lineTo(it.x, it.y) }; close() }
            drawPath(p, Brush.radialGradient(listOf(c.copy(alpha = 0.6f * power), c.copy(alpha = 0.08f * power)), start, far * f.scale))
            for (k in 0..3) { val u = (run + k / 4f) % 1f; drawLine(Color.White.copy(alpha = power * (1 - u)), at(0.05f + u * far * 0.9f, 0f), at(0.05f + (u * 0.9f + 0.09f) * far, 0f), 0.012f * f.scale, StrokeCap.Round) }
        }
        Shape.CONE, Shape.TRACK_AHEAD -> {
            val half = (if (i.shape == Shape.CONE) i.coneRad.toFloat() / 2 else 0.3f).coerceIn(0.12f, 1.4f)
            for (k in 0..2) {
                val u = (run + k / 3f) % 1f
                val r = far.coerceAtMost(0.9f) * (0.15f + 0.85f * u)
                val p = Path().apply { for (q in 0..8) { val a = -half + q / 8f * 2 * half; at(cos(a) * r, sin(a) * r).let { if (q == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } } }
                drawPath(p, c.copy(alpha = power * (1 - u) * 0.9f), style = Stroke(0.02f * f.scale * (1 - u * 0.5f), cap = StrokeCap.Round))
            }
        }
        Shape.CIRCLE -> { val o = f.at(s.x, s.y); drawCircle(c.copy(alpha = 0.20f * power), far * f.scale * run, o); drawCircle(c.copy(alpha = power), far * f.scale * run, o, style = Stroke(0.02f * f.scale)) }
        Shape.SELF -> Unit
    }
}
