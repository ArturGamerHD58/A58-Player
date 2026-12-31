package com.amusicas.vlcsync.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "tracks")
data class TrackEntity(
    @PrimaryKey val relPath: String,
    val localPath: String,
    val fileName: String,
    val title: String,
    val artist: String = "Desconhecido",
    val album: String = "Sem Álbum",
    val folder: String = "",
    val durationMs: Long = 0L,
    val playCount: Int = 0,
    val lastPlayedAt: Long = 0L
)

@Entity(
    tableName = "track_genres",
    primaryKeys = ["trackRelPath", "genreTag"],
    indices = [Index("genreTag")]
)
data class TrackGenreEntity(
    val trackRelPath: String,
    val genreTag: String
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
    val lastPlayedAt: Long = 0L
)

@Entity(
    tableName = "playlist_tracks",
    primaryKeys = ["playlistId", "trackRelPath"],
    indices = [Index("playlistId"), Index("trackRelPath")]
)
data class PlaylistTrackEntity(
    val playlistId: Long,
    val trackRelPath: String,
    val orderIndex: Int
)

/**
 * Structured telemetry event ready for analytics and future AI playlist/recommendation APIs.
 * eventType: "START" | "PAUSE" | "COMPLETE" | "SKIP" | "SEEK" | "HANDOFF_TO_PC" | "HANDOFF_TO_PHONE"
 */
@Entity(
    tableName = "playback_events",
    indices = [Index("trackRelPath"), Index("timestamp")]
)
data class PlaybackEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val trackRelPath: String,
    val eventType: String,
    val positionMs: Long,
    val durationMs: Long,
    val outputTarget: String, // "PHONE" | "PC"
    val timestamp: Long = System.currentTimeMillis()
)
