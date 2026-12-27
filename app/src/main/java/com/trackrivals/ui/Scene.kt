package com.trackrivals.ui

import android.content.Context
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.provider.Settings
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.trackrivals.fx.Particles
import com.trackrivals.fx.Quality
import com.trackrivals.fx.Speck
import com.trackrivals.fx.Wind
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** How much of the effects this phone gets. @param still the player has turned animations off in Android */
class Effects(private val quality: Quality, private val chosen: Int, val still: Boolean) {
    /** 2 everything, 1 no bloom or light shader, 0 still pictures */
    val level get() = if (still) 0 else if (chosen == LIGHT) 1 else if (chosen == FULL) 2 else quality.level
    fun frame(dt: Float) { if (chosen == AUTO) quality.frame(dt) }
    companion object { const val AUTO = 0; const val FULL = 1; const val LIGHT = 2 }
}

val LocalEffects = compositionLocalOf { Effects(Quality(), Effects.AUTO, false) }

@Composable
fun rememberEffects(chosen: Int): Effects {
    val c = LocalContext.current
    val q = remember { Quality() }
    return remember(chosen) { Effects(q, chosen, Settings.Global.getFloat(c.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f) }
}

/** Seconds since the picture appeared. [step] runs once per drawn frame; only drawing reads the clock, so nothing is laid out again. */
@Composable
fun rememberFrames(step: (t: Float, dt: Float) -> Unit = { _, _ -> }): FloatState {
    val time = remember { mutableFloatStateOf(0f) }
    val fx = LocalEffects.current
    val now by rememberUpdatedState(step)                                         // a new rival or car brings a new step
    LaunchedEffect(fx) {
        var last = 0L
        while (true) withFrameNanos { n ->
            val dt = if (last == 0L) 0f else (n - last) / 1e9f
            last = n
            fx.frame(dt)
            if (fx.level > 0 || time.floatValue == 0f) { val d = dt.coerceAtMost(0.1f); now(time.floatValue + d, d); time.floatValue += d.coerceAtLeast(0.0001f) }
        }
    }
    return time
}

/** How the phone is held, compared with how it was held a moment ago, so any way of holding it is the middle. -1 to 1. */
class Tilt { var x = 0f; var y = 0f; var baseX = 0f; var baseY = 0f; var seen = false }

@Composable
fun rememberTilt(): Tilt {
    val c = LocalContext.current
    val tilt = remember { Tilt() }
    DisposableEffect(Unit) {
        val m = c.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val listener = object : SensorEventListener {
            override fun onAccuracyChanged(s: Sensor?, a: Int) = Unit
            override fun onSensorChanged(e: SensorEvent) {
                val gx = e.values[1] / 9.81f
                val gy = e.values[2] / 9.81f
                if (!tilt.seen) { tilt.baseX = gx; tilt.baseY = gy; tilt.seen = true }
                tilt.baseX += (gx - tilt.baseX) * 0.01f; tilt.baseY += (gy - tilt.baseY) * 0.01f
                tilt.x += ((gx - tilt.baseX).times(2.5f).coerceIn(-1f, 1f) - tilt.x) * 0.12f
                tilt.y += ((gy - tilt.baseY).times(2.5f).coerceIn(-1f, 1f) - tilt.y) * 0.12f
            }
        }
        m?.getDefaultSensor(Sensor.TYPE_GRAVITY)?.let { m.registerListener(listener, it, SensorManager.SENSOR_DELAY_GAME) }
        onDispose { m?.unregisterListener(listener) }
    }
    return tilt
}

/** Draws [glow] the way a bright thing looks through a lens: once sharp, and once blurred and added on top. */
@Composable
fun Bloom(modifier: Modifier = Modifier, spread: Dp = 14.dp, glow: DrawScope.() -> Unit) {
    val fx = LocalEffects.current
    Box(modifier) {
        if (fx.level >= 2) Canvas(Modifier.fillMaxSize().graphicsLayer { val r = spread.toPx(); renderEffect = BlurEffect(r, r, TileMode.Decal); compositingStrategy = CompositingStrategy.Offscreen; blendMode = BlendMode.Plus }, glow)
        Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen; blendMode = BlendMode.Plus }, glow)
    }
}

