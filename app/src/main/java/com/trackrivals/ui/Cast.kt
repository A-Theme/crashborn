package com.trackrivals.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.trackrivals.fx.Chain
import com.trackrivals.fx.Reach
import com.trackrivals.fx.Spring
import com.trackrivals.fx.Wind
import com.trackrivals.fx.reach
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sin

/** What a character is doing. Each is only a set of places to reach for; springs and joints do the acting. */
enum class Act { IDLE, GREET, CHEER, SLUMP, CLAP }

private fun path(s: String) = PathParser().parsePathString(s).toPath()

/**
 * A jointed character. The drawing space is 520 wide and 760 high. Hands reach for points (inverse kinematics), the body leans and
 * squashes on springs, and hair, straps and cords hang from it and follow late (secondary motion), pushed by the wind.
 */
private class Puppet(val id: String) {
    private val hands = Array(4) { Spring(if (it % 2 == 0) (if (it == 0) 212f else 372f) else 560f, 95f, 11f) }
    private val bends = arrayOf(Spring(1f, 160f, 24f), Spring(-1f, 160f, 24f))
    val lean = Spring(0f, 70f, 9f)
    val lift = Spring(0f, 150f, 10f)
    val head = Spring(0f, 80f, 10f)
    val eyeX = Spring(0f, 260f, 26f)
    val eyeY = Spring(0f, 260f, 26f)
    val hair = Array(4) { Chain(5, 27f, 5f) }
    val cords = Array(2) { Chain(4, 17f) }
    val tail = Chain(6, 17f)
    var arms = arrayOf(Reach(0f, 0f, 0f, 0f), Reach(0f, 0f, 0f, 0f))
    var blink = 0f
    var watch = 0f
    var t = 0f
    private var nextBlink = 2f
    private var actAt = 0f
    private var act = Act.IDLE

    /** A knock: the whole body recoils and everything hanging from it swings. */
    fun flinch(power: Float) { lean.kick(-120f * power); lift.kick(-420f * power); head.kick(160f * power) }

    fun step(now: Float, dt: Float, want: Act, wind: Float) {
        t = now
        if (want != act) { act = want; actAt = now }
        val since = now - actAt
        val doing = if (act == Act.GREET && since > 2.6f) Act.IDLE else act
        val gust = Wind.at(now, 0.6f) * wind
        // Every seven seconds Juno checks the watch.
        val checking = doing == Act.IDLE && now % 7f > 4.6f
        val to = when (doing) {
            Act.GREET -> floatArrayOf(48f + sin(now * 9.5f) * 34f, 232f, 372f, 560f)
            Act.CHEER -> floatArrayOf(34f, 196f - abs(sin(now * 6.2f)) * 46f, 492f, 196f - abs(sin(now * 6.2f + 0.5f)) * 46f)
            Act.CLAP -> { val c = 10f + 46f * abs(sin(now * 8.5f)); floatArrayOf(262f - c, 548f, 262f + c, 540f) }
            Act.SLUMP -> floatArrayOf(112f, 706f, 414f, 706f)
            Act.IDLE -> if (id == "rival_1") floatArrayOf(210f, 482f + sin(now * 1.6f) * 3, 366f, if (checking) 478f else 556f + sin(now * 1.6f) * 4) else still(now)
        }
        for (i in 0..3) hands[i].step(to[i], dt)
        for (i in 0..1) {
            val up = to[i * 2 + 1] < 420f
            bends[i].step(if (up == (i == 0)) -1f else 1f, dt)
            arms[i] = reach(if (i == 0) 134f else 392f, 440f, hands[i * 2].value, hands[i * 2 + 1].value, 150f, 140f, bends[i].value.coerceIn(-1f, 1f))
        }
        lean.step((if (doing == Act.SLUMP) 5f else 0f) + sin(now * 0.8f) * 1.1f + gust * 1.6f, dt)
        lift.step(if (doing == Act.CHEER) -abs(sin(now * 6.2f)) * 26f else if (doing == Act.SLUMP) 26f else sin(now * 1.6f) * 3f, dt)
        head.step(when (doing) { Act.SLUMP -> 13f; Act.GREET -> -7f + sin(now * 4.7f) * 3f; Act.CHEER -> sin(now * 6.2f) * 6f; else -> if (checking) 9f else sin(now * 0.6f) * 3f }, dt)
        eyeX.step(if (checking) 6f else sin((now / 2.7f).toInt() * 1.9f) * 5f, dt)
        eyeY.step(if (checking || doing == Act.SLUMP) 6f else 0f, dt)
        if (now > nextBlink) { blink = 1f; nextBlink = now + 2.2f + 2.4f * abs(sin(now * 12.9f)) }
        blink = (blink - dt * 7f).coerceAtLeast(0f)
        watch = now
        val blow = gust * 760f
        val hx = head.value * -1.6f + lean.value * -5f
        val hy = lift.value
        val fall = 1500f
        hair[0].step(150f + hx, 232f + hy, blow, fall, dt, -0.10f); hair[1].step(172f + hx, 250f + hy, blow, fall, dt, -0.05f)
        hair[2].step(366f + hx, 250f + hy, blow, fall, dt, 0.05f); hair[3].step(388f + hx, 232f + hy, blow, fall, dt, 0.10f)
        cords[0].step(226f + lean.value * -3f, 428f + hy, blow * 0.7f, fall, dt); cords[1].step(298f + lean.value * -3f, 428f + hy, blow * 0.7f, fall, dt)
        tail.step(176f + lean.value * -2f, 516f + hy, blow * 0.9f, fall, dt)
    }

