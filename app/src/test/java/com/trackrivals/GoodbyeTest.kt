package com.trackrivals

import com.trackrivals.link.CarPort
import com.trackrivals.link.Goodbye
import com.trackrivals.link.Leaving
import com.trackrivals.link.LinkState
import org.junit.Assert.assertEquals
import org.junit.Test

class GoodbyeTest {
    private class Car(override var state: LinkState, override var wanted: Boolean = false) : CarPort {
        override val id = "c"; override val model = 18; override val simulated = false
        override fun connect() { wanted = true; state = LinkState.CONNECTING }
        override fun disconnect() { wanted = false }
        override fun send(name: String, bytes: ByteArray) = Unit
    }

    @Test fun `the game waits for its cars and stops when the last one has let go`() {
        val cars = List(5) { Car(LinkState.READY, true) }
        cars.forEach { it.disconnect() }
        assertEquals(Leaving.WAIT, Goodbye.next(cars, 0))
        cars.drop(1).forEach { it.state = LinkState.OFF }
        assertEquals("one is still there", Leaving.WAIT, Goodbye.next(cars, 200))
        cars[0].state = LinkState.OFF
        assertEquals(Leaving.GO, Goodbye.next(cars, 300))
        assertEquals("no cars at all", Leaving.GO, Goodbye.next(emptyList(), 0))
    }

    @Test fun `a car that never answers does not keep the game running`() {
        val cars = listOf(Car(LinkState.READY), Car(LinkState.CONNECTING))
        assertEquals(Leaving.WAIT, Goodbye.next(cars, Goodbye.PATIENCE_MS - 1))
        assertEquals(Leaving.GO, Goodbye.next(cars, Goodbye.PATIENCE_MS))
    }

    @Test fun `opening the game again keeps it running, however long the cars took`() {
        val cars = listOf(Car(LinkState.OFF), Car(LinkState.OFF))
        cars[1].connect()
        assertEquals(Leaving.STAY, Goodbye.next(cars, 100))
        assertEquals(Leaving.STAY, Goodbye.next(cars, Goodbye.PATIENCE_MS * 2))
    }
}