// ---- light: a shader for the sky and for shafts of light in the haze ----

private const val NOISE = """
uniform float2 res; uniform float t; uniform float2 sun; uniform float drift; uniform float power;
layout(color) uniform half4 light;
float h(float2 p) { p = fract(p * float2(0.1031, 0.1030)); p += dot(p, p.yx + 33.33); return fract((p.x + p.y) * p.x); }
float n(float2 p) { float2 i = floor(p); float2 f = fract(p); f = f * f * (3.0 - 2.0 * f);
  return mix(mix(h(i), h(i + float2(1, 0)), f.x), mix(h(i + float2(0, 1)), h(i + float2(1, 1)), f.x), f.y); }
float shafts(float2 d, float r) { float2 a = d / max(r, 0.001);
  float s = n(a * 7.0 + float2(t * 0.06, 40.0)) * 0.6 + n(a * 17.0 + float2(20.0, t * -0.05)) * 0.4;
  return smoothstep(0.42, 0.92, s); }
"""

private const val SKY = NOISE + """
layout(color) uniform half4 top; layout(color) uniform half4 mid; layout(color) uniform half4 low;
half4 main(float2 p) {
  float2 uv = p / res; float2 d = (p - sun * res) / res.y; float r = length(d);
  float3 c = mix(top.rgb, mid.rgb, smoothstep(0.0, 0.5, uv.y));
  c = mix(c, low.rgb, smoothstep(0.35, 0.78, uv.y));
  float cloud = n(uv * float2(3.0, 9.0) + float2(drift, 0.0)) * 0.65 + n(uv * float2(8.0, 21.0) + float2(drift * 2.0, 5.0)) * 0.35;
  c = mix(c, light.rgb * 0.5 + low.rgb * 0.5, smoothstep(0.52, 0.86, cloud) * 0.28 * (1.0 - uv.y) * power);
  c += light.rgb * (smoothstep(0.055, 0.045, r) * 0.55 + exp(-r * 6.0) * 0.55 + exp(-r * 2.0) * 0.20) * power;
  c += light.rgb * shafts(d, r) * exp(-r * 1.7) * 0.22 * power;
  c += (h(p + fract(t) * 61.0) - 0.5) / 160.0;
  return half4(half3(clamp(c, 0.0, 1.0)), 1.0);
}"""

private const val RAYS = NOISE + """
half4 main(float2 p) {
  float2 d = (p - sun * res) / res.y; float r = length(d);
  float dust = 0.55 + 0.45 * n(p / res.y * 5.0 + float2(drift * 3.0, t * 0.05));
  float a = clamp(shafts(d, r) * exp(-r * 1.25) * dust * 0.42 * power + exp(-r * 3.2) * 0.16 * power, 0.0, 1.0);
  return half4(light.rgb * a, a);
}"""

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class LightShader(code: String, private val sky: Boolean) {
    private val shader = RuntimeShader(code)
    private val paint = Paint().apply { if (!sky) blendMode = android.graphics.BlendMode.PLUS }
    fun draw(s: DrawScope, m: Mood, t: Float, sun: Offset) {
        shader.setFloatUniform("res", s.size.width, s.size.height)
        shader.setFloatUniform("t", t % 600f)
        shader.setFloatUniform("sun", sun.x / s.size.width, sun.y / s.size.height)
        shader.setFloatUniform("drift", t * 0.02f * m.wind)
        shader.setFloatUniform("power", m.glow * (0.94f + 0.06f * sin(t * 0.7f)))
        shader.setColorUniform("light", argb(m.light))
        if (sky) { shader.setColorUniform("top", argb(m.top)); shader.setColorUniform("mid", argb(m.mid)); shader.setColorUniform("low", argb(m.low)) }
        paint.shader = shader
        s.drawIntoCanvas { it.nativeCanvas.drawRect(0f, 0f, s.size.width, s.size.height, paint) }
    }
    private fun argb(c: Color) = android.graphics.Color.argb(1f, c.red, c.green, c.blue)
}

