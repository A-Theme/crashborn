package com.trackrivals.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/** What stands on the horizon. Every rival comes from somewhere. */
enum class Skyline { PARK, CITY, SCHOOL, RINK, CIRCUS, HARBOUR, ALPS, CASTLE, PLAINS, ARENA, NONE }

/**
 * One entry of the colour script. Far things fade towards [haze], near things towards [dark]; [light] is the only light source, at
 * [sunX], [sunY] (shares of the picture). [wind] scales the gusts.
 */
class Mood(
    val top: Color, val mid: Color, val low: Color, val haze: Color, val light: Color, val dark: Color,
    val sunX: Float, val sunY: Float, val glow: Float, val wind: Float, val skyline: Skyline,
)

private fun mood(top: Long, mid: Long, low: Long, haze: Long, light: Long, dark: Long, sunX: Float, sunY: Float, glow: Float, wind: Float, s: Skyline) =
    Mood(Color(top), Color(mid), Color(low), Color(haze), Color(light), Color(dark), sunX, sunY, glow, wind, s)

/**
 * The colour script: the game's day runs from first light on the empty track to last light in the final arena.
 * Each rival's place, hour and weather follows from who they are (docs/CHARACTERS.md).
 */
object Script {
    private val home0 = mood(0xFF17122E, 0xFF6E2A52, 0xFFFF7A45, 0xFFE98C6C, 0xFFFFD29A, 0xFF120E1C, 0.74f, 0.60f, 1.0f, 0.7f, Skyline.PARK)              // golden hour
    private val track0 = mood(0xFF14213A, 0xFF46648A, 0xFFE9B99A, 0xFFB9B4BE, 0xFFFFE6C2, 0xFF10182A, 0.20f, 0.62f, 0.8f, 0.4f, Skyline.PARK)            // first light
    private val garage0 = mood(0xFF0A0F16, 0xFF12232B, 0xFF1C3A40, 0xFF356064, 0xFFBFF1E6, 0xFF0A0E13, 0.72f, -0.10f, 0.55f, 0.15f, Skyline.NONE)        // workshop at night
    private val quick0 = mood(0xFF060712, 0xFF131937, 0xFF31407E, 0xFF5566A6, 0xFFDCE6FF, 0xFF070913, 0.50f, 0.12f, 0.8f, 0.5f, Skyline.PARK)            // floodlit
    private val victory0 = mood(0xFF3A1608, 0xFFB4501A, 0xFFFFC72C, 0xFFFFD984, 0xFFFFF1C2, 0xFF1F0E08, 0.50f, 0.34f, 1.3f, 0.6f, Skyline.PARK)
    private val hall0 = mood(0xFF05060A, 0xFF0F141D, 0xFF232E3C, 0xFF31404F, 0xFFFFE3A8, 0xFF040508, 0.50f, -0.06f, 0.62f, 0.05f, Skyline.NONE)           // one lamp, always on
    private val rivals = mapOf(
        "rival_1" to mood(0xFF1F4A78, 0xFF6FA9BE, 0xFFFFD36A, 0xFFF3DFA6, 0xFFFFF0B8, 0xFF16222F, 0.80f, 0.40f, 0.78f, 0.8f, Skyline.CITY),       // morning rush
        "rival_2" to mood(0xFF0D2521, 0xFF2C6652, 0xFFB7DB98, 0xFF9CC6A0, 0xFFEFFFD0, 0xFF0B1A17, 0.30f, 0.46f, 0.8f, 0.4f, Skyline.SCHOOL),     // chalk green afternoon
        "rival_3" to mood(0xFF16082A, 0xFF6B1A62, 0xFFFF4F97, 0xFFD774B4, 0xFFFFC4E6, 0xFF14061F, 0.55f, 0.56f, 1.1f, 0.3f, Skyline.RINK),       // neon night
        "rival_4" to mood(0xFF050821, 0xFF1A2866, 0xFF5E70D8, 0xFF7C8ADF, 0xFFF1EDFF, 0xFF050716, 0.66f, 0.24f, 0.9f, 0.4f, Skyline.CIRCUS),     // moonlit show
        "rival_5" to mood(0xFF26112C, 0xFFA8402A, 0xFFFF962C, 0xFFF2AE68, 0xFFFFDFA6, 0xFF1A0C1B, 0.40f, 0.58f, 1.1f, 0.7f, Skyline.HARBOUR),    // harbour sunset
        "rival_6" to mood(0xFF272650, 0xFF8169AF, 0xFFF0BFD0, 0xFFD3BFE2, 0xFFFFEEF2, 0xFF1B1A38, 0.70f, 0.40f, 0.8f, 0.5f, Skyline.ALPS),       // alpenglow
        "rival_7" to mood(0xFF111315, 0xFF4A5056, 0xFFBFC2C3, 0xFFB4B8BB, 0xFFFFFFFF, 0xFF0E0F11, 0.50f, 0.38f, 0.6f, 0.2f, Skyline.CASTLE),     // fog on the board
        "rival_8" to mood(0xFF08161C, 0xFF204850, 0xFF78A99D, 0xFF7FA9A2, 0xFFE0FFF0, 0xFF081216, 0.22f, 0.50f, 0.9f, 1.8f, Skyline.PLAINS),     // storm front
        "rival_9" to mood(0xFF0E0207, 0xFF540A1C, 0xFFDD2E38, 0xFFB84A4C, 0xFFFFCDB0, 0xFF0D0307, 0.50f, 0.52f, 1.2f, 0.5f, Skyline.ARENA),      // last light
    )

    // Every place is seen in the light of the theme that is on.
    val home get() = Themes.now.paint(home0)
    val track get() = Themes.now.paint(track0)
    val garage get() = Themes.now.paint(garage0)
    val quick get() = Themes.now.paint(quick0)
    val victory get() = Themes.now.paint(victory0)
    val hall get() = Themes.now.paint(hall0)
    fun of(rival: String?) = Themes.now.paint(rivals[rival] ?: quick0)

    /** The light of a comic picture. */
    fun scene(at: String) = when (at) { "hall" -> hall; "home" -> home; "victory" -> victory; else -> of(at) }

    /** The same light, seen on the table the track lies on: dark ground, lit from above. */
    fun table(m: Mood) = Mood(lerp(m.mid, m.dark, 0.35f), lerp(m.mid, m.dark, 0.66f), lerp(m.mid, m.dark, 0.86f), m.haze, m.light, m.dark, 0.5f, -0.18f, m.glow * 0.8f, m.wind, Skyline.NONE)

    /** A race heats up: from its own colours at the start to a red, low sun on the last lap. */
    fun heat(m: Mood, done: Float): Mood {
        val f = done.coerceIn(0f, 1f) * 0.55f
        val ember = home
        return Mood(lerp(m.top, ember.top, f), lerp(m.mid, ember.mid, f), lerp(m.low, ember.low, f), lerp(m.haze, ember.haze, f), lerp(m.light, ember.light, f), lerp(m.dark, ember.dark, f), m.sunX, m.sunY + 0.1f * f, m.glow * (1 + 0.4f * f), m.wind * (1 + 0.5f * f), m.skyline)
    }
}
