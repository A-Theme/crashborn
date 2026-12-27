package com.trackrivals

import com.trackrivals.debug.Health
import com.trackrivals.game.Battery
import com.trackrivals.game.BatteryView
import com.trackrivals.game.Power
import com.trackrivals.link.KnownCars
import com.trackrivals.link.Missing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The old display said 0 % for a car that was charging and 69 % for one that lasted 31 seconds. */
class BatteryTest {
    private val b = Battery()
    private var t = 0L
    private fun charged(car: Battery = b) { car.connected(t); car.status(true, false, true, t); t += 1000 }
    private fun lift(car: Battery = b, full: Boolean = true) { car.status(false, false, full, t); t += 1000 }
    private fun read(mv: Int, times: Int = 1, car: Battery = b) = repeat(times) { t += 5000; car.volts(mv, t) }

    @Test fun aVoltageFromTheChargerIsNeverShown() {
        b.connected(0); b.status(true, false, false, 0); b.volts(3448, 100)
        assertEquals(Power.CHARGING, b.view(200).power); assertNull(b.view(200).percent); assertEquals("Charging", b.view(200).line)
        b.status(true, false, true, 300); assertEquals("Charged", b.view(400).line); assertFalse(b.view(400).low)
    }

    @Test fun chargingCountsDownFromTheMomentItWasSeen() {
        b.connected(0); b.status(false, false, false, 0); read(3700, 6)
        t = 100_000; b.status(true, false, true, t); assertEquals("the car still says full for a second", Power.CHARGING, b.view(t).power)
        b.status(true, true, false, t + 1000); assertEquals("Charging, about 6 minutes to go", b.view(t + 1000).line); assertFalse(b.view(t + 1000).low)
        assertEquals("Charging, about 1 minute to go", b.view(t + 300_000).line)
        assertEquals("Charging, less than a minute to go", b.view(t + 340_000).line)
        assertEquals("late, but never negative", "Charging, less than a minute to go", b.view(t + 900_000).line)
        b.status(true, false, true, t + 358_000); assertEquals("Charged", b.view(t + 358_000).line)
    }

    /** The five docked cars of 27 December 2026 said "Charged" and no number. */
    @Test fun aCarOnTheChargerHasANumberToo() {
        charged(); assertEquals("100 %", b.view(t).number); assertEquals("charged, 100 %", b.view(t).short); assertNull("but nobody measured it", b.view(t).percent)
        lift(); read(3560, 6); val low = b.view(t).percent!!; assertTrue("$low", low in 5..14)
        val at = t; b.status(true, true, false, at)
        assertEquals("it starts from what was left", "about $low %", b.view(at).number); assertEquals("Charging, about 6 minutes to go", b.view(at).state)
        val half = b.view(at + Battery.CHARGE_MS / 2).full!!; assertTrue("$half", half in 50..60)
        assertEquals("never full before the car says so", "about 99 %", b.view(at + 2 * Battery.CHARGE_MS).number)
        var before = 0; for (s in 0..400L) b.view(at + s * 1000).full!!.let { assertTrue(it >= before); before = it }
        b.status(true, false, true, at + 358_000); assertEquals("100 %", b.view(at + 358_000).number)
    }

    /** It was put on the charger before the game was opened, so nobody knows since when. */
    @Test fun aCarFoundChargingGetsTheLeastItCanBe() {
        b.connected(0); b.status(true, false, false, 0); assertNull("nothing to say yet", b.view(0).number)
        assertEquals("at least 50 %", b.view(180_000).number); assertEquals("charging, at least 50 %", b.view(180_000).short); assertEquals("Charging", b.view(180_000).state)
        b.status(true, false, true, 200_000); assertEquals("100 %", b.view(200_000).number)
    }

    /** What is measured always wins over what is worked out. */
    @Test fun aMeasuredNumberSaysSo() {
        charged(); lift(); read(3900, 10); val v = b.view(t)
        assertEquals("${v.percent} %", v.number); assertEquals("left", v.state); assertEquals("Battery ${v.percent} %", v.told); assertEquals(v.percent, v.full); assertNull(v.guess)
    }

