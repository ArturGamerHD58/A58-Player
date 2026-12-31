package com.amusicas.vlcsync.data

import android.content.Context
import com.amusicas.vlcsync.AndroidResolver
import com.amusicas.vlcsync.Prefs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import kotlin.coroutines.coroutineContext

enum class SyncDirection {
    BOTH,
    PC_TO_PHONE,
    PHONE_TO_PC
}

data class FolderSyncState(
    val isRunning: Boolean = false,
    val usbAvailable: Boolean = false,
    val activeTransport: String = "", // "USB" | "Wi-Fi" | ""
    val phase: String = "",
    val currentFile: String = "",
    val completedFiles: Int = 0,
    val totalFiles: Int = 0,
    val downloadedCount: Int = 0,
    val uploadedCount: Int = 0,
    val errorMessage: String? = null,
    val lastSummary: String? = null
)

/**
 * Bidirectional missing-file folder sync between PC and Android.
 * Prefers USB (via `adb reverse tcp:47820 tcp:47820` -> http://127.0.0.1:47820) and optionally
 * falls back to LAN Wi-Fi if `usbOnly = false`.
 *
 * Security guarantees:
 * - Always authenticates with `X-Sync-Token`.
 * - Enforces media-only extension allowlist and canonical root containment (blocks path traversal & symlinks).
 * - Never overwrites existing files and writes downloads atomically via `.sync.tmp`.
 */
