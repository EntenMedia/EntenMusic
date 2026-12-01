package de.entenmedia.entenmusic.youtube

import android.content.Context
import android.content.Intent
import android.net.Uri

/** Hands playback to the official YouTube Music app, or official YouTube app. */
object YouTubePlaybackLink {
    private const val MUSIC_PACKAGE = "com.google.android.apps.youtube.music"
    private const val YOUTUBE_PACKAGE = "com.google.android.youtube"

    fun watchUrl(videoId: String): String {
        require(videoId.matches(Regex("[A-Za-z0-9_-]{11}"))) { "Invalid YouTube video ID." }
        return "https://music.youtube.com/watch?v=$videoId"
    }

    fun watchLaterUrl(): String = "https://www.youtube.com/playlist?list=WL"

    fun createWatchLaterIntent(context: Context): Intent {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(watchLaterUrl()))
        val manager = context.packageManager
        intent.setPackage(when {
            isInstalled(manager, YOUTUBE_PACKAGE) -> YOUTUBE_PACKAGE
            isInstalled(manager, MUSIC_PACKAGE) -> MUSIC_PACKAGE
            else -> null
        })
        return intent
    }

    fun createIntent(context: Context, videoId: String): Intent {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(watchUrl(videoId)))
        val manager = context.packageManager
        intent.setPackage(when {
            isInstalled(manager, MUSIC_PACKAGE) -> MUSIC_PACKAGE
            isInstalled(manager, YOUTUBE_PACKAGE) -> YOUTUBE_PACKAGE
            else -> null
        })
        return intent
    }

    @Suppress("DEPRECATION")
    private fun isInstalled(manager: android.content.pm.PackageManager, packageName: String): Boolean =
        runCatching { manager.getPackageInfo(packageName, 0) }.isSuccess
}
