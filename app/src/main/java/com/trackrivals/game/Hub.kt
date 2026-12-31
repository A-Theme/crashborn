package com.trackrivals.game

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import com.trackrivals.sound.Names
import com.trackrivals.link.Away
import com.trackrivals.link.BleCar
import com.trackrivals.link.CarEvents
import com.trackrivals.link.CarMsg
import com.trackrivals.link.CarPort
import com.trackrivals.link.CarService
import com.trackrivals.link.Cmd
import com.trackrivals.link.KnownCars
import com.trackrivals.link.LinkState
import com.trackrivals.link.Missing
import com.trackrivals.link.MissingWatch
import com.trackrivals.link.Radio
import com.trackrivals.link.SimCar
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import com.trackrivals.debug.Health
import com.trackrivals.debug.Reading
import com.trackrivals.debug.Trace
import com.trackrivals.debug.chargerLine

data class GarageCar(
    val id: String, val name: String, val model: CarModel, val known: Boolean, val rgb: Int, val role: Role, val link: LinkState, val battery: BatteryView, val simulated: Boolean, val kit: Kit,
    /** Off the charger only: on it, the car repeats an old value. */
    val batteryMv: Int? = null,
    /** It connects but never answers. */
    val silent: Boolean = false,
    /** The phone hears it, but holds as many cars as it can. */
    val waiting: Boolean = false,
    /** Whose seat it took. */
    val swapped: String? = null,
    /** It sits out only because all seats are taken, and could drive. */
    val reserve: Boolean = false,
    /** Its battery is low or worn, and you did not pick it yourself. */
    val tired: Boolean = false,
) {
    val onCharger get() = battery.onCharger
}

/** Who will sit in which car of a quick race. */
fun List<GarageCar>.drivers(picked: List<String>, p: Progress, spec: Spec): Map<String, String> = Guests.seat(picked, lineUp(null).filter { it.role == Role.RIVAL }.map { it.id }, Guests.open(spec, p).map { it.id })

/** What to tell the player if a car that should drive is on the charger. */
fun List<GarageCar>.onCharger(): String? = chargerLine(filter { it.onCharger && it.role != Role.OFF && it.link == LinkState.READY }.map { it.name })

/** The cars that take part: yours and, in a campaign match, only one other. */
fun List<GarageCar>.lineUp(m: Match?, stars: Set<String> = emptySet()): List<GarageCar> {
    val on = filter { it.role != Role.OFF && !(it.silent && it.role == Role.RIVAL) }
    val one = Campaign.against(m ?: return on, filter { (it.role == Role.RIVAL && !it.silent) || it.reserve }, { it.link == LinkState.READY }, { it.model.id }, { it.tired }, stars)
    return filter { it.role == Role.HUMAN || it === one }
}

/**
 * @param practice simulated cars instead of real ones
 * @param lights whether the cars use their lights
 * @param readings show each car's voltage, signal and speed while testing
 * @param sounds how loud, from 0 (off) to 3, and the same for [music] and [voices]
 * @param style which kind of music, one of [com.trackrivals.sound.Names.STYLES]
 * @param theme how it all looks and sounds, one of [com.trackrivals.ui.Themes]
 */
data class Settings(val practice: Boolean = false, val practiceLayout: String = "layout_2", val speedLimit: Double = 0.6, val effects: Int = 0, val readings: Boolean = true, val lights: Boolean = true, val sounds: Int = 2, val music: Int = 2, val voices: Int = 2, val style: String = "rock", val theme: String = "lab")

/** What the debug screen shows. @param saving false if the phone could not store the log */
data class DebugView(val cars: List<Reading> = emptyList(), val lines: List<String> = emptyList(), val saving: Boolean = true)

/** Joins the rules to the cars, a clock and what is saved on the phone. All of it runs on one thread. */
object Hub : CarEvents {
    private const val TAG = "TR/GAME"
    private const val TICK_MS = 50L
    /** Often enough to see a worn battery sag. */
    private const val BATTERY_MS = 5_000L

    private lateinit var app: Context
    private lateinit var prefs: SharedPreferences
    private lateinit var radio: Radio
    /** The cars were let go. One found in the last moment of a search must not bring the others back. */
    private var parted = false
    private val away = Away()
    lateinit var spec: Spec; private set
    private lateinit var engine: Engine
    private val thread = HandlerThread("game").apply { start() }
    private val h = Handler(thread.looper)

