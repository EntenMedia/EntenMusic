/*
 * YouTube session integration for EntenMusic.
 * The session-signing approach follows the public Kreate implementation:
 * https://github.com/knighthat/Kreate (GPL-3.0).
 * This file is distributed under GPL-3.0-or-later.
 */
package de.entenmedia.entenmusic.youtube

import java.security.MessageDigest

/**
 * A YouTube web session obtained when the user signs in to Google in the embedded
 * YouTube Music sign-in page. The password is never read by EntenMusic.
 */
data class YouTubeSession(
    val cookieHeader: String,
    val pageId: String = ""
) {
    private val cookies: Map<String, String> = cookieHeader.split(';')
        .mapNotNull { part ->
            val separator = part.indexOf('=')
            if (separator <= 0) null
            else part.substring(0, separator).trim().takeIf(String::isNotEmpty)
                ?.let { it to part.substring(separator + 1).trim() }
        }.toMap()

    val isSignedInSession: Boolean
        get() = cookies["SAPISID"] != null || cookies["__Secure-3PAPISID"] != null

    /**
     * Creates the same origin-bound SAPISID authorization value used by the
     * YouTube web session. It is generated per request and is never persisted.
     */
    fun authorizationHeader(
        origin: String = "https://music.youtube.com",
        epochSeconds: Long = System.currentTimeMillis() / 1000L
    ): String? {
        if (!isSignedInSession) return null
        return listOf(
            "SAPISIDHASH" to (cookies["SAPISID"] ?: cookies["__Secure-3PAPISID"]),
            "SAPISID1PHASH" to cookies["__Secure-1PAPISID"],
            "SAPISID3PHASH" to cookies["__Secure-3PAPISID"]
        ).mapNotNull { (scheme, value) ->
            value?.let { "$scheme ${epochSeconds}_${sha1("$epochSeconds $it $origin")}" }
        }.joinToString(" ").takeIf(String::isNotBlank)
    }

    companion object {
        fun fromCookieHeader(cookieHeader: String, pageId: String = ""): YouTubeSession? {
            val session = YouTubeSession(cookieHeader.trim(), pageId.trim())
            return session.takeIf { it.cookieHeader.isNotBlank() && it.isSignedInSession }
        }

        private fun sha1(value: String): String =
            MessageDigest.getInstance("SHA-1")
                .digest(value.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
    }
}
