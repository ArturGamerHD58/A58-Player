package com.amusicas.vlcsync.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import com.amusicas.vlcsync.data.db.TrackEntity
import com.amusicas.vlcsync.player.OutputTarget
import com.amusicas.vlcsync.player.RepeatMode
import com.amusicas.vlcsync.player.UnifiedPlaybackState
import com.amusicas.vlcsync.ui.theme.A58Background
import com.amusicas.vlcsync.ui.theme.A58Blue
import com.amusicas.vlcsync.ui.theme.A58BlueSoft
import com.amusicas.vlcsync.ui.theme.A58Border
import com.amusicas.vlcsync.ui.theme.A58Danger
import com.amusicas.vlcsync.ui.theme.A58DangerSoft
import com.amusicas.vlcsync.ui.theme.A58Orange
import com.amusicas.vlcsync.ui.theme.A58OrangeSoft
import com.amusicas.vlcsync.ui.theme.A58PlayerTheme
import com.amusicas.vlcsync.ui.theme.A58Surface
import com.amusicas.vlcsync.ui.theme.A58TextPrimary
import com.amusicas.vlcsync.ui.theme.A58TextSecondary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NowPlayingSheet(
    state: UnifiedPlaybackState,
    currentTrackTags: List<String>,
    onCollapse: () -> Unit,
    onSwitchOutput: (OutputTarget) -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onSetPcVolume: (Int) -> Unit,
    onJumpToQueueIndex: (Int) -> Unit,
    onRemoveFromQueue: (Int) -> Unit,
    onClearQueue: () -> Unit,
    onAddToPlaylist: (TrackEntity) -> Unit,
    onEditCurrentTrackTags: (TrackEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val track = state.currentTrack
    val isPc = state.outputTarget == OutputTarget.PC
    val accent = if (isPc) A58Blue else A58Orange
    val duration = state.durationMs.coerceAtLeast(track?.durationMs ?: 0L)

    var isScrubbing by remember { mutableStateOf(false) }
    var scrubMs by remember { mutableFloatStateOf(0f) }
    val shownPosMs = if (isScrubbing) scrubMs.toLong() else state.positionMs.coerceIn(0L, duration.coerceAtLeast(1L))

    var pcVolDraft by remember(state.volume) { mutableFloatStateOf(state.volume.toFloat()) }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = A58Background
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Sheet top bar: collapse + active output switcher + edit tags
            item(key = "header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(onClick = onCollapse) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Minimizar",
                            tint = A58TextPrimary,
                            modifier = Modifier.size(28.dp)
                        )
                    }

                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .clickable {
                                onSwitchOutput(if (isPc) OutputTarget.PHONE else OutputTarget.PC)
                            },
                        shape = RoundedCornerShape(20.dp),
                        color = if (isPc) A58BlueSoft else A58OrangeSoft,
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (isPc) Icons.Rounded.Computer else Icons.Rounded.Smartphone,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (isPc) "Tocando no PC" else "Tocando no Celular",
                                style = MaterialTheme.typography.labelLarge,
                                color = accent
                            )
                        }
                    }

                    IconButton(
                        onClick = { track?.let(onEditCurrentTrackTags) },
                        enabled = track != null
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Label,
                            contentDescription = "Editar tags de gênero",
                            tint = if (track != null) A58Orange else A58TextSecondary
                        )
                    }
                }
            }

            // Artwork hero
            item(key = "artwork") {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    TrackArtworkTile(
                        seedKey = track?.album?.ifBlank { track.title } ?: "A58",
                        localPath = track?.localPath,
                        size = 220.dp,
                        cornerRadius = 22.dp,
                        isPlaying = state.isPlaying
                    )
                }
            }

            // Title, artist, album, and quick genre tags
            item(key = "meta") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = track?.title ?: "Nenhuma música selecionada",
                        style = MaterialTheme.typography.headlineSmall,
                        color = A58TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (track != null) "${track.artist} • ${track.album}" else "Selecione uma faixa na biblioteca",
                        style = MaterialTheme.typography.bodyMedium,
                        color = A58TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (track != null) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            currentTrackTags.forEach { tag ->
                                Surface(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable { onEditCurrentTrackTags(track) },
                                    color = A58OrangeSoft,
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(1.dp, A58Orange.copy(alpha = 0.45f))
                                ) {
                                    Text(
                                        text = tag,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = A58Orange,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { onEditCurrentTrackTags(track) },
                                color = A58Surface,
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, A58Border)
                            ) {
                                Text(
                                    text = if (currentTrackTags.isEmpty()) "+ Adicionar gênero" else "+ Tag",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = A58TextSecondary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Seek slider
            item(key = "seek") {
                Column {
                    Slider(
                        value = if (duration > 0L) shownPosMs.toFloat().coerceIn(0f, duration.toFloat()) else 0f,
                        onValueChange = {
                            isScrubbing = true
                            scrubMs = it
                        },
                        onValueChangeFinished = {
                            if (duration > 0L) onSeekTo(scrubMs.toLong())
                            isScrubbing = false
                        },
                        valueRange = 0f..duration.coerceAtLeast(1L).toFloat(),
                        enabled = duration > 0L,
                        colors = SliderDefaults.colors(
                            thumbColor = accent,
                            activeTrackColor = accent,
                            inactiveTrackColor = A58Border
                        )
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = formatDurationMs(shownPosMs),
                            style = MaterialTheme.typography.labelMedium,
                            color = A58TextSecondary
                        )
                        Text(
                            text = formatDurationMs(duration),
                            style = MaterialTheme.typography.labelMedium,
                            color = A58TextSecondary
                        )
                    }
                }
            }

            // Main transport controls
            item(key = "transport") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onToggleShuffle, modifier = Modifier.size(44.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
                            contentDescription = "Aleatório",
                            tint = if (state.shuffle) accent else A58TextSecondary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    IconButton(onClick = onPrev, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = "Anterior",
                            tint = A58TextPrimary,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(accent)
                            .clickable(onClick = onTogglePlayPause),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (state.isPlaying) "Pausar" else "Reproduzir",
                            tint = Color.White,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                    IconButton(onClick = onNext, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = "Próxima",
                            tint = A58TextPrimary,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                    IconButton(onClick = onCycleRepeat, modifier = Modifier.size(44.dp)) {
                        val icon = if (state.repeatMode == RepeatMode.ONE) {
                            Icons.Rounded.RepeatOne
                        } else {
                            Icons.Rounded.Repeat
                        }
                        Icon(
                            imageVector = icon,
                            contentDescription = "Repetir",
                            tint = if (state.repeatMode != RepeatMode.OFF) accent else A58TextSecondary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }

            // PC volume slider when outputTarget == PC
            if (isPc) {
                item(key = "pc_volume") {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = A58Surface,
                        border = BorderStroke(1.dp, A58Blue.copy(alpha = 0.45f))
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                        contentDescription = null,
                                        tint = A58Blue,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = "Volume do PC",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = A58TextPrimary
                                    )
                                }
                                Text(
                                    text = "${pcVolDraft.toInt()}%",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = A58Blue
                                )
                            }
                            Slider(
                                value = pcVolDraft,
                                onValueChange = { pcVolDraft = it },
                                onValueChangeFinished = { onSetPcVolume(pcVolDraft.toInt()) },
                                valueRange = 0f..125f,
                                colors = SliderDefaults.colors(
                                    thumbColor = A58Blue,
                                    activeTrackColor = A58Blue,
                                    inactiveTrackColor = A58Border
                                )
                            )
                        }
                    }
                }
            }

            // Queue header + Clear Queue button
            item(key = "queue_header") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    HorizontalDivider(color = A58Border)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Fila de Reprodução (${state.queue.size})",
                                style = MaterialTheme.typography.titleMedium,
                                color = A58TextPrimary
                            )
                        }
                        if (state.queue.isNotEmpty()) {
                            TextButton(
                                onClick = onClearQueue,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteSweep,
                                    contentDescription = "Limpar fila",
                                    tint = A58Danger,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Limpar fila",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = A58Danger
                                )
                            }
                        }
                    }
                    if (state.queue.isNotEmpty()) {
                        Text(
                            text = "Arraste → para remover da fila • Arraste ← para adicionar à playlist",
                            style = MaterialTheme.typography.labelSmall,
                            color = A58TextSecondary
                        )
                    }
                }
            }

            if (state.queue.isEmpty()) {
                item(key = "queue_empty") {
                    Text(
                        text = "A fila está vazia.",
                        style = MaterialTheme.typography.bodySmall,
                        color = A58TextSecondary
                    )
                }
            } else {
                itemsIndexed(state.queue, key = { idx, t -> "${idx}_${t.relPath}" }) { index, itemTrack ->
                    val active = index == state.currentIndex
                    val dismissState = rememberSwipeToDismissBoxState(
                        confirmValueChange = { value ->
                            when (value) {
                                SwipeToDismissBoxValue.StartToEnd -> {
                                    onRemoveFromQueue(index)
                                    true
                                }
                                SwipeToDismissBoxValue.EndToStart -> {
                                    onAddToPlaylist(itemTrack)
                                    false
                                }
                                SwipeToDismissBoxValue.Settled -> false
                            }
                        }
                    )

                    SwipeToDismissBox(
                        state = dismissState,
                        backgroundContent = {
                            val dir = dismissState.dismissDirection
                            val isRemove = dir == SwipeToDismissBoxValue.StartToEnd
                            val isAddPlaylist = dir == SwipeToDismissBoxValue.EndToStart
                            val bgColor = when {
                                isRemove -> A58DangerSoft
                                isAddPlaylist -> A58OrangeSoft
                                else -> Color.Transparent
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(bgColor)
                                    .padding(horizontal = 16.dp),
                                contentAlignment = if (isRemove) Alignment.CenterStart else Alignment.CenterEnd
                            ) {
                                if (isRemove) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Delete,
                                            contentDescription = "Remover da fila",
                                            tint = A58Danger,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = "Remover",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = A58Danger
                                        )
                                    }
                                } else if (isAddPlaylist) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = "Playlist",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = A58Orange
                                        )
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                                            contentDescription = "Adicionar à playlist",
                                            tint = A58Orange,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    ) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onJumpToQueueIndex(index) },
                            color = if (active) accent.copy(alpha = 0.16f) else A58Surface,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, if (active) accent.copy(alpha = 0.55f) else A58Border)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (active) {
                                    Icon(
                                        imageVector = Icons.Rounded.GraphicEq,
                                        contentDescription = "Tocando",
                                        tint = accent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                } else {
                                    Text(
                                        text = "${index + 1}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = A58TextSecondary,
                                        modifier = Modifier.width(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = itemTrack.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (active) accent else A58TextPrimary,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = itemTrack.artist,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = A58TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (itemTrack.durationMs > 0L) {
                                    Text(
                                        text = formatDurationMs(itemTrack.durationMs),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = A58TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Preview(name = "Now Playing (PC Speaker)", showBackground = true, backgroundColor = 0xFF0F1117, heightDp = 820)
@Composable
private fun NowPlayingPcPreview() {
    A58PlayerTheme {
        NowPlayingSheet(
            state = PreviewSamples.playingPcState,
            currentTrackTags = listOf("Rock", "Treino"),
            onCollapse = {},
            onSwitchOutput = {},
            onTogglePlayPause = {},
            onNext = {},
            onPrev = {},
            onSeekTo = {},
            onToggleShuffle = {},
            onCycleRepeat = {},
            onSetPcVolume = {},
            onJumpToQueueIndex = {},
            onRemoveFromQueue = {},
            onClearQueue = {},
            onAddToPlaylist = {},
            onEditCurrentTrackTags = {}
        )
    }
}
