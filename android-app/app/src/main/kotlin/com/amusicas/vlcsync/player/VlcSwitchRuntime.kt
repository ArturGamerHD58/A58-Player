package com.amusicas.vlcsync.player

import android.content.Context
import com.amusicas.vlcsync.data.FolderSyncManager
import com.amusicas.vlcsync.data.LibraryScanner
import com.amusicas.vlcsync.data.LocalAffinityRecommender
import com.amusicas.vlcsync.data.RecommendationProvider
import com.amusicas.vlcsync.data.TelemetrySink
import com.amusicas.vlcsync.data.db.AppDatabase

/**
 * Shared backend runtime accessed by future Compose UI screens, services, and LanNode.
 */
object VlcSwitchRuntime {
    @Volatile
    private var initialized = false

    lateinit var database: AppDatabase
        private set
    lateinit var libraryScanner: LibraryScanner
        private set
    lateinit var folderSync: FolderSyncManager
        private set
    lateinit var telemetrySink: TelemetrySink
        private set
    lateinit var recommendations: RecommendationProvider
        private set
    lateinit var audioEngine: LibVlcAudioEngine
        private set
    lateinit var router: PlaybackRouter
        private set
    lateinit var mediaSessionController: MediaSessionController
        private set

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val appCtx = context.applicationContext
            database = AppDatabase.getInstance(appCtx)
            libraryScanner = LibraryScanner(database)
            folderSync = FolderSyncManager(appCtx, libraryScanner)
            telemetrySink = TelemetrySink(database)
            recommendations = LocalAffinityRecommender(database)
            audioEngine = LibVlcAudioEngine(appCtx, telemetrySink)
            router = PlaybackRouter(appCtx, audioEngine, telemetrySink)
            mediaSessionController = MediaSessionController(appCtx, router, audioEngine)
            initialized = true
        }
    }
}