    /** How the other rivals stand while they wait. */
    private fun still(now: Float): FloatArray {
        val b = sin(now * 1.4f) * 5
        return when (id) {
            "rival_4" -> floatArrayOf(60f + b, 250f + b, 420f, 640f)
            "rival_6" -> floatArrayOf(222f + sin(now * 5) * 8, 560f, 302f - sin(now * 5) * 8, 560f)
            "rival_7" -> floatArrayOf(236f, 640f, 292f, 400f + b * 0.4f)
            "rival_2" -> floatArrayOf(110f, 650f + b, 470f, 330f + b)
            else -> floatArrayOf(120f, 640f + b, 406f, 640f - b)
        }
    }
}

/** Head and shoulders of the hero or a rival, standing on the lower edge. Painted if there is a picture, drawn if not. */
@Composable
fun Face(who: String, m: Mood, modifier: Modifier = Modifier) {
    val c = androidx.compose.ui.platform.LocalContext.current
    val spec = com.trackrivals.game.Hub.spec
    val at = if (who == "hero") spec.story.hero.face else spec.rivals[who]?.face
    val img = remember(who) { picture(c, "people/$who.webp") }
    if (img == null || at == null) { Avatar(who, m, modifier, bust = true); return }
    val name = if (who == "hero") spec.story.hero.name else spec.rivals[who]?.name ?: ""
    Canvas(modifier.clipToBounds().semantics { contentDescription = name }) {
        // The face fills the square; the shoulders run on to the edges, so nothing ends in a straight cut.
        val s = minOf(size.width, size.height); val k = s / at.size
        drawImage(img, dstOffset = androidx.compose.ui.unit.IntOffset(((size.width - s) / 2 - at.left * k).toInt(), (size.height - s - at.top * k).toInt()),
            dstSize = androidx.compose.ui.unit.IntSize((img.width * k).toInt(), (img.height * k).toInt()), filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium)
    }
}

/**
 * An animated rival.
 * @param bust only head and shoulders, for small places
 * @param jolt changes when the character takes a hit
 */
