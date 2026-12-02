package com.dsh.musicplayer

import android.app.Application
import android.content.ContentResolver
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.UUID

class MusicViewModel(application: Application) : AndroidViewModel(application) {
    private val store = LibraryStore(application)
    private val albumCustomizationStore = AlbumCustomizationStore(application)
    private val artistCustomizationStore = ArtistCustomizationStore(application)
    private val lyricsPrefs = application.getSharedPreferences("synced_lyrics", Context.MODE_PRIVATE)
    private val playbackPrefs = application.getSharedPreferences("last_playback", Context.MODE_PRIVATE)
    private val metadataPrefs = application.getSharedPreferences("metadata_migrations", Context.MODE_PRIVATE)
    private val radioRepository = RadioRepository()
    private val cueImporter = CueImporter(application)
    private val asrPrefs = application.getSharedPreferences("local_transcription", Context.MODE_PRIVATE)
    private val asrModelManager = AsrModelManager(application)
    private val transcriptionController = LiveTranscriptionController(asrModelManager)
    internal val asrModelState = asrModelManager.state
    internal val transcriptionState = transcriptionController.state
    private val _transcriptionEnabled = MutableStateFlow(asrPrefs.getBoolean(KEY_TRANSCRIPTION_ENABLED, false))
    internal val transcriptionEnabled: StateFlow<Boolean> = _transcriptionEnabled.asStateFlow()

    private val _tracks = MutableStateFlow(store.loadTracks())
    val tracks: StateFlow<List<TrackItem>> = _tracks.asStateFlow()

    private val _savedStations = MutableStateFlow(store.loadStations())
    val savedStations: StateFlow<List<RadioStation>> = _savedStations.asStateFlow()

    private val _cueAlbums = MutableStateFlow(store.loadCueAlbums())
    val cueAlbums: StateFlow<List<CueAlbum>> = _cueAlbums.asStateFlow()

    private val storedPlaylists = store.loadPlaylists()
    private val storedPlaylistKeys = store.loadPlaylistKeys()
    private val initialPlaylistList = initialPlaylists(
        stored = storedPlaylists,
        legacyKeys = storedPlaylistKeys,
        migratedKeys = migrateSingleTrackPlaylistKeys(_tracks.value),
    )
    private val _playlists = MutableStateFlow(initialPlaylistList)
    val playlists: StateFlow<List<Playlist>> = _playlists.asStateFlow()
    private val _activePlaylistId = MutableStateFlow(
        store.loadActivePlaylistId()?.takeIf { id -> initialPlaylistList.any { it.id == id } }
            ?: initialPlaylistList.first().id,
    )
    val activePlaylistId: StateFlow<String> = _activePlaylistId.asStateFlow()
    private val _playlistKeys = MutableStateFlow(
        initialPlaylistList.first { it.id == _activePlaylistId.value }.keys,
    )
    val playlistKeys: StateFlow<List<String>> = _playlistKeys.asStateFlow()
    private var playingPlaylistId: String? = null

    private val _albumCustomizations = MutableStateFlow(albumCustomizationStore.load())
    val albumCustomizations: StateFlow<Map<String, AlbumCustomization>> = _albumCustomizations.asStateFlow()
    private val _folderAlbumTitles = MutableStateFlow<Map<String, String>>(emptyMap())
    val folderAlbumTitles: StateFlow<Map<String, String>> = _folderAlbumTitles.asStateFlow()

    private val _artistCustomizations = MutableStateFlow(artistCustomizationStore.load())
    val artistCustomizations: StateFlow<Map<String, ArtistCustomization>> = _artistCustomizations.asStateFlow()

    private val _importing = MutableStateFlow(false)
    val importing: StateFlow<Boolean> = _importing.asStateFlow()
    private val _preparingAlbumIds = MutableStateFlow<Set<String>>(emptySet())
    val preparingAlbumIds: StateFlow<Set<String>> = _preparingAlbumIds.asStateFlow()
    private val _preparingProgress = MutableStateFlow<Map<String, Int>>(emptyMap())
    val preparingProgress: StateFlow<Map<String, Int>> = _preparingProgress.asStateFlow()
    private var activePreparingAlbumKey: String? = null
    private val _apeCacheBytes = MutableStateFlow<Long?>(null)
    val apeCacheBytes: StateFlow<Long?> = _apeCacheBytes.asStateFlow()
    private val _importFeedback = MutableStateFlow<ImportFeedbackEvent?>(null)
    val importFeedback: StateFlow<ImportFeedbackEvent?> = _importFeedback.asStateFlow()
    private var importFeedbackSequence = 0L

    private val _searchResults = MutableStateFlow<List<RadioStation>>(emptyList())
    val searchResults: StateFlow<List<RadioStation>> = _searchResults.asStateFlow()

    private val _radioSearching = MutableStateFlow(false)
    val radioSearching: StateFlow<Boolean> = _radioSearching.asStateFlow()

    private val _radioError = MutableStateFlow<String?>(null)
    val radioError: StateFlow<String?> = _radioError.asStateFlow()

    private val _nowPlaying = MutableStateFlow<NowPlaying?>(null)
    val nowPlaying: StateFlow<NowPlaying?> = _nowPlaying.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _isBuffering = MutableStateFlow(false)
    val isBuffering: StateFlow<Boolean> = _isBuffering.asStateFlow()

    private val _currentIndex = MutableStateFlow(-1)
    val currentIndex: StateFlow<Int> = _currentIndex.asStateFlow()

    private val _currentPlayableId = MutableStateFlow<String?>(null)
    val currentPlayableId: StateFlow<String?> = _currentPlayableId.asStateFlow()

    private val _currentRadioUrl = MutableStateFlow<String?>(null)
    val currentRadioUrl: StateFlow<String?> = _currentRadioUrl.asStateFlow()

    private val _position = MutableStateFlow(0L)
    val position: StateFlow<Long> = _position.asStateFlow()

    private val _duration = MutableStateFlow(0L)
    val duration: StateFlow<Long> = _duration.asStateFlow()

    private val _isLive = MutableStateFlow(false)
    val isLive: StateFlow<Boolean> = _isLive.asStateFlow()

    private val _lyrics = MutableStateFlow<List<LyricLine>>(emptyList())
    val lyrics: StateFlow<List<LyricLine>> = _lyrics.asStateFlow()

    private val _lyricsMessage = MutableStateFlow<String?>(null)
    val lyricsMessage: StateFlow<String?> = _lyricsMessage.asStateFlow()

    private val _playbackMode = MutableStateFlow(MODE_REPEAT_ALL)
    val playbackMode: StateFlow<Int> = _playbackMode.asStateFlow()

    private val _playbackError = MutableStateFlow<String?>(null)
    val playbackError: StateFlow<String?> = _playbackError.asStateFlow()

    private var source = Source.NONE
    private var currentRadioStation: RadioStation? = null
    private var radioFromSearch = false
    private val _currentCueAlbumId = MutableStateFlow<String?>(null)
    val activeCueAlbumId: StateFlow<String?> = _currentCueAlbumId.asStateFlow()
    private var currentCueAlbumId: String?
        get() = _currentCueAlbumId.value
        set(value) { _currentCueAlbumId.value = value }

    private val _currentCueTrackIndex = MutableStateFlow(-1)
    val activeCueTrackIndex: StateFlow<Int> = _currentCueTrackIndex.asStateFlow()
    private var currentCueTrackIndex: Int
        get() = _currentCueTrackIndex.value
        set(value) { _currentCueTrackIndex.value = value }
    private var directoryImportJob: Job? = null
    private val pendingDirectoryImports = ArrayDeque<Uri>()
    private var activeDirectoryUri: Uri? = null
    private val queuedFolderPlaceholders = mutableMapOf<Uri, TrackItem>()
    private var lyricsLoadJob: Job? = null
    private var radioSearchJob: Job? = null
    private var radioSearchVersion = 0L
    private var libraryVersion = 0L
    private var appInForeground = false
    private val externalAudioRequestGate = ExternalAudioRequestGate()
    private val resumePosition = PlaybackResumePosition()
    private var lastPlaybackCheckpointMs = 0L

    private val player = PlaybackHost.get(application)

    private val mainHandler = Handler(Looper.getMainLooper())
    private val progressRunnable = object : Runnable {
        override fun run() {
            updateProgress()
            if (player.isPlaying) {
                val now = SystemClock.elapsedRealtime()
                if (now - lastPlaybackCheckpointMs >= PLAYBACK_CHECKPOINT_INTERVAL_MS) {
                    persistLastPlayback()
                    lastPlaybackCheckpointMs = now
                }
                mainHandler.postDelayed(this, PROGRESS_INTERVAL_MS)
            } else {
                lastPlaybackCheckpointMs = SystemClock.elapsedRealtime()
            }
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _isPlaying.value = isPlaying
            mainHandler.removeCallbacks(progressRunnable)
            updateProgress()
            if (isPlaying) {
                _playbackError.value = null
                mainHandler.postDelayed(progressRunnable, PROGRESS_INTERVAL_MS)
            } else {
                persistLastPlayback()
            }
            syncTranscription()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            _isBuffering.value = playbackState == Player.STATE_BUFFERING
            _isPlaying.value = player.isPlaying
            updateProgress()
            syncTranscription()
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            syncPlaybackModeFromPlayer()
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            syncPlaybackModeFromPlayer()
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int,
        ) {
            updateProgress()
            persistLastPlayback()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            when (source) {
                Source.LOCAL -> syncLocalFromPlayer()
                Source.RADIO -> syncRadioFromPlayer()
                Source.CUE -> syncCueFromPlayer()
                Source.PLAYLIST -> syncPlaylistFromPlayer()
                Source.NONE -> Unit
            }
            loadLyricsForCurrentItem()
            updateProgress()
            persistLastPlayback()
            syncTranscription()
        }

        override fun onPlayerError(error: PlaybackException) {
            _playbackError.value = when (error.errorCode) {
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
                -> "网络连接失败，请检查网络后重试"

                PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
                PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
                -> "音频地址无效或暂时不可用"

                PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
                PlaybackException.ERROR_CODE_DECODING_FAILED,
                -> "音频解码失败，该格式暂不支持"

                else -> "播放失败，请检查音频文件或稍后重试"
            }
            _isBuffering.value = false
            _isPlaying.value = player.isPlaying
            updateProgress()
            syncTranscription()
        }
    }

    init {
        player.addListener(playerListener)
        if (player.mediaItemCount > 0) restorePlaybackState() else restoreLastPlayback()
        migrateRestoredContentUris()
        migrateDirectoryAlbumNames()
        refreshFolderAlbumTitles()
        syncTranscription()
        viewModelScope.launch {
            asrModelState.collect { syncTranscription() }
        }
    }

    private fun syncPlaybackModeFromPlayer() {
        _playbackMode.value = when {
            player.shuffleModeEnabled -> MODE_SHUFFLE
            player.repeatMode == Player.REPEAT_MODE_ONE -> MODE_REPEAT_ONE
            player.repeatMode == Player.REPEAT_MODE_OFF -> MODE_REPEAT_OFF
            else -> MODE_REPEAT_ALL
        }
    }

    private fun restorePlaybackState() {
        syncPlaybackModeFromPlayer()
        _isBuffering.value = player.playbackState == Player.STATE_BUFFERING
        _isPlaying.value = player.isPlaying
        val mediaId = player.currentMediaItem?.mediaId.orEmpty()
        val playlistItems = playlistPlaybackItems()
        val matchesPlaylist = playlistItems.isNotEmpty() &&
            playerQueueMatches(playlistItems.map { it.key })
        val matchesLocal = _tracks.value.isNotEmpty() &&
            playerQueueMatches(_tracks.value.map { localPlaylistKey(it.uri) })
        val matchingCueAlbum = _cueAlbums.value.firstOrNull { candidate ->
            candidate.tracks.isNotEmpty() && playerQueueMatches(
                candidate.tracks.map { cuePlaylistKey(candidate.id, it.number) },
            )
        }
        val savedSource = playbackPrefs.getString(KEY_LAST_SOURCE, null)
        when (resolvePlaybackSourceName(
            savedSource = savedSource,
            matchesPlaylist = matchesPlaylist,
            matchesLocal = matchesLocal,
            matchesCue = matchingCueAlbum != null,
            isRadio = mediaId.startsWith("radio:"),
        )) {
            Source.PLAYLIST.name -> {
                source = Source.PLAYLIST
                playingPlaylistId = _activePlaylistId.value
                syncPlaylistFromPlayer()
            }
            Source.RADIO.name -> {
                source = Source.RADIO
                syncRadioFromPlayer()
                _currentIndex.value = -1
            }
            Source.LOCAL.name -> {
                source = Source.LOCAL
                syncLocalFromPlayer()
            }
            Source.CUE.name -> matchingCueAlbum?.let { album ->
                source = Source.CUE
                currentCueAlbumId = album.id
                syncCueFromPlayer()
            }
        }
        loadLyricsForCurrentItem()
        updateProgress()
        if (player.isPlaying) {
            mainHandler.postDelayed(progressRunnable, PROGRESS_INTERVAL_MS)
        }
    }

