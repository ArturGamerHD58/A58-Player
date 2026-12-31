package com.amusicas.vlcsync.data

import com.amusicas.vlcsync.data.db.AppDatabase
import com.amusicas.vlcsync.data.db.TrackEntity

/**
 * Pluggable recommendation contract.
 * Start with [LocalAffinityRecommender] and swap/combine with an AI API later.
 */
interface RecommendationProvider {
    suspend fun getRecommendations(limit: Int = 12): List<TrackEntity>
}

class LocalAffinityRecommender(private val db: AppDatabase) : RecommendationProvider {
    override suspend fun getRecommendations(limit: Int): List<TrackEntity> {
        val topGenres = db.telemetryDao().getTopGenres(5)
        val seen = linkedSetOf<String>()
        val result = mutableListOf<TrackEntity>()

        for (g in topGenres) {
            val candidates = db.trackDao().getTracksByGenre(g.genreTag)
                .sortedWith(compareBy<TrackEntity> { it.playCount }.thenBy { it.lastPlayedAt })
            for (t in candidates) {
                if (seen.add(t.relPath)) {
                    result.add(t)
                    if (result.size >= limit) return result
                }
            }
        }

        if (result.size < limit) {
            val fallback = db.trackDao().getAll()
                .sortedWith(compareBy<TrackEntity> { it.playCount }.thenBy { it.lastPlayedAt })
            for (t in fallback) {
                if (seen.add(t.relPath)) {
                    result.add(t)
                    if (result.size >= limit) return result
                }
            }
        }
        return result
    }
}
