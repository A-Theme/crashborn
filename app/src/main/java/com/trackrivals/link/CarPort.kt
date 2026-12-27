package com.trackrivals.link

enum class LinkState { OFF, CONNECTING, READY }

/** One car, real or simulated. Everything above this line of code cannot tell which it is. */
interface CarPort {
    val id: String
    /** What the car says it is; null if it did not say. */
    val model: Int?
    val simulated: Boolean
    val state: LinkState
    /** True while the game wants this car. A real car that drops out is then reconnected without being asked. */
    val wanted: Boolean
    /** Why the connection last ended, for the test log. */
    val why: String get() = ""
    fun connect()
    fun disconnect()
    fun send(name: String, bytes: ByteArray)
}

interface CarEvents {
    fun onMessage(car: CarPort, msg: CarMsg)
    fun onLink(car: CarPort, up: Boolean)
    fun log(line: String)
    /** How strongly the phone hears this car, in dBm. */
    fun onSignal(car: CarPort, dbm: Int) = Unit
}
