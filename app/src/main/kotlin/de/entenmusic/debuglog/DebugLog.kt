/*
 * EntenMusic
 * Copyright (C) 2026 EntenMusic contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
// DEBUGLOG-TEMP: the whole package de.entenmusic.debuglog is temporary, see docs/DEBUGLOG_ENTFERNEN.md
package de.entenmusic.debuglog

import android.app.Activity
import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.FrameMetrics
import android.view.Window
import co.touchlab.kermit.LogWriter
import co.touchlab.kermit.Logger
import co.touchlab.kermit.Severity
import de.entenmusic.BuildConfig
import de.entenmusic.logging.redact
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * A temporary log for finding out how the app behaves on a real device. Everything is written to a
 * file in the app's own storage (two files of at most 1 MB, the older is dropped), nothing is
 * sent anywhere: the user reads it in the app and shares it by hand.
 *
 * What goes in is passed through [redact] first, and cookies, tokens and passwords are never
 * handed to it in the first place (only the names of cookies). Before [start] is called, and in
 * unit tests, every call does nothing.
 *
 * This system is to be removed before a release, see docs/DEBUGLOG_ENTFERNEN.md. The release
 * build refuses to be built while a line marked `DEBUGLOG-TEMP` is left.
 */
object DebugLog {

    private const val MAX_BYTES = 1_000_000L
    private const val NAME = "enten-debug.log"
    private const val OLD_NAME = "enten-debug.1.log"
    private const val SLOW_FRAME_MS = 150L

    @Volatile
    private var dir: File? = null

