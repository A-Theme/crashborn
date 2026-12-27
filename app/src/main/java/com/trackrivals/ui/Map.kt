package com.trackrivals.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.trackrivals.game.Kind
import com.trackrivals.game.Pose
import com.trackrivals.game.Track
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private const val ROAD_M = 0.21f
private const val STEPS = 8

/** Puts metres on the table onto the screen, a quarter turned if the track fills the space better that way. */
internal class Fit(t: Track, w: Float, h: Float, mayTurn: Boolean = true) {
    private val pts = (0 until t.size).flatMap { i -> (0..STEPS).map { t.pose(i, it / STEPS.toDouble(), 0f) } }
    private val edge = ROAD_M * 0.75
    private val wide = pts.maxOf { it.x } - pts.minOf { it.x } + 2 * edge
    private val high = pts.maxOf { it.y } - pts.minOf { it.y } + 2 * edge
    private val turned = mayTurn && min(w / high, h / wide) > min(w / wide, h / high) * 1.05
    val scale = (if (turned) min(w / high, h / wide) else min(w / wide, h / high)).toFloat()
    private val left = (if (turned) pts.minOf { it.y } else pts.minOf { it.x }) - edge
    private val top = (if (turned) -pts.minOf { it.x } else pts.maxOf { it.y }) + edge
    private val dx = (w - (if (turned) high else wide) * scale) / 2
    private val dy = (h - (if (turned) wide else high) * scale) / 2
    fun at(x: Float, y: Float) = at(Pose(x.toDouble(), y.toDouble(), 0.0))
    fun at(p: Pose): Offset { val u = if (turned) p.y else p.x; val v = if (turned) -p.x else p.y; return Offset((dx + (u - left) * scale).toFloat(), (dy + (top - v) * scale).toFloat()) }
    /** How far to rotate a picture that points up, so it points along [heading]. */
    fun degrees(heading: Double) = (90 - heading * 180 / PI + if (turned) 90 else 0).toFloat()
    fun piece(t: Track, i: Int, right: Float = 0f) = Path().apply { for (s in 0..STEPS) at(t.pose(i, s / STEPS.toDouble(), right)).let { if (s == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } }
}

/** The scanned track from above. */
@Composable
fun TrackMap(track: Track, modifier: Modifier = Modifier, mayTurn: Boolean = true, plan: Plan? = null) {
    Canvas(modifier.semantics { contentDescription = "Map of the track" }) {
        val f = Fit(track, size.width, size.height, mayTurn)
        road(track, f, plan)
    }
}

/** What a drawing for building shows besides the road. Numbers are pieces of the track. @param parts show joints, risers and rails too */
class Plan(val raised: Set<Int>, val rails: Set<Int>, val parts: Boolean)

private fun DrawScope.road(t: Track, f: Fit, plan: Plan?) {
    val up = plan?.raised.orEmpty()
    layer(t, f, (0 until t.size) - up, 0.09f, plan)
    if (up.isNotEmpty()) layer(t, f, up.sorted(), 0.3f, plan)
}

/** @param high how far the shadow falls, so a bridge stands above the road below it */
private fun DrawScope.layer(t: Track, f: Fit, pieces: List<Int>, high: Float, plan: Plan?) {
    val wide = ROAD_M * f.scale
    val all = pieces.map { f.piece(t, it) }
    // The road stands a little above the ground.
    translate(wide * high * 0.55f, wide * high) { all.forEach { drawPath(it, Color.Black.copy(alpha = 0.45f), style = Stroke(wide * 1.1f, cap = StrokeCap.Butt, join = StrokeJoin.Round)) } }
    all.forEach { drawPath(it, Ink.seam, style = Stroke(wide * 1.08f, cap = StrokeCap.Butt, join = StrokeJoin.Round)) }
    all.forEach { drawPath(it, Ink.road, style = Stroke(wide, cap = StrokeCap.Butt, join = StrokeJoin.Round)) }
    pieces.forEachIndexed { k, i ->
        for (lane in listOf(-45f, 0f, 45f)) drawPath(f.piece(t, i, lane), Ink.seam.copy(alpha = 0.55f), style = Stroke(1.2f))
        when (t.pieces[i].kind) {
            Kind.STRIP -> strip(t, f, i)
            Kind.UNKNOWN -> drawPath(all[k], Ink.yellow.copy(alpha = 0.6f), style = Stroke(wide * 0.2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(wide * 0.2f, wide * 0.2f))))
            else -> Unit
        }
    }
    if (t.line in pieces) startLine(t, f)
    if (plan?.parts != true) return
    fun across(i: Int, at: Double, halfMm: Float, color: Color, thick: Float) = drawLine(color, f.at(t.pose(i, at, -halfMm)), f.at(t.pose(i, at, halfMm)), thick)
    // The start piece answers with two codes but is one piece, so there is no joint inside it.
    pieces.forEach { i -> if (t.pieces[i].kind != Kind.FINISH) across(i, 0.0, 105f, Ink.dim, wide * 0.035f) }
    pieces.filter { it in plan.rails }.forEach { i ->
        val sides = when { t.pieces[i].turn > 0 -> listOf(112f); t.pieces[i].turn < 0 -> listOf(-112f); else -> listOf(-112f, 112f) }
        for (mm in sides) { drawPath(f.piece(t, i, mm), Ink.asphalt, style = Stroke(wide * 0.17f)); drawPath(f.piece(t, i, mm), Ink.bone, style = Stroke(wide * 0.1f)) }
    }
    pieces.filter { it in plan.raised }.forEach { i -> for (at in listOf(0.0, 1.0)) { across(i, at, 150f, Ink.asphalt, wide * 0.27f); across(i, at, 143f, Ink.yellow, wide * 0.17f) } }
}

