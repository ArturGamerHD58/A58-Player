package com.amusicas.vlcsync.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.amusicas.vlcsync.player.OutputTarget
import com.amusicas.vlcsync.ui.components.A58BottomNavBar
import com.amusicas.vlcsync.ui.components.A58Tab
import com.amusicas.vlcsync.ui.components.A58TopBar
import com.amusicas.vlcsync.ui.components.AddToPlaylistDialog
import com.amusicas.vlcsync.ui.components.GenreTagEditorDialog
import com.amusicas.vlcsync.ui.components.MiniPlayerBar
import com.amusicas.vlcsync.ui.components.NowPlayingSheet
import com.amusicas.vlcsync.ui.components.PreviewSamples
import com.amusicas.vlcsync.ui.components.SettingsSheet
import com.amusicas.vlcsync.ui.components.SideRailContentHost
import com.amusicas.vlcsync.ui.screens.HomeScreen
import com.amusicas.vlcsync.ui.screens.PcControlScreen
import com.amusicas.vlcsync.ui.screens.PlaylistNameDialog
import com.amusicas.vlcsync.ui.screens.PlaylistsScreen
import com.amusicas.vlcsync.ui.screens.SearchScreen
import com.amusicas.vlcsync.ui.theme.A58Background
import com.amusicas.vlcsync.ui.theme.A58PlayerTheme