// ---- the world behind the game ----

/** A soft round light of one colour. Made once and then only moved and sized, because making gradients for every frame is slow. */
fun glow(c: Color, core: Float = 1f, edge: Float = 0f): Brush = Brush.radialGradient(listOf(c.copy(alpha = core), if (edge > 0) c.copy(alpha = edge) else c.copy(alpha = 0f), c.copy(alpha = 0f)), Offset.Zero, 1f)

fun DrawScope.glowAt(b: Brush, o: Offset, r: Float, alpha: Float = 1f, mode: BlendMode = BlendMode.SrcOver) =
    withTransform({ translate(o.x, o.y); scale(r, r, Offset.Zero) }) { drawCircle(b, 1f, Offset.Zero, alpha.coerceIn(0f, 1f), blendMode = mode) }

/** One flat piece of scenery. Its colour comes from its distance, not from the thing itself: that is what makes it look far away. */
private class Layer(val far: Float, val path: Path, val lights: List<Offset> = emptyList(), val poles: List<Offset> = emptyList()) {
    var base = Color.Black; var brush: Brush? = null
}

private class World(val w: Float, val h: Float, val m: Mood) {
    val ground = h * 0.80f
    val layers: List<Layer>
    val sky = Brush.verticalGradient(0f to m.top, 0.5f to m.mid, 0.8f to m.low)
    val light = glow(m.light, 1f, 0.35f)
    val cone = Path().apply { moveTo(-h * 0.03f, 0f); lineTo(h * 0.03f, 0f); lineTo(h * 0.26f, h * 0.52f); lineTo(-h * 0.26f, h * 0.52f); close() }
    val coneLight = Brush.verticalGradient(listOf(m.light.copy(alpha = 0.20f), m.light.copy(alpha = 0f)), 0f, h * 0.52f)

    init {
        val r = Random(m.skyline.ordinal * 31 + 5)
        val left = -w * 0.12f
        val right = w * 1.12f
        layers = if (m.skyline == Skyline.NONE) emptyList() else listOf(
            Layer(0.95f, ridge(left, right, h * 0.60f, h * 0.10f, r)),
            Layer(0.80f, ridge(left, right, h * 0.67f, h * 0.07f, r)),
            place(0.60f, left, right, r),
            stands(0.34f, left, right),
            near(0.08f, left, right, r),
        )
        // Atmospheric perspective: distance takes away contrast and adds haze, most of all near the ground.
        layers.forEach { l ->
            l.base = lerp(m.dark, m.haze, l.far * 0.86f)
            l.brush = Brush.verticalGradient(0f to l.base, 0.55f to l.base, 1f to lerp(l.base, m.haze, 0.34f * l.far + 0.04f), startY = h * 0.3f, endY = h)
        }
    }

    private fun ridge(l: Float, rt: Float, y: Float, amp: Float, r: Random) = Path().apply {
        val a = r.nextFloat() * 6; val b = r.nextFloat() * 6
        moveTo(l, h)
        var x = l
        while (x <= rt) { val u = x / w; lineTo(x, y - amp * (0.5f * sin(u * 5f + a) + 0.3f * sin(u * 11f + b) + 0.2f * sin(u * 23f + a * b))); x += w / 80 }
        lineTo(rt, h); close()
    }

    private fun Path.box(x: Float, y: Float, bw: Float, base: Float = h) { moveTo(x, base); lineTo(x, y); lineTo(x + bw, y); lineTo(x + bw, base); close() }
    private fun Path.tri(x: Float, y: Float, bw: Float, base: Float) { moveTo(x, base); lineTo(x + bw / 2, y); lineTo(x + bw, base); close() }

