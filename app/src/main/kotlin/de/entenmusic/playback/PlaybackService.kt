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
package de.entenmusic.playback

import de.entenmusic.alarm.AlarmSettings
import de.entenmusic.audio.SongFade
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import me.knighthat.kreate3.constant.StreamQuality
import me.knighthat.kreate3.preferences.Preferences
import de.entenmusic.audio.streamQualityFor
import android.net.ConnectivityManager
import de.entenmusic.widget.PlayerWidget
import android.content.Intent
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.RingtoneManager
import android.net.Uri
import androidx.annotation.OptIn
import coil3.request.allowHardware
import coil3.toBitmap
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.hls.HlsMediaSource
import de.entenmusic.download.DownloadCache
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.SettableFuture
import androidx.media3.session.MediaSession.MediaItemsWithStartPosition
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.widget.Toast
import co.touchlab.kermit.Logger
import de.entenmusic.radio.RadioIds
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import de.entenmusic.R
import de.entenmusic.audio.AudioEffectsController
import de.entenmusic.audio.AudioSettings
import de.entenmusic.smarthome.SmartHomeWebhook
import de.entenmusic.audio.LoudnessLeveler
import de.entenmusic.audio.ReplayGain
import de.entenmusic.audio.SoftwareEqualizer
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import me.knighthat.kreate3.provider.youtube.YouTubeProvider
import org.koin.android.ext.android.inject

internal const val SCHEME = "entenmusic"
internal const val HOST_YOUTUBE = "youtube"
internal const val HOST_SUBSONIC = "opensubsonic"

/** The command of the controllers to set the repeat, [ARG_REPEAT] is the ordinal of a [Repeat]. */
internal const val COMMAND_SET_REPEAT = "de.entenmusic.SET_REPEAT"
internal const val ARG_REPEAT = "repeat"

/** The command of the controllers to set the sleep timer, [ARG_SLEEP_MINUTES] `0` turns it off. */
internal const val COMMAND_SET_SLEEP = "de.entenmusic.SET_SLEEP"
internal const val ARG_SLEEP_MINUTES = "minutes"

/** [ARG_SLEEP_MINUTES] for a timer that pauses when the song that plays now has ended. */
internal const val SLEEP_TRACK_END = -1

/** The command to set speed, pitch and the skipping of silence, see the `ARG_` values. */
internal const val COMMAND_SET_TEMPO = "de.entenmusic.SET_TEMPO"
internal const val ARG_SPEED = "speed"
internal const val ARG_PITCH = "pitch"
internal const val ARG_SKIP_SILENCE = "skip_silence"
internal const val EXTRA_SPEED = "tempo_speed"
internal const val EXTRA_PITCH = "tempo_pitch"
internal const val EXTRA_SKIP_SILENCE = "skip_silence"
internal const val EXTRA_SLEEP_TRACK_END = "sleep_track_end"

/** The session extra with when the sleep timer ends, in [android.os.SystemClock.elapsedRealtime]. */
internal const val EXTRA_SLEEP_ENDS_AT = "sleep_ends_at"

private const val TICK_MS = 1_000L
private const val BUFFER_MIN_MS = 60_000
private const val BUFFER_MAX_MS = 120_000
private const val BUFFER_FOR_PLAYBACK_MS = 2_500
private const val BUFFER_AFTER_REBUFFER_MS = 5_000
private const val SCREEN_OFF_CHECK_MS = 5_000L
private const val FADE_TICK_MS = 100L
private const val CROSSFADE_TICK_MS = 25L
private const val WIDGET_COVER_PX = 200
private const val RAMP_START = 0.05f
private const val RAMP_TICK_MS = 500L
private const val CROSSFADE_PREPARE_MS = 4_000L
private const val MIN_CROSSFADE_MS = 1_000L
private const val CROSSFADE_MAX_BACKWARD_DRIFT_MS = 40L
private const val CROSSFADE_MAX_AHEAD_WAIT_MS = 1_500L
private const val CROSSFADE_START_TIMEOUT_MS = 250L

/** The session extra that says the song's repeat is the single one. */
internal const val EXTRA_REPEAT_ONCE = "repeat_once"

/** How much of a song the player loads before it checks whether to go on, see [buildPlayer]. */
private const val CHECK_INTERVAL_BYTES = 128 * 1024

/** The address a queued song carries until the player opens it, see [StreamPicker]. */
internal fun songUri(songId: String): Uri =
    Uri.Builder().scheme(SCHEME).authority(HOST_YOUTUBE).appendPath(songId).build()

/** The address a song of any source carries until the player opens it. */
internal fun uriForId(id: String): Uri =
    SongIds.serverIdOf(id)?.let(::serverSongUri) ?: de.entenmusic.device.DeviceMusic.uriOf(id) ?: songUri(id)

/** The address a song of the OpenSubsonic server carries, the server is asked for its stream when it plays. */
internal fun serverSongUri(songId: String): Uri =
    Uri.Builder().scheme(SCHEME).authority(HOST_SUBSONIC).appendPath(songId).build()

