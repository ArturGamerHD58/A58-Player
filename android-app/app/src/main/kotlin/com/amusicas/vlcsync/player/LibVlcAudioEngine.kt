package com.amusicas.vlcsync.player

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.amusicas.vlcsync.data.TelemetrySink
import com.amusicas.vlcsync.data.db.TrackEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import java.io.File

enum class OutputTarget {
    PHONE,
    PC
}

enum class RepeatMode {
    OFF,
    ALL,
    ONE
}

data class UnifiedPlaybackState(
    val outputTarget: OutputTarget = OutputTarget.PHONE,
    val isPlaying: Boolean = false,
    val queue: List<TrackEntity> = emptyList(),
    val currentIndex: Int = 0,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val volume: Int = 100,
    val shuffle: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val pcConnected: Boolean = false,
    val pcIp: String = "",
    val errorMessage: String? = null
) {
    val currentTrack: TrackEntity?
        get() = queue.getOrNull(currentIndex)
}

/**
 * Embedded LibVLC engine forced strictly into audio-only mode (--no-video).
 * Never opens a video surface, even for .mp4 / .mkv / .webm files.
 */
class LibVlcAudioEngine(
    context: Context,
    private val telemetry: TelemetrySink
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val playerLock = Any()
    private var libVlc: LibVLC? = null
    private var mediaPlayer: MediaPlayer? = null

    private val _state = MutableStateFlow(UnifiedPlaybackState(outputTarget = OutputTarget.PHONE))
    val state: StateFlow<UnifiedPlaybackState> = _state.asStateFlow()

    private fun ensurePlayer(): MediaPlayer = synchronized(playerLock) {
        val existing = mediaPlayer
        if (existing != null) return existing

        val options = arrayListOf(
            "--no-video",
            "--no-sub-autodetect-file",
            "--aout=opensles"
        )
        val vlc = LibVLC(appContext, options)
        val mp = MediaPlayer(vlc)
        mp.setEventListener { event ->
            when (event.type) {
                MediaPlayer.Event.Playing -> {
                    _state.value = _state.value.copy(isPlaying = true, errorMessage = null)
                }
                MediaPlayer.Event.Paused -> {
                    _state.value = _state.value.copy(isPlaying = false)
                }
                MediaPlayer.Event.Stopped -> {
                    _state.value = _state.value.copy(isPlaying = false)
                }
                MediaPlayer.Event.TimeChanged -> {
                    val dur = mp.length.coerceAtLeast(0L)
                    _state.value = _state.value.copy(
                        positionMs = event.timeChanged.coerceAtLeast(0L),
                        durationMs = if (dur > 0L) dur else _state.value.durationMs
                    )
                }
                MediaPlayer.Event.LengthChanged -> {
                    _state.value = _state.value.copy(durationMs = event.lengthChanged.coerceAtLeast(0L))
                }
                MediaPlayer.Event.EndReached -> {
                    val cur = _state.value.currentTrack
                    if (cur != null) {
                        telemetry.record(cur.relPath, "COMPLETE", _state.value.durationMs, _state.value.durationMs, "PHONE")
                    }
                    // NEVER call MediaPlayer methods synchronously inside LibVLC's native event thread (causes deadlock/crash)
                    mainHandler.post { handleTrackEnded() }
                }
                MediaPlayer.Event.EncounteredError -> {
                    _state.value = _state.value.copy(
                        isPlaying = false,
                        errorMessage = "Erro ao reproduzir faixa local"
                    )
                }
            }
        }
        libVlc = vlc
        mediaPlayer = mp
        mp
    }

    fun playQueue(tracks: List<TrackEntity>, startIndex: Int = 0, startPosMs: Long = 0L) {
        if (tracks.isEmpty()) return
        val safeIdx = startIndex.coerceIn(0, tracks.lastIndex)
        _state.value = _state.value.copy(
            queue = tracks,
            currentIndex = safeIdx,
            positionMs = startPosMs.coerceAtLeast(0L),
            errorMessage = null
        )
        startCurrentTrack(startPosMs)
    }

    private fun startCurrentTrack(startPosMs: Long = 0L) {
        val track = _state.value.currentTrack ?: return
        val file = File(track.localPath)
        if (!file.exists()) {
            _state.value = _state.value.copy(isPlaying = false, errorMessage = "Arquivo não encontrado: ${track.fileName}")
            return
        }

        val mp = ensurePlayer()
        val vlc = libVlc ?: return
        // Use direct path constructor so literal '+' and accented characters are never mangled
        val media = Media(vlc, file.absolutePath).apply {
            addOption(":no-video")
            if (startPosMs > 0L) {
                addOption(":start-time=${startPosMs / 1000L}")
            }
        }
        mp.media = media
        media.release()
        mp.play()

        telemetry.record(track.relPath, "START", startPosMs, track.durationMs, "PHONE")
    }

    fun togglePlayPause() {
        val mp = mediaPlayer ?: run {
            if (_state.value.queue.isNotEmpty()) startCurrentTrack(_state.value.positionMs)
            return
        }
        if (mp.isPlaying) {
            mp.pause()
            _state.value.currentTrack?.let {
                telemetry.record(it.relPath, "PAUSE", _state.value.positionMs, _state.value.durationMs, "PHONE")
            }
        } else {
            mp.play()
        }
    }

    fun pause() {
        mediaPlayer?.takeIf { it.isPlaying }?.pause()
    }

    fun stop() {
        mediaPlayer?.stop()
        _state.value = _state.value.copy(isPlaying = false)
    }

    fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceAtLeast(0L)
        mediaPlayer?.time = clamped
        _state.value = _state.value.copy(positionMs = clamped)
        _state.value.currentTrack?.let {
            telemetry.record(it.relPath, "SEEK", clamped, _state.value.durationMs, "PHONE")
        }
    }

    fun next(fromUser: Boolean = true) {
        val s = _state.value
        if (s.queue.isEmpty()) return
        if (fromUser) {
            s.currentTrack?.let {
                telemetry.record(it.relPath, "SKIP", s.positionMs, s.durationMs, "PHONE")
            }
        }
        val nextIdx = when {
            s.shuffle && s.queue.size > 1 -> (s.queue.indices - s.currentIndex).random()
            s.currentIndex + 1 < s.queue.size -> s.currentIndex + 1
            s.repeatMode == RepeatMode.ALL -> 0
            else -> return
        }
        _state.value = s.copy(currentIndex = nextIdx, positionMs = 0L)
        startCurrentTrack(0L)
    }

    fun prev() {
        val s = _state.value
        if (s.queue.isEmpty()) return
        if (s.positionMs > 3000L) {
            seekTo(0L)
            return
        }
        val prevIdx = if (s.currentIndex > 0) s.currentIndex - 1 else if (s.repeatMode == RepeatMode.ALL) s.queue.lastIndex else 0
        _state.value = s.copy(currentIndex = prevIdx, positionMs = 0L)
        startCurrentTrack(0L)
    }

    fun jumpToIndex(index: Int) {
        val s = _state.value
        if (index !in s.queue.indices) return
        _state.value = s.copy(currentIndex = index, positionMs = 0L)
        startCurrentTrack(0L)
    }

    fun removeFromQueue(index: Int) {
        val s = _state.value
        if (index !in s.queue.indices) return
        val newQueue = s.queue.toMutableList().apply { removeAt(index) }
        if (newQueue.isEmpty()) {
            clearQueue()
            return
        }
        when {
            index < s.currentIndex -> {
                _state.value = s.copy(
                    queue = newQueue,
                    currentIndex = s.currentIndex - 1
                )
            }
            index == s.currentIndex -> {
                val nextIdx = index.coerceAtMost(newQueue.lastIndex)
                val wasPlaying = s.isPlaying
                _state.value = s.copy(
                    queue = newQueue,
                    currentIndex = nextIdx,
                    positionMs = 0L
                )
                if (wasPlaying) {
                    startCurrentTrack(0L)
                } else {
                    mediaPlayer?.stop()
                }
            }
            else -> {
                _state.value = s.copy(queue = newQueue)
            }
        }
    }

    fun clearQueue() {
        mediaPlayer?.stop()
        _state.value = _state.value.copy(
            isPlaying = false,
            queue = emptyList(),
            currentIndex = 0,
            positionMs = 0L,
            durationMs = 0L,
            errorMessage = null
        )
    }

    fun setShuffle(enabled: Boolean) {
        _state.value = _state.value.copy(shuffle = enabled)
    }

    fun setRepeatMode(mode: RepeatMode) {
        _state.value = _state.value.copy(repeatMode = mode)
    }

    private fun handleTrackEnded() {
        val s = _state.value
        if (s.queue.isEmpty()) return
        if (s.repeatMode == RepeatMode.ONE) {
            startCurrentTrack(0L)
        } else {
            next(fromUser = false)
        }
    }

    fun release() = synchronized(playerLock) {
        try {
            mediaPlayer?.setEventListener(null)
            mediaPlayer?.stop()
            mediaPlayer?.release()
            libVlc?.release()
        } catch (_: Exception) {}
        mediaPlayer = null
        libVlc = null
    }
}