    /** The rival's own place on the horizon. */
    private fun place(far: Float, l: Float, rt: Float, r: Random): Layer {
        val p = Path()
        val lit = ArrayList<Offset>()
        val y = h * 0.76f
        val u = h * 0.01f
        var x = l
        fun each(step: Float, f: (Float) -> Unit) { while (x < rt) { f(x); x += step * (0.8f + r.nextFloat() * 0.4f) } }
        when (m.skyline) {
            Skyline.CITY -> each(u * 9) { a -> val t = y - u * (10 + r.nextInt(26)); val bw = u * (6 + r.nextInt(5)); p.box(a, t, bw); if (r.nextInt(3) == 0) p.box(a + bw * 0.45f, t - u * 6, u * 0.5f); repeat(4) { lit.add(Offset(a + bw * (0.2f + 0.6f * r.nextFloat()), t + u * (3 + r.nextInt(12)))) } }
            Skyline.SCHOOL -> { each(u * 30) { a -> p.box(a, y - u * 12, u * 24); repeat(5) { lit.add(Offset(a + u * (3 + it * 4.5f), y - u * 7)) } }; val o = w * 0.62f; p.box(o, y - u * 20, u * 16); p.moveTo(o - u, y - u * 20); p.cubicTo(o, y - u * 34, o + u * 16, y - u * 34, o + u * 17, y - u * 20); p.close() }
            Skyline.RINK -> { each(u * 22) { a -> p.box(a, y - u * (8 + r.nextInt(6)), u * 18); lit.add(Offset(a + u * 5, y - u * 6)); lit.add(Offset(a + u * 12, y - u * 6)) }; val c = Offset(w * 0.68f, y - u * 24); for (k in 0..15) { val a = k * PI.toFloat() / 8; lit.add(Offset(c.x + cos(a) * u * 19, c.y + sin(a) * u * 19)) }; wheel(p, c, u * 19, u) }
            Skyline.CIRCUS -> each(u * 44) { a -> val t = y - u * (24 + r.nextInt(8)); p.moveTo(a, h); p.lineTo(a, y - u * 9); p.quadraticTo(a + u * 13, y - u * 12, a + u * 18, t); p.quadraticTo(a + u * 23, y - u * 12, a + u * 36, y - u * 9); p.lineTo(a + u * 36, h); p.close(); p.box(a + u * 17.7f, t - u * 6, u * 0.6f, t + u); for (k in 0..6) lit.add(Offset(a + u * (2 + k * 5.3f), y - u * 9)) }
            Skyline.HARBOUR -> each(u * 34) { a -> p.box(a + u * 5, y - u * 34, u * 2f); p.box(a + u * 11, y - u * 34, u * 2f); p.box(a - u * 4, y - u * 35, u * 34, y - u * 32.5f); p.tri(a + u * 5, y - u * 44, u * 8, y - u * 34); p.box(a + u * 22, y - u * 7, u * 12); lit.add(Offset(a + u * 29, y - u * 34)); lit.add(Offset(a + u * 9, y - u * 43)) }
            Skyline.ALPS -> each(u * 7) { a -> val s = u * (10 + r.nextInt(8)); for (k in 0..2) p.tri(a + k * s * 0.06f, y - s + k * s * 0.24f, s * 0.6f - k * 0f, y - s * 0.4f + k * s * 0.2f); if (r.nextInt(6) == 0) { p.box(a, y - u * 5, u * 10); p.tri(a - u, y - u * 11, u * 12, y - u * 5); lit.add(Offset(a + u * 5, y - u * 3)) } }
            Skyline.CASTLE -> each(u * 30) { a -> val t = y - u * (18 + r.nextInt(16)); val bw = u * 13; p.box(a, t, bw); for (k in 0..2) p.box(a - u + k * u * 5.5f, t - u * 4, u * 4, t); p.box(a - u, t - u, u * 15, t + u * 2); p.box(a + bw, y - u * 10, u * 18); lit.add(Offset(a + bw / 2, t + u * 8)) }
            Skyline.PLAINS -> { each(u * 40) { a -> p.box(a, y - u * 3, u * 14) }; lit.addAll(emptyList()) }
            Skyline.ARENA -> { p.moveTo(l, h); p.lineTo(l, y - u * 8); p.cubicTo(w * 0.2f, y - u * 40, w * 0.8f, y - u * 40, rt, y - u * 8); p.lineTo(rt, h); p.close(); for (k in 0..12) { val a = w * (0.08f + k * 0.07f); lit.add(Offset(a, y - u * (14 + 14 * sin(PI.toFloat() * a / w)))) } }
            else -> each(u * 24) { a -> val s = u * (8 + r.nextInt(10)); p.addOval(androidx.compose.ui.geometry.Rect(a, y - s, a + s * 1.5f, y + s)) }
        }
        p.box(l, y, rt - l)
        val mills = if (m.skyline == Skyline.PLAINS) (0..4).map { Offset(w * (0.10f + it * 0.2f), y - h * (0.20f + 0.05f * (it % 3))) } else emptyList()
        return Layer(far, p, lit, mills)
    }

