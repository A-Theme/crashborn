package com.trackrivals.debug

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.content.FileProvider
import com.trackrivals.BuildConfig
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** Sends every line to the phone's own log and to the test log. No name, account or full car address is ever written. */
object Trace {
    @Volatile private var log: TestLog? = null

    /** Call once, before anything else, so that a crash while starting is caught too. */
    fun start(c: Context) {
        val l = TestLog(File(c.getExternalFilesDir(null) ?: c.filesDir, "logs"), LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")))
        log = l
        val before = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e -> l.crash(t.name, e); before?.uncaughtException(t, e) }
        l.event("event=app_start version=${BuildConfig.VERSION_NAME} build=${BuildConfig.VERSION_CODE} phone='${Build.MANUFACTURER} ${Build.MODEL}' android=${Build.VERSION.RELEASE}")
        lastExits(c).forEach { l.event(it) }
    }

    /** How the app ended the last times, in Android's words: this also knows about freezes and about being closed to save memory. */
    private fun lastExits(c: Context): List<String> = try {
        c.getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(c.packageName, 0, 3).map { "event=earlier_exit reason=${it.reason} status=${it.status} at=${java.time.Instant.ofEpochMilli(it.timestamp)} text='${it.description}'" }
    } catch (e: Exception) { emptyList() }

    fun i(tag: String, line: String) { Log.i(tag, line); log?.event("$tag $line") }
    fun w(tag: String, line: String, e: Throwable? = null) { Log.w(tag, line, e); log?.event("$tag WARNING $line${told(e)}") }
    fun e(tag: String, line: String, e: Throwable? = null) { Log.e(tag, line, e); log?.event("$tag ERROR $line${told(e)}") }
    fun raw(tag: String, line: String) { Log.d(tag, line); log?.raw("$tag $line") }

    private fun told(e: Throwable?) = if (e == null) "" else "\n" + e.stackTraceToString().lines().take(14).joinToString("\n")

    fun recent(): List<String> = log?.recent() ?: emptyList()
    val saving get() = log?.saving == true

    /** Makes the file to share. Slow, so not for the main thread. */
    fun pack(c: Context): Intent? {
        val l = log ?: return null
        val zip = File(File(c.cacheDir, "share"), "crashborn-log.zip")
        if (!l.pack(zip)) return null
        val uri = FileProvider.getUriForFile(c, "${c.packageName}.files", zip)
        val send = Intent(Intent.ACTION_SEND).setType("application/zip").putExtra(Intent.EXTRA_STREAM, uri).putExtra(Intent.EXTRA_SUBJECT, "Crashborn test log").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = android.content.ClipData.newRawUri("Crashborn test log", uri)
        return Intent.createChooser(send, "Share the test log")
    }
}
