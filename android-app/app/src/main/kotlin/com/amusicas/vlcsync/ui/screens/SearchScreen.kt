package com.amusicas.vlcsync.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.amusicas.vlcsync.data.db.PlaylistEntity
import com.amusicas.vlcsync.data.db.TrackEntity
import com.amusicas.vlcsync.player.OutputTarget
import com.amusicas.vlcsync.ui.components.PreviewSamples
import com.amusicas.vlcsync.ui.components.SectionHeader
import com.amusicas.vlcsync.ui.components.TrackListItem
import com.amusicas.vlcsync.ui.theme.A58Background
import com.amusicas.vlcsync.ui.theme.A58Blue
import com.amusicas.vlcsync.ui.theme.A58Border
import com.amusicas.vlcsync.ui.theme.A58Orange
import com.amusicas.vlcsync.ui.theme.A58OrangeSoft
import com.amusicas.vlcsync.ui.theme.A58PlayerTheme
import com.amusicas.vlcsync.ui.theme.A58Surface
import com.amusicas.vlcsync.ui.theme.A58TextPrimary
import com.amusicas.vlcsync.ui.theme.A58TextSecondary
import com.amusicas.vlcsync.ui.theme.A58Tokens
import java.text.Normalizer

enum class SearchFilter(val label: String) {
    ALL("Tudo"),
    TRACKS("Músicas"),
    ARTISTS("Artistas"),
    ALBUMS("Álbuns"),
    GENRES("Gêneros"),
    PLAYLISTS("Playlists")
}

private fun normalizedSortKey(value: String): String {
    val trimmed = value.trim()
    val decomposed = Normalizer.normalize(trimmed, Normalizer.Form.NFD)
    return decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "").lowercase()
}

