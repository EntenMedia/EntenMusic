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
package de.entenmusic.backup

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.net.toUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import me.knighthat.kreate3.preferences.Preferences
import me.knighthat.kreate3.preferences.Secrets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Backups the app makes by itself: one file into the folder the person picked, when the last is older than the
 * chosen days (checked when the app starts), and only the newest [KEEP] stay. It is the same encrypted file as the
 * manual backup; the password is read from the secrets of the device.
 */
object AutoBackup {
    const val KEEP = 5
    private const val PREFIX = "EntenMusic-Auto-"

    private val _status = MutableStateFlow("")

    /** The result of the last try, in words for the person. */
    val status: StateFlow<String> = _status

    suspend fun runIfDue(context: Context, manager: BackupManager) {
        if (!Preferences.AUTO_BACKUP.value) return
        val age = System.currentTimeMillis() - Preferences.AUTO_BACKUP_LAST.value
        if (age < TimeUnit.DAYS.toMillis(Preferences.AUTO_BACKUP_DAYS.value.toLong())) return
        run(context, manager)
    }

    /** Makes the backup now; the outcome is in [status], and the day counts only when it worked. */
    suspend fun run(context: Context, manager: BackupManager) = withContext(Dispatchers.IO) {
        val folder = Preferences.AUTO_BACKUP_FOLDER.value
        val password = Secrets.BACKUP_PASSWORD.current()
        when {
            folder.isBlank() -> _status.value = "Kein Ordner gewählt"
            password.length < BackupCrypto.MIN_PASSWORD_LENGTH ->
                _status.value = "Passwort fehlt (mindestens ${BackupCrypto.MIN_PASSWORD_LENGTH} Zeichen)"
            else -> try {
                val tree = folder.toUri()
                val resolver = context.contentResolver
                val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
                val name = PREFIX + SimpleDateFormat("yyyy-MM-dd-HHmm", Locale.US).format(Date()) + ".entbk"
                val target = DocumentsContract.createDocument(resolver, parent, "application/octet-stream", name)
                    ?: error("Die Datei konnte im Ordner nicht angelegt werden")
                val output = resolver.openOutputStream(target) ?: error("Die Datei konnte nicht geschrieben werden")
                output.use { manager.export(it, password.toCharArray()) }
                Preferences.AUTO_BACKUP_LAST.update(System.currentTimeMillis())
                prune(context, tree)
                _status.value = "Gesichert: $name"
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _status.value = "Backup fehlgeschlagen: " + (e.message ?: e.javaClass.simpleName)
            }
        }
    }

    /** Deletes the oldest automatic backups, so that [KEEP] stay. Files of other names are never touched. */
    private fun prune(context: Context, tree: Uri) {
        val resolver = context.contentResolver
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val found = ArrayList<Pair<String, String>>()
        resolver.query(
            children,
            arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null, null, null,
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val name = cursor.getString(1).orEmpty()
                if (name.startsWith(PREFIX) && name.endsWith(".entbk")) found += cursor.getString(0) to name
            }
        }
        found.sortedByDescending { it.second }.drop(KEEP).forEach { (id, _) ->
            runCatching { DocumentsContract.deleteDocument(resolver, DocumentsContract.buildDocumentUriUsingTree(tree, id)) }
        }
    }
}
