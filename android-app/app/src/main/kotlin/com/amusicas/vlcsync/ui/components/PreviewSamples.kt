package com.amusicas.vlcsync.ui.components

import com.amusicas.vlcsync.data.db.PlaylistEntity
import com.amusicas.vlcsync.data.db.TrackEntity
import com.amusicas.vlcsync.player.OutputTarget
import com.amusicas.vlcsync.player.RepeatMode
import com.amusicas.vlcsync.player.UnifiedPlaybackState

/**
 * Sample data used exclusively by Compose @Preview functions across ui/components and ui/screens.
 */
object PreviewSamples {
    val tracks = listOf(
        TrackEntity(
            relPath = "Synthwave/Midnight Drive.mp3",
            localPath = "/storage/emulated/0/A+Musicas/Synthwave/Midnight Drive.mp3",
            fileName = "Midnight Drive.mp3",
            title = "Midnight Drive",
            artist = "Neon Horizon",
            album = "After Hours",
            folder = "Synthwave",
            durationMs = 234_000L,
            playCount = 42,
            lastPlayedAt = 1_700_000_000_000L
        ),
        TrackEntity(
            relPath = "Rock/Static Pulse.flac",
            localPath = "/storage/emulated/0/A+Musicas/Rock/Static Pulse.flac",
            fileName = "Static Pulse.flac",
            title = "Static Pulse",
            artist = "Glass Canyon",
            album = "Voltage",
            folder = "Rock",
            durationMs = 198_000L,
            playCount = 29,
            lastPlayedAt = 1_700_000_000_000L
        ),
        TrackEntity(
            relPath = "Lo-Fi/Rain On Terminal.mp3",
            localPath = "/storage/emulated/0/A+Musicas/Lo-Fi/Rain On Terminal.mp3",
            fileName = "Rain On Terminal.mp3",
            title = "Rain On Terminal",
            artist = "Kairo Beats",
            album = "Late Compile",
            folder = "Lo-Fi",
            durationMs = 175_000L,
            playCount = 18,
            lastPlayedAt = 1_700_000_000_000L
        ),
        TrackEntity(
            relPath = "Eletrônica/Solar Flare.mp4",
            localPath = "/storage/emulated/0/A+Musicas/Eletrônica/Solar Flare.mp4",
            fileName = "Solar Flare.mp4",
            title = "Solar Flare",
            artist = "A58 Collective",
            album = "Orbit",
            folder = "Eletrônica",
            durationMs = 264_000L,
            playCount = 12,
            lastPlayedAt = 1_700_000_000_000L
        )
    )

    val genres = listOf("Synthwave", "Rock", "Lo-Fi", "Eletrônica", "Foco")

    val playlists = listOf(
        PlaylistEntity(id = 1L, name = "Madrugada", lastPlayedAt = 600L),
        PlaylistEntity(id = 2L, name = "Treino Pesado", lastPlayedAt = 500L),
        PlaylistEntity(id = 3L, name = "Código & Café", lastPlayedAt = 400L),
        PlaylistEntity(id = 4L, name = "Clássicos", lastPlayedAt = 300L),
        PlaylistEntity(id = 5L, name = "Roadtrip", lastPlayedAt = 200L),
        PlaylistEntity(id = 6L, name = "Chill", lastPlayedAt = 100L)
    )

    val playingPhoneState = UnifiedPlaybackState(
        outputTarget = OutputTarget.PHONE,
        isPlaying = true,
        queue = tracks,
        currentIndex = 0,
        positionMs = 82_000L,
        durationMs = 234_000L,
        volume = 100,
        shuffle = true,
        repeatMode = RepeatMode.ALL,
        pcConnected = true,
        pcIp = "192.168.1.42"
    )

    val playingPcState = playingPhoneState.copy(
        outputTarget = OutputTarget.PC,
        currentIndex = 1,
        positionMs = 64_000L,
        durationMs = 198_000L,
        volume = 85,
        repeatMode = RepeatMode.ONE
    )
}
