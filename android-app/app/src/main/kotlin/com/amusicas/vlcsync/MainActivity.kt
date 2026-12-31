package com.amusicas.vlcsync

import android.Manifest
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.net.toUri
import com.amusicas.vlcsync.player.VlcSwitchRuntime
import com.amusicas.vlcsync.ui.A58App
import com.amusicas.vlcsync.ui.A58ViewModel
import com.amusicas.vlcsync.ui.theme.A58PlayerTheme

class MainActivity : ComponentActivity() {
    private val viewModel: A58ViewModel by viewModels()

    private val folderPickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            try {
                contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {
            }
            val resolvedPath = resolveTreeUriToPath(treeUri)
            if (!resolvedPath.isNullOrEmpty()) {
                viewModel.onMusicRootPicked(resolvedPath)
            } else {
                LanNode.showToast(
                    this,
                    "Não consegui converter esta pasta. Escolha dentro do Armazenamento Interno ou Cartão SD."
                )
            }
        }
    }

    private val runtimePermissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshSettingsSnapshot()
        viewModel.scanLibrary()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        VlcSwitchRuntime.init(this)
        LanNode.ensureStarted(this)
        if (Prefs.getKeepService(this)) {
            SyncForegroundService.start(this)
        }

        setContent {
            A58PlayerTheme {
                A58App(
                    viewModel = viewModel,
                    onPickFolder = { folderPickerLauncher.launch(null) },
                    onRequestNotifAccess = {
                        startActivity(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"))
                    },
                    onRequestMediaAccess = ::requestMediaPermissions,
                    onRequestAllFilesAccess = ::requestAllFilesPermission,
                    onShutdownNetwork = ::shutdownAll
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshSettingsSnapshot()
    }

    private fun requestMediaPermissions() {
        val perms = buildList {
            if (Build.VERSION.SDK_INT >= 33) {
                add(Manifest.permission.READ_MEDIA_AUDIO)
                add(Manifest.permission.READ_MEDIA_VIDEO)
                add(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                add(Manifest.permission.READ_EXTERNAL_STORAGE)
                if (Build.VERSION.SDK_INT <= 29) {
                    add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                }
            }
        }
        runtimePermissionsLauncher.launch(perms.toTypedArray())
    }

    private fun requestAllFilesPermission() {
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                    data = "package:$packageName".toUri()
                }
                startActivity(intent)
            } catch (_: Exception) {
                startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
            }
        }
    }

    private fun shutdownAll() {
        Prefs.setKeepService(this, false)
        stopService(Intent(this, SyncForegroundService::class.java))
        LanNode.stopAll()
        VlcSwitchRuntime.audioEngine.stop()
        LanNode.showToast(this, "Serviço desligado. Tráfego de rede bloqueado.")
        finishAndRemoveTask()
    }

    private fun resolveTreeUriToPath(treeUri: Uri): String? {
        return try {
            val docId = DocumentsContract.getTreeDocumentId(treeUri) ?: return null
            val colon = docId.indexOf(':')
            if (colon < 0) return null
            val volume = docId.substring(0, colon)
            val rel = docId.substring(colon + 1)
            if (volume.equals("primary", ignoreCase = true)) {
                val base = Environment.getExternalStorageDirectory().absolutePath
                if (rel.isEmpty()) base else "$base/$rel"
            } else {
                if (rel.isEmpty()) "/storage/$volume" else "/storage/$volume/$rel"
            }
        } catch (_: Exception) {
            null
        }
    }
}