    private var sims: List<SimCar> = emptyList()
    private val roles = LinkedHashMap<String, Role>()
    /** Cars you gave a seat or sent to the bench yourself. The game does not overrule that. */
    private val picked = HashSet<String>()
    private val benched = HashSet<String>()
    /** The car that last took another one's seat, and what to say about it. */
    private var swap: Pair<String, String>? = null
    private val volts = HashMap<String, Int>()
    private val batteries = HashMap<String, Battery>()
    private val health = HashMap<String, Health>()
    private var debugAt = 0L
    private var colours: Map<String, Int> = emptyMap()
    private var batteryAskedAt = 0L
    private val currentMatch get() = _match.value
    /** The one car you drive against in this campaign match. It stays the same until the match is over. */
    private var against: String? = null
    private var ended = false

    private val _view = MutableStateFlow(GameView())
    val view: StateFlow<GameView> = _view
    private val _garage = MutableStateFlow<List<GarageCar>>(emptyList())
    val garage: StateFlow<List<GarageCar>> = _garage
    private val _progress = MutableStateFlow(Progress())
    val progress: StateFlow<Progress> = _progress
    private val _settings = MutableStateFlow(Settings())
    val settings: StateFlow<Settings> = _settings
    private val _award = MutableStateFlow<Award?>(null)
    /** What the match that just ended brought. */
    val award: StateFlow<Award?> = _award
    private val _match = MutableStateFlow<Match?>(null)
    /** The campaign match being played, or null in a quick race. */
    val match: StateFlow<Match?> = _match
    lateinit var career: Career; private set
    private val feats = Feats()
    /** The rivals you picked for a quick race, and who sits in which car. */
    private var guests: List<String> = emptyList()
    private var drivers: Map<String, String> = emptyMap()
    private val _quick = MutableStateFlow(Quick())
    /** What you last chose for a quick race. */
    val quick: StateFlow<Quick> = _quick
    /** While two people race: who drives what, whatever the garage says. */
    private var seats: Map<String, Role>? = null
    private var equal = false
    private val _score = MutableStateFlow(Score())
    /** How often you have beaten the person who drives with you, and they you. */
    val score: StateFlow<Score> = _score
    private val _fresh = MutableStateFlow<Wall?>(null)
    /** The mark you have just earned, while the match still runs. */
    val fresh: StateFlow<Wall?> = _fresh
    private val rng = kotlin.random.Random(System.nanoTime())
    /** Where sounds go. */
    @Volatile var ears: ((Cue, String, String?, Item?) -> Unit)? = null
    private val _searching = MutableStateFlow(false)
    val searching: StateFlow<Boolean> = _searching
    private val _notice = MutableStateFlow<String?>(null)
    /** Something the player must do before cars can be found. */
    val notice: StateFlow<String?> = _notice
    private lateinit var known: KnownCars
    private lateinit var watch: MissingWatch
    private val _missing = MutableStateFlow<Missing?>(null)
    /** Set when a race is short of real cars and searching has not helped. */
    val missing: StateFlow<Missing?> = _missing
    private val _absent = MutableStateFlow<List<String>>(emptyList())
    /** Known cars that the last search did not find, when there are enough others for a race. */
    val absent: StateFlow<List<String>> = _absent
    @Volatile private var searchNo = 0

    private val _debug = MutableStateFlow(DebugView())
    /** Filled in only while something on the screen reads it. */
    val debug: StateFlow<DebugView> = _debug

    private val bus = object : CarBus {
        override fun speed(car: String, mm: Int, accel: Int) { healthOf(car).asked(mm); batteryOf(car).asked(mm, now()); port(car)?.send("speed", Cmd.speed(mm, accel)) }
        override fun lane(car: String, offsetMm: Float) { port(car)?.send("lane", Cmd.changeLane(offsetMm, 300, 1500)) }
        override fun calibrate(car: String) { port(car)?.send("offset", Cmd.setOffset(0f)) }
        override fun lights(car: String, fx: LightFx, rgb: Int) { port(car)?.send("lights", Lights.top(fx, rgb)) }
        override fun lamps(car: String, fx: LampFx) { port(car)?.send("lamps", Lights.lamps(fx)) }
        override fun log(line: String) { Trace.i(TAG, line) }
        override fun turnRound(car: String) { port(car)?.send("turn", Cmd.turnRound()) }
        override fun cue(what: Cue, car: String, by: String?, item: Item?) { feats.cue(what, car, by, now()); ears?.invoke(what, car, by, item) }
    }

    /** One bad message or unexpected state must never close the game in the middle of a match. */
    private inline fun safely(what: String, f: () -> Unit) { try { f() } catch (e: Exception) { Trace.e(TAG, "event=error in=$what", e) } }
    private fun post(what: String, f: () -> Unit) { h.post { safely(what, f) } }