@Composable
fun Avatar(rival: String, m: Mood, modifier: Modifier = Modifier, act: Act = Act.IDLE, bust: Boolean = false, jolt: Int = 0) {
    // A painted picture takes the place of the drawn figure as soon as there is one.
    val c = androidx.compose.ui.platform.LocalContext.current
    val painted = remember(rival) { picture(c, "people/$rival.webp") }
    if (painted != null && bust) { Face(rival, m, modifier); return }
    if (painted != null) {
        androidx.compose.foundation.Image(painted, com.trackrivals.game.Hub.spec.rivals[rival]?.name, modifier.clipToBounds(), alignment = androidx.compose.ui.Alignment.BottomCenter,
            contentScale = androidx.compose.ui.layout.ContentScale.Fit, filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium)
        return
    }
    val p = remember(rival) { Puppet(rival) }
    val want by rememberUpdatedState(act)
    val hit by rememberUpdatedState(jolt)
    val seen = remember(rival) { intArrayOf(jolt) }
    val time = rememberFrames { t, dt -> if (hit != seen[0]) { seen[0] = hit; p.flinch(1f) }; p.step(t, dt, want, m.wind) }
    val name = remember(rival) { com.trackrivals.game.Hub.spec.rivals[rival]?.name ?: "" }
    Canvas(modifier.then(if (bust) Modifier.clipToBounds() else Modifier).semantics { contentDescription = name }) {
        time.floatValue
        val s = if (bust) size.height / 400f else minOf(size.height / 740f, size.width / 560f)
        withTransform({
            translate(size.width / 2 - 262f * s, if (bust) -44f * s else size.height - 760f * s)
            scale(s, s, Offset.Zero)
        }) { shade(p, m) }
    }
}

// ---- shared drawing ----

/** Unit vector from the figure towards the light. */
private fun sunward(m: Mood) = Offset(m.sunX - 0.5f, m.sunY - 0.75f).let { it / hypot(it.x, it.y).coerceAtLeast(0.01f) }

/** Light catching the edge that faces the sun. */
private fun DrawScope.rim(shape: Path, m: Mood, width: Float = 13f, strength: Float = 0.75f) {
    val l = sunward(m)
    clipPath(shape) { translate(-l.x * width * 0.55f, -l.y * width * 0.55f) { drawPath(shape, m.light.copy(alpha = strength), style = Stroke(width, join = StrokeJoin.Round)) } }
}

private fun DrawScope.limb(a: Offset, b: Offset, width: Float, colour: Color, m: Mood, light: Float) {
    drawLine(colour, a, b, width, StrokeCap.Round)
    val along = (b - a).let { it / hypot(it.x, it.y).coerceAtLeast(0.01f) }
    val side = Offset(-along.y, along.x)
    val l = sunward(m)
    val facing = side.x * l.x + side.y * l.y
    val o = side * (width * 0.36f * if (facing > 0) 1f else -1f)
    drawLine(m.light.copy(alpha = light * abs(facing)), a + o, b + o, width * 0.18f, StrokeCap.Round)
}

private fun DrawScope.strand(c: Chain, from: Float, to: Float, colour: Color) {
    for (i in 1 until c.size) { val f = i / (c.size - 1f); drawLine(colour, Offset(c.x[i - 1], c.y[i - 1]), Offset(c.x[i], c.y[i]), from + (to - from) * f, StrokeCap.Round) }
}

private inline fun DrawScope.torso(p: Puppet, f: DrawScope.() -> Unit) {
    // Squash and stretch: going up makes the body longer and thinner, landing makes it shorter and wider.
    val s = 1f - p.lift.speed * 0.00022f + sin(p.t * 1.6f) * 0.006f
    val sy = s.coerceIn(0.88f, 1.14f)
    withTransform({ rotate(p.lean.value * 0.5f, Offset(262f, 780f)); scale(1f / sy, sy, Offset(262f, 780f)); translate(0f, p.lift.value) }, { f() })
}

private inline fun DrawScope.headOf(p: Puppet, f: DrawScope.() -> Unit) = withTransform({ rotate(p.head.value, Offset(262f, 390f)) }, { f() })

// ---- the rivals, until their pictures are made: figures against their own light ----

