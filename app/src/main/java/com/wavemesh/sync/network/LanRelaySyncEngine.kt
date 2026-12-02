package com.wavemesh.sync.network

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.nio.ByteBuffer

data class ClockSyncResult(
    val rttMs: Double,
    val clockOffsetMs: Double
)

class LanRelaySyncEngine(private val context: Context) {

    companion object {
        const val SERVICE_TYPE = "_wavemesh._udp."
        const val SYNC_PORT = 41234
    }

    private val nsdManager = context.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _clockSync = MutableStateFlow(ClockSyncResult(0.0, 0.0))
    val clockSync: StateFlow<ClockSyncResult> = _clockSync

    private var registrationListener: NsdManager.RegistrationListener? = null
    private var serverJob: Job? = null

    fun startHostClockResponder(roomName: String) {
        registerNsdService(roomName)
        serverJob?.cancel()
        serverJob = scope.launch {
            DatagramSocket(SYNC_PORT).use { socket ->
                val buf = ByteArray(32)
                while (isActive) {
                    val packet = DatagramPacket(buf, buf.size)
                    socket.receive(packet)
                    val t2 = System.currentTimeMillis()
                    val t1 = ByteBuffer.wrap(packet.data, 0, 8).long
                    val t3 = System.currentTimeMillis()

                    val reply = ByteBuffer.allocate(24)
                        .putLong(t1)
                        .putLong(t2)
                        .putLong(t3)
                        .array()

                    socket.send(DatagramPacket(reply, reply.size, packet.address, packet.port))
                }
            }
        }
    }

    suspend fun calibrateAgainstHost(hostAddress: InetAddress, rounds: Int = 7): ClockSyncResult =
        withContext(Dispatchers.IO) {
            val samples = mutableListOf<ClockSyncResult>()
            DatagramSocket().use { socket ->
                socket.soTimeout = 1000
                repeat(rounds) {
                    val t1 = System.currentTimeMillis()
                    val req = ByteBuffer.allocate(8).putLong(t1).array()
                    socket.send(DatagramPacket(req, req.size, hostAddress, SYNC_PORT))

                    val respBuf = ByteArray(24)
                    val respPacket = DatagramPacket(respBuf, respBuf.size)
                    socket.receive(respPacket)
                    val t4 = System.currentTimeMillis()

                    val bb = ByteBuffer.wrap(respBuf)
                    val rT1 = bb.long
                    val t2 = bb.long
                    val t3 = bb.long

                    val rtt = ((t4 - rT1) - (t3 - t2)).toDouble()
                    val offset = (((t2 - rT1) + (t3 - t4)) / 2.0)
                    samples.add(ClockSyncResult(rttMs = rtt, clockOffsetMs = offset))
                    delay(45)
                }
            }
            val best = samples.minByOrNull { it.rttMs } ?: ClockSyncResult(0.0, 0.0)
            _clockSync.value = best
            best
        }

    private fun registerNsdService(roomName: String) {
        val info = NsdServiceInfo().apply {
            serviceName = "WaveMesh-$roomName"
            serviceType = SERVICE_TYPE
            port = SYNC_PORT
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(serviceInfo: NsdServiceInfo) {}
            override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
            override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) {}
            override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
        }
        registrationListener = listener
        nsdManager.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener)
    }

    fun stop() {
        serverJob?.cancel()
        registrationListener?.let {
            try {
                nsdManager.unregisterService(it)
            } catch (_: Exception) {
            }
        }
    }
}