    private fun now() = SystemClock.elapsedRealtime()
    private fun ports(): List<CarPort> = if (_settings.value.practice) sims else radio.cars.values.sortedBy { it.id }
    private fun healthOf(id: String) = health.getOrPut(id) { Health(id) }
    private fun batteryOf(id: String) = batteries.getOrPut(id) { Battery(prefs.getString("battery:$id", null)) }
    /** Linked is not enough: a car can link and then never say a word. */
    private fun here(p: CarPort) = p.state == LinkState.READY && healthOf(p.id).answered
    private fun port(id: String) = ports().firstOrNull { it.id == id }

    fun init(c: Context) {
        app = c.applicationContext
        prefs = app.getSharedPreferences("trackrivals", Context.MODE_PRIVATE)
        spec = Spec { name -> app.assets.open(name).bufferedReader().use { it.readText() } }
        colours = loadColours()
        engine = Engine(bus, spec)
        career = Career(spec)
        known = KnownCars(prefs.getString("known_cars", null))
        watch = MissingWatch(known)
        radio = Radio(app, this) { post("found") { connectFound(); roster() } }
        _settings.value = Settings(prefs.getBoolean("practice", false), prefs.getString("practice_layout", null)?.takeIf { id -> spec.shapes.any { it.id == id } } ?: "layout_2", prefs.getFloat("speed_limit", 0.6f).toDouble().coerceIn(0.4, 1.0), prefs.getInt("effects", 0), prefs.getBoolean("readings", true), prefs.getBoolean("lights", true), volume("sounds", "sounds"), volume("music", "sounds", "music"), volume("voices", "sounds"), prefs.getString("music_style", null)?.takeIf { it in Names.STYLES } ?: "rock", prefs.getString("theme", null) ?: "lab")
        engine.lightsOn = _settings.value.lights
        _progress.value = loadProgress()
        _quick.value = Quick.load(prefs.getString("quick", null))
        _score.value = Score.load(prefs.getString("score", null))
        post("start") { world() }
        h.post(object : Runnable {
            private var last = now()
            override fun run() {
                val t = now()
                if (t - last > 400) Trace.i(TAG, "event=slow_tick ms=${t - last}")
                safely("tick") {
                    sims.forEach { it.step((t - last).coerceIn(0, 500)) }
                    engine.tick(t)
                    askBattery(t)
                    rest(t)
                    publish(t)
                    if (t - debugAt >= 250 && _debug.subscriptionCount.value > 0) { debugAt = t; _debug.value = DebugView(ports().map { healthOf(it.id).reading(t) }, Trace.recent(), Trace.saving) }
                }
                last = t
                h.postDelayed(this, TICK_MS)
            }
        })
    }

    private fun loadColours(): Map<String, Int> = try {
        val a = JSONObject(app.assets.open("car_art.json").bufferedReader().use { it.readText() }).getJSONArray("cars")
        (0 until a.length()).map { a.getJSONObject(it) }.associate { o ->
            fun colour(name: String) = Color.parseColor(o.getString(name)) and 0xffffff
            // Dark paint makes a dark light. The two cars without any bright paint have a colour of their own.
            o.getString("id") to if (o.has("light_colour")) colour("light_colour") else Lights.colourOf(colour("main_colour"), colour("accent_colour"))
        }
    } catch (e: Exception) { Trace.w(TAG, "event=no_car_colours", e); emptyMap() }

    // ---- cars ----

    /** Switches between simulated and real cars, each with their own track. */
    private fun world() {
        engine.stop(now())
        val s = _settings.value
        var ready: Track? = null
        roles.clear(); picked.clear(); benched.clear()
        health.clear()
        watch.reset()
        Trace.i(TAG, "event=world practice=${s.practice} layout=${s.practiceLayout}")
        if (s.practice) {
            radio.cars.values.forEach { if (it.wanted) it.disconnect() }
            CarService.stop(app)
            val t = spec.shapes.first { it.id == s.practiceLayout }.let { SimCar.trackFor(it.shape, strip = true, it.strip) }
            sims = PRACTICE_CARS.mapIndexed { i, model -> SimCar("sim${i + 1}", model, t, t.size - 2 + i % 2, this) }
            sims.forEach { it.connect() }
            ready = t                                                       // the game built this track itself, so there is nothing to learn
        } else {
            sims = emptyList()
            connectFound()
        }
        engine.setTrack(loadTrack() ?: ready)
        roster()
    }

    private fun connectFound() { if (!_settings.value.practice && !parted) radio.cars.values.filter { !it.wanted }.take((Seats.LINKS - radio.cars.values.count { it.wanted }).coerceAtLeast(0)).forEach { it.connect() } }

