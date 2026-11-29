package de.entenmedia.entenmusic.profile

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class LocalProfile(
    val id: String,
    val name: String,
    val maxAgeRating: Int,
    val recordListeningHistory: Boolean = true
)

/**
 * Lightweight, device-local profiles. No background work, network access or polling.
 * These profiles are not authenticated accounts and must not be treated as secure identities.
 */
class LocalProfileStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        "local_profiles",
        Context.MODE_PRIVATE
    )

    @Synchronized
    fun getProfiles(): List<LocalProfile> {
        val raw = preferences.getString(KEY_PROFILES, null)
        if (raw.isNullOrBlank()) return migrateLegacyProfile()
        return runCatching {
            val json = JSONArray(raw)
            buildList {
                for (index in 0 until json.length()) {
                    val item = json.optJSONObject(index) ?: continue
                    val rating = item.optInt("maxAgeRating", 18)
                    add(
                        LocalProfile(
                            id = item.optString("id").ifBlank { UUID.randomUUID().toString() },
                            name = item.optString("name").ifBlank { "Profil " + (index + 1) }.take(40),
                            maxAgeRating = rating.takeIf { it in VALID_RATINGS } ?: 18,
                            recordListeningHistory = item.optBoolean("recordListeningHistory", true)
                        )
                    )
                }
            }.ifEmpty { listOf(defaultProfile()).also(::persistProfiles) }
        }.getOrElse {
            listOf(defaultProfile()).also(::persistProfiles)
        }
    }

    @Synchronized
    fun getActiveProfile(): LocalProfile {
        val profiles = getProfiles()
        val activeId = preferences.getString(KEY_ACTIVE_PROFILE, null)
        return profiles.firstOrNull { it.id == activeId } ?: profiles.first().also {
            preferences.edit().putString(KEY_ACTIVE_PROFILE, it.id).apply()
        }
    }

    @Synchronized
    fun createProfile(name: String): LocalProfile? {
        val cleanName = name.trim().take(40)
        if (cleanName.isEmpty()) return null
        val profiles = getProfiles().toMutableList()
        if (profiles.size >= MAX_PROFILES) return null
        val profile = LocalProfile(UUID.randomUUID().toString(), cleanName, 18)
        profiles += profile
        persistProfiles(profiles)
        preferences.edit().putString(KEY_ACTIVE_PROFILE, profile.id).apply()
        return profile
    }

    @Synchronized
    fun setActiveProfile(profileId: String): Boolean {
        if (getProfiles().none { it.id == profileId }) return false
        preferences.edit().putString(KEY_ACTIVE_PROFILE, profileId).apply()
        return true
    }

    @Synchronized
    fun updateActiveProfile(name: String? = null, maxAgeRating: Int? = null, recordListeningHistory: Boolean? = null) {
        val active = getActiveProfile()
        val updated = active.copy(
            name = name?.trim()?.take(40)?.takeIf { it.isNotEmpty() } ?: active.name,
            maxAgeRating = maxAgeRating?.takeIf { it in VALID_RATINGS } ?: active.maxAgeRating,
            recordListeningHistory = recordListeningHistory ?: active.recordListeningHistory
        )
        persistProfiles(getProfiles().map { if (it.id == active.id) updated else it })
    }

    private fun migrateLegacyProfile(): List<LocalProfile> {
        val legacyName = preferences.getString("profile_name", "Mein Profil") ?: "Mein Profil"
        val legacyRating = preferences.getInt("max_age_rating", 18)
            .takeIf { it in VALID_RATINGS } ?: 18
        val profile = LocalProfile(UUID.randomUUID().toString(), legacyName.take(40), legacyRating)
        persistProfiles(listOf(profile))
        preferences.edit().putString(KEY_ACTIVE_PROFILE, profile.id).apply()
        return listOf(profile)
    }

    private fun defaultProfile() = LocalProfile(UUID.randomUUID().toString(), "Mein Profil", 18)

    private fun persistProfiles(profiles: List<LocalProfile>) {
        val json = JSONArray()
        profiles.forEach { profile ->
            json.put(
                JSONObject()
                    .put("id", profile.id)
                    .put("name", profile.name)
                    .put("maxAgeRating", profile.maxAgeRating)
                    .put("recordListeningHistory", profile.recordListeningHistory)
            )
        }
        preferences.edit().putString(KEY_PROFILES, json.toString()).apply()
    }

    companion object {
        private const val KEY_PROFILES = "profiles_json"
        private const val KEY_ACTIVE_PROFILE = "active_profile_id"
        private const val MAX_PROFILES = 10
        private val VALID_RATINGS = setOf(0, 6, 12, 16, 18)
    }
}
