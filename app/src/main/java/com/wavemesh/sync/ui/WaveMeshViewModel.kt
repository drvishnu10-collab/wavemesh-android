package com.wavemesh.sync.ui

import android.app.Application
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import com.wavemesh.sync.audio.BluetoothSyncManager
import com.wavemesh.sync.audio.SpeakerProfile
import com.wavemesh.sync.audio.SyncAudioEngine
import com.wavemesh.sync.network.LanRelaySyncEngine

class WaveMeshViewModel(app: Application) : AndroidViewModel(app) {

    val bluetoothManager = BluetoothSyncManager(app)
    val audioEngine = SyncAudioEngine()
    val lanRelay = LanRelaySyncEngine(app)

    val speakers = bluetoothManager.speakers
    val auracastSupported = bluetoothManager.auracastSupported
    val broadcastActive = bluetoothManager.broadcastActive

    fun scanConnectedSpeakers() {
        bluetoothManager.refreshConnectedBluetoothSpeakers()
    }

    fun toggleAuracastBroadcast(enable: Boolean, broadcastName: String, passphrase: String?) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (enable) {
                bluetoothManager.startAuracastBroadcast(broadcastName, passphrase)
            } else {
                bluetoothManager.stopAuracastBroadcast()
            }
        }
    }

    fun adjustSpeakerTrim(speakerId: String, trimMs: Int) {
        bluetoothManager.updateSpeakerTrim(speakerId, trimMs)
    }

    fun playCalibrationPing(speaker: SpeakerProfile) {
        val maxLatency = speakers.value.maxOfOrNull { it.baseLatencyMs } ?: speaker.baseLatencyMs
        val delay = audioEngine.computeHoldbackDelayMs(
            thisSpeakerLatencyMs = speaker.baseLatencyMs,
            maxGroupLatencyMs = maxLatency,
            manualTrimMs = speaker.trimMs
        )
        audioEngine.emitCalibrationPing(delay)
    }

    override fun onCleared() {
        audioEngine.stop()
        lanRelay.stop()
        super.onCleared()
    }
}