    private fun restoreLastPlayback() {
        syncPlaybackModeFromPlayer()
        val savedPosition = playbackPrefs.getLong(KEY_LAST_POSITION, 0L).coerceAtLeast(0L)
        when (playbackPrefs.getString(KEY_LAST_SOURCE, null)) {
            Source.PLAYLIST.name -> {
                val key = playbackPrefs.getString(KEY_LAST_PLAYABLE_ID, null)
                if (key != null && playlistPlaybackItems().any { it.key == key }) {
                    startPlaylist(key, play = false, startPositionMs = savedPosition)
                } else {
                    playbackPrefs.edit().clear().apply()
                }
            }
            Source.LOCAL.name -> {
                val uri = playbackPrefs.getString(KEY_LAST_URI, null)
                val index = _tracks.value.indexOfFirst { it.uri == uri }
                if (index >= 0) {
                    startLocal(index, play = false, startPositionMs = savedPosition)
                } else {
                    playbackPrefs.edit().clear().apply()
                }
            }
            Source.CUE.name -> {
                val albumId = playbackPrefs.getString(KEY_LAST_CUE_ALBUM_ID, null)
                val album = _cueAlbums.value.firstOrNull { it.id == albumId }
                val index = playbackPrefs.getInt(KEY_LAST_CUE_INDEX, -1)
                if (album != null && index in album.tracks.indices) {
                    startCueAlbum(album, index, play = false, startPositionMs = savedPosition)
                } else {
                    playbackPrefs.edit().clear().apply()
                }
            }
            Source.RADIO.name -> {
                val url = playbackPrefs.getString(KEY_LAST_RADIO_URL, null)?.trim().orEmpty()
                if (url.isEmpty()) {
                    playbackPrefs.edit().clear().apply()
                    return
                }
                val station = RadioStation(
                    id = playbackPrefs.getString(KEY_LAST_RADIO_ID, null).orEmpty().ifBlank { url },
                    name = playbackPrefs.getString(KEY_LAST_RADIO_NAME, null).orEmpty()
                        .ifBlank { "未命名电台" },
                    url = url,
                )
                restoreRadio(station, playbackPrefs.getBoolean(KEY_LAST_RADIO_FROM_SEARCH, false))
            }
        }
    }

    private fun restoreRadio(station: RadioStation, fromSearch: Boolean) {
        source = Source.RADIO
        currentRadioStation = station
        radioFromSearch = fromSearch
        currentCueAlbumId = null
        currentCueTrackIndex = -1
        _currentIndex.value = -1
        _currentRadioUrl.value = station.url
        _currentPlayableId.value = null
        _nowPlaying.value = station.toNowPlaying()
        _isPlaying.value = false
        _isBuffering.value = false
        _isLive.value = true
        _position.value = 0L
        _duration.value = 0L
        _playbackError.value = null

        val available = if (fromSearch) listOf(station) else _savedStations.value
        val queue = if (available.none { it.url == station.url }) listOf(station) else available
        val startIndex = queue.indexOfFirst { it.url == station.url }.coerceAtLeast(0)
        resumePosition.begin(0L, "radio:${station.url}")
        player.setMediaItems(queue.map(::toRadioMediaItem), startIndex, C.TIME_UNSET)
        applyPlaybackMode()
        player.playWhenReady = false
        loadLyricsForCurrentItem()
        updateProgress()
        persistLastPlayback()
        syncTranscription()
    }

    private fun persistLastPlayback() {
        val editor = playbackPrefs.edit().clear()
        val actualPosition = resumePosition.resolve(
            playerPositionMs = player.currentPosition,
            currentMediaId = player.currentMediaItem?.mediaId,
            isReady = player.playbackState == Player.STATE_READY ||
                player.playbackState == Player.STATE_ENDED,
        )
        val savedPosition = if (source == Source.RADIO) 0L else actualPosition
        when (source) {
            Source.PLAYLIST -> {
                val key = _currentPlayableId.value ?: return
                if (playlistPlaybackItems().none { it.key == key }) return
                editor.putString(KEY_LAST_SOURCE, Source.PLAYLIST.name)
                    .putString(KEY_LAST_PLAYABLE_ID, key)
            }
            Source.LOCAL -> {
                val track = _tracks.value.getOrNull(_currentIndex.value) ?: return
                editor.putString(KEY_LAST_SOURCE, Source.LOCAL.name)
                    .putString(KEY_LAST_URI, track.uri)
            }
            Source.CUE -> {
                val album = _cueAlbums.value.firstOrNull { it.id == currentCueAlbumId } ?: return
                if (currentCueTrackIndex !in album.tracks.indices) return
                editor.putString(KEY_LAST_SOURCE, Source.CUE.name)
                    .putString(KEY_LAST_CUE_ALBUM_ID, album.id)
                    .putInt(KEY_LAST_CUE_INDEX, currentCueTrackIndex)
            }
            Source.RADIO -> {
                val station = currentRadioStation ?: return
                editor.putString(KEY_LAST_SOURCE, Source.RADIO.name)
                    .putString(KEY_LAST_RADIO_ID, station.id)
                    .putString(KEY_LAST_RADIO_NAME, station.name)
                    .putString(KEY_LAST_RADIO_URL, station.url)
                    .putBoolean(KEY_LAST_RADIO_FROM_SEARCH, radioFromSearch)
            }
            Source.NONE -> return
        }
        editor.putLong(KEY_LAST_POSITION, savedPosition).apply()
    }

    private fun refreshFolderAlbumTitles() {
        viewModelScope.launch {
            val directoryUris = (
                _tracks.value.mapNotNull { it.directoryUri?.takeIf(String::isNotBlank) } +
                    _cueAlbums.value.map { it.directoryUri }.filter(String::isNotBlank)
                ).distinct()
            if (directoryUris.isEmpty()) {
                _folderAlbumTitles.value = emptyMap()
                return@launch
            }
            val names = withContext(Dispatchers.IO) {
                directoryUris.mapNotNull { directoryUri ->
                    runCatching {
                        cueImporter.readDirectoryName(Uri.parse(directoryUri)).trim()
                    }.getOrNull()?.takeIf { it.isNotBlank() }?.let { directoryUri to it }
                }.toMap()
            }
            _folderAlbumTitles.value = names
        }
    }

    private fun migrateDirectoryAlbumNames() {
        if (metadataPrefs.getBoolean(KEY_DIRECTORY_ALBUM_MIGRATION, false)) return
        viewModelScope.launch {
            try {
                val corrections = withContext(Dispatchers.IO) {
                    val directoryNames = mutableMapOf<String, String>()
                    fun directoryName(uri: String): String = directoryNames.getOrPut(uri) {
                        cueImporter.readDirectoryNameForMigration(Uri.parse(uri)).trim()
                    }

                    val trackCorrections = _tracks.value.mapNotNull { track ->
                        val directoryUri = track.directoryUri
                        if (directoryUri.isNullOrBlank()) return@mapNotNull null
                        val uri = Uri.parse(track.uri)
                        val fileName = readDisplayName(uri)
                        val wavMetadata = if (isWavFile(uri, fileName)) {
                            readEmbeddedTrackMetadata(uri, fileName, requireWavRead = true)
                        } else {
                            null
                        }
                        val corrected = track.copy(
                            title = wavMetadata?.title ?: track.title,
                            artist = wavMetadata?.artist ?: track.artist,
                            album = directoryName(directoryUri),
                        )
                        if (corrected != track) track.uri to (track to corrected) else null
                    }.toMap()
                    val cueCorrections = _cueAlbums.value.mapNotNull { album ->
                        if (album.directoryUri.isBlank()) return@mapNotNull null
                        val resolved = directoryName(album.directoryUri)
                        if (resolved != album.title) album.id to (album to resolved) else null
                    }.toMap()
                    trackCorrections to cueCorrections
                }
                val updatedTracks = _tracks.value.map { track ->
                    val correction = corrections.first[track.uri]
                    if (correction != null && correction.first == track) correction.second else track
                }
                if (updatedTracks != _tracks.value) {
                    _tracks.value = updatedTracks
                    store.saveTracks(updatedTracks)
                    if (source == Source.LOCAL) {
                        updatedTracks.getOrNull(_currentIndex.value)?.let { track ->
                            _nowPlaying.value = track.toNowPlaying()
                        }
                    }
                }

                val updatedCueAlbums = _cueAlbums.value.map { album ->
                    val correction = corrections.second[album.id]
                    if (correction != null && correction.first == album) {
                        album.copy(title = correction.second)
                    } else {
                        album
                    }
                }
                if (updatedCueAlbums != _cueAlbums.value) {
                    _cueAlbums.value = updatedCueAlbums
                    store.saveCueAlbums(updatedCueAlbums)
                    if (source == Source.CUE) {
                        val album = updatedCueAlbums.firstOrNull { it.id == currentCueAlbumId }
                        val track = album?.tracks?.getOrNull(currentCueTrackIndex)
                        if (album != null && track != null) {
                            _nowPlaying.value = track.toNowPlaying(album)
                        }
                    }
                }
                val folderAlbumIds = buildSet {
                    _tracks.value.mapNotNullTo(this) { track ->
                        track.directoryUri?.takeIf { it.isNotBlank() }?.let(::localAlbumCustomizationKey)
                    }
                    _cueAlbums.value.forEach { album ->
                        if (album.directoryUri.isNotBlank()) add(cueAlbumCustomizationKey(album.id))
                    }
                }
                clearAlbumTitleOverrides(folderAlbumIds)
                // Any SAF/WAV I/O failure above leaves v4 incomplete for the next app start.
                metadataPrefs.edit().putBoolean(KEY_DIRECTORY_ALBUM_MIGRATION, true).apply()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Temporary SAF/provider/media failures are retried on the next app start.
            }
        }
    }

    /** Imports metadata off the main thread and appends each URI at most once. */
    fun addTracks(uris: List<Uri>, onImported: (() -> Unit)? = null) {
        if (uris.isEmpty()) return
        val requestedVersion = libraryVersion
        val requestedKeys = uris.map { localPlaylistKey(it.toString()) }.distinct()
        val existingUris = _tracks.value.mapTo(mutableSetOf()) { it.uri }
        val candidates = uris.distinctBy { it.toString() }
            .filterNot { it.toString() in existingUris }
        if (candidates.isEmpty()) {
            addPlaylistKeys(requestedKeys)
            onImported?.invoke()
            return
        }

        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                var rejectedDsd = false
                var rejectedCue = false
                var rejectedUnsupported = false
                val imported = candidates.mapNotNull { uri ->
                    val fileName = readDisplayName(uri)
                    when {
                        isDsd(uri, fileName) -> {
                            rejectedDsd = true
                            null
                        }
                        fileExtension(fileName ?: uri.lastPathSegment) == "cue" -> {
                            rejectedCue = true
                            null
                        }
                        !isSupportedAudio(uri, fileName) -> {
                            rejectedUnsupported = true
                            null
                        }
                        isApeFileName(fileName ?: uri.lastPathSegment.orEmpty()) -> {
                            runCatching {
                                val cached = Uri.parse(
                                    ApeTranscoder.ensureFlac(getApplication(), uri),
                                )
                                readTrack(cached, fileName)
                            }.getOrElse {
                                _playbackError.value = "APE 解码失败：${it.message ?: "文件损坏或暂不支持"}"
                                null
                            }
                        }
                        else -> readTrack(uri, fileName)
                    }
                }
                ImportResult(imported, rejectedDsd, rejectedCue, rejectedUnsupported)
            }

            // A clear requested while metadata was being read must remain authoritative.
            if (requestedVersion != libraryVersion) return@launch
            val messages = buildList {
                if (result.rejectedDsd) add(DSD_MESSAGE)
                if (result.rejectedCue) add("CUE 请在导入方式中选择“专辑文件夹”")
                if (result.rejectedUnsupported) add("已跳过非音频或暂不支持的文件")
            }
            if (messages.isNotEmpty()) {
                _playbackError.value = messages.joinToString("；")
            } else if (result.tracks.isNotEmpty()) {
                _playbackError.value = null
            }

