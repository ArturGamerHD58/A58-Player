package com.amusicas.vlcsync.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.amusicas.vlcsync.data.db.PlaylistEntity
import com.amusicas.vlcsync.data.db.TrackEntity
import com.amusicas.vlcsync.ui.components.PreviewSamples
import com.amusicas.vlcsync.ui.components.SectionHeader
import com.amusicas.vlcsync.ui.components.TrackArtworkTile
import com.amusicas.vlcsync.ui.components.TrackListItem
import com.amusicas.vlcsync.ui.theme.A58Background
import com.amusicas.vlcsync.ui.theme.A58Border
import com.amusicas.vlcsync.ui.theme.A58Danger
import com.amusicas.vlcsync.ui.theme.A58Orange
import com.amusicas.vlcsync.ui.theme.A58OrangeSoft
import com.amusicas.vlcsync.ui.theme.A58PlayerTheme
import com.amusicas.vlcsync.ui.theme.A58Surface
import com.amusicas.vlcsync.ui.theme.A58TextPrimary
import com.amusicas.vlcsync.ui.theme.A58TextSecondary
import com.amusicas.vlcsync.ui.theme.A58Tokens

enum class LibrarySubTab(val label: String) {
    PLAYLISTS("Playlists"),
    TRACKS("Músicas"),
    ARTISTS("Artistas"),
    ALBUMS("Álbuns")
}

