package com.amusicas.vlcsync.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TrackDao {
    @Query("SELECT * FROM tracks ORDER BY title COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks ORDER BY title COLLATE NOCASE ASC")
    suspend fun getAll(): List<TrackEntity>

    @Query("SELECT * FROM tracks WHERE relPath = :relPath LIMIT 1")
    suspend fun getByRelPath(relPath: String): TrackEntity?

    @Query("SELECT * FROM tracks WHERE playCount > 0 ORDER BY playCount DESC, lastPlayedAt DESC LIMIT :limit")
    fun observeMostPlayed(limit: Int = 20): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE title LIKE '%' || :q || '%' OR artist LIKE '%' || :q || '%' OR album LIKE '%' || :q || '%' OR fileName LIKE '%' || :q || '%' ORDER BY title COLLATE NOCASE ASC")
    suspend fun search(q: String): List<TrackEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(tracks: List<TrackEntity>)

    @Query("UPDATE tracks SET localPath = :localPath, fileName = :fileName, title = :title, artist = :artist, album = :album, folder = :folder, durationMs = :durationMs WHERE relPath = :relPath")
    suspend fun updateMetadata(
        relPath: String,
        localPath: String,
        fileName: String,
        title: String,
        artist: String,
        album: String,
        folder: String,
        durationMs: Long
    )

    @Query("UPDATE tracks SET playCount = playCount + 1, lastPlayedAt = :now WHERE relPath = :relPath")
    suspend fun recordPlay(relPath: String, now: Long = System.currentTimeMillis())

    @Query("SELECT relPath FROM tracks")
    suspend fun getAllRelPaths(): List<String>

    @Query("DELETE FROM tracks WHERE relPath IN (:relPaths)")
    suspend fun deleteByRelPaths(relPaths: List<String>)

    // Genre tags
    @Query("SELECT DISTINCT genreTag FROM track_genres ORDER BY genreTag COLLATE NOCASE ASC")
    fun observeAllGenres(): Flow<List<String>>

    @Query("SELECT genreTag FROM track_genres WHERE trackRelPath = :relPath ORDER BY genreTag COLLATE NOCASE ASC")
    suspend fun getGenresForTrack(relPath: String): List<String>

    @Query("SELECT t.* FROM tracks t INNER JOIN track_genres g ON t.relPath = g.trackRelPath WHERE g.genreTag = :genreTag ORDER BY t.title COLLATE NOCASE ASC")
    suspend fun getTracksByGenre(genreTag: String): List<TrackEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addGenreTag(tag: TrackGenreEntity)

    @Query("DELETE FROM track_genres WHERE trackRelPath = :relPath AND genreTag = :genreTag")
    suspend fun removeGenreTag(relPath: String, genreTag: String)
}

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlists ORDER BY lastPlayedAt DESC, createdAt DESC")
    fun observeAll(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlists ORDER BY lastPlayedAt DESC, createdAt DESC LIMIT :limit")
    fun observeRecent(limit: Int = 6): Flow<List<PlaylistEntity>>

    @Insert
    suspend fun create(playlist: PlaylistEntity): Long

    @Query("UPDATE playlists SET name = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String)

    @Query("UPDATE playlists SET lastPlayedAt = :now WHERE id = :id")
    suspend fun markPlayed(id: Long, now: Long = System.currentTimeMillis())

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun delete(id: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putTrack(entry: PlaylistTrackEntity)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId AND trackRelPath = :trackRelPath")
    suspend fun removeTrack(playlistId: Long, trackRelPath: String)

    @Query("SELECT t.* FROM tracks t INNER JOIN playlist_tracks pt ON t.relPath = pt.trackRelPath WHERE pt.playlistId = :playlistId ORDER BY pt.orderIndex ASC")
    suspend fun getTracksForPlaylist(playlistId: Long): List<TrackEntity>
}

@Dao
interface TelemetryDao {
    @Insert
    suspend fun insert(event: PlaybackEventEntity)

    @Query("SELECT * FROM playback_events ORDER BY timestamp DESC LIMIT :limit")
    suspend fun getRecent(limit: Int = 500): List<PlaybackEventEntity>

    @Query("SELECT g.genreTag, COUNT(*) AS cnt FROM playback_events e INNER JOIN track_genres g ON e.trackRelPath = g.trackRelPath WHERE e.eventType IN ('START','COMPLETE') GROUP BY g.genreTag ORDER BY cnt DESC LIMIT :limit")
    suspend fun getTopGenres(limit: Int = 5): List<GenreCount>

    data class GenreCount(
        val genreTag: String,
        val cnt: Int
    )
}
