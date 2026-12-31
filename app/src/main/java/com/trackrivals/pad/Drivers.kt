package com.trackrivals.pad

/** A controller as Android lists it. @param key stays the same when it goes away and comes back */
data class Device(val id: Int, val key: String, val name: String) {
    val left get() = "Left Joy-Con" in name || "Joy-Con (L)" in name
    val right get() = "Right Joy-Con" in name || "Joy-Con (R)" in name
}

/** What one person holds: a controller, or a left and a right Joy-Con together. @param player 0 or 1 */
data class Hands(val devices: List<Device>, val player: Int) {
    val name get() = if (devices.size > 1) "Joy-Cons" else devices.first().name.removePrefix("Nintendo Switch ").removePrefix("Nintendo ")
}

/**
 * Who drives with which controller when two people play. The touchscreen always belongs to the first player, so the first
 * controller goes to the second one. A controller that drops out and comes back keeps its driver.
 */
class Drivers {
    private val seat = HashMap<String, Int>()
    var hands: List<Hands> = emptyList(); private set

    fun list(devices: List<Device>) {
        val lefts = devices.filter { it.left }; val rights = devices.filter { it.right }
        val pairs = lefts.zip(rights).associate { (l, r) -> l to listOf(l, r) }
        val units = devices.mapNotNull { d -> pairs[d] ?: if (pairs.values.any { d in it }) null else listOf(d) }
        val count = IntArray(2)
        fun known(u: List<Device>) = u.firstNotNullOfOrNull { seat[it.key] }
        units.forEach { u -> known(u)?.let { count[it]++ } }
        hands = units.map { u ->
            val p = known(u) ?: (if (count[1] <= count[0]) 1 else 0).also { count[it]++ }
            u.forEach { seat[it.key] = p }
            Hands(u, p)
        }
    }

    fun of(device: Int) = hands.firstOrNull { h -> h.devices.any { it.id == device } }?.player ?: 0

    fun swap() { seat.keys.toList().forEach { seat[it] = 1 - seat.getValue(it) }; again() }

    /** Before a race: the second player must not sit there without a controller while the first one has a spare. */
    fun tidy() {
        if (hands.isEmpty() || hands.any { it.player == 1 }) return
        hands.first().devices.forEach { seat[it.key] = 1 }
        again()
    }

    private fun again() { hands = hands.map { it.copy(player = seat.getValue(it.devices.first().key)) } }
}
