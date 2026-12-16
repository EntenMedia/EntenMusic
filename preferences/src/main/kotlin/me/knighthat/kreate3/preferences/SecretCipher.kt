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
package me.knighthat.kreate3.preferences

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Turns a secret into the text that is saved on disk and back. Saved text that starts with [PREFIX]
 * is encrypted, anything else is a value saved before encryption and is read as it is.
 */
internal interface SecretCipher {

    /** Whether [encrypt] really encrypts, which makes the store re-save values it finds in plain text. */
    val active: Boolean

    /** The text to save for [plain], never empty for a non-empty value. */
    fun encrypt(plain: String): String

    /** The value of [stored] (starts with [PREFIX]), `null` when it can't be read, like after the key was lost. */
    fun decrypt(stored: String): String?

    companion object {
        const val PREFIX = "enc1:"
    }

    /** Saves values as they are; for tests and for a device whose key store can't be used. */
    object None : SecretCipher {
        override val active = false
        override fun encrypt(plain: String) = plain
        override fun decrypt(stored: String): String? = null
    }
}

/**
 * AES-256-GCM with a key that lives in the Android Keystore: the key can't be read out of the
 * device, so a copy of the secrets file alone shows nothing. A fresh random IV is saved in front
 * of each value.
 */
internal class KeystoreCipher : SecretCipher {

    override val active = true

    private fun key(): SecretKey {
        val keyStore = KeyStore.getInstance(PROVIDER).apply { load(null) }
        (keyStore.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    override fun encrypt(plain: String): String = try {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val sealed = cipher.iv + cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        SecretCipher.PREFIX + Base64.encodeToString(sealed, Base64.NO_WRAP)
    } catch (_: Exception) {
        // A device with a broken key store keeps working, with the value saved as before
        plain
    }

    override fun decrypt(stored: String): String? = try {
        val sealed = Base64.decode(stored.removePrefix(SecretCipher.PREFIX), Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, sealed, 0, IV_BYTES))
        String(cipher.doFinal(sealed, IV_BYTES, sealed.size - IV_BYTES), Charsets.UTF_8)
    } catch (_: Exception) {
        null
    }

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
        const val ALIAS = "entenmusic_secrets"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
        const val TAG_BITS = 128
    }
}