    @Test fun theFirstReadingsAfterChargingAreHeldBack() {
        charged(); lift()
        read(4100); assertEquals(Power.MEASURING, b.view(t).power); assertNull("not measured yet", b.view(t).percent); assertEquals("about 100 %", b.view(t).number); assertEquals("battery, about 100 %", b.view(t).short)
        read(3950); read(3900); read(3850, 4)
        assertEquals(Power.RUNNING, b.view(t).power); assertTrue(b.view(t).percent!! in 55..65)
    }

    @Test fun anEmptyBatteryIsShownAtOnce() {
        charged(); lift(); read(3560)
        assertTrue(b.view(t).low); assertTrue(b.view(t).percent!! < 15); assertTrue(b.view(t).line.startsWith("Low, "))
        read(3900, 10); assertTrue("a short rise is not a charge", b.view(t).percent!! < 15)
    }

    @Test fun itOnlyFallsUntilTheNextCharge() {
        charged(); lift(); read(3900, 10)
        val before = b.view(t).percent!!
        b.asked(700, t); read(3750, 8); val driving = b.view(t).percent!!
        b.asked(0, t); read(3950, 8); assertEquals("a resting battery recovers its voltage, not its charge", driving, b.view(t).percent)
        assertTrue(driving <= before); assertTrue("the drop under load is allowed for", driving > Battery.percentOf(3750))
        b.status(true, false, true, t); b.status(true, true, false, t + 1000); assertNull(b.view(t + 1000).percent)
    }

    @Test fun aWornBatteryIsNamedAndRemembered() {
        charged(); lift(); b.asked(600, t); read(3560, 2); b.status(false, true, false, t); read(3400, 4); b.gone(t)
        val v = Battery(b.saved).view(0)
        assertTrue(v.worn); assertTrue(v.lastRunS!! in 25..35); assertTrue(v.note!!.startsWith("Worn battery. Its last full charge gave ${v.lastRunS} seconds"))
    }

    @Test fun aNewBatteryClearsTheWarning() {
        val c = Battery("31,1"); assertTrue(c.view(0).worn)
        charged(c); lift(c); c.asked(700, t); read(3900, 40, c); assertFalse(c.view(t).worn)
        read(3500, 8, c); c.status(false, true, false, t); c.status(true, false, true, t)
        assertEquals("Its last full charge gave 4 minutes of driving.", c.view(t).note); assertFalse(c.view(t).worn)
    }

    @Test fun halfAChargeProvesNothing() {
        b.connected(0); b.status(true, true, false, 0); b.status(false, false, false, 1000); t = 1000; b.asked(600, t); read(3500, 6); b.status(false, true, false, t); b.gone(t)
        assertFalse(b.view(t).worn); assertNull(b.view(t).lastRunS); assertEquals(",0", b.saved)
    }

    @Test fun aShortDropoutKeepsTheReading() {
        charged(); lift(); read(3850, 10); val before = b.view(t).percent
        b.gone(t); b.connected(t + 2000); b.volts(4000, t + 2100); assertEquals("a restart reads too high", before, b.view(t + 2100).percent)
        b.gone(t + 3000); b.connected(t + 3000 + Battery.FORGET_MS + 1); assertEquals("after a long gap it starts again", Power.MEASURING, b.view(t + 200_000).power)
    }

    @Test fun aDrainedCarThatRestartsOnTheChargerIsNotFull() {
        for (gap in listOf(30_000L, Battery.FORGET_MS + 60_000)) {
            val c = Battery(); t = 0; charged(c); lift(c); read(3600, 8, c); c.gone(t); val back = t + gap
            c.connected(back); c.status(true, false, true, back)
            assertEquals("Charging, about 6 minutes to go", c.view(back + 1000).line); assertEquals("Charged", c.view(back + Battery.CHARGE_MS).line)
        }
    }

    @Test fun oddInputIsHarmless() {
        for (s in listOf(null, "", ",", "x,y", "31", ",1", "31,1,5")) Battery(s).let { it.volts(0, 0); it.view(0).line; it.gone(5); it.gone(6); it.asked(5, 1); it.status(false, true, true, 0); it.volts(9999, -5); it.view(-9).note }
        assertEquals(0, Battery.percentOf(0)); assertEquals(0, Battery.percentOf(3300)); assertEquals(100, Battery.percentOf(4150)); assertEquals(100, Battery.percentOf(9999))
        var was = 0; for (mv in 3200..4300) Battery.percentOf(mv).let { assertTrue("$mv", it >= was); was = it }
        assertEquals("Battery not known yet", BatteryView().line)
    }

