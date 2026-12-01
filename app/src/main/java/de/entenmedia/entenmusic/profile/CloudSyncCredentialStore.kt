package de.entenmedia.entenmusic.profile

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Device-local storage for OAuth credentials.
 *
 * Tokens are encrypted with an AES-256-GCM key held by Android Keystore. Only the
 * ciphertext and nonce are stored in private preferences. This store is deliberately
 * separate from CloudSyncSettingsStore: connection metadata is not a credential store.
 *
 * The key is device-bound and is not included in cloud snapshots or Android backups.
 */
class CloudSyncCredentialStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    @Synchronized
    fun save(
        provider: CloudSyncProviderId,
        accountId: String,
        accessToken: String,
        refreshToken: String?,
        expiresAtEpochMs: Long?
    ) {
        validateAccountId(accountId)
        require(accessToken.isNotBlank() && accessToken.length <= MAX_TOKEN_LENGTH)
        require(refreshToken == null || refreshToken.length <= MAX_TOKEN_LENGTH)
        require(expiresAtEpochMs == null || expiresAtEpochMs > 0L)

        val binding = accountBinding(provider, accountId)
        val plaintext = JSONObject()
            .put("accessToken", accessToken)
            .put("refreshToken", refreshToken)
            .put("expiresAtEpochMs", expiresAtEpochMs)
            .toString()
            .toByteArray(StandardCharsets.UTF_8)
        var encrypted: ByteArray? = null
        try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            cipher.updateAAD(binding)
            encrypted = cipher.doFinal(plaintext)
            val encoded = JSONObject()
                .put("version", ENVELOPE_VERSION)
                .put("iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
                .put("ciphertext", Base64.encodeToString(encrypted, Base64.NO_WRAP))
                .toString()
            check(preferences.edit().putString(storageKey(provider, accountId), encoded).commit()) {
                "Unable to persist encrypted provider credentials."
            }
        } finally {
            plaintext.fill(0)
            encrypted?.fill(0)
            binding.fill(0)
        }
    }

    /**
     * Returns null when no credential exists. Authentication/decryption failures are
     * surfaced so callers can request a fresh sign-in instead of treating bad data as valid.
     */
    @Synchronized
    fun read(provider: CloudSyncProviderId, accountId: String): CloudSyncCredentials? {
        validateAccountId(accountId)
        val raw = preferences.getString(storageKey(provider, accountId), null) ?: return null
        require(raw.length <= MAX_ENVELOPE_CHARS) { "Credential envelope is too large." }

        val envelope = JSONObject(raw)
        require(envelope.getInt("version") == ENVELOPE_VERSION) { "Unsupported credential envelope." }
        val iv = Base64.decode(envelope.getString("iv"), Base64.NO_WRAP)
        val ciphertext = Base64.decode(envelope.getString("ciphertext"), Base64.NO_WRAP)
        val binding = accountBinding(provider, accountId)
        var plaintext: ByteArray? = null
        try {
            require(iv.size == GCM_NONCE_BYTES && ciphertext.size in (GCM_TAG_BYTES + 1)..MAX_CIPHERTEXT_BYTES) {
                "Invalid credential envelope."
            }
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(binding)
            plaintext = cipher.doFinal(ciphertext)
            val json = JSONObject(plaintext.toString(StandardCharsets.UTF_8))
            val credentials = CloudSyncCredentials(
                accessToken = json.getString("accessToken"),
                refreshToken = json.optString("refreshToken").takeIf { it.isNotBlank() },
                expiresAtEpochMs = if (json.isNull("expiresAtEpochMs")) null else json.getLong("expiresAtEpochMs")
            )
            require(credentials.accessToken.isNotBlank() && credentials.accessToken.length <= MAX_TOKEN_LENGTH)
            require(credentials.refreshToken == null || credentials.refreshToken.length <= MAX_TOKEN_LENGTH)
            require(credentials.expiresAtEpochMs == null || credentials.expiresAtEpochMs > 0L)
            return credentials
        } finally {
            plaintext?.fill(0)
            ciphertext.fill(0)
            binding.fill(0)
        }
    }

    @Synchronized
    fun delete(provider: CloudSyncProviderId, accountId: String) {
        validateAccountId(accountId)
        check(preferences.edit().remove(storageKey(provider, accountId)).commit()) {
            "Unable to remove provider credentials."
        }
    }

    private fun validateAccountId(accountId: String) {
        require(accountId.isNotBlank() && accountId.length <= MAX_ACCOUNT_ID_LENGTH)
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setKeySize(256)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    private fun accountBinding(provider: CloudSyncProviderId, accountId: String): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(accountId.toByteArray(StandardCharsets.UTF_8))
        return "${provider.storageKey}:".toByteArray(StandardCharsets.UTF_8) + digest
    }

    private fun storageKey(provider: CloudSyncProviderId, accountId: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(accountId.toByteArray(StandardCharsets.UTF_8))
        val accountFingerprint = digest.joinToString("") { "%02x".format(it) }
        digest.fill(0)
        return "credential_${provider.storageKey}_$accountFingerprint"
    }

    private companion object {
        const val PREFERENCES_NAME = "provider_credentials_encrypted"
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "de.entenmedia.entenmusic.provider_credentials.v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val ENVELOPE_VERSION = 1
        const val GCM_NONCE_BYTES = 12
        const val GCM_TAG_BITS = 128
        const val GCM_TAG_BYTES = 16
        const val MAX_ACCOUNT_ID_LENGTH = 200
        const val MAX_TOKEN_LENGTH = 16_384
        const val MAX_CIPHERTEXT_BYTES = (MAX_TOKEN_LENGTH * 2) + 2_048
        const val MAX_ENVELOPE_CHARS = 48_000
    }
}

data class CloudSyncCredentials(
    val accessToken: String,
    val refreshToken: String?,
    val expiresAtEpochMs: Long?
) {
    fun isAccessTokenExpired(nowEpochMs: Long = System.currentTimeMillis()): Boolean =
        expiresAtEpochMs?.let { it <= nowEpochMs } ?: false
}
