package com.amusicas.vlcsync.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.amusicas.vlcsync.R
import com.amusicas.vlcsync.data.TrackArtworkCache
import com.amusicas.vlcsync.data.db.PlaylistEntity
import com.amusicas.vlcsync.data.db.TrackEntity
import com.amusicas.vlcsync.ui.theme.A58ArtworkPalette
import com.amusicas.vlcsync.ui.theme.A58Background
import com.amusicas.vlcsync.ui.theme.A58Border
import com.amusicas.vlcsync.ui.theme.A58Orange
import com.amusicas.vlcsync.ui.theme.A58OrangeSoft
import com.amusicas.vlcsync.ui.theme.A58PlayerTheme
import com.amusicas.vlcsync.ui.theme.A58Surface
import com.amusicas.vlcsync.ui.theme.A58SurfaceElevated
import com.amusicas.vlcsync.ui.theme.A58TextPrimary
import com.amusicas.vlcsync.ui.theme.A58TextSecondary
import java.util.Locale
import kotlin.math.abs

fun formatDurationMs(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSec = ms / 1000L
    val hours = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return if (hours > 0L) {
        String.format(Locale.ROOT, "%d:%02d:%02d", hours, mins, secs)
    } else {
        String.format(Locale.ROOT, "%d:%02d", mins, secs)
    }
}

fun accentColorForKey(key: String): Color {
    if (key.isBlank()) return A58Orange
    return A58ArtworkPalette[abs(key.hashCode()) % A58ArtworkPalette.size]
}

@Composable
fun A58LogoMark(
    modifier: Modifier = Modifier,
    size: Dp = 36.dp
) {
    Image(
        painter = painterResource(id = R.drawable.ic_a58_logo),
        contentDescription = "A58 Player Logo",
        contentScale = ContentScale.Fit,
        modifier = modifier.size(size)
    )
}

@Composable
fun TrackArtworkTile(
    seedKey: String,
    modifier: Modifier = Modifier,
    localPath: String? = null,
    size: Dp = 48.dp,
    cornerRadius: Dp = 10.dp,
    isPlaying: Boolean = false
) {
    val accent = accentColorForKey(seedKey)
    val isPreview = LocalInspectionMode.current
    val artworkBitmap by produceState(
        initialValue = if (isPreview) null else TrackArtworkCache.getCached(localPath),
        key1 = localPath
    ) {
        if (!isPreview && !localPath.isNullOrBlank()) {
            value = TrackArtworkCache.load(localPath)
        }
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        accent.copy(alpha = 0.34f),
                        A58SurfaceElevated
                    )
                )
            )
            .border(
                width = 1.dp,
                color = if (isPlaying) A58Orange else A58Border,
                shape = RoundedCornerShape(cornerRadius)
            ),
        contentAlignment = Alignment.Center
    ) {
        val bmp = artworkBitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (isPlaying) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.42f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = A58Orange,
                        modifier = Modifier.size(size * 0.42f)
                    )
                }
            }
        } else {
            Icon(
                imageVector = if (isPlaying) Icons.Rounded.GraphicEq else Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = if (isPlaying) A58Orange else accent,
                modifier = Modifier.size(size * 0.48f)
            )
        }
    }
}

