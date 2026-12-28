package com.trackrivals.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Things in the story that are not people. Drawn like the hero: flat paint, wear, and a heavy ink outline. The space is 100 by 100. */
@Composable
fun Prop(name: String, modifier: Modifier = Modifier) = Canvas(modifier) {
    val s = minOf(size.width, size.height) / 100f
    withTransform({ translate((size.width - 100 * s) / 2, size.height - 100 * s); scale(s, s, Offset.Zero) }) {
        when (name) {
            "door" -> door(false)
            "knock" -> door(true)
            "seats" -> seats(true)
            "empty" -> seats(false)
            "wall" -> wall()
            "file" -> file()
            "report" -> report()
            "book" -> book(false)
            "chapter" -> book(true)
            "radio" -> radio()
            "list" -> list()
            "whistle" -> whistle()
            "rain" -> rain()
            "bench" -> bench()
            "case" -> suitcase()
            "loaf" -> loaf()
            "sheet" -> sheeted()
            "tin" -> tin()
            "tracks" -> place(true)
            "gap" -> place(false)
        }
    }
}

private val STEEL = Color(0xFF59636E)
private val DEEP = Color(0xFF2B313A)
private val LAMP = Color(0xFFFFE3A8)
private val RUST = Color(0xFFB4501A)
private val PAPER = Color(0xFFF4EAD5)
private val CONCRETE = Color(0xFF9A958C)

private val letters = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD_ITALIC); textAlign = Paint.Align.CENTER; strokeJoin = Paint.Join.ROUND }

/** Hand lettering: ink around it, colour inside. [o] is the middle of the word. */
fun DrawScope.lettering(text: String, o: Offset, high: Float, colour: Color, angle: Float = 0f, ink: Float = 0.22f, alpha: Float = 1f) = rotate(angle, o) {
    drawIntoCanvas {
        letters.textSize = high
        val y = o.y + high * 0.35f
        if (ink > 0) { letters.style = Paint.Style.STROKE; letters.strokeWidth = high * ink; letters.color = Ink.well.copy(alpha = alpha).toArgb(); it.nativeCanvas.drawText(text, o.x, y, letters) }
        letters.style = Paint.Style.FILL; letters.color = colour.copy(alpha = alpha).toArgb(); it.nativeCanvas.drawText(text, o.x, y, letters)
    }
}

private fun DrawScope.ink(p: Path, c: Color, w: Float = 2.2f) { drawPath(p, c); drawPath(p, Ink.well, style = Stroke(w, join = StrokeJoin.Round)) }
private fun DrawScope.box(x: Float, y: Float, w: Float, h: Float, c: Color, r: Float = 1.5f, line: Float = 2.2f) = ink(Path().apply { addRoundRect(RoundRect(Rect(x, y, x + w, y + h), CornerRadius(r))) }, c, line)
private fun DrawScope.ball(x: Float, y: Float, r: Float, c: Color, line: Float = 2.2f) = ink(Path().apply { addOval(Rect(x - r, y - r, x + r, y + r)) }, c, line)
private fun DrawScope.line(x: Float, y: Float, x2: Float, y2: Float, c: Color = Ink.well, w: Float = 1.2f) = drawLine(c, Offset(x, y), Offset(x2, y2), w, StrokeCap.Round)
private fun poly(vararg p: Float) = Path().apply { moveTo(p[0], p[1]); for (i in 2 until p.size step 2) lineTo(p[i], p[i + 1]); close() }

private fun DrawScope.tape(shape: Path, x: Float, y: Float, w: Float, h: Float, lean: Float) = clipPath(shape) {
    rotate(lean, Offset(x + w / 2, y + h / 2)) {
        drawRect(Ink.yellow, Offset(x, y), Size(w, h))
        var k = x - h
        while (k < x + w) { drawPath(poly(k, y + h, k + h, y, k + h * 1.7f, y, k + h * 0.7f, y + h), Ink.well); k += h * 1.4f }
        line(x, y, x + w, y, w = 1.4f); line(x, y + h, x + w, y + h, w = 1.4f)
    }
}

