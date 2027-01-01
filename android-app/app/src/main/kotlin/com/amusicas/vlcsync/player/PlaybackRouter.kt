package com.amusicas.vlcsync.player

import android.content.Context
import com.amusicas.vlcsync.AndroidResolver
import com.amusicas.vlcsync.Prefs
import com.amusicas.vlcsync.data.TelemetrySink
import com.amusicas.vlcsync.data.db.TrackEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

/**
 * Unified playback router ("PC as speaker" / Spotify Connect style).
 * Any UI screen calls PlaybackRouter instead of talking directly to LibVLC or HTTP.
 */
class PlaybackRouter(
    context: Context,
    private val localEngine: LibVlcAudioEngine,
    private val telemetry: TelemetrySink
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _outputTarget = MutableStateFlow(OutputTarget.PHONE)
    val outputTarget: StateFlow<OutputTarget> = _outputTarget.asStateFlow()

    private val _pcState = MutableStateFlow(UnifiedPlaybackState(outputTarget = OutputTarget.PC))
    val pcState: StateFlow<UnifiedPlaybackState> = _pcState.asStateFlow()

    val localState: StateFlow<UnifiedPlaybackState> = localEngine.state

    fun playTracks(tracks: List<TrackEntity>, startIndex: Int = 0, startPosMs: Long = 0L) {
        if (tracks.isEmpty()) return
        if (_outputTarget.value == OutputTarget.PHONE) {
            localEngine.playQueue(tracks, startIndex, startPosMs)
            return
        }
        scope.launch {
            if (sendPlayToPc(tracks, startIndex, startPosMs)) {
                tracks.getOrNull(startIndex.coerceIn(0, tracks.lastIndex))?.let {
                    telemetry.record(it.relPath, "START", startPosMs, it.durationMs, "PC")
                }
                refreshPcState()
            }
        }
    }

    /**
     * Plays a single track by jumping to it if already in the current queue,
     * or appending it to the current queue and playing it (never dumps the whole library).
     */
    fun playOrAppendTrack(track: TrackEntity) {
        val currentQueue = if (_outputTarget.value == OutputTarget.PHONE) {
            localEngine.state.value.queue
        } else {
            _pcState.value.queue
        }
        val existingIdx = currentQueue.indexOfFirst { it.relPath.equals(track.relPath, ignoreCase = true) }
        if (existingIdx >= 0) {
            jumpToQueueIndex(existingIdx)
            return
        }
        val updated = currentQueue + track
        playTracks(updated, updated.lastIndex, 0L)
    }

    fun togglePlayPause() {
        if (_outputTarget.value == OutputTarget.PHONE) {
            localEngine.togglePlayPause()
        } else {
            scope.launch {
                postPc("/api/remote/playpause", "{}")
                refreshPcState()
            }
        }
    }

    fun next() {
        if (_outputTarget.value == OutputTarget.PHONE) {
            localEngine.next()
        } else {
            scope.launch {
                postPc("/api/remote/next", "{}")
                refreshPcState()
            }
        }
    }

    fun prev() {
        if (_outputTarget.value == OutputTarget.PHONE) {
            localEngine.prev()
        } else {
            scope.launch {
                postPc("/api/remote/prev", "{}")
                refreshPcState()
            }
        }
    }

    fun seekTo(positionMs: Long) {
        if (_outputTarget.value == OutputTarget.PHONE) {
            localEngine.seekTo(positionMs)
        } else {
            scope.launch {
                val body = JSONObject().put("positionMs", positionMs).toString()
                postPc("/api/remote/seek", body)
                refreshPcState()
            }
        }
    }

    fun jumpToQueueIndex(index: Int) {
        if (_outputTarget.value == OutputTarget.PHONE) {
            localEngine.jumpToIndex(index)
        } else {
            scope.launch {
                val body = JSONObject().put("index", index).toString()
                postPc("/api/remote/jump", body)
                refreshPcState()
            }
        }
    }

    fun removeFromQueue(index: Int) {
        if (_outputTarget.value == OutputTarget.PHONE) {
            localEngine.removeFromQueue(index)
            return
        }
        val s = _pcState.value
        if (index !in s.queue.indices) return
        if (s.queue.size <= 1) {
            clearQueue()
            return
        }
        scope.launch {
            val body = JSONObject().put("index", index).toString()
            postPc("/api/remote/remove", body)
            refreshPcState()
        }
    }

    fun clearQueue() {
        if (_outputTarget.value == OutputTarget.PHONE) {
            localEngine.clearQueue()
        } else {
            scope.launch {
                postPc("/api/remote/clear", "{}")
                _pcState.value = _pcState.value.copy(
                    isPlaying = false,
                    queue = emptyList(),
                    currentIndex = 0,
                    positionMs = 0L,
                    durationMs = 0L
                )
                refreshPcState()
            }
        }
    }

    fun setShuffle(enabled: Boolean) {
        if (_outputTarget.value == OutputTarget.PHONE) {
            localEngine.setShuffle(enabled)
        } else {
            scope.launch {
                val body = JSONObject().put("shuffle", enabled).toString()
                postPc("/api/remote/mode", body)
                refreshPcState()
            }
        }
    }

    fun setRepeatMode(mode: RepeatMode) {
        if (_outputTarget.value == OutputTarget.PHONE) {
            localEngine.setRepeatMode(mode)
        } else {
            scope.launch {
                val str = when (mode) {
                    RepeatMode.OFF -> "off"
                    RepeatMode.ALL -> "all"
                    RepeatMode.ONE -> "one"
                }
                val body = JSONObject().put("repeat", str).toString()
                postPc("/api/remote/mode", body)
                refreshPcState()
            }
        }
    }

    fun setPcVolume(percent: Int) {
        val clamped = percent.coerceIn(0, 125)
        scope.launch {
            val body = JSONObject().put("volume", clamped).toString()
            postPc("/api/remote/volume", body)
            _pcState.value = _pcState.value.copy(volume = clamped)
        }
    }

    /**
     * Switches playback output between PHONE and PC while handing off the exact queue & timestamp.
     */
    suspend fun switchOutput(target: OutputTarget): Boolean = withContext(Dispatchers.IO) {
        if (target == _outputTarget.value) return@withContext true

        if (target == OutputTarget.PC) {
            val s = localEngine.state.value
            val ok = if (s.queue.isNotEmpty()) {
                sendPlayToPc(s.queue, s.currentIndex, s.positionMs)
            } else {
                true
            }
            if (ok) {
                s.currentTrack?.let {
                    telemetry.record(it.relPath, "HANDOFF_TO_PC", s.positionMs, s.durationMs, "PC")
                }
                withContext(Dispatchers.Main) {
                    localEngine.pause()
                }
                _outputTarget.value = OutputTarget.PC
                refreshPcState()
            }
            return@withContext ok
        } else {
            // Always allow switching back to PHONE, even if PC is offline or has an empty queue
            _outputTarget.value = OutputTarget.PHONE
            val stateJson = getPc("/api/state") ?: return@withContext true
            val itemsArr = stateJson.optJSONArray("items") ?: JSONArray()
            val idx = stateJson.optInt("currentIndex", 0)
            val posMs = stateJson.optLong("positionMs", 0L)
            val root = Prefs.getMusicRoot(appContext)
            val resolved = AndroidResolver.resolveItems(root, itemsArr, idx)
            val tracks = resolved.files.map { f ->
                val rel = f.absolutePath.replace('\\', '/')
                    .removePrefix(root.replace('\\', '/').trimEnd('/') + "/")
                TrackEntity(
                    relPath = rel,
                    localPath = f.absolutePath,
                    fileName = f.name,
                    title = f.name.substringBeforeLast('.', f.name)
                )
            }
            if (tracks.isEmpty()) return@withContext true
            postPc("/api/stop", JSONObject().put("mode", Prefs.getStopMode(appContext)).toString())
            tracks.getOrNull(resolved.adjustedIndex)?.let {
                telemetry.record(it.relPath, "HANDOFF_TO_PHONE", posMs, it.durationMs, "PHONE")
            }
            withContext(Dispatchers.Main) {
                localEngine.playQueue(tracks, resolved.adjustedIndex, posMs)
            }
            return@withContext true
        }
    }

    suspend fun refreshPcState() = withContext(Dispatchers.IO) {
        val ip = Prefs.getEffectivePcIp(appContext)
        if (ip.isEmpty()) {
            _pcState.value = _pcState.value.copy(pcConnected = false, pcIp = "", errorMessage = "PC não encontrado")
            return@withContext
        }
        val json = getPc("/api/state")
        if (json == null) {
            _pcState.value = _pcState.value.copy(pcConnected = false, pcIp = ip, errorMessage = "Sem resposta do PC")
            return@withContext
        }
        val items = parseMediaItems(json.optJSONArray("items") ?: JSONArray())
        val repeat = when (json.optString("repeatMode", "off")) {
            "one" -> RepeatMode.ONE
            "all" -> RepeatMode.ALL
            else -> RepeatMode.OFF
        }
        _pcState.value = UnifiedPlaybackState(
            outputTarget = OutputTarget.PC,
            isPlaying = json.optBoolean("playing", false),
            queue = items,
            currentIndex = json.optInt("currentIndex", 0),
            positionMs = json.optLong("positionMs", 0L),
            durationMs = json.optLong("durationMs", 0L),
            volume = json.optInt("volume", 100),
            shuffle = json.optBoolean("shuffle", false),
            repeatMode = repeat,
            pcConnected = true,
            pcIp = ip,
            errorMessage = null
        )
    }

    suspend fun fetchPcLibrary(): Result<List<TrackEntity>> = withContext(Dispatchers.IO) {
        val ip = Prefs.getEffectivePcIp(appContext)
        if (ip.isEmpty()) {
            return@withContext Result.failure(IllegalStateException("PC não encontrado no Wi-Fi"))
        }
        val json = getPc("/api/library")
            ?: return@withContext Result.failure(IllegalStateException("Sem resposta de $ip"))
        if (!json.optBoolean("ok", true)) {
            return@withContext Result.failure(
                IllegalStateException(json.optString("error", "Erro ao listar biblioteca do PC"))
            )
        }
        val arr = json.optJSONArray("items") ?: JSONArray()
        val root = Prefs.getMusicRoot(appContext).trimEnd('/', '\\')
        val out = mutableListOf<TrackEntity>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val rel = o.optString("relPath", "")
            val file = o.optString("fileName", "")
            val effectiveRel = rel.ifBlank { file }
            val title = o.optString("title", file.substringBeforeLast('.', file))
            val folder = o.optString("folder", "")
            out.add(
                TrackEntity(
                    relPath = effectiveRel,
                    localPath = "$root/$effectiveRel",
                    fileName = file,
                    title = title,
                    artist = folder.ifBlank { "Biblioteca PC" },
                    album = folder.ifBlank { "PC" },
                    folder = folder
                )
            )
        }
        Result.success(out)
    }

    private fun sendPlayToPc(tracks: List<TrackEntity>, startIndex: Int, startPosMs: Long): Boolean {
        val items = JSONArray()
        tracks.forEach { t ->
            items.put(
                JSONObject()
                    .put("relPath", t.relPath)
                    .put("fileName", t.fileName)
                    .put("title", t.title)
            )
        }
        val req = JSONObject()
            .put("currentIndex", startIndex)
            .put("positionMs", startPosMs)
            .put("items", items)
        val res = postPc("/api/play", req.toString())
        if (res == null) {
            _pcState.value = _pcState.value.copy(
                pcConnected = false,
                errorMessage = "Não foi possível conectar ao PC (verifique IP e Wi-Fi)"
            )
            return false
        }
        val ok = res.optBoolean("ok", false)
        if (!ok) {
            _pcState.value = _pcState.value.copy(
                errorMessage = res.optString("error", "PC recusou reprodução (verifique o Token X-Sync-Token)")
            )
        } else {
            _pcState.value = _pcState.value.copy(pcConnected = true, errorMessage = null)
        }
        return ok
    }

    private fun parseMediaItems(arr: JSONArray): List<TrackEntity> {
        val out = mutableListOf<TrackEntity>()
        val root = Prefs.getMusicRoot(appContext).trimEnd('/', '\\')
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val rel = o.optString("relPath", "")
            val file = o.optString("fileName", "")
            val title = o.optString("title", file.substringBeforeLast('.'))
            out.add(
                TrackEntity(
                    relPath = rel.ifBlank { file },
                    localPath = "$root/${rel.ifBlank { file }}",
                    fileName = file,
                    title = title
                )
            )
        }
        return out
    }

    private fun getPc(path: String): JSONObject? = httpPc(path, "GET", null)

    private fun postPc(path: String, jsonBody: String): JSONObject? = httpPc(path, "POST", jsonBody)

    private fun httpPc(path: String, method: String, body: String?): JSONObject? {
        val ip = Prefs.getEffectivePcIp(appContext)
        if (ip.isEmpty()) return null
        val port = Prefs.getPcPort(appContext)
        return try {
            val conn = (URL("http://$ip:$port$path").openConnection() as HttpURLConnection).apply {
                connectTimeout = 3500
                readTimeout = 12000
                requestMethod = method
            }
            val token = Prefs.getSyncToken(appContext)
            if (token.isNotEmpty()) {
                conn.setRequestProperty("X-Sync-Token", token)
            }
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conn.outputStream.use { it.write(body.toByteArray(StandardCharsets.UTF_8)) }
            }
            val stream = if (conn.responseCode >= 400) conn.errorStream else conn.inputStream
            val baos = ByteArrayOutputStream()
            stream?.use { s ->
                val buf = ByteArray(4096)
                while (true) {
                    val n = s.read(buf)
                    if (n < 0) break
                    baos.write(buf, 0, n)
                }
            }
            conn.disconnect()
            JSONObject(baos.toString("UTF-8"))
        } catch (_: Exception) {
            null
        }
    }
}
