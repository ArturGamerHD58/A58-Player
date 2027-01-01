package com.amusicas.vlcsync.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.amusicas.vlcsync.data.db.TrackEntity
import com.amusicas.vlcsync.ui.components.PreviewSamples
import com.amusicas.vlcsync.ui.components.SectionHeader
import com.amusicas.vlcsync.ui.components.TrackArtworkTile
import com.amusicas.vlcsync.ui.components.TrackListItem
import com.amusicas.vlcsync.ui.theme.A58Background
import com.amusicas.vlcsync.ui.theme.A58Border
import com.amusicas.vlcsync.ui.theme.A58Orange
import com.amusicas.vlcsync.ui.theme.A58OrangeSoft
import com.amusicas.vlcsync.ui.theme.A58PlayerTheme
import com.amusicas.vlcsync.ui.theme.A58Surface
import com.amusicas.vlcsync.ui.theme.A58TextPrimary
import com.amusicas.vlcsync.ui.theme.A58TextSecondary
import com.amusicas.vlcsync.ui.theme.A58Tokens

@Composable
fun HomeScreen(
    mostPlayedTracks: List<TrackEntity>,
    allTracksCount: Int,
    genres: List<String>,
    selectedGenre: String?,
    genreTracks: List<TrackEntity>,
    recommendedTracks: List<TrackEntity>,
    currentTrackRelPath: String?,
    scanStatusMessage: String?,
    onSelectGenre: (String) -> Unit,
    onPlayTracks: (List<TrackEntity>, Int) -> Unit,
    onPlaySingleTrack: (TrackEntity) -> Unit = { track -> onPlayTracks(listOf(track), 0) },
    onEditTags: (TrackEntity) -> Unit,
    onAddToPlaylist: (TrackEntity) -> Unit,
    onRefreshRecommendations: () -> Unit,
    onScanLibrary: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(A58Background),
        contentPadding = PaddingValues(
            start = A58Tokens.ScreenHorizontalPadding,
            end = A58Tokens.ScreenHorizontalPadding,
            top = 14.dp,
            bottom = 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(A58Tokens.SectionSpacing)
    ) {
        // Optional scan banner when library is empty or actively reporting scan result
        if (allTracksCount == 0 || !scanStatusMessage.isNullOrBlank()) {
            item(key = "library_banner") {
                Surface(
                    shape = RoundedCornerShape(A58Tokens.CardRadius),
                    color = A58Surface,
                    border = BorderStroke(1.dp, A58Border)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FolderOpen,
                            contentDescription = null,
                            tint = A58Orange,
                            modifier = Modifier.size(24.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (allTracksCount == 0) "Biblioteca ainda vazia" else "Biblioteca",
                                style = MaterialTheme.typography.titleMedium,
                                color = A58TextPrimary
                            )
                            Text(
                                text = scanStatusMessage
                                    ?: "Toque para escanear sua pasta local de músicas.",
                                style = MaterialTheme.typography.bodySmall,
                                color = A58TextSecondary
                            )
                        }
                        Button(
                            onClick = onScanLibrary,
                            colors = ButtonDefaults.buttonColors(containerColor = A58Orange),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text("Escanear", color = Color.White, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }

        // 1. Carrossel "Mais Escutadas"
        item(key = "most_played_section") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionHeader(
                    title = "Mais Escutadas",
                    subtitle = if (mostPlayedTracks.isNotEmpty()) "${mostPlayedTracks.size} faixas no topo" else null,
                    actionLabel = if (mostPlayedTracks.isNotEmpty()) "Tocar tudo" else null,
                    onActionClick = if (mostPlayedTracks.isNotEmpty()) {
                        { onPlayTracks(mostPlayedTracks, 0) }
                    } else null
                )

                if (mostPlayedTracks.isEmpty()) {
                    EmptySectionCard(
                        title = "Sem histórico de escutas ainda",
                        subtitle = "Suas músicas mais tocadas aparecerão aqui automaticamente."
                    )
                } else {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        itemsIndexed(mostPlayedTracks, key = { _, t -> t.relPath }) { index, track ->
                            MostPlayedCard(
                                track = track,
                                isCurrent = track.relPath == currentTrackRelPath,
                                onClick = { onPlaySingleTrack(track) }
                            )
                        }
                    }
                }
            }
        }

        // 2. Seção "Por Gênero"
        item(key = "genre_section") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(
                    title = "Por Gênero",
                    subtitle = "Toque no ícone de tag em qualquer música para personalizar",
                    actionLabel = if (genreTracks.isNotEmpty()) "Tocar" else null,
                    onActionClick = if (genreTracks.isNotEmpty()) {
                        { onPlayTracks(genreTracks, 0) }
                    } else null
                )

                if (genres.isEmpty()) {
                    EmptySectionCard(
                        title = "Nenhuma tag de gênero cadastrada",
                        subtitle = "Adicione tags de gênero tocando no botão de etiqueta em qualquer música."
                    )
                } else {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(genres, key = { it }) { genre ->
                            val selected = genre == selectedGenre
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectGenre(genre) },
                                label = {
                                    Text(
                                        text = genre,
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                },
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

                    if (genreTracks.isEmpty()) {
                        EmptySectionCard(
                            title = "Sem músicas em \"$selectedGenre\"",
                            subtitle = "Adicione esta tag a uma música para vê-la aqui."
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            genreTracks.take(6).forEachIndexed { index, track ->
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
            }
        }

        // 3. Seção "Recomendadas"
        item(key = "recommended_header") {
            SectionHeader(
                title = "Recomendadas",
                subtitle = "Afinidade local • pronta para playlists por IA",
                actionLabel = "Atualizar",
                onActionClick = onRefreshRecommendations
            )
        }

        if (recommendedTracks.isEmpty()) {
            item(key = "recommended_empty") {
                EmptySectionCard(
                    title = "Nenhuma recomendação disponível",
                    subtitle = "Escaneie sua biblioteca e ouça algumas faixas para ativar recomendações."
                )
            }
        } else {
            itemsIndexed(recommendedTracks, key = { _, t -> "rec_${t.relPath}" }) { index, track ->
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

@Composable
private fun MostPlayedCard(
    track: TrackEntity,
    isCurrent: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .width(142.dp)
            .clip(RoundedCornerShape(A58Tokens.CardRadius))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(A58Tokens.CardRadius),
        color = A58Surface,
        border = BorderStroke(1.dp, if (isCurrent) A58Orange else A58Border)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Box {
                TrackArtworkTile(
                    seedKey = track.album.ifBlank { track.title },
                    localPath = track.localPath,
                    size = 122.dp,
                    cornerRadius = 11.dp,
                    isPlaying = isCurrent
                )
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp),
                    shape = RoundedCornerShape(8.dp),
                    color = A58Background.copy(alpha = 0.82f)
                ) {
                    Text(
                        text = "${track.playCount}x",
                        style = MaterialTheme.typography.labelSmall,
                        color = A58Orange,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .size(28.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(A58Orange),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Tocar",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleSmall,
                color = if (isCurrent) A58Orange else A58TextPrimary,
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

@Composable
private fun EmptySectionCard(
    title: String,
    subtitle: String
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(A58Tokens.CardRadius),
        color = A58Surface,
        border = BorderStroke(1.dp, A58Border)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = A58TextSecondary,
                modifier = Modifier.size(22.dp)
            )
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = A58TextPrimary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = A58TextSecondary
                )
            }
        }
    }
}

@Preview(name = "Home Screen", showBackground = true, backgroundColor = 0xFF0F1117, heightDp = 800)
@Composable
private fun HomeScreenPreview() {
    A58PlayerTheme {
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
            onEditTags = {},
            onAddToPlaylist = {},
            onRefreshRecommendations = {},
            onScanLibrary = {}
        )
    }
}
