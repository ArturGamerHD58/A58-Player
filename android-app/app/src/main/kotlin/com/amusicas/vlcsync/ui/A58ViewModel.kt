package com.amusicas.vlcsync.ui

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.amusicas.vlcsync.LanNode
import com.amusicas.vlcsync.Prefs
import com.amusicas.vlcsync.SyncForegroundService
import com.amusicas.vlcsync.VlcBridge
import com.amusicas.vlcsync.data.FolderSyncState
import com.amusicas.vlcsync.data.SyncDirection
import com.amusicas.vlcsync.data.db.PlaylistEntity
import com.amusicas.vlcsync.data.db.PlaylistTrackEntity
import com.amusicas.vlcsync.data.db.TrackEntity
import com.amusicas.vlcsync.data.db.TrackGenreEntity
import com.amusicas.vlcsync.player.OutputTarget
import com.amusicas.vlcsync.player.UnifiedPlaybackState
import com.amusicas.vlcsync.player.VlcSwitchRuntime
import com.amusicas.vlcsync.ui.components.A58Tab
import com.amusicas.vlcsync.ui.components.SettingsUiState
import com.amusicas.vlcsync.ui.components.nextRepeatMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class A58ViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext

    init {
        VlcSwitchRuntime.init(appContext)
    }

    private val trackDao = VlcSwitchRuntime.database.trackDao()
    private val playlistDao = VlcSwitchRuntime.database.playlistDao()
    private val router = VlcSwitchRuntime.router

    // Navigation & shell UI state
    private val _selectedTab = MutableStateFlow(A58Tab.HOME)
    val selectedTab: StateFlow<A58Tab> = _selectedTab.asStateFlow()

    private val _isRailOpen = MutableStateFlow(false)
    val isRailOpen: StateFlow<Boolean> = _isRailOpen.asStateFlow()

    private val _isNowPlayingOpen = MutableStateFlow(false)
    val isNowPlayingOpen: StateFlow<Boolean> = _isNowPlayingOpen.asStateFlow()

    private val _isSettingsOpen = MutableStateFlow(false)
    val isSettingsOpen: StateFlow<Boolean> = _isSettingsOpen.asStateFlow()

    // Library flows
    val allTracks: StateFlow<List<TrackEntity>> = trackDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val mostPlayedTracks: StateFlow<List<TrackEntity>> = trackDao.observeMostPlayed(20)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allGenres: StateFlow<List<String>> = trackDao.observeAllGenres()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recentPlaylists: StateFlow<List<PlaylistEntity>> = playlistDao.observeRecent(6)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allPlaylists: StateFlow<List<PlaylistEntity>> = playlistDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // Selected genre & tracks for HomeScreen "Por Gênero"
    private val _selectedGenre = MutableStateFlow<String?>(null)
    val selectedGenre: StateFlow<String?> = _selectedGenre.asStateFlow()

    private val _genreTracks = MutableStateFlow<List<TrackEntity>>(emptyList())
    val genreTracks: StateFlow<List<TrackEntity>> = _genreTracks.asStateFlow()

    // Recommendations (pluggable for future AI)
    private val _recommendedTracks = MutableStateFlow<List<TrackEntity>>(emptyList())
    val recommendedTracks: StateFlow<List<TrackEntity>> = _recommendedTracks.asStateFlow()

    // Search
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    // Selected playlist detail
    private val _selectedPlaylist = MutableStateFlow<PlaylistEntity?>(null)
    val selectedPlaylist: StateFlow<PlaylistEntity?> = _selectedPlaylist.asStateFlow()

    private val _selectedPlaylistTracks = MutableStateFlow<List<TrackEntity>>(emptyList())
    val selectedPlaylistTracks: StateFlow<List<TrackEntity>> = _selectedPlaylistTracks.asStateFlow()

    // Modals: genre tag editor & add-to-playlist
    private val _editingTagsTrack = MutableStateFlow<TrackEntity?>(null)
    val editingTagsTrack: StateFlow<TrackEntity?> = _editingTagsTrack.asStateFlow()

    private val _editingTrackTags = MutableStateFlow<List<String>>(emptyList())
    val editingTrackTags: StateFlow<List<String>> = _editingTrackTags.asStateFlow()

    private val _currentTrackTags = MutableStateFlow<List<String>>(emptyList())
    val currentTrackTags: StateFlow<List<String>> = _currentTrackTags.asStateFlow()

    private val _addingToPlaylistTrack = MutableStateFlow<TrackEntity?>(null)
    val addingToPlaylistTrack: StateFlow<TrackEntity?> = _addingToPlaylistTrack.asStateFlow()

    // Playback state
    val outputTarget: StateFlow<OutputTarget> = router.outputTarget
    val pcState: StateFlow<UnifiedPlaybackState> = router.pcState

    val activePlaybackState: StateFlow<UnifiedPlaybackState> = router.outputTarget
        .flatMapLatest { target ->
            if (target == OutputTarget.PC) router.pcState else router.localState
        }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            UnifiedPlaybackState(outputTarget = OutputTarget.PHONE)
        )

    private val _isSwitchingOutput = MutableStateFlow(false)
    val isSwitchingOutput: StateFlow<Boolean> = _isSwitchingOutput.asStateFlow()

    // Remote PC library
    private val _pcLibrary = MutableStateFlow<List<TrackEntity>>(emptyList())
    val pcLibrary: StateFlow<List<TrackEntity>> = _pcLibrary.asStateFlow()

    private val _isPcLibraryLoading = MutableStateFlow(false)
    val isPcLibraryLoading: StateFlow<Boolean> = _isPcLibraryLoading.asStateFlow()

    private val _pcLibraryError = MutableStateFlow<String?>(null)
    val pcLibraryError: StateFlow<String?> = _pcLibraryError.asStateFlow()

    // Library scanner
    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _scanStatusMessage = MutableStateFlow<String?>(null)
    val scanStatusMessage: StateFlow<String?> = _scanStatusMessage.asStateFlow()

    // Settings & Network status
    private val _settingsState = MutableStateFlow(readSettingsSnapshot())
    val settingsState: StateFlow<SettingsUiState> = _settingsState.asStateFlow()

    private val _discoveredPcName = MutableStateFlow(Prefs.getDiscoveredPcName(appContext))
    val discoveredPcName: StateFlow<String> = _discoveredPcName.asStateFlow()

    init {
        // Keep a default genre selected when genres arrive
        viewModelScope.launch {
            allGenres.collect { genres ->
                val cur = _selectedGenre.value
                if (genres.isNotEmpty() && (cur == null || cur !in genres)) {
                    selectGenre(genres.first())
                } else if (genres.isEmpty()) {
                    _selectedGenre.value = null
                    _genreTracks.value = emptyList()
                }
            }
        }

        // Refresh tags for currently playing track whenever track changes
        viewModelScope.launch {
            activePlaybackState.collect { st ->
                val rel = st.currentTrack?.relPath
                if (rel.isNullOrBlank()) {
                    _currentTrackTags.value = emptyList()
                } else {
                    _currentTrackTags.value = trackDao.getGenresForTrack(rel)
                }
            }
        }

        // Refresh recommendations whenever library count changes
        viewModelScope.launch {
            allTracks.collect { tracks ->
                if (tracks.isNotEmpty()) {
                    refreshRecommendations()
                }
            }
        }

        // Periodic PC polling when PC tab or PC output is active
        viewModelScope.launch {
            combine(_selectedTab, router.outputTarget) { tab, target ->
                tab == A58Tab.PC || target == OutputTarget.PC
            }.distinctUntilChanged().collectLatest { shouldPoll ->
                if (shouldPoll) {
                    while (true) {
                        router.refreshPcState()
                        _discoveredPcName.value = Prefs.getDiscoveredPcName(appContext)
                        delay(2_500L)
                    }
                }
            }
        }

        // Initial background refresh & scan if DB is empty
        viewModelScope.launch {
            router.refreshPcState()
            if (trackDao.getAll().isEmpty()) {
                scanLibrary()
            } else {
                refreshRecommendations()
            }
        }
    }

    // Folder sync via USB / Wi-Fi
    val folderSyncState: StateFlow<FolderSyncState> = VlcSwitchRuntime.folderSync.state

    // Navigation & shell controls
    fun selectTab(tab: A58Tab) {
        _selectedTab.value = tab
        if (tab == A58Tab.PC) {
            refreshPcState()
            checkUsbSyncStatus()
        }
    }

    fun checkUsbSyncStatus() {
        VlcSwitchRuntime.folderSync.checkUsbStatusAsync()
    }

    fun startFolderSync(direction: SyncDirection, usbOnly: Boolean) {
        VlcSwitchRuntime.folderSync.startSync(direction, usbOnly)
    }

    fun cancelFolderSync() {
        VlcSwitchRuntime.folderSync.cancel()
    }

    fun openRail() {
        _isRailOpen.value = true
    }

    fun closeRail() {
        _isRailOpen.value = false
    }

    fun openNowPlaying() {
        _isNowPlayingOpen.value = true
    }

    fun closeNowPlaying() {
        _isNowPlayingOpen.value = false
    }

    fun openSettings() {
        refreshSettingsSnapshot()
        _isRailOpen.value = false
        _isSettingsOpen.value = true
    }

    fun closeSettings() {
        _isSettingsOpen.value = false
    }

    fun setSearchQuery(q: String) {
        _searchQuery.value = q
    }

    // Golden Rule: ALL playback routes through PlaybackRouter.playTracks(...)
    fun playTracks(tracks: List<TrackEntity>, startIndex: Int = 0) {
        if (tracks.isEmpty()) return
        router.playTracks(tracks, startIndex)
    }

    fun playGenre(genre: String) {
        viewModelScope.launch {
            val list = trackDao.getTracksByGenre(genre)
            if (list.isNotEmpty()) {
                router.playTracks(list, 0)
            } else {
                LanNode.showToast(appContext, "Nenhuma música com a tag \"$genre\"")
            }
        }
    }

    fun playPlaylist(playlist: PlaylistEntity, startIndex: Int = 0) {
        viewModelScope.launch {
            val tracks = playlistDao.getTracksForPlaylist(playlist.id)
            if (tracks.isEmpty()) {
                LanNode.showToast(appContext, "Playlist \"${playlist.name}\" está vazia")
                return@launch
            }
            playlistDao.markPlayed(playlist.id)
            router.playTracks(tracks, startIndex)
        }
    }

    // Playback transport controls
    fun togglePlayPause() = router.togglePlayPause()
    fun next() = router.next()
    fun prev() = router.prev()
    fun seekTo(positionMs: Long) = router.seekTo(positionMs)
    fun jumpToQueueIndex(index: Int) = router.jumpToQueueIndex(index)

    fun toggleShuffle() {
        router.setShuffle(!activePlaybackState.value.shuffle)
    }

    fun cycleRepeatMode() {
        router.setRepeatMode(nextRepeatMode(activePlaybackState.value.repeatMode))
    }

    fun setPcVolume(percent: Int) = router.setPcVolume(percent)

    fun jumpPcQueueIndex(index: Int) {
        if (router.outputTarget.value == OutputTarget.PC) {
            router.jumpToQueueIndex(index)
        } else {
            viewModelScope.launch {
                val switched = router.switchOutput(OutputTarget.PC)
                if (switched) {
                    router.jumpToQueueIndex(index)
                } else {
                    LanNode.showToast(appContext, "Não foi possível controlar o PC")
                }
            }
        }
    }

    fun switchOutput(target: OutputTarget) {
        if (_isSwitchingOutput.value) return
        viewModelScope.launch {
            _isSwitchingOutput.value = true
            try {
                val ok = router.switchOutput(target)
                if (!ok) {
                    val msg = if (target == OutputTarget.PC) {
                        "Não foi possível conectar ao PC no Wi-Fi"
                    } else {
                        "Nada tocando no PC ou arquivos não encontrados na pasta local"
                    }
                    LanNode.showToast(appContext, msg)
                }
            } finally {
                _isSwitchingOutput.value = false
            }
        }
    }

    fun pullFromPc() {
        LanNode.pullFromPcAsync(appContext) {
            refreshPcState()
        }
    }

    fun pushToPc() {
        LanNode.pushToPcAsync(appContext) {
            refreshPcState()
        }
    }

    fun refreshPcState() {
        viewModelScope.launch {
            router.refreshPcState()
            _discoveredPcName.value = Prefs.getDiscoveredPcName(appContext)
            refreshSettingsSnapshot()
        }
    }

    fun discoverPc() {
        LanNode.triggerDiscoveryAsync(appContext)
        viewModelScope.launch {
            delay(500L)
            router.refreshPcState()
            _discoveredPcName.value = Prefs.getDiscoveredPcName(appContext)
            refreshSettingsSnapshot()
        }
    }

    fun loadPcLibrary() {
        if (_isPcLibraryLoading.value) return
        viewModelScope.launch {
            _isPcLibraryLoading.value = true
            _pcLibraryError.value = null
            val result = router.fetchPcLibrary()
            result.onSuccess { items ->
                _pcLibrary.value = items
            }.onFailure { err ->
                _pcLibraryError.value = err.message ?: "Erro ao carregar biblioteca do PC"
            }
            _isPcLibraryLoading.value = false
        }
    }

    // Genres & Tags
    fun selectGenre(genre: String) {
        _selectedGenre.value = genre
        viewModelScope.launch {
            _genreTracks.value = trackDao.getTracksByGenre(genre)
        }
    }

    fun openGenreEditor(track: TrackEntity) {
        _editingTagsTrack.value = track
        viewModelScope.launch {
            _editingTrackTags.value = trackDao.getGenresForTrack(track.relPath)
        }
    }

    fun closeGenreEditor() {
        _editingTagsTrack.value = null
        _editingTrackTags.value = emptyList()
    }

    fun addGenreTag(track: TrackEntity, rawTag: String) {
        val tag = rawTag.trim()
        if (tag.isEmpty()) return
        viewModelScope.launch {
            trackDao.addGenreTag(TrackGenreEntity(track.relPath, tag))
            _editingTrackTags.value = trackDao.getGenresForTrack(track.relPath)
            if (activePlaybackState.value.currentTrack?.relPath == track.relPath) {
                _currentTrackTags.value = _editingTrackTags.value
            }
            _selectedGenre.value?.let { sel ->
                _genreTracks.value = trackDao.getTracksByGenre(sel)
            }
            refreshRecommendations()
        }
    }

    fun removeGenreTag(track: TrackEntity, tag: String) {
        viewModelScope.launch {
            trackDao.removeGenreTag(track.relPath, tag)
            _editingTrackTags.value = trackDao.getGenresForTrack(track.relPath)
            if (activePlaybackState.value.currentTrack?.relPath == track.relPath) {
                _currentTrackTags.value = _editingTrackTags.value
            }
            _selectedGenre.value?.let { sel ->
                _genreTracks.value = trackDao.getTracksByGenre(sel)
            }
            refreshRecommendations()
        }
    }

    // Playlists CRUD
    fun selectPlaylist(playlist: PlaylistEntity?) {
        _selectedPlaylist.value = playlist
        if (playlist == null) {
            _selectedPlaylistTracks.value = emptyList()
            return
        }
        viewModelScope.launch {
            _selectedPlaylistTracks.value = playlistDao.getTracksForPlaylist(playlist.id)
        }
    }

    fun createPlaylist(name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            playlistDao.create(PlaylistEntity(name = clean))
            LanNode.showToast(appContext, "Playlist \"$clean\" criada")
        }
    }

    fun renamePlaylist(id: Long, newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            playlistDao.rename(id, clean)
            _selectedPlaylist.value?.let { cur ->
                if (cur.id == id) _selectedPlaylist.value = cur.copy(name = clean)
            }
        }
    }

    fun deletePlaylist(id: Long) {
        viewModelScope.launch {
            playlistDao.delete(id)
            if (_selectedPlaylist.value?.id == id) {
                _selectedPlaylist.value = null
                _selectedPlaylistTracks.value = emptyList()
            }
        }
    }

    fun toggleTrackInPlaylist(playlistId: Long, track: TrackEntity, include: Boolean) {
        viewModelScope.launch {
            if (include) {
                val currentCount = playlistDao.getTracksForPlaylist(playlistId).size
                playlistDao.putTrack(
                    PlaylistTrackEntity(
                        playlistId = playlistId,
                        trackRelPath = track.relPath,
                        orderIndex = currentCount
                    )
                )
            } else {
                playlistDao.removeTrack(playlistId, track.relPath)
            }
            if (_selectedPlaylist.value?.id == playlistId) {
                _selectedPlaylistTracks.value = playlistDao.getTracksForPlaylist(playlistId)
            }
        }
    }

    fun openAddToPlaylist(track: TrackEntity) {
        _addingToPlaylistTrack.value = track
    }

    fun closeAddToPlaylist() {
        _addingToPlaylistTrack.value = null
    }

    fun addTrackToPlaylist(playlistId: Long, track: TrackEntity) {
        viewModelScope.launch {
            val currentCount = playlistDao.getTracksForPlaylist(playlistId).size
            playlistDao.putTrack(
                PlaylistTrackEntity(
                    playlistId = playlistId,
                    trackRelPath = track.relPath,
                    orderIndex = currentCount
                )
            )
            if (_selectedPlaylist.value?.id == playlistId) {
                _selectedPlaylistTracks.value = playlistDao.getTracksForPlaylist(playlistId)
            }
            _addingToPlaylistTrack.value = null
            LanNode.showToast(appContext, "Adicionada à playlist")
        }
    }

    fun createPlaylistAndAddTrack(name: String, track: TrackEntity) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val id = playlistDao.create(PlaylistEntity(name = clean))
            playlistDao.putTrack(
                PlaylistTrackEntity(
                    playlistId = id,
                    trackRelPath = track.relPath,
                    orderIndex = 0
                )
            )
            _addingToPlaylistTrack.value = null
            LanNode.showToast(appContext, "Criada \"$clean\" com ${track.title}")
        }
    }

    // Recommendations & Library Scanner
    fun refreshRecommendations() {
        viewModelScope.launch(Dispatchers.IO) {
            _recommendedTracks.value = VlcSwitchRuntime.recommendations.getRecommendations(12)
        }
    }

    fun scanLibrary() {
        if (_isScanning.value) return
        viewModelScope.launch {
            _isScanning.value = true
            _scanStatusMessage.value = "Escaneando pasta de músicas..."
            val root = Prefs.getMusicRoot(appContext)
            val count = VlcSwitchRuntime.libraryScanner.scan(root)
            _scanStatusMessage.value = if (count > 0) {
                "$count faixa(s) indexadas em $root"
            } else {
                "Nenhuma música encontrada em $root"
            }
            refreshRecommendations()
            _isScanning.value = false
            delay(4_000L)
            if (count > 0) {
                _scanStatusMessage.value = null
            }
        }
    }

    // Settings
    fun onMusicRootPicked(path: String) {
        Prefs.setMusicRoot(appContext, path)
        refreshSettingsSnapshot()
        LanNode.showToast(appContext, "Pasta selecionada: $path")
        scanLibrary()
    }

    fun saveSettings(
        musicRoot: String,
        manualPcIp: String,
        syncToken: String,
        stopMode: String,
        keepService: Boolean
    ) {
        val previousRoot = Prefs.getMusicRoot(appContext)
        Prefs.setMusicRoot(appContext, musicRoot)
        Prefs.setManualPcIp(appContext, manualPcIp)
        Prefs.setSyncToken(appContext, syncToken)
        Prefs.setStopMode(appContext, stopMode)
        Prefs.setKeepService(appContext, keepService)
        if (keepService) {
            SyncForegroundService.start(appContext)
        } else {
            appContext.stopService(Intent(appContext, SyncForegroundService::class.java))
        }
        refreshSettingsSnapshot()
        LanNode.showToast(appContext, "Configurações salvas!")
        refreshPcState()
        if (previousRoot != Prefs.getMusicRoot(appContext)) {
            scanLibrary()
        }
    }

    fun refreshSettingsSnapshot() {
        _settingsState.value = readSettingsSnapshot()
    }

    private fun readSettingsSnapshot(): SettingsUiState {
        val hasMedia = if (Build.VERSION.SDK_INT >= 33) {
            appContext.checkSelfPermission(Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED &&
                appContext.checkSelfPermission(Manifest.permission.READ_MEDIA_AUDIO) == PackageManager.PERMISSION_GRANTED
        } else {
            appContext.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }
        val hasAllFiles = if (Build.VERSION.SDK_INT >= 30) {
            Environment.isExternalStorageManager()
        } else {
            true
        }
        return SettingsUiState(
            musicRoot = Prefs.getMusicRoot(appContext),
            manualPcIp = Prefs.getManualPcIp(appContext),
            discoveredPcIp = Prefs.getDiscoveredPcIp(appContext),
            syncToken = Prefs.getSyncToken(appContext),
            stopMode = Prefs.getStopMode(appContext),
            keepService = Prefs.getKeepService(appContext),
            phoneIp = LanNode.getLocalIpAddress(),
            hasNotifAccess = VlcBridge.isNotificationAccessEnabled(appContext),
            hasMediaAccess = hasMedia,
            hasAllFilesAccess = hasAllFiles,
            showAllFilesOption = Build.VERSION.SDK_INT >= 30
        )
    }
}