    private val executor = Executors.newSingleThreadExecutor { task ->
        Thread(task, "debuglog").apply { isDaemon = true }
    }
    private val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.ROOT)
    private val last = ConcurrentHashMap<String, String>()

    /** Starts the log: the Kermit writer, the crash hook, the screen watch and the device facts. */
    fun start(context: Context) {
        val app = context.applicationContext as Application
        dir = File(app.filesDir, "debuglog").apply { mkdirs() }

        // Debug lines too: they are what the log is for, the file is the only place they go to
        Logger.setMinSeverity(Severity.Debug)
        Logger.addLogWriter(DebugLogWriter())
        installCrashHook()
        watchActivities(app)

        val memory = app.getSystemService(ActivityManager::class.java)
        val metrics = app.resources.displayMetrics
        i(
            "App",
            "Start ${BuildConfig.VERSION_NAME} debug=${BuildConfig.DEBUG} | ${Build.MANUFACTURER} ${Build.MODEL}, " +
                "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), ${Build.SUPPORTED_ABIS.joinToString()} | " +
                "screen ${(metrics.widthPixels / metrics.density).toInt()}x${(metrics.heightPixels / metrics.density).toInt()} dp, " +
                "${metrics.densityDpi} dpi | memory class ${memory?.memoryClass} MB, large ${memory?.largeMemoryClass} MB | " +
                "free storage ${app.filesDir.usableSpace / 1_048_576} MB",
        )
    }

    fun d(tag: String, message: String) = log('D', tag, message)
    fun i(tag: String, message: String) = log('I', tag, message)
    fun w(tag: String, message: String) = log('W', tag, message)
    fun e(tag: String, message: String) = log('E', tag, message)

    /** Logs [value] under [key] only when it differs from what was logged for [key] last. */
    fun change(key: String, value: String, tag: String = "State") {
        if (last.put(key, value) != value) i(tag, "$key: $value")
    }

    /** Runs [block] and logs how long it took, and how it ended. */
    inline fun <T> timed(tag: String, what: String, block: () -> T): T {
        val started = System.nanoTime()
        return try {
            block().also { i(tag, "$what: ${(System.nanoTime() - started) / 1_000_000} ms") }
        } catch (e: Throwable) {
            w(tag, "$what failed after ${(System.nanoTime() - started) / 1_000_000} ms: ${e.javaClass.simpleName}: ${e.message}")
            throw e
        }
    }

    internal fun log(level: Char, tag: String, message: String) {
        val target = dir ?: return
        val time = System.currentTimeMillis()
        val thread = Thread.currentThread().name
        try {
            executor.execute { append(target, format(time, level, tag, thread, message)) }
        } catch (_: RuntimeException) {
            // The log never stops the app
        }
    }

    /** The log, newest at the end, at most [maxBytes] of it. Empty when nothing was logged. */
    fun text(maxBytes: Int = 120_000): String {
        val target = dir ?: return ""
        // What was handed over before is written first
        try {
            executor.submit {}.get(2, TimeUnit.SECONDS)
        } catch (_: Exception) {
            // Reads what is there
        }
        val current = tail(File(target, NAME), maxBytes)
        val rest = maxBytes - current.length
        val older = if (rest > 1_000) tail(File(target, OLD_NAME), rest) else ""
        return older + current
    }

    /** Deletes what was logged. */
    fun clear() {
        val target = dir ?: return
        executor.execute {
            File(target, NAME).delete()
            File(target, OLD_NAME).delete()
        }
    }

    private fun format(time: Long, level: Char, tag: String, thread: String, message: String): String =
        synchronized(stamp) { stamp.format(Date(time)) } + " $level/$tag [$thread] ${redact(message)}\n"

    @Synchronized
    private fun append(target: File, line: String) {
        try {
            val file = File(target, NAME)
            if (file.length() > MAX_BYTES) {
                val old = File(target, OLD_NAME)
                old.delete()
                file.renameTo(old)
            }
            file.appendText(line)
        } catch (_: IOException) {
            // Out of space or the like, the log is lost, the app goes on
        }
    }

    private fun tail(file: File, maxBytes: Int): String {
        if (!file.exists()) return ""
        return try {
            RandomAccessFile(file, "r").use { reader ->
                val length = reader.length()
                val start = (length - maxBytes).coerceAtLeast(0)
                reader.seek(start)
                val bytes = ByteArray((length - start).toInt())
                reader.readFully(bytes)
                // A cut in the middle of a line leaves its end out
                val text = String(bytes, Charsets.UTF_8)
                if (start > 0) text.substringAfter('\n', text) else text
            }
        } catch (_: IOException) {
            ""
        }
    }

    private fun installCrashHook() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            val target = dir
            if (target != null) {
                // Written here and now, the process ends right after this
                append(
                    target,
                    format(
                        System.currentTimeMillis(), 'E', "Crash", thread.name,
                        "Uncaught exception: " + error.stackTraceToString().take(8_000),
                    ),
                )
            }
            previous?.uncaughtException(thread, error)
        }
    }

    /** Logs when the app comes to the front and leaves it, and the frames that took long. */
    private fun watchActivities(app: Application) {
        val handler = Handler(Looper.getMainLooper())
        val listeners = HashMap<Activity, Window.OnFrameMetricsAvailableListener>()
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityResumed(activity: Activity) {
                i("Lifecycle", "${activity.javaClass.simpleName} resumed")
                val listener = Window.OnFrameMetricsAvailableListener { _, metrics, dropped ->
                    val total = metrics.getMetric(FrameMetrics.TOTAL_DURATION) / 1_000_000
                    if (total >= SLOW_FRAME_MS) {
                        w(
                            "Frame",
                            "slow frame $total ms (layout ${metrics.getMetric(FrameMetrics.LAYOUT_MEASURE_DURATION) / 1_000_000}, " +
                                "draw ${metrics.getMetric(FrameMetrics.DRAW_DURATION) / 1_000_000}, " +
                                "first=${metrics.getMetric(FrameMetrics.FIRST_DRAW_FRAME) == 1L}, dropped $dropped)",
                        )
                    }
                }
                listeners[activity] = listener
                activity.window.addOnFrameMetricsAvailableListener(listener, handler)
            }

            override fun onActivityPaused(activity: Activity) {
                i("Lifecycle", "${activity.javaClass.simpleName} paused")
                listeners.remove(activity)?.let { activity.window.removeOnFrameMetricsAvailableListener(it) }
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) =
                i("Lifecycle", "${activity.javaClass.simpleName} created (restored=${savedInstanceState != null})")

            override fun onActivityDestroyed(activity: Activity) =
                i("Lifecycle", "${activity.javaClass.simpleName} destroyed (finishing=${activity.isFinishing})")

            override fun onActivityStarted(activity: Activity) = Unit
            override fun onActivityStopped(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        })
    }
}

/** What every [Logger] call of the app, and of the modules, also writes to the log file. */
internal class DebugLogWriter : LogWriter() {
    override fun log(severity: Severity, message: String, tag: String, throwable: Throwable?) {
        val level = when (severity) {
            Severity.Verbose, Severity.Debug -> 'D'
            Severity.Info -> 'I'
            Severity.Warn -> 'W'
            Severity.Error, Severity.Assert -> 'E'
        }
        val trace = throwable?.let { " | " + it.stackTraceToString().take(3_000) }.orEmpty()
        DebugLog.log(level, tag, message + trace)
    }
}
