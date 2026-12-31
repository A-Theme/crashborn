package com.trackrivals.sound

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.SoundPool
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import com.trackrivals.debug.Trace
import com.trackrivals.game.Cue
import com.trackrivals.game.DerbyRule
import com.trackrivals.game.GameView
import com.trackrivals.game.Hub
import com.trackrivals.game.Item
import com.trackrivals.game.Mode
import com.trackrivals.game.Phase
import com.trackrivals.game.Role
import com.trackrivals.game.voiceKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.android.asCoroutineDispatcher
import kotlinx.coroutines.launch

/** Which file belongs to what. The files are made by tools/make_sounds.py and tools/make_music.py. */
object Names {
    val STYLES = linkedMapOf("metal" to "Metal", "rock" to "Rock", "jazz" to "Jazz", "classical" to "Classical", "hiphop" to "Hip-hop", "ska" to "Ska, reggae",
        "lofi" to "Lo-fi", "dubstep" to "Dubstep", "house" to "Hard house", "dnb" to "Drum and bass")
    val LEVELS = listOf(0 to "Off", 1 to "Low", 2 to "Normal", 3 to "Loud")
    fun loud(level: Int) = when (level) { 0 -> 0f; 1 -> 0.45f; 2 -> 0.8f; else -> 1f }
    fun shot(i: Item?) = when { i == null -> "shot_short"; i.starter -> "shot_starter"; i.kind == "long_range" -> "shot_long"; i.kind == "snare" -> "mine_laid"; i.kind == "ram" -> "mine_hit"; else -> "shot_short" }
    fun held(i: Item) = "hold_" + when (i.kind) { "medium_range" -> "medium"; "reverse", DerbyRule.TURN -> "brake"; DerbyRule.RAM -> "boost"; "shield", "boost", "tractor", "scrambler", "brake" -> i.kind; else -> "medium" }
    fun once(c: Cue, i: Item?): String? = when (c) {
        Cue.COUNT -> "count"; Cue.GO -> "go"; Cue.SHOT -> shot(i); Cue.FIRED -> if (i?.kind == "long_range") "fired_long" else "fired_area"
        Cue.MINE_LAID -> "mine_laid"; Cue.MINE_HIT -> "mine_hit"; Cue.HIT -> "hit"; Cue.CRASH -> "crash"; Cue.KNOCKOUT -> "knockout"; Cue.STRIP -> "strip"
        Cue.LAP -> "lap"; Cue.LAST_LAP -> "last_lap"; Cue.NOT_READY -> "not_ready"; Cue.OFF_TRACK -> "off_track"; Cue.BACK_IN -> "back_in"; Cue.WON -> "won"; Cue.LOST -> "lost"
        Cue.HOLD, Cue.LET_GO, Cue.CHARGE -> null
    }
    fun engine(model: String) = when (model) { "car_truck" -> "engine_truck"; "car_muscle" -> "engine_muscle"; else -> "engine_other" }
    fun music(v: GameView, style: String): String? = when (v.phase) {
        Phase.SCANNING -> null
        Phase.COUNTDOWN, Phase.RUNNING -> tune(style, if (v.setup?.mode == Mode.RACE) "race" else "battle")
        else -> tune(style, "menu")
    }
    fun tune(style: String, where: String) = "music_${style}_$where"
}

/** Plays what the game reports. Everything here runs on its own thread, so a slow speaker can never hold up a car. */
object Ears {
    private const val TAG = "TR/SOUND"
    private val thread = HandlerThread("sound").apply { start() }
    private val h = Handler(thread.looper)
    private lateinit var app: Context
    private lateinit var pool: SoundPool
    private val ids = HashMap<String, Int>()
    private val ready = HashSet<Int>()
    /** A loop that is playing: for which car, which item, and since when. */
    private class Loop(val stream: Int, val at: Long)
    private val loops = HashMap<Pair<String, String>, Loop>()
    private class Motor(val stream: Int) { var rate = 0.7f }
    private val motors = HashMap<String, Motor>()
    private var tune: AudioTrack? = null
    private var tuneName: String? = null
    /** Whoever is speaking, and what. Only one at a time. */
    private var mouth: MediaPlayer? = null
    private var line: List<Pair<String, String>>? = null
    private var turn = 0
    private const val BREATH_MS = 350L
    private var awake = false
    /** The player listens to something of their own. The game's music then stays off. */
    private var theirs = false
    private val set get() = Hub.settings.value
    private val sounds get() = awake && set.sounds > 0
    /** The cars that people drive: close to your ear, while the others are across the table. */
    @Volatile private var mine = emptySet<String>()

    private fun post(f: () -> Unit) { h.post { try { f() } catch (e: Exception) { Trace.w(TAG, "event=sound_error", e) } } }

