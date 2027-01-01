package com.amusicas.vlcsync.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.amusicas.vlcsync.player.OutputTarget
import com.amusicas.vlcsync.player.RepeatMode
import com.amusicas.vlcsync.player.UnifiedPlaybackState
import com.amusicas.vlcsync.ui.theme.A58Background
import com.amusicas.vlcsync.ui.theme.A58Blue
import com.amusicas.vlcsync.ui.theme.A58BlueSoft
import com.amusicas.vlcsync.ui.theme.A58Border
import com.amusicas.vlcsync.ui.theme.A58Orange
import com.amusicas.vlcsync.ui.theme.A58OrangeSoft
import com.amusicas.vlcsync.ui.theme.A58PlayerTheme
import com.amusicas.vlcsync.ui.theme.A58Surface
import com.amusicas.vlcsync.ui.theme.A58TextPrimary
import com.amusicas.vlcsync.ui.theme.A58TextSecondary

fun nextRepeatMode(current: RepeatMode): RepeatMode = when (current) {
    RepeatMode.OFF -> RepeatMode.ALL
    RepeatMode.ALL -> RepeatMode.ONE
    RepeatMode.ONE -> RepeatMode.OFF
}

@Composable
fun MiniPlayerBar(
    state: UnifiedPlaybackState,
    onExpand: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    modifier: Modifier = Modifier
) {
    val track = state.currentTrack
    val isPc = state.outputTarget == OutputTarget.PC
    val accent = if (isPc) A58Blue else A58Orange
    val duration = state.durationMs.coerceAtLeast(track?.durationMs ?: 0L)

    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPosition by remember { mutableFloatStateOf(0f) }
    val shownPosMs = if (isScrubbing) scrubPosition.toLong() else state.positionMs.coerceIn(0L, duration.coerceAtLeast(1L))

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        shape = RoundedCornerShape(14.dp),
        color = A58Surface,
        border = BorderStroke(1.dp, if (isPc) A58Blue.copy(alpha = 0.45f) else A58Border)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            // Top row: artwork + title/artist + output target pill + expand button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onExpand),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TrackArtworkTile(
                    seedKey = track?.album?.ifBlank { track.title } ?: "A58",
                    localPath = track?.localPath,
                    size = 40.dp,
                    cornerRadius = 9.dp,
                    isPlaying = state.isPlaying
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track?.title ?: "Nada tocando",
                        style = MaterialTheme.typography.titleMedium,
                        color = A58TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = track?.artist ?: "Escolha uma música para começar",
                        style = MaterialTheme.typography.bodySmall,
                        color = A58TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isPc) A58BlueSoft else A58OrangeSoft
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = if (isPc) Icons.Rounded.Computer else Icons.Rounded.Smartphone,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = if (isPc) "PC" else "Celular",
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowUp,
                    contentDescription = "Expandir player",
                    tint = A58TextSecondary,
                    modifier = Modifier
                        .padding(start = 4.dp)
                        .size(20.dp)
                )
            }

            // Interactive seek bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = formatDurationMs(shownPosMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = A58TextSecondary
                )
                Slider(
                    value = if (duration > 0L) shownPosMs.toFloat().coerceIn(0f, duration.toFloat()) else 0f,
                    onValueChange = {
                        isScrubbing = true
                        scrubPosition = it
                    },
                    onValueChangeFinished = {
                        if (duration > 0L) {
                            onSeekTo(scrubPosition.toLong())
                        }
                        isScrubbing = false
                    },
                    valueRange = 0f..duration.coerceAtLeast(1L).toFloat(),
                    enabled = duration > 0L,
                    modifier = Modifier
                        .weight(1f)
                        .height(24.dp),
                    colors = SliderDefaults.colors(
                        thumbColor = accent,
                        activeTrackColor = accent,
                        inactiveTrackColor = A58Border
                    )
                )
                Text(
                    text = formatDurationMs(duration),
                    style = MaterialTheme.typography.labelSmall,
                    color = A58TextSecondary
                )
            }

            // Full transport row: Shuffle, Prev, Play/Pause, Next, Repeat
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onToggleShuffle, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Shuffle,
                        contentDescription = "Aleatório",
                        tint = if (state.shuffle) accent else A58TextSecondary,
                        modifier = Modifier.size(19.dp)
                    )
                }
                IconButton(onClick = onPrev, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = "Anterior",
                        tint = A58TextPrimary,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(accent)
                        .clickable(onClick = onTogglePlayPause),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (state.isPlaying) "Pausar" else "Reproduzir",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
                IconButton(onClick = onNext, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Próxima",
                        tint = A58TextPrimary,
                        modifier = Modifier.size(24.dp)
                    )
                }
                IconButton(onClick = onCycleRepeat, modifier = Modifier.size(36.dp)) {
                    val repeatIcon = if (state.repeatMode == RepeatMode.ONE) {
                        Icons.Rounded.RepeatOne
                    } else {
                        Icons.Rounded.Repeat
                    }
                    Icon(
                        imageVector = repeatIcon,
                        contentDescription = "Repetir",
                        tint = if (state.repeatMode != RepeatMode.OFF) accent else A58TextSecondary,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }
}

@Preview(name = "Mini Player (Phone)", showBackground = true, backgroundColor = 0xFF0F1117)
@Composable
private fun MiniPlayerPhonePreview() {
    A58PlayerTheme {
        Box(modifier = Modifier.background(A58Background).padding(vertical = 8.dp)) {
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
        }
    }
}

@Preview(name = "Mini Player (PC Speaker)", showBackground = true, backgroundColor = 0xFF0F1117)
@Composable
private fun MiniPlayerPcPreview() {
    A58PlayerTheme {
        Box(modifier = Modifier.background(A58Background).padding(vertical = 8.dp)) {
            MiniPlayerBar(
                state = PreviewSamples.playingPcState,
                onExpand = {},
                onTogglePlayPause = {},
                onNext = {},
                onPrev = {},
                onSeekTo = {},
                onToggleShuffle = {},
                onCycleRepeat = {}
            )
        }
    }
}
