package de.entenmedia.entenmusic.diagnostics

import android.content.Context
import android.net.Uri
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * Bounded, privacy-conscious diagnostics for test builds.
 * Only technical event codes and exception types are stored; never media titles,
 * station URLs, profile names, account data, or raw exception messages.
 */
object DiagnosticLog {
    private const val MAX_BYTES = 256 * 1024L
    private const val ROTATE_BYTES = 128 * 1024L
    private const val FILE_NAME = "diagnostics.log"
    private val lock = Any()
    @Volatile private var logFile: File? = null

    // Disk I/O must not run on the UI or playback callback thread. The bounded
    // queue prevents diagnostic bursts from consuming unbounded memory.
    private val writer = ThreadPoolExecutor(
        1,
        1,
        0L,
        TimeUnit.MILLISECONDS,
        ArrayBlockingQueue(128),
        { task -> Thread(task, "EntenMusic-Diagnostics").apply { isDaemon = true } },
        ThreadPoolExecutor.DiscardOldestPolicy()
    )

    fun initialize(context: Context) {
        val directory = File(context.noBackupFilesDir, "diagnostics")
        if (!directory.exists()) directory.mkdirs()
        logFile = File(directory, FILE_NAME)
        record("APP_START")
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        if (previous !is DiagnosticExceptionHandler) {
            Thread.setDefaultUncaughtExceptionHandler(DiagnosticExceptionHandler(previous))
        }
    }

    fun record(event: String, detail: String? = null) {
        val line = formatLine(event, detail) ?: return
        // DiscardOldestPolicy keeps the queue bounded if a faulty caller emits
        // diagnostics repeatedly; normal app events are intentionally sparse.
        writer.execute { appendLine(line) }
    }

    private fun formatLine(event: String, detail: String? = null): String? {
        val safeEvent = event.filter { it.isLetterOrDigit() || it == '_' || it == '-' }.take(48)
        if (safeEvent.isBlank()) return null
        val safeDetail = detail?.filter { it.isLetterOrDigit() || it in " _-:." }?.take(100)
        val timestamp = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSZ", Locale.US).format(Date())
        return buildString {
            append(timestamp).append(" ").append(safeEvent)
            if (!safeDetail.isNullOrBlank()) append(" ").append(safeDetail)
            append('\\n')
        }
    }

    private fun appendLine(line: String) {
        synchronized(lock) {
            val file = logFile ?: return
            runCatching {
                val lineBytes = line.toByteArray(Charsets.UTF_8).size
                if (file.exists() && file.length() + lineBytes > ROTATE_BYTES) {
                    val rotated = File(file.parentFile, "$FILE_NAME.1")
                    rotated.delete()
                    file.renameTo(rotated)
                }
                file.appendText(line, Charsets.UTF_8)
                if (file.length() > MAX_BYTES) {
                    val content = file.readText(Charsets.UTF_8).takeLast(MAX_BYTES.toInt() / 2)
                    file.writeText(content, Charsets.UTF_8)
                }
            }
        }
    }

    fun export(context: Context, destination: Uri): Boolean {
        // Drain earlier queued records before taking the snapshot. A short
        // timeout keeps export responsive even if storage is unusually slow.
        runCatching { writer.submit {}.get(2, TimeUnit.SECONDS) }
        return synchronized(lock) {
            val file = logFile ?: File(File(context.noBackupFilesDir, "diagnostics"), FILE_NAME)
            runCatching {
                val output = context.contentResolver.openOutputStream(destination) ?: return false
                output.bufferedWriter(Charsets.UTF_8).use { outputWriter ->
                    outputWriter.write("EntenMusic Diagnoseprotokoll\\n")
                    outputWriter.write("Technische Ereignisse; keine Musiktitel, Stream-URLs oder Profilnamen.\\n\\n")
                    val rotated = File(file.parentFile, "$FILE_NAME.1")
                    if (rotated.exists()) outputWriter.write(rotated.readText(Charsets.UTF_8))
                    if (file.exists()) outputWriter.write(file.readText(Charsets.UTF_8))
                }
                true
            }.getOrDefault(false)
        }
    }

    private class DiagnosticExceptionHandler(
        private val delegate: Thread.UncaughtExceptionHandler?
    ) : Thread.UncaughtExceptionHandler {
        override fun uncaughtException(thread: Thread, throwable: Throwable) {
            // Fatal information is written synchronously because the process is
            // about to terminate and queued diagnostics might never be flushed.
            formatLine("FATAL_UNCAUGHT", throwable.javaClass.simpleName)?.let(::appendLine)
            throwable.stackTrace.take(12).forEach { frame ->
                formatLine("STACK", "${frame.className.substringAfterLast('.') }:${frame.lineNumber}")
                    ?.let(::appendLine)
            }
            delegate?.uncaughtException(thread, throwable)
        }
    }
}
