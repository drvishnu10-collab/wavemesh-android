package com.wavemesh.sync.audio

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.content.Context
import android.content.Intent
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AudioCodec(val label: String, val typicalLatencyMs: Int) {
    LE_LC3("LE Audio (LC3)", 24),
    APTX_LL("aptX Adaptive / LL", 42),
    APTX_HD("aptX HD", 115),
    AAC("AAC (A2DP)", 145),
    SBC("SBC (Classic A2DP)", 210)
}

data class SpeakerProfile(
    val id: String,
    val name: String,
    val address: String = "",
    val codec: AudioCodec = AudioCodec.AAC,
    val baseLatencyMs: Int = codec.typicalLatencyMs,
    val trimMs: Int = 0,
    val isLeAudioCapable: Boolean = false,
    val isConnected: Boolean = true
)

class BluetoothSyncManager(private val context: Context) {

    private val bluetoothManager =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
    private val adapter: BluetoothAdapter? = bluetoothManager.adapter
    private val audioManager =
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val _speakers = MutableStateFlow<List<SpeakerProfile>>(
        listOf(
        SpeakerProfile(id = "spk-jbl-auracast", name = "JBL Charge 5 Auracast", codec = AudioCodec.LE_LC3, baseLatencyMs = 24, trimMs = 0),
        SpeakerProfile(id = "spk-jbl-flip6", name = "JBL Flip 6 (Kitchen)", codec = AudioCodec.AAC, baseLatencyMs = 145, trimMs = 0),
        SpeakerProfile(id = "spk-marshall", name = "Marshall Emberton II", codec = AudioCodec.SBC, baseLatencyMs = 210, trimMs = 0)
        )
    )
    val speakers: StateFlow<List<SpeakerProfile>> = _speakers.asStateFlow()

    private val _auracastSupported = MutableStateFlow(checkAuracastSupport())
    val auracastSupported: StateFlow<Boolean> = _auracastSupported.asStateFlow()

    private val _broadcastActive = MutableStateFlow(false)
    val broadcastActive: StateFlow<Boolean> = _broadcastActive.asStateFlow()

    fun checkAuracastSupport(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        val bt = adapter ?: return false
        return bt.isLeAudioSupported == BluetoothStatusCodes.FEATURE_SUPPORTED &&
            bt.isLeAudioBroadcastSourceSupported == BluetoothStatusCodes.FEATURE_SUPPORTED
    }

    @SuppressLint("MissingPermission")
    fun refreshConnectedBluetoothSpeakers() {
        val outputDevices = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val btOutputs = outputDevices.filter {
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    (it.type == AudioDeviceInfo.TYPE_BLE_SPEAKER ||
                        it.type == AudioDeviceInfo.TYPE_BLE_HEADSET))
        }

        val discovered = btOutputs.map { dev ->
            val isBle = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                (dev.type == AudioDeviceInfo.TYPE_BLE_SPEAKER ||
                    dev.type == AudioDeviceInfo.TYPE_BLE_HEADSET)
            val codec = if (isBle) AudioCodec.LE_LC3 else AudioCodec.AAC
            SpeakerProfile(
                id = "bt-${dev.id}",
                name = dev.productName?.toString() ?: "Bluetooth Speaker",
                address = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) dev.address else "",
                codec = codec,
                baseLatencyMs = codec.typicalLatencyMs,
                isLeAudioCapable = isBle,
                isConnected = true
            )
        }

        if (discovered.isNotEmpty()) {
            _speakers.value = discovered
        }
    }

    fun startAuracastBroadcast(broadcastName: String, passphrase: String?) {
        _broadcastActive.value = true
        val bt = adapter ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                val broadcastProfileId = BluetoothProfile::class.java
                    .getField("LE_AUDIO_BROADCAST")
                    .getInt(null)
                bt.getProfileProxy(context, object : BluetoothProfile.ServiceListener {
                    override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                        // System-privileged devices bind LE_AUDIO_BROADCAST here
                    }
                    override fun onServiceDisconnected(profile: Int) {
                        _broadcastActive.value = false
                    }
                }, broadcastProfileId)
            } catch (_: Exception) {
                val intent = Intent(Settings.ACTION_BLUETOOTH_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            }
        }
    }

    fun stopAuracastBroadcast() {
        _broadcastActive.value = false
    }

    fun updateSpeakerTrim(speakerId: String, trimMs: Int) {
        _speakers.value = _speakers.value.map {
            if (it.id == speakerId) it.copy(trimMs = trimMs.coerceIn(-100, 100)) else it
        }
    }
}
