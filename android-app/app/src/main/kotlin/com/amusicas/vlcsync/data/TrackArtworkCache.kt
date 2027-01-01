package com.amusicas.vlcsync.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.media.ThumbnailUtils
import android.os.Build
import android.util.LruCache
import android.util.Size
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Collections
import java.util.Locale

/**
 * In-memory LRU cache that extracts VLC-like track previews off the main thread:
 * 1. Embedded album art (ID3/MP4/FLAC/OGG cover) when present.
 * 2. Video frame thumbnail (~3s in, fallback first keyframe) for .mp4/.mkv/.webm clips.
 */
object TrackArtworkCache {
    private const val MAX_ARTWORK_PX = 320

    private val videoExtensions = setOf(
        "mp4", "mkv", "webm", "mov", "avi", "m4v", "3gp", "ts", "flv", "wmv"
    )

    // Keep up to ~12 MiB of decoded thumbnails in memory
    private val cache = object : LruCache<String, Bitmap>(12 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int {
            return (value.byteCount / 1024).coerceAtLeast(1)
        }
    }

    private val missingKeys: MutableSet<String> = Collections.synchronizedSet(HashSet())

    fun getCached(localPath: String?): Bitmap? {
        if (localPath.isNullOrBlank()) return null
        return cache.get(localPath)
    }

    suspend fun load(localPath: String?): Bitmap? {
        if (localPath.isNullOrBlank()) return null
        cache.get(localPath)?.let { return it }
        if (localPath in missingKeys) return null

        return withContext(Dispatchers.IO) {
            cache.get(localPath)?.let { return@withContext it }
            val file = File(localPath)
            if (!file.exists() || !file.isFile) {
                missingKeys.add(localPath)
                return@withContext null
            }

            val bmp = extractArtwork(file)
            if (bmp != null) {
                cache.put(localPath, bmp)
            } else {
                missingKeys.add(localPath)
            }
            bmp
        }
    }

    fun clearMissing(localPath: String) {
        missingKeys.remove(localPath)
    }

    private fun extractArtwork(file: File): Bitmap? {
        val ext = file.extension.lowercase(Locale.ROOT)
        val isVideo = ext in videoExtensions

        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.absolutePath)

            // 1. Embedded cover art (works for mp3, flac, m4a, ogg, and some mp4/mkv)
            val embedded = retriever.embeddedPicture
            if (embedded != null && embedded.isNotEmpty()) {
                decodeSampledBitmap(embedded, MAX_ARTWORK_PX)?.let { return it }
            }

            // 2. Video frame preview (just like VLC)
            if (isVideo) {
                val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 0L
                val sampleUs = when {
                    durationMs > 8_000L -> 4_000_000L
                    durationMs > 2_000L -> (durationMs / 3L) * 1000L
                    else -> 0L
                }

                val frame = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    retriever.getScaledFrameAtTime(
                        sampleUs,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        MAX_ARTWORK_PX,
                        MAX_ARTWORK_PX
                    ) ?: retriever.getScaledFrameAtTime(
                        -1L,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        MAX_ARTWORK_PX,
                        MAX_ARTWORK_PX
                    )
                } else {
                    retriever.getFrameAtTime(sampleUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?: retriever.getFrameAtTime(-1L)
                }
                if (frame != null) {
                    return downscaleIfNeeded(frame, MAX_ARTWORK_PX)
                }
            }
        } catch (_: Exception) {
            // Fall through to ThumbnailUtils fallback for tricky video containers
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }

        if (isVideo && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return try {
                ThumbnailUtils.createVideoThumbnail(file, Size(MAX_ARTWORK_PX, MAX_ARTWORK_PX), null)
            } catch (_: Exception) {
                null
            }
        }
        return null
    }

    private fun decodeSampledBitmap(bytes: ByteArray, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while (bounds.outWidth / sample > maxDim * 2 || bounds.outHeight / sample > maxDim * 2) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
        return downscaleIfNeeded(raw, maxDim)
    }

    private fun downscaleIfNeeded(src: Bitmap, maxDim: Int): Bitmap {
        val w = src.width
        val h = src.height
        val largest = maxOf(w, h)
        if (largest <= maxDim) return src
        val ratio = maxDim.toFloat() / largest.toFloat()
        val targetW = (w * ratio).toInt().coerceAtLeast(1)
        val targetH = (h * ratio).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(src, targetW, targetH, true)
        if (scaled != src) {
            src.recycle()
        }
        return scaled
    }
}
