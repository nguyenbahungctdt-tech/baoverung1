package com.baoverung.app.gnss.raw

import kotlin.math.sin

class ForestryCanopyFilter(
    private var minCn0DbHz: Float = 22.0f,
    private var minElevationDeg: Float = 15.0f
) {
    /**
     * Filters out satellites obscured by dense forest canopy or heavily corrupted by multipath,
     * and assigns precision weighting factors to surviving raw measurements.
     */
    fun filterEpoch(epoch: RoverGnssEpoch): RoverGnssEpoch {
        val filteredObservations = mutableListOf<RoverRawObservation>()

        for (obs in epoch.observations) {
            // Filter out low C/N0 under dense canopy
            if (obs.cn0DbHz < minCn0DbHz) continue

            // Filter out low elevation angles under trunk canopy layer
            if (obs.elevationDeg > 0 && obs.elevationDeg < minElevationDeg) continue

            // Compute weight w_s based on C/N0 and elevation angle
            val elRad = Math.toRadians(if (obs.elevationDeg > 0) obs.elevationDeg.toDouble() else 45.0)
            val sinEl = sin(elRad)
            val cn0Linear = Math.pow(10.0, (obs.cn0DbHz - 30.0) / 10.0)
            val weight = (sinEl * sinEl) * cn0Linear

            filteredObservations.add(
                obs.copy(observationWeight = weight.coerceIn(0.1, 10.0))
            )
        }

        return epoch.copy(observations = filteredObservations)
    }

    fun updateThresholds(minCn0: Float, minElevation: Float) {
        this.minCn0DbHz = minCn0
        this.minElevationDeg = minElevation
    }
}
