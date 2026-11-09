package com.baoverung.app.gnss.rtcm

data class NtripConfig(
    val host: String = "14.225.252.12", // Default example or VNGEONET / Local CORS
    val port: Int = 2101,
    val mountpoint: String = "VRS_RTCM32",
    val username: String = "",
    val password: String = "",
    val autoConnect: Boolean = false,
    val enableDgps: Boolean = true
)

sealed class NtripStatus {
    object Disconnected : NtripStatus()
    object Connecting : NtripStatus()
    data class Connected(val mountpoint: String, val bytesReceived: Long) : NtripStatus()
    data class Error(val message: String) : NtripStatus()
}

data class BaseStationInfo(
    val stationId: Int = 0,
    val ecefX: Double = 0.0,
    val ecefY: Double = 0.0,
    val ecefZ: Double = 0.0,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val altitude: Double = 0.0,
    val lastUpdateEpochMs: Long = 0L
)

enum class GnssConstellationType {
    GPS, GLONASS, GALILEO, BEIDOU, QZSS, UNKNOWN
}

data class RtcmSatelliteObs(
    val svid: Int,
    val constellation: GnssConstellationType,
    val pseudorangeMeters: Double,
    val carrierPhaseMeters: Double,
    val dopplerHz: Float = 0f,
    val cn0DbHz: Float = 0f,
    val lockTimeSec: Float = 0f,
    val isL1: Boolean = true
)

data class RtcmEpoch(
    val baseStationId: Int,
    val epochTimeMs: Long,
    val observations: List<RtcmSatelliteObs> = emptyList()
)
