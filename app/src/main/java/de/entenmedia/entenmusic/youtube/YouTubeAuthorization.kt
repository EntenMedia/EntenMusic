package de.entenmedia.entenmusic.youtube

import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.common.api.Scope

/** Least-privilege read-only OAuth scope request for the user's YouTube data. */
object YouTubeAuthorization {
    const val READ_ONLY_SCOPE = "https://www.googleapis.com/auth/youtube.readonly"

    fun createRequest(): AuthorizationRequest =
        AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(READ_ONLY_SCOPE)))
            .build()
}