    private fun wheel(p: Path, c: Offset, rad: Float, u: Float) {
        p.addOval(androidx.compose.ui.geometry.Rect(c.x - u * 2, c.y - u * 2, c.x + u * 2, c.y + u * 2))
        for (k in 0..15) { val a = k * PI.toFloat() / 8; val s = 0.02f; p.moveTo(c.x, c.y); p.lineTo(c.x + cos(a - s) * rad, c.y + sin(a - s) * rad); p.lineTo(c.x + cos(a + s) * rad, c.y + sin(a + s) * rad); p.close() }
        p.moveTo(c.x - u, c.y); p.lineTo(c.x - u * 9, h); p.lineTo(c.x + u * 9, h); p.lineTo(c.x + u, c.y); p.close()
    }

    /** Grandstand and floodlight towers. */
    private fun stands(far: Float, l: Float, rt: Float): Layer {
        val p = Path(); val u = h * 0.01f; val y = h * 0.84f
        p.moveTo(l, h); p.lineTo(l, y - u * 7); p.lineTo(w * 0.30f, y - u * 7); p.lineTo(w * 0.36f, y); p.lineTo(w * 0.70f, y); p.lineTo(w * 0.76f, y - u * 9); p.lineTo(rt, y - u * 9); p.lineTo(rt, h); p.close()
        p.moveTo(l, y - u * 17); p.lineTo(w * 0.28f, y - u * 19); p.lineTo(w * 0.28f, y - u * 17.6f); p.lineTo(l, y - u * 15); p.close(); p.box(w * 0.05f, y - u * 17, u, y); p.box(w * 0.22f, y - u * 18, u, y)
        val tops = listOf(0.40f, 0.62f, 0.93f).map { Offset(w * it, h * 0.40f) }
        tops.forEach { o -> p.box(o.x - u * 0.6f, o.y, u * 1.2f); p.box(o.x - u * 6, o.y - u * 3, u * 12, o.y + u * 2) }
        return Layer(far, p, tops, listOf(0.02f, 0.10f, 0.18f, 0.80f, 0.88f, 1.0f).map { Offset(w * it, y - u * 9) })
    }

    private fun near(far: Float, l: Float, rt: Float, r: Random): Layer {
        val p = Path(); val u = h * 0.01f; val y = h * 0.93f
        p.box(l, y, rt - l)
        var x = l
        while (x < rt) { p.box(x, y - u * 3.4f, u * 0.7f); x += u * 9 }
        p.box(l, y - u * 3.4f, rt - l, y - u * 2.4f)
        return Layer(far, p)
    }
}

