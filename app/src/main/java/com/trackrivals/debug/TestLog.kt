package com.trackrivals.debug

import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.io.Writer
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * One text file for each time the game runs, so a track test can be read afterwards. Writing happens on its own thread and
 * can never stop the game: if the phone's storage is full, the file ends early and the game goes on.
 * @param keep how many runs stay on the phone, this one included
 * @param rawLimit bytes after which the single car messages are left out; events are still written
 */
class TestLog(private val dir: File, stamp: String, keep: Int = 10, private val rawLimit: Long = 10_000_000, private val time: () -> String = { LocalTime.now().format(CLOCK) }) {
    val file = File(dir, "$PREFIX$stamp.txt")
    /** False if the file could not be made or written. */
    @Volatile var saving = false; private set
    private val io = Executors.newSingleThreadExecutor { r -> Thread(r, "test-log").apply { isDaemon = true } }
    private val recent = ArrayDeque<String>()
    private var lastLine = ""
    private var repeats = 0
    // Only the writing thread touches these.
    private var out: Writer? = null
    private var written = 0L
    private var flushedAt = 0L
    private var cut = false

    init {
        io.execute { attempt {
            dir.mkdirs()
            runs().drop((keep - 1).coerceAtLeast(0)).forEach { it.delete() }
            out = file.bufferedWriter()
            saving = true
        } }
    }

    /** Something that happened. Shown on the debug screen and written at once. */
    fun event(line: String) {
        val n = synchronized(recent) { if (line == lastLine) ++repeats else { lastLine = line; repeats = 1; 1 } }
        if (n > 3 && n.countOneBits() != 1) return                          // the same line again and again: 4th, 8th, 16th time only
        val l = if (n > 3) "${time()} (time $n) $line" else "${time()} $line"
        synchronized(recent) { recent.addLast(l); while (recent.size > SHOWN) recent.removeFirst() }
        io.execute { if (written < rawLimit + EVENT_ROOM) write(l, true) }
    }

    /** One message to or from a car. There are many of these. */
    fun raw(line: String) {
        val l = "${time()} $line"
        io.execute {
            if (written < rawLimit) write(l, false)
            else if (!cut) { cut = true; write("${time()} The single messages end here: the file is full. Events go on.", true) }
        }
    }

    /** Waits until the error is on the phone's storage, because the app is about to close. */
    fun crash(where: String, e: Throwable) {
        val text = StringWriter().also { e.printStackTrace(PrintWriter(it)) }.toString()
        val l = "${time()} CRASH in $where\n$text"
        synchronized(recent) { recent.addLast(l.lineSequence().first()) }
        settle { write(l, true) }
    }

    /** Newest last. */
    fun recent(): List<String> = synchronized(recent) { recent.toList() }

    /** Every saved run, newest first. */
    fun runs(): List<File> = dir.listFiles { f -> f.name.startsWith(PREFIX) && f.name.endsWith(".txt") }?.sortedByDescending { it.name } ?: emptyList()

    /** Packs the newest [count] runs into one small file. Returns false if that failed. */
    fun pack(to: File, count: Int = 3): Boolean {
        settle { out?.flush() }
        return try {
            to.parentFile?.mkdirs()
            ZipOutputStream(to.outputStream().buffered()).use { z -> runs().take(count).forEach { f -> z.putNextEntry(ZipEntry(f.name)); f.inputStream().use { it.copyTo(z) }; z.closeEntry() } }
            true
        } catch (e: Exception) { false }
    }

    /** Runs [f] after everything that is still waiting to be written, and waits for it, but never long. */
    fun settle(f: () -> Unit = { out?.flush() }) { try { io.submit { attempt(f) }.get(1500, TimeUnit.MILLISECONDS) } catch (e: Exception) { } }

    /** Ends the file. In the game this happens by itself when the app ends. */
    fun close() { settle { out?.close(); out = null }; io.shutdown() }

    private fun write(l: String, now: Boolean) = attempt {
        val o = out ?: return@attempt
        o.write(l); o.write("\n")
        written += l.length + 1
        val t = System.nanoTime() / 1_000_000
        if (now || t - flushedAt > 1000) { o.flush(); flushedAt = t }
    }

    private inline fun attempt(f: () -> Unit) { try { f() } catch (e: Exception) { saving = false } }

    companion object {
        const val PREFIX = "run-"
        private const val SHOWN = 120
        private const val EVENT_ROOM = 2_000_000L
        private val CLOCK = DateTimeFormatter.ofPattern("HH:mm:ss.SSS")
    }
}