@Composable
fun PlaylistsScreen(
    playlists: List<PlaylistEntity>,
    selectedPlaylist: PlaylistEntity?,
    selectedPlaylistTracks: List<TrackEntity>,
    allTracks: List<TrackEntity>,
    currentTrackRelPath: String?,
    onSelectPlaylist: (PlaylistEntity?) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onRenamePlaylist: (Long, String) -> Unit,
    onDeletePlaylist: (Long) -> Unit,
    onToggleTrackInPlaylist: (Long, TrackEntity, Boolean) -> Unit,
    onPlayPlaylist: (PlaylistEntity, Int) -> Unit,
    onPlayTracks: (List<TrackEntity>, Int) -> Unit,
    onEditTags: (TrackEntity) -> Unit,
    onAddToPlaylist: (TrackEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    var subTab by remember { mutableStateOf(LibrarySubTab.PLAYLISTS) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var renamingPlaylist by remember { mutableStateOf<PlaylistEntity?>(null) }
    var deletingPlaylist by remember { mutableStateOf<PlaylistEntity?>(null) }
    var editingTracksPlaylist by remember { mutableStateOf<PlaylistEntity?>(null) }
    var selectedGroupTitle by remember { mutableStateOf<String?>(null) }
    var selectedGroupTracks by remember { mutableStateOf<List<TrackEntity>>(emptyList()) }

    val artistsMap = remember(allTracks) {
        allTracks.groupBy { it.artist }.toSortedMap(String.CASE_INSENSITIVE_ORDER)
    }
    val albumsMap = remember(allTracks) {
        allTracks.groupBy { it.album }.toSortedMap(String.CASE_INSENSITIVE_ORDER)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(A58Background)
    ) {
        // Quick access strip: Playlists / Músicas / Artistas / Álbuns
        LazyRow(
            contentPadding = PaddingValues(
                horizontal = A58Tokens.ScreenHorizontalPadding,
                vertical = 10.dp
            ),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(LibrarySubTab.entries, key = { it.name }) { tab ->
                val selected = tab == subTab
                FilterChip(
                    selected = selected,
                    onClick = {
                        subTab = tab
                        selectedGroupTitle = null
                        if (tab != LibrarySubTab.PLAYLISTS) {
                            onSelectPlaylist(null)
                        }
                    },
                    label = { Text(tab.label, style = MaterialTheme.typography.labelLarge) },
                    shape = RoundedCornerShape(A58Tokens.ChipRadius),
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = A58Surface,
                        labelColor = A58TextSecondary,
                        selectedContainerColor = A58OrangeSoft,
                        selectedLabelColor = A58Orange
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = A58Border,
                        selectedBorderColor = A58Orange.copy(alpha = 0.6f)
                    )
                )
            }
        }

        when {
            // Playlist detail view
            subTab == LibrarySubTab.PLAYLISTS && selectedPlaylist != null -> {
                PlaylistDetailContent(
                    playlist = selectedPlaylist,
                    tracks = selectedPlaylistTracks,
                    currentTrackRelPath = currentTrackRelPath,
                    onBack = { onSelectPlaylist(null) },
                    onPlayAll = { onPlayPlaylist(selectedPlaylist, 0) },
                    onPlayTrackAt = { idx -> onPlayPlaylist(selectedPlaylist, idx) },
                    onEditTracks = { editingTracksPlaylist = selectedPlaylist },
                    onRename = { renamingPlaylist = selectedPlaylist },
                    onRemoveTrack = { track -> onToggleTrackInPlaylist(selectedPlaylist.id, track, false) },
                    onEditTags = onEditTags
                )
            }

            // Artist or Album detail view
            selectedGroupTitle != null -> {
                GroupTracksDetailContent(
                    title = selectedGroupTitle!!,
                    tracks = selectedGroupTracks,
                    currentTrackRelPath = currentTrackRelPath,
                    onBack = { selectedGroupTitle = null },
                    onPlayTracks = onPlayTracks,
                    onEditTags = onEditTags,
                    onAddToPlaylist = onAddToPlaylist
                )
            }

            // Playlists list
            subTab == LibrarySubTab.PLAYLISTS -> {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(
                        start = A58Tokens.ScreenHorizontalPadding,
                        end = A58Tokens.ScreenHorizontalPadding,
                        bottom = 24.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item(key = "pl_header") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Suas Playlists (${playlists.size})",
                                style = MaterialTheme.typography.titleLarge,
                                color = A58TextPrimary
                            )
                            Button(
                                onClick = { showCreateDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = A58Orange),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Nova", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }

                    if (playlists.isEmpty()) {
                        item(key = "pl_empty") {
                            Surface(
                                shape = RoundedCornerShape(A58Tokens.CardRadius),
                                color = A58Surface,
                                border = BorderStroke(1.dp, A58Border),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "Nenhuma playlist ainda",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = A58TextPrimary
                                    )
                                    Text(
                                        text = "Crie playlists para organizar suas faixas e vê-las também na aba lateral rápida.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = A58TextSecondary
                                    )
                                }
                            }
                        }
                    } else {
                        items(playlists, key = { it.id }) { playlist ->
                            PlaylistRowCard(
                                playlist = playlist,
                                onOpen = { onSelectPlaylist(playlist) },
                                onPlay = { onPlayPlaylist(playlist, 0) },
                                onRename = { renamingPlaylist = playlist },
                                onDelete = { deletingPlaylist = playlist }
                            )
                        }
                    }
                }
            }

            // All Tracks
            subTab == LibrarySubTab.TRACKS -> {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(
                        start = A58Tokens.ScreenHorizontalPadding,
                        end = A58Tokens.ScreenHorizontalPadding,
                        bottom = 24.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item(key = "all_tracks_header") {
                        SectionHeader(
                            title = "Todas as Músicas (${allTracks.size})",
                            actionLabel = if (allTracks.isNotEmpty()) "Tocar tudo" else null,
                            onActionClick = if (allTracks.isNotEmpty()) {
                                { onPlayTracks(allTracks, 0) }
                            } else null
                        )
                    }
                    itemsIndexed(allTracks, key = { _, t -> t.relPath }) { index, track ->
                        TrackListItem(
                            track = track,
                            isCurrent = track.relPath == currentTrackRelPath,
                            onClick = { onPlayTracks(allTracks, index) },
                            onEditTags = { onEditTags(track) },
                            onAddToPlaylist = { onAddToPlaylist(track) }
                        )
                    }
                }
            }

            // Artists
            subTab == LibrarySubTab.ARTISTS -> {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(
                        start = A58Tokens.ScreenHorizontalPadding,
                        end = A58Tokens.ScreenHorizontalPadding,
                        bottom = 24.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item(key = "artists_header") {
                        SectionHeader(title = "Artistas (${artistsMap.size})")
                    }
                    items(artistsMap.entries.toList(), key = { it.key }) { (artist, tracks) ->
                        LibraryGroupCard(
                            title = artist,
                            subtitle = "${tracks.size} faixa(s)",
                            isAlbum = false,
                            onOpen = {
                                selectedGroupTitle = artist
                                selectedGroupTracks = tracks
                            },
                            onPlay = { onPlayTracks(tracks, 0) }
                        )
                    }
                }
            }

            // Albums
            subTab == LibrarySubTab.ALBUMS -> {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(
                        start = A58Tokens.ScreenHorizontalPadding,
                        end = A58Tokens.ScreenHorizontalPadding,
                        bottom = 24.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item(key = "albums_header") {
                        SectionHeader(title = "Álbuns (${albumsMap.size})")
                    }
                    items(albumsMap.entries.toList(), key = { it.key }) { (album, tracks) ->
                        LibraryGroupCard(
                            title = album,
                            subtitle = "${tracks.firstOrNull()?.artist ?: ""} • ${tracks.size} faixa(s)",
                            isAlbum = true,
                            onOpen = {
                                selectedGroupTitle = album
                                selectedGroupTracks = tracks
                            },
                            onPlay = { onPlayTracks(tracks, 0) }
                        )
                    }
                }
            }
        }
    }

    // Create Playlist dialog
    if (showCreateDialog) {
        PlaylistNameDialog(
            title = "Nova Playlist",
            initialValue = "",
            confirmLabel = "Criar",
            onConfirm = { name ->
                onCreatePlaylist(name)
                showCreateDialog = false
            },
            onDismiss = { showCreateDialog = false }
        )
    }

    // Rename Playlist dialog
    renamingPlaylist?.let { target ->
        PlaylistNameDialog(
            title = "Renomear Playlist",
            initialValue = target.name,
            confirmLabel = "Salvar",
            onConfirm = { name ->
                onRenamePlaylist(target.id, name)
                renamingPlaylist = null
            },
            onDismiss = { renamingPlaylist = null }
        )
    }

    // Delete Playlist confirmation
    deletingPlaylist?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingPlaylist = null },
            containerColor = A58Surface,
            titleContentColor = A58TextPrimary,
            textContentColor = A58TextSecondary,
            title = { Text("Excluir playlist?") },
            text = { Text("A playlist \"${target.name}\" será removida. Suas músicas no aparelho não serão apagadas.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeletePlaylist(target.id)
                        deletingPlaylist = null
                    }
                ) {
                    Text("Excluir", color = A58Danger, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingPlaylist = null }) {
                    Text("Cancelar", color = A58TextSecondary)
                }
            }
        )
    }

    // Edit tracks in playlist dialog
    editingTracksPlaylist?.let { target ->
        val memberRelPaths = remember(selectedPlaylistTracks) {
            selectedPlaylistTracks.map { it.relPath }.toSet()
        }
        EditPlaylistTracksDialog(
            playlist = target,
            allTracks = allTracks,
            selectedRelPaths = memberRelPaths,
            onToggleTrack = { track, included ->
                onToggleTrackInPlaylist(target.id, track, included)
            },
            onDismiss = { editingTracksPlaylist = null }
        )
    }
}