/**
 * The world behind a screen, from the colour script. Layers slide by distance when the phone tilts and drift slowly on their own.
 * @param dim how far to darken it so text on top stays easy to read
 */
@Composable
fun Backdrop(m: Mood, modifier: Modifier = Modifier, dim: Float = 0f, scenery: Boolean = true) {
    val fx = LocalEffects.current
    val tilt = rememberTilt()
    val motes = remember(m) { Particles(70, Random(3)) }
    val time = rememberFrames { t, dt ->
        val wind = Wind.at(t) * m.wind
        if (Random.nextFloat() < dt * 9) motes.emit(1, Speck.MOTE, Random.nextFloat() * 1.1f - 0.1f, 0.25f + Random.nextFloat() * 0.75f, 0, 0.02f, 0.0032f, 8f)
        motes.step(dt, 0f, wind * 0.10f)
    }
    val sky = remember { if (Build.VERSION.SDK_INT >= 33) LightShader(SKY, true) else null }
    val rays = remember { if (Build.VERSION.SDK_INT >= 33) LightShader(RAYS, false) else null }
    val world = remember { arrayOfNulls<World>(1) }

    Box(modifier.clipToBounds()) {
        Canvas(Modifier.fillMaxSize()) {
            val t = time.floatValue
            val w = world[0]?.takeIf { it.w == size.width && it.h == size.height && it.m === m } ?: World(size.width, size.height, m).also { world[0] = it }
            val sway = sin(t * 0.11f) * 0.35f + tilt.x
            fun slide(near: Float) = Offset(-sway * near * size.width * 0.045f, -tilt.y * near * size.height * 0.03f)
            val sun = Offset(m.sunX * size.width, m.sunY * size.height) + slide(0.05f)
            if (fx.level >= 2 && sky != null && Build.VERSION.SDK_INT >= 33) sky.draw(this, m, t, sun)
            else {
                drawRect(w.sky)
                glowAt(w.light, sun, size.height * 0.7f, 0.55f * m.glow)
            }
            if (scenery) w.layers.forEach { l -> translate(slide(1 - l.far).x, slide(1 - l.far).y) { layer(w, l, m, t) } }
            if (scenery && m.skyline != Skyline.NONE) flood(w, m, t, slide(0.66f))
            // A floor running to the horizon needs a horizon. Seen from above there is none.
            if (m.skyline != Skyline.NONE || Themes.now.motif == Motif.PAPER || Themes.now.motif == Motif.FOG) motif(Themes.now.motif, m, t)
            if (fx.level >= 2 && rays != null && Build.VERSION.SDK_INT >= 33) rays.draw(this, m, t, sun)
            for (i in 0 until motes.max) if (motes.left[i] > 0) {
                val a = (motes.left[i] / motes.life[i]).let { sin(it * PI.toFloat()) } * 0.5f
                drawCircle(m.light.copy(alpha = a), motes.size[i] * size.height, Offset(motes.x[i] * size.width, motes.y[i] * size.height) + slide(1.6f))
            }
            if (dim > 0) drawRect(m.dark.copy(alpha = dim))
        }
    }
}

private fun DrawScope.layer(w: World, l: Layer, m: Mood, t: Float) {
    val base = l.base
    drawPath(l.path, l.brush ?: return)
    if (l.far in 0.5f..0.7f) l.lights.forEachIndexed { i, o -> drawCircle(m.light.copy(alpha = 0.55f + 0.25f * sin(t * 1.3f + i * 2.4f)), size.height * 0.0034f, o) }
    if (l.poles.isEmpty()) return
    if (l.far > 0.5f) l.poles.forEachIndexed { i, o ->                             // wind turbines, turning with the wind
        drawLine(base, o, Offset(o.x, size.height), size.height * 0.008f)
        val spin = t * (1.4f + i * 0.13f)
        for (k in 0..2) { val a = spin + k * 2.094f; drawLine(base, o, Offset(o.x + cos(a) * size.height * 0.11f, o.y + sin(a) * size.height * 0.11f), size.height * 0.006f) }
    } else l.poles.forEachIndexed { i, o -> flag(o, t, m, base, if (i % 2 == 0) Ink.red else Ink.bone) }
}

