package com.trackrivals.link

/**
 * What still has to go to one car. A throttle makes commands faster than a slow link drains them, so only the newest speed and the
 * newest light of each kind matter. Lights wait until everything else has gone: they must never hold up the steering.
 */
class Outbox(private val room: Int = 32) {
    private val queue = ArrayDeque<Pair<String, ByteArray>>()
    val size get() = queue.size

    fun add(name: String, bytes: ByteArray) {
        if (name in NEWEST) queue.removeAll { it.first == name }
        if (queue.size >= room) return
        put(name to bytes, first = false)
    }

    fun next(): Pair<String, ByteArray>? = queue.removeFirstOrNull()

    /** The phone would not take it. A speed or a light goes back, unless there is a newer one by now. */
    fun back(item: Pair<String, ByteArray>) { if (item.first in NEWEST && queue.none { it.first == item.first }) put(item, first = true) }

    fun clear() = queue.clear()

    private fun put(item: Pair<String, ByteArray>, first: Boolean) {
        val lights = queue.indexOfFirst { it.first in LIGHTS }.let { if (it < 0) queue.size else it }
        if (item.first in LIGHTS) { if (first) queue.add(lights, item) else queue.addLast(item) }
        else if (first) queue.addFirst(item) else queue.add(lights, item)
    }

    companion object {
        val LIGHTS = setOf("lights", "lamps")
        private val NEWEST = LIGHTS + "speed"
    }
}
