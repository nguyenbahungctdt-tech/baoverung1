package com.baoverung.app.gnss.raw

import com.baoverung.app.gnss.rtcm.GnssConstellationType

data class RoverRawObservation(
    val svid: Int,
    val constellation: GnssConstellationType,
    val pseudorangeMeters: Double,
    val carrierPhaseMeters: Double,
    val carrierFrequencyHz: Float,
    val cn0DbHz: Float,
    val elevationDeg: Float = 0f,
    val azimuthDeg: Float = 0f,
    val hasCycleSlip: Boolean = false,
    val isValidPhase: Boolean = false,
    val observationWeight: Double = 1.0
)

data class RoverGnssEpoch(
    val timeNanos: Long,
    val fullBiasNanos: Long,
    val biasNanos: Double,
    val utcTimestampMs: Long,
    val observations: List<RoverRawObservation> = emptyList()
)