    /** Fills empty seats: the first car is yours, the next three are rivals. A choice made in the garage stays. */
    private fun roster() {
        val all = ports()
        val mine = prefs.getString("my_car", null)
        all.forEach { Seats.join(roles, it.id) }
        if (all.isNotEmpty() && all.none { roles[it.id] == Role.HUMAN }) roles[(all.firstOrNull { it.id == mine } ?: all.first()).id] = Role.HUMAN
        engine.setRoster(all.map { p ->
            val m = spec.car(p.model)
            // A car that never answers cannot race. It gets its place back at the next start after it has answered.
            val role = roleOf(p).let { if (it == Role.RIVAL && !p.simulated && healthOf(p.id).silent(now())) Role.OFF else it }
            Entry(p.id, nameOf(p), m, colours[m.id] ?: DEFAULT_RGB, if (against != null && role == Role.RIVAL && p.id != against) Role.OFF else role, kitFor(p, m), drivers[p.id])
        })
        all.forEach { engine.onLink(it.id, here(it), now()) }
    }

    private fun roleOf(p: CarPort) = seats?.let { it[p.id] ?: Role.OFF } ?: if (isRival(p)) Role.RIVAL else roles[p.id] ?: Role.OFF

    /** In a campaign match the rival may take a car that would otherwise sit out. The car you drive is always yours. */
    private fun isRival(p: CarPort) = roles[p.id] == Role.RIVAL || (p.id == against && roles[p.id] != Role.HUMAN)

    private fun kitFor(p: CarPort, m: CarModel): Kit {
        val match = currentMatch
        if (seats != null && equal) return spec.startKit(m)
        if (seats?.let { it[p.id] == Role.RIVAL } ?: isRival(p)) return if (match != null) spec.rivalKit(match.loadout, m, match.carLevel) else spec.rivalKit("loadout_battle_aggressive_t$quickTier", m, QUICK_LEVEL.getValue(quickTier))
        return myKit(m)
    }

    /**
     * Stars and coins, then the cars. Version 0.2 let you pick any level 1 item for free, for each car by its own id: what you had
     * picked there stays yours.
     */
    private fun loadProgress(): Progress {
        val stars = prefs.getStringSet("stars", emptySet())!!.toSet(); val coins = prefs.getInt("coins", 0)
        val saved = prefs.getString("career", null)
        if (saved != null) { Career.load(stars, coins, saved)?.let { return it }; Trace.w(TAG, "event=career_unreadable") }
        return Career.fromOldChoices(spec, Progress(stars, coins), prefs.all.filterKeys { it.startsWith("weapon:") || it.startsWith("gadget:") }.values.mapNotNull { it as? String })
    }

    private fun keep(p: Progress) {
        _progress.value = p
        prefs.edit().putStringSet("stars", p.stars).putInt("coins", p.coins).putString("career", Career.save(p)).apply()
    }

    private fun myKit(m: CarModel) = career.kit(m, _progress.value.car(m.id))

    private fun rivalCar(m: Match): String? = garageNow(now()).lineUp(m, _progress.value.stars).firstOrNull { it.role != Role.HUMAN }?.id

    private fun nameOf(p: CarPort): String = nameOf(p.id, p.model)
    private fun nameOf(id: String, model: Int?): String = prefs.getString("name:$id", null)?.takeIf { it.isNotBlank() }
        ?: spec.suggestedNames[spec.car(model).id] ?: "Car ${id.removePrefix("sim").uppercase()}"

    private var quickTier = 1

    /** Waits its turn behind [set], or a switch to real cars could still look like practice here and skip the search. */
    fun search() = post("search") {
        if (_settings.value.practice) return@post
        val no = ++searchNo
        // After the cars were let go they are known but not wanted, and a search only tells about new ones.
        parted = false
        connectFound()
        _notice.value = radio.search(SEARCH_MS)
        if (_notice.value != null) { Trace.w(TAG, "event=search_refused no=$no why='${_notice.value}'"); return@post }
        _searching.value = true
        watch.searched()
        Trace.i(TAG, "event=search_start no=$no connected=${connected()} known=${known.ids}")
        h.postDelayed({
            if (no == searchNo) safely("search") {                          // otherwise a newer search is still running
                _searching.value = false
                Trace.i(TAG, "event=search_end no=$no heard=${radio.heard} connected=${connected()} absent=${known.absent(connected())}")
            }
        }, SEARCH_MS)
    }

    /** The player swiped the game away: stops the cars and says goodbye to each of them. */
    fun letGo() = post("let_go") {
        Trace.i(TAG, "event=swiped_away connected=${if (_settings.value.practice) emptySet() else connected()}")
        engine.stop(now())
        part()
    }

