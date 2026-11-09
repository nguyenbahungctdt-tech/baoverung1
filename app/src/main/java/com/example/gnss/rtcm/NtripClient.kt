package com.baoverung.app.gnss.rtcm

import android.util.Base64
import android.util.Log
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.util.Locale

class NtripClient(
    private val rtcm3Decoder: Rtcm3Decoder = Rtcm3Decoder()
) {
    private val TAG = "NtripClient"

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var job: Job? = null
    private var socket: Socket? = null

    private val _status = MutableStateFlow<NtripStatus>(NtripStatus.Disconnected)
    val status: StateFlow<NtripStatus> = _status

    private val _latestBaseInfo = MutableStateFlow<BaseStationInfo?>(null)
    val latestBaseInfo: StateFlow<BaseStationInfo?> = _latestBaseInfo

    private val _latestEpoch = MutableStateFlow<RtcmEpoch?>(null)
    val latestEpoch: StateFlow<RtcmEpoch?> = _latestEpoch

    fun connect(config: NtripConfig) {
        disconnect()
        job = scope.launch {
            _status.value = NtripStatus.Connecting
            var bytesReceivedTotal = 0L

            try {
                val socket = Socket()
                this@NtripClient.socket = socket
                socket.connect(InetSocketAddress(config.host, config.port), 10000)

                val output: OutputStream = socket.getOutputStream()
                val input: InputStream = socket.getInputStream()

                // Send HTTP / NTRIP Handshake Request
                val requestBuilder = StringBuilder()
                requestBuilder.append("GET /${config.mountpoint} HTTP/1.1\r\n")
                requestBuilder.append("Host: ${config.host}:${config.port}\r\n")
                requestBuilder.append("User-Agent: NTRIP BvrAndroid/1.9\r\n")
                requestBuilder.append("NTRIP-Version: Ntrip/2.0\r\n")
                requestBuilder.append("Accept: */*\r\n")
                requestBuilder.append("Connection: close\r\n")

                if (config.username.isNotEmpty()) {
                    val auth = "${config.username}:${config.password}"
                    val encodedAuth = Base64.encodeToString(auth.toByteArray(), Base64.NO_WRAP)
                    requestBuilder.append("Authorization: Basic $encodedAuth\r\n")
                }
                requestBuilder.append("\r\n")

                output.write(requestBuilder.toString().toByteArray())
                output.flush()

                // Read HTTP Response Header
                val headerBuffer = ByteArray(1024)
                val headerBytesRead = input.read(headerBuffer)
                if (headerBytesRead <= 0) {
                    _status.value = NtripStatus.Error("Caster closed connection immediately")
                    return@launch
                }

                val responseStr = String(headerBuffer, 0, headerBytesRead)
                Log.d(TAG, "NTRIP Response: $responseStr")

                if (!responseStr.contains("200 OK") && !responseStr.contains("ICY 200")) {
                    val firstLine = responseStr.lines().firstOrNull() ?: "HTTP Error"
                    _status.value = NtripStatus.Error("Lỗi kết nối Caster: $firstLine")
                    return@launch
                }

                _status.value = NtripStatus.Connected(config.mountpoint, 0)

                // Read RTCM3 Stream
                val buffer = ByteArray(4096)
                while (isActive && !socket.isClosed) {
                    val read = input.read(buffer)
                    if (read < 0) break

                    bytesReceivedTotal += read
                    _status.value = NtripStatus.Connected(config.mountpoint, bytesReceivedTotal)

                    rtcm3Decoder.decodeStream(
                        buffer = buffer,
                        bytesRead = read,
                        onBaseStationDecoded = { baseInfo ->
                            _latestBaseInfo.value = baseInfo
                        },
                        onEpochDecoded = { epoch ->
                            _latestEpoch.value = epoch
                        }
                    )
                }

            } catch (e: Exception) {
                Log.e(TAG, "NTRIP Connection error", e)
                if (isActive) {
                    _status.value = NtripStatus.Error("Lỗi kết nối: ${e.localizedMessage}")
                }
            } finally {
                closeSocket()
                if (_status.value !is NtripStatus.Error) {
                    _status.value = NtripStatus.Disconnected
                }
            }
        }
    }

    /**
     * Sends periodic NMEA GGA location string back to NTRIP Caster (required for VRS/Near mountpoints).
     */
    fun sendNmeaGgaPosition(latitude: Double, longitude: Double, altitude: Double) {
        scope.launch {
            try {
                val currentSocket = socket
                if (currentSocket != null && currentSocket.isConnected && !currentSocket.isClosed) {
                    val gga = formatNmeaGga(latitude, longitude, altitude)
                    val output = currentSocket.getOutputStream()
                    output.write(gga.toByteArray())
                    output.flush()
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to send NMEA GGA position to Caster", e)
            }
        }
    }

    private fun formatNmeaGga(lat: Double, lon: Double, alt: Double): String {
        val latDeg = lat.toInt()
        val latMin = (Math.abs(lat) - Math.abs(latDeg)) * 60.0
        val latNs = if (lat >= 0) "N" else "S"

        val lonDeg = lon.toInt()
        val lonMin = (Math.abs(lon) - Math.abs(lonDeg)) * 60.0
        val lonEw = if (lon >= 0) "E" else "W"

        val rawBody = String.format(
            Locale.US,
            "GPGGA,120000.00,%02d%07.4f,%s,%03d%07.4f,%s,1,08,1.0,%.1f,M,0.0,M,,",
            Math.abs(latDeg), latMin, latNs, Math.abs(lonDeg), lonMin, lonEw, alt
        )

        var checksum = 0
        for (ch in rawBody) {
            checksum = checksum xor ch.code
        }
        return String.format(Locale.US, "$%s*%02X\r\n", rawBody, checksum)
    }

    fun disconnect() {
        job?.cancel()
        job = null
        closeSocket()
        _status.value = NtripStatus.Disconnected
    }

    private fun closeSocket() {
        try {
            socket?.close()
        } catch (ignored: Exception) {
        }
        socket = null
    }
}