@Composable
fun TrackListItem(
    track: TrackEntity,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isCurrent: Boolean = false,
    onEditTags: (() -> Unit)? = null,
    onAddToPlaylist: (() -> Unit)? = null,
    trailingExtra: (@Composable () -> Unit)? = null
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        color = if (isCurrent) A58OrangeSoft else A58Surface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (isCurrent) A58Orange.copy(alpha = 0.5f) else A58Border)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TrackArtworkTile(
                seedKey = track.album.ifBlank { track.title },
                localPath = track.localPath,
                size = 44.dp,
                isPlaying = isCurrent
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (isCurrent) A58Orange else A58TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                val subtitle = buildString {
                    append(track.artist)
                    if (track.durationMs > 0L) {
                        append(" • ")
                        append(formatDurationMs(track.durationMs))
                    } else if (track.folder.isNotBlank()) {
                        append(" • ")
                        append(track.folder)
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = A58TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (onEditTags != null) {
                IconButton(
                    onClick = onEditTags,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Label,
                        contentDescription = "Editar gêneros",
                        tint = A58TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            if (onAddToPlaylist != null) {
                IconButton(
                    onClick = onAddToPlaylist,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                        contentDescription = "Adicionar à playlist",
                        tint = A58TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            if (trailingExtra != null) {
                trailingExtra()
            }
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = A58TextPrimary
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = A58TextSecondary
                )
            }
        }
        if (actionLabel != null && onActionClick != null) {
            TextButton(onClick = onActionClick) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = A58Orange
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GenreTagEditorDialog(
    track: TrackEntity,
    currentTags: List<String>,
    allKnownGenres: List<String>,
    onAddTag: (String) -> Unit,
    onRemoveTag: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var inputTag by remember { mutableStateOf("") }
    val suggestions = remember(allKnownGenres, currentTags) {
        val base = (allKnownGenres + listOf("Rock", "Pop", "Eletrônica", "Lo-Fi", "Synthwave", "MPB", "Foco", "Treino"))
            .distinct()
            .filter { tag -> currentTags.none { it.equals(tag, ignoreCase = true) } }
            .take(8)
        base
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = A58Surface,
        titleContentColor = A58TextPrimary,
        textContentColor = A58TextSecondary,
        title = {
            Column {
                Text(
                    text = "Tags de Gênero",
                    style = MaterialTheme.typography.titleLarge
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.bodySmall,
                    color = A58TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = inputTag,
                        onValueChange = { inputTag = it },
                        placeholder = { Text("Novo gênero...", color = A58TextSecondary) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = A58Orange,
                            unfocusedBorderColor = A58Border,
                            focusedTextColor = A58TextPrimary,
                            unfocusedTextColor = A58TextPrimary,
                            cursorColor = A58Orange
                        )
                    )
                    Button(
                        onClick = {
                            val clean = inputTag.trim()
                            if (clean.isNotEmpty()) {
                                onAddTag(clean)
                                inputTag = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = A58Orange)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Adicionar", modifier = Modifier.size(18.dp))
                    }
                }

                Text(
                    text = "Tags atuais",
                    style = MaterialTheme.typography.labelLarge,
                    color = A58TextPrimary
                )
                if (currentTags.isEmpty()) {
                    Text(
                        text = "Nenhuma tag atribuída ainda.",
                        style = MaterialTheme.typography.bodySmall,
                        color = A58TextSecondary
                    )
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        currentTags.forEach { tag ->
                            InputChip(
                                selected = true,
                                onClick = { onRemoveTag(tag) },
                                label = { Text(tag) },
                                trailingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Remover $tag",
                                        modifier = Modifier.size(14.dp)
                                    )
                                },
                                colors = InputChipDefaults.inputChipColors(
                                    selectedContainerColor = A58OrangeSoft,
                                    selectedLabelColor = A58Orange,
                                    selectedTrailingIconColor = A58Orange
                                ),
                                border = BorderStroke(1.dp, A58Orange.copy(alpha = 0.5f))
                            )
                        }
                    }
                }

                if (suggestions.isNotEmpty()) {
                    Text(
                        text = "Sugestões rápidas",
                        style = MaterialTheme.typography.labelLarge,
                        color = A58TextPrimary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        suggestions.forEach { suggestion ->
                            InputChip(
                                selected = false,
                                onClick = { onAddTag(suggestion) },
                                label = { Text("+ $suggestion") },
                                colors = InputChipDefaults.inputChipColors(
                                    containerColor = A58Background,
                                    labelColor = A58TextSecondary
                                ),
                                border = BorderStroke(1.dp, A58Border)
                            )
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

@Composable
fun AddToPlaylistDialog(
    track: TrackEntity,
    playlists: List<PlaylistEntity>,
    onSelectPlaylist: (Long) -> Unit,
    onCreateAndAdd: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var newName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = A58Surface,
        titleContentColor = A58TextPrimary,
        textContentColor = A58TextSecondary,
        title = {
            Column {
                Text("Adicionar à Playlist", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.bodySmall,
                    color = A58TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        placeholder = { Text("Criar nova playlist...", color = A58TextSecondary) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = A58Orange,
                            unfocusedBorderColor = A58Border,
                            focusedTextColor = A58TextPrimary,
                            unfocusedTextColor = A58TextPrimary
                        )
                    )
                    Button(
                        onClick = {
                            val clean = newName.trim()
                            if (clean.isNotEmpty()) {
                                onCreateAndAdd(clean)
                                newName = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = A58Orange)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Criar", modifier = Modifier.size(18.dp))
                    }
                }

                if (playlists.isEmpty()) {
                    Text(
                        text = "Nenhuma playlist criada ainda.",
                        style = MaterialTheme.typography.bodySmall,
                        color = A58TextSecondary
                    )
                } else {
                    playlists.take(6).forEach { playlist ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSelectPlaylist(playlist.id) },
                            color = A58Background,
                            border = BorderStroke(1.dp, A58Border),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = playlist.name,
                                style = MaterialTheme.typography.bodyMedium,
                                color = A58TextPrimary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Fechar", color = A58TextSecondary)
            }
        }
    )
}

@Preview(name = "Track List Items", showBackground = true, backgroundColor = 0xFF0F1117)
@Composable
private fun TrackListItemPreview() {
    A58PlayerTheme {
        Column(
            modifier = Modifier
                .background(A58Background)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TrackListItem(
                track = PreviewSamples.tracks[0],
                isCurrent = true,
                onClick = {},
                onEditTags = {},
                onAddToPlaylist = {}
            )
            TrackListItem(
                track = PreviewSamples.tracks[1],
                isCurrent = false,
                onClick = {},
                onEditTags = {},
                onAddToPlaylist = {}
            )
        }
    }
}

@Preview(name = "Genre Tag Editor Dialog")
@Composable
private fun GenreTagEditorPreview() {
    A58PlayerTheme {
        GenreTagEditorDialog(
            track = PreviewSamples.tracks[0],
            currentTags = listOf("Synthwave", "Foco"),
            allKnownGenres = PreviewSamples.genres,
            onAddTag = {},
            onRemoveTag = {},
            onDismiss = {}
        )
    }
}
