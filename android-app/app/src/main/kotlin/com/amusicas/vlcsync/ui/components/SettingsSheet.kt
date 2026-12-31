package com.amusicas.vlcsync.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.amusicas.vlcsync.ui.theme.A58Background
import com.amusicas.vlcsync.ui.theme.A58Blue
import com.amusicas.vlcsync.ui.theme.A58Border
import com.amusicas.vlcsync.ui.theme.A58Danger
import com.amusicas.vlcsync.ui.theme.A58Orange
import com.amusicas.vlcsync.ui.theme.A58PlayerTheme
import com.amusicas.vlcsync.ui.theme.A58Success
import com.amusicas.vlcsync.ui.theme.A58Surface
import com.amusicas.vlcsync.ui.theme.A58TextPrimary
import com.amusicas.vlcsync.ui.theme.A58TextSecondary
import com.amusicas.vlcsync.ui.theme.A58Tokens

data class SettingsUiState(
    val musicRoot: String = "/storage/emulated/0/A+Musicas",
    val manualPcIp: String = "",
    val discoveredPcIp: String = "",
    val syncToken: String = "",
    val stopMode: String = "pause",
    val keepService: Boolean = true,
    val phoneIp: String = "0.0.0.0",
    val hasNotifAccess: Boolean = false,
    val hasMediaAccess: Boolean = false,
    val hasAllFilesAccess: Boolean = false,
    val showAllFilesOption: Boolean = true
)

@Composable
fun SettingsSheet(
    state: SettingsUiState,
    onClose: () -> Unit,
    onPickFolder: () -> Unit,
    onScanLibrary: () -> Unit,
    onSaveSettings: (musicRoot: String, manualPcIp: String, syncToken: String, stopMode: String, keepService: Boolean) -> Unit,
    onRequestNotifAccess: () -> Unit,
    onRequestMediaAccess: () -> Unit,
    onRequestAllFilesAccess: () -> Unit,
    onShutdownNetwork: () -> Unit,
    modifier: Modifier = Modifier
) {
    var musicRoot by remember(state.musicRoot) { mutableStateOf(state.musicRoot) }
    var manualPcIp by remember(state.manualPcIp) { mutableStateOf(state.manualPcIp) }
    var syncToken by remember(state.syncToken) { mutableStateOf(state.syncToken) }
    var stopMode by remember(state.stopMode) { mutableStateOf(state.stopMode) }
    var keepService by remember(state.keepService) { mutableStateOf(state.keepService) }
    var showToken by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = A58Background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Configurações",
                        style = MaterialTheme.typography.headlineSmall,
                        color = A58TextPrimary
                    )
                    Text(
                        text = "IP deste celular: ${state.phoneIp}:47822",
                        style = MaterialTheme.typography.bodySmall,
                        color = A58TextSecondary
                    )
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Rounded.Close, contentDescription = "Fechar", tint = A58TextPrimary)
                }
            }
            HorizontalDivider(color = A58Border)

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // 1. Pasta de Músicas
                item(key = "sec_folder") {
                    SettingsCard(title = "PASTA DE MÚSICAS") {
                        OutlinedTextField(
                            value = musicRoot,
                            onValueChange = { musicRoot = it },
                            label = { Text("Caminho local", color = A58TextSecondary) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = settingsTextFieldColors()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = onPickFolder,
                                border = BorderStroke(1.dp, A58Border),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = A58Orange, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Escolher Pasta", color = A58TextPrimary)
                            }
                            OutlinedButton(
                                onClick = onScanLibrary,
                                border = BorderStroke(1.dp, A58Border),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, tint = A58Blue, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Escanear", color = A58TextPrimary)
                            }
                        }
                    }
                }

                // 2. Rede e Segurança (Token + IP)
                item(key = "sec_network") {
                    SettingsCard(title = "REDE E SEGURANÇA (X-SYNC-TOKEN)") {
                        OutlinedTextField(
                            value = syncToken,
                            onValueChange = { syncToken = it },
                            label = { Text("Token / PIN compartilhado com o PC", color = A58TextSecondary) },
                            singleLine = true,
                            visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showToken = !showToken }) {
                                    Icon(
                                        imageVector = if (showToken) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = "Alternar visibilidade",
                                        tint = A58TextSecondary
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = settingsTextFieldColors()
                        )
                        OutlinedTextField(
                            value = manualPcIp,
                            onValueChange = { manualPcIp = it },
                            label = { Text("IP manual do PC (opcional)", color = A58TextSecondary) },
                            placeholder = {
                                Text(
                                    text = state.discoveredPcIp.ifBlank { "Ex.: 192.168.1.50" },
                                    color = A58TextSecondary
                                )
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = settingsTextFieldColors()
                        )
                        if (state.discoveredPcIp.isNotBlank()) {
                            Text(
                                text = "PC detectado automaticamente: ${state.discoveredPcIp}",
                                style = MaterialTheme.typography.bodySmall,
                                color = A58Success
                            )
                        }
                    }
                }

                // 3. Comportamento ao transferir + Serviço
                item(key = "sec_behavior") {
                    SettingsCard(title = "COMPORTAMENTO E SERVIÇO") {
                        Text(
                            text = "Ao transferir reprodução, o player anterior deve:",
                            style = MaterialTheme.typography.bodySmall,
                            color = A58TextSecondary
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(
                                    selected = stopMode != "close",
                                    onClick = { stopMode = "pause" },
                                    colors = RadioButtonDefaults.colors(selectedColor = A58Orange)
                                )
                                Text("Pausar", color = A58TextPrimary, style = MaterialTheme.typography.bodyMedium)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(
                                    selected = stopMode == "close",
                                    onClick = { stopMode = "close" },
                                    colors = RadioButtonDefaults.colors(selectedColor = A58Orange)
                                )
                                Text("Fechar", color = A58TextPrimary, style = MaterialTheme.typography.bodyMedium)
                            }
                        }

                        HorizontalDivider(color = A58Border)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Manter serviço no Wi-Fi",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = A58TextPrimary
                                )
                                Text(
                                    text = "SyncForegroundService (mediaPlayback) para receber comandos do PC",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = A58TextSecondary
                                )
                            }
                            Switch(
                                checked = keepService,
                                onCheckedChange = { keepService = it },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = A58Orange
                                )
                            )
                        }

                        Button(
                            onClick = {
                                onSaveSettings(musicRoot, manualPcIp, syncToken, stopMode, keepService)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = A58Orange),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Salvar Configurações", color = Color.White, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                // 4. Permissões
                item(key = "sec_perms") {
                    SettingsCard(title = "PERMISSÕES DO ANDROID") {
                        PermissionRowButton(
                            label = "1. Acesso à Sessão do VLC (Notificações)",
                            granted = state.hasNotifAccess,
                            onClick = onRequestNotifAccess
                        )
                        PermissionRowButton(
                            label = "2. Acesso à Mídia e Notificações",
                            granted = state.hasMediaAccess,
                            onClick = onRequestMediaAccess
                        )
                        if (state.showAllFilesOption) {
                            PermissionRowButton(
                                label = "3. Acesso a Todos os Arquivos",
                                granted = state.hasAllFilesAccess,
                                onClick = onRequestAllFilesAccess
                            )
                        }
                    }
                }

                // 5. Desligar / Bloquear Rede
                item(key = "sec_shutdown") {
                    Button(
                        onClick = onShutdownNetwork,
                        colors = ButtonDefaults.buttonColors(containerColor = A58Danger),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                    ) {
                        Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Desligar / Bloquear Rede",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(A58Tokens.CardRadius),
        color = A58Surface,
        border = BorderStroke(1.dp, A58Border)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = A58TextSecondary
            )
            content()
        }
    }
}

