package com.amusicas.vlcsync.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.amusicas.vlcsync.data.FolderSyncState
import com.amusicas.vlcsync.data.SyncDirection
import com.amusicas.vlcsync.data.db.TrackEntity
import com.amusicas.vlcsync.player.OutputTarget
import com.amusicas.vlcsync.player.UnifiedPlaybackState
import com.amusicas.vlcsync.ui.components.PreviewSamples
import com.amusicas.vlcsync.ui.components.SectionHeader
import com.amusicas.vlcsync.ui.components.TrackListItem
import com.amusicas.vlcsync.ui.theme.A58Background
import com.amusicas.vlcsync.ui.theme.A58Blue
import com.amusicas.vlcsync.ui.theme.A58BlueSoft
import com.amusicas.vlcsync.ui.theme.A58Border
import com.amusicas.vlcsync.ui.theme.A58Danger
import com.amusicas.vlcsync.ui.theme.A58Orange
import com.amusicas.vlcsync.ui.theme.A58OrangeSoft
import com.amusicas.vlcsync.ui.theme.A58PlayerTheme
import com.amusicas.vlcsync.ui.theme.A58Success
import com.amusicas.vlcsync.ui.theme.A58Surface
import com.amusicas.vlcsync.ui.theme.A58TextPrimary
import com.amusicas.vlcsync.ui.theme.A58TextSecondary
import com.amusicas.vlcsync.ui.theme.A58Tokens