/**
 * Plays the queue: the player, its session (which the notification, the lock screen, headsets and
 * later Android Auto talk to) and nothing else. The service runs while the app shows or plays, and
 * ends itself when the task is removed with nothing playing, so it is never idle in the
 * background.
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaLibraryService() {

    private val youTube: YouTubeProvider by inject()
    private val subsonic: me.knighthat.kreate3.provider.opensubsonic.OpenSubsonicProvider by inject()
    private val downloads: DownloadCache by inject()
    private val songCache: SongCache by inject()
    // Takes over where the system equalizer refuses to start
    private val softEqualizer = SoftwareEqualizer()
    private val softBoost = de.entenmusic.audio.SoftwareBoost()
    private val analyzer by lazy { WaveformAnalyzer(downloads.cache, cacheDir) }
    private val recorder: PlayRecorder by inject()
    private val audioSettings: AudioSettings by inject()
    private val playerStyle: PlayerStyleSettings by inject()
    private val smartHome: SmartHomeWebhook by inject()
    private val effects = AudioEffectsController()
    private val userSongs: me.knighthat.kreate3.database.repository.UserSongRepository by inject()
    private val songStore: de.entenmusic.library.SongStore by inject()
    private val reactions by lazy { NotificationReactions(userSongs, songStore, youTube) }
    private val currentSongId = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    /** The cut of a loud song, part of the player's volume, the fade of the sleep timer is the other. */
    private var levelVolume = 1f
    /** The current song's loudness boost in millibels, mirrored onto an isolated crossfade player. */
    private var levelBoostMb = 0

    /** The fade between songs, 1 outside it, see [SongFade]. Part of the player's volume too. */
    private var fadeGain = 1f
    private var fadeJob: Job? = null
    private val timer = PlayTimer()
    private val repeatOnce = RepeatOnce()
    private val sleepTimer = SleepTimer()
    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var sleepJob: Job? = null
    private var exo: ExoPlayer? = null
    private var sleepAtTrackEnd = false
    private var tempoSpeed = 1f
    private var tempoPitch = 1f
    private var skipSilence = false

    /** 0 while a Cast device plays the sound, the phone's player then runs without it. */
    private var castMute = 1f

    /** Rises from quiet to 1 while the alarm gets louder, 1 otherwise. */
    private var alarmGain = 1f
    private var rampJob: Job? = null
    private var cast: CastBridge? = null

    private val library: BrowseLibrary by inject()
    private val voice: VoiceSearch by inject()
    private var session: MediaLibrarySession? = null

    companion object {
        /** Sent by [AlarmReceiver] when the alarm rings. */
        const val ACTION_ALARM = "de.entenmusic.playback.ALARM"

        /** A pause this long ends the play for the history, a later start is a new play. */
        private const val PAUSE_ENDS_PLAY_MS = 20_000L
        private const val LIVE_TICK_MS = 5_000L

        /** How long a new headset gets before the audio output is built again for it. */
        private const val ROUTE_SETTLE_MS = 700L

        /** Window in which removing and re-adding the same headset is treated as re-enumeration. */
        private const val RECONNECT_GRACE_MS = 10_000L
    }
    private lateinit var picker: StreamPicker
    private var queuePersistence: QueuePersistence? = null

    /** The song whose refused address was asked again once, so a second refusal moves on. */
    private var retriedId: String? = null

    /** Songs that failed one after the other, to stop a repeating queue where none plays. */
    private var failedInARow = 0

    override fun onCreate() {
        super.onCreate()

        picker = StreamPicker(ask = { songId, refused -> youTube.stream(songId, refused, streamQuality()) })
        val player = buildPlayer()
        exo = player
        player.addListener(ErrorHandler(player))
        player.addListener(TrackEndSleepWatcher())
        player.addListener(PlayCounter())
        player.addListener(RepeatWatcher())
        player.addListener(SoundWatcher())
        player.addListener(WidgetWatcher())
        player.addListener(DiscordWatcher())
        player.addListener(LevelRecorder(player))
        player.addListener(SmartHomeWatcher())
        effects.attach(player.audioSessionId)
        player.addListener(FadeWatcher())
        audioSettings.state
            .map { it.dataSaver }
            .distinctUntilChanged()
            .drop(1)
            // The next song is asked for in the new quality, the one playing keeps its stream
            .onEach { picker.forgetAll() }
            .launchIn(mainScope)
        audioSettings.state
            .distinctUntilChanged { old, new ->
                old.equalizerEnabled == new.equalizerEnabled &&
                    old.preset == new.preset &&
                    old.loudnessLeveling == new.loudnessLeveling &&
                    old.boostPercent == new.boostPercent
            }
            .onEach { applySound() }
            .launchIn(mainScope)
        audioSettings.state
            .map { it.fadeSeconds }
            .distinctUntilChanged()
            .onEach { restartFade(force = true) }
            .launchIn(mainScope)
        session = MediaLibrarySession.Builder(this, player, SessionCallback()).build()
        watchReactionButtons(player)
        val settings = PlayerSettings(this)
        applyTempo(settings.speed, settings.pitch, settings.skipSilence)
        queuePersistence = QueuePersistence(player, java.io.File(noBackupFilesDir, "queue.json"), mainScope) { settings.keepQueue }
            .also {
                it.restore()
                it.start()
            }
        watchOutputDevices()
        cast = CastBridge(this, player, picker, mainScope) { active ->
            castMute = if (active) 0f else 1f
            applySound()
        }.also { it.start() }
    }

    private var deviceCallback: AudioDeviceCallback? = null

    /**
     * A headset that is plugged in or connected while a song plays can leave the sound on one side
     * (seen on a Redmi Pad Pro: nearly all of it left, the right ear almost silent, until another
     * app played). The player's audio output is then built again for the new device, at the same
     * place in the song. This cannot be tested without such a device, the log says what happened.
     */
    private fun watchOutputDevices() {
        val audio = getSystemService(AudioManager::class.java) ?: return
        // The equalizer remembered for the kind of output follows the output
        audioSettings.outputChanged(de.entenmusic.audio.OutputKind.current(audio))
        val knownHeadsets = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .filter { it.isSink && it.isHeadset() }
            .associateTo(HashMap()) { it.id to it.deviceKey() }
        val removedAt = HashMap<String, Long>()
        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
                audioSettings.outputChanged(de.entenmusic.audio.OutputKind.current(audio))
                val now = SystemClock.elapsedRealtime()
                var shouldRebuild = false
                addedDevices.forEach { device ->
                    if (!device.isSink || !device.isHeadset() || knownHeadsets.containsKey(device.id)) return@forEach
                    val key = device.deviceKey()
                    val sameActive = knownHeadsets.containsValue(key)
                    val recent = removedAt.remove(key)?.let { now - it < RECONNECT_GRACE_MS } == true
                    knownHeadsets[device.id] = key
                    if (!sameActive && !recent) shouldRebuild = true
                }
                if (shouldRebuild && isScreenOn()) rebuildAudioOutput()
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
                val now = SystemClock.elapsedRealtime()
                removedDevices.forEach { device ->
                    knownHeadsets.remove(device.id)?.let { key ->
                        if (!knownHeadsets.containsValue(key)) removedAt[key] = now
                    }
                }
                audioSettings.outputChanged(de.entenmusic.audio.OutputKind.current(audio))
            }
        }
        audio.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper()))
        deviceCallback = callback
    }

    private fun isScreenOn(): Boolean =
        getSystemService(PowerManager::class.java)?.isInteractive ?: true

    private fun AudioDeviceInfo.deviceKey(): String {
        val deviceAddress = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) address else ""
        return "$type|$productName|$deviceAddress"
    }

    private fun AudioDeviceInfo.isHeadset(): Boolean = when (type) {
        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        AudioDeviceInfo.TYPE_USB_HEADSET,
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        AudioDeviceInfo.TYPE_BLE_HEADSET,
        -> true
        else -> false
    }

    private var rebuildJob: Job? = null

    /** Stops and prepares the player again at the same place, so it opens a new audio output. */
    private fun rebuildAudioOutput() {
        rebuildJob?.cancel()
        rebuildJob = mainScope.launch {
            delay(ROUTE_SETTLE_MS) // the system needs a moment to set the new device up
            // Never interrupt active Bluetooth/headset playback when the screen is off or paused
            if (!isScreenOn()) return@launch
            val player = exo ?: return@launch
            if (!player.playWhenReady || player.mediaItemCount == 0 ||
                player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED
            ) return@launch
            val index = player.currentMediaItemIndex
            val position = player.currentPosition
            val playWhenReady = player.playWhenReady
            player.stop()
            player.seekTo(index, position)
            player.prepare()
            player.playWhenReady = playWhenReady
            effects.attach(player.audioSessionId)
            applySound()
        }
    }

    /**
     * While a song plays, ten times a second the loudness of the sound is noted for the place in
     * the song, see [Waveforms]. Nothing runs while the player is paused.
     */
    private inner class LevelRecorder(private val player: Player) : Player.Listener {
        private var job: Job? = null

        /** Only two of the progress styles draw the loudness, for the others nothing is measured. */
        private fun wanted() =
            playerStyle.style.value.progress.let { it == ProgressStyle.BARS || it == ProgressStyle.WAVE }

        // A song that is downloaded as a whole gets its waveform before it is heard
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (wanted()) analyzer.analyze(mediaItem?.mediaId)
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            job?.cancel()
            job = null
            if (!isPlaying) return
            LevelTap.take()
            job = mainScope.launch {
                val power = getSystemService(android.os.PowerManager::class.java)
                while (true) {
                    // Nobody sees the waveform with the screen off: then it only looks again every few
                    // seconds instead of waking the processor ten times a second
                    if (!power.isInteractive || !wanted()) {
                        delay(SCREEN_OFF_CHECK_MS)
                        LevelTap.take()
                        continue
                    }
                    delay(Waveform.BUCKET_MS)
                    Waveforms.record(
                        player.currentMediaItem?.mediaId, player.currentPosition, player.duration, LevelTap.take()
                    )
                }
            }
        }
    }

    /** Tells the home screen widget what plays, only when the song or the playing state changes. */
    /** Tells the smart home's webhook what the player does, see [SmartHomeWebhook]. */
    private inner class SmartHomeWatcher : Player.Listener {

        override fun onIsPlayingChanged(isPlaying: Boolean) = send(if (isPlaying) "play" else "pause", isPlaying)

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (mediaItem != null) send("song", session?.player?.isPlaying == true)
        }

        private fun send(event: String, playing: Boolean) {
            val metadata = session?.player?.mediaMetadata
            smartHome.notify(event, metadata?.title?.toString(), metadata?.artist?.toString(), playing)
        }
    }

    /** Tells Discord what plays, see [de.entenmusic.discord.DiscordPresence]. */
    private inner class DiscordWatcher : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            if (!events.containsAny(
                    Player.EVENT_MEDIA_METADATA_CHANGED, Player.EVENT_IS_PLAYING_CHANGED, Player.EVENT_MEDIA_ITEM_TRANSITION,
                    Player.EVENT_POSITION_DISCONTINUITY,
                )
            ) return
            if (!me.knighthat.kreate3.preferences.Preferences.DISCORD_PRESENCE.value) {
                de.entenmusic.discord.DiscordPresence.stop()
                return
            }
            val meta = player.mediaMetadata
            val title = meta.title?.toString()
            if (!player.isPlaying || title.isNullOrBlank()) {
                de.entenmusic.discord.DiscordPresence.clear()
                return
            }
            val start = System.currentTimeMillis() - player.currentPosition
            val length = player.duration.takeIf { it > 0 } ?: 0L
            de.entenmusic.discord.DiscordPresence.show(title, meta.artist?.toString().orEmpty(), start, if (length > 0) start + length else 0L)
        }
    }

    private inner class WidgetWatcher : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            if (!events.containsAny(
                    Player.EVENT_MEDIA_METADATA_CHANGED, Player.EVENT_IS_PLAYING_CHANGED, Player.EVENT_MEDIA_ITEM_TRANSITION
                )
            ) return
            val meta = player.mediaMetadata
            val next = if (player.hasNextMediaItem()) player.getMediaItemAt(player.nextMediaItemIndex).mediaMetadata.title?.toString() else null
            val song = meta.title?.toString()
            val same = song == widgetSong
            PlayerWidget.publish(
                this@PlaybackService,
                song,
                meta.artist?.toString(),
                player.isPlaying,
                next = next,
                // The cover stays while the same song goes on, a new song loads its own
                keepCover = same,
            )
            radioWidget(player)
            if (!same) {
                widgetSong = song
                val art = meta.artworkUri
                if (art != null) mainScope.launch {
                    val bitmap = try {
                        val request = coil3.request.ImageRequest.Builder(this@PlaybackService)
                            .data(art.toString()).size(WIDGET_COVER_PX).allowHardware(false).build()
                        (coil3.SingletonImageLoader.get(this@PlaybackService).execute(request) as? coil3.request.SuccessResult)
                            ?.image?.toBitmap()
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }
                    if (bitmap != null && widgetSong == song) {
                        PlayerWidget.publish(this@PlaybackService, song, meta.artist?.toString(), player.isPlaying, next = next, cover = bitmap)
                    }
                }
            }
        }
    }

    private var widgetSong: String? = null
    private var widgetStation: String? = null

    /** Tells the radio widget which station plays, or that something else does. */
    private fun radioWidget(player: Player) {
        val id = player.currentMediaItem?.mediaId
        if (!RadioIds.isRadio(id)) {
            de.entenmusic.widget.RadioWidget.stopped(this)
            return
        }
        val stationId = id!!.removePrefix(RadioIds.PREFIX)
        val changed = stationId != widgetStation || !de.entenmusic.widget.RadioWidget.shows(this, stationId)
        de.entenmusic.widget.RadioWidget.publish(this, stationId, player.isPlaying)
        if (!changed) return
        widgetStation = stationId
        val logo = player.mediaMetadata.artworkUri
        if (logo == null) {
            de.entenmusic.widget.RadioWidget.publish(this, stationId, player.isPlaying, null, keepLogo = false)
            return
        }
        mainScope.launch {
            val bitmap = try {
                val request = coil3.request.ImageRequest.Builder(this@PlaybackService)
                    .data(logo.toString()).size(WIDGET_COVER_PX).allowHardware(false).build()
                (coil3.SingletonImageLoader.get(this@PlaybackService).execute(request) as? coil3.request.SuccessResult)
                    ?.image?.toBitmap()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (widgetStation == stationId) {
                de.entenmusic.widget.RadioWidget.publish(this@PlaybackService, stationId, player.isPlaying, bitmap, keepLogo = false)
            }
        }
    }

    /** The quality the person chose for the server, one for networks that are metered and one for the others. */
    private fun serverQuality(): StreamQuality {
        val metered = getSystemService(ConnectivityManager::class.java)?.isActiveNetworkMetered ?: false
        return if (metered) Preferences.OPEN_SUBSONIC_QUALITY_MOBILE.value else Preferences.OPEN_SUBSONIC_QUALITY_WIFI.value
    }

    /** The quality to ask for: lower when the data saver says so for the network in use. */
    private fun streamQuality(): StreamQuality {
        val metered = getSystemService(ConnectivityManager::class.java)?.isActiveNetworkMetered ?: false
        return streamQualityFor(audioSettings.state.value.dataSaver, metered)
    }

    /** `true` from the start of an alarm until its first song plays, see [startAlarm]. */
    private var alarmArmed = false

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_ALARM) startAlarm()
        return super.onStartCommand(intent, flags, startId)
    }

    /**
     * Plays the playlist of the alarm. When there is none, it is empty, or none of its songs plays
     * (no network, say), the alarm sound of the phone plays instead, so the alarm is never silent.
     */
    private fun startAlarm() {
        val player = session?.player ?: return
        mainScope.launch {
            val playlistId = AlarmSettings(this@PlaybackService).read().playlistId
            val items = if (playlistId > 0) {
                try {
                    library.playlistQueue(playlistId)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Exception) {
                    emptyList()
                }
            } else emptyList()

            if (items.isEmpty()) {
                playAlarmSound(player)
                return@launch
            }
            startRamp()
            alarmArmed = true
            failedInARow = 0
            player.shuffleModeEnabled = false
            player.repeatMode = Player.REPEAT_MODE_ALL
            player.setMediaItems(items, 0, 0L)
            player.prepare()
            player.play()
        }
    }

    /** Makes the alarm louder over the time chosen in the alarm's settings. */
    private fun startRamp() {
        rampJob?.cancel()
        val seconds = AlarmSettings(this).read().rampSeconds
        if (seconds <= 0) {
            alarmGain = 1f
            return
        }
        alarmGain = RAMP_START
        applySound()
        rampJob = mainScope.launch {
            val began = SystemClock.elapsedRealtime()
            while (alarmGain < 1f) {
                val t = (SystemClock.elapsedRealtime() - began).toFloat() / (seconds * 1000f)
                alarmGain = (RAMP_START + (1f - RAMP_START) * t).coerceAtMost(1f)
                applySound()
                delay(RAMP_TICK_MS)
            }
        }
    }

    private fun playAlarmSound(player: Player) {
        startRamp()
        alarmArmed = false
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        player.shuffleModeEnabled = false
        player.repeatMode = Player.REPEAT_MODE_ONE
        player.setMediaItem(MediaItem.fromUri(uri))
        player.prepare()
        player.play()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? =
        session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0)
            stopSelf()
    }

    override fun onDestroy() {
        deviceCallback?.let { getSystemService(AudioManager::class.java)?.unregisterAudioDeviceCallback(it) }
        deviceCallback = null
        stopTail()
        cast?.release()
        de.entenmusic.discord.DiscordPresence.stop()
        cast = null
        queuePersistence?.saveNow()
        queuePersistence?.stop()
        queuePersistence = null
        mainScope.cancel()
        effects.release()
        recorder.record(timer.finish(SystemClock.elapsedRealtime()))
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    /** The way songs are opened, for the player and for the short player of a crossfade. */
    private fun newMediaSourceFactory(): RoutingMediaSourceFactory {
        val dataSources = playbackDataSources(
            downloads.cache,
            songCache.cache,
            // Files that other apps open with EntenMusic (content addresses) are read by the default source
            DefaultDataSource.Factory(this, streamDataSources(youTube, picker, subsonic, ::serverQuality)),
            // The songs heard are kept per quality: the one of YouTube, the one of the server
            quality = { streamQuality().name + "/" + serverQuality().name },
            useSongCache = { songCache.enabled },
        )
        return RoutingMediaSourceFactory(
            ProgressiveMediaSource.Factory(dataSources)
                .setContinueLoadingCheckIntervalBytes(CHECK_INTERVAL_BYTES),
            HlsMediaSource.Factory(dataSources),
        )
    }

    /** The renderers with the app's own sound processing, for the player and the one of a crossfade. */
    private fun soundRenderers(vararg processors: AudioProcessor) = object : DefaultRenderersFactory(this) {
        override fun buildAudioSink(
            context: Context,
            enableFloatOutput: Boolean,
            enableAudioTrackPlaybackParams: Boolean,
        ): AudioSink? = DefaultAudioSink.Builder(context)
            .setAudioProcessors(arrayOf(*processors))
            .build()
    }

    private fun buildPlayer(): ExoPlayer {
        // The sound passes a processor that only looks at its loudness, for the progress display
        val renderers = soundRenderers(softEqualizer, softBoost, PeakProcessor())
        return ExoPlayer.Builder(this, renderers)
            .setMediaSourceFactory(newMediaSourceFactory())
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setLoadControl(batchedLoadControl())
            .build()
    }

    /**
     * Loads far ahead in few, larger bursts: the mobile radio stays in its high-power state for a while
     * after each transfer, so many small loads cost more energy than a few big ones.
     */
    private fun batchedLoadControl() = androidx.media3.exoplayer.DefaultLoadControl.Builder()
        .setBufferDurationsMs(BUFFER_MIN_MS, BUFFER_MAX_MS, BUFFER_FOR_PLAYBACK_MS, BUFFER_AFTER_REBUFFER_MS)
        .build()

    /** Whether the phone has a connection to the internet at all (airplane mode, no network: no). */
    private fun hasInternet(): Boolean {
        val manager = getSystemService(android.net.ConnectivityManager::class.java) ?: return true
        val capabilities = manager.getNetworkCapabilities(manager.activeNetwork) ?: return false
        return capabilities.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    /**
     * What the player does when a song fails: YouTube refusing the address (403) asks once more
     * without the client that gave it, anything else moves on to the next song. The song at the end
     * of the queue stays failed, the screen shows it.
     */
    private inner class ErrorHandler(private val player: Player) : Player.Listener {

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY) {
                retriedId = null
                failedInARow = 0
                alarmArmed = false
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val id = player.currentMediaItem?.mediaId
            Logger.w(error, "Playback") { "Song $id failed: ${error.errorCodeName}" }

            val refused =
                (error.cause as? HttpDataSource.InvalidResponseCodeException)?.responseCode == 403
            if (id != null && refused && retriedId != id) {
                retriedId = id
                picker.refuse(id)
                player.prepare()
                return
            }

            // With repeat on, a queue whose songs all fail would go round forever
            failedInARow++
            // Without internet every online song fails the same way: after two the player stays, so the
            // message comes at once and not after the whole queue went by (downloaded songs are still reachable by hand)
            // Same with the offline mode: a queue of songs that are not downloaded fails song by song
            val network = error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
                me.knighthat.kreate3.preferences.Preferences.OFFLINE_MODE.value ||
                !hasInternet()
            if (failedInARow >= player.mediaItemCount || (network && failedInARow >= 2)) {
                // An alarm that can't play its songs rings with the sound of the phone
                if (alarmArmed) playAlarmSound(player)
                return
            }

            if (player.hasNextMediaItem()) {
                player.seekToNextMediaItem()
                player.prepare()
            }
        }
    }

    /** Tells [timer] what the player does and writes each finished play into the history. */
    private inner class PlayCounter : Player.Listener {

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val now = SystemClock.elapsedRealtime()
            recorder.record(timer.songChanged(mediaItem?.mediaId, now))
        }

        private var pauseJob: Job? = null
        private var liveJob: Job? = null

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            timer.playingChanged(isPlaying, SystemClock.elapsedRealtime())
            pauseJob?.cancel()
            pauseJob = null
            liveJob?.cancel()
            liveJob = null
            if (isPlaying) {
                // The history shows a song as soon as it played 10 seconds, not when it ends
                liveJob = mainScope.launch {
                    while (true) {
                        delay(LIVE_TICK_MS)
                        recorder.live(timer.peek(SystemClock.elapsedRealtime()))
                    }
                }
                return
            }
            // A song that stays paused is over for the history: the system can end the app while the
            // player is paused without the service being told, and the play would be lost. A short
            // pause stays one play; a play after a long pause counts as a new one
            pauseJob = mainScope.launch {
                delay(PAUSE_ENDS_PLAY_MS)
                if (session?.player?.playWhenReady == false) {
                    recorder.record(timer.finish(SystemClock.elapsedRealtime()))
                }
            }
        }
    }

    /** Ends the single repeat of a song, see [RepeatOnce], and tells the controllers about it. */
    private inner class RepeatWatcher : Player.Listener {

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (repeatOnce.transitioned()) {
                session?.player?.repeatMode = Player.REPEAT_MODE_OFF
                publishRepeat()
            }
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            // Set from outside (a headset, Android Auto) rather than by the command below
            repeatOnce.playerModeChanged(repeatMode)
            publishRepeat()
        }
    }

    /** The ReplayGain in the tags of the song that plays, `null` when it has none. */
    private fun replayGainOf(player: Player): Double? {
        for (group in player.currentTracks.groups) {
            if (group.type != C.TRACK_TYPE_AUDIO) continue
            for (index in 0 until group.length) {
                ReplayGain.gainDb(group.getTrackFormat(index).metadata)?.let { return it }
            }
        }
        return null
    }

    /** Puts the sound settings and the loudness of the current song on the player. */
    private fun applySound() {
        // The equalizer is always there: the system's, or when the device refuses it the one in the sound
        audioSettings.setEqualizerAvailable(true)
        val player = session?.player ?: return
        val state = audioSettings.state.value
        effects.applyEqualizer(state.equalizerEnabled, state.preset)
        softEqualizer.set(state.equalizerEnabled && !effects.equalizerAvailable, state.preset)

        val id = player.currentMediaItem?.mediaId
        val level = if (state.loudnessLeveling && id != null)
            // What YouTube says; for a file of the device its ReplayGain tags (the gain asked for is the loudness the other way round)
            LoudnessLeveler.level(picker.loudnessOf(id) ?: replayGainOf(player)?.let { -it })
        else
            LoudnessLeveler.Level.NONE
        levelVolume = level.volume
        levelBoostMb = level.boostMb
        // While the sleep timer fades the music out it sets the volume itself
        if (!sleepTimer.isActive) player.volume = castMute * alarmGain * levelVolume * fadeGain
        // The user's own boost above the device maximum is done in the sound itself, the system effect
        // only evens out the loudness of the songs
        softBoost.set(state.boostPercent)
        effects.applyBoost(level.boostMb)
    }

    /** Sets the fade again whenever the position or the playing state jumps. */
    private inner class FadeWatcher : Player.Listener {
        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int,
        ) {
            if (reason == Player.DISCONTINUITY_REASON_SEEK && !handoffActive) {
                val sameItem = oldPosition.mediaItemIndex == newPosition.mediaItemIndex &&
                    oldPosition.mediaItem?.mediaId == newPosition.mediaItem?.mediaId
                if (sameItem) {
                    skipFadeInMediaId = null
                    stopTail()
                }
                restartFade(force = sameItem)
            }
        }

        override fun onEvents(player: Player, events: Player.Events) {
            if (events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION) && !handoffActive && !crossing) {
                val currentId = player.currentMediaItem?.mediaId
                if (currentId != skipFadeInMediaId) skipFadeInMediaId = null
            }
            if (events.containsAny(
                    Player.EVENT_IS_PLAYING_CHANGED,
                    Player.EVENT_MEDIA_ITEM_TRANSITION,
                    Player.EVENT_TIMELINE_CHANGED,
                    Player.EVENT_REPEAT_MODE_CHANGED,
                )
            ) {
                val force = events.containsAny(
                    Player.EVENT_MEDIA_ITEM_TRANSITION,
                    Player.EVENT_REPEAT_MODE_CHANGED,
                )
                restartFade(force = force)
            }
            // Loading the next song is no pause, the old one goes on meanwhile
            val loading = player.playWhenReady && player.playbackState == Player.STATE_BUFFERING &&
                player.playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_NONE
            if (!handoffActive &&
                events.containsAny(Player.EVENT_IS_PLAYING_CHANGED, Player.EVENT_PLAY_WHEN_READY_CHANGED) &&
                !player.isPlaying && !loading
            ) stopTail()
        }
    }

    private var crossJob: Job? = null
    private var tailJob: Job? = null
    private var tail: ExoPlayer? = null
    private var crossing = false
    private var handoffActive = false
    private var crossfadingKey: String? = null
    private var skipFadeInMediaId: String? = null

    private fun releaseTail() {
        tailJob?.cancel()
        tailJob = null
        tail?.release()
        tail = null
        handoffActive = false
        if (crossing) {
            crossing = false
            setFade(1f)
        }
    }

    private fun stopTail() {
        crossJob?.cancel()
        crossJob = null
        crossfadingKey = null
        releaseTail()
    }

    /**
     * Crossfade: shortly before the song ends a second player on its own audio session is prepared
     * exactly at the fade start. When both players line up without jumping backwards, the second
     * player plays the end of the old song and fades it out while the main player switches to the
     * next song and fades it in with equal power. Without a next song, with repeat-one, the sleep
     * timer at the song's end, Cast, or if the second player isn't ready in time, the song fades
     * out on its own without repeating audio.
     */
    private fun scheduleCrossfade(force: Boolean = false) {
        val player = session?.player ?: return
        val fadeSetting = audioSettings.state.value.fadeSeconds * 1000L
        if (fadeSetting <= 0) {
            stopTail()
            return
        }
        val item = player.currentMediaItem ?: run {
            stopTail()
            return
        }
        val duration = player.duration
        val nextIndex = if (player.hasNextMediaItem()) player.nextMediaItemIndex else C.INDEX_UNSET
        val nextId = if (nextIndex != C.INDEX_UNSET) player.getMediaItemAt(nextIndex).mediaId else ""
        val key = "${item.mediaId}|$fadeSetting|$duration|$nextId"
        if (!force && crossJob?.isActive == true && crossfadingKey == key) return

        crossJob?.cancel()
        crossJob = null
        crossfadingKey = null
        if (!player.isPlaying || duration == C.TIME_UNSET || player.isCurrentMediaItemLive ||
            nextIndex == C.INDEX_UNSET || player.repeatMode == Player.REPEAT_MODE_ONE ||
            castMute == 0f || sleepAtTrackEnd
        ) return
        val fade = minOf(fadeSetting, duration / 2)
        if (fade < MIN_CROSSFADE_MS) return
        val startAt = duration - fade
        if (player.currentPosition > startAt + CROSSFADE_MAX_BACKWARD_DRIFT_MS) return

        crossfadingKey = key
        crossJob = mainScope.launch {
            // Wait for the moment to prepare
            while (true) {
                if (player.currentMediaItem?.mediaId != item.mediaId || !player.playWhenReady ||
                    !player.hasNextMediaItem() || player.repeatMode == Player.REPEAT_MODE_ONE ||
                    castMute == 0f || sleepAtTrackEnd
                ) {
                    crossfadingKey = null
                    return@launch
                }
                val left = startAt - CROSSFADE_PREPARE_MS - player.currentPosition
                if (left <= 0) break
                delay(left.coerceIn(50L, 1000L))
            }

            // The next song's stream is asked for now, so the switch doesn't wait for YouTube
            val next = player.getMediaItemAt(player.nextMediaItemIndex)
            launch(Dispatchers.IO) {
                if (SongIds.isYouTube(next.mediaId)) runCatching { picker.pick(next.mediaId) }
            }
            releaseTail()
            // Keep the second player on its own audio session so Bluetooth/HAL doesn't glitch and
            // changing the main player's loudness enhancer for the next song can't jump the old song
            val prepState = audioSettings.state.value
            val equalizer = SoftwareEqualizer().apply {
                set(prepState.equalizerEnabled, prepState.preset)
            }
            val boost = de.entenmusic.audio.SoftwareBoost().apply {
                set(SongFade.combinedBoostPercent(prepState.boostPercent, levelBoostMb))
            }
            val second = ExoPlayer.Builder(this@PlaybackService, soundRenderers(equalizer, boost))
                .setMediaSourceFactory(newMediaSourceFactory())
                .setAudioAttributes(
                    AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                    /* handleAudioFocus = */ false,
                )
                .build()
            tail = second
            second.setSeekParameters(SeekParameters.EXACT)
            second.playWhenReady = false
            second.volume = 0f
            second.playbackParameters = player.playbackParameters
            second.setMediaItem(item, startAt)
            second.prepare()

            while (true) {
                if (player.currentMediaItem?.mediaId != item.mediaId || !player.playWhenReady ||
                    player.playbackState == Player.STATE_ENDED || !player.hasNextMediaItem() ||
                    player.repeatMode == Player.REPEAT_MODE_ONE || castMute == 0f || sleepAtTrackEnd ||
                    second.playerError != null
                ) {
                    second.playerError?.let { Logger.w(it, "Crossfade") { "Tail prepare failed" } }
                    releaseTail()
                    crossfadingKey = null
                    return@launch
                }
                val pos = player.currentPosition
                if (pos >= startAt) {
                    if (second.playbackState != Player.STATE_READY) {
                        if (pos - startAt > CROSSFADE_MAX_BACKWARD_DRIFT_MS) {
                            releaseTail()
                            crossfadingKey = null
                            return@launch
                        }
                        delay(10L)
                        continue
                    }
                    when (
                        SongFade.crossfadeHandoff(
                            playerPosMs = pos,
                            tailPosMs = second.currentPosition,
                            maxBackwardDriftMs = CROSSFADE_MAX_BACKWARD_DRIFT_MS,
                            maxAheadWaitMs = CROSSFADE_MAX_AHEAD_WAIT_MS,
                        )
                    ) {
                        SongFade.Handoff.START -> break
                        SongFade.Handoff.WAIT -> {
                            delay(10L)
                            continue
                        }
                        SongFade.Handoff.ABORT -> {
                            releaseTail()
                            crossfadingKey = null
                            return@launch
                        }
                    }
                }
                val left = startAt - pos
                delay(left.coerceIn(5L, 100L))
            }

            // Refresh EQ/boost and capture the old song's final loudness right before handoff
            val handoffState = audioSettings.state.value
            val oldLevel = levelVolume
            equalizer.set(handoffState.equalizerEnabled, handoffState.preset)
            boost.set(SongFade.combinedBoostPercent(handoffState.boostPercent, levelBoostMb))
            second.volume = castMute * alarmGain * oldLevel
            handoffActive = true
            crossing = true
            skipFadeInMediaId = next.mediaId
            second.play()

            val waitStart = SystemClock.elapsedRealtime()
            while (!second.isPlaying &&
                second.playerError == null &&
                second.playbackState != Player.STATE_ENDED &&
                SystemClock.elapsedRealtime() - waitStart < CROSSFADE_START_TIMEOUT_MS
            ) {
                delay(10L)
            }
            if (!second.isPlaying || second.playerError != null || second.playbackState == Player.STATE_ENDED ||
                player.currentMediaItem?.mediaId != item.mediaId || !player.hasNextMediaItem() || !player.playWhenReady
            ) {
                second.playerError?.let { Logger.w(it, "Crossfade") { "Tail start failed" } }
                skipFadeInMediaId = null
                releaseTail()
                crossfadingKey = null
                return@launch
            }

            setFade(0f)
            player.seekToNextMediaItem()
            handoffActive = false
            tailJob = runCrossfade(player, second, fade, oldLevel)
        }
    }

    /**
     * Fades the old song out on the second player and the new one in on the main player, on one
     * clock and with equal power (cosine and sine), so the loudness stays steady all through.
     * Then the second player is released.
     */
    private fun runCrossfade(player: Player, second: ExoPlayer, fade: Long, oldLevel: Float): Job = mainScope.launch {
        val asked = SystemClock.elapsedRealtime()
        // While the next song still loads the old one stays at full volume
        while (!player.isPlaying &&
            second.playbackState != Player.STATE_ENDED &&
            second.playerError == null &&
            SystemClock.elapsedRealtime() - asked < fade / 2
        ) {
            delay(CROSSFADE_TICK_MS)
        }
        val began = SystemClock.elapsedRealtime()
        val rawLength = (fade - (began - asked)).coerceAtLeast(MIN_CROSSFADE_MS)
        val tailRemaining = if (second.duration != C.TIME_UNSET && second.duration > second.currentPosition) {
            second.duration - second.currentPosition
        } else {
            rawLength
        }
        val length = minOf(rawLength, tailRemaining).coerceAtLeast(CROSSFADE_TICK_MS)
        while (second.playbackState != Player.STATE_ENDED && second.playerError == null) {
            val t = (SystemClock.elapsedRealtime() - began).toFloat() / length
            if (t >= 1f) break
            val (outGain, inGain) = SongFade.equalPowerGains(t)
            second.volume = castMute * alarmGain * oldLevel * outGain
            setFade(inGain)
            delay(CROSSFADE_TICK_MS)
        }
        crossing = false
        crossfadingKey = null
        setFade(1f)
        if (tail === second) {
            second.release()
            tail = null
        }
        tailJob = null
        // The fade out at this song's own end is followed again (without fading in a second time)
        restartFade()
    }

    /**
     * Follows the fade of the playing song. It waits until the next fade starts and only ticks
     * while one runs, so a song without fades costs nothing.
     */
    private fun restartFade(force: Boolean = false) {
        if (!handoffActive && !crossing) scheduleCrossfade(force)
        fadeJob?.cancel()
        val player = session?.player ?: return
        fadeJob = mainScope.launch {
            val fadeMs = audioSettings.state.value.fadeSeconds * 1000L
            while (true) {
                // A running crossfade sets the volume itself
                if (crossing) {
                    delay(FADE_TICK_MS)
                    continue
                }
                val duration = player.duration
                val currentId = player.currentMediaItem?.mediaId
                val fadeOutOnly = currentId != null && currentId == skipFadeInMediaId
                val wait = if (!player.isPlaying || duration == C.TIME_UNSET || player.isCurrentMediaItemLive) null
                else if (fadeOutOnly) SongFade.msUntilFadeOut(player.currentPosition, duration, fadeMs)
                else SongFade.msUntilFade(player.currentPosition, duration, fadeMs)
                if (wait == null) {
                    setFade(1f)
                    return@launch
                }
                if (wait > 0) {
                    setFade(1f)
                    delay(wait)
                    continue
                }
                setFade(
                    if (fadeOutOnly) SongFade.gainOut(player.currentPosition, duration, fadeMs)
                    else SongFade.gain(player.currentPosition, duration, fadeMs),
                )
                delay(FADE_TICK_MS)
            }
        }
    }

    private fun setFade(gain: Float) {
        if (gain == fadeGain) return
        fadeGain = gain
        val player = session?.player ?: return
        // The sleep timer sets the volume on its own tick and includes the fade
        if (!sleepTimer.isActive) player.volume = castMute * alarmGain * levelVolume * fadeGain
    }

    /** The sound is set again for each song, and when the player gets another audio session. */
    private inner class SoundWatcher : Player.Listener {

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = applySound()

        // The tags of a file are known when its tracks are
        override fun onTracksChanged(tracks: Tracks) = applySound()

        // The song's loudness is known once its stream has been asked for
        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY) applySound()
        }

        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            effects.attach(audioSessionId)
            applySound()
        }
    }

    /** Runs [block] in the service's scope, for the answers of the library that read the database. */
    private fun <T> answer(block: suspend () -> T): ListenableFuture<T> {
        val future = SettableFuture.create<T>()
        mainScope.launch {
            try {
                future.set(block())
            } catch (e: CancellationException) {
                future.cancel(false)
                throw e
            } catch (e: Exception) {
                Logger.w(e, "Library") { "Library request failed" }
                future.setException(e)
            }
        }
        return future
    }

    /** Starts the sleep timer for [minutes], turns it off for `0`. */
    private fun setSleepTimer(minutes: Int) {
        sleepJob?.cancel()
        session?.player?.volume = castMute * alarmGain * levelVolume * fadeGain
        setTrackEndSleep(false)
        if (minutes == SLEEP_TRACK_END) {
            sleepTimer.cancel()
            setTrackEndSleep(true)
            publishRepeat()
            return
        }
        if (minutes <= 0) {
            sleepTimer.cancel()
            publishRepeat()
            return
        }

        sleepTimer.start(SystemClock.elapsedRealtime(), minutes * 60_000L)
        publishRepeat()
        sleepJob = mainScope.launch {
            while (true) {
                val tick = sleepTimer.tick(SystemClock.elapsedRealtime()) ?: break
                val player = session?.player ?: break
                if (tick.warn) {
                    Toast.makeText(
                        this@PlaybackService, R.string.sleep_warning, Toast.LENGTH_LONG
                    ).show()
                }
                player.volume = castMute * alarmGain * tick.volume * levelVolume * fadeGain
                if (tick.finished) {
                    player.pause()
                    player.volume = castMute * alarmGain * levelVolume * fadeGain
                    publishRepeat()
                    break
                }
                delay(TICK_MS)
            }
        }
    }

    /** Keeps the heart and "not this one" buttons of the notification in step with the song that plays. */
    @kotlin.OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private fun watchReactionButtons(player: ExoPlayer) {
        currentSongId.value = player.currentMediaItem?.mediaId
        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                currentSongId.value = mediaItem?.mediaId
            }
        })
        currentSongId
            .flatMapLatest { id ->
                if (id == null || RadioIds.isRadio(id)) kotlinx.coroutines.flow.flowOf(null to false)
                else userSongs.find(id).map { it to true }
            }
            .onEach { (song, show) ->
                session?.setMediaButtonPreferences(
                    if (show) reactions.buttons(song, getString(R.string.reaction_like), getString(R.string.reaction_dislike))
                    else com.google.common.collect.ImmutableList.of(),
                )
            }
            .launchIn(mainScope)
    }

    /** Pauses when the song that plays now ends, or takes that back. */
    private fun setTrackEndSleep(on: Boolean) {
        sleepAtTrackEnd = on
        exo?.pauseAtEndOfMediaItems = on
    }

    /** Speed and pitch of the sound (1 is as it is) and whether silences are skipped. */
    private fun applyTempo(speed: Float, pitch: Float, skip: Boolean) {
        tempoSpeed = speed.coerceIn(0.25f, 3f)
        tempoPitch = pitch.coerceIn(0.5f, 2f)
        skipSilence = skip
        exo?.playbackParameters = androidx.media3.common.PlaybackParameters(tempoSpeed, tempoPitch)
        exo?.skipSilenceEnabled = skip
        publishRepeat()
    }

    /** The timer for the end of a song is done when the player has paused at that end. */
    private inner class TrackEndSleepWatcher : Player.Listener {
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM && sleepAtTrackEnd) {
                setTrackEndSleep(false)
                publishRepeat()
            }
        }
    }

    /** Whether the song's repeat is the single one, which the player's own mode does not tell. */
    private fun publishRepeat() {
        session?.setSessionExtras(
            Bundle().apply {
                putBoolean(EXTRA_REPEAT_ONCE, repeatOnce.armed)
                putLong(EXTRA_SLEEP_ENDS_AT, sleepTimer.endsAt)
                putBoolean(EXTRA_SLEEP_TRACK_END, sleepAtTrackEnd)
                putFloat(EXTRA_SPEED, tempoSpeed)
                putFloat(EXTRA_PITCH, tempoPitch)
                putBoolean(EXTRA_SKIP_SILENCE, skipSilence)
            }
        )
    }

    private inner class SessionCallback : MediaLibrarySession.Callback {

        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult {
            // Not every app on the device may read the library. An unknown one, such as the app of a
            // smartwatch, may only do what a media button does anyway: play, pause and skip
            val trusted = TrustedControllers.allows(controller.packageName, controller.isTrusted, packageName)
            if (!trusted) {
                return MediaSession.ConnectionResult.accept(
                    androidx.media3.session.SessionCommands.EMPTY,
                    Player.Commands.Builder().addAll(*TrustedControllers.TRANSPORT).build(),
                )
            }
            val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS.buildUpon()
                .add(SessionCommand(COMMAND_SET_REPEAT, Bundle.EMPTY))
                .add(SessionCommand(COMMAND_SET_SLEEP, Bundle.EMPTY))
                .add(SessionCommand(COMMAND_SET_TEMPO, Bundle.EMPTY))
                .add(SessionCommand(COMMAND_LIKE, Bundle.EMPTY))
                .add(SessionCommand(COMMAND_DISLIKE, Bundle.EMPTY))
                .build()
            return MediaSession.ConnectionResult.accept(
                commands,
                MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS,
            )
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            if (customCommand.customAction == COMMAND_SET_REPEAT) {
                val repeat = Repeat.entries.getOrNull(args.getInt(ARG_REPEAT, -1))
                if (repeat != null) {
                    repeatOnce.chosen(repeat)
                    session.player.repeatMode = repeat.playerMode
                    publishRepeat()
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
            }
            if (customCommand.customAction == COMMAND_SET_SLEEP) {
                setSleepTimer(args.getInt(ARG_SLEEP_MINUTES, 0))
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
            if (customCommand.customAction == COMMAND_LIKE || customCommand.customAction == COMMAND_DISLIKE) {
                val id = currentSongId.value
                if (id != null && !RadioIds.isRadio(id)) {
                    val like = customCommand.customAction == COMMAND_LIKE
                    mainScope.launch {
                        try {
                            reactions.toggle(id, like)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Logger.w(e, "Reaction") { "Reaction on $id failed" }
                        }
                    }
                }
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
            if (customCommand.customAction == COMMAND_SET_TEMPO) {
                applyTempo(
                    args.getFloat(ARG_SPEED, 1f),
                    args.getFloat(ARG_PITCH, 1f),
                    args.getBoolean(ARG_SKIP_SILENCE, false),
                )
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
            return Futures.immediateFuture(SessionResult(SessionError.ERROR_NOT_SUPPORTED))
        }

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<MediaItem>> =
            Futures.immediateFuture(LibraryResult.ofItem(library.root(), params))

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String,
        ): ListenableFuture<LibraryResult<MediaItem>> = answer {
            library.item(mediaId)?.let { LibraryResult.ofItem(it, null) }
                ?: LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = answer {
            val children = library.children(parentId)
                ?: return@answer LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
            val from = (page * pageSize).coerceAtMost(children.size)
            val to = (from + pageSize).coerceAtMost(children.size)
            LibraryResult.ofItemList(ImmutableList.copyOf(children.subList(from, to)), params)
        }

        /** A tap on a song of a list queues the whole list from there, what Auto expects. */
        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
            startIndex: Int,
            startPositionMs: Long,
        ): ListenableFuture<MediaItemsWithStartPosition> {
            // A voice request ("play … on EntenMusic") carries what was said instead of a song
            val query = mediaItems.singleOrNull()?.requestMetadata?.searchQuery
            if (query != null) return answer {
                val songs = if (query.isBlank()) emptyList() else voice.find(query)
                if (songs.isEmpty()) {
                    // Nothing was said or found: the songs played last, when there are any
                    val recent = library.children(BrowseNode.Recent.id).orEmpty()
                        .mapNotNull { library.queue(it.mediaId) }
                    val first = recent.firstOrNull()
                        ?: throw IllegalArgumentException("Nothing to play for \"$query\"")
                    MediaItemsWithStartPosition(first.first, first.second, C.TIME_UNSET)
                } else {
                    MediaItemsWithStartPosition(songs.map { it.toMediaItem() }, 0, C.TIME_UNSET)
                }
            }

            val tapped = mediaItems.singleOrNull()?.mediaId
            if (tapped == null || BrowseNode.parse(tapped) !is BrowseNode.Song)
                return super.onSetMediaItems(
                    mediaSession, controller, mediaItems, startIndex, startPositionMs
                )

            return answer {
                val queue = library.queue(tapped)
                    ?: throw IllegalArgumentException("$tapped is not in the library")
                MediaItemsWithStartPosition(queue.first, queue.second, C.TIME_UNSET)
            }
        }

        /** Items come in without an address, they get the one the player resolves later. */
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> = Futures.immediateFuture(
            mediaItems.map {
                if (it.localConfiguration != null) it
                else it.buildUpon().setUri(uriForId(it.mediaId)).build()
            }.toMutableList()
        )
    }
}
