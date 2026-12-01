package de.entenmedia.entenmusic.profile

import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Portable authenticated encryption for cloud snapshots.
 *
 * The passphrase is a user-controlled EntenMusic recovery secret, not the Google password.
 * It is deliberately not stored by this class or sent to the cloud provider. Devices that
 * should share progress must be given the same secret through a separate pairing flow.
 */
object CloudSyncPayloadCipher {
    private val random = SecureRandom()

    private const val MAGIC = 0x454D4353 // "EMCS"
    private const val VERSION: Byte = 1
    private const val ITERATIONS = 180_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_LENGTH = 16
    private const val NONCE_LENGTH = 12
    private const val TAG_LENGTH_BITS = 128
    private const val HEADER_LENGTH = 4 + 1 + 4 + SALT_LENGTH + NONCE_LENGTH
    private const val MIN_ITERATIONS = 100_000
    private const val MAX_ITERATIONS = 500_000

    /** Returns a versioned envelope containing no plaintext metadata. */
    fun encrypt(plaintext: ByteArray, passphrase: CharArray): ByteArray {
        require(plaintext.isNotEmpty() && plaintext.size <= CloudSyncSnapshotCodec.MAX_PAYLOAD_BYTES)
        require(passphrase.size >= 12) { "The recovery phrase must contain at least 12 characters." }

        val salt = ByteArray(SALT_LENGTH).also(random::nextBytes)
        val nonce = ByteArray(NONCE_LENGTH).also(random::nextBytes)
        val header = ByteBuffer.allocate(HEADER_LENGTH)
            .putInt(MAGIC)
            .put(VERSION)
            .putInt(ITERATIONS)
            .put(salt)
            .put(nonce)
            .array()
        val keyBytes = deriveKey(passphrase, salt, ITERATIONS)
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(TAG_LENGTH_BITS, nonce))
            cipher.updateAAD(header)
            header + cipher.doFinal(plaintext)
        } finally {
            keyBytes.fill(0)
            passphrase.fill('\u0000')
        }
    }

    /** Authenticates the complete envelope before returning any plaintext. */
    fun decrypt(envelope: ByteArray, passphrase: CharArray): ByteArray {
        require(passphrase.size >= 12) { "The recovery phrase must contain at least 12 characters." }
        require(envelope.size > HEADER_LENGTH + 16) { "Encrypted cloud snapshot is incomplete." }
        require(envelope.size <= CloudSyncSnapshotCodec.MAX_PAYLOAD_BYTES + HEADER_LENGTH + 16) {
            "Encrypted cloud snapshot is too large."
        }

        val buffer = ByteBuffer.wrap(envelope)
        require(buffer.int == MAGIC) { "Unknown encrypted cloud snapshot format." }
        require(buffer.get() == VERSION) { "Unsupported encrypted cloud snapshot version." }
        val iterations = buffer.int
        require(iterations in MIN_ITERATIONS..MAX_ITERATIONS) { "Invalid encryption parameters." }
        val salt = ByteArray(SALT_LENGTH).also(buffer::get)
        val nonce = ByteArray(NONCE_LENGTH).also(buffer::get)
        val header = envelope.copyOfRange(0, HEADER_LENGTH)
        val ciphertext = envelope.copyOfRange(HEADER_LENGTH, envelope.size)
        val keyBytes = deriveKey(passphrase, salt, iterations)
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(TAG_LENGTH_BITS, nonce))
            cipher.updateAAD(header)
            cipher.doFinal(ciphertext)
        } catch (error: AEADBadTagException) {
            throw SecurityException("Cloud snapshot authentication failed.", error)
        } finally {
            keyBytes.fill(0)
            passphrase.fill('\u0000')
        }
    }

    private fun deriveKey(passphrase: CharArray, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(passphrase, salt, iterations, KEY_LENGTH_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(spec)
                .encoded
        } finally {
            spec.clearPassword()
        }
    }
}