@Composable
fun PcControlScreen(
    outputTarget: OutputTarget,
    pcState: UnifiedPlaybackState,
    phoneIp: String,
    discoveredPcName: String,
    isSwitchingOutput: Boolean,
    pcLibrary: List<TrackEntity>,
    isPcLibraryLoading: Boolean,
    pcLibraryError: String?,
    syncState: FolderSyncState,
    onSwitchOutput: (OutputTarget) -> Unit,
    onSetPcVolume: (Int) -> Unit,
    onJumpPcQueueIndex: (Int) -> Unit,
    onPullFromPc: () -> Unit,
    onPushToPc: () -> Unit,
    onRefreshPc: () -> Unit,
    onDiscoverPc: () -> Unit,
    onLoadPcLibrary: () -> Unit,
    onPlayPcLibraryTracks: (List<TrackEntity>, Int) -> Unit,
    onCheckUsbStatus: () -> Unit,
    onStartSync: (SyncDirection, Boolean) -> Unit,
    onCancelSync: () -> Unit,
    onShutdownNetwork: () -> Unit,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(Unit) {
        onCheckUsbStatus()
    }

    var volumeDraft by remember(pcState.volume) { mutableFloatStateOf(pcState.volume.toFloat()) }
    var libraryFilter by remember { mutableStateOf("") }
    var selectedSyncDirection by remember { mutableStateOf(SyncDirection.BOTH) }
    var usbOnly by remember { mutableStateOf(true) }

    val filteredPcLibrary = remember(pcLibrary, libraryFilter) {
        val q = libraryFilter.trim()
        if (q.isEmpty()) pcLibrary
        else pcLibrary.filter {
            it.title.contains(q, ignoreCase = true) ||
                it.folder.contains(q, ignoreCase = true) ||
                it.fileName.contains(q, ignoreCase = true)
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(A58Background),
        contentPadding = PaddingValues(
            start = A58Tokens.ScreenHorizontalPadding,
            end = A58Tokens.ScreenHorizontalPadding,
            top = 14.dp,
            bottom = 28.dp
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Output Target Switcher: Celular <-> PC como Speaker
        item(key = "output_switcher") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(
                    title = "Dispositivo de Saída",
                    subtitle = "Toque para alternar o áudio mantendo a fila e o tempo exato"
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutputTargetCard(
                        title = "Celular",
                        subtitle = "Áudio local LibVLC",
                        icon = Icons.Rounded.Smartphone,
                        selected = outputTarget == OutputTarget.PHONE,
                        accent = A58Orange,
                        softAccent = A58OrangeSoft,
                        enabled = !isSwitchingOutput,
                        onClick = { onSwitchOutput(OutputTarget.PHONE) },
                        modifier = Modifier.weight(1f)
                    )
                    OutputTargetCard(
                        title = "PC como Speaker",
                        subtitle = if (pcState.pcConnected) "VLC conectado" else "Wi-Fi LAN",
                        icon = Icons.Rounded.Computer,
                        selected = outputTarget == OutputTarget.PC,
                        accent = A58Blue,
                        softAccent = A58BlueSoft,
                        enabled = !isSwitchingOutput,
                        onClick = { onSwitchOutput(OutputTarget.PC) },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (isSwitchingOutput) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = A58Orange)
                        Text("Transferindo reprodução...", style = MaterialTheme.typography.bodySmall, color = A58TextSecondary)
                    }
                }
            }
        }

        // 2. Wi-Fi & Connection Status
        item(key = "wifi_status") {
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(if (pcState.pcConnected) A58Success else A58Danger)
                            )
                            Text(
                                text = if (pcState.pcConnected) "PC Conectado" else "PC Offline",
                                style = MaterialTheme.typography.titleMedium,
                                color = A58TextPrimary
                            )
                        }
                        Row {
                            IconButton(onClick = onDiscoverPc, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Rounded.Wifi, contentDescription = "Descobrir PC", tint = A58Blue, modifier = Modifier.size(20.dp))
                            }
                            IconButton(onClick = onRefreshPc, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Atualizar PC", tint = A58TextSecondary, modifier = Modifier.size(20.dp))
                            }
                        }
                    }

                    val pcLabel = buildString {
                        if (discoveredPcName.isNotBlank()) append("$discoveredPcName • ")
                        append(pcState.pcIp.ifBlank { "IP não detectado" })
                    }
                    Text(
                        text = "PC: $pcLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = A58TextSecondary
                    )
                    Text(
                        text = "Celular na rede: $phoneIp:47822",
                        style = MaterialTheme.typography.bodySmall,
                        color = A58TextSecondary
                    )
                    if (!pcState.errorMessage.isNullOrBlank()) {
                        Text(
                            text = pcState.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = A58Orange
                        )
                    }

                    // Pull / Push quick handoff buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onPullFromPc,
                            colors = ButtonDefaults.buttonColors(containerColor = A58Orange),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(vertical = 10.dp)
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Puxar do PC", style = MaterialTheme.typography.labelLarge)
                        }
                        Button(
                            onClick = onPushToPc,
                            colors = ButtonDefaults.buttonColors(containerColor = A58Blue),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(vertical = 10.dp)
                        ) {
                            Icon(Icons.Rounded.Upload, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Enviar p/ PC", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }

        // 3. PC Volume Slider
        item(key = "pc_volume") {
            Surface(
                shape = RoundedCornerShape(A58Tokens.CardRadius),
                color = A58Surface,
                border = BorderStroke(1.dp, A58Border)
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = null,
                                tint = A58Blue,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Volume do PC",
                                style = MaterialTheme.typography.titleMedium,
                                color = A58TextPrimary
                            )
                        }
                        Text(
                            text = "${volumeDraft.toInt()}%",
                            style = MaterialTheme.typography.labelLarge,
                            color = A58Blue
                        )
                    }
                    Slider(
                        value = volumeDraft,
                        onValueChange = { volumeDraft = it },
                        onValueChangeFinished = { onSetPcVolume(volumeDraft.toInt()) },
                        valueRange = 0f..125f,
                        colors = SliderDefaults.colors(
                            thumbColor = A58Blue,
                            activeTrackColor = A58Blue,
                            inactiveTrackColor = A58Border
                        )
                    )
                }
            }
        }

        // 3. USB Folder Sync Card
        item(key = "usb_folder_sync") {
            UsbFolderSyncCard(
                syncState = syncState,
                selectedDirection = selectedSyncDirection,
                usbOnly = usbOnly,
                onSelectDirection = { selectedSyncDirection = it },
                onToggleUsbOnly = { usbOnly = it },
                onCheckUsbStatus = onCheckUsbStatus,
                onStartSync = { onStartSync(selectedSyncDirection, usbOnly) },
                onCancelSync = onCancelSync
            )
        }

        // 4. Clickable PC Queue (fixed height with internal scroll so long playlists stay compact)
        item(key = "pc_queue_section") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(
                    title = "Fila do PC (${pcState.queue.size})",
                    subtitle = if (pcState.queue.isNotEmpty()) {
                        "Role dentro da caixa e toque para pular no PC"
                    } else {
                        "Nenhuma faixa na fila do PC"
                    }
                )
                if (pcState.queue.isNotEmpty()) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                        shape = RoundedCornerShape(A58Tokens.CardRadius),
                        color = A58Surface,
                        border = BorderStroke(1.dp, A58Border)
                    ) {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            itemsIndexed(pcState.queue, key = { idx, t -> "pcq_${idx}_${t.relPath}" }) { index, track ->
                                val isCurrent = index == pcState.currentIndex
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onJumpPcQueueIndex(index) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isCurrent) A58BlueSoft else A58Background,
                                    border = BorderStroke(
                                        1.dp,
                                        if (isCurrent) A58Blue.copy(alpha = 0.6f) else A58Border
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (isCurrent) {
                                            Icon(
                                                Icons.Rounded.GraphicEq,
                                                contentDescription = null,
                                                tint = A58Blue,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        } else {
                                            Text(
                                                text = "${index + 1}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = A58TextSecondary,
                                                modifier = Modifier.width(22.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = track.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = if (isCurrent) A58Blue else A58TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 5. Remote PC Library (/api/library)
        item(key = "pc_library_header") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(
                    title = "Biblioteca Remota do PC",
                    subtitle = "/api/library • ${pcLibrary.size} item(ns)",
                    actionLabel = if (isPcLibraryLoading) "Carregando..." else "Carregar",
                    onActionClick = onLoadPcLibrary
                )
                if (pcLibrary.isNotEmpty()) {
                    OutlinedTextField(
                        value = libraryFilter,
                        onValueChange = { libraryFilter = it },
                        placeholder = { Text("Filtrar arquivos do PC...", color = A58TextSecondary) },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = A58TextSecondary) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = A58Surface,
                            unfocusedContainerColor = A58Surface,
                            focusedBorderColor = A58Blue,
                            unfocusedBorderColor = A58Border,
                            focusedTextColor = A58TextPrimary,
                            unfocusedTextColor = A58TextPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (pcLibraryError != null) {
                    Text(
                        text = pcLibraryError,
                        style = MaterialTheme.typography.bodySmall,
                        color = A58Danger
                    )
                }
            }
        }

        if (isPcLibraryLoading) {
            item(key = "pc_lib_loading") {
                Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = A58Blue, modifier = Modifier.size(28.dp))
                }
            }
        } else if (filteredPcLibrary.isEmpty()) {
            item(key = "pc_lib_empty") {
                OutlinedButton(
                    onClick = onLoadPcLibrary,
                    border = BorderStroke(1.dp, A58Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Folder, contentDescription = null, tint = A58Blue, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Explorar Biblioteca do PC", color = A58TextPrimary)
                }
            }
        } else {
            itemsIndexed(filteredPcLibrary.take(80), key = { _, t -> "pclib_${t.relPath}" }) { index, track ->
                TrackListItem(
                    track = track,
                    isCurrent = pcState.currentTrack?.relPath == track.relPath,
                    onClick = { onPlayPcLibraryTracks(filteredPcLibrary, index) }
                )
            }
        }

        // 6. Shutdown / Block Network button
        item(key = "shutdown_network") {
            Spacer(modifier = Modifier.height(6.dp))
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
                    text = "Desligar (Bloquear Rede)",
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun OutputTargetCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    accent: Color,
    softAccent: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(A58Tokens.CardRadius))
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(A58Tokens.CardRadius),
        color = if (selected) softAccent else A58Surface,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) accent else A58Border
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) accent else A58TextSecondary,
                modifier = Modifier.size(26.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = if (selected) accent else A58TextPrimary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = A58TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun UsbFolderSyncCard(
    syncState: FolderSyncState,
    selectedDirection: SyncDirection,
    usbOnly: Boolean,
    onSelectDirection: (SyncDirection) -> Unit,
    onToggleUsbOnly: (Boolean) -> Unit,
    onCheckUsbStatus: () -> Unit,
    onStartSync: () -> Unit,
    onCancelSync: () -> Unit
) {
    val directionOptions = listOf(
        SyncDirection.BOTH to "PC ↔ Celular",
        SyncDirection.PC_TO_PHONE to "PC → Celular",
        SyncDirection.PHONE_TO_PC to "Celular → PC"
    )

    Surface(
        shape = RoundedCornerShape(A58Tokens.CardRadius),
        color = A58Surface,
        border = BorderStroke(
            1.dp,
            if (syncState.isRunning) A58Orange.copy(alpha = 0.6f) else A58Border
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header + USB status + refresh button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Usb,
                        contentDescription = null,
                        tint = if (syncState.usbAvailable) A58Success else A58TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Sincronização de Pasta via USB",
                            style = MaterialTheme.typography.titleMedium,
                            color = A58TextPrimary
                        )
                        val statusText = buildString {
                            append(if (syncState.usbAvailable) "Cabo USB conectado" else "Cabo USB não detectado")
                            if (syncState.activeTransport.isNotBlank()) {
                                append(" • ")
                                append(syncState.activeTransport)
                            }
                        }
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (syncState.usbAvailable) A58Success else A58TextSecondary
                        )
                    }
                }
                IconButton(
                    onClick = onCheckUsbStatus,
                    enabled = !syncState.isRunning,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Verificar cabo USB",
                        tint = A58TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Direction selector chips
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(directionOptions, key = { it.first.name }) { (dir, label) ->
                    val selected = dir == selectedDirection
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectDirection(dir) },
                        enabled = !syncState.isRunning,
                        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                        shape = RoundedCornerShape(A58Tokens.ChipRadius),
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = A58Background,
                            labelColor = A58TextSecondary,
                            selectedContainerColor = A58OrangeSoft,
                            selectedLabelColor = A58Orange
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = !syncState.isRunning,
                            selected = selected,
                            borderColor = A58Border,
                            selectedBorderColor = A58Orange.copy(alpha = 0.6f)
                        )
                    )
                }
            }

            // usbOnly toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Exigir cabo USB",
                        style = MaterialTheme.typography.titleSmall,
                        color = A58TextPrimary
                    )
                    Text(
                        text = if (usbOnly) {
                            "Apenas USB (mais rápido e sem gastar Wi-Fi)"
                        } else {
                            "Permite fallback via Wi-Fi se o cabo estiver desconectado"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = A58TextSecondary
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = usbOnly,
                    onCheckedChange = onToggleUsbOnly,
                    enabled = !syncState.isRunning,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = A58Orange
                    )
                )
            }

            // Progress while running
            if (syncState.isRunning) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = syncState.phase.ifBlank { "Sincronizando..." },
                            style = MaterialTheme.typography.labelLarge,
                            color = A58Orange,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (syncState.totalFiles > 0) {
                            Text(
                                text = "${syncState.completedFiles}/${syncState.totalFiles}",
                                style = MaterialTheme.typography.labelMedium,
                                color = A58TextPrimary
                            )
                        }
                    }

                    if (syncState.totalFiles > 0) {
                        val progress = (syncState.completedFiles.toFloat() / syncState.totalFiles.toFloat())
                            .coerceIn(0f, 1f)
                        LinearProgressIndicator(
                            progress = { progress },
                            color = A58Orange,
                            trackColor = A58Border,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )
                    } else {
                        LinearProgressIndicator(
                            color = A58Orange,
                            trackColor = A58Border,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )
                    }

                    if (syncState.currentFile.isNotBlank()) {
                        Text(
                            text = syncState.currentFile,
                            style = MaterialTheme.typography.bodySmall,
                            color = A58TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Text(
                        text = "↓ ${syncState.downloadedCount} baixado(s) • ↑ ${syncState.uploadedCount} enviado(s)",
                        style = MaterialTheme.typography.labelSmall,
                        color = A58TextSecondary
                    )
                }
            }

            if (!syncState.errorMessage.isNullOrBlank()) {
                Text(
                    text = syncState.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = A58Danger
                )
            } else if (!syncState.isRunning && !syncState.lastSummary.isNullOrBlank()) {
                Text(
                    text = syncState.lastSummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = A58Success
                )
            }

            // Action button: Sync Now / Cancel
            if (syncState.isRunning) {
                OutlinedButton(
                    onClick = onCancelSync,
                    border = BorderStroke(1.dp, A58Danger),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = null,
                        tint = A58Danger,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Cancelar",
                        color = A58Danger,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            } else {
                Button(
                    onClick = onStartSync,
                    colors = ButtonDefaults.buttonColors(containerColor = A58Orange),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Sync,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Sincronizar Agora (PC ↔ Celular)",
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Preview(name = "PC Control Screen", showBackground = true, backgroundColor = 0xFF0F1117, heightDp = 1180)
@Composable
private fun PcControlScreenPreview() {
    A58PlayerTheme {
        PcControlScreen(
            outputTarget = OutputTarget.PC,
            pcState = PreviewSamples.playingPcState,
            phoneIp = "192.168.1.15",
            discoveredPcName = "DESKTOP-A58",
            isSwitchingOutput = false,
            pcLibrary = PreviewSamples.tracks,
            isPcLibraryLoading = false,
            pcLibraryError = null,
            syncState = FolderSyncState(
                isRunning = false,
                usbAvailable = true,
                activeTransport = "USB",
                lastSummary = "Tudo sincronizado • 0 pendente(s)"
            ),
            onSwitchOutput = {},
            onSetPcVolume = {},
            onJumpPcQueueIndex = {},
            onPullFromPc = {},
            onPushToPc = {},
            onRefreshPc = {},
            onDiscoverPc = {},
            onLoadPcLibrary = {},
            onPlayPcLibraryTracks = { _, _ -> },
            onCheckUsbStatus = {},
            onStartSync = { _, _ -> },
            onCancelSync = {},
            onShutdownNetwork = {}
        )
    }
}

@Preview(name = "PC Control (USB Sync Running)", showBackground = true, backgroundColor = 0xFF0F1117, heightDp = 420)
@Composable
private fun UsbSyncRunningPreview() {
    A58PlayerTheme {
        Box(modifier = Modifier.background(A58Background).padding(16.dp)) {
            UsbFolderSyncCard(
                syncState = FolderSyncState(
                    isRunning = true,
                    usbAvailable = true,
                    activeTransport = "USB",
                    phase = "Baixando faixas...",
                    currentFile = "Synthwave/Midnight Drive.mp3",
                    completedFiles = 12,
                    totalFiles = 20,
                    downloadedCount = 9,
                    uploadedCount = 3
                ),
                selectedDirection = SyncDirection.BOTH,
                usbOnly = true,
                onSelectDirection = {},
                onToggleUsbOnly = {},
                onCheckUsbStatus = {},
                onStartSync = {},
                onCancelSync = {}
            )
        }
    }
}
