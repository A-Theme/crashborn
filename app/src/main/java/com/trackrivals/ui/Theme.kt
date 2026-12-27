package com.trackrivals.ui

import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/**
 * The colours of one theme.
 *
 * @param asphalt the ground of a page @param road a panel @param well outlines and hollows @param seam what is switched off
 * @param bone text and light things on a panel @param dim text that matters less
 * @param main the choice that counts, with [onMain] written on it @param plate a key, with [onPlate] written on it
 * @param red a warning, @param yellow a highlight and @param green all is well, whatever the theme
 */
class Colours(
    val asphalt: Color, val road: Color, val well: Color, val seam: Color, val bone: Color, val dim: Color, val main: Color, val onMain: Color,
    val plate: Color, val onPlate: Color, val red: Color, val yellow: Color, val green: Color,
) {
    /** [main] on a key, unless it would be hard to see there. */
    val mark = if (contrast(main, plate) > 3f) main else onPlate
}

/** How well one colour stands out from another, from 1 to 21. Text needs 4.5. */
fun contrast(a: Color, b: Color): Float { val x = a.luminance() + 0.05f; val y = b.luminance() + 0.05f; return if (x > y) x / y else y / x }

private fun colours(asphalt: Long, road: Long, well: Long, seam: Long, bone: Long, dim: Long, main: Long, onMain: Long, plate: Long, onPlate: Long, red: Long, yellow: Long, green: Long) =
    Colours(c(asphalt), c(road), c(well), c(seam), c(bone), c(dim), c(main), c(onMain), c(plate), c(onPlate), c(red), c(yellow), c(green))
private fun c(rgb: Long) = Color(0xFF000000 or rgb)

/** What a theme draws over every place, on top of its colours. */
enum class Motif { NONE, GRID, DUST, PAPER, PIXELS, FOG }

/**
 * A look for the whole game, with its own sound effects (assets/sounds/[id], made by tools/make_theme_sounds.py).
 *
 * @param music the style that fits it. Choosing the theme starts it, and the Sound page still changes it
 * @param tint six colours every place is pulled towards by [pull], in the order of [Mood]: top, mid, low, haze, light, dark
 * @param cut how much is cut off two corners of every plate
 */
class Theme(val id: String, val name: String, val about: String, val music: String, val ink: Colours, val motif: Motif = Motif.NONE, private val pull: Float = 0f, tint: List<Long> = emptyList(), cut: Int = 12, private val wind: Float = 1f) {
    /** Cut like the hero's shell plates: two corners off. */
    val plate = CutCornerShape(topStart = 0.dp, topEnd = cut.dp, bottomEnd = 0.dp, bottomStart = cut.dp)
    private val to = tint.map { c(it) }
    private val painted = HashMap<Mood, Mood>()

    /** A place in the light of this theme. The same place always gives the same object, or its scenery would be built again on every frame. */
    fun paint(m: Mood): Mood = if (to.isEmpty()) m else painted.getOrPut(m) {
        Mood(lerp(m.top, to[0], pull), lerp(m.mid, to[1], pull), lerp(m.low, to[2], pull), lerp(m.haze, to[3], pull), lerp(m.light, to[4], pull), lerp(m.dark, to[5], pull), m.sunX, m.sunY, m.glow, m.wind * wind, m.skyline)
    }
}

object Themes {
    val all = listOf(
        Theme("lab", "Crash Lab", "Bone plates, burnt orange and hazard tape", "rock",
            colours(0x141216, 0x26242B, 0x0C0A0D, 0x4A4750, 0xF0E6D2, 0xBDB5A8, 0xF0501F, 0x141216, 0xF0E6D2, 0x141216, 0xF0501F, 0xFBBE22, 0x62D28F)),
        Theme("neon", "Neon Night", "A pink sun over a glowing grid. Lasers and synthesisers", "dubstep",
            colours(0x0D0820, 0x1A1238, 0x05030F, 0x4A3A80, 0xF4E9FF, 0xB9A9DC, 0xFF2E93, 0x0D0820, 0x2C1C60, 0xF4E9FF, 0xFF6A5E, 0x22E1FF, 0x5BFFB0),
            Motif.GRID, 0.72f, listOf(0x120A2E, 0x5A1470, 0xFF2E93, 0x9A3FD0, 0xFFB0E6, 0x0A0518)),
        Theme("dust", "Dust Devil", "Desert, rust and turquoise. Ricochets and rattling engines", "metal",
            colours(0x2B140A, 0x40200F, 0x1C0C05, 0x7A4E33, 0xFFE9C4, 0xDDBE93, 0x2BB5AC, 0x1C0C05, 0x6E3A20, 0xFFE9C4, 0xFF7B52, 0xF2C14E, 0x9BD46A),
            Motif.DUST, 0.72f, listOf(0x7A3B1E, 0xD98A4A, 0xF6CF86, 0xE8B26A, 0xFFF2CF, 0x2B140A), wind = 1.8f),
        Theme("blueprint", "Blueprint", "White lines on blue paper. Pencils, rulers and clockwork", "lofi",
            colours(0x0A2C5E, 0x123F7E, 0x061B3C, 0x5C8CCB, 0xF2F7FF, 0xB7D2F5, 0xFFD23F, 0x0A2C5E, 0xEAF3FF, 0x0E3A78, 0xFFA094, 0xFFD23F, 0x8CF0B4),
            Motif.PAPER, 0.86f, listOf(0x0A2C5E, 0x1450A0, 0x3C82D2, 0x6FA8E8, 0xEAF3FF, 0x08244E)),
        Theme("arcade", "Arcade", "Bright pixels on black. Blips, beeps and explosions", "house",
            colours(0x000000, 0x10102E, 0x000000, 0x3A3AA0, 0xFFFFFF, 0xA9B4FF, 0xFF3048, 0x000000, 0xFFE600, 0x000000, 0xFF6A6A, 0xFFE600, 0x00E05A),
            Motif.PIXELS, 0.78f, listOf(0x000000, 0x0A0A2E, 0x1E1E8C, 0x2A5AD8, 0xFFFFFF, 0x000006), cut = 0),
        Theme("toxic", "Toxic Shift", "Acid green, purple and fog. Steam, chains and a siren", "dnb",
            colours(0x0A120B, 0x16241A, 0x040804, 0x3E5A42, 0xE9FFD0, 0xA9C79A, 0xB061FF, 0x0A120B, 0xC9FF3D, 0x0A120B, 0xFF7A5C, 0xC9FF3D, 0x5BE08A),
            Motif.FOG, 0.74f, listOf(0x0A160C, 0x1E4018, 0x7FB82E, 0x6A9A3C, 0xE4FFB0, 0x060C07)),
    )
    fun of(id: String?) = all.firstOrNull { it.id == id } ?: all.first()

