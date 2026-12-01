package de.entenmedia.entenmusic.diagnostics

import android.content.Context
import android.net.Uri
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
        val safeEvent = event.filter { it.isLetterOrDigit() || it == '_' || it == '-' }.take(48)
        if (safeEvent.isBlank()) return
        val safeDetail = detail?.filter { it.isLetterOrDigit() || it in " _-:." }?.take(100)
        val timestamp = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSZ", Locale.US).format(Date())
        val line = buildString {
            append(timestamp).append(" ").append(safeEvent)
            if (!safeDetail.isNullOrBlank()) append(" ").append(safeDetail)
            append('\n')
        }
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

    fun export(context: Context, destination: Uri): Boolean = synchronized(lock) {
        val file = logFile ?: File(File(context.noBackupFilesDir, "diagnostics"), FILE_NAME)
        runCatching {
            val output = context.contentResolver.openOutputStream(destination) ?: return false
            output.bufferedWriter(Charsets.UTF_8).use { writer ->
                writer.write("EntenMusic Diagnoseprotokoll\n")
                writer.write("Technische Ereignisse; keine Musiktitel, Stream-URLs oder Profilnamen.\n\n")
                val rotated = File(file.parentFile, "$FILE_NAME.1")
                if (rotated.exists()) writer.write(rotated.readText(Charsets.UTF_8))
                if (file.exists()) writer.write(file.readText(Charsets.UTF_8))
            }
            true
        }.getOrDefault(false)
    }

    private class DiagnosticExceptionHandler(
        private val delegate: Thread.UncaughtExceptionHandler?
    ) : Thread.UncaughtExceptionHandler {
        override fun uncaughtException(thread: Thread, throwable: Throwable) {
            record("FATAL_UNCAUGHT", throwable.javaClass.simpleName)
            throwable.stackTrace.take(12).forEach { frame ->
                record("STACK", "${frame.className.substringAfterLast('.')}:${frame.lineNumber}")
            }
            delegate?.uncaughtException(thread, throwable)
        }
    }
}
