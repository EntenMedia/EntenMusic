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
package de.entenmusic

import de.entenmusic.recognition.RecognitionViewModel
import de.entenmusic.recognition.ShazamSongRecognizer
import de.entenmusic.recognition.SongRecognizer
import de.entenmusic.ui.SearchViewModel
import android.net.ConnectivityManager
import de.entenmusic.account.YouTubeAccountViewModel
import de.entenmusic.R
import de.entenmusic.ai.ListeningSource
import de.entenmusic.ai.PlaylistSuggester
import de.entenmusic.ai.YouTubeCandidateSource
import de.entenmusic.audio.AudioSettings
import de.entenmusic.ente.EnteLanguageModel
import de.entenmusic.ente.EnteSettings
import de.entenmusic.ente.CloudAiSettings
import de.entenmusic.ente.GeminiService
import de.entenmusic.ente.EnteViewModel
import de.entenmusic.alarm.AlarmScheduler
import de.entenmusic.alarm.AlarmSettings
import de.entenmusic.alarm.AlarmViewModel
import de.entenmusic.backup.BackupManager
import de.entenmusic.backup.BackupViewModel
import de.entenmusic.library.PlaylistDetailViewModel
import de.entenmusic.profile.ProfilesViewModel
import de.entenmusic.ui.ThemeSettings
import de.entenmusic.update.UpdateRepository
import de.entenmusic.update.UpdateViewModel
import de.entenmusic.library.FavoritesViewModel
import de.entenmusic.library.HistoryViewModel
import de.entenmusic.library.PlaylistFlags
import de.entenmusic.library.YouTubePlaylistsViewModel
import de.entenmusic.library.RemoteNavigator
import de.entenmusic.playback.OpenWith
import de.entenmusic.library.AutoFollow
import de.entenmusic.library.SongRadio
import de.entenmusic.library.SongMenuViewModel
import de.entenmusic.library.PlaylistsViewModel
import de.entenmusic.library.RemoteListViewModel
import de.entenmusic.library.SmartPlaylistsViewModel
import de.entenmusic.library.SongStore
import de.entenmusic.charts.ChartsRepository
import de.entenmusic.home.HomeViewModel
import de.entenmusic.playback.PlayerSettings
import de.entenmusic.smarthome.SmartHomeSettings
import de.entenmusic.smarthome.SmartHomeWebhook
import de.entenmusic.lyrics.LrcLibClient
import de.entenmusic.charts.ChartsViewModel
import de.entenmusic.importing.ImportViewModel
import de.entenmusic.importing.TrackResolver
import de.entenmusic.playback.BrowseLibrary
import de.entenmusic.home.HomeLayoutSettings
import de.entenmusic.radio.RadioBrowserClient
import de.entenmusic.radio.RadioStore
import de.entenmusic.radio.RadioViewModel
import de.entenmusic.playback.PlayRecorder
import de.entenmusic.playback.VoiceSearch
import de.entenmusic.playback.PlayerConnection
import de.entenmusic.download.DownloadSettings
import de.entenmusic.download.SongDownloads
import de.entenmusic.download.DownloadCache
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/** View models of the screens. */
val uiModule = module {
    viewModelOf(::YouTubeAccountViewModel)
    single { PlayerConnection(androidContext()) }
    single { DownloadCache(androidContext()) }
    single { DownloadSettings(androidContext()) }
    single { de.entenmusic.playback.CacheSettings(androidContext()) }
    single { de.entenmusic.playback.SongCache(androidContext(), get()) }
    single { de.entenmusic.library.LikedStore(androidContext()) }
    single { SongDownloads(androidContext(), get<DownloadCache>().cache, get(), get(), get(), get(), get()) }

    single { AudioSettings(androidContext()) }
    single { de.entenmusic.scrobble.ListenBrainzScrobbler(androidContext(), get(), get(), get()) }
    single { de.entenmusic.scrobble.ListenBrainzStats(get(), get()) }
    single { PlayRecorder(get(), get(), get(), get<de.entenmusic.scrobble.ListenBrainzScrobbler>()) }
    single {
        BrowseLibrary(
            get(), get(), get(), get(),
            BrowseLibrary.BrowseStrings(
                playlists = androidContext().getString(R.string.playlists_title),
                recent = androidContext().getString(R.string.browse_recent),
                liked = androidContext().getString(R.string.browse_liked),
            ),
        )
    }
    single { RadioStore(androidContext()) }
    single { RadioBrowserClient(get()) }
    single { HomeLayoutSettings(androidContext()) }
    viewModelOf(::RadioViewModel)
    single<SongRecognizer> { ShazamSongRecognizer(androidContext(), get()) }
    viewModelOf(::RecognitionViewModel)
    viewModelOf(::SearchViewModel)
    single { SongStore(get(), get(), get(), get(), get(), get()) }
    single { de.entenmusic.library.SongListSaver(get(), get(), get(), get()) }
    single { TrackResolver(get(), get()) }
    viewModelOf(::ImportViewModel)
    single { ChartsRepository(get()) }
    single { de.entenmusic.charts.GenreChartFeed(get()) }
    single { LrcLibClient(get()) }
    single { de.entenmusic.lyrics.LyricsSettings(androidContext()) }
    single { de.entenmusic.ui.AppearanceSettings(androidContext()) }
    single { de.entenmusic.lyrics.LyricsStore(java.io.File(androidContext().noBackupFilesDir, "lyrics")) }
    single { de.entenmusic.lyrics.LyricsRepository(get(), get(), get()) }
    viewModelOf(::ChartsViewModel)
    viewModelOf(::HomeViewModel)
    single { VoiceSearch(get(), get()) }
    single { de.entenmusic.playback.PictureInPicture() }
    single { de.entenmusic.library.QueueFill(get(), get(), get(), get()) }
    single { OpenWith(androidContext(), get(), get(), get(), get()) }
    single { YouTubeCandidateSource(get()) }
    single { ListeningSource(get(), get()) }
    single { AlarmSettings(androidContext()) }
    single { SmartHomeSettings(androidContext()) }
    single { PlayerSettings(androidContext()) }
    single { de.entenmusic.playback.GestureSettings(androidContext()) }
    single { de.entenmusic.playback.PlayerStyleSettings(androidContext()) }
    single { SmartHomeWebhook(get(), get()) }
    single { AlarmScheduler(androidContext(), get()) }
    viewModel { AlarmViewModel(get(), get(), get()) }
    single { ThemeSettings(androidContext(), get()) }
    viewModel { ProfilesViewModel(get(), get(), get()) }
    single { BackupManager(androidContext(), get(), get(), BuildConfig.VERSION_NAME) }
    viewModel { BackupViewModel(get(), androidContext().contentResolver) }
    single { UpdateRepository(get(), androidContext().cacheDir) }
    viewModel { UpdateViewModel(get(), BuildConfig.VERSION_NAME) }
    single { EnteSettings(androidContext(), get()) }
    single { CloudAiSettings(androidContext()) }
    single { GeminiService(get(), get(), androidContext().getSystemService(ConnectivityManager::class.java)) }
    single<EnteLanguageModel> { get<GeminiService>() }
    viewModelOf(::EnteViewModel)
    viewModelOf(::YouTubePlaylistsViewModel)
    single { PlaylistSuggester(get<YouTubeCandidateSource>()) }
    viewModelOf(::PlaylistsViewModel)
    viewModelOf(::RemoteListViewModel)
    viewModelOf(::SmartPlaylistsViewModel)
    viewModelOf(::FavoritesViewModel)
    viewModelOf(::HistoryViewModel)
    viewModelOf(::SongMenuViewModel)
    single { RemoteNavigator() }
    single { PlaylistFlags(androidContext()) }
    single { de.entenmusic.home.CustomGenres(androidContext()) }
    single { de.entenmusic.home.GenreCheck(get()) }
    single { SongRadio(get(), get(), get()) }
    // Created at the start, it has to watch the player from the first song on
    single(createdAtStart = true) { AutoFollow(get(), get(), get(), get(), get()) }
    viewModel { (playlistId: Long) ->
        PlaylistDetailViewModel(playlistId, get(), get(), get(), get(), get(), get(), get())
    }
}
