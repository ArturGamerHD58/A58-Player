package com.amusicas.vlcsync.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.amusicas.vlcsync.data.db.PlaylistEntity
import com.amusicas.vlcsync.player.OutputTarget
import com.amusicas.vlcsync.ui.theme.A58Background
import com.amusicas.vlcsync.ui.theme.A58Blue
import com.amusicas.vlcsync.ui.theme.A58BlueSoft
import com.amusicas.vlcsync.ui.theme.A58Border
import com.amusicas.vlcsync.ui.theme.A58Orange
import com.amusicas.vlcsync.ui.theme.A58OrangeSoft
import com.amusicas.vlcsync.ui.theme.A58PlayerTheme
import com.amusicas.vlcsync.ui.theme.A58Surface
import com.amusicas.vlcsync.ui.theme.A58SurfaceDim
import com.amusicas.vlcsync.ui.theme.A58SurfaceElevated
import com.amusicas.vlcsync.ui.theme.A58TextPrimary
import com.amusicas.vlcsync.ui.theme.A58TextSecondary
import com.amusicas.vlcsync.ui.theme.A58Tokens

/**
 * Top bar:
 * Always shows main A58 Logo + "A58 Player" title on top-left (tap to open/close the side rail).
 */
@Composable
fun A58TopBar(
    outputTarget: OutputTarget,
    isScanning: Boolean,
    onLogoClick: () -> Unit,
    onOutputBadgeClick: () -> Unit,
    onRescanClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = A58Background
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .height(A58Tokens.TopBarHeight)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onLogoClick)
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    A58LogoMark(size = 36.dp)
                    Column {
                        Text(
                            text = "A58 Player",
                            style = MaterialTheme.typography.titleLarge,
                            color = A58TextPrimary
                        )
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                // Quick output badge reflecting active PHONE / PC speaker
                val isPc = outputTarget == OutputTarget.PC
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .clickable(onClick = onOutputBadgeClick),
                    shape = RoundedCornerShape(20.dp),
                    color = if (isPc) A58BlueSoft else A58OrangeSoft,
                    border = BorderStroke(
                        1.dp,
                        if (isPc) A58Blue.copy(alpha = 0.5f) else A58Orange.copy(alpha = 0.45f)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = if (isPc) Icons.Rounded.Computer else Icons.Rounded.Smartphone,
                            contentDescription = null,
                            tint = if (isPc) A58Blue else A58Orange,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = if (isPc) "PC" else "Celular",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isPc) A58Blue else A58Orange,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                IconButton(
                    onClick = onRescanClick,
                    enabled = !isScanning,
                    modifier = Modifier.size(36.dp)
                ) {
                    if (isScanning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = A58Orange,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Escanear biblioteca",
                            tint = A58TextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
            HorizontalDivider(color = A58Border.copy(alpha = 0.6f), thickness = 1.dp)
        }
    }
}

/**
 * Compact vertical left side rail showing the 6 most recently played playlists.
 */
