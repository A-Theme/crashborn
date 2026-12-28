package com.trackrivals.game

/** One picture of a comic page. @param at whose light it is in @param cap what the hero thinks @param says what [who] says @param car the car in the picture, or null for the one you drive */
class Frame(val at: String, val who: String, val face: Boolean, val prop: String?, val cap: String?, val says: String?, val car: String? = null)

/** The things ui/Props.kt can draw. */
val PROPS = setOf("door", "knock", "seats", "empty", "wall", "file", "report", "book", "chapter", "radio", "list", "whistle", "rain", "bench", "case", "loaf", "sheet", "tin", "tracks", "gap")

/** What a scene about a car waits for: a finished match in it, the real car itself, or nothing but the match in [Scene.after]. */
enum class Needs { DRIVEN, HERE, NOTHING }

/**
 * A few pictures that tell one thing. It belongs to a chapter, to the first win of a match, to a car, or to the very end.
 * @param after the match that has to be won before a scene about a car @param newcomer 1 or 2: the first or second car that no other scene is about
 */
class Scene(val id: String, val title: String, val panels: List<Frame>, val chapter: Int = 0, val match: Int = 0, val car: String? = null, val needs: Needs = Needs.DRIVEN, val after: Int = 0, val newcomer: Int = 0)

/** One of the hero's fifteen crashes. Its page opens when you earn the mark, by driving in a certain way. */
class Wall(val number: Int, val id: String, val name: String, val how: String, val page: String)

class Hero(val name: String, val who: String, val face: Crop)
/** Where the face is in a painted picture. */
class Crop(val left: Int, val top: Int, val size: Int)

/** What a rival says before a match: the first time their own words for it, later something about last time. */
fun greeting(m: Match?, met: Met?, wonBefore: Boolean): Pair<String, Int> = when {
    wonBefore || (m == null && met?.wonLast == true) -> "back" to (met?.won ?: 0)
    met != null && !met.wonLast -> "again" to met.lost
    else -> "intro" to (m?.tier ?: 1) - 1
}

/** What a rival says afterwards. The words written for a tier come once; after that there are others. @param first your first win here, or their first over you */
fun farewell(m: Match?, met: Met?, won: Boolean, first: Boolean): Pair<String, Int> =
    if (m != null && first) (if (won) "beaten" else "wins") to m.tier - 1 else (if (won) "lost" else "won") to (if (won) met?.won ?: 0 else met?.lost ?: 0)

/** The name of the recording of [text] as [who] says it. tools/voice/record.py counts it out the same way, so changed words can never be spoken with the old recording. */
fun voiceKey(who: String, text: String): String = "%08x".format(java.util.zip.CRC32().apply { update("$who|$text".toByteArray()) }.value)

/** Keeps a rival from talking all the time: something urgent always gets said, small talk only after a pause. */
class Chatter(private val voice: Voice?, private val seed: Int = 0, private val pause: Long = PAUSE_MS) {
    private val turns = HashMap<String, Int>()
    private var quietUntil = 0L
    fun say(moment: String, now: Long, urgent: Boolean): String? {
        if (!urgent && now < quietUntil) return null
        val n = turns[moment] ?: seed
        turns[moment] = n + 1
        quietUntil = now + pause
        return voice?.any(moment, n)
    }
    companion object {
        const val SHOWN_MS = 2_800L
        const val PAUSE_MS = 9_000L
        /** A line stays up until it has been said. */
        fun shownFor(spokenMs: Int?) = maxOf(SHOWN_MS, (spokenMs ?: 0) + 400L)
    }
}

/** How often you met a rival, and who won the last time. */
data class Met(val won: Int = 0, val lost: Int = 0, val wonLast: Boolean = false)

/** The story. None of it changes a rule, a goal, a price or how a rival drives. */
class Story(val hero: Hero, val chapters: List<Scene>, val matches: List<Scene>, val rides: List<Scene>, val epilogue: Scene, val walls: List<Wall>, val sixteen: Wall) {
    val all = chapters + matches + rides + epilogue
    fun of(id: String) = all.firstOrNull { it.id == id }

    fun open(s: Scene, spec: Spec, p: Progress): Boolean = when {
        s.chapter > 0 -> p.stars.size >= starsFor(s, spec)
        s.match > 0 -> s.match in p.boxes
        s.newcomer > 0 -> newcomers(p).size >= s.newcomer
        s.car != null -> (s.after == 0 || s.after in p.boxes || s.needs == Needs.NOTHING && s.car in p.here) &&
            (when (s.needs) { Needs.DRIVEN -> p.car(s.car).xp > 0; Needs.HERE -> s.car in p.here; Needs.NOTHING -> true }) && before(s)?.let { open(it, spec, p) } != false
        else -> p.stars.size == spec.goals.size
    }

    /** The part that is told before [s], if it is not the first one about its car. */
    fun before(s: Scene): Scene? = rides.takeWhile { it !== s }.lastOrNull { it.car == s.car && it.newcomer == 0 }

    /** Real cars that no scene is about, in the order they came. */
    fun newcomers(p: Progress): List<String> = p.here.filter { id -> rides.none { it.car == id } }

    fun starsFor(chapter: Scene, spec: Spec) = spec.matches.filter { it.chapter == chapter.chapter }.minOf { it.starsNeeded }

    /** What has not been told yet, in order: how it all began, then what the last wins brought, then the next chapter. */
    fun due(spec: Spec, p: Progress): Scene? = (chapters.take(1) + matches + rides + chapters.drop(1) + epilogue).firstOrNull { it.id !in p.seen && open(it, spec, p) }
}