class FolderSyncManager(
    context: Context,
    private val scanner: LibraryScanner
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeJob: Job? = null

    private val _state = MutableStateFlow(FolderSyncState())
    val state: StateFlow<FolderSyncState> = _state.asStateFlow()

    companion object {
        private const val MAX_FILE_BYTES = 512L * 1024L * 1024L // 512 MiB
        private val RESERVED_NAMES = setOf(
            "con", "prn", "aux", "nul",
            "com1", "com2", "com3", "com4", "com5", "com6", "com7", "com8", "com9",
            "lpt1", "lpt2", "lpt3", "lpt4", "lpt5", "lpt6", "lpt7", "lpt8", "lpt9"
        )
    }

    fun checkUsbStatusAsync() {
        scope.launch {
            val ok = isUsbTunnelReachable()
            _state.value = _state.value.copy(
                usbAvailable = ok,
                activeTransport = if (ok) "USB" else _state.value.activeTransport
            )
        }
    }

    fun cancel() {
        activeJob?.cancel()
        activeJob = null
        _state.value = _state.value.copy(isRunning = false, phase = "Cancelado")
    }

    fun startSync(direction: SyncDirection = SyncDirection.BOTH, usbOnly: Boolean = true) {
        if (_state.value.isRunning) return
        activeJob = scope.launch {
            runSync(direction, usbOnly)
        }
    }

    private suspend fun runSync(direction: SyncDirection, usbOnly: Boolean) {
        val token = Prefs.getSyncToken(appContext)
        if (token.isBlank()) {
            _state.value = _state.value.copy(
                isRunning = false,
                errorMessage = "Configure o Token de Pareamento (X-Sync-Token) antes de sincronizar."
            )
            return
        }

        val musicRootPath = Prefs.getMusicRoot(appContext)
        val rootDir = File(musicRootPath)
        if (!rootDir.exists() || !rootDir.isDirectory) {
            _state.value = _state.value.copy(
                isRunning = false,
                errorMessage = "Pasta de músicas inválida no celular: $musicRootPath"
            )
            return
        }

        _state.value = FolderSyncState(isRunning = true, phase = "Conectando ao PC...")

        val pcPort = Prefs.getPcPort(appContext)
        val usbOk = isUsbTunnelReachable()
        val baseUrl: String
        val transport: String
        if (usbOk) {
            baseUrl = "http://127.0.0.1:$pcPort"
            transport = "USB"
        } else if (!usbOnly) {
            val ip = Prefs.getEffectivePcIp(appContext)
            if (ip.isBlank()) {
                _state.value = _state.value.copy(
                    isRunning = false,
                    usbAvailable = false,
                    errorMessage = "PC não encontrado por USB nem Wi-Fi."
                )
                return
            }
            baseUrl = "http://$ip:$pcPort"
            transport = "Wi-Fi"
        } else {
            _state.value = _state.value.copy(
                isRunning = false,
                usbAvailable = false,
                errorMessage = "Conexão USB não detectada. Conecte o cabo USB com Depuração USB ativa e abra o VlcSyncPC no PC."
            )
            return
        }

        _state.value = _state.value.copy(
            usbAvailable = usbOk,
            activeTransport = transport,
            phase = "Lendo lista de arquivos ($transport)..."
        )

        try {
            val pcManifest = fetchPcManifest(baseUrl, token)
            val localFiles = collectLocalMediaMap(rootDir) // lowerRel -> Pair(originalRel, File)

            val pcLowerSet = pcManifest.map { it.lowercase(Locale.ROOT) }.toHashSet()
            val toDownload = if (direction == SyncDirection.BOTH || direction == SyncDirection.PC_TO_PHONE) {
                pcManifest.filter { it.lowercase(Locale.ROOT) !in localFiles }
            } else emptyList()

            val toUpload = if (direction == SyncDirection.BOTH || direction == SyncDirection.PHONE_TO_PC) {
                localFiles.entries
                    .filter { (lowerRel, _) -> lowerRel !in pcLowerSet }
                    .map { it.value }
            } else emptyList()

            val total = toDownload.size + toUpload.size
            if (total == 0) {
                _state.value = _state.value.copy(
                    isRunning = false,
                    phase = "Tudo sincronizado!",
                    lastSummary = "Nenhum arquivo faltante ($transport)."
                )
                return
            }

            var done = 0
            var downloaded = 0
            var uploaded = 0

            for (rel in toDownload) {
                coroutineContext.ensureActive()
                _state.value = _state.value.copy(
                    phase = "Baixando do PC ($transport)...",
                    currentFile = rel,
                    completedFiles = done,
                    totalFiles = total,
                    downloadedCount = downloaded,
                    uploadedCount = uploaded
                )
                if (downloadFileFromPc(baseUrl, token, rootDir, rel)) {
                    downloaded++
                }
                done++
            }

            for ((rel, file) in toUpload) {
                coroutineContext.ensureActive()
                _state.value = _state.value.copy(
                    phase = "Enviando para o PC ($transport)...",
                    currentFile = rel,
                    completedFiles = done,
                    totalFiles = total,
                    downloadedCount = downloaded,
                    uploadedCount = uploaded
                )
                if (uploadFileToPc(baseUrl, token, rel, file)) {
                    uploaded++
                }
                done++
            }

            if (downloaded > 0) {
                _state.value = _state.value.copy(phase = "Atualizando biblioteca local...")
                scanner.scan(musicRootPath)
            }

            _state.value = _state.value.copy(
                isRunning = false,
                phase = "Concluído",
                currentFile = "",
                completedFiles = total,
                totalFiles = total,
                downloadedCount = downloaded,
                uploadedCount = uploaded,
                lastSummary = "Sincronizado via $transport: +$downloaded no celular, +$uploaded no PC."
            )
        } catch (ce: CancellationException) {
            _state.value = _state.value.copy(isRunning = false, phase = "Cancelado")
            throw ce
        } catch (e: Exception) {
            _state.value = _state.value.copy(
                isRunning = false,
                phase = "Erro",
                errorMessage = e.message ?: "Erro ao sincronizar pasta"
            )
        }
    }

    private suspend fun isUsbTunnelReachable(): Boolean = withContext(Dispatchers.IO) {
        val port = Prefs.getPcPort(appContext)
        try {
            val conn = (URL("http://127.0.0.1:$port/api/ping").openConnection() as HttpURLConnection).apply {
                connectTimeout = 800
                readTimeout = 800
                requestMethod = "GET"
            }
            val code = conn.responseCode
            val body = conn.inputStream?.bufferedReader()?.readText().orEmpty()
            conn.disconnect()
            code == 200 && body.contains("\"role\":\"pc\"")
        } catch (_: Exception) {
            false
        }
    }

    private fun sanitizeRelPath(raw: String): String? {
        if (raw.contains('\u0000')) return null
        val norm = raw.trim().replace('\\', '/')
        if (norm.isEmpty() || norm.startsWith("/") || norm.contains(":")) return null
        val parts = norm.split("/")
        for (p in parts) {
            if (p.isEmpty() || p == "." || p == ".." || p.startsWith(".")) return null
            val baseNoExt = p.substringBeforeLast('.', p).lowercase(Locale.ROOT)
            if (baseNoExt in RESERVED_NAMES) return null
        }
        val fileName = parts.last()
        if (!AndroidResolver.isMediaFile(fileName)) return null
        return parts.joinToString("/")
    }

    private fun fetchPcManifest(baseUrl: String, token: String): List<String> {
        val conn = (URL("$baseUrl/api/sync/manifest").openConnection() as HttpURLConnection).apply {
            connectTimeout = 4000
            readTimeout = 15000
            requestMethod = "GET"
            setRequestProperty("X-Sync-Token", token)
        }
        val code = conn.responseCode
        val stream = if (code >= 400) conn.errorStream else conn.inputStream
        val text = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }.orEmpty()
        conn.disconnect()

        if (code == 401) throw IllegalStateException("Token X-Sync-Token rejeitado pelo PC.")
        if (code >= 400) throw IllegalStateException("PC retornou HTTP $code ao listar arquivos.")

        val obj = JSONObject(text)
        if (!obj.optBoolean("ok", false)) {
            throw IllegalStateException(obj.optString("error", "Falha ao ler manifesto do PC"))
        }
        val arr = obj.optJSONArray("files") ?: return emptyList()
        val out = ArrayList<String>(arr.length())
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val clean = sanitizeRelPath(item.optString("relPath", "")) ?: continue
            out.add(clean)
        }
        return out
    }

    private fun collectLocalMediaMap(rootDir: File): Map<String, Pair<String, File>> {
        val result = LinkedHashMap<String, Pair<String, File>>()
        val rootCanon = rootDir.canonicalPath.replace('\\', '/').trimEnd('/')
        fun walk(dir: File) {
            val list = dir.listFiles() ?: return
            for (f in list) {
                val name = f.name
                if (name.startsWith(".")) continue
                if (f.isDirectory) {
                    walk(f)
                } else if (AndroidResolver.isMediaFile(name)) {
                    val canon = try { f.canonicalPath.replace('\\', '/') } catch (_: Exception) { continue }
                    if (!canon.startsWith("$rootCanon/")) continue
                    val rel = canon.substring(rootCanon.length + 1)
                    val clean = sanitizeRelPath(rel) ?: continue
                    result[clean.lowercase(Locale.ROOT)] = clean to f
                }
            }
        }
        walk(rootDir)
        return result
    }

    private fun downloadFileFromPc(baseUrl: String, token: String, rootDir: File, relPath: String): Boolean {
        val clean = sanitizeRelPath(relPath) ?: return false
        val target = File(rootDir, clean)
        if (target.exists()) return false // Never overwrite existing files

        val canonRoot = rootDir.canonicalPath
        val parent = target.parentFile ?: return false
        if (!parent.exists()) parent.mkdirs()
        val canonParent = parent.canonicalPath
        if (canonParent != canonRoot && !canonParent.startsWith(canonRoot + File.separator)) {
            return false
        }

        val encoded = URLEncoder.encode(clean, "UTF-8").replace("+", "%20")
        val conn = (URL("$baseUrl/api/sync/file?relPath=$encoded").openConnection() as HttpURLConnection).apply {
            connectTimeout = 5000
            readTimeout = 60000
            requestMethod = "GET"
            setRequestProperty("X-Sync-Token", token)
        }
        if (conn.responseCode != 200) {
            conn.disconnect()
            return false
        }

        val tmp = File(parent, ".sync_${System.nanoTime()}.tmp")
        return try {
            var totalBytes = 0L
            conn.inputStream.use { input ->
                FileOutputStream(tmp).use { output ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        totalBytes += n
                        if (totalBytes > MAX_FILE_BYTES) {
                            throw IllegalStateException("Arquivo excede limite de 512 MB: $clean")
                        }
                        output.write(buf, 0, n)
                    }
                }
            }
            if (totalBytes == 0L) {
                tmp.delete()
                false
            } else {
                val renamed = tmp.renameTo(target)
                if (!renamed) tmp.delete()
                renamed
            }
        } catch (e: Exception) {
            tmp.delete()
            throw e
        } finally {
            conn.disconnect()
        }
    }

    private fun uploadFileToPc(baseUrl: String, token: String, relPath: String, file: File): Boolean {
        val clean = sanitizeRelPath(relPath) ?: return false
        if (!file.exists() || !file.isFile || file.length() <= 0L || file.length() > MAX_FILE_BYTES) {
            return false
        }
        val encoded = URLEncoder.encode(clean, "UTF-8").replace("+", "%20")
        val conn = (URL("$baseUrl/api/sync/upload?relPath=$encoded").openConnection() as HttpURLConnection).apply {
            connectTimeout = 5000
            readTimeout = 60000
            requestMethod = "POST"
            doOutput = true
            setFixedLengthStreamingMode(file.length())
            setRequestProperty("X-Sync-Token", token)
            setRequestProperty("Content-Type", "application/octet-stream")
        }
        return try {
            FileInputStream(file).use { input ->
                conn.outputStream.use { output ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                    }
                }
            }
            val code = conn.responseCode
            val respStream = if (code >= 400) conn.errorStream else conn.inputStream
            val baos = ByteArrayOutputStream()
            respStream?.use { it.copyTo(baos) }
            val ok = code == 200 && JSONObject(baos.toString("UTF-8")).optBoolean("ok", false)
            ok
        } finally {
            conn.disconnect()
        }
    }
}
