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

    private fun fill(r: LinkedHashMap<String, Role>, gone: Set<String> = emptySet(), unfit: Set<String> = emptySet(), tired: Set<String> = emptySet()) =
        Seats.fill(r, r.keys.toList(), { it !in gone }, { it !in gone && it !in unfit }, { it in tired }).map { it.car to it.instead }

    /** 27 December 2026: the red car (f939) was switched off and still had a seat, while the truck (bac3) could only watch. */
    @Test fun aCarThatIsNotThereGivesItsSeatToTheTruck() {
        val r = five(); assertEquals(listOf("bac3" to "f939"), fill(r, gone = setOf("f939")))
        assertEquals(Role.RIVAL, r["bac3"]); assertEquals(Role.OFF, r["f939"]); assertEquals("you still drive", Role.HUMAN, r["4ba2"]); assertEquals(Seats.RACERS, r.values.count { it != Role.OFF })
        assertEquals("only once", emptyList<Any>(), fill(r, gone = setOf("f939")))
    }

    @Test fun aWornCarOnlyDrivesIfNobodyBetterIsThere() {
        val r = five(); assertEquals(listOf("bac3" to "f939"), fill(r, tired = setOf("f939")))
        assertEquals("it does not come back while it is worn", emptyList<Any>(), fill(r, tired = setOf("f939")))
        val s = five(); assertEquals("not for another worn one", emptyList<Any>(), fill(s, tired = setOf("f939", "bac3")))
        val c = five(); assertEquals("not for one on the charger or on your bench", emptyList<Any>(), fill(c, gone = setOf("f939"), unfit = setOf("bac3"))); assertEquals("its seat is kept", Role.RIVAL, c["f939"])
        val f = five(); f["efaa"] = Role.OFF; assertEquals("a free seat", listOf("bac3" to null), fill(f, unfit = setOf("efaa")))
        assertEquals("nobody is moved without a reason", emptyList<Any>(), fill(five()))
    }

    @Test fun aFreeSeatCostsNobodyTheirs() {
        val r = five(); assertNull(Seats.take(r, "efaa", Role.OFF) { true }); assertNull(Seats.take(r, "bac3", Role.RIVAL) { true })
        assertEquals(Seats.RACERS, r.values.count { it != Role.OFF }); assertNull("changing places", Seats.take(r, "fa90", Role.HUMAN) { true })
    }
}
