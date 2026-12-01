/*
 * YouTube session integration for EntenMusic.
 * The session-signing approach follows the public Kreate implementation:
 * https://github.com/knighthat/Kreate (GPL-3.0).
 * This file is distributed under GPL-3.0-or-later.
 */
package de.entenmedia.entenmusic.youtube

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Stores one encrypted YouTube session per local EntenMusic profile.
 *
 * Files live in noBackupFilesDir and each profile has its own Android Keystore AES key.
 * Cookies are never written to logs, ordinary preferences, backups, or exported diagnostics.
 */
class YouTubeSessionStore(
    context: Context,
    profileId: String
) {
    private val appContext = context.applicationContext
    private val profileKey = profileId.toByteArray(Charsets.UTF_8)
        .joinToString("") { "%02x".format(it) }
        .take(96)
        .ifBlank { "default" }
    private val keyAlias = "de.entenmedia.entenmusic.youtube.$profileKey"
    private val sessionFile = File(
        File(appContext.noBackupFilesDir, "youtube-sessions").apply { mkdirs() },
        "$profileKey.bin"
    )

    @Synchronized
    fun load(): YouTubeSession? = runCatching {
        if (!sessionFile.isFile) return null
        val bytes = sessionFile.readBytes()
        require(bytes.size > 14 && bytes[0] == FORMAT_VERSION)
        val ivLength = bytes[1].toInt() and 0xff
        require(ivLength == GCM_IV_LENGTH && bytes.size > 2 + ivLength)
        val iv = bytes.copyOfRange(2, 2 + ivLength)
        val encrypted = bytes.copyOfRange(2 + ivLength, bytes.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        val json = JSONObject(String(cipher.doFinal(encrypted), Charsets.UTF_8))
        YouTubeSession.fromCookieHeader(
            json.getString("cookies"),
            json.optString("pageId", "")
        )
    }.getOrNull()

    @Synchronized
    fun save(session: YouTubeSession) {
        require(session.isSignedInSession) { "Keine gültige YouTube-Sitzung in den Cookies." }
        val plain = JSONObject()
            .put("cookies", session.cookieHeader)
            .put("pageId", session.pageId)
            .toString()
            .toByteArray(Charsets.UTF_8)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plain)
        sessionFile.parentFile?.mkdirs()
        sessionFile.writeBytes(byteArrayOf(FORMAT_VERSION, iv.size.toByte()) + iv + encrypted)
    }

    @Synchronized
    fun clear() {
        sessionFile.delete()
        val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
        if (keyStore.containsAlias(keyAlias)) keyStore.deleteEntry(keyAlias)
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
        (keyStore.getKey(keyAlias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEY_STORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                keyAlias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    private companion object {
        const val ANDROID_KEY_STORE = "AndroidKeyStore"
        const val FORMAT_VERSION: Byte = 1
        const val GCM_IV_LENGTH = 12
        const val GCM_TAG_BITS = 128
    }
}
