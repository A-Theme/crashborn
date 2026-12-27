package com.trackrivals

import com.trackrivals.game.Role
import com.trackrivals.game.Seats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SeatsTest {
    /** The five real cars, in the order the phone found them on 26 December 2026. */
    private fun five() = linkedMapOf<String, Role>().also { r -> listOf("4ba2", "efaa", "fa90", "f939", "bac3").forEach { Seats.join(r, it) }; r["4ba2"] = Role.HUMAN }

    @Test fun theFifthCarSitsOut() {
        assertEquals(listOf(Role.HUMAN, Role.RIVAL, Role.RIVAL, Role.RIVAL, Role.OFF), five().values.toList())
        val r = five(); r["efaa"] = Role.OFF; Seats.join(r, "efaa"); assertEquals("your choice stays", Role.OFF, r["efaa"])
    }

    @Test fun aSeatForTheFifthCarTakesOneFromAnother() {
        val a = five(); assertEquals("f939", Seats.take(a, "bac3", Role.RIVAL) { true }); assertEquals(Role.OFF, a["f939"]); assertEquals(Role.RIVAL, a["bac3"])
        val b = five(); assertEquals("a car that is not here goes first", "efaa", Seats.take(b, "bac3", Role.RIVAL) { it != "efaa" })
        val c = five(); Seats.take(c, "bac3", Role.HUMAN) { true }
        assertEquals("one driver", listOf("bac3"), c.filterValues { it == Role.HUMAN }.keys.toList()); assertEquals(Seats.RACERS, c.values.count { it != Role.OFF })
    }

    @Test fun aFreeSeatCostsNobodyTheirs() {
        val r = five(); assertNull(Seats.take(r, "efaa", Role.OFF) { true }); assertNull(Seats.take(r, "bac3", Role.RIVAL) { true })
        assertEquals(Seats.RACERS, r.values.count { it != Role.OFF }); assertNull("changing places", Seats.take(r, "fa90", Role.HUMAN) { true })
    }
}