    /** Nobody has played for a while and the game is not on the screen: the cars may sleep. Leaving has already stopped them. */
    private fun rest(t: Long) {
        if (!away.rest(t, !_settings.value.practice && radio.cars.values.any { it.wanted })) return
        Trace.i(TAG, "event=resting connected=${connected()} called=${radio.cars.values.filter { it.wanted }.map { it.id }}")
        part()
        watch.reset()                                                       // nobody is missing: they were sent away
    }

    /** Says goodbye to every car and then ends the service that keeps the game awake. */
    private fun part() {
        parted = true
        searchNo++; _searching.value = false; radio.quiet()
        radio.cars.values.forEach { if (it.wanted) it.disconnect() }
        Handler(Looper.getMainLooper()).post { CarService.stopAfterCars(app) }
    }

    /** The game is on the screen again. */
    fun back() = post("back") {
        if (!away.back() || !parted) return@post
        Trace.i(TAG, "event=back_from_rest")
        watch.reset()                                                       // the cars get their full time before one counts as missing
        search()
    }

    /** False in a game that Android closed in the background and has just started again: nobody has called the cars yet. */
    val searched get() = searchNo > 0

    fun realCars(): Collection<CarPort> = radio.cars.values

    private fun connected(): Set<String> = ports().filter { here(it) }.map { it.id }.toSet()

    /** Remembers which real cars have been here, for the story. */
    private fun welcome() {
        if (_settings.value.practice) return
        val new = ports().filter { !it.simulated && it.model != null && here(it) }.map { spec.car(it.model).id }.distinct() - _progress.value.here.toSet()
        if (new.isNotEmpty()) { Trace.i(TAG, "event=first_time_here cars=$new"); keep(_progress.value.let { it.copy(here = it.here + new) }) }
    }

    private fun lookForMissing(t: Long) {
        val ready = connected()
        val names = { ids: List<String> -> ids.map { nameOf(it, port(it)?.model ?: known.model(it)) } }
        val silent = if (_settings.value.practice) emptyList() else ports().filter { healthOf(it.id).silent(t) }.map { it.id }
        val short = if (_settings.value.practice) null else watch.look(ready, t)
        val now = if (silent.isNotEmpty()) Missing(names(silent), ready.size, silent = true) else short?.let { Missing(names(it), ready.size) }
        _absent.value = if (_settings.value.practice || _searching.value || searchNo == 0 || now != null || ready.size < KnownCars.SEATS) emptyList() else names(known.absent(ready))
        if (now != _missing.value) { _missing.value = now; Trace.i(TAG, if (now == null) "event=nothing_missing" else "event=missing title='${now.title}' connected=$ready") }
    }

    private fun tired(p: CarPort) = !p.simulated && p.id !in picked && batteryOf(p.id).view(now()).let { it.low || it.worn }
    private fun reserve(p: CarPort) = roles[p.id] == Role.OFF && p.id !in benched && here(p) && !healthOf(p.id).silent(now()) && !batteryOf(p.id).view(now()).onCharger

    /** Before a race: a car that is switched off or worn out gives its seat to a good one that would only watch. */
    private fun fillSeats() {
        if (_settings.value.practice) return
        fun of(id: String) = port(id)
        val moves = Seats.fill(roles, ports().map { it.id }, { id -> of(id)?.let { here(it) && !healthOf(id).silent(now()) } == true }, { id -> of(id)?.let { reserve(it) } == true }, { id -> of(id)?.let { tired(it) } == true })
        moves.forEach { Trace.i(TAG, "event=seat_taken car=${it.car} instead=${it.instead}") }
        moves.lastOrNull { it.instead != null }?.let { m ->
            val out = m.instead!!; val p = of(out)
            swap = m.car to "${nameOf(out, p?.model ?: known.model(out))} ${if (p != null && here(p)) "has a weak battery" else "is not here"}, so ${nameOf(m.car, of(m.car)?.model)} drives instead."
        }
    }

    /** The page before the start is open: it should show who really drives. */
    fun prepare() = post("prepare") { fillSeats(); roster() }

    fun setRole(id: String, role: Role) = post("role") {
        if (role == Role.OFF) { benched.add(id); picked.remove(id) } else { picked.add(id); benched.remove(id) }
        if (role == Role.HUMAN) prefs.edit().putString("my_car", id).apply()
        val out = Seats.take(roles, id, role) { o -> port(o)?.let { here(it) } == true }
        swap = out?.let { o -> id to "${Seats.RACERS} cars can race, so ${nameOf(o, port(o)?.model)} sits out now." }
        Trace.i(TAG, "event=role car=$id role=$role sits_out=$out")
        seats = null
        roster()
    }