    /** Every battery message the five real cars sent on 26 December 2026. */
    @Test fun theRealDay() {
        val cars = HashMap<String, Battery>(); val told = ArrayList<String>(); val runs = HashMap<String, MutableList<BatteryView>>()
        var run = ""; val stood = HashMap<String, Boolean>(); val said = HashMap<String, String>()
        for (l in javaClass.getResourceAsStream("/battery_day.txt")!!.bufferedReader().readLines().filterNot { it.startsWith("#") }) {
            val w = l.split(' '); val at = w[1].toLong(); val id = w[2]
            if (w[0] != run) { run = w[0]; stood.clear(); cars.keys.toList().forEach { cars[it] = Battery(cars[it]!!.saved) } }   // the game was started again
            val c = cars.getOrPut(id) { Battery() }
            when (w[3]) {
                "up" -> c.connected(at); "down" -> { c.gone(at); stood[id] = false }; "pos" -> { c.onTrack(at); stood[id] = false }
                "st" -> { c.status(w[4][0] == '1', w[4][1] == '1', w[4][2] == '1', at); stood[id] = w[4][0] == '1' }
                "mv" -> c.volts(w[4].toInt(), at); "go" -> c.asked(w[4].toInt(), at)
            }
            val v = c.view(at); runs.getOrPut(id) { ArrayList() } += v
            if (stood[id] == true) assertTrue("$l: ${v.line}", v.onCharger && v.percent == null)
            val s = "${v.line}${v.note?.let { " | $it" } ?: ""}"
            if (said.put(id, s) != s) told += "$run " + "%02d:%02d:%02d".format(at / 3600000, at / 60000 % 60, at / 1000 % 60) + " $id $s"
        }
        java.io.File(System.getProperty("projectRoot"), "app/build/battery_day_shown.txt").apply { parentFile.mkdirs() }.writeText(told.joinToString("\n"))
        for (id in listOf("bac3", "4ba2")) assertTrue("$id is worn", cars[id]!!.worn)
        assertTrue("the run on the track", cars["4ba2"]!!.lastRunS!! in 20..45)
        val good = runs["efaa"]!!.mapNotNull { it.percent }
        assertTrue("88 seconds of racing on a good battery: $good", good.isNotEmpty() && good.all { it >= 85 }); assertFalse(cars["efaa"]!!.worn)
    }

    @Test fun aCarThatNeverAnswersIsNotCalledConnected() {
        val h = Health("fa90"); h.connected(0); assertFalse(h.answered); assertFalse("give it a moment", h.silent(1000)); assertTrue(h.silent(4000))
        h.dropped(6000, "heartbeat_lost"); assertTrue(h.silent(6500)); assertTrue("Restart it" in h.reading(7000).lastDrop!!)
        h.connected(7000); assertTrue("no flicker between attempts", h.silent(7100)); assertTrue(h.heard(7200)); assertFalse(h.heard(7300)); assertFalse(h.silent(20_000))
        val gone = Health("bac3"); gone.connected(0); gone.dropped(6000, "x"); assertFalse("switched off meanwhile", gone.silent(6000 + Health.SILENT_MS))
    }

    @Test fun silentAndAbsentCarsAreNamed() {
        assertEquals("Car FA90 connects but does not answer", Missing(listOf("Car FA90"), 2, silent = true).title)
        assertEquals("A and B connect but do not answer", Missing(listOf("A", "B"), 2, silent = true).title)
        val k = KnownCars("4ba2:19,efaa:9,fa90:8,bac3:18")
        assertEquals("a car that is off is still mentioned when two others are here", listOf("bac3"), k.absent(setOf("4ba2", "efaa", "fa90"))); assertEquals(emptyList<String>(), k.missing(setOf("4ba2", "efaa")))
        assertNotNull(Missing(listOf("x"), 0).title)
    }
}
