package com.trackrivals

import com.trackrivals.debug.Health
import com.trackrivals.debug.TestLog
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipFile

/** The test log has to be there when something goes wrong, and must never be the thing that goes wrong. */
class DebugTest {
    private val dir: File = Files.createTempDirectory("testlog").toFile()
    private val open = ArrayList<TestLog>()
    @After fun clean() { open.forEach { it.close() }; dir.deleteRecursively() }
    private fun log(stamp: String, keep: Int = 10, limit: Long = 10_000_000) = TestLog(dir, stamp, keep, limit) { "T" }.also { open.add(it) }

    @Test fun eventsAndMessagesAreWrittenInOrder() {
        val l = log("1")
        l.event("one"); l.raw("two"); l.event("three"); l.settle()
        assertEquals(listOf("T one", "T two", "T three"), l.file.readLines())
        assertEquals("single messages stay off the screen", listOf("T one", "T three"), l.recent())
        assertTrue(l.saving)
    }

    @Test fun aCrashIsOnStorageBeforeTheAppCloses() {
        val l = log("1")
        repeat(500) { l.raw("message $it") }
        l.crash("main", IllegalStateException("broken on purpose"))
        val text = l.file.readText()                                        // no waiting here: the app would be gone
        assertTrue("message 499" in text)
        assertTrue("CRASH in main" in text && "broken on purpose" in text && "DebugTest" in text)
    }

    @Test fun onlyTheNewestRunsStay() {
        File(dir, "notes.txt").writeText("not a run")
        (1..6).forEach { n -> log("2026010$n", keep = 3).also { it.event("run $n"); it.close() } }
        val l = log("20260107", keep = 3).also { it.settle() }
        assertEquals(listOf("run-20260107.txt", "run-20260106.txt", "run-20260105.txt"), l.runs().map { it.name })
        assertTrue("other files are left alone", File(dir, "notes.txt").exists())
    }

    @Test fun aFullFileKeepsEventsAndDropsMessages() {
        val l = log("1", limit = 1000)
        repeat(200) { l.raw("a message of some length $it") }
        l.event("the important one"); l.settle()
        val lines = l.file.readLines()
        assertTrue(l.file.length() < 1300)
        assertEquals("T the important one", lines.last())
        assertEquals(1, lines.count { "single messages end here" in it })
    }

    @Test fun theSameLineOverAndOverIsCounted() {
        val l = log("1")
        repeat(1000) { l.event("stuck") }
        l.event("free"); l.settle()
        assertTrue(l.file.readLines().size < 15)
        assertEquals("T free", l.file.readLines().last())
    }

    @Test fun sharingPacksTheNewestRuns() {
        (1..5).forEach { n -> log("$n").also { it.event("run $n"); it.settle() } }
        val l = log("6").also { it.event("now") }
        val zip = File(dir, "share/log.zip")
        assertTrue(l.pack(zip, 3))
        ZipFile(zip).use { z ->
            assertEquals(listOf("run-6.txt", "run-5.txt", "run-4.txt"), z.entries().toList().map { it.name })
            assertEquals("T now", z.getInputStream(z.getEntry("run-6.txt")).bufferedReader().readText().trim())
        }
    }

    @Test fun aPhoneThatCannotSaveOnlyLosesTheFile() {
        val blocked = File(dir, "blocked").apply { writeText("a file where the folder should be") }
        val l = TestLog(blocked, "1")
        l.event("still here"); l.raw("x"); l.crash("main", RuntimeException()); l.settle()
        assertFalse(l.saving)
        assertTrue(l.recent().first().endsWith("still here"))
        assertTrue(l.runs().isEmpty())
    }

    private fun car(vararg mv: Int, rssi: Int? = null, driving: Boolean = true) = Health("a").apply { connected(1000); battery(mv[0], 1000); if (driving) asked(600); mv.drop(1).forEach { battery(it, 5000) }; rssi?.let { signal(it) }; heard(2000) }
    private fun guess(h: Health) = h.dropped(8000, "gatt_status=8").let { h.reading(9000).lastDrop!! }

    @Test fun dropoutsAreExplainedFromTheReadings() {
        assertTrue(guess(car(3900, 3500, rssi = -60)).startsWith("Battery: it fell to 3.50 V"))
        assertTrue(guess(car(4100, 3800, rssi = -60)).startsWith("Battery: it fell from 4.10 V to 3.80 V in 4 s"))
        assertTrue(guess(car(4100, 4000, rssi = -60).apply { status(false, true, false) }).startsWith("Battery: the car said it was low"))
        assertTrue(guess(car(4100, 4050, rssi = -92)).startsWith("Signal"))
        assertTrue(guess(car(4100, 4050, rssi = -60)).startsWith("Car lost power"))
        assertTrue(guess(car(4100, 4050)).startsWith("Not clear"))
    }

    @Test fun readingsStartFreshAfterReconnecting() {
        val h = car(4100, 3500, rssi = -60)
        assertTrue("why='gatt_status=8' up_ms=7000 quiet_ms=6000" in h.dropped(8000, "gatt_status=8"))
        h.connected(20_000); h.battery(3900, 20_000)
        val r = h.reading(21_000)
        assertEquals(1, r.drops); assertEquals(3900, r.lowestMv); assertEquals(1000L, r.upMs)
        h.released()
        assertEquals("letting a car go is not a dropout", 1, h.reading(22_000).drops)
    }
}
