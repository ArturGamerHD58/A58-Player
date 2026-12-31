package com.amusicas.vlcsync.data

import android.media.MediaMetadataRetriever
import com.amusicas.vlcsync.AndroidResolver
import com.amusicas.vlcsync.data.db.AppDatabase
import com.amusicas.vlcsync.data.db.TrackEntity
import com.amusicas.vlcsync.data.db.TrackGenreEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Scans the mirrored music folder (preserving literal '+' and accents like "A + Músicas"),
 * extracts basic ID3/MP4 metadata, and populates Room + initial genre tags.
 */
class LibraryScanner(private val db: AppDatabase) {

    suspend fun scan(musicRootPath: String): Int = withContext(Dispatchers.IO) {
        val root = File(musicRootPath)
        if (!root.exists() || !root.isDirectory) return@withContext 0

        val foundFiles = mutableListOf<File>()
        walkMediaFiles(root, foundFiles)
        if (foundFiles.isEmpty()) return@withContext 0

        val rootAbs = root.absolutePath.replace('\\', '/').trimEnd('/')
        val activeRelPaths = mutableListOf<String>()
        val toInsert = mutableListOf<TrackEntity>()
        val trackDao = db.trackDao()

        val retriever = MediaMetadataRetriever()
        try {
            for (file in foundFiles) {
                val fullPath = file.absolutePath.replace('\\', '/')
                val relPath = if (fullPath.startsWith("$rootAbs/", ignoreCase = true)) {
                    fullPath.substring(rootAbs.length + 1)
                } else {
                    file.name
                }
                val folder = relPath.substringBeforeLast('/', "")
                val name = file.name
                val fallbackTitle = name.substringBeforeLast('.', name)

                var title = fallbackTitle
                var artist = "Desconhecido"
                var album = "Sem Álbum"
                var durationMs = 0L
                var metaGenre: String? = null

                try {
                    retriever.setDataSource(file.absolutePath)
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                        ?.takeIf { it.isNotBlank() }?.let { title = it.trim() }
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                        ?.takeIf { it.isNotBlank() }?.let { artist = it.trim() }
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                        ?.takeIf { it.isNotBlank() }?.let { album = it.trim() }
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                        ?.toLongOrNull()?.let { durationMs = it }
                    metaGenre = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE)
                        ?.trim()?.takeIf { it.isNotBlank() }
                } catch (_: Exception) {
                    // Keep filename-based fallback metadata
                }

                activeRelPaths.add(relPath)
                val existing = trackDao.getByRelPath(relPath)
                if (existing == null) {
                    toInsert.add(
                        TrackEntity(
                            relPath = relPath,
                            localPath = file.absolutePath,
                            fileName = name,
                            title = title,
                            artist = artist,
                            album = album,
                            folder = folder,
                            durationMs = durationMs
                        )
                    )
                } else {
                    trackDao.updateMetadata(
                        relPath = relPath,
                        localPath = file.absolutePath,
                        fileName = name,
                        title = title,
                        artist = artist,
                        album = album,
                        folder = folder,
                        durationMs = durationMs
                    )
                }

                if (metaGenre != null) {
                    trackDao.addGenreTag(TrackGenreEntity(relPath, metaGenre))
                }
            }
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {}
        }

        if (toInsert.isNotEmpty()) {
            trackDao.insertIgnore(toInsert)
        }
        val activeSet = activeRelPaths.toHashSet()
        val stale = trackDao.getAllRelPaths().filterNot { it in activeSet }
        if (stale.isNotEmpty()) {
            // Chunk deletes to stay well below SQLite's 999 bind-parameter limit
            stale.chunked(400).forEach { batch ->
                trackDao.deleteByRelPaths(batch)
            }
        }
        activeRelPaths.size
    }

    private fun walkMediaFiles(dir: File, out: MutableList<File>) {
        val list = dir.listFiles() ?: return
        for (f in list) {
            if (f.name.startsWith(".")) continue
            if (f.isDirectory) {
                walkMediaFiles(f, out)
            } else if (AndroidResolver.isMediaFile(f.name)) {
                out.add(f)
            }
        }
    }
}