    fun rename(id: String, name: String) = post("rename") { prefs.edit().putString("name:$id", name.trim().take(18)).apply(); roster() }
    private fun workshop(what: String, m: CarModel, thing: String, f: (Progress) -> Progress) = post(what) {
        val before = _progress.value
        val after = f(before)
        Trace.i(TAG, "event=$what car=${m.id} thing=$thing coins=${before.coins}->${after.coins} changed=${after != before}")
        if (after != before) { keep(after); roster() }
    }
    fun buy(m: CarModel, id: String) = workshop("buy", m, id) { career.buy(m, it, id) }
    fun fit(m: CarModel, id: String) = workshop("fit", m, id) { it.with(m.id, career.fit(m, it.car(m.id), id)) }
    fun remove(m: CarModel, id: String) = workshop("remove", m, id) { it.with(m.id, career.remove(m, it.car(m.id), id)) }

    /** Blinks one car's lights so you can see which one it is. */
    fun blink(id: String) = post("blink") {
        val p = port(id) ?: return@post
        p.send("lights", Lights.top(LightFx.HIT, 0)); p.send("lamps", Lights.lamps(LampFx.WIN))
        h.postDelayed({ safely("blink") {
            p.send("lights", Lights.top(if (_settings.value.lights) LightFx.TEAM else LightFx.DARK, colours[spec.car(p.model).id] ?: DEFAULT_RGB)); p.send("lamps", Lights.lamps(LampFx.OFF))
        } }, 2500)
    }

    // ---- settings and saving ----

    /** Up to 0.4.2 sound and music could only be on or off. Whoever switched them off then finds them off now. */
    private fun volume(of: String, vararg before: String) = prefs.getInt("volume_$of", if (before.all { prefs.getBoolean(it, true) }) 2 else 0).coerceIn(0, 3)

    fun set(s: Settings) = post("settings") {
        val old = _settings.value
        _settings.value = s
        prefs.edit().putBoolean("practice", s.practice).putString("practice_layout", s.practiceLayout).putFloat("speed_limit", s.speedLimit.toFloat()).putInt("effects", s.effects).putBoolean("readings", s.readings).putBoolean("lights", s.lights).putInt("volume_sounds", s.sounds).putInt("volume_music", s.music).putInt("volume_voices", s.voices).putString("music_style", s.style).putString("theme", s.theme).apply()
        engine.lightsOn = s.lights
        Trace.i(TAG, "event=settings $s")
        if (s.practice != old.practice || (s.practice && s.practiceLayout != old.practiceLayout)) world()
    }

    private fun trackKey() = _settings.value.let { if (it.practice) "track_sim_${it.practiceLayout}" else "track" }

    private fun saveTrack(t: Track) = prefs.edit().putString(trackKey(), JSONArray(t.pieces.map { JSONArray(listOf(it.id, if (it.reversed) 1 else 0, it.turn)) }).toString()).apply()

    private fun loadTrack(): Track? = prefs.getString(trackKey(), null)?.let { s ->
        try { JSONArray(s).let { a -> Track((0 until a.length()).map { i -> a.getJSONArray(i).let { Piece(it.getInt(0), it.getInt(1) == 1, it.getInt(2)) } }) } } catch (e: Exception) { null }
    }

    // ---- playing ----