private object Shade {
    val coat = path("M112 440C84 520 82 660 84 800L84 1060L442 1060L442 800C444 660 440 520 412 440C396 408 372 398 346 390L306 376L306 330L218 330L218 376L178 390C152 398 128 408 112 440Z")
    val head = path("M170 214C168 150 208 112 264 112C322 112 360 150 358 214C358 280 348 326 318 352C300 368 282 374 264 374C246 374 228 368 210 352C180 326 170 280 170 214Z")
    val hats = mapOf(
        "rival_1" to path("M128 214C124 116 186 62 266 62c84 0 140 56 138 146-2 14-10 20-24 18-74-14-158-14-228 2-14 2-22-2-24-14z"),
        "rival_2" to path("M160 214C140 170 160 140 178 136C170 116 196 96 214 106C224 82 256 84 264 98C280 78 312 86 316 106C340 100 360 122 350 140C372 150 382 184 366 214C350 180 330 168 264 168C198 168 176 180 160 214Z"),
        "rival_3" to path("M148 226C140 124 196 84 264 84C334 84 388 124 380 226L356 236C300 214 228 214 172 236Z"),
        "rival_4" to path("M160 220C150 140 196 92 270 94C340 92 392 128 376 196C356 160 316 146 276 150C226 152 186 176 172 230Z"),
        "rival_6" to path("M158 240C146 150 196 104 264 104C334 104 382 150 370 240C350 190 320 172 264 172C208 172 178 190 158 240ZM222 92C216 60 240 42 264 42C290 42 312 60 306 92C296 108 232 108 222 92Z"),
        "rival_7" to path("M166 200L172 112C220 94 310 94 356 112L362 200C340 168 300 162 264 162C228 162 188 168 166 200ZM120 470L176 330L222 420ZM408 470L352 330L306 420Z"),
        "rival_8" to path("M140 300C124 160 190 88 268 88C350 88 404 160 388 300C392 350 360 392 330 404C356 340 360 260 344 210C320 160 208 160 184 210C168 260 172 340 198 404C168 392 136 350 140 300Z"),
        "rival_9" to path("M150 320C136 170 190 96 264 96C340 96 392 170 378 320C372 344 350 346 340 326C352 250 340 196 300 168C250 176 200 190 188 230C184 270 186 300 190 326C178 346 156 344 150 320Z"),
    )
}

