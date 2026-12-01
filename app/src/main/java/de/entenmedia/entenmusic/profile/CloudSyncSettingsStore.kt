package de.entenmedia.entenmusic.profile

import android.content.Context
import org.json.JSONObject
import java.util.UUID

/**
 * Stores only connection metadata and the user's opt-in choice.
 * OAuth access/refresh tokens must never be written to these preferences.
 */
class CloudSyncSettingsStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE
    )

    @Synchronized
    fun get(profileId: String): CloudSyncSettings {
        require(profileId.isNotBlank())
        val raw = preferences.getString(key(profileId), null) ?: return CloudSyncSettings()
        return runCatching {
            val json = JSONObject(raw)
            CloudSyncSettings(
                providerId = CloudSyncProviderId.fromStorageKey(json.optString("provider")),
                providerAccountId = json.optString("accountId").takeIf { it.isNotBlank() },
                accountLabel = json.optString("accountLabel").takeIf { it.isNotBlank() },
                profileSyncId = json.optString("profileSyncId").takeIf { it.isNotBlank() },
                enabled = json.optBoolean("enabled", false),
                connectedAt = json.optLong("connectedAt").takeIf { it > 0L },
                lastSuccessfulSyncAt = json.optLong("lastSuccessfulSyncAt").takeIf { it > 0L },
                lastErrorCode = json.optString("lastErrorCode").takeIf { it.isNotBlank() }
            ).let { settings ->
                // Corrupt or incomplete connection metadata must fail closed.
                if (!settings.isConnected) CloudSyncSettings() else settings
            }
        }.getOrDefault(CloudSyncSettings())
    }

    /** Records a successful provider authorization but deliberately leaves sync disabled. */
    @Synchronized
    fun markConnected(
        profileId: String,
        providerId: CloudSyncProviderId,
        providerAccountId: String,
        accountLabel: String? = null,
        connectedAt: Long = System.currentTimeMillis(),
        linkedProfileSyncId: String? = null
    ): CloudSyncSettings {
        require(profileId.isNotBlank())
        require(providerAccountId.isNotBlank() && providerAccountId.length <= 200)
        require(connectedAt > 0L)
        require(linkedProfileSyncId == null || linkedProfileSyncId.isNotBlank() && linkedProfileSyncId.length <= 80)
        val previous = get(profileId)
        val sameAccount = previous.providerId == providerId &&
            previous.providerAccountId == providerAccountId
        val updated = CloudSyncSettings(
            providerId = providerId,
            providerAccountId = providerAccountId,
            accountLabel = accountLabel?.trim()?.take(100)?.takeIf { it.isNotEmpty() },
            profileSyncId = linkedProfileSyncId
                ?: if (sameAccount) previous.profileSyncId else UUID.randomUUID().toString(),
            enabled = false,
            connectedAt = connectedAt
        )
        persist(profileId, updated)
        return updated
    }

    /** Returns false rather than enabling sync if no valid provider connection exists. */
    @Synchronized
    fun setEnabled(profileId: String, enabled: Boolean): Boolean {
        val current = get(profileId)
        if (enabled && !CloudSyncPolicy.canEnable(current)) return false
        persist(profileId, current.copy(enabled = enabled, lastErrorCode = null))
        return true
    }

    @Synchronized
    fun recordSyncSuccess(profileId: String, syncedAt: Long = System.currentTimeMillis()) {
        val current = get(profileId)
        if (!current.isConnected || !current.enabled) return
        persist(
            profileId,
            current.copy(lastSuccessfulSyncAt = syncedAt, lastErrorCode = null)
        )
    }

    /** Store a stable error code only; never persist exception messages, URLs or tokens. */
    @Synchronized
    fun recordSyncFailure(profileId: String, errorCode: String) {
        val current = get(profileId)
        if (!current.isConnected || !current.enabled) return
        val safeCode = errorCode.filter { it.isLetterOrDigit() || it == '_' || it == '-' }.take(60)
        persist(profileId, current.copy(lastErrorCode = safeCode.ifBlank { "SYNC_FAILED" }))
    }

    /** Disconnecting disables sync but never deletes the profile's local data. */
    @Synchronized
    fun disconnect(profileId: String) {
        require(profileId.isNotBlank())
        preferences.edit().remove(key(profileId)).apply()
    }

    private fun persist(profileId: String, settings: CloudSyncSettings) {
        if (!settings.isConnected) {
            preferences.edit().remove(key(profileId)).apply()
            return
        }
        val json = JSONObject()
            .put("provider", settings.providerId?.storageKey)
            .put("accountId", settings.providerAccountId)
            .put("accountLabel", settings.accountLabel)
            .put("profileSyncId", settings.profileSyncId)
            .put("enabled", settings.enabled)
            .put("connectedAt", settings.connectedAt)
            .put("lastSuccessfulSyncAt", settings.lastSuccessfulSyncAt)
            .put("lastErrorCode", settings.lastErrorCode)
        preferences.edit().putString(key(profileId), json.toString()).apply()
    }

    private fun key(profileId: String) = "profile_cloud_sync_$profileId"

    private companion object {
        const val PREFERENCES_NAME = "profile_cloud_sync"
    }
}
