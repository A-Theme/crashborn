package com.trackrivals

import com.trackrivals.link.KnownCars
import com.trackrivals.link.Missing
import com.trackrivals.link.MissingWatch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The muscle car was switched on, lit solid green and silent for hours on 2026-12-26. The game gave no hint. */
class MissingCarTest {
    private val none = emptySet<String>()

    @Test fun carsAreRememberedNewestFirst() {
        val k = KnownCars()
        assertTrue(k.met("bac3", 18)); assertTrue(k.met("4ba2", 19))
        assertEquals("4ba2:19,bac3:18", k.toString())
        assertFalse("nothing new, so nothing to save", k.met("4ba2", 19))
        val again = KnownCars(k.toString())
        assertEquals(listOf("4ba2", "bac3"), again.ids); assertEquals(19, again.model("4ba2"))
    }

    @Test fun aCarThatHasNotSaidItsModelKeepsTheOldOne() {
        val k = KnownCars("4ba2:19"); k.met("4ba2", null); assertEquals(19, k.model("4ba2"))
        val fresh = KnownCars(); fresh.met("0001", null); assertEquals("0001:", fresh.toString()); assertNull(KnownCars("0001:").model("0001"))
    }

    @Test fun damagedSavesDoNotCrash() {
        for (s in listOf(null, "", ",", ":", ",,:18", "4ba2", "4ba2:x", " 4ba2 : 19 ,", "4ba2:19:7")) KnownCars(s).let { it.ids; it.missing(none); it.met("bac3", 18) }
        assertEquals(listOf("4ba2"), KnownCars(" 4ba2 : 19 ,").ids)
    }

    @Test fun onlyAsManyAsARaceNeeds() {
        val k = KnownCars("d:1,c:1,b:19,a:18")
        assertEquals(listOf("d", "c"), k.missing(none))
        assertEquals(listOf("d"), k.missing(setOf("a")))
        assertEquals(emptyList<String>(), k.missing(setOf("a", "b")))
        assertEquals(emptyList<String>(), k.missing(setOf("a", "b", "c")))
        assertEquals(listOf("a"), KnownCars("a:18").missing(setOf("new")))
    }

    @Test fun waitsForASearchAndForAShortDropout() {
        val w = MissingWatch(KnownCars("4ba2:19,bac3:18")); val truck = setOf("bac3"); val both = setOf("bac3", "4ba2")
        assertNull(w.look(truck, 0)); assertNull("no search yet", w.look(truck, 60_000))
        w.reset(); w.searched()
        assertNull(w.look(truck, 100_000)); assertNull(w.look(truck, 100_000 + MissingWatch.WAIT_MS - 1))
        assertEquals(listOf("4ba2"), w.look(truck, 100_000 + MissingWatch.WAIT_MS))
        assertNull("found", w.look(both, 120_000))
        assertNull("just dropped", w.look(truck, 121_000)); assertNull("back in time", w.look(both, 125_000))
        assertNull(w.look(truck, 126_000)); assertEquals(listOf("4ba2"), w.look(truck, 136_000))
    }

    @Test fun theWaitIsLongerThanASearch() = assertTrue(MissingWatch.WAIT_MS > 8_000)

    @Test fun titles() {
        assertEquals("Nightjar is missing", Missing(listOf("Nightjar"), 1).title)
        assertEquals("Nightjar and Ironhorn are missing", Missing(listOf("Nightjar", "Ironhorn"), 0).title)
        assertEquals("Only one car found", Missing(emptyList(), 1).title)
        assertEquals("No cars found", Missing(emptyList(), 0).title)
    }

    @Test fun oneNamedCarIsNeverCalledEachCar() {
        assertFalse(Missing(listOf("Nightjar"), 0).several); assertFalse(Missing(listOf("Nightjar"), 1).several); assertFalse(Missing(emptyList(), 1).several)
        assertTrue(Missing(listOf("Nightjar", "Ironhorn"), 0).several); assertTrue(Missing(emptyList(), 0).several)
    }

    /** Seen on 27 December 2026: Android closed the whole game because the "Connected to your cars" notice was called off before it showed. */
    @Test fun theNoticeAboutConnectedCarsIsNeverPromised() {
        val calls = File(ROOT, "app/src/main/java").walkTopDown().filter { it.extension == "kt" }.filter { "startForegroundService(" in it.readText() }.map { it.name }.toList()
        assertEquals("this call closes the game if the notice is late, refused or called off", emptyList<String>(), calls)
    }
}