    fun scan() = post("scan") { against = null; seats = null; drivers = emptyMap(); roster(); engine.startScan(now()) }
    fun startMatch(m: Match) = post("match") { if (Campaign.locked(m, _progress.value) == null) { _match.value = m; guests = emptyList(); two = null; begin(Campaign.setup(m, _settings.value.speedLimit, spec.climb)) } }
    /** Keeps what was chosen for a quick race. The screen sees it at once. */
    fun choose(q: Quick) { _quick.value = q; post("choose") { prefs.edit().putString("quick", q.save()).apply() } }
    /** Starts the quick race that was chosen last. */
    fun startQuick() = post("quick") {
        val q = _quick.value
        _match.value = null; two = q.takeIf { it.two }; guests = if (q.alone) emptyList() else q.who; quickTier = q.tier
        begin(Setup(q.mode, q.target, q.tier, _settings.value.speedLimit, Setup.QUICK.getValue(q.tier)))
    }
    private var two: Quick? = null
    fun forgetScore() = post("score") { _score.value = Score(); prefs.edit().remove("score").apply() }
    private fun begin(s: Setup) {
        ended = false; _award.value = null; engine.stop(now()); fillSeats()
        val m = currentMatch
        against = m?.let { rivalCar(it) }
        val here = garageNow(now())
        // If there is no car for the second person, it is a race for one.
        val seated = two?.let { q -> here.seated(q).takeIf { all -> all.any { it.role == Role.FRIEND } } }
        seats = seated?.associate { it.id to it.role }
        equal = two?.equal == true
        drivers = if (m != null) against?.let { mapOf(it to m.rival) } ?: emptyMap() else (seated ?: here).drivers(guests, _progress.value, spec)
        roster()
        if (drivers.isNotEmpty()) Trace.i(TAG, "event=drivers ${drivers.entries.joinToString(" ") { "${it.key}=${it.value}" }}")
        // Side by side, as on a real track.
        sims.forEachIndexed { i, c -> c.putDown(0, Engine.LANES[i % Engine.LANES.size]) }
        feats.start(if (seats != null) null else ports().firstOrNull { roles[it.id] == Role.HUMAN }?.id); _fresh.value = null; engine.start(s, now())
    }
    /** This part of the story has been told. */
    fun told(id: String) = post("told") { if (id !in _progress.value.seen) keep(_progress.value.let { it.copy(seen = it.seen + id) }) }
    /** The player ends the race early. The cars still go back to the starting line. */
    fun stop() = post("stop") { engine.stop(now(), home = true) }
    fun dismiss() = post("dismiss") { engine.dismiss() }
    /** The cars are driving back to the line and should stop where they are. */
    fun stopHoming() = post("stop_homing") { engine.stopHoming(now()) }
    /** @param who which of the people driving, here and below */
    fun throttle(v: Float, who: Role = Role.HUMAN) = post("throttle") { engine.setThrottle(v.toDouble(), who) }
    fun lane(dir: Int, who: Role = Role.HUMAN) = post("lane") { engine.changeLane(dir, now(), who) }
    fun press(slot: Int, who: Role = Role.HUMAN) = post("press") { engine.press(slot, now(), who) }
    fun putBack(id: String) = post("put_back") { engine.putBack(id, now()) }
    fun release(slot: Int, who: Role = Role.HUMAN) = post("release") { engine.release(slot, now(), who) }

    /** Leaving the screen stops the cars: nobody can steer them from another app. */
    fun leave() = post("leave") { away.left(now()); Trace.i(TAG, "event=left_the_screen phase=${engine.currentPhase}"); if (engine.currentPhase != Phase.IDLE && engine.currentPhase != Phase.FINISHED) engine.stop(now()) else engine.stopHoming(now()) }

    /** The player saw something odd: puts a clear line and every reading into the log. */
    fun mark() = post("mark") {
        val t = now()
        val v = _view.value
        Trace.i("MARK", "The player tapped Log it. phase=${v.phase} clock_ms=${v.clockMs} news='${v.news}'")
        ports().forEach { Trace.i("MARK", "${healthOf(it.id).reading(t)}") }
    }

    override fun onLink(car: CarPort, up: Boolean) {
        val why = car.why                                                   // read now: the next attempt changes it
        post("link") {
            val t = now()
            if (up) {
                healthOf(car.id).connected(t); batteryOf(car.id).connected(t)
                car.send("battery", Cmd.battery())
                if (!car.simulated && known.met(car.id, car.model)) prefs.edit().putString("known_cars", known.toString()).apply()
            }
            else { engine.onLink(car.id, false, t); volts.remove(car.id); batteryOf(car.id).gone(t); keepBattery(car); if (car.wanted) Trace.i(TAG, healthOf(car.id).dropped(t, why)) else healthOf(car.id).released() }
        }
    }

    override fun onSignal(car: CarPort, dbm: Int) = post("signal") { healthOf(car.id).signal(dbm) }