private fun DrawScope.door(knock: Boolean) {
    drawPath(poly(16f, 100f, 84f, 100f, 76f, 94f, 24f, 94f), LAMP.copy(alpha = 0.55f))                 // the light she leaves on
    box(20f, 4f, 60f, 98f, DEEP, 1f, 3f)
    val leaf = Path().apply { addRect(Rect(26f, 10f, 74f, 97f)) }
    ink(leaf, STEEL)
    for (y in listOf(16f, 58f)) { box(32f, y, 36f, 30f, Color(0xFF4A535D), 1f, 1.4f); line(33f, y + 1.4f, 67f, y + 1.4f, Color.White.copy(alpha = 0.25f)) }
    tape(leaf, 14f, 46f, 72f, 8f, -9f)
    ball(68f, 56f, 3.6f, Ink.yellow, 1.6f); line(68f, 55f, 68f, 58.5f, w = 1.4f)
    line(27f, 97.6f, 73f, 97.6f, LAMP, 1.8f)
    for (i in 0..5) line(36f + i * 5.2f, 88f - (i * 37 % 9), 39f + i * 5.2f, 85f - (i * 37 % 9), Ink.well.copy(alpha = 0.5f), 0.8f)
    if (knock) for (g in 0..2) {
        val x = 38f + g * 12
        for (k in 0..3) line(x + k * 1.9f, 23f, x + k * 1.9f, 34f, Ink.red, 1.3f)
        line(x - 1.6f, 32f, x + 7.4f, 25f, Ink.red, 1.3f)
        for (side in listOf(-1, 1)) { val e = if (side < 0) 16f else 84f; drawArc(LAMP, if (side < 0) 140f else -40f, 80f, false, Offset(e - 4 - g * 3f, 24f - g * 3f), Size(8f + g * 6f, 10f + g * 6f), style = Stroke(1.6f, cap = StrokeCap.Round)) }
    }
}

private fun DrawScope.seats(taken: Boolean) {
    val paints = listOf(Color(0xFF3F7FBF), Color(0xFF4FA36C), Ink.yellow, Color(0xFFD85C94), Color(0xFF8A6BC1))
    line(0f, 99f, 100f, 99f, STEEL, 1.6f)
    for (i in 4 downTo 0) {
        val s = 1f - i * 0.13f
        withTransform({ translate(4f + i * 20f - i * i * 0.9f, 99f - 62f * s); scale(s, s, Offset.Zero) }) {
            val shade = 1f - i * 0.13f
            fun c(x: Color) = Color(x.red * shade, x.green * shade, x.blue * shade)
            box(1f, 12f, 25f, 42f, c(Color(0xFF6E3A2A)), 5f)
            box(3f, 48f, 30f, 11f, c(Color(0xFF8A4A34)), 4f)
            if (taken) {
                ink(poly(6f, 22f, 23f, 22f, 25f, 50f, 5f, 50f), c(Ink.bone))
                ball(14.5f, 12f, 8f, c(Ink.bone))
                clipPath(Path().apply { addOval(Rect(7.2f, 4.7f, 21.8f, 19.3f)) }) { drawRect(c(paints[i]), Offset(12f, 3f), Size(5f, 18f)) }
                for (e in listOf(11.5f, 18f)) line(e - 1.6f, 12.5f, e + 1.6f, 12.5f, w = 1.4f)                     // eyes shut
                ink(poly(8f, 46f, 30f, 45f, 32f, 60f, 26f, 60f, 25f, 51f, 8f, 53f), c(Ink.bone), 1.8f)
            }
            // The belts are open: they hang beside the seat.
            line(2f, 20f, -1.5f, 44f, c(Color(0xFF17151A)), 3f); box(-4f, 43f, 5f, 5f, c(STEEL), 1f, 1.2f)
        }
    }
}

private fun DrawScope.wall() {
    val w = poly(8f, 100f, 8f, 16f, 20f, 8f, 94f, 8f, 94f, 100f)
    ink(w, CONCRETE, 3f)
    drawPath(poly(8f, 100f, 8f, 16f, 20f, 8f, 20f, 100f), Ink.well.copy(alpha = 0.35f)); line(20f, 8f, 20f, 100f, w = 1.8f)
    tape(w, 18f, 80f, 78f, 9f, 0f)
    ball(57f, 44f, 17f, Ink.yellow, 2.4f)
    for (q in listOf(0f, 180f)) drawArc(Ink.well, q, 90f, true, Offset(41f, 28f), Size(32f, 32f))
    for (c in listOf(floatArrayOf(57f, 44f, 72f, 30f, 78f, 31f, 86f, 20f), floatArrayOf(57f, 44f, 48f, 58f, 50f, 64f, 41f, 74f), floatArrayOf(57f, 44f, 66f, 58f, 78f, 62f), floatArrayOf(57f, 44f, 42f, 36f, 36f, 38f, 27f, 28f)))
        for (i in 0 until c.size - 2 step 2) line(c[i], c[i + 1], c[i + 2], c[i + 3], w = 2f - i * 0.25f)
    lettering("16", Offset(33f, 63f), 13f, Ink.red, -6f)
}

