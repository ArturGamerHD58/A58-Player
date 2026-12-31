package com.amusicas.vlcsync.data

import com.amusicas.vlcsync.data.db.AppDatabase
import com.amusicas.vlcsync.data.db.PlaybackEventEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Records playback telemetry locally into Room.
 * Later this can also forward events to an external analytics or AI API.
 */
class TelemetrySink(private val db: AppDatabase) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun record(
        trackRelPath: String,
        eventType: String,
        positionMs: Long,
        durationMs: Long,
        outputTarget: String
    ) {
        if (trackRelPath.isBlank()) return
        scope.launch {
            if (eventType == "START") {
                db.trackDao().recordPlay(trackRelPath)
            }
            db.telemetryDao().insert(
                PlaybackEventEntity(
                    trackRelPath = trackRelPath,
                    eventType = eventType,
                    positionMs = positionMs,
                    durationMs = durationMs,
                    outputTarget = outputTarget
                )
            )
        }
    }
}