    override fun onMessage(car: CarPort, msg: CarMsg) = post("message") {
        val t = now()
        val hp = healthOf(car.id)
        val cell = batteryOf(car.id)
        if (hp.heard(t)) engine.onLink(car.id, true, t)
        when (msg) {
            is CarMsg.Position -> { cell.onTrack(t); hp.position(msg.piece, msg.speedMm); engine.onPosition(car.id, msg.piece, msg.reversed, msg.offsetMm, t) }
            is CarMsg.Transition -> { engine.onOffset(car.id, msg.offsetMm, t); engine.onTransition(car.id, msg.leftCm, msg.rightCm, t) }
            is CarMsg.Offset -> engine.onOffset(car.id, msg.offsetMm, t)
            is CarMsg.Battery -> if (msg.mv in 2500..4600) { volts[car.id] = msg.mv; cell.volts(msg.mv, t); if (!cell.view(t).onCharger) engine.onBattery(car.id, msg.mv); hp.battery(msg.mv, t) } else Trace.w(TAG, "event=odd_battery car=${car.id} mv=${msg.mv}")
            is CarMsg.Status -> { cell.status(msg.onCharger, msg.low, msg.full, t); if (hp.status(msg.onCharger, msg.low, msg.full)) { keepBattery(car); Trace.i(TAG, "event=car_status car=${car.id} on_track=${msg.onTrack} on_charger=${msg.onCharger} low=${msg.low} full=${msg.full} shown='${cell.view(t).told}' note='${cell.view(t).note ?: ""}'") } }
            CarMsg.StripCrossed -> engine.onStrip(car.id, t)
            CarMsg.Delocalized -> engine.onDelocalized(car.id, t)
            is CarMsg.Bad -> { hp.damaged(); Trace.w(TAG, "event=bad_message car=${car.id} why='${msg.why}'") }
            is CarMsg.Other -> Trace.raw(TAG, "event=other_message car=${car.id} id=0x${"%02x".format(msg.id)}")
            CarMsg.Pong, is CarMsg.Version -> Unit
        }
    }

    override fun log(line: String) { Trace.i(TAG, line) }

    /** What the last charges were worth is remembered for each real car. */
    private fun keepBattery(car: CarPort) {
        if (car.simulated) return
        val s = batteryOf(car.id).saved
        if (s != prefs.getString("battery:${car.id}", ",0")) prefs.edit().putString("battery:${car.id}", s).apply()
    }

    private fun askBattery(t: Long) {
        if (t - batteryAskedAt < BATTERY_MS) return
        batteryAskedAt = t
        ports().filter { it.state == LinkState.READY }.forEach { it.send("battery", Cmd.battery()) }
    }

    private var savedTrack: Track? = null

    private fun publish(t: Long) {
        val v = engine.view(t)
        if (v.phase == Phase.IDLE && v.track != null && v.track !== savedTrack) { savedTrack = v.track; saveTrack(v.track) }
        feats.look(v, t)
        if (v.phase == Phase.RUNNING) spec.story.walls.lastOrNull { it.id in feats.sofar && it.id !in _progress.value.marks }?.let { if (it !== _fresh.value) _fresh.value = it }
        if (v.phase == Phase.FINISHED && !ended) {
            ended = true
            val duel = v.result?.duel
            // Two friends race for the score between them. Coins, stars and marks are for the campaign and for races of your own.
            if (duel != null) {
                _score.value = _score.value.after(duel)
                prefs.edit().putString("score", _score.value.toString()).apply()
                Trace.i(TAG, "event=duel winner=${duel.winner} better=${duel.better} score=${_score.value}")
            } else if (v.result != null) {
                val (p, a) = career.after(currentMatch, v.result, _progress.value, rng, feats.done(v.result, v, t))
                keep(p)
                _award.value = a
                Trace.i(TAG, "event=award coins=${a.total} xp=${a.xp} level=${a.levelBefore}->${a.levelNow} goals=${a.goals.map { it.id }} prize=${a.prize?.let { it.item?.id ?: it.upgrade?.id ?: "${it.coins} coins" }} marks=${a.marks.map { it.id }} against=${v.result.beaten.entries.joinToString(",") { "${it.key}:${if (it.value) "beaten" else "lost_to"}" }.ifEmpty { "nobody" }}")
            }
        }
        _view.value = v
        welcome()
        lookForMissing(t)
        _garage.value = garageNow(t)
    }

    private fun garageNow(t: Long) = ports().map { p ->
        val m = spec.car(p.model)
        val power = if (p.state == LinkState.READY) batteryOf(p.id).view(t) else BatteryView()
        GarageCar(p.id, nameOf(p), m, m !== spec.unknownCar, colours[m.id] ?: DEFAULT_RGB, roles[p.id] ?: Role.OFF, if (p.state == LinkState.READY && !here(p)) LinkState.CONNECTING else p.state, power, p.simulated, myKit(m), volts[p.id].takeIf { !power.onCharger }, !p.simulated && healthOf(p.id).silent(t), !p.wanted, swap?.takeIf { it.first == p.id }?.second, reserve(p), tired(p))
    }

    /** The truck, the muscle car, the black and red one and the blue one. */
    private val PRACTICE_CARS = listOf(18, 19, 9, 8)
    private const val DEFAULT_RGB = 0xC8CCD2
    private const val SEARCH_MS = 8_000L
    /** Car level for quick matches: what the campaign gives the first rival at each tier. */
    private val QUICK_LEVEL = mapOf(1 to 1, 2 to 3, 3 to 6)
}