private fun DrawScope.shade(p: Puppet, m: Mood) {
    val c = lerp(m.dark, m.haze, 0.13f)
    val glow = m.light
    if (p.id == "rival_5") {                                                          // the twins share one suit
        withTransform({ scale(0.86f, 0.86f, Offset(262f, 760f)); translate(-112f, 20f) }) { figure(p, m, c, 1f) }
        withTransform({ scale(0.86f, 0.86f, Offset(262f, 760f)); translate(112f, -8f) }) { figure(p, m, c, -1f) }
        return
    }
    figure(p, m, c, 1f)
    val hand = p.arms.map { Offset(it.handX, it.handY + p.lift.value) }
    when (p.id) {
        "rival_1" -> { drawLine(glow.copy(alpha = 0.5f), Offset(374f, 404f + p.lift.value), Offset(112f, 584f + p.lift.value), 9f, StrokeCap.Round); val o = hand[1] + Offset(-6f, -34f); drawLine(c, o + Offset(0f, -30f), o + Offset(0f, -46f), 13f, StrokeCap.Round); drawCircle(c, 36f, o); drawCircle(glow, 27f, o); rotate(p.watch * 60f, o) { drawLine(c, o, o + Offset(0f, -21f), 5f, StrokeCap.Round) } }
        "rival_2" -> { headOf(p) { for (x in listOf(222f, 306f)) { drawCircle(c, 36f, Offset(x, 190f)); drawCircle(glow.copy(alpha = 0.85f), 25f, Offset(x, 190f)); drawCircle(c, 25f, Offset(x + 9f, 197f), alpha = 0.55f) } }; drawPath(path("M262 404L222 382L222 428ZM262 404L302 382L302 428Z"), c); drawLine(c, hand[1], hand[1] + Offset(26f, -96f), 9f, StrokeCap.Round) }
        "rival_3" -> { strand(p.hair[0], 34f, 16f, c); strand(p.hair[3], 34f, 16f, c); drawCircle(glow, 9f, Offset(p.cords[0].x.last(), p.cords[0].y.last())); strand(p.cords[0], 4f, 4f, glow.copy(alpha = 0.5f)) }
        "rival_4" -> rotate(sin(p.t * 1.7f) * 24f, hand[0]) { drawRoundRect(glow, hand[0] + Offset(-22f, -86f), Size(44f, 64f), CornerRadius(6f)); drawCircle(m.mid, 9f, hand[0] + Offset(0f, -54f)) }
        "rival_6" -> { headOf(p) { for (x in listOf(222f, 306f)) drawCircle(glow.copy(alpha = 0.9f), 29f, Offset(x, 262f), style = Stroke(7f)); drawLine(glow.copy(alpha = 0.9f), Offset(251f, 260f), Offset(277f, 260f), 6f) }; drawLine(glow, hand[0] + Offset(-30f, 34f), hand[0] + Offset(66f, -58f), 7f, StrokeCap.Round); drawLine(glow, hand[1] + Offset(30f, 34f), hand[1] + Offset(-66f, -58f), 7f, StrokeCap.Round) }
        "rival_7" -> for (r in 0..4) for (k in 0..2) if ((r + k) % 2 == 0) drawRect(m.haze.copy(alpha = 0.25f), Offset(300f + k * 40f, 520f + r * 40f), Size(40f, 40f))
        "rival_8" -> { drawLine(c, Offset(404f, 440f), Offset(430f + Wind.at(p.t) * 20f * m.wind, 240f), 7f, StrokeCap.Round); if (p.t % 1.4f < 0.7f) drawCircle(Ink.red, 9f, Offset(430f + Wind.at(p.t) * 20f * m.wind, 236f)); strand(p.hair[1], 22f, 6f, c); strand(p.hair[2], 22f, 6f, c) }
        "rival_9" -> headOf(p) { val s = (Wind.at(p.t, 0.5f) - 0.5f) * 40f; val f = Path().apply { moveTo(352f, 176f); quadraticTo(420f + s * 0.5f, 120f, 414f + s, 22f); quadraticTo(372f + s * 0.4f, 96f, 344f, 168f); close() }; drawPath(f, c); rim(f, m, 7f, 0.9f) }
    }
}

private fun DrawScope.figure(p: Puppet, m: Mood, c: Color, side: Float) {
    for (i in 0..1) { val a = p.arms[i]; if (a.handY < 420f) arm(p, i, c, m) }
    torso(p) { drawPath(Shade.coat, c); rim(Shade.coat, m, 11f, 0.8f) }
    translate(0f, p.lift.value) { withTransform({ rotate(p.head.value * side + side * 3f - 3f, Offset(262f, 390f)) }) { drawPath(Shade.head, c); rim(Shade.head, m, 10f, 0.55f); Shade.hats[p.id]?.let { drawPath(it, c); rim(it, m, 10f, 0.85f) } } }
    for (i in 0..1) if (p.arms[i].handY >= 420f || p.id == "rival_7") arm(p, i, c, m)
}

private fun DrawScope.arm(p: Puppet, i: Int, c: Color, m: Mood) {
    val a = p.arms[i]
    val y = p.lift.value
    val elbow = Offset(a.elbowX, a.elbowY + y)
    val hand = Offset(a.handX, a.handY + y)
    limb(Offset(if (i == 0) 134f else 392f, 446f + y), elbow, 70f, c, m, 0.5f); limb(elbow, hand, 54f, c, m, 0.6f); drawCircle(c, 26f, hand)
}

/** A pool of light behind a figure, so it stands out from any background. */
@Composable
fun Halo(m: Mood, modifier: Modifier = Modifier) { val b = remember(m) { glow(m.light, 1f, 0.4f) }; Canvas(modifier) { glowAt(b, Offset(size.width / 2, size.height * 0.45f), size.height * 0.60f, 0.22f, BlendMode.Plus) } }