/** A flag whose every point feels the wind a little later than the one before it. */
private fun DrawScope.flag(foot: Offset, t: Float, m: Mood, pole: Color, cloth: Color) {
    val u = size.height * 0.01f
    val top = foot.y - u * 13
    drawLine(pole, foot, Offset(foot.x, top), u * 0.6f)
    val n = 8
    val at = foot.x / size.width * 2
    val pull = (Wind.at(t, at) * m.wind).coerceIn(0f, 1.6f)
    val len = u * 12
    val pts = (0..n).map { k ->
        val f = k / n.toFloat()
        val wave = sin(f * 7f - t * (5f + 3f * pull) + at * 3) * u * 1.3f * f * (0.35f + 0.65f * pull.coerceAtMost(1f))
        Offset(foot.x + len * f * (0.55f + 0.45f * pull.coerceAtMost(1f)), top + wave + u * 5.5f * f * (1 - pull.coerceAtMost(1f)))
    }
    val p = Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) }; pts.reversed().forEach { lineTo(it.x, it.y + u * 5) }; close() }
    drawPath(p, lerp(cloth, m.haze, 0.42f))
}

/** Cones of light under the floodlight towers, thicker where the haze is. */
private fun DrawScope.flood(w: World, m: Mood, t: Float, shift: Offset) {
    val tops = w.layers.getOrNull(3)?.lights ?: return
    tops.forEachIndexed { i, o0 ->
        val o = o0 + shift
        withTransform({ translate(o.x, o.y); rotate(sin(t * 0.23f + i * 2f) * 6f, Offset.Zero) }) { drawPath(w.cone, w.coneLight, blendMode = BlendMode.Plus) }
        for (k in -2..2) drawCircle(m.light, size.height * 0.0085f, Offset(o.x + k * size.height * 0.022f, o.y))
        glowAt(w.light, o, size.height * 0.12f, 0.5f, BlendMode.Plus)
    }
}

/** All particles of one system. Positions are pixels; [at] places them. */
fun DrawScope.specks(p: Particles, glowing: Boolean, scale: Float = 1f, at: (Float, Float) -> Offset = { x, y -> Offset(x, y) }) {
    for (i in 0 until p.max) {
        if (p.left[i] <= 0) continue
        val k = p.kind[i]
        if ((k == Speck.SPARK || k == Speck.MOTE) != glowing) continue
        val age = 1 - p.left[i] / p.life[i]
        val o = at(p.x[i], p.y[i])
        val c = Color(0xFF000000 or p.colour[i].toLong().and(0xFFFFFF))
        val r = p.size[i] * scale
        when (k) {
            Speck.SPARK -> { val tail = at(p.x[i] - p.vx[i] * 0.045f, p.y[i] - p.vy[i] * 0.045f); drawLine(c.copy(alpha = 1 - age * age), tail, o, r * (1 - age * 0.6f)) }
            Speck.SMOKE -> drawCircle(c.copy(alpha = 0.34f * (1 - age)), r * (1 + age * 3.2f), o)
            Speck.DUST -> drawCircle(c.copy(alpha = 0.30f * (1 - age)), r * (1 + age * 1.6f), o)
            Speck.MOTE -> drawCircle(c.copy(alpha = sin(age * PI.toFloat())), r, o)
            Speck.PAPER -> { val turn = cos(p.spin[i] * 2); drawRect(c.copy(alpha = (p.left[i] * 2).coerceAtMost(1f)), Offset(o.x - r, o.y - r * turn / 2), Size(r * 2, (r * turn).let { if (kotlin.math.abs(it) < 1f) 1f else it })) }
        }
    }
}
