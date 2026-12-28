package com.source.player.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.source.player.data.freebox.api.DellSpeakerDto
import com.source.player.ui.icons.AppIcons
import com.source.player.ui.viewmodel.AudioOutputViewModel

/** The output picker with everything it needs; opened from the player and from Settings. */
@Composable
fun AudioOutputPicker(onDismiss: () -> Unit, vm: AudioOutputViewModel = hiltViewModel()) {
    val devices by vm.availableDevices.collectAsStateWithLifecycle()
    val activeDevice by vm.activeDevice.collectAsStateWithLifecycle()
    val isScanning by vm.isScanning.collectAsStateWithLifecycle()
    val dellAvailable by vm.dellAvailable.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { vm.scanAll() }
    // Active route discovery (Cast/mDNS scanning) and the link to the Dell only while open.
    DisposableEffect(Unit) {
        vm.setActiveDiscovery(true)
        onDispose { vm.setActiveDiscovery(false) }
    }
    AudioOutputSheet(
            devices = devices,
            activeDevice = activeDevice,
            isScanning = isScanning,
            onScanClicked = { vm.scanAll() },
            onDeviceSelected = { vm.selectDevice(it) },
            onDismiss = onDismiss,
            header = { if (dellAvailable) DellSpeakers(vm) },
    )
}

/** Speakers of the home server: play there, disconnect, pair a new one, forget one. */
@Composable
private fun DellSpeakers(vm: AudioOutputViewModel) {
    val state by vm.dellState.collectAsStateWithLifecycle()
    val active by vm.dellActive.collectAsStateWithLifecycle()
    val busy by vm.dellBusySpeaker.collectAsStateWithLifecycle()
    val notice by vm.dellNotice.collectAsStateWithLifecycle()
    var forgetting by remember { mutableStateOf<DellSpeakerDto?>(null) }

    val dto = state?.dto
    Text(
            "Dell (music plays without the phone)",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(vertical = 8.dp),
    )
    notice?.let {
        Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(bottom = 4.dp),
        )
    }
    if (dto == null) {
        if (notice == null) CircularProgressIndicator(Modifier.padding(8.dp).size(20.dp), strokeWidth = 2.dp)
        return
    }
    for (speaker in dto.speakers) {
        SpeakerRow(
                speaker = speaker,
                isOutput = active && speaker.connected && speaker.address == dto.output,
                isBusy = busy == speaker.address,
                enabled = busy == null,
                onPlay = { vm.playOnDell(speaker) },
                onDisconnect = { vm.disconnectDellSpeaker(speaker) },
                onForget = { forgetting = speaker },
        )
    }
    ListItem(
            headlineContent = {
                Text(if (dto.searching) "Searching… put the speaker in pairing mode" else "Add a speaker")
            },
            leadingContent = {
                if (dto.searching) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                else Icon(AppIcons.Add, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            },
            modifier = Modifier.clickable(enabled = !dto.searching && busy == null) { vm.searchDellSpeakers() },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )

    forgetting?.let { speaker ->
        AlertDialog(
                onDismissRequest = { forgetting = null },
                title = { Text("Forget ${speaker.name}?") },
                text = { Text("The Dell will have to be paired with it again to use it.") },
                confirmButton = {
                    TextButton(
                            onClick = {
                                vm.forgetDellSpeaker(speaker)
                                forgetting = null
                            }
                    ) { Text("Forget") }
                },
                dismissButton = { TextButton(onClick = { forgetting = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SpeakerRow(
        speaker: DellSpeakerDto,
        isOutput: Boolean,
        isBusy: Boolean,
        enabled: Boolean,
        onPlay: () -> Unit,
        onDisconnect: () -> Unit,
        onForget: () -> Unit,
) {
    val tint =
            if (isOutput) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant
    ListItem(
            headlineContent = {
                Text(
                        speaker.name,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (isOutput) FontWeight.Bold else FontWeight.Normal,
                )
            },
            supportingContent = {
                Text(
                        when {
                            isBusy -> "Please wait…"
                            isOutput -> "Playing here"
                            speaker.connected -> "Connected · tap to play here"
                            speaker.paired -> "Tap to connect and play here"
                            else -> "New · tap to pair and play here"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            leadingContent = {
                if (isBusy) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                else Icon(AppIcons.Speaker, null, tint = tint)
            },
            trailingContent = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (speaker.connected) {
                        TextButton(onClick = onDisconnect, enabled = enabled) { Text("Disconnect") }
                    } else if (speaker.paired) {
                        TextButton(onClick = onForget, enabled = enabled) { Text("Forget") }
                    }
                }
            },
            modifier = Modifier.clickable(enabled = enabled && !isOutput, onClick = onPlay),
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}