@Composable
fun A58SideRail(
    recentPlaylists: List<PlaylistEntity>,
    onSettingsClick: () -> Unit,
    onPlaylistClick: (PlaylistEntity) -> Unit,
    onCreatePlaylistClick: () -> Unit,
    onCloseClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .width(A58Tokens.SideRailWidth)
            .fillMaxHeight(),
        color = A58SurfaceDim,
        border = BorderStroke(1.dp, A58Border)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = 10.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onSettingsClick),
                shape = CircleShape,
                color = A58Surface,
                border = BorderStroke(1.dp, A58Border)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "Configurações",
                        tint = A58Orange,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(
                color = A58Border,
                thickness = 1.dp,
                modifier = Modifier.padding(horizontal = 14.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "RECENTES",
                style = MaterialTheme.typography.labelSmall,
                color = A58TextSecondary,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(10.dp))

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                items(recentPlaylists.take(6), key = { it.id }) { playlist ->
                    SideRailPlaylistItem(
                        playlist = playlist,
                        onClick = { onPlaylistClick(playlist) }
                    )
                }

                if (recentPlaylists.size < 6) {
                    item(key = "create_playlist_shortcut") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(onClick = onCreatePlaylistClick)
                                .padding(vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(A58Surface)
                                    .border(1.dp, A58Border, RoundedCornerShape(12.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = "Nova playlist",
                                    tint = A58TextSecondary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Nova",
                                style = MaterialTheme.typography.labelSmall,
                                color = A58TextSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            HorizontalDivider(
                color = A58Border,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
            )
            IconButton(
                onClick = onCloseClick,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ChevronLeft,
                    contentDescription = "Recolher aba lateral",
                    tint = A58TextSecondary
                )
            }
        }
    }
}

@Composable
private fun SideRailPlaylistItem(
    playlist: PlaylistEntity,
    onClick: () -> Unit
) {
    val accent = accentColorForKey(playlist.name)
    val initials = remember(playlist.name) {
        playlist.name.trim()
            .split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercaseChar().toString() }
            .ifBlank { "PL" }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(
                    Brush.linearGradient(
                        colors = listOf(accent.copy(alpha = 0.38f), A58SurfaceElevated)
                    )
                )
                .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (initials.length <= 2) {
                Text(
                    text = initials,
                    style = MaterialTheme.typography.titleMedium,
                    color = A58TextPrimary,
                    fontWeight = FontWeight.Bold
                )
            } else {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = playlist.name,
            style = MaterialTheme.typography.labelSmall,
            color = A58TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/**
 * Wraps the main content area to support:
 * - Left-edge drag (left -> right) to open the vertical side rail
 * - Right -> left drag or outside scrim tap to close the rail
 */
@Composable
fun SideRailContentHost(
    isRailOpen: Boolean,
    recentPlaylists: List<PlaylistEntity>,
    onOpenRail: () -> Unit,
    onCloseRail: () -> Unit,
    onSettingsClick: () -> Unit,
    onPlaylistClick: (PlaylistEntity) -> Unit,
    onCreatePlaylistClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    var dragAccumulated by remember { mutableFloatStateOf(0f) }

    Box(modifier = modifier.fillMaxSize()) {
        content()

        // Left-edge swipe hotspot to open rail by dragging left-to-right
        if (!isRailOpen) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(24.dp)
                    .fillMaxHeight()
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onDragStart = { dragAccumulated = 0f },
                            onHorizontalDrag = { _, dragAmount ->
                                dragAccumulated += dragAmount
                                if (dragAccumulated > 36f) {
                                    onOpenRail()
                                    dragAccumulated = 0f
                                }
                            }
                        )
                    }
            )
        }

        // Scrim when rail is open
        AnimatedVisibility(
            visible = isRailOpen,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .clickable(onClick = onCloseRail)
            )
        }

        // Animated compact left vertical rail
        AnimatedVisibility(
            visible = isRailOpen,
            enter = slideInHorizontally(initialOffsetX = { -it }),
            exit = slideOutHorizontally(targetOffsetX = { -it })
        ) {
            A58SideRail(
                recentPlaylists = recentPlaylists,
                onSettingsClick = {
                    onCloseRail()
                    onSettingsClick()
                },
                onPlaylistClick = {
                    onPlaylistClick(it)
                    onCloseRail()
                },
                onCreatePlaylistClick = {
                    onCloseRail()
                    onCreatePlaylistClick()
                },
                onCloseClick = onCloseRail,
                modifier = Modifier.pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragStart = { dragAccumulated = 0f },
                        onHorizontalDrag = { _, dragAmount ->
                            dragAccumulated += dragAmount
                            if (dragAccumulated < -36f) {
                                onCloseRail()
                                dragAccumulated = 0f
                            }
                        }
                    )
                }
            )
        }
    }
}

@Preview(name = "Top Bar Closed", showBackground = true, backgroundColor = 0xFF0F1117)
@Composable
private fun A58TopBarClosedPreview() {
    A58PlayerTheme {
        A58TopBar(
            outputTarget = OutputTarget.PHONE,
            isScanning = false,
            onLogoClick = {},
            onOutputBadgeClick = {},
            onRescanClick = {}
        )
    }
}

@Preview(name = "Top Bar + Open Side Rail", showBackground = true, backgroundColor = 0xFF0F1117, heightDp = 520, widthDp = 360)
@Composable
private fun A58TopBarAndSideRailOpenPreview() {
    A58PlayerTheme {
        Column(modifier = Modifier.background(A58Background).fillMaxSize()) {
            A58TopBar(
                outputTarget = OutputTarget.PC,
                isScanning = false,
                onLogoClick = {},
                onOutputBadgeClick = {},
                onRescanClick = {}
            )
            SideRailContentHost(
                isRailOpen = true,
                recentPlaylists = PreviewSamples.playlists,
                onOpenRail = {},
                onCloseRail = {},
                onSettingsClick = {},
                onPlaylistClick = {},
                onCreatePlaylistClick = {},
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier.fillMaxSize().background(A58Background),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Conteúdo Principal", color = A58TextSecondary)
                }
            }
        }
    }
}