private fun DrawScope.startLine(t: Track, f: Fit) {
    val wide = ROAD_M * f.scale
    val n = 8
    for (row in 0..1) for (k in 0 until n) {
        val p = t.pose(t.line, 0.0, 0f)
        val h = p.heading
        val a = (k - n / 2f + 0.5f) * ROAD_M / n
        val back = row * ROAD_M / n
        val c = f.at(Pose(p.x + a * sin(h) - back * cos(h), p.y - a * cos(h) - back * sin(h), h))
        val s = wide / n
        rotate(f.degrees(h), c) { drawRect(if ((k + row) % 2 == 0) Ink.bone else Ink.asphalt, Offset(c.x - s / 2, c.y - s / 2), androidx.compose.ui.geometry.Size(s, s)) }
    }
    for (k in 0..1) arrow(t, f, t.line, 0.5 + k * 0.3, 0.22, 50f, Ink.bone)      // which way to face the cars
}

/** Arrows along the driving direction, like the real strip. */
private fun DrawScope.strip(t: Track, f: Fit, i: Int) {
    drawPath(f.piece(t, i), Ink.main.copy(alpha = 0.28f), style = Stroke(ROAD_M * f.scale))
    for (k in 1..5) arrow(t, f, i, k / 6.0 + 0.05, 0.11, 70f, Ink.main.copy(alpha = 0.6f))
}

/** One arrowhead across the road, pointing in the driving direction. @param deep from its tip back to its ends, as a share of the piece */
private fun DrawScope.arrow(t: Track, f: Fit, i: Int, at: Double, deep: Double, halfMm: Float, color: Color) {
    val tip = f.at(t.pose(i, at, 0f))
    val l = f.at(t.pose(i, at - deep, -halfMm))
    val r = f.at(t.pose(i, at - deep, halfMm))
    drawPath(Path().apply { moveTo(l.x, l.y); lineTo(tip.x, tip.y); lineTo(r.x, r.y) }, color, style = Stroke(0.018f * f.scale, join = StrokeJoin.Miter))
}