private fun DrawScope.sheet(angle: Float, f: DrawScope.() -> Unit) = rotate(angle, Offset(50f, 54f)) { drawRect(Ink.well.copy(alpha = 0.5f), Offset(23f, 13f), Size(62f, 86f)); box(18f, 8f, 62f, 86f, PAPER, 1f, 2.4f); f() }

private fun DrawScope.file() = sheet(-6f) {
    box(40f, 4f, 18f, 7f, STEEL, 2f, 1.6f)
    lettering("TEST 16", Offset(49f, 21f), 9f, Ink.well, 0f, 0f)
    for (i in 0..5) line(26f, 32f + i * 9f, 72f - (i * 29 % 17), 32f + i * 9f, Color(0xFFB9AE97), 1.6f)
    rotate(-13f, Offset(49f, 58f)) { drawRoundRect(Ink.red, Offset(21f, 49f), Size(56f, 18f), CornerRadius(2f), style = Stroke(2.4f)); lettering("CANCELLED", Offset(49f, 58f), 12.5f, Ink.red, 0f, 0f) }
}

private fun DrawScope.report() = sheet(4f) {
    box(40f, 4f, 18f, 7f, STEEL, 2f, 1.6f)
    lettering("REPORT", Offset(49f, 24f), 11f, Ink.well, 0f, 0f)
    line(26f, 32f, 72f, 32f, DEEP, 1.6f)
    lettering("WALL GONE.", Offset(49f, 52f), 9.5f, Ink.red, -3f, 0f)
    lettering("TRUCK FINE.", Offset(49f, 65f), 9.5f, Ink.red, -3f, 0f)
}

private fun DrawScope.list() = sheet(5f) {
    lettering("GRUDGES", Offset(49f, 19f), 10f, Ink.red, -2f, 0f)
    for (i in 0..8) { val y = 29f + i * 7; val x = 50f + (i * 31 % 18); line(27f, y, x, y, DEEP, 3f); line(24f, y + 1.5f, x + 4, y - 1.5f, Ink.red, 1.3f) }
}

private fun DrawScope.book(changed: Boolean) {
    ink(poly(2f, 34f, 98f, 34f, 98f, 96f, 2f, 96f), RUST, 2.6f)
    for (side in listOf(-1f, 1f)) ink(Path().apply { moveTo(50f, 34f); cubicTo(50f + side * 12, 26f, 50f + side * 34, 28f, 50f + side * 45, 32f); lineTo(50f + side * 45, 92f); cubicTo(50f + side * 34, 88f, 50f + side * 12, 86f, 50f, 93f); close() }, PAPER)
    // Left: a car, a wall, and somebody sitting very still.
    box(38f, 44f, 6f, 24f, CONCRETE, 0f, 1.4f)
    ink(poly(10f, 66f, 11f, 58f, 17f, 57f, 21f, 50f, 30f, 50f, 34f, 58f, 37f, 60f, 37f, 66f), Color(0xFF7FA7B8), 1.5f)
    ball(25.5f, 53f, 2.8f, Ink.bone, 1.2f); for (x in listOf(16f, 31f)) ball(x, 66.5f, 3f, DEEP, 1.2f)
    line(20f, 75f, 34f, 75f, Color(0xFFB9AE97), 1.4f); lettering("FIG. 9", Offset(24f, 80f), 5f, Ink.well, 0f, 0f)
    if (changed) { lettering("THE LOAD", Offset(72f, 44f), 8f, Color(0xFF8D8472), 0f, 0f); line(56f, 45f, 88f, 42f, Ink.red, 1.8f); lettering("THE DRIVER", Offset(72f, 54f), 8.6f, Ink.red, -4f, 0f) }
    else lettering("THE LOAD", Offset(72f, 46f), 8f, Ink.well, 0f, 0f)
    for (i in 0..3) line(57f, 63f + i * 6f, 88f - (i * 23 % 13), 63f + i * 6f, Color(0xFFB9AE97), 1.4f)
}