@Composable
fun A58App(
    viewModel: A58ViewModel,
    onPickFolder: () -> Unit,
    onRequestNotifAccess: () -> Unit,
    onRequestMediaAccess: () -> Unit,
    onRequestAllFilesAccess: () -> Unit,
    onShutdownNetwork: () -> Unit
) {
    val selectedTab by viewModel.selectedTab.collectAsState()
    val isRailOpen by viewModel.isRailOpen.collectAsState()
    val isNowPlayingOpen by viewModel.isNowPlayingOpen.collectAsState()
    val isSettingsOpen by viewModel.isSettingsOpen.collectAsState()

    val allTracks by viewModel.allTracks.collectAsState()
    val mostPlayedTracks by viewModel.mostPlayedTracks.collectAsState()
    val allGenres by viewModel.allGenres.collectAsState()
    val selectedGenre by viewModel.selectedGenre.collectAsState()
    val genreTracks by viewModel.genreTracks.collectAsState()
    val recommendedTracks by viewModel.recommendedTracks.collectAsState()
    val recentPlaylists by viewModel.recentPlaylists.collectAsState()
    val allPlaylists by viewModel.allPlaylists.collectAsState()
    val selectedPlaylist by viewModel.selectedPlaylist.collectAsState()
    val selectedPlaylistTracks by viewModel.selectedPlaylistTracks.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()

    val outputTarget by viewModel.outputTarget.collectAsState()
    val activeState by viewModel.activePlaybackState.collectAsState()
    val pcState by viewModel.pcState.collectAsState()
    val isSwitchingOutput by viewModel.isSwitchingOutput.collectAsState()
    val folderSyncState by viewModel.folderSyncState.collectAsState()

    val isScanning by viewModel.isScanning.collectAsState()
    val scanStatusMessage by viewModel.scanStatusMessage.collectAsState()
    val settingsState by viewModel.settingsState.collectAsState()
    val discoveredPcName by viewModel.discoveredPcName.collectAsState()

    val editingTagsTrack by viewModel.editingTagsTrack.collectAsState()
    val editingTrackTags by viewModel.editingTrackTags.collectAsState()
    val currentTrackTags by viewModel.currentTrackTags.collectAsState()
    val addingToPlaylistTrack by viewModel.addingToPlaylistTrack.collectAsState()

    var showQuickCreatePlaylist by remember { mutableStateOf(false) }

    BackHandler(enabled = isSettingsOpen || isNowPlayingOpen || isRailOpen) {
        when {
            isSettingsOpen -> viewModel.closeSettings()
            isNowPlayingOpen -> viewModel.closeNowPlaying()
            isRailOpen -> viewModel.closeRail()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(A58Background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            A58TopBar(
                outputTarget = outputTarget,
                isScanning = isScanning,
                onLogoClick = {
                    if (isRailOpen) viewModel.closeRail() else viewModel.openRail()
                },
                onOutputBadgeClick = { viewModel.selectTab(A58Tab.PC) },
                onRescanClick = { viewModel.scanLibrary() }
            )

            SideRailContentHost(
                isRailOpen = isRailOpen,
                recentPlaylists = recentPlaylists,
                onOpenRail = { viewModel.openRail() },
                onCloseRail = { viewModel.closeRail() },
                onSettingsClick = { viewModel.openSettings() },
                onPlaylistClick = { playlist -> viewModel.playPlaylist(playlist, 0) },
                onCreatePlaylistClick = { showQuickCreatePlaylist = true },
                modifier = Modifier.weight(1f)
            ) {
                when (selectedTab) {
                    A58Tab.PLAYLISTS -> PlaylistsScreen(
                        playlists = allPlaylists,
                        selectedPlaylist = selectedPlaylist,
                        selectedPlaylistTracks = selectedPlaylistTracks,
                        allTracks = allTracks,
                        currentTrackRelPath = activeState.currentTrack?.relPath,
                        onSelectPlaylist = viewModel::selectPlaylist,
                        onCreatePlaylist = viewModel::createPlaylist,
                        onRenamePlaylist = viewModel::renamePlaylist,
                        onDeletePlaylist = viewModel::deletePlaylist,
                        onToggleTrackInPlaylist = viewModel::toggleTrackInPlaylist,
                        onPlayPlaylist = viewModel::playPlaylist,
                        onPlayTracks = viewModel::playTracks,
                        onEditTags = viewModel::openGenreEditor,
                        onAddToPlaylist = viewModel::openAddToPlaylist
                    )

                    A58Tab.HOME -> HomeScreen(
                        mostPlayedTracks = mostPlayedTracks,
                        allTracksCount = allTracks.size,
                        genres = allGenres,
                        selectedGenre = selectedGenre,
                        genreTracks = genreTracks,
                        recommendedTracks = recommendedTracks,
                        currentTrackRelPath = activeState.currentTrack?.relPath,
                        scanStatusMessage = scanStatusMessage,
                        onSelectGenre = viewModel::selectGenre,
                        onPlayTracks = viewModel::playTracks,
                        onPlaySingleTrack = viewModel::playOrAppendTrack,
                        onEditTags = viewModel::openGenreEditor,
                        onAddToPlaylist = viewModel::openAddToPlaylist,
                        onRefreshRecommendations = viewModel::refreshRecommendations,
                        onScanLibrary = viewModel::scanLibrary
                    )

                    A58Tab.SEARCH -> SearchScreen(
                        query = searchQuery,
                        onQueryChange = viewModel::setSearchQuery,
                        allTracks = allTracks,
                        allGenres = allGenres,
                        allPlaylists = allPlaylists,
                        currentTrackRelPath = activeState.currentTrack?.relPath,
                        outputTarget = outputTarget,
                        onPlayTracks = viewModel::playTracks,
                        onPlaySingleTrack = viewModel::playOrAppendTrack,
                        onPlayGenre = viewModel::playGenre,
                        onPlayPlaylist = { pl -> viewModel.playPlaylist(pl, 0) },
                        onEditTags = viewModel::openGenreEditor,
                        onAddToPlaylist = viewModel::openAddToPlaylist
                    )

                    A58Tab.PC -> PcControlScreen(
                        outputTarget = outputTarget,
                        pcState = pcState,
                        phoneIp = settingsState.phoneIp,
                        discoveredPcName = discoveredPcName,
                        isSwitchingOutput = isSwitchingOutput,
                        syncState = folderSyncState,
                        onSwitchOutput = viewModel::switchOutput,
                        onSetPcVolume = viewModel::setPcVolume,
                        onJumpPcQueueIndex = viewModel::jumpPcQueueIndex,
                        onPullFromPc = viewModel::pullFromPc,
                        onPushToPc = viewModel::pushToPc,
                        onRefreshPc = viewModel::refreshPcState,
                        onDiscoverPc = viewModel::discoverPc,
                        onCheckUsbStatus = viewModel::checkUsbSyncStatus,
                        onStartSync = viewModel::startFolderSync,
                        onCancelSync = viewModel::cancelFolderSync,
                        onShutdownNetwork = onShutdownNetwork
                    )
                }
            }

            // Mini-player only appears when a track is loaded/playing
            AnimatedVisibility(
                visible = activeState.currentTrack != null,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
            ) {
                MiniPlayerBar(
                    state = activeState,
                    onExpand = { viewModel.openNowPlaying() },
                    onTogglePlayPause = viewModel::togglePlayPause,
                    onNext = viewModel::next,
                    onPrev = viewModel::prev,
                    onSeekTo = viewModel::seekTo,
                    onToggleShuffle = viewModel::toggleShuffle,
                    onCycleRepeat = viewModel::cycleRepeatMode
                )
            }

            A58BottomNavBar(
                selectedTab = selectedTab,
                onSelectTab = viewModel::selectTab,
                outputTarget = outputTarget,
                pcConnected = pcState.pcConnected
            )
        }

        // Expanded Now Playing full-screen sheet
        AnimatedVisibility(
            visible = isNowPlayingOpen,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
        ) {
            NowPlayingSheet(
                state = activeState,
                currentTrackTags = currentTrackTags,
                onCollapse = { viewModel.closeNowPlaying() },
                onSwitchOutput = viewModel::switchOutput,
                onTogglePlayPause = viewModel::togglePlayPause,
                onNext = viewModel::next,
                onPrev = viewModel::prev,
                onSeekTo = viewModel::seekTo,
                onToggleShuffle = viewModel::toggleShuffle,
                onCycleRepeat = viewModel::cycleRepeatMode,
                onSetPcVolume = viewModel::setPcVolume,
                onJumpToQueueIndex = viewModel::jumpToQueueIndex,
                onRemoveFromQueue = viewModel::removeFromQueue,
                onClearQueue = viewModel::clearQueue,
                onAddToPlaylist = viewModel::openAddToPlaylist,
                onEditCurrentTrackTags = viewModel::openGenreEditor
            )
        }

        // Secondary Settings Sheet (opened from gear button in expanded side rail)
        AnimatedVisibility(
            visible = isSettingsOpen,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
        ) {
            SettingsSheet(
                state = settingsState,
                onClose = { viewModel.closeSettings() },
                onPickFolder = onPickFolder,
                onScanLibrary = viewModel::scanLibrary,
                onSaveSettings = viewModel::saveSettings,
                onRequestNotifAccess = onRequestNotifAccess,
                onRequestMediaAccess = onRequestMediaAccess,
                onRequestAllFilesAccess = onRequestAllFilesAccess,
                onShutdownNetwork = onShutdownNetwork
            )
        }
    }

    // Genre tag editor modal
    editingTagsTrack?.let { track ->
        GenreTagEditorDialog(
            track = track,
            currentTags = editingTrackTags,
            allKnownGenres = allGenres,
            onAddTag = { tag -> viewModel.addGenreTag(track, tag) },
            onRemoveTag = { tag -> viewModel.removeGenreTag(track, tag) },
            onDismiss = { viewModel.closeGenreEditor() }
        )
    }

    // Add to playlist modal
    addingToPlaylistTrack?.let { track ->
        AddToPlaylistDialog(
            track = track,
            playlists = allPlaylists,
            onSelectPlaylist = { plId -> viewModel.addTrackToPlaylist(plId, track) },
            onCreateAndAdd = { name -> viewModel.createPlaylistAndAddTrack(name, track) },
            onDismiss = { viewModel.closeAddToPlaylist() }
        )
    }

    // Quick create playlist from Side Rail "+" button
    if (showQuickCreatePlaylist) {
        PlaylistNameDialog(
            title = "Nova Playlist",
            initialValue = "",
            confirmLabel = "Criar",
            onConfirm = { name ->
                viewModel.createPlaylist(name)
                showQuickCreatePlaylist = false
            },
            onDismiss = { showQuickCreatePlaylist = false }
        )
    }
}

@Preview(name = "Full App Shell (Home)", showBackground = true, backgroundColor = 0xFF0F1117, widthDp = 390, heightDp = 844)
@Composable
private fun A58AppShellPreview() {
    A58PlayerTheme {
        Column(modifier = Modifier.fillMaxSize().background(A58Background)) {
            A58TopBar(
                outputTarget = OutputTarget.PHONE,
                isScanning = false,
                onLogoClick = {},
                onOutputBadgeClick = {},
                onRescanClick = {}
            )
            SideRailContentHost(
                isRailOpen = false,
                recentPlaylists = PreviewSamples.playlists,
                onOpenRail = {},
                onCloseRail = {},
                onSettingsClick = {},
                onPlaylistClick = {},
                onCreatePlaylistClick = {},
                modifier = Modifier.weight(1f)
            ) {
                HomeScreen(
                    mostPlayedTracks = PreviewSamples.tracks,
                    allTracksCount = PreviewSamples.tracks.size,
                    genres = PreviewSamples.genres,
                    selectedGenre = "Synthwave",
                    genreTracks = PreviewSamples.tracks.take(2),
                    recommendedTracks = PreviewSamples.tracks.reversed(),
                    currentTrackRelPath = PreviewSamples.tracks[0].relPath,
                    scanStatusMessage = null,
                    onSelectGenre = {},
                    onPlayTracks = { _, _ -> },
                    onPlaySingleTrack = {},
                    onEditTags = {},
                    onAddToPlaylist = {},
                    onRefreshRecommendations = {},
                    onScanLibrary = {}
                )
            }
            MiniPlayerBar(
                state = PreviewSamples.playingPhoneState,
                onExpand = {},
                onTogglePlayPause = {},
                onNext = {},
                onPrev = {},
                onSeekTo = {},
                onToggleShuffle = {},
                onCycleRepeat = {}
            )
            A58BottomNavBar(
                selectedTab = A58Tab.HOME,
                onSelectTab = {},
                outputTarget = OutputTarget.PHONE,
                pcConnected = true
            )
        }
    }
}