@Composable
private fun PlaylistRowCard(
    playlist: PlaylistEntity,
    onOpen: () -> Unit,
    onPlay: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onOpen),
        shape = RoundedCornerShape(12.dp),
        color = A58Surface,
        border = BorderStroke(1.dp, A58Border)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TrackArtworkTile(seedKey = playlist.name, size = 46.dp, cornerRadius = 10.dp)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = playlist.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = A58TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Toque para gerenciar músicas",
                    style = MaterialTheme.typography.bodySmall,
                    color = A58TextSecondary
                )
            }
            IconButton(onClick = onPlay, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = "Tocar playlist", tint = A58Orange)
            }
            IconButton(onClick = onRename, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Rounded.Edit, contentDescription = "Renomear", tint = A58TextSecondary, modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Rounded.Delete, contentDescription = "Excluir", tint = A58Danger, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun PlaylistDetailContent(
    playlist: PlaylistEntity,
    tracks: List<TrackEntity>,
    currentTrackRelPath: String?,
    onBack: () -> Unit,
    onPlayAll: () -> Unit,
    onPlayTrackAt: (Int) -> Unit,
    onEditTracks: () -> Unit,
    onRename: () -> Unit,
    onRemoveTrack: (TrackEntity) -> Unit,
    onEditTags: (TrackEntity) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = A58Tokens.ScreenHorizontalPadding,
            end = A58Tokens.ScreenHorizontalPadding,
            bottom = 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "detail_header") {
            Surface(
                shape = RoundedCornerShape(A58Tokens.CardRadius),
                color = A58Surface,
                border = BorderStroke(1.dp, A58Border)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onBack, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Voltar", tint = A58TextPrimary)
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = playlist.name,
                                style = MaterialTheme.typography.titleLarge,
                                color = A58TextPrimary
                            )
                            Text(
                                text = "${tracks.size} faixa(s)",
                                style = MaterialTheme.typography.bodySmall,
                                color = A58TextSecondary
                            )
                        }
                        IconButton(onClick = onRename) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Renomear", tint = A58TextSecondary)
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onPlayAll,
                            enabled = tracks.isNotEmpty(),
                            colors = ButtonDefaults.buttonColors(containerColor = A58Orange),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Tocar")
                        }
                        OutlinedButton(
                            onClick = onEditTracks,
                            border = BorderStroke(1.dp, A58Border),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.QueueMusic,
                                contentDescription = null,
                                tint = A58TextPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Editar Músicas", color = A58TextPrimary)
                        }
                    }
                }
            }
        }

        if (tracks.isEmpty()) {
            item(key = "detail_empty") {
                Text(
                    text = "Playlist vazia. Toque em \"Editar Músicas\" para adicionar faixas.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = A58TextSecondary
                )
            }
        } else {
            itemsIndexed(tracks, key = { _, t -> t.relPath }) { index, track ->
                TrackListItem(
                    track = track,
                    isCurrent = track.relPath == currentTrackRelPath,
                    onClick = { onPlayTrackAt(index) },
                    onEditTags = { onEditTags(track) },
                    trailingExtra = {
                        IconButton(
                            onClick = { onRemoveTrack(track) },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RemoveCircleOutline,
                                contentDescription = "Remover da playlist",
                                tint = A58Danger,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun GroupTracksDetailContent(
    title: String,
    tracks: List<TrackEntity>,
    currentTrackRelPath: String?,
    onBack: () -> Unit,
    onPlayTracks: (List<TrackEntity>, Int) -> Unit,
    onEditTags: (TrackEntity) -> Unit,
    onAddToPlaylist: (TrackEntity) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = A58Tokens.ScreenHorizontalPadding,
            end = A58Tokens.ScreenHorizontalPadding,
            bottom = 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "group_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Voltar", tint = A58TextPrimary)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleLarge, color = A58TextPrimary)
                    Text("${tracks.size} faixa(s)", style = MaterialTheme.typography.bodySmall, color = A58TextSecondary)
                }
                Button(
                    onClick = { onPlayTracks(tracks, 0) },
                    colors = ButtonDefaults.buttonColors(containerColor = A58Orange)
                ) {
                    Text("Tocar", color = Color.White)
                }
            }
        }
        itemsIndexed(tracks, key = { _, t -> t.relPath }) { index, track ->
            TrackListItem(
                track = track,
                isCurrent = track.relPath == currentTrackRelPath,
                onClick = { onPlayTracks(tracks, index) },
                onEditTags = { onEditTags(track) },
                onAddToPlaylist = { onAddToPlaylist(track) }
            )
        }
    }
}