private fun DrawScope.radio() {
    line(72f, 44f, 86f, 8f, w = 4f); line(72f, 44f, 86f, 8f, STEEL, 1.8f); ball(86f, 8f, 2.6f, Ink.red, 1.4f)
    for (r in 1..3) { drawArc(LAMP, 110f, 90f, false, Offset(86f - r * 7f, 8f - r * 7f), Size(r * 14f, r * 14f), style = Stroke(1.8f, cap = StrokeCap.Round)); drawArc(LAMP, -70f, 90f, false, Offset(86f - r * 7f, 8f - r * 7f), Size(r * 14f, r * 14f), style = Stroke(1.8f, cap = StrokeCap.Round)) }
    box(14f, 42f, 70f, 54f, Color(0xFF4C6B5C), 6f, 3f)
    box(20f, 48f, 34f, 42f, DEEP, 3f, 1.6f); for (i in 0..6) line(24f, 53f + i * 5.4f, 50f, 53f + i * 5.4f, STEEL, 1.8f)
    box(59f, 48f, 20f, 12f, LAMP, 1f, 1.6f); line(66f, 49.5f, 66f, 58.5f, Ink.red, 1.4f)
    ball(69f, 76f, 9f, Ink.bone); line(69f, 76f, 75f, 70f, w = 2f)
    lettering("WREN", Offset(69f, 64.8f), 5f, Ink.bone, 0f, 0f)
}

private fun DrawScope.whistle() {
    drawPath(Path().apply { moveTo(10f, 0f); cubicTo(12f, 34f, 34f, 20f, 38f, 46f); moveTo(76f, 0f); cubicTo(70f, 28f, 46f, 22f, 38f, 46f) }, Ink.well, style = Stroke(4.4f, cap = StrokeCap.Round))
    drawPath(Path().apply { moveTo(10f, 0f); cubicTo(12f, 34f, 34f, 20f, 38f, 46f); moveTo(76f, 0f); cubicTo(70f, 28f, 46f, 22f, 38f, 46f) }, Color(0xFFD85C94), style = Stroke(2f, cap = StrokeCap.Round))
    val metal = Color(0xFFBFC6CC)
    ink(poly(44f, 50f, 92f, 50f, 92f, 64f, 60f, 66f), metal, 2.8f)
    ball(42f, 70f, 21f, metal, 2.8f); ball(42f, 70f, 10f, DEEP, 1.8f); ball(44f, 73f, 5f, Ink.yellow, 1.4f)
    drawPath(poly(60f, 50.8f, 70f, 50.8f, 66f, 57f, 58f, 57f), Ink.well); line(50f, 53f, 57f, 53f, Color.White, 1.4f); line(74f, 53f, 89f, 53f, Color.White, 1.4f)
    drawArc(Color.White.copy(alpha = 0.8f), 190f, 60f, false, Offset(25f, 53f), Size(34f, 34f), style = Stroke(1.6f, cap = StrokeCap.Round))
}

private fun DrawScope.rain() {
    box(30f, 14f, 44f, 86f, Color(0xFF35465A), 0f, 3f)
    drawRect(LAMP, Offset(37f, 24f), Size(30f, 76f)); drawRect(Ink.well, Offset(37f, 24f), Size(30f, 76f), style = Stroke(1.8f))
    drawPath(poly(37f, 100f, 67f, 100f, 84f, 100f, 14f, 100f, 37f, 96f, 67f, 96f), LAMP.copy(alpha = 0.5f))
    // An old man with a stick, looking out for somebody.
    ink(poly(46f, 98f, 45f, 62f, 49f, 55f, 57f, 55f, 61f, 63f, 60f, 98f), DEEP); ball(52.5f, 49f, 6.4f, Color(0xFFC99A7C)); line(46.5f, 47f, 58.5f, 47f, DEEP, 3.4f); line(65f, 74f, 65f, 99f, RUST, 2f); line(60f, 66f, 65f, 75f, DEEP, 3.6f)
    for (i in 0..25) { val x = (i * 37 % 100).toFloat(); val y = (i * 53 % 92).toFloat(); line(x, y, x - 3f, y + 9f, Color(0xFFBFDCEB).copy(alpha = 0.75f), 1f) }
}