            // Recheck on the main thread so concurrent imports cannot introduce duplicates.
            val currentUris = _tracks.value.mapTo(mutableSetOf()) { it.uri }
            val newTracks = result.tracks.filter { currentUris.add(it.uri) }
            if (newTracks.isNotEmpty()) {
                val updatedTracks = _tracks.value + newTracks
                _tracks.value = updatedTracks
                store.saveTracks(updatedTracks)
                if (source == Source.LOCAL) {
                    player.addMediaItems(newTracks.map(::toMediaItem))
                }
            }
            // Re-importing an existing single must restore its independently removable reference.
            addPlaylistKeys(result.tracks.map { localPlaylistKey(it.uri) })
            onImported?.invoke()
        }
    }

    private fun installFolderPlaceholder(
        directoryUri: Uri,
        preview: DirectoryPreview,
        active: Boolean,
    ): TrackItem {
        val baseUri = "preparing-folder:$directoryUri"
        val placeholders = if (preview.cueTracks.isNotEmpty()) {
            preview.cueTracks.mapIndexed { index, track ->
                placeholderTrack(
                    uri = "$baseUri#$index",
                    title = track.title,
                    artist = preview.cueArtist.ifBlank { track.performer },
                    preview = preview,
                    directoryUri = directoryUri,
                )
            }
        } else {
            listOf(
                placeholderTrack(
                    uri = baseUri,
                    title = preview.name,
                    artist = preview.cueArtist,
                    preview = preview,
                    directoryUri = directoryUri,
                ),
            )
        }
        _tracks.value = _tracks.value.filterNot {
            it.uri == baseUri || it.uri.startsWith("$baseUri#")
        } + placeholders
        val albumKey = "local:directory:$directoryUri"
        _preparingAlbumIds.value = _preparingAlbumIds.value + albumKey
        if (active) {
            activePreparingAlbumKey = albumKey
            _preparingProgress.value = _preparingProgress.value + (albumKey to 0)
        }
        return placeholders.first()
    }

    private fun placeholderTrack(
        uri: String,
        title: String,
        artist: String,
        preview: DirectoryPreview,
        directoryUri: Uri,
    ): TrackItem = TrackItem(
        uri = uri,
        title = title,
        artist = artist,
        album = preview.name,
        artworkUri = preview.coverUri,
        directoryUri = directoryUri.toString(),
    )

    private fun removeFolderPlaceholder(placeholder: TrackItem) {
        val baseUri = placeholder.uri.substringBefore('#')
        _tracks.value = _tracks.value.filterNot {
            it.uri == baseUri || it.uri.startsWith("$baseUri#")
        }
        placeholder.directoryUri?.let { directory ->
            val albumKey = "local:directory:$directory"
            _preparingAlbumIds.value = _preparingAlbumIds.value - albumKey
            _preparingProgress.value = _preparingProgress.value - albumKey
            if (activePreparingAlbumKey == albumKey) activePreparingAlbumKey = null
        }
    }

    private fun removeAlbumPlaceholders(ids: Set<String>) {
        if (ids.isNotEmpty()) {
            _cueAlbums.value = _cueAlbums.value.filterNot { it.id in ids }
        }
        val keys = ids.mapTo(mutableSetOf()) { "cue:$it" }
        _preparingAlbumIds.value = _preparingAlbumIds.value - keys
        _preparingProgress.value = _preparingProgress.value - keys
    }

    fun importDirectory(directoryUri: Uri, carriedPlaceholder: TrackItem? = null) {
        if (directoryImportJob?.isActive == true) {
            if (directoryUri == activeDirectoryUri || directoryUri in pendingDirectoryImports) {
                _playbackError.value = "该文件夹已在导入或队列中"
                return
            }
            pendingDirectoryImports.addLast(directoryUri)
            val fallbackName = directoryUri.lastPathSegment
                ?.substringAfterLast(':')
                ?.substringAfterLast('/')
                ?.takeIf { it.isNotBlank() }
                ?: "正在导入专辑"
            queuedFolderPlaceholders[directoryUri] = installFolderPlaceholder(
                directoryUri,
                DirectoryPreview(name = fallbackName, coverUri = null, hasCue = false),
                active = false,
            )
            viewModelScope.launch {
                repeat(12) { attempt ->
                    if (directoryUri !in pendingDirectoryImports) return@launch
                    val preview = withContext(Dispatchers.IO) {
                        runCatching { cueImporter.previewDirectory(directoryUri) }.getOrNull()
                    }
                    if (preview != null) {
                        if (directoryUri !in pendingDirectoryImports) return@launch
                        queuedFolderPlaceholders[directoryUri] =
                            installFolderPlaceholder(directoryUri, preview, active = false)
                        return@launch
                    }
                    if (attempt < 11) delay(500L)
                }
                _playbackError.value = "队列目录预读失败，开始转码后会重新读取 CUE"
            }
            return
        }
        activeDirectoryUri = directoryUri
        directoryImportJob = viewModelScope.launch {
            _importing.value = true
            ImportService.start(getApplication())
            ApeTranscoder.progressListener = { percent ->
                activePreparingAlbumKey?.let { key ->
                    _preparingProgress.value = _preparingProgress.value + (key to percent)
                }
            }
            val placeholderIds = mutableSetOf<String>()
            var importFailed = false
            var importCancelled = false
            var folderPlaceholder: TrackItem? = carriedPlaceholder
            if (carriedPlaceholder != null) {
                val albumKey = "local:directory:$directoryUri"
                activePreparingAlbumKey = albumKey
                _preparingProgress.value = _preparingProgress.value + (albumKey to 0)
            }
            try {
                val preview = withContext(Dispatchers.IO) {
                    runCatching { cueImporter.previewDirectory(directoryUri) }.getOrNull()
                }
                if (preview != null && !preview.hasCue) {
                    folderPlaceholder = installFolderPlaceholder(directoryUri, preview, active = true)
                }
                val (result, folderTracks, matchedLyrics) = withContext(Dispatchers.IO) {
                    val imported = cueImporter.importDirectory(
                        directoryUri = directoryUri,
                        onCueAlbumDiscovered = { album ->
                            folderPlaceholder?.let { placeholder ->
                                removeFolderPlaceholder(placeholder)
                                folderPlaceholder = null
                            }
                            if (_cueAlbums.value.none { it.id == album.id }) {
                                _cueAlbums.value = _cueAlbums.value + album
                                placeholderIds += album.id
                            }
                            val albumKey = "cue:${album.id}"
                            _preparingAlbumIds.value = _preparingAlbumIds.value + albumKey
                            activePreparingAlbumKey = albumKey
                            _preparingProgress.value = _preparingProgress.value + (albumKey to 0)
                        },
                        onCueAlbumReady = { album ->
                            _cueAlbums.value = _cueAlbums.value.filterNot { it.id == album.id } + album
                            placeholderIds -= album.id
                            val albumKey = "cue:${album.id}"
                            _preparingAlbumIds.value = _preparingAlbumIds.value - albumKey
                            _preparingProgress.value = _preparingProgress.value - albumKey
                            if (activePreparingAlbumKey == albumKey) activePreparingAlbumKey = null
                        },
                    )
                    val tracks = imported.audioFiles.map { file ->
                        val track = readTrack(file.uri, file.name)
                        track.copy(
                            album = resolveDirectoryAlbumName(track.album, imported.directoryName),
                            artworkUri = imported.coverUri,
                            directoryUri = directoryUri.toString(),
                        )
                    }
                    val lyricTargets = imported.audioFiles.map { file ->
                        LyricsTarget.forAudio("local:${file.uri}", file.name)
                    } + imported.albums.flatMap { album ->
                        album.tracks.map { track ->
                            LyricsTarget.forCueTrack("cue:${album.id}:${track.number}", track)
                        }
                    }
                    val lyrics = readAndStoreMatchedLyrics(imported.lyricsFiles, lyricTargets)
                    Triple(imported, tracks, lyrics)
                }

                folderPlaceholder?.let(::removeFolderPlaceholder)
                folderPlaceholder = null
                removeAlbumPlaceholders(placeholderIds)

                var interruptedCurrentCue = false
                if (result.albums.isNotEmpty()) {
                    val importedIds = result.albums.mapTo(mutableSetOf()) { it.id }
                    val previousAlbums = _cueAlbums.value
                    val previousPlaylistItems = playlistPlaybackItems()
                    if (source == Source.CUE && currentCueAlbumId in importedIds) {
                        interruptedCurrentCue = true
                        stopLocalPlayback()
                    }
                    val updated = (_cueAlbums.value.filterNot { it.id in importedIds } + result.albums)
                        .takeLast(100)
                    _cueAlbums.value = updated
                    store.saveCueAlbums(updated)
                    val updatedPlaylists = _playlists.value.map { playlist ->
                        playlist.copy(
                            keys = playlistKeysAfterCueReimport(
                                playlist.keys,
                                previousAlbums,
                                updated,
                                importedIds,
                            ),
                        )
                    }
                    _playlists.value = updatedPlaylists
                    store.savePlaylists(updatedPlaylists)
                    val activeKeys = updatedPlaylists
                        .firstOrNull { it.id == _activePlaylistId.value }
                        ?.keys
                        .orEmpty()
                    setActivePlaylistKeys(activeKeys)
                    if (source == Source.PLAYLIST &&
                        playingPlaylistId == _activePlaylistId.value &&
                        previousPlaylistItems.any { it.cueAlbumId in importedIds }
                    ) {
                        // Rebuild every affected CUE MediaItem so old audioUri/clipping cannot survive.
                        rebuildActivePlaylist(previousPlaylistItems)
                    }
                }

                if (folderTracks.isNotEmpty()) {
                    val importedByUri = folderTracks.associateBy { it.uri }
                    val existingUris = _tracks.value.mapTo(mutableSetOf()) { it.uri }
                    val updatedExisting = _tracks.value.map { importedByUri[it.uri] ?: it }
                    val newTracks = folderTracks.filterNot { it.uri in existingUris }
                    val updatedTracks = updatedExisting + newTracks
                    _tracks.value = updatedTracks
                    store.saveTracks(updatedTracks)
                    if (source == Source.LOCAL) {
                        if (newTracks.isNotEmpty()) {
                            player.addMediaItems(newTracks.map(::toMediaItem))
                        }
                        val current = updatedTracks.getOrNull(_currentIndex.value)
                        if (current != null && current.uri in importedByUri) {
                            _nowPlaying.value = current.toNowPlaying()
                        }
                    } else if (source == Source.PLAYLIST) {
                        syncPlaylistFromPlayer()
                    }
                }

                val currentMediaId = player.currentMediaItem?.mediaId
                if (currentMediaId != null && matchedLyrics.containsKey(currentMediaId)) {
                    loadLyricsForCurrentItem()
                }

                val importedFolderAlbumIds = buildSet {
                    result.albums.forEach { add(cueAlbumCustomizationKey(it.id)) }
                    folderTracks.mapNotNullTo(this) { track ->
                        track.directoryUri?.takeIf { it.isNotBlank() }?.let(::localAlbumCustomizationKey)
                    }
                }
                clearAlbumTitleOverrides(importedFolderAlbumIds)
                refreshFolderAlbumTitles()

                _playbackError.value = when {
                    interruptedCurrentCue -> "当前 CUE 专辑已更新，请重新选择分轨"
                    result.warnings.isNotEmpty() -> {
                        val extra = if (result.warnings.size > 1) "（另有 ${result.warnings.size - 1} 张有同类提示）" else ""
                        result.warnings.first() + extra
                    }
                    result.failures.isEmpty() -> null
                    else -> {
                        val albumCount = result.albums.size + if (folderTracks.isEmpty()) 0 else 1
                        "已导入 $albumCount 张专辑；跳过 ${result.failures.size} 个无效 CUE"
                    }
                }
            } catch (error: CancellationException) {
                importCancelled = true
                throw error
            } catch (error: Exception) {
                importFailed = true
                _playbackError.value = "目录导入失败：${error.message ?: "请检查目录权限和文件"}"
            } finally {
                val hasMoreImports = pendingDirectoryImports.isNotEmpty()
                val feedback = when {
                    importCancelled -> null
                    importFailed -> ImportFeedbackEvent(
                        sequence = ++importFeedbackSequence,
                        success = false,
                        foreground = appInForeground,
                    )
                    !hasMoreImports -> ImportFeedbackEvent(
                        sequence = ++importFeedbackSequence,
                        success = true,
                        foreground = appInForeground,
                    )
                    else -> null
                }
                folderPlaceholder?.let(::removeFolderPlaceholder)
                folderPlaceholder = null
                removeAlbumPlaceholders(placeholderIds)
                _importing.value = false
                ApeTranscoder.progressListener = null
                activePreparingAlbumKey = null
                _preparingProgress.value = emptyMap()
                ImportService.stop(getApplication())
                feedback?.let { event ->
                    if (!event.foreground) {
                        ImportService.notifyResult(getApplication(), event.success)
                    }
                    _importFeedback.value = event
                }
                activeDirectoryUri = null
                directoryImportJob = null
                val next = pendingDirectoryImports.removeFirstOrNull()
                if (next != null) {
                    val carried = queuedFolderPlaceholders.remove(next)
                    importDirectory(next, carried)
                }
            }
        }
    }

    fun playAlbumTrack(albumId: String, index: Int) {
        val album = _cueAlbums.value.firstOrNull { it.id == albumId } ?: return
        startCueAlbum(album, index, play = true, startPositionMs = 0L)
    }

    private fun startCueAlbum(album: CueAlbum, index: Int, play: Boolean, startPositionMs: Long) {
        val track = album.tracks.getOrNull(index) ?: return
        if (isMissingPlaybackFile(album.audioUri)) {
            _playbackError.value = "APE 播放缓存已丢失，请重新导入该专辑文件夹"
            return
        }
        source = Source.CUE
        currentCueAlbumId = album.id
        currentCueTrackIndex = index
        currentRadioStation = null
        _currentRadioUrl.value = null
        _currentIndex.value = -1
        _currentPlayableId.value = cuePlaylistKey(album.id, track.number)
        _nowPlaying.value = track.toNowPlaying(album)
        _isLive.value = false
        _position.value = startPositionMs.coerceAtLeast(0L)
        _duration.value = 0L
        _playbackError.value = null

        resumePosition.begin(startPositionMs, cuePlaylistKey(album.id, track.number))
        player.setMediaItems(
            album.tracks.map { toCueMediaItem(album, it) },
            index,
            startPositionMs.coerceAtLeast(0L),
        )
        applyPlaybackMode()
        player.playWhenReady = play
        player.prepare()
        _isPlaying.value = player.isPlaying
        updateProgress()
        persistLastPlayback()
        syncTranscription()
    }

    private fun currentArtists(): List<ArtistSummary> = groupArtists(
        _tracks.value,
        _cueAlbums.value,
        _artistCustomizations.value,
    )

    fun createArtist(name: String): String? {
        val validName = sanitizeArtistName(name) ?: return null
        if (!isArtistNameAvailable(validName, selfId = null, currentArtists = currentArtists())) return null
        var id: String
        do {
            id = "custom:${UUID.randomUUID()}"
        } while (id in _artistCustomizations.value)
        val customization = ArtistCustomization(displayName = validName, custom = true)
        saveArtistCustomization(id, customization)
        return id
    }

    fun renameArtist(id: String, name: String): Boolean {
        val validName = sanitizeArtistName(name) ?: return false
        val artists = currentArtists()
        val summary = artists.firstOrNull { it.id == id } ?: return false
        if (!isArtistNameAvailable(validName, selfId = id, currentArtists = artists)) return false
        val current = _artistCustomizations.value[id] ?: ArtistCustomization(custom = summary.custom)
        saveArtistCustomization(
            id,
            current.copy(displayName = validName, custom = summary.custom),
        )
        return true
    }

    fun setArtistAlbums(id: String, selected: Set<String>): Boolean {
        val summary = currentArtists().firstOrNull { it.id == id } ?: return false
        val availableIds = buildSet {
            groupAlbums(_tracks.value).forEach { add("local:${it.id}") }
            _cueAlbums.value.forEach { add("cue:${it.id}") }
        }
        val validSelection = selected.filterTo(linkedSetOf()) { it in availableIds }
        val automatic = summary.automaticAlbumIds
        val current = _artistCustomizations.value[id] ?: ArtistCustomization(custom = summary.custom)
        saveArtistCustomization(
            id,
            current.copy(
                includedAlbumIds = validSelection - automatic,
                excludedAlbumIds = automatic - validSelection,
                custom = summary.custom,
            ),
        )
        return true
    }

    fun reorderArtists(orderedArtistIds: List<String>) {
        val updated = withArtistSortOrder(
            _artistCustomizations.value,
            currentArtists().map { it.id },
            orderedArtistIds,
        ) ?: return
        _artistCustomizations.value = updated
        artistCustomizationStore.save(updated)
    }

    private fun saveArtistCustomization(id: String, customization: ArtistCustomization) {
        val updated = _artistCustomizations.value.toMutableMap()
        if (customization == ArtistCustomization()) updated.remove(id) else updated[id] = customization
        _artistCustomizations.value = updated.toMap()
        artistCustomizationStore.save(updated)
    }

    fun renameAlbum(albumId: String, newName: String): Boolean {
        val title = sanitizeAlbumTitle(newName) ?: return false
        if (!albumExists(albumId)) return false
        val current = _albumCustomizations.value[albumId] ?: AlbumCustomization()
        saveAlbumCustomization(albumId, current.copy(title = title))
        refreshCurrentNowPlaying()
        return true
    }

    fun toggleAlbumStarred(albumId: String) {
        if (!albumExists(albumId)) return
        val current = _albumCustomizations.value[albumId] ?: AlbumCustomization()
        saveAlbumCustomization(albumId, current.copy(starred = !current.starred))
    }

    fun reorderAlbums(orderedAlbumIds: List<String>) {
        val currentIds = _tracks.value.mapNotNull { it.directoryUri }.distinct()
            .map(::localAlbumCustomizationKey) +
            _cueAlbums.value.map { cueAlbumCustomizationKey(it.id) }
        val updated = withAlbumSortOrder(
            _albumCustomizations.value,
            currentIds,
            orderedAlbumIds,
        ) ?: return
        _albumCustomizations.value = updated
        albumCustomizationStore.save(updated)
    }

    private fun albumExists(albumId: String): Boolean = when {
        albumId.startsWith("local:directory:") -> {
            val directoryUri = albumId.removePrefix("local:directory:")
            directoryUri.isNotBlank() && _tracks.value.any { it.directoryUri == directoryUri }
        }
        albumId.startsWith("cue:") -> {
            val id = albumId.removePrefix("cue:")
            id.isNotBlank() && _cueAlbums.value.any { it.id == id }
        }
        else -> false
    }

    private fun clearAlbumTitleOverrides(albumIds: Set<String>) {
        if (albumIds.isEmpty()) return
        val updated = _albumCustomizations.value.toMutableMap()
        var changed = false
        albumIds.forEach { albumId ->
            val current = updated[albumId] ?: return@forEach
            if (current.title == null) return@forEach
            val cleared = current.copy(title = null)
            if (cleared == AlbumCustomization()) updated.remove(albumId) else updated[albumId] = cleared
            changed = true
        }
        if (!changed) return
        _albumCustomizations.value = updated.toMap()
        albumCustomizationStore.save(updated)
        refreshCurrentNowPlaying()
    }

    private fun saveAlbumCustomization(albumId: String, customization: AlbumCustomization) {
        val updated = _albumCustomizations.value.toMutableMap()
        if (customization == AlbumCustomization()) updated.remove(albumId)
        else updated[albumId] = customization
        _albumCustomizations.value = updated.toMap()
        albumCustomizationStore.save(updated)
    }

    private fun removeAlbumCustomization(albumId: String) {
        if (albumId !in _albumCustomizations.value) return
        val updated = _albumCustomizations.value.toMutableMap().apply { remove(albumId) }
        _albumCustomizations.value = updated.toMap()
        albumCustomizationStore.save(updated)
    }

    private fun refreshCurrentNowPlaying() {
        when (source) {
            Source.LOCAL -> {
                _tracks.value.getOrNull(_currentIndex.value)?.let { track ->
                    _nowPlaying.value = track.toNowPlaying()
                }
            }
            Source.CUE -> {
                val album = _cueAlbums.value.firstOrNull { it.id == currentCueAlbumId }
                val track = album?.tracks?.getOrNull(currentCueTrackIndex)
                if (album != null && track != null) _nowPlaying.value = track.toNowPlaying(album)
            }
            Source.PLAYLIST -> {
                val key = _currentPlayableId.value
                _nowPlaying.value = playlistPlaybackItems().firstOrNull { it.key == key }?.nowPlaying
            }
            Source.RADIO, Source.NONE -> Unit
        }
    }

    fun removeAlbum(albumId: String) {
        if (_cueAlbums.value.none { it.id == albumId }) return
        val previousPlaylistItems = playlistPlaybackItems()
        val removedKeys = _playlistKeys.value.filterTo(mutableSetOf()) {
            it.startsWith("cue:$albumId:")
        }
        val updated = _cueAlbums.value.filterNot { it.id == albumId }
        _cueAlbums.value = updated
        store.saveCueAlbums(updated)
        removePlaylistReferences(removedKeys, previousPlaylistItems)
        removeAlbumCustomization(cueAlbumCustomizationKey(albumId))
        if (source == Source.CUE && currentCueAlbumId == albumId) {
            stopLocalPlayback()
        }
    }

    fun removeLocalAlbum(albumId: String) {
        val entry = groupAlbums(_tracks.value).firstOrNull { it.id == albumId } ?: return
        if (source == Source.LOCAL && _currentIndex.value in entry.indexes) {
            stopLocalPlayback()
        }
        entry.indexes.sortedDescending().forEach(::removeTrack)
        removeAlbumCustomization(localAlbumCustomizationKey(entry.id.removePrefix("directory:")))
    }

    fun movePlaylistTrack(fromIndex: Int, toIndex: Int) {
        val oldTracks = _tracks.value
        if (fromIndex !in oldTracks.indices || toIndex !in oldTracks.indices) return
        if (oldTracks[fromIndex].directoryUri != null || oldTracks[toIndex].directoryUri != null) return
        if (fromIndex == toIndex) return

        val canMovePlayerItem = source == Source.LOCAL &&
            playerQueueMatches(oldTracks.map { localPlaylistKey(it.uri) })
        val currentUri = when {
            source != Source.LOCAL -> null
            _currentIndex.value in oldTracks.indices -> oldTracks[_currentIndex.value].uri
            canMovePlayerItem && player.currentMediaItemIndex in oldTracks.indices -> {
                oldTracks[player.currentMediaItemIndex].uri
            }
            else -> null
        }
        val updated = oldTracks.moveElement(fromIndex, toIndex)
        _tracks.value = updated
        store.saveTracks(updated)
        if (source != Source.LOCAL) return

        if (canMovePlayerItem) player.moveMediaItem(fromIndex, toIndex)
        val newIndex = currentUri?.let { uri -> updated.indexOfFirst { it.uri == uri } } ?: -1
        _currentIndex.value = newIndex
        _currentPlayableId.value = updated.getOrNull(newIndex)?.let { localPlaylistKey(it.uri) }
        updated.getOrNull(newIndex)?.let { track -> _nowPlaying.value = track.toNowPlaying() }
        persistLastPlayback()
    }

    fun movePlaylistTrackByUri(fromUri: String, toUri: String) {
        val tracks = _tracks.value
        val fromIndex = tracks.indexOfFirst { it.uri == fromUri && it.directoryUri == null }
        val toIndex = tracks.indexOfFirst { it.uri == toUri && it.directoryUri == null }
        if (fromIndex < 0 || toIndex < 0) return
        movePlaylistTrack(fromIndex, toIndex)
    }

    fun playPlaylistItem(key: String) {
        startPlaylist(key, play = true, startPositionMs = 0L)
    }

    fun selectPlaylist(id: String) {
        val playlist = _playlists.value.firstOrNull { it.id == id } ?: return
        if (_activePlaylistId.value == id) return
        _activePlaylistId.value = id
        _playlistKeys.value = playlist.keys
        store.saveActivePlaylistId(id)
        store.savePlaylistKeys(playlist.keys)
    }

    fun createPlaylist(name: String): Boolean {
        val playlist = newPlaylist(name, _playlists.value) ?: return false
        val updated = _playlists.value + playlist
        _playlists.value = updated
        _activePlaylistId.value = playlist.id
        _playlistKeys.value = emptyList()
        store.savePlaylists(updated)
        store.saveActivePlaylistId(playlist.id)
        store.savePlaylistKeys(emptyList())
        return true
    }

    fun renamePlaylist(id: String, name: String): Boolean {
        val validName = sanitizePlaylistName(name) ?: return false
        if (_playlists.value.none { it.id == id }) return false
        if (_playlists.value.any { it.id != id && it.name.equals(validName, ignoreCase = true) }) {
            return false
        }
        val updated = _playlists.value.map { playlist ->
            if (playlist.id == id) playlist.copy(name = validName) else playlist
        }
        _playlists.value = updated
        store.savePlaylists(updated)
        return true
    }

    private fun setActivePlaylistKeys(keys: List<String>) {
        val normalized = normalizePlaylistKeys(keys)
        _playlistKeys.value = normalized
        val updated = replacePlaylistKeys(
            _playlists.value,
            _activePlaylistId.value,
            normalized,
        )
        _playlists.value = updated
        store.savePlaylists(updated)
        store.savePlaylistKeys(normalized)
    }

    fun addToPlaylist(key: String) {
        addPlaylistKeys(listOf(key))
    }

    fun removePlaylistItem(key: String) {
        removePlaylistReferences(setOf(key))
    }

    fun movePlaylistItemByKey(fromKey: String, toKey: String) {
        val oldKeys = _playlistKeys.value
        val fromIndex = oldKeys.indexOf(fromKey)
        val toIndex = oldKeys.indexOf(toKey)
        if (fromIndex < 0 || toIndex < 0 || fromIndex == toIndex) return
        val oldItems = playlistPlaybackItems()
        val oldQueueKeys = oldItems.map { it.key }
        val canMovePlayer = source == Source.PLAYLIST && playerQueueMatches(oldQueueKeys)
        val playerFromIndex = oldQueueKeys.indexOf(fromKey)
        val playerToIndex = oldQueueKeys.indexOf(toKey)

        val updated = oldKeys.moveElement(fromIndex, toIndex)
        setActivePlaylistKeys(updated)
        if (canMovePlayer && playerFromIndex >= 0 && playerToIndex >= 0) {
            player.moveMediaItem(playerFromIndex, playerToIndex)
            syncPlaylistFromPlayer()
            persistLastPlayback()
        }
    }

    private fun addPlaylistKeys(keys: List<String>) {
        val oldItems = playlistPlaybackItems()
        val requestedItems = keys.distinct().mapNotNull(::playlistPlaybackItem)
        if (requestedItems.isEmpty()) return
        val updated = normalizePlaylistKeys(_playlistKeys.value + requestedItems.map { it.key })
        if (updated == _playlistKeys.value) return
        val oldKeySet = _playlistKeys.value.toSet()
        val additions = requestedItems.filter { it.key !in oldKeySet && it.key in updated }
        setActivePlaylistKeys(updated)
        if (source == Source.PLAYLIST && playingPlaylistId == _activePlaylistId.value &&
            additions.isNotEmpty() && playerQueueMatches(oldItems.map { it.key })
        ) {
            player.addMediaItems(additions.map { it.mediaItem })
            syncPlaylistFromPlayer()
            persistLastPlayback()
        }
    }

    private fun removePlaylistReferences(
        removedKeys: Set<String>,
        previousItems: List<PlaylistPlaybackItem> = playlistPlaybackItems(),
    ) {
        val oldActiveKeys = _playlistKeys.value
        val updated = oldActiveKeys.filterNot { it in removedKeys }
        if (updated != oldActiveKeys) setActivePlaylistKeys(updated)
        val updatedPlaylists = removeKeysFromPlaylists(_playlists.value, removedKeys)
        if (updatedPlaylists != _playlists.value) {
            _playlists.value = updatedPlaylists
            store.savePlaylists(updatedPlaylists)
        }
        if (source == Source.PLAYLIST && playingPlaylistId == _activePlaylistId.value &&
            previousItems.any { it.key in removedKeys }
        ) {
            rebuildActivePlaylist(previousItems)
        }
    }

    private fun rebuildActivePlaylist(previousItems: List<PlaylistPlaybackItem>) {
        if (source != Source.PLAYLIST) return
        val activeKey = player.currentMediaItem?.mediaId
        val activeIndex = previousItems.indexOfFirst { it.key == activeKey }
        val activePosition = player.currentPosition.coerceAtLeast(0L)
        val wasPlayWhenReady = player.playWhenReady
        val newItems = playlistPlaybackItems()
        if (newItems.isEmpty()) {
            stopLocalPlayback()
            return
        }
        val target = if (activeKey != null && newItems.any { it.key == activeKey }) {
            activeKey
        } else {
            previousItems.drop((activeIndex + 1).coerceAtLeast(0))
                .firstOrNull { candidate -> newItems.any { it.key == candidate.key } }?.key
                ?: previousItems.take(activeIndex.coerceAtLeast(0)).asReversed()
                    .firstOrNull { candidate -> newItems.any { it.key == candidate.key } }?.key
                ?: newItems.first().key
        }
        startPlaylist(
            key = target,
            play = wasPlayWhenReady,
            startPositionMs = if (target == activeKey) activePosition else 0L,
        )
    }

    private fun startPlaylist(key: String, play: Boolean, startPositionMs: Long) {
        val items = playlistPlaybackItems()
        val index = items.indexOfFirst { it.key == key }
        if (index < 0) return
        source = Source.PLAYLIST
        playingPlaylistId = _activePlaylistId.value
        applyPlaylistCurrent(items[index])
        _isLive.value = false
        _position.value = startPositionMs.coerceAtLeast(0L)
        _duration.value = 0L
        _playbackError.value = null

        resumePosition.begin(startPositionMs, items[index].key)
        player.setMediaItems(items.map { it.mediaItem }, index, startPositionMs.coerceAtLeast(0L))
        applyPlaybackMode()
        player.playWhenReady = play
        player.prepare()
        _isPlaying.value = player.isPlaying
        loadLyricsForCurrentItem()
        updateProgress()
        persistLastPlayback()
        syncTranscription()
    }

    private fun playlistPlaybackItems(): List<PlaylistPlaybackItem> =
        playlistEntries(_tracks.value, _cueAlbums.value, _playlistKeys.value)
            .mapNotNull(::playlistPlaybackItem)

    private fun playlistPlaybackItem(key: String): PlaylistPlaybackItem? =
        playlistEntries(_tracks.value, _cueAlbums.value, listOf(key))
            .firstOrNull()
            ?.let(::playlistPlaybackItem)

    private fun playlistPlaybackItem(entry: PlaylistEntry): PlaylistPlaybackItem? {
        val cueAlbumId = entry.cueAlbumId
        if (cueAlbumId == null) {
            return PlaylistPlaybackItem(
                key = entry.key,
                mediaItem = toMediaItem(entry.track),
                nowPlaying = entry.track.toNowPlaying(),
                sourceIndex = entry.sourceIndex,
            )
        }
        val album = _cueAlbums.value.firstOrNull { it.id == cueAlbumId } ?: return null
        val trackIndex = entry.cueTrackIndex ?: return null
        val track = album.tracks.getOrNull(trackIndex) ?: return null
        return PlaylistPlaybackItem(
            key = entry.key,
            mediaItem = toCueMediaItem(album, track),
            nowPlaying = track.toNowPlaying(album),
            sourceIndex = -1,
            cueAlbumId = album.id,
            cueTrackIndex = trackIndex,
        )
    }

    private fun playerQueueMatches(keys: List<String>): Boolean =
        player.mediaItemCount == keys.size && keys.indices.all { index ->
            player.getMediaItemAt(index).mediaId == keys[index]
        }

    private fun applyPlaylistCurrent(item: PlaylistPlaybackItem) {
        currentRadioStation = null
        _currentRadioUrl.value = null
        _currentPlayableId.value = item.key
        _currentIndex.value = item.sourceIndex
        currentCueAlbumId = item.cueAlbumId
        currentCueTrackIndex = item.cueTrackIndex ?: -1
        _nowPlaying.value = item.nowPlaying
    }

    private fun syncPlaylistFromPlayer() {
        val key = player.currentMediaItem?.mediaId ?: return
        val item = playlistPlaybackItems().firstOrNull { it.key == key } ?: return
        applyPlaylistCurrent(item)
    }

    private fun movePlaylist(direction: Int) {
        val items = playlistPlaybackItems()
        if (items.isEmpty()) return
        if (!playerQueueMatches(items.map { it.key })) {
            startPlaylist(items.first().key, play = true, startPositionMs = 0L)
            return
        }
        if (_playbackMode.value == MODE_SHUFFLE) {
            if (direction > 0) player.seekToNextMediaItem() else player.seekToPreviousMediaItem()
        } else {
            val current = player.currentMediaItemIndex.coerceIn(0, items.lastIndex)
            val target = (current + direction + items.size) % items.size
            player.seekTo(target, 0L)
        }
        if (player.playbackState == Player.STATE_IDLE) player.prepare()
        syncPlaylistFromPlayer()
        updateProgress()
    }

    fun playTrack(index: Int) {
        startLocal(index, play = true)
    }

    fun togglePlay() {
        if (player.mediaItemCount == 0) {
            playFirstPlaylistOrLocal()
            return
        }

        if (player.playWhenReady &&
            player.playbackState != Player.STATE_ENDED &&
            player.playbackState != Player.STATE_IDLE
        ) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_ENDED) {
                player.seekToDefaultPosition()
            }
            if (player.playbackState == Player.STATE_IDLE) {
                player.prepare()
            }
            player.play()
        }
        _isPlaying.value = player.isPlaying
        updateProgress()
        syncTranscription()
    }

    private fun playFirstPlaylistOrLocal() {
        val first = playlistPlaybackItems().firstOrNull()
        if (first != null) startPlaylist(first.key, play = true, startPositionMs = 0L)
        else if (_tracks.value.isNotEmpty()) startLocal(0, play = true)
    }

    fun next() {
        when (source) {
            Source.RADIO -> moveRadio(1)
            Source.LOCAL -> moveLocal(1)
            Source.CUE -> moveCue(1)
            Source.PLAYLIST -> movePlaylist(1)
            Source.NONE -> playFirstPlaylistOrLocal()
        }
    }

    fun previous() {
        when (source) {
            Source.RADIO -> moveRadio(-1)
            Source.LOCAL -> moveLocal(-1)
            Source.CUE -> moveCue(-1)
            Source.PLAYLIST -> movePlaylist(-1)
            Source.NONE -> playFirstPlaylistOrLocal()
        }
    }

    fun seekTo(position: Long) {
        if (player.mediaItemCount == 0) return
        val requested = position.coerceAtLeast(0L)
        val knownDuration = player.duration
        val target = if (!_isLive.value && knownDuration > 0L) {
            requested.coerceAtMost(knownDuration)
        } else {
            requested
        }
        resumePosition.clear()
        player.seekTo(target)
        updateProgress()
    }

    fun importLyrics(uri: Uri) {
        lyricsLoadJob?.cancel()
        val mediaId = player.currentMediaItem?.mediaId.orEmpty()
        if (mediaId.isEmpty() || mediaId.startsWith("radio:")) {
            _lyricsMessage.value = "请先播放本地歌曲或 CUE 分轨，再导入 LRC 歌词"
            return
        }
        _lyricsMessage.value = "正在读取歌词…"
        viewModelScope.launch {
            try {
                val (raw, parsed) = withContext(Dispatchers.IO) {
                    val raw = readLyrics(uri)
                    val parsed = LrcParser.parse(raw)
                    if (parsed.isEmpty()) {
                        throw IllegalArgumentException("未检测到有效 LRC 时间标签，例如 [00:12.50]")
                    }
                    raw to parsed
                }
                lyricsPrefs.edit().putString(mediaId, raw).apply()
                if (player.currentMediaItem?.mediaId == mediaId) {
                    _lyrics.value = parsed
                    _lyricsMessage.value = "已加载 ${parsed.size} 行同步歌词"
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (invalid: IllegalArgumentException) {
                _lyricsMessage.value = invalid.message ?: "歌词格式无效"
            } catch (_: Exception) {
                _lyricsMessage.value = "歌词读取失败，请重新选择本机 LRC 文件"
            }
        }
    }

    fun clearCurrentLyrics() {
        lyricsLoadJob?.cancel()
        val mediaId = player.currentMediaItem?.mediaId.orEmpty()
        if (mediaId.isNotEmpty()) {
            lyricsPrefs.edit().remove(mediaId).apply()
        }
        _lyrics.value = emptyList()
        _lyricsMessage.value = "已移除当前歌曲歌词"
    }

    fun setPlaybackMode(mode: Int) {
        if (mode !in MODE_REPEAT_ALL..MODE_REPEAT_OFF) return
        _playbackMode.value = mode
        applyPlaybackMode()
    }

    fun removeTrack(index: Int) {
        val oldTracks = _tracks.value
        if (index !in oldTracks.indices) return
        val previousPlaylistItems = playlistPlaybackItems()
        val removedKey = localPlaylistKey(oldTracks[index].uri)

        val oldPlayerIndex = player.currentMediaItemIndex
        val playingIndex = when {
            source != Source.LOCAL -> -1
            _currentIndex.value in oldTracks.indices -> _currentIndex.value
            oldPlayerIndex in oldTracks.indices -> oldPlayerIndex
            else -> -1
        }
        val wasPlayWhenReady = player.playWhenReady
        val updatedTracks = oldTracks.toMutableList().apply { removeAt(index) }
        _tracks.value = updatedTracks
        store.saveTracks(updatedTracks)
        removePlaylistReferences(setOf(removedKey), previousPlaylistItems)

        if (source != Source.LOCAL) return
        if (updatedTracks.isEmpty()) {
            stopLocalPlayback()
            return
        }

        if (index == playingIndex) {
            val replacementIndex = index.coerceAtMost(updatedTracks.lastIndex)
            startLocal(replacementIndex, play = wasPlayWhenReady)
            return
        }

        if (index in 0 until player.mediaItemCount) {
            player.removeMediaItem(index)
        }
        val adjustedIndex = when {
            playingIndex < 0 -> -1
            index < playingIndex -> playingIndex - 1
            else -> playingIndex
        }
        _currentIndex.value = adjustedIndex
        _currentPlayableId.value = updatedTracks.getOrNull(adjustedIndex)?.let { localPlaylistKey(it.uri) }
        _nowPlaying.value = updatedTracks.getOrNull(adjustedIndex)?.toNowPlaying()
        updateProgress()
    }

    fun searchRadio(query: String) {
        radioSearchJob?.cancel()
        val version = ++radioSearchVersion
        _radioSearching.value = true
        _radioError.value = null

        radioSearchJob = viewModelScope.launch {
            try {
                val results = radioRepository.search(query)
                if (version == radioSearchVersion) {
                    _searchResults.value = results
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (version == radioSearchVersion) {
                    _searchResults.value = emptyList()
                    _radioError.value = "电台搜索失败，请检查网络后重试"
                }
            } finally {
                if (version == radioSearchVersion) {
                    _radioSearching.value = false
                }
            }
        }
    }

    fun playRadio(station: RadioStation, fromSearch: Boolean) {
        val url = station.url.trim()
        if (url.isEmpty()) {
            _playbackError.value = "电台地址无效"
            return
        }
        val playableStation = station.copy(
            name = station.name.ifBlank { "未命名电台" },
            url = url,
        )
        source = Source.RADIO
        currentRadioStation = playableStation
        radioFromSearch = fromSearch
        currentCueAlbumId = null
        currentCueTrackIndex = -1
        _currentIndex.value = -1
        _currentRadioUrl.value = url
        _currentPlayableId.value = null
        _nowPlaying.value = playableStation.toNowPlaying()
        _isLive.value = true
        _position.value = 0L
        _duration.value = 0L
        _playbackError.value = null

        val available = if (fromSearch) _searchResults.value else _savedStations.value
        val queue = if (available.none { it.url == url }) {
            listOf(playableStation)
        } else {
            available.map { candidate -> if (candidate.url == url) playableStation else candidate }
        }
        val startIndex = queue.indexOfFirst { it.url == url }.coerceAtLeast(0)
        resumePosition.begin(0L, "radio:$url")
        player.setMediaItems(queue.map(::toRadioMediaItem), startIndex, C.TIME_UNSET)
        applyPlaybackMode()
        player.prepare()
        player.play()
        updateProgress()
        persistLastPlayback()
        syncTranscription()
    }

    fun saveRadio(station: RadioStation) {
        val url = station.url.trim()
        if (url.isEmpty()) return
        val saved = station.copy(
            id = station.id.ifBlank { url },
            name = station.name.ifBlank { "未命名电台" },
            url = url,
        )
        val updated = (listOf(saved) + _savedStations.value.filterNot { it.url == url })
            .take(LibraryStore.MAX_STATIONS)
        _savedStations.value = updated
        store.saveStations(updated)
    }

    fun moveRadioStation(fromIndex: Int, toIndex: Int) {
        val oldStations = _savedStations.value
        if (fromIndex !in oldStations.indices || toIndex !in oldStations.indices) return
        if (fromIndex == toIndex) return
        val canMovePlayerItem = source == Source.RADIO &&
            player.mediaItemCount == oldStations.size &&
            oldStations.indices.all { index ->
                player.getMediaItemAt(index).mediaId == "radio:${oldStations[index].url}"
            }
        val activeStation = currentRadioStation
        val activeUrl = _currentRadioUrl.value

        val updated = oldStations.moveElement(fromIndex, toIndex)
        _savedStations.value = updated
        store.saveStations(updated)
        if (!canMovePlayerItem) return

        player.moveMediaItem(fromIndex, toIndex)
        currentRadioStation = activeStation
        _currentRadioUrl.value = activeUrl
        persistLastPlayback()
    }

    fun moveRadioStationByUrl(fromUrl: String, toUrl: String) {
        val stations = _savedStations.value
        val fromIndex = stations.indexOfFirst { it.url == fromUrl }
        val toIndex = stations.indexOfFirst { it.url == toUrl }
        if (fromIndex < 0 || toIndex < 0) return
        moveRadioStation(fromIndex, toIndex)
    }

    fun removeRadio(station: RadioStation) {
        val updated = _savedStations.value.filterNot { it.url == station.url }
        if (updated.size == _savedStations.value.size) return
        val wasCurrent = source == Source.RADIO &&
            !radioFromSearch &&
            _currentRadioUrl.value == station.url
        _savedStations.value = updated
        store.saveStations(updated)
        if (wasCurrent) {
            if (_tracks.value.isNotEmpty()) {
                startLocal(0, play = false)
            } else {
                stopLocalPlayback()
            }
        } else if (source == Source.RADIO && !radioFromSearch) {
            val removedMediaId = "radio:${station.url}"
            for (index in player.mediaItemCount - 1 downTo 0) {
                if (player.getMediaItemAt(index).mediaId == removedMediaId) {
                    player.removeMediaItem(index)
                }
            }
            syncRadioFromPlayer()
        }
    }

    fun consumeImportFeedback(sequence: Long) {
        if (_importFeedback.value?.sequence == sequence) {
            _importFeedback.value = null
        }
    }

    fun refreshApeCacheSize() {
        viewModelScope.launch {
            _apeCacheBytes.value = withContext(Dispatchers.IO) {
                ApeTranscoder.cacheSizeBytes(getApplication())
            }
        }
    }

    fun clearApeCache() {
        if (_importing.value) {
            _playbackError.value = "正在导入专辑，完成后才能清理 APE 缓存"
            return
        }
        viewModelScope.launch {
            val freed = withContext(Dispatchers.IO) {
                ApeTranscoder.clearCache(getApplication())
            }
            _apeCacheBytes.value = ApeTranscoder.cacheSizeBytes(getApplication())
            _playbackError.value = if (freed > 0L) "已清理 APE 播放缓存" else null
        }
    }

    /** Clears local tracks and CUE album records; original files and radio data are retained. */
    fun clearLibrary() {
        libraryVersion++
        directoryImportJob?.cancel()
        pendingDirectoryImports.clear()
        queuedFolderPlaceholders.clear()
        _preparingAlbumIds.value = emptySet()
        _tracks.value = emptyList()
        _cueAlbums.value = emptyList()
        store.saveTracks(emptyList())
        store.saveCueAlbums(emptyList())
        _playlistKeys.value = emptyList()
        _playlists.value = listOf(Playlist(DEFAULT_PLAYLIST_ID, "默认播放列表", emptyList()))
        _activePlaylistId.value = DEFAULT_PLAYLIST_ID
        store.savePlaylistKeys(emptyList())
        store.savePlaylists(_playlists.value)
        store.saveActivePlaylistId(DEFAULT_PLAYLIST_ID)
        _albumCustomizations.value = emptyMap()
        albumCustomizationStore.save(emptyMap())
        _artistCustomizations.value = emptyMap()
        artistCustomizationStore.save(emptyMap())
        lyricsPrefs.edit().clear().apply()
        if (source != Source.RADIO) {
            stopLocalPlayback()
        }
    }

    /** Reloads preferences restored on the worker thread; called on main before Activity recreation. */
    private fun migrateRestoredContentUris() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
            !PublicStorageAccess.canReadSharedStorage(getApplication())
        ) return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                val root = Environment.getExternalStorageDirectory().absolutePath
                val resolver = getApplication<Application>().contentResolver
                fun mapped(value: String): String =
                    ExternalStorageMigration.fileUri(value, root)
                        ?: ExternalStorageMigration.mediaStoreUri(resolver, value)
                        ?: value
                fun mappedNullable(value: String?): String? = value?.let(::mapped)

                val migratedTracks = _tracks.value.map { track ->
                    if (track.uri.startsWith("preparing-folder:")) {
                        track
                    } else {
                        track.copy(
                            uri = mapped(track.uri),
                            artworkUri = mappedNullable(track.artworkUri),
                            directoryUri = mappedNullable(track.directoryUri),
                        )
                    }
                }
                val migratedCues = _cueAlbums.value.map { album ->
                    album.copy(
                        directoryUri = mapped(album.directoryUri),
                        cueUri = mapped(album.cueUri),
                        audioUri = mapped(album.audioUri),
                        coverUri = mappedNullable(album.coverUri),
                    )
                }
                fun migratedKey(key: String): String =
                    if (key.startsWith("local:")) {
                        "local:" + mapped(key.removePrefix("local:"))
                    } else {
                        key
                    }
                val migratedPlaylists = _playlists.value.map { playlist ->
                    playlist.copy(keys = playlist.keys.map(::migratedKey))
                }
                val changed = migratedTracks != _tracks.value ||
                    migratedCues != _cueAlbums.value ||
                    migratedPlaylists != _playlists.value
                if (!changed) {
                    null
                } else {
                    val migratedActive = migratedPlaylists.firstOrNull {
                        it.id == _activePlaylistId.value
                    }?.keys.orEmpty()
                    val lyricEdits = lyricsPrefs.edit()
                    var lyricChanged = false
                    lyricsPrefs.all.forEach { (key, value) ->
                        val text = value as? String ?: return@forEach
                        if (!key.startsWith("local:")) return@forEach
                        val newKey = migratedKey(key)
                        if (newKey != key) {
                            lyricEdits.putString(newKey, text)
                            lyricEdits.remove(key)
                            lyricChanged = true
                        }
                    }
                    val lastUri = playbackPrefs.getString(KEY_LAST_URI, null)
                    val lastPlayable = playbackPrefs.getString(KEY_LAST_PLAYABLE_ID, null)
                    val lastUriMapped = lastUri?.let(::mapped)
                    val lastPlayableMapped = lastPlayable?.let(::migratedKey)
                    if (lastUriMapped != null && lastUriMapped != lastUri) {
                        playbackPrefs.edit().putString(KEY_LAST_URI, lastUriMapped).apply()
                    }
                    if (lastPlayableMapped != null && lastPlayableMapped != lastPlayable) {
                        playbackPrefs.edit()
                            .putString(KEY_LAST_PLAYABLE_ID, lastPlayableMapped)
                            .apply()
                    }
                    if (lyricChanged) lyricEdits.apply()
                    store.saveTracks(migratedTracks)
                    store.saveCueAlbums(migratedCues)
                    store.savePlaylists(migratedPlaylists)
                    store.saveActivePlaylistId(_activePlaylistId.value)
                    store.savePlaylistKeys(migratedActive)
                    Triple(migratedTracks, migratedCues, migratedPlaylists to migratedActive)
                }
            } ?: return@launch
            _tracks.value = result.first
            _cueAlbums.value = result.second
            _playlists.value = result.third.first
            _playlistKeys.value = result.third.second
            refreshFolderAlbumTitles()
        }
    }

    internal fun reloadRestoredConfiguration() {
        libraryVersion++
        directoryImportJob?.cancel()
        pendingDirectoryImports.clear()
        queuedFolderPlaceholders.clear()
        _preparingAlbumIds.value = emptySet()
        radioSearchJob?.cancel()
        externalAudioRequestGate.begin()
        _importing.value = false
        _radioSearching.value = false
        stopLocalPlayback()

        _tracks.value = store.loadTracks()
        _savedStations.value = store.loadStations()
        _cueAlbums.value = store.loadCueAlbums()
        val restoredPlaylistKeys = store.loadPlaylistKeys()
        val restoredPlaylists = initialPlaylists(
            stored = store.loadPlaylists(),
            legacyKeys = restoredPlaylistKeys,
            migratedKeys = migrateSingleTrackPlaylistKeys(_tracks.value),
        )
        _playlists.value = restoredPlaylists
        val restoredActiveId = store.loadActivePlaylistId()
            ?.takeIf { id -> restoredPlaylists.any { it.id == id } }
            ?: restoredPlaylists.first().id
        _activePlaylistId.value = restoredActiveId
        _playlistKeys.value = restoredPlaylists.first { it.id == restoredActiveId }.keys
        store.savePlaylists(restoredPlaylists)
        store.saveActivePlaylistId(restoredActiveId)
        store.savePlaylistKeys(_playlistKeys.value)
        _albumCustomizations.value = albumCustomizationStore.load()
        _artistCustomizations.value = artistCustomizationStore.load()
        _folderAlbumTitles.value = emptyMap()
        _preparingAlbumIds.value = emptySet()
        migrateRestoredContentUris()
        refreshFolderAlbumTitles()
        _transcriptionEnabled.value = asrPrefs.getBoolean(KEY_TRANSCRIPTION_ENABLED, false)
        _searchResults.value = emptyList()
        _radioError.value = null
        _playbackError.value = null
    }

    internal fun beginExternalAudioOpen(): Long = externalAudioRequestGate.begin()

    internal fun isLatestExternalAudioOpen(token: Long): Boolean =
        externalAudioRequestGate.isLatest(token)

    internal fun reportExternalAudioError(message: String) {
        _playbackError.value = message
    }

    fun reportMediaSessionError() {
        _playbackError.value = "系统媒体控制连接失败，应用内播放仍可使用"
    }

    fun clearError() {
        _playbackError.value = null
        _radioError.value = null
    }

    fun setAppInForeground(inForeground: Boolean) {
        if (appInForeground == inForeground) return
        appInForeground = inForeground
        if (!inForeground) persistLastPlayback() else migrateRestoredContentUris()
        syncTranscription()
    }

    fun setTranscriptionEnabled(enabled: Boolean) {
        asrPrefs.edit().putBoolean(KEY_TRANSCRIPTION_ENABLED, enabled).apply()
        _transcriptionEnabled.value = enabled
        if (!enabled) transcriptionController.stop()
        syncTranscription()
    }

    fun downloadAsrModel() {
        if (asrModelState.value.status == AsrModelStatus.DOWNLOADING) return
        viewModelScope.launch {
            asrModelManager.download()
            syncTranscription()
        }
    }

    fun deleteAsrModel() {
        transcriptionController.stop(clearText = true)
        setTranscriptionEnabled(false)
        viewModelScope.launch { asrModelManager.delete() }
    }

    override fun onCleared() {
        persistLastPlayback()
        mainHandler.removeCallbacks(progressRunnable)
        player.removeListener(playerListener)
        transcriptionController.close()
        super.onCleared()
    }

    private fun startLocal(index: Int, play: Boolean, startPositionMs: Long = 0L) {
        val currentTracks = _tracks.value
        if (index !in currentTracks.indices) return
        if (isMissingPlaybackFile(currentTracks[index].uri)) {
            _playbackError.value = "APE 播放缓存已丢失，请重新导入该文件"
            return
        }

        source = Source.LOCAL
        currentRadioStation = null
        currentCueAlbumId = null
        currentCueTrackIndex = -1
        _currentRadioUrl.value = null
        _currentIndex.value = index
        _currentPlayableId.value = localPlaylistKey(currentTracks[index].uri)
        _nowPlaying.value = currentTracks[index].toNowPlaying()
        _isLive.value = false
        _position.value = startPositionMs.coerceAtLeast(0L)
        _duration.value = 0L
        _playbackError.value = null

        resumePosition.begin(startPositionMs, localPlaylistKey(currentTracks[index].uri))
        player.setMediaItems(currentTracks.map(::toMediaItem), index, startPositionMs.coerceAtLeast(0L))
        applyPlaybackMode()
        player.playWhenReady = play
        player.prepare()
        _isPlaying.value = player.isPlaying
        updateProgress()
        persistLastPlayback()
        syncTranscription()
    }

    private fun moveLocal(direction: Int) {
        val currentTracks = _tracks.value
        if (currentTracks.isEmpty()) return
        if (!playerQueueMatches(currentTracks.map { localPlaylistKey(it.uri) })) {
            playTrack(0)
            return
        }

        if (_playbackMode.value == MODE_SHUFFLE) {
            if (direction > 0) {
                player.seekToNextMediaItem()
            } else {
                player.seekToPreviousMediaItem()
            }
            syncLocalFromPlayer()
            updateProgress()
            return
        }

        val actualIndex = player.currentMediaItemIndex
        val current = when {
            _currentIndex.value in currentTracks.indices -> _currentIndex.value
            actualIndex in currentTracks.indices -> actualIndex
            else -> 0
        }
        val target = (current + direction + currentTracks.size) % currentTracks.size
        player.seekTo(target, 0L)
        if (player.playbackState == Player.STATE_IDLE) {
            player.prepare()
        }
        syncLocalFromPlayer()
        updateProgress()
    }

    private fun moveRadio(direction: Int) {
        val count = player.mediaItemCount
        if (source != Source.RADIO || count == 0) return
        if (_playbackMode.value == MODE_SHUFFLE) {
            if (direction > 0) player.seekToNextMediaItem()
            else player.seekToPreviousMediaItem()
        } else {
            val current = player.currentMediaItemIndex.coerceIn(0, count - 1)
            val target = (current + direction + count) % count
            player.seekTo(target, C.TIME_UNSET)
        }
        if (player.playbackState == Player.STATE_IDLE) player.prepare()
        syncRadioFromPlayer()
        updateProgress()
    }

    private fun moveCue(direction: Int) {
        val album = _cueAlbums.value.firstOrNull { it.id == currentCueAlbumId } ?: return
        if (album.tracks.isEmpty()) return
        if (!playerQueueMatches(album.tracks.map { cuePlaylistKey(album.id, it.number) })) {
            playAlbumTrack(album.id, 0)
            return
        }

        if (_playbackMode.value == MODE_SHUFFLE) {
            if (direction > 0) player.seekToNextMediaItem()
            else player.seekToPreviousMediaItem()
        } else {
            val current = player.currentMediaItemIndex.coerceIn(0, album.tracks.lastIndex)
            val target = (current + direction + album.tracks.size) % album.tracks.size
            player.seekTo(target, 0L)
            if (player.playbackState == Player.STATE_IDLE) player.prepare()
        }
        syncCueFromPlayer()
        updateProgress()
    }

    private fun syncCueFromPlayer() {
        val album = _cueAlbums.value.firstOrNull { it.id == currentCueAlbumId } ?: return
        val mediaId = player.currentMediaItem?.mediaId ?: return
        val index = album.tracks.indexOfFirst { cuePlaylistKey(album.id, it.number) == mediaId }
        val track = album.tracks.getOrNull(index)
        currentCueTrackIndex = if (track == null) -1 else index
        _currentPlayableId.value = mediaId.takeIf { track != null }
        if (track != null) {
            _currentIndex.value = -1
            _nowPlaying.value = track.toNowPlaying(album)
        }
    }

    private fun syncRadioFromPlayer() {
        val item = player.currentMediaItem ?: return
        val url = item.localConfiguration?.uri?.toString()
            ?: item.mediaId.takeIf { it.startsWith("radio:") }?.removePrefix("radio:")
            ?: return
        val known = (_searchResults.value + _savedStations.value).firstOrNull { it.url == url }
        val station = known ?: RadioStation(
            id = url,
            name = item.mediaMetadata.title?.toString().orEmpty().ifBlank { "未命名电台" },
            url = url,
        )
        currentRadioStation = station
        _currentRadioUrl.value = url
        _currentPlayableId.value = null
        currentCueAlbumId = null
        currentCueTrackIndex = -1
        _nowPlaying.value = station.toNowPlaying()
    }

    private fun syncLocalFromPlayer() {
        val mediaId = player.currentMediaItem?.mediaId ?: return
        val index = _tracks.value.indexOfFirst { localPlaylistKey(it.uri) == mediaId }
        val track = _tracks.value.getOrNull(index)
        _currentIndex.value = if (track == null) -1 else index
        _currentPlayableId.value = mediaId.takeIf { track != null }
        if (track != null) {
            currentCueAlbumId = null
            currentCueTrackIndex = -1
            _nowPlaying.value = track.toNowPlaying()
        }
    }

    private fun applyPlaybackMode() {
        when (_playbackMode.value) {
            MODE_REPEAT_OFF -> {
                player.repeatMode = Player.REPEAT_MODE_OFF
                player.shuffleModeEnabled = false
            }
            MODE_REPEAT_ONE -> {
                player.repeatMode = Player.REPEAT_MODE_ONE
                player.shuffleModeEnabled = false
            }
            MODE_SHUFFLE -> {
                player.repeatMode = Player.REPEAT_MODE_ALL
                player.shuffleModeEnabled = true
            }
            else -> {
                player.repeatMode = Player.REPEAT_MODE_ALL
                player.shuffleModeEnabled = false
            }
        }
    }

    private fun loadLyricsForCurrentItem() {
        lyricsLoadJob?.cancel()
        val mediaId = player.currentMediaItem?.mediaId.orEmpty()
        if (mediaId.isEmpty() || mediaId.startsWith("radio:")) {
            _lyrics.value = emptyList()
            _lyricsMessage.value = null
            return
        }
        val raw = lyricsPrefs.getString(mediaId, null).orEmpty()
        val savedLyrics = LrcParser.parse(raw)
        if (savedLyrics.isNotEmpty()) {
            _lyrics.value = savedLyrics
            _lyricsMessage.value = null
            return
        }

        val directoryUri = directoryUriForLyrics(mediaId)
        _lyrics.value = emptyList()
        if (directoryUri == null) {
            // Individually imported files have no directory grant to search.
            _lyricsMessage.value = null
            return
        }
        _lyricsMessage.value = "正在匹配同步歌词…"
        lyricsLoadJob = viewModelScope.launch {
            val matched = withContext(Dispatchers.IO) {
                try {
                    val files = cueImporter.listLyricsFiles(Uri.parse(directoryUri))
                    val targets = directoryLyricsTargets(directoryUri)
                    readAndStoreMatchedLyrics(files, targets)[mediaId]
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // SAF permission/provider failures stay a quiet "not found" state.
                    null
                }
            }
            if (player.currentMediaItem?.mediaId != mediaId) return@launch
            _lyrics.value = matched.orEmpty()
            _lyricsMessage.value = if (matched == null) "未找到同步歌词" else null
        }
    }

    private fun directoryUriForLyrics(mediaId: String): String? {
        if (mediaId.startsWith("local:")) {
            val uri = mediaId.removePrefix("local:")
            return _tracks.value.firstOrNull { it.uri == uri }
                ?.directoryUri?.takeIf { it.isNotBlank() }
        }
        if (mediaId.startsWith("cue:")) {
            return _cueAlbums.value.firstOrNull { album ->
                album.tracks.any { track -> mediaId == "cue:${album.id}:${track.number}" }
            }?.directoryUri?.takeIf { it.isNotBlank() }
        }
        return null
    }

    private fun directoryLyricsTargets(directoryUri: String): List<LyricsTarget> {
        val localTargets = _tracks.value.filter { it.directoryUri == directoryUri }.mapNotNull { track ->
            val fileName = readDisplayName(Uri.parse(track.uri)) ?: return@mapNotNull null
            LyricsTarget.forAudio("local:${track.uri}", fileName)
        }
        val cueTargets = _cueAlbums.value.filter { it.directoryUri == directoryUri }.flatMap { album ->
            album.tracks.map { track ->
                LyricsTarget.forCueTrack("cue:${album.id}:${track.number}", track)
            }
        }
        return localTargets + cueTargets
    }

    private fun readAndStoreMatchedLyrics(
        files: List<DirectoryLyricsFile>,
        targets: List<LyricsTarget>,
    ): Map<String, List<LyricLine>> {
        val matches = LyricsMatcher.match(
            targets,
            files.map { LyricsFile(uri = it.uri.toString(), name = it.name) },
        )
        val loaded = mutableMapOf<String, List<LyricLine>>()
        val editor = lyricsPrefs.edit()
        var changed = false
        matches.forEach { (mediaId, uri) ->
            // Re-importing a folder must not replace lyrics explicitly chosen by the user.
            if (lyricsPrefs.contains(mediaId)) return@forEach
            try {
                val raw = readLyrics(Uri.parse(uri))
                val parsed = LrcParser.parse(raw)
                if (parsed.isEmpty()) return@forEach
                editor.putString(mediaId, raw)
                loaded[mediaId] = parsed
                changed = true
            } catch (_: Exception) {
                // One inaccessible or malformed LRC must not fail the directory import.
            }
        }
        if (changed) editor.apply()
        return loaded
    }

    private fun readLyrics(uri: Uri): String {
        val output = ByteArrayOutputStream()
        getApplication<Application>().contentResolver.openInputStream(uri)?.use { input ->
            val buffer = ByteArray(8_192)
            var total = 0
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                total += count
                if (total > MAX_LYRICS_BYTES) {
                    throw IllegalArgumentException("歌词文件不能超过 512 KB")
                }
                output.write(buffer, 0, count)
            }
        } ?: throw IllegalArgumentException("无法打开歌词文件")
        return decodeLyrics(output.toByteArray())
    }

    private fun decodeLyrics(bytes: ByteArray): String {
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        }
        val utf8 = try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
                .toString()
        } catch (_: CharacterCodingException) {
            null
        }
        return (utf8 ?: String(bytes, Charset.forName("GB18030"))).removePrefix("\uFEFF")
    }

    private fun syncTranscription() {
        val stationUrl = _currentRadioUrl.value
        val radioActive = source == Source.RADIO
        if (appInForeground && radioActive && stationUrl != null && player.isPlaying &&
            _transcriptionEnabled.value && asrModelState.value.status == AsrModelStatus.READY
        ) {
            transcriptionController.start(stationUrl)
        } else {
            transcriptionController.stop(clearText = !radioActive)
        }
    }

    private fun stopLocalPlayback() {
        lyricsLoadJob?.cancel()
        resumePosition.clear()
        playingPlaylistId = null
        source = Source.NONE
        playbackPrefs.edit().clear().apply()
        currentRadioStation = null
        currentCueAlbumId = null
        currentCueTrackIndex = -1
        mainHandler.removeCallbacks(progressRunnable)
        player.stop()
        player.clearMediaItems()
        _nowPlaying.value = null
        _isPlaying.value = false
        _isBuffering.value = false
        _lyrics.value = emptyList()
        _lyricsMessage.value = null
        _currentIndex.value = -1
        _currentPlayableId.value = null
        _currentRadioUrl.value = null
        _position.value = 0L
        _duration.value = 0L
        _isLive.value = false
        syncTranscription()
    }

    private fun isMissingPlaybackFile(uriString: String): Boolean {
        val uri = Uri.parse(uriString)
        return uri.scheme == "file" && uri.path?.let { !File(it).isFile } == true
    }

    private fun updateProgress() {
        if (source == Source.NONE || player.mediaItemCount == 0) {
            _position.value = 0L
            _duration.value = 0L
            _isLive.value = false
            return
        }
        _position.value = resumePosition.resolve(
            playerPositionMs = player.currentPosition,
            currentMediaId = player.currentMediaItem?.mediaId,
            isReady = player.playbackState == Player.STATE_READY ||
                player.playbackState == Player.STATE_ENDED,
        )
        _duration.value = player.duration.let { value ->
            if (value == C.TIME_UNSET || value < 0L) 0L else value
        }
        _isLive.value = source == Source.RADIO || player.isCurrentMediaItemLive
    }

    private fun toRadioMediaItem(station: RadioStation): MediaItem {
        return MediaItem.Builder()
            .setMediaId("radio:${station.url}")
            .setUri(station.url)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(station.name)
                    .setArtist("网络电台")
                    .build(),
            )
            .build()
    }

    private fun toMediaItem(track: TrackItem): MediaItem {
        return MediaItem.Builder()
            .setMediaId(localPlaylistKey(track.uri))
            .setUri(Uri.parse(track.uri))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(track.title)
                    .setArtist(track.artist)
                    .setAlbumTitle(track.album)
                    .setArtworkUri(track.artworkUri?.let(Uri::parse))
                    .build(),
            )
            .build()
    }

    private fun toCueMediaItem(album: CueAlbum, track: CueTrack): MediaItem {
        val clipping = MediaItem.ClippingConfiguration.Builder()
            .setStartPositionMs(track.startMs)
            .apply {
                track.endMs?.let { endMs -> setEndPositionMs(endMs) }
            }
            .build()
        return MediaItem.Builder()
            .setMediaId(cuePlaylistKey(album.id, track.number))
            .setUri(Uri.parse(album.audioUri))
            .setClippingConfiguration(clipping)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(track.title)
                    .setArtist(track.performer)
                    .setAlbumTitle(album.title)
                    .setArtworkUri(album.coverUri?.let(Uri::parse))
                    .build(),
            )
            .build()
    }

    private fun readTrack(
        uri: Uri,
        fileName: String?,
        requireWavRead: Boolean = false,
    ): TrackItem {
        val metadata = readEmbeddedTrackMetadata(uri, fileName, requireWavRead)
        return TrackItem(
            uri = uri.toString(),
            title = metadata.title ?: fileName
                ?.substringBeforeLast('.')
                ?.takeIf { it.isNotBlank() }
                ?: "未知音频",
            artist = metadata.artist ?: "未知艺术家",
            album = metadata.album ?: "未知专辑",
        )
    }

    private fun readEmbeddedTrackMetadata(
        uri: Uri,
        fileName: String?,
        requireWavRead: Boolean,
    ): WavMetadata {
        var systemTitle: String? = null
        var systemArtist: String? = null
        var systemAlbum: String? = null
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(getApplication(), uri)
            systemTitle = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
            systemArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
            systemAlbum = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
        } catch (_: Exception) {
            // WAV's own reader may still recover tags when the platform extractor cannot.
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
                // Some platform extractors can also fail while releasing native resources.
            }
        }

        val wav = if (isWavFile(uri, fileName)) {
            try {
                getApplication<Application>().contentResolver.openInputStream(uri)?.use { input ->
                    WavMetadataReader.read(input.buffered())
                } ?: if (requireWavRead) throw IOException("无法打开 WAV 文件") else null
            } catch (error: Exception) {
                if (requireWavRead) throw error
                null
            }
        } else {
            null
        }
        return WavMetadata(
            title = validTag(wav?.title) ?: validTag(systemTitle),
            artist = validTag(wav?.artist) ?: validTag(systemArtist),
            album = validAlbumTag(wav?.album) ?: validAlbumTag(systemAlbum),
        )
    }

    private fun validTag(value: String?): String? = value?.trim()?.takeIf { it.isNotEmpty() }

    private fun validAlbumTag(value: String?): String? = validTag(value)?.takeUnless(::isUnknownAlbumName)

    private fun isWavFile(uri: Uri, fileName: String?): Boolean =
        fileExtension(fileName ?: uri.lastPathSegment) in setOf("wav", "wave")

    private fun readDisplayName(uri: Uri): String? {
        if (uri.scheme == ContentResolver.SCHEME_CONTENT) {
            try {
                getApplication<Application>().contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME),
                    null,
                    null,
                    null,
                )?.use { cursor ->
                    val column = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (column >= 0 && cursor.moveToFirst()) {
                        val name = cursor.getString(column)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            } catch (_: Exception) {
                // Fall through to the URI path when a provider cannot supply display metadata.
            }
        }
        return uri.lastPathSegment
            ?.substringAfterLast('/')
            ?.takeIf { it.isNotBlank() }
    }

    private fun fileExtension(value: String?): String = value
        ?.substringBefore('?')
        ?.substringAfterLast('.', "")
        ?.lowercase()
        .orEmpty()

    private fun isSupportedAudio(uri: Uri, fileName: String?): Boolean {
        if (fileExtension(fileName ?: uri.lastPathSegment) in supportedAudioExtensions) return true
        val mimeType = try {
            getApplication<Application>().contentResolver.getType(uri).orEmpty()
        } catch (_: Exception) {
            ""
        }.lowercase()
        return isSupportedExternalAudioMime(mimeType)
    }

    private fun isDsd(uri: Uri, fileName: String?): Boolean {
        val mimeType = try {
            getApplication<Application>().contentResolver.getType(uri).orEmpty()
        } catch (_: Exception) {
            ""
        }.lowercase()
        if ("dsf" in mimeType || "dff" in mimeType || "dsd" in mimeType) return true

        return sequenceOf(fileName, uri.lastPathSegment, uri.path)
            .filterNotNull()
            .any { value ->
                val extension = value.substringBefore('?')
                    .substringAfterLast('.', "")
                    .lowercase()
                extension == "dsf" || extension == "dff"
            }
    }

    private fun TrackItem.toNowPlaying(): NowPlaying {
        val customTitle = directoryUri?.let { uri ->
            _albumCustomizations.value[localAlbumCustomizationKey(uri)]?.title
        }
        return NowPlaying(
            title = title,
            subtitle = "$artist · ${customTitle ?: album}",
            isRadio = false,
            artworkUri = artworkUri,
        )
    }

    private fun CueTrack.toNowPlaying(album: CueAlbum): NowPlaying {
        val customTitle = _albumCustomizations.value[cueAlbumCustomizationKey(album.id)]?.title
        return NowPlaying(
            title = title,
            subtitle = "$performer · ${customTitle ?: album.title}",
            isRadio = false,
            artworkUri = album.coverUri,
        )
    }

    private fun RadioStation.toNowPlaying() = NowPlaying(
        title = name,
        subtitle = "网络电台",
        isRadio = true,
    )

    private data class PlaylistPlaybackItem(
        val key: String,
        val mediaItem: MediaItem,
        val nowPlaying: NowPlaying,
        val sourceIndex: Int,
        val cueAlbumId: String? = null,
        val cueTrackIndex: Int? = null,
    )

    private data class ImportResult(
        val tracks: List<TrackItem>,
        val rejectedDsd: Boolean,
        val rejectedCue: Boolean,
        val rejectedUnsupported: Boolean,
    )

    private enum class Source {
        NONE,
        LOCAL,
        RADIO,
        CUE,
        PLAYLIST,
    }

    companion object {
        const val MODE_REPEAT_ALL = 0
        const val MODE_REPEAT_ONE = 1
        const val MODE_SHUFFLE = 2
        const val MODE_REPEAT_OFF = 3
        private const val PROGRESS_INTERVAL_MS = 500L
        private const val PLAYBACK_CHECKPOINT_INTERVAL_MS = 5_000L
        private const val KEY_TRANSCRIPTION_ENABLED = "enabled"
        private const val KEY_LAST_SOURCE = "source"
        private const val KEY_LAST_URI = "uri"
        private const val KEY_LAST_PLAYABLE_ID = "playable_id"
        private const val KEY_LAST_POSITION = "position"
        private const val KEY_LAST_CUE_ALBUM_ID = "cue_album_id"
        private const val KEY_LAST_CUE_INDEX = "cue_index"
        private const val KEY_LAST_RADIO_ID = "radio_id"
        private const val KEY_LAST_RADIO_NAME = "radio_name"
        private const val KEY_LAST_RADIO_URL = "radio_url"
        private const val KEY_LAST_RADIO_FROM_SEARCH = "radio_from_search"
        private const val KEY_DIRECTORY_ALBUM_MIGRATION = "directory_album_tags_v5"
        private const val MAX_LYRICS_BYTES = 512 * 1024
        private const val DSD_MESSAGE = "已跳过 DSF/DFF 文件：原生版 DSD 解码尚未接入"
        private val supportedAudioExtensions = setOf(
            "mp3", "wav", "wave", "ogg", "oga", "m4a", "aac", "flac",
            "opus", "webm", "3gp", "amr", "mka", "ape",
        )
    }
}
