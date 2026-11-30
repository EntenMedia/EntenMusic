package de.entenmedia.entenmusic.profile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalProfileStoreTest {
    @Test
    fun preservesValidUniqueIds() {
        val profiles = listOf(
            LocalProfile("one", "Profil 1", 18),
            LocalProfile("two", "Profil 2", 16)
        )

        assertEquals(profiles, ensureUniqueProfileIds(profiles))
    }

    @Test
    fun replacesBlankAndDuplicateIds() {
        val profiles = listOf(
            LocalProfile("same", "Profil 1", 18),
            LocalProfile("same", "Profil 2", 16),
            LocalProfile("", "Profil 3", 12)
        )

        val normalized = ensureUniqueProfileIds(profiles)
        val ids = normalized.map { it.id }

        assertEquals("same", ids.first())
        assertEquals(3, ids.toSet().size)
        assertTrue(ids.all { it.isNotBlank() })
        assertEquals("Profil 2", normalized[1].name)
        assertEquals(16, normalized[1].maxAgeRating)
    }
}