private fun DrawScope.bench() {
    // Two drivers from behind. One of them does not mind the silence, the other has no choice.
    ink(poly(16f, 74f, 18f, 48f, 26f, 40f, 38f, 40f, 45f, 48f, 47f, 74f), Ink.bone); ball(32f, 28f, 10f, Ink.bone); clipPath(Path().apply { addOval(Rect(22f, 18f, 42f, 38f)) }) { drawRect(Ink.red, Offset(30f, 17f), Size(6f, 22f)) }
    box(23f, 36f, 18f, 6f, Ink.red, 2f); ink(poly(37f, 41f, 45f, 58f, 39f, 60f, 33f, 42f), Ink.red, 1.8f)
    ink(poly(55f, 74f, 56f, 44f, 63f, 36f, 77f, 36f, 84f, 44f, 86f, 74f), Color(0xFF3A3C42)); box(66f, 28f, 8f, 9f, Color(0xFF6B4630), 1f); ball(70f, 22f, 9f, Color(0xFF6B4630))
    line(70f, 40f, 70f, 73f, Ink.well.copy(alpha = 0.6f), 1f)
    box(4f, 70f, 92f, 8f, RUST, 1f, 2.6f); line(6f, 72f, 94f, 72f, Color.White.copy(alpha = 0.3f)); for (x in listOf(14f, 80f)) box(x, 78f, 6f, 22f, DEEP, 0f)
}

private fun DrawScope.suitcase() {
    drawArc(Ink.well, 180f, 180f, false, Offset(38f, 28f), Size(24f, 26f), style = Stroke(6f)); drawArc(RUST, 180f, 180f, false, Offset(38f, 28f), Size(24f, 26f), style = Stroke(2.6f))
    // One sleeve did not want to go in.
    ink(poly(66f, 48f, 88f, 24f, 97f, 32f, 80f, 52f), Color(0xFFFF962C)); ink(poly(87f, 25f, 90f, 21f, 99f, 30f, 96f, 33f), Ink.bone, 1.6f)
    box(6f, 42f, 88f, 54f, Color(0xFF7A5238), 5f, 3f); line(7f, 60f, 93f, 60f, w = 1.8f)
    for (x in listOf(22f, 68f)) { box(x, 42f, 9f, 54f, Color(0xFF55382A), 0f, 1.6f); box(x - 1, 56f, 11f, 9f, Ink.yellow, 1f, 1.6f) }
    lettering("K + K", Offset(50f, 78f), 11f, Ink.bone, -4f)
}

private fun DrawScope.loaf() {
    ball(50f, 66f, 34f, LAMP.copy(alpha = 1f), 0.1f)
    for (k in 0..10) { val a = PI.toFloat() * (1 + k / 10f); line(50f + cos(a) * 39, 66f + sin(a) * 39, 50f + cos(a) * 47, 66f + sin(a) * 47, LAMP, 2.4f) }
    ink(Path().apply { moveTo(16f, 90f); cubicTo(10f, 60f, 32f, 54f, 50f, 54f); cubicTo(68f, 54f, 90f, 60f, 84f, 90f); close() }, Color(0xFFC9803F), 3f)
    for (i in 0..2) drawPath(Path().apply { moveTo(32f + i * 14, 62f); cubicTo(38f + i * 14, 66f, 38f + i * 14, 72f, 35f + i * 14, 78f) }, Color(0xFFF3D3A0), style = Stroke(3.4f, cap = StrokeCap.Round))
    box(4f, 89f, 92f, 7f, RUST, 1f, 2.4f)
}

/** A car under a sheet. Only its wheels and one gold corner look out. */
private fun DrawScope.sheeted() {
    val cloth = Color(0xFFD9D0BC); val fold = Color(0xFF9C937F); val gold = Color(0xFFE0A526)
    drawOval(Ink.well.copy(alpha = 0.45f), Offset(0f, 88f), Size(100f, 12f))
    for (x in listOf(24f, 77f)) { ball(x, 85f, 10f, Color(0xFF17151A)); ball(x, 85f, 5f, gold, 1.4f) }
    ink(poly(88f, 78f, 98f, 78f, 98f, 88f, 86f, 88f), gold, 2f)
    ink(Path().apply {
        moveTo(3f, 84f); cubicTo(2f, 66f, 4f, 52f, 7f, 45f); lineTo(15f, 43f); cubicTo(22f, 52f, 28f, 48f, 34f, 42f); cubicTo(42f, 34f, 56f, 34f, 64f, 43f)
        cubicTo(72f, 52f, 86f, 54f, 93f, 62f); cubicTo(96f, 68f, 95f, 74f, 97f, 80f); lineTo(90f, 77f); lineTo(84f, 84f); lineTo(74f, 76f); lineTo(62f, 86f); lineTo(50f, 80f); lineTo(38f, 86f); lineTo(27f, 76f); lineTo(16f, 85f); lineTo(10f, 80f); close()
    }, cloth, 3f)
    for (c in listOf(floatArrayOf(14f, 45f, 11f, 77f), floatArrayOf(34f, 44f, 29f, 74f), floatArrayOf(48f, 38f, 50f, 77f), floatArrayOf(63f, 44f, 62f, 82f), floatArrayOf(78f, 54f, 75f, 73f), floatArrayOf(91f, 62f, 90f, 74f))) line(c[0], c[1], c[2], c[3], fold, 1.5f)
    // Somebody has written on it, for whoever wants to look.
    lettering("NO!", Offset(56f, 60f), 15f, Ink.red, -7f, 0f)
}

