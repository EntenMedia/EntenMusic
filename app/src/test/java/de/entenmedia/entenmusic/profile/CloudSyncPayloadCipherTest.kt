package de.entenmedia.entenmusic.profile

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class CloudSyncPayloadCipherTest {
    private fun phrase() = "correct horse battery staple".toCharArray()

    @Test
    fun encryptsAndDecryptsPortablePayload() {
        val plaintext = """{"schemaVersion":1,"playbackPositions":[]}""".toByteArray()
        val encrypted = CloudSyncPayloadCipher.encrypt(plaintext, phrase())

        assertNotEquals(String(plaintext), String(encrypted))
        assertArrayEquals(plaintext, CloudSyncPayloadCipher.decrypt(encrypted, phrase()))
    }

    @Test
    fun usesFreshSaltAndNonceForEveryEncryption() {
        val plaintext = "same snapshot".toByteArray()

        val first = CloudSyncPayloadCipher.encrypt(plaintext, phrase())
        val second = CloudSyncPayloadCipher.encrypt(plaintext, phrase())

        assertNotEquals(first.toList(), second.toList())
    }

    @Test
    fun rejectsWrongRecoveryPhrase() {
        val encrypted = CloudSyncPayloadCipher.encrypt("private".toByteArray(), phrase())

        assertThrows(SecurityException::class.java) {
            CloudSyncPayloadCipher.decrypt(encrypted, "a different recovery phrase".toCharArray())
        }
    }

    @Test
    fun rejectsModifiedCiphertext() {
        val encrypted = CloudSyncPayloadCipher.encrypt("private".toByteArray(), phrase())
        encrypted[encrypted.lastIndex] = (encrypted.last().toInt() xor 1).toByte()

        assertThrows(SecurityException::class.java) {
            CloudSyncPayloadCipher.decrypt(encrypted, phrase())
        }
    }

    @Test
    fun rejectsTruncatedEnvelope() {
        assertThrows(IllegalArgumentException::class.java) {
            CloudSyncPayloadCipher.decrypt(byteArrayOf(1, 2, 3), phrase())
        }
    }
}