@Composable
private fun LibraryGroupCard(
    title: String,
    subtitle: String,
    isAlbum: Boolean,
    onOpen: () -> Unit,
    onPlay: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onOpen),
        shape = RoundedCornerShape(12.dp),
        color = A58Surface,
        border = BorderStroke(1.dp, A58Border)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isAlbum) Icons.Rounded.Album else Icons.Rounded.Person,
                contentDescription = null,
                tint = A58Orange,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = A58TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = A58TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onPlay, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = "Tocar", tint = A58Orange)
            }
        }
    }
}

@Composable
fun PlaylistNameDialog(
    title: String,
    initialValue: String,
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember(initialValue) { mutableStateOf(initialValue) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = A58Surface,
        titleContentColor = A58TextPrimary,
        textContentColor = A58TextSecondary,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                placeholder = { Text("Nome da playlist", color = A58TextSecondary) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = A58Orange,
                    unfocusedBorderColor = A58Border,
                    focusedTextColor = A58TextPrimary,
                    unfocusedTextColor = A58TextPrimary,
                    cursorColor = A58Orange
                )
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val clean = name.trim()
                    if (clean.isNotEmpty()) onConfirm(clean)
                }
            ) {
                Text(confirmLabel, color = A58Orange, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar", color = A58TextSecondary)
            }
        }
    )
}

@Composable
private fun EditPlaylistTracksDialog(
    playlist: PlaylistEntity,
    allTracks: List<TrackEntity>,
    selectedRelPaths: Set<String>,
    onToggleTrack: (TrackEntity, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = A58Surface,
        titleContentColor = A58TextPrimary,
        textContentColor = A58TextSecondary,
        title = { Text("Músicas em \"${playlist.name}\"") },
        text = {
            if (allTracks.isEmpty()) {
                Text("Nenhuma música escaneada ainda.")
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(allTracks, key = { it.relPath }) { track ->
                        val checked = track.relPath in selectedRelPaths
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onToggleTrack(track, !checked) }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { onToggleTrack(track, it) },
                                colors = CheckboxDefaults.colors(
                                    checkedColor = A58Orange,
                                    uncheckedColor = A58Border
                                )
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = A58TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = track.artist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = A58TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Concluir", color = A58Orange, fontWeight = FontWeight.SemiBold)
            }
        }
    )
}

@Preview(name = "Playlists Screen", showBackground = true, backgroundColor = 0xFF0F1117, heightDp = 760)
@Composable
private fun PlaylistsScreenPreview() {
    A58PlayerTheme {
        PlaylistsScreen(
            playlists = PreviewSamples.playlists,
            selectedPlaylist = null,
            selectedPlaylistTracks = PreviewSamples.tracks,
            allTracks = PreviewSamples.tracks,
            currentTrackRelPath = PreviewSamples.tracks[0].relPath,
            onSelectPlaylist = {},
            onCreatePlaylist = {},
            onRenamePlaylist = { _, _ -> },
            onDeletePlaylist = {},
            onToggleTrackInPlaylist = { _, _, _ -> },
            onPlayPlaylist = { _, _ -> },
            onPlayTracks = { _, _ -> },
            onEditTags = {},
            onAddToPlaylist = {}
        )
    }
}