    /** Everything on the screen reads this, so changing it repaints the game. */
    var now by mutableStateOf(all.first())
}

/** The part of a theme that lies over the scenery. [horizon] is where the ground begins, as a share of the height. */
fun DrawScope.motif(kind: Motif, m: Mood, t: Float, horizon: Float = 0.80f) {
    val w = size.width; val h = size.height
    when (kind) {
        Motif.NONE -> Unit
        Motif.GRID, Motif.PIXELS -> {
            val line = (if (kind == Motif.GRID) Themes.now.ink.yellow else m.haze).copy(alpha = 0.55f); val y = h * horizon; val deep = h - y
            if (kind == Motif.PIXELS) { val r = Random(7); val s = h / 90f
                for (i in 0 until 70) { val x = r.nextInt((w / s).toInt()) * s; val yy = r.nextInt((y / s).toInt()) * s; if (sin(t * 2f + i) > -0.6f) drawRect(PIXELS[i % PIXELS.size], Offset(x, yy), Size(s, s), alpha = 0.8f) } }
            for (i in -14..14) drawLine(line, Offset(w * 0.5f + i * w * 0.03f, y), Offset(w * 0.5f + i * w * 0.16f, h), 2f)
            // The rows run towards you.
            for (i in 0..7) { val u = ((i + t * 0.25f % 1f) / 8f).pow(2.2f); drawLine(line, Offset(0f, y + deep * u), Offset(w, y + deep * u), 1f + 2f * u) }
        }
        Motif.PAPER -> {
            val s = h / 18f; var i = 0
            while (i * s < w) { drawLine(Color.White.copy(alpha = if (i % 5 == 0) 0.20f else 0.08f), Offset(i * s, 0f), Offset(i * s, h), 1.5f); i++ }
            i = 0
            while (i * s < h) { drawLine(Color.White.copy(alpha = if (i % 5 == 0) 0.20f else 0.08f), Offset(0f, i * s), Offset(w, i * s), 1.5f); i++ }
            val o = Offset(w * m.sunX, h * 0.42f); val r = h * 0.30f
            for (k in 1..2) drawCircle(Color.White.copy(alpha = 0.35f), r * k / 2f, o, style = Stroke(2f))
            drawLine(Color.White.copy(alpha = 0.35f), o - Offset(r * 1.2f, 0f), o + Offset(r * 1.2f, 0f), 1.5f); drawLine(Color.White.copy(alpha = 0.35f), o - Offset(0f, r * 1.2f), o + Offset(0f, r * 1.2f), 1.5f)
        }
        Motif.DUST -> for (i in 0..2) {
            val y = h * (0.62f + 0.13f * i); val run = (t * (0.03f + 0.02f * i) + i * 0.37f) % 1f
            val p = Path().apply { moveTo(-w, h); var x = -w; while (x <= 2 * w) { lineTo(x, y + h * 0.05f * sin(x / w * 5f + i * 2f) + h * 0.015f * sin(x / w * 23f)); x += w / 24 }; lineTo(2 * w, h); close() }
            drawContext.canvas.save(); drawContext.canvas.translate((run - 0.5f) * w, 0f); drawPath(p, m.haze.copy(alpha = 0.10f)); drawContext.canvas.restore()
        }
        Motif.FOG -> for (i in 0..8) {
            val x = ((i * 0.137f + t * (0.006f + 0.003f * (i % 3))) % 1.3f - 0.15f) * w; val y = h * (0.45f + 0.055f * i); val r = h * (0.28f + 0.05f * (i % 4))
            drawCircle(Brush.radialGradient(listOf(m.haze.copy(alpha = 0.20f), m.haze.copy(alpha = 0f)), Offset(x, y), r), r, Offset(x, y))
        }
    }
}
private val PIXELS = listOf(Color(0xFFFFE600), Color(0xFFFF1E3C), Color(0xFF00E05A), Color(0xFF00A0FF), Color.White)