    fun start(c: Context) {
        app = c.applicationContext
        post {
            pool = SoundPool.Builder().setMaxStreams(14).setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build()
            pool.setOnLoadCompleteListener { _, id, status -> post { if (status == 0) { if (ids.containsValue(id)) ready.add(id) } else Trace.w(TAG, "event=sound_unreadable id=$id"); if (ready.size == ids.size) { if (!heard) { heard = true; play("fired_long") }; Trace.i(TAG, "event=sounds_ready count=${ready.size}") } } }
            dress(set.theme)
        }
        Hub.ears = { cue, car, _, item -> post { hear(cue, car, item) } }
        val scope = CoroutineScope(h.asCoroutineDispatcher())
        scope.launch { Hub.view.collect { v -> follow(v) } }
        scope.launch { Hub.settings.collect { dress(it.theme); if (it.sounds == 0) silence(); if (it.voices == 0) quiet(); music(Hub.view.value); level() } }
        scope.launch { var last = Hub.progress.value.coins; Hub.progress.collect { if (it.coins < last) play("coin"); last = it.coins } }
        scope.launch { Hub.award.collect { a -> if (a != null) { h.postDelayed({ if (sounds) { if (a.goals.isNotEmpty() || a.prize != null) play("coin"); if (a.levelNow > a.levelBefore) play("level", 0.8f) } }, 1_900) } } }
    }

    /** Loads the effects of a theme. What a theme does not bring itself, it takes from the first one. */
    private fun dress(theme: String) {
        if (theme == dressed || !::pool.isInitialized) return
        val changed = dressed != null
        silence(); ids.values.forEach { pool.unload(it) }; ids.clear(); ready.clear(); dressed = theme; heard = !changed
        val own = app.assets.list("sounds/$theme").orEmpty()
        for (f in app.assets.list("sounds").orEmpty()) if (f.endsWith(".wav") && !f.startsWith("music_"))
            app.assets.openFd(if (f in own) "sounds/$theme/$f" else "sounds/$f").use { ids[f.substringBeforeLast('.')] = pool.load(it, 1) }
        Trace.i(TAG, "event=theme name=$theme own=${own.size}")
    }
    private var dressed: String? = null
    /** Whether the player has heard a taste of the theme they just chose. */
    private var heard = true

    /** Called when the game comes to the front and when it leaves. */
    fun awake(on: Boolean) = post {
        awake = on
        if (on) { theirs = app.getSystemService(AudioManager::class.java)?.isMusicActive == true; pool.autoResume(); music(Hub.view.value) }
        else { silence(); quiet(); tune?.pause(); pool.autoPause() }
    }

    /** Says lines out loud after a moment, one after the other, as who and text. They cut off what was said before, because nobody waits for the other to finish in a race. */
    fun say(lines: List<Pair<String, String>>, after: Long = 0) = post {
        // What has not been recorded is only on the screen.
        val known = lines.filter { voiceKey(it.first, it.second) in Hub.spec.spoken }
        if (known.isNotEmpty()) { quiet(); line = lines; soon(known, 0, after) }
    }

    /** Stops these lines, but not what came after them. */
    fun hush(lines: List<Pair<String, String>>) = post { if (line == lines) quiet() }

    private fun soon(lines: List<Pair<String, String>>, n: Int, after: Long) {
        val mine = turn
        h.postDelayed({ try { if (turn == mine) talk(lines, n) } catch (e: Exception) { quiet(); Trace.w(TAG, "event=voice_error who=${lines[n].first} line=${voiceKey(lines[n].first, lines[n].second)}", e) } }, after)
    }

