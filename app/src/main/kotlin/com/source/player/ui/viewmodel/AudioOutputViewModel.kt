package com.source.player.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.source.player.data.freebox.api.DellSpeakerDto
import com.source.player.service.AudioOutputDevice
import com.source.player.service.AudioOutputManager
import com.source.player.service.DellOutput
import com.source.player.service.DeviceCategory
import com.source.player.service.PlaybackController
import com.source.player.service.SonosManager
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class AudioOutputViewModel
@Inject
constructor(
        private val audioOutputManager: AudioOutputManager,
        private val sonosManager: SonosManager,
        private val playbackController: PlaybackController,
        private val dellOutput: DellOutput,
) : ViewModel() {

    val availableDevices: StateFlow<List<AudioOutputDevice>> = audioOutputManager.availableDevices

    /** The Dell's speaker while music goes there, else what the phone reports. */
    val activeDevice: StateFlow<AudioOutputDevice?> =
            combine(audioOutputManager.activeDevice, dellOutput.route, dellOutput.state) { device, route, dell ->
                if (!route.onDell) return@combine device
                val dto = dell?.dto
                val speaker = dto?.speakers?.firstOrNull { it.address == dto.output }?.name
                AudioOutputDevice(
                        id = DELL_DEVICE_ID,
                        name = if (speaker != null) "Dell \u00B7 $speaker" else "Dell",
                        type = DeviceCategory.BLUETOOTH,
                        rawType = -1,
                        isActive = true,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), audioOutputManager.activeDevice.value)

    // ---- Speakers of the home server ----

    val dellAvailable = dellOutput.isAvailable.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
    val dellState = dellOutput.state
    val dellActive =
            dellOutput.route
                    .map { it.onDell }
                    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), dellOutput.isActive)
    val dellBusySpeaker = dellOutput.busySpeaker
    val dellNotice = dellOutput.notice

    fun playOnDell(speaker: DellSpeakerDto) {
        if (sonosManager.activeDevice.value != null) playbackController.deactivateSonos()
        if (audioOutputManager.activeDevice.value?.routeId != null) audioOutputManager.resetToDefault()
        if (speaker.paired) dellOutput.playOn(speaker.address) else dellOutput.pairAndPlayOn(speaker.address)
    }

    fun disconnectDellSpeaker(speaker: DellSpeakerDto) = dellOutput.disconnect(speaker.address)

    fun forgetDellSpeaker(speaker: DellSpeakerDto) = dellOutput.forget(speaker.address)

    fun searchDellSpeakers() = dellOutput.search()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    fun selectDevice(device: AudioOutputDevice) {
        val routeId = device.routeId
        if (routeId != null && routeId.startsWith("sonos:")) {
            // Route audio to Sonos via UPnP
            val sonosId = routeId.removePrefix("sonos:")
            val sonosDevice =
                    sonosManager.devices.value.firstOrNull { it.id == sonosId } ?: return
            viewModelScope.launch {
                dellOutput.handOver()
                playbackController.activateSonos(sonosDevice)
            }
        } else {
            // If we were on Sonos, deactivate it first
            if (sonosManager.activeDevice.value != null) {
                playbackController.deactivateSonos()
            }
            // A Cast session takes over from the Dell by itself (SourcePlaybackService).
            if (routeId == null) dellOutput.leave()
            // Local hardware or MediaRouter (Chromecast handled by CastPlayer listener)
            audioOutputManager.switchTo(device.id)
        }
    }

    // Keep old Int-based overload for any existing callers
    fun selectDevice(deviceId: Int) {
        val device = availableDevices.value.firstOrNull { it.id == deviceId } ?: return
        selectDevice(device)
    }

    /** Active route discovery is on only while the output picker sheet is visible. */
    fun setActiveDiscovery(active: Boolean) {
        audioOutputManager.setActiveDiscovery(active)
        dellOutput.setPickerOpen(active)
    }

    fun resetToDefault() {
        if (sonosManager.activeDevice.value != null) {
            playbackController.deactivateSonos()
        }
        dellOutput.leave()
        audioOutputManager.resetToDefault()
    }

    /** Scan for all devices (local hardware + Sonos). Shows a spinner in the UI. */
    fun scanAll() {
        viewModelScope.launch {
            _isScanning.value = true
            sonosManager.discover()
            // Give SSDP a few seconds to gather responses, then stop spinner
            delay(5_000)
            _isScanning.value = false
        }
    }

    private companion object {
        const val DELL_DEVICE_ID = -2
    }
}