private fun alphabetBucket(title: String): String {
    val norm = normalizedSortKey(title)
    val first = norm.firstOrNull() ?: return "#"
    return if (first in 'a'..'z') first.uppercaseChar().toString() else "#"
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SearchScreen(
    query: String,
    onQueryChange: (String) -> Unit,
    allTracks: List<TrackEntity>,
    allGenres: List<String>,
    allPlaylists: List<PlaylistEntity>,
    currentTrackRelPath: String?,
    outputTarget: OutputTarget,
    onPlayTracks: (List<TrackEntity>, Int) -> Unit,
    onPlaySingleTrack: (TrackEntity) -> Unit = { track -> onPlayTracks(listOf(track), 0) },
    onPlayGenre: (String) -> Unit,
    onPlayPlaylist: (PlaylistEntity) -> Unit,
    onEditTags: (TrackEntity) -> Unit,
    onAddToPlaylist: (TrackEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedFilter by remember { mutableStateOf(SearchFilter.ALL) }
    var isSearchActive by remember { mutableStateOf(query.isNotEmpty()) }

    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val cleanQuery = query.trim()
    val showingSearchResults = isSearchActive || cleanQuery.isNotEmpty()

    LaunchedEffect(isSearchActive) {
        if (isSearchActive) {
            focusRequester.requestFocus()
            keyboardController?.show()
        } else {
            focusManager.clearFocus()
            keyboardController?.hide()
        }
    }

    // All tracks sorted alphabetically (A -> Z -> #) and grouped by initial letter
    val sortedAllTracks = remember(allTracks) {
        allTracks.sortedBy { normalizedSortKey(it.title) }
    }
    val groupedTracksByLetter = remember(sortedAllTracks) {
        val grouped = sortedAllTracks.groupBy { alphabetBucket(it.title) }
        val letters = grouped.keys.filter { it != "#" }.sorted()
        val ordered = linkedMapOf<String, List<TrackEntity>>()
        letters.forEach { key -> grouped[key]?.let { ordered[key] = it } }
        grouped["#"]?.let { ordered["#"] = it }
        ordered
    }
    val trackIndexLookup = remember(sortedAllTracks) {
        sortedAllTracks.mapIndexed { index, track -> track.relPath to index }.toMap()
    }

    // Filtered search results (only shown after clicking the search bar)
    val matchedTracks = remember(cleanQuery, sortedAllTracks) {
        if (cleanQuery.isEmpty()) sortedAllTracks.take(20)
        else sortedAllTracks.filter {
            it.title.contains(cleanQuery, ignoreCase = true) ||
                it.artist.contains(cleanQuery, ignoreCase = true) ||
                it.album.contains(cleanQuery, ignoreCase = true) ||
                it.fileName.contains(cleanQuery, ignoreCase = true)
        }
    }

    val matchedArtists = remember(cleanQuery, allTracks) {
        allTracks.groupBy { it.artist }
            .filterKeys { cleanQuery.isEmpty() || it.contains(cleanQuery, ignoreCase = true) }
            .entries.sortedBy { normalizedSortKey(it.key) }
            .take(if (cleanQuery.isEmpty()) 5 else 20)
    }

    val matchedAlbums = remember(cleanQuery, allTracks) {
        allTracks.groupBy { it.album }
            .filterKeys { cleanQuery.isEmpty() || it.contains(cleanQuery, ignoreCase = true) }
            .entries.sortedBy { normalizedSortKey(it.key) }
            .take(if (cleanQuery.isEmpty()) 5 else 20)
    }

    val matchedGenres = remember(cleanQuery, allGenres) {
        if (cleanQuery.isEmpty()) allGenres
        else allGenres.filter { it.contains(cleanQuery, ignoreCase = true) }
    }

    val matchedPlaylists = remember(cleanQuery, allPlaylists) {
        if (cleanQuery.isEmpty()) allPlaylists.take(6)
        else allPlaylists.filter { it.name.contains(cleanQuery, ignoreCase = true) }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(A58Background)
    ) {
        // Top Search Bar: read-only clickable bar until user taps it (never auto-opens keyboard)
        if (!showingSearchResults) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = A58Tokens.ScreenHorizontalPadding, vertical = 10.dp)
                    .height(54.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        isSearchActive = true
                    },
                shape = RoundedCornerShape(14.dp),
                color = A58Surface,
                border = BorderStroke(1.dp, A58Border)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = "Pesquisar",
                        tint = A58TextSecondary
                    )
                    Text(
                        text = "Buscar música, artista, álbum, gênero ou playlist...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = A58TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        } else {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = {
                    Text(
                        text = "Buscar música, artista, álbum, gênero ou playlist...",
                        color = A58TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    IconButton(
                        onClick = {
                            onQueryChange("")
                            isSearchActive = false
                        }
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Fechar busca",
                            tint = A58TextPrimary
                        )
                    }
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Limpar busca",
                                tint = A58TextSecondary
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = A58Surface,
                    unfocusedContainerColor = A58Surface,
                    focusedBorderColor = A58Orange,
                    unfocusedBorderColor = A58Border,
                    focusedTextColor = A58TextPrimary,
                    unfocusedTextColor = A58TextPrimary,
                    cursorColor = A58Orange
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = A58Tokens.ScreenHorizontalPadding, vertical = 10.dp)
                    .focusRequester(focusRequester)
            )
        }

        // Subtle output target hint
        val targetHint = if (outputTarget == OutputTarget.PC) {
            "Tocar qualquer item reproduz direto no PC"
        } else {
            "Tocar qualquer item reproduz no Celular"
        }

        if (!showingSearchResults) {
            // Default view (keyboard closed): All tracks ordered alphabetically grouped by letter (A, B, C...)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = A58Tokens.ScreenHorizontalPadding, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Todas as músicas (A–Z)",
                    style = MaterialTheme.typography.titleMedium,
                    color = A58TextPrimary
                )
                Text(
                    text = "${sortedAllTracks.size} faixa(s)",
                    style = MaterialTheme.typography.labelMedium,
                    color = A58TextSecondary
                )
            }
            Text(
                text = targetHint,
                style = MaterialTheme.typography.labelMedium,
                color = if (outputTarget == OutputTarget.PC) A58Blue else A58TextSecondary,
                modifier = Modifier.padding(horizontal = A58Tokens.ScreenHorizontalPadding, vertical = 2.dp)
            )

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(
                    start = A58Tokens.ScreenHorizontalPadding,
                    end = A58Tokens.ScreenHorizontalPadding,
                    top = 6.dp,
                    bottom = 24.dp
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (sortedAllTracks.isEmpty()) {
                    item(key = "az_empty") {
                        Spacer(modifier = Modifier.height(24.dp))
                        Text(
                            text = "Nenhuma música na biblioteca ainda.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = A58TextSecondary
                        )
                    }
                } else {
                    groupedTracksByLetter.forEach { (letter, tracksInLetter) ->
                        stickyHeader(key = "header_$letter") {
                            AlphabetSectionHeader(
                                letter = letter,
                                count = tracksInLetter.size
                            )
                        }
                        items(tracksInLetter, key = { "az_${it.relPath}" }) { track ->
                            val globalIdx = trackIndexLookup[track.relPath] ?: 0
                            TrackListItem(
                                track = track,
                                isCurrent = track.relPath == currentTrackRelPath,
                                onClick = { onPlaySingleTrack(track) },
                                onEditTags = { onEditTags(track) },
                                onAddToPlaylist = { onAddToPlaylist(track) }
                            )
                        }
                    }
                }
            }
        } else {
            // Active search view: filter chips + live results
            LazyRow(
                contentPadding = PaddingValues(horizontal = A58Tokens.ScreenHorizontalPadding),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(SearchFilter.entries, key = { it.name }) { filter ->
                    val selected = filter == selectedFilter
                    FilterChip(
                        selected = selected,
                        onClick = { selectedFilter = filter },
                        label = { Text(filter.label, style = MaterialTheme.typography.labelLarge) },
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

            Text(
                text = targetHint,
                style = MaterialTheme.typography.labelMedium,
                color = if (outputTarget == OutputTarget.PC) A58Blue else A58TextSecondary,
                modifier = Modifier.padding(horizontal = A58Tokens.ScreenHorizontalPadding, vertical = 6.dp)
            )

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(
                    start = A58Tokens.ScreenHorizontalPadding,
                    end = A58Tokens.ScreenHorizontalPadding,
                    top = 4.dp,
                    bottom = 24.dp
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Genres
                if ((selectedFilter == SearchFilter.ALL || selectedFilter == SearchFilter.GENRES) && matchedGenres.isNotEmpty()) {
                    item(key = "sec_genres") {
                        SectionHeader(title = "Gêneros")
                    }
                    items(matchedGenres, key = { "genre_$it" }) { genre ->
                        SearchGroupRow(
                            icon = Icons.AutoMirrored.Rounded.Label,
                            title = genre,
                            subtitle = "Tocar músicas deste gênero",
                            onClick = { onPlayGenre(genre) }
                        )
                    }
                }

                // Playlists
                if ((selectedFilter == SearchFilter.ALL || selectedFilter == SearchFilter.PLAYLISTS) && matchedPlaylists.isNotEmpty()) {
                    item(key = "sec_playlists") {
                        SectionHeader(title = "Playlists")
                    }
                    items(matchedPlaylists, key = { "pl_${it.id}" }) { playlist ->
                        SearchGroupRow(
                            icon = Icons.AutoMirrored.Rounded.QueueMusic,
                            title = playlist.name,
                            subtitle = "Tocar playlist",
                            onClick = { onPlayPlaylist(playlist) }
                        )
                    }
                }

                // Artists
                if ((selectedFilter == SearchFilter.ALL || selectedFilter == SearchFilter.ARTISTS) && matchedArtists.isNotEmpty()) {
                    item(key = "sec_artists") {
                        SectionHeader(title = "Artistas")
                    }
                    items(matchedArtists, key = { "artist_${it.key}" }) { (artist, tracks) ->
                        SearchGroupRow(
                            icon = Icons.Rounded.Person,
                            title = artist,
                            subtitle = "${tracks.size} faixa(s)",
                            onClick = { onPlayTracks(tracks, 0) }
                        )
                    }
                }

                // Albums
                if ((selectedFilter == SearchFilter.ALL || selectedFilter == SearchFilter.ALBUMS) && matchedAlbums.isNotEmpty()) {
                    item(key = "sec_albums") {
                        SectionHeader(title = "Álbuns")
                    }
                    items(matchedAlbums, key = { "album_${it.key}" }) { (album, tracks) ->
                        SearchGroupRow(
                            icon = Icons.Rounded.Album,
                            title = album,
                            subtitle = "${tracks.size} faixa(s)",
                            onClick = { onPlayTracks(tracks, 0) }
                        )
                    }
                }

                // Tracks
                if ((selectedFilter == SearchFilter.ALL || selectedFilter == SearchFilter.TRACKS) && matchedTracks.isNotEmpty()) {
                    item(key = "sec_tracks") {
                        SectionHeader(
                            title = if (cleanQuery.isEmpty()) "Músicas da Biblioteca" else "Músicas (${matchedTracks.size})"
                        )
                    }
                    itemsIndexed(matchedTracks, key = { _, t -> "track_${t.relPath}" }) { index, track ->
                        TrackListItem(
                            track = track,
                            isCurrent = track.relPath == currentTrackRelPath,
                            onClick = { onPlaySingleTrack(track) },
                            onEditTags = { onEditTags(track) },
                            onAddToPlaylist = { onAddToPlaylist(track) }
                        )
                    }
                }

                if (matchedTracks.isEmpty() && matchedArtists.isEmpty() && matchedAlbums.isEmpty() &&
                    matchedGenres.isEmpty() && matchedPlaylists.isEmpty()
                ) {
                    item(key = "empty_search") {
                        Spacer(modifier = Modifier.height(32.dp))
                        Text(
                            text = "Nenhum resultado encontrado para \"$cleanQuery\".",
                            style = MaterialTheme.typography.bodyMedium,
                            color = A58TextSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AlphabetSectionHeader(
    letter: String,
    count: Int
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(A58Background)
            .padding(top = 6.dp, bottom = 4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(A58OrangeSoft),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = letter,
                    style = MaterialTheme.typography.titleSmall,
                    color = A58Orange,
                    fontWeight = FontWeight.Bold
                )
            }
            HorizontalDivider(
                color = A58Border,
                thickness = 1.dp,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "$count",
                style = MaterialTheme.typography.labelSmall,
                color = A58TextSecondary
            )
        }
    }
}

@Composable
private fun SearchGroupRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        color = A58Surface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, A58Border)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = A58Orange,
                modifier = Modifier.size(22.dp)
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
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = "Tocar",
                tint = A58TextSecondary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Preview(name = "Search Screen (A-Z Default)", showBackground = true, backgroundColor = 0xFF0F1117, heightDp = 760)
@Composable
private fun SearchScreenAlphabeticalPreview() {
    A58PlayerTheme {
        SearchScreen(
            query = "",
            onQueryChange = {},
            allTracks = PreviewSamples.tracks,
            allGenres = PreviewSamples.genres,
            allPlaylists = PreviewSamples.playlists,
            currentTrackRelPath = PreviewSamples.tracks[0].relPath,
            outputTarget = OutputTarget.PHONE,
            onPlayTracks = { _, _ -> },
            onPlayGenre = {},
            onPlayPlaylist = {},
            onEditTags = {},
            onAddToPlaylist = {}
        )
    }
}

@Preview(name = "Search Screen (Searching)", showBackground = true, backgroundColor = 0xFF0F1117, heightDp = 760)
@Composable
private fun SearchScreenPreview() {
    A58PlayerTheme {
        SearchScreen(
            query = "Mid",
            onQueryChange = {},
            allTracks = PreviewSamples.tracks,
            allGenres = PreviewSamples.genres,
            allPlaylists = PreviewSamples.playlists,
            currentTrackRelPath = PreviewSamples.tracks[0].relPath,
            outputTarget = OutputTarget.PC,
            onPlayTracks = { _, _ -> },
            onPlayGenre = {},
            onPlayPlaylist = {},
            onEditTags = {},
            onAddToPlaylist = {}
        )
    }
}