    private fun talk(lines: List<Pair<String, String>>, n: Int) {
        if (!awake || set.voices == 0) return
        val who = lines[n].first
        val k = voiceKey(who, lines[n].second)
        val p = MediaPlayer()
        mouth = p
        p.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
        app.assets.openFd("voices/$k.ogg").use { p.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
        // Between two lines the music stays low.
        p.setOnCompletionListener { if (mouth === p) { if (n < lines.lastIndex) { p.release(); mouth = null; soon(lines, n + 1, BREATH_MS) } else quiet() } }
        p.setOnErrorListener { _, what, extra -> Trace.w(TAG, "event=voice_error who=$who line=$k what=$what extra=$extra"); if (mouth === p) quiet(); true }
        Names.loud(set.voices).let { p.setVolume(it, it) }
        p.prepare(); p.start(); level()
        Trace.i(TAG, "event=voice who=$who line=$k ms=${p.duration}")
    }

    /** Lets the player hear what they just chose. */
    fun sample(voice: Boolean) { h.postDelayed({ try { if (!voice) play("shot_short") else Hub.spec.voices.entries.toList().let { all -> all[tried++ % all.size] }.let { (who, v) -> v.any("passes_you", tried)?.let { say(listOf(who to it)) } } } catch (e: Exception) { Trace.w(TAG, "event=sound_error", e) } }, 200) }
    private var tried = 0

    private fun quiet() { turn++; line = null; mouth?.release(); mouth = null; level() }

    /** The music steps back while somebody speaks. */
    private fun level() { tune?.setVolume((if (tuneName?.endsWith("menu") == true) 0.36f else 0.32f) * Names.loud(set.music) * if (mouth != null) 0.4f else 1f) }

    private fun play(name: String, volume: Float = 1f, loop: Boolean = false, rate: Float = 1f): Int {
        val id = ids[name] ?: return 0
        val v = volume * Names.loud(set.sounds)
        return if (sounds && id in ready) pool.play(id, v, v, if (loop) 2 else 1, if (loop) -1 else 0, rate) else 0
    }

    private fun hear(cue: Cue, car: String, item: Item?) {
        val volume = if (car in mine || mine.isEmpty()) 1f else 0.45f
        val key = car to (item?.id ?: "")
        when (cue) {
            Cue.HOLD, Cue.CHARGE -> { drop(key); play(if (cue == Cue.CHARGE) "charge" else Names.held(item ?: return), volume * 0.7f, loop = cue == Cue.HOLD).let { if (it != 0) loops[key] = Loop(it, SystemClock.elapsedRealtime()) } }
            Cue.LET_GO -> drop(key)
            else -> {
                if (cue == Cue.FIRED || cue == Cue.MINE_LAID) drop(key)
                // Laps of the others are their business.
                if ((cue == Cue.LAP || cue == Cue.LAST_LAP) && volume < 1f) return
                Names.once(cue, item)?.let { play(it, volume) }
            }
        }
    }

    private fun drop(key: Pair<String, String>) { loops.remove(key)?.let { pool.stop(it.stream) } }
    private fun silence() { loops.keys.toList().forEach { drop(it) }; motors.values.forEach { pool.stop(it.stream) }; motors.clear() }

    /** Keeps loops and engines in step with what the cars really do. */
    private fun follow(v: GameView) {
        if (!::pool.isInitialized) return
        mine = v.cars.filter { it.role.person }.map { it.id }.toSet()
        music(v)
        val racing = v.phase == Phase.COUNTDOWN || v.phase == Phase.RUNNING
        if (!racing || !sounds) { if (loops.isNotEmpty() || motors.isNotEmpty()) silence(); return }
        val now = SystemClock.elapsedRealtime()
        loops.filter { (k, l) -> now - l.at > 200 && v.cars.none { c -> c.id == k.first && c.items.any { it.item.id == k.second && it.held } } }.keys.forEach { drop(it) }
        for (c in v.cars) if (c.role != Role.OFF) {
            val m = motors[c.id] ?: play(Names.engine(c.model.id), 0.01f, loop = true, rate = 0.7f).let { if (it == 0) return@let null else Motor(it).also { m -> motors[c.id] = m } } ?: continue
            val still = c.lost || c.linkDown
            m.rate += ((if (c.out) 0.5f else 0.7f + 1.1f * (c.speed / 1500f).coerceIn(0f, 1.1f)) - m.rate) * 0.25f
            val loud = (if (c.id in mine) (if (mine.size > 1) 0.26f else 0.34f) else 0.14f) * (if (mouth != null) 0.6f else 1f) * Names.loud(set.sounds) * (if (still) 0f else 0.55f + 0.45f * (m.rate - 0.7f).coerceIn(0f, 1f))
            pool.setRate(m.stream, m.rate.coerceIn(0.5f, 2f)); pool.setVolume(m.stream, loud, loud)
        }
    }

    private fun music(v: GameView) {
        val name = if (awake && set.music > 0 && !theirs) Names.music(v, set.style) else null
        if (name == tuneName) { if (name != null && awake && tune?.playState != AudioTrack.PLAYSTATE_PLAYING) tune?.play(); return }
        tune?.release(); tune = null; tuneName = name
        if (name == null) return
        val b = app.assets.open("sounds/$name.wav").use { it.readBytes() }
        val rate = (b[24].toInt() and 0xff) or (b[25].toInt() and 0xff shl 8)
        val size = b.size - HEADER
        tune = AudioTrack.Builder().setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(size)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()).build().apply {
                write(b, HEADER, size); setLoopPoints(0, size / 2, -1); setVolume(0f)
            }
        level(); tune?.play()
        Trace.i(TAG, "event=music name=$name")
    }

    /** Length of a plain WAV header, as the script writes it. */
    private const val HEADER = 44
}