/** A paint tin, and the brush that shook a little. */
private fun DrawScope.tin() {
    val orange = Color(0xFFF05220)
    drawPath(Path().apply { moveTo(4f, 97f); cubicTo(12f, 88f, 40f, 90f, 60f, 91f); cubicTo(80f, 90f, 98f, 92f, 92f, 98f); cubicTo(70f, 102f, 20f, 101f, 4f, 97f) }, orange)
    drawArc(Ink.well, 195f, 150f, false, Offset(22f, 14f), Size(52f, 56f), style = Stroke(3f))
    box(20f, 42f, 56f, 54f, STEEL, 2f, 3f); box(20f, 56f, 56f, 26f, PAPER, 0f, 1.6f); lettering("ORANGE", Offset(48f, 69f), 11f, orange, -3f, 0f)
    ink(Path().apply { addOval(Rect(18f, 35f, 78f, 50f)) }, DEEP, 3f); drawOval(orange, Offset(22f, 37.5f), Size(52f, 10f))
    ink(Path().apply { moveTo(26f, 45f); lineTo(26f, 62f); cubicTo(27f, 67f, 32f, 67f, 32f, 62f); lineTo(33f, 53f); cubicTo(35f, 50f, 38f, 52f, 38f, 56f); cubicTo(39f, 60f, 43f, 60f, 43f, 55f); lineTo(43f, 47f); close() }, orange, 1.6f)
    rotate(24f, Offset(62f, 30f)) { box(58f, -4f, 7f, 26f, Color(0xFFC9803F), 3f, 1.8f); box(56f, 21f, 11f, 7f, STEEL, 0f, 1.6f); ink(poly(56.5f, 28f, 66.5f, 28f, 67f, 40f, 61f, 46f, 56f, 40f), orange, 1.6f) }
}

/** An empty place on the floor. @param used the marks of tyres lead out of it */
private fun DrawScope.place(used: Boolean) {
    ink(poly(24f, 34f, 76f, 34f, 98f, 98f, 2f, 98f), Color(0xFF3B3F47), 2.6f)
    for (k in 0..1) { val t = 0.42f + k * 0.34f; val y = 34f + 64f * t; line(24f - 22f * t + 3, y, 76f + 22f * t - 3, y, Color.White.copy(alpha = 0.06f), 1f) }
    drawPath(poly(31f, 38f, 35f, 38f, 20f, 95f, 12f, 95f), Ink.yellow); drawPath(poly(65f, 38f, 69f, 38f, 88f, 95f, 80f, 95f), Ink.yellow); drawPath(poly(31f, 38f, 69f, 38f, 70f, 41f, 30f, 41f), Ink.yellow)
    if (!used) { lettering("5", Offset(50f, 72f), 34f, Ink.yellow, 0f, 0f); return }
    // Two wet tracks that bend away to the right.
    for (side in listOf(0f, 1f)) {
        val x0 = 38f + side * 22; val x1 = 43f + side * 13
        val way = Path().apply { moveTo(x0 - 2f, 97f); cubicTo(x0, 76f, x1, 62f, x1 + 8f, 48f); cubicTo(x1 + 12f, 40f, x1 + 20f, 32f, x1 + 34f, 26f - side * 3f) }
        drawPath(way, Color(0xFF14151A), style = Stroke(7f, cap = StrokeCap.Round))
        drawPath(way, Color(0xFF6E8794), style = Stroke(5f, cap = StrokeCap.Butt, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(2.6f, 1.8f))))
    }
}