@Composable
private fun PermissionRowButton(
    label: String,
    granted: Boolean,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        border = BorderStroke(1.dp, if (granted) A58Success.copy(alpha = 0.55f) else A58Border),
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Icon(
            imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.Security,
            contentDescription = null,
            tint = if (granted) A58Success else A58Orange,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = if (granted) "$label (Ativo)" else label,
            color = A58TextPrimary,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun settingsTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = A58Background,
    unfocusedContainerColor = A58Background,
    focusedBorderColor = A58Orange,
    unfocusedBorderColor = A58Border,
    focusedTextColor = A58TextPrimary,
    unfocusedTextColor = A58TextPrimary,
    cursorColor = A58Orange
)

@Preview(name = "Settings Sheet", showBackground = true, backgroundColor = 0xFF0F1117, heightDp = 920)
@Composable
private fun SettingsSheetPreview() {
    A58PlayerTheme {
        SettingsSheet(
            state = SettingsUiState(
                musicRoot = "/storage/emulated/0/A+Musicas",
                discoveredPcIp = "192.168.1.42",
                syncToken = "1234",
                phoneIp = "192.168.1.15",
                hasNotifAccess = true,
                hasMediaAccess = true,
                hasAllFilesAccess = false
            ),
            onClose = {},
            onPickFolder = {},
            onScanLibrary = {},
            onSaveSettings = { _, _, _, _, _ -> },
            onRequestNotifAccess = {},
            onRequestMediaAccess = {},
            onRequestAllFilesAccess = {},
            onShutdownNetwork = {}
        )
    }
}
