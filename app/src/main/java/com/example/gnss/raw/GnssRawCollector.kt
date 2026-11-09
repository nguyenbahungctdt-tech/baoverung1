package com.baoverung.app.gnss.raw

import android.annotation.SuppressLint
import android.content.Context
import android.location.GnssMeasurement
import android.location.GnssMeasurementsEvent
import android.location.GnssStatus
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.annotation.RequiresApi
import com.baoverung.app.gnss.rtcm.GnssConstellationType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class GnssRawCollector(private val context: Context) {

    private val TAG = "GnssRawCollector"
    private val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    private val _latestEpoch = MutableStateFlow<RoverGnssEpoch?>(null)
    val latestEpoch: StateFlow<RoverGnssEpoch?> = _latestEpoch

    private var gnssMeasurementsCallback: GnssMeasurementsEvent.Callback? = null
    private var isRegistered = false

    private val speedOfLight = 299792458.0 // m/s
    private val nsToS = 1e-9

    @SuppressLint("MissingPermission")
    fun startCollecting() {
        if (isRegistered || Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return

        gnssMeasurementsCallback = object : GnssMeasurementsEvent.Callback() {
            override fun onGnssMeasurementsReceived(event: GnssMeasurementsEvent) {
                processGnssMeasurements(event)
            }
        }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                locationManager.registerGnssMeasurementsCallback(
                    context.mainExecutor,
                    gnssMeasurementsCallback!!
                )
            } else {
                locationManager.registerGnssMeasurementsCallback(
                    gnssMeasurementsCallback!!,
                    Handler(Looper.getMainLooper())
                )
            }
            isRegistered = true
            Log.d(TAG, "GNSS Raw Measurements Collection started successfully")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to register GNSS measurements callback", e)
        }
    }

    fun stopCollecting() {
        if (!isRegistered || gnssMeasurementsCallback == null) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                locationManager.unregisterGnssMeasurementsCallback(gnssMeasurementsCallback!!)
            } catch (e: Exception) {
                Log.w(TAG, "Failed to unregister GNSS measurements callback", e)
            }
        }
        gnssMeasurementsCallback = null
        isRegistered = false
    }

    @RequiresApi(Build.VERSION_CODES.N)
    private fun processGnssMeasurements(event: GnssMeasurementsEvent) {
        val clock = event.clock
        val timeNanos = clock.timeNanos
        val fullBiasNanos = if (clock.hasFullBiasNanos()) clock.fullBiasNanos else 0L
        val biasNanos = if (clock.hasBiasNanos()) clock.biasNanos else 0.0

        // Receiver Hardware Time in seconds
        val rxTimeNanos = timeNanos - fullBiasNanos - biasNanos
        val rxTimeSec = rxTimeNanos * nsToS

        val observations = mutableListOf<RoverRawObservation>()

        for (measurement in event.measurements) {
            val state = measurement.state
            // Check if satellite time is valid
            val isTowValid = (state and GnssMeasurement.STATE_TOW_DECODED) != 0 ||
                    (state and GnssMeasurement.STATE_TOW_KNOWN) != 0 ||
                    (state and GnssMeasurement.STATE_GLO_TOD_DECODED) != 0

            if (!isTowValid) continue

            val svid = measurement.svid
            val constellation = mapConstellationType(measurement.constellationType)
            val svTimeNanos = measurement.receivedSvTimeNanos
            val svTimeSec = svTimeNanos * nsToS

            // Calculate Pseudorange: P = (t_rx - t_tx) * c
            var transitTimeSec = rxTimeSec - svTimeSec
            // Handle rollover / day boundary
            if (transitTimeSec < 0) {
                transitTimeSec += 604800.0 // 1 week in seconds
            }

            val pseudorangeMeters = transitTimeSec * speedOfLight
            if (pseudorangeMeters < 1e6 || pseudorangeMeters > 5e7) continue // Sanity check

            // Carrier Phase (Accumulated Delta Range)
            val adrMeters = measurement.accumulatedDeltaRangeMeters
            val adrState = measurement.accumulatedDeltaRangeState
            val isValidPhase = (adrState and GnssMeasurement.ADR_STATE_VALID) != 0
            val hasCycleSlip = (adrState and GnssMeasurement.ADR_STATE_CYCLE_SLIP) != 0

            val carrierFreqHz = if (measurement.hasCarrierFrequencyHz()) {
                measurement.carrierFrequencyHz
            } else {
                1575420000f // Default L1 frequency
            }

            observations.add(
                RoverRawObservation(
                    svid = svid,
                    constellation = constellation,
                    pseudorangeMeters = pseudorangeMeters,
                    carrierPhaseMeters = if (isValidPhase) adrMeters else pseudorangeMeters,
                    carrierFrequencyHz = carrierFreqHz,
                    cn0DbHz = measurement.cn0DbHz.toFloat(),
                    hasCycleSlip = hasCycleSlip,
                    isValidPhase = isValidPhase
                )
            )
        }

        if (observations.isNotEmpty()) {
            val epoch = RoverGnssEpoch(
                timeNanos = timeNanos,
                fullBiasNanos = fullBiasNanos,
                biasNanos = biasNanos,
                utcTimestampMs = System.currentTimeMillis(),
                observations = observations
            )
            _latestEpoch.value = epoch
        }
    }

    private fun mapConstellationType(type: Int): GnssConstellationType {
        return when (type) {
            GnssStatus.CONSTELLATION_GPS -> GnssConstellationType.GPS
            GnssStatus.CONSTELLATION_GLONASS -> GnssConstellationType.GLONASS
            GnssStatus.CONSTELLATION_GALILEO -> GnssConstellationType.GALILEO
            GnssStatus.CONSTELLATION_BEIDOU -> GnssConstellationType.BEIDOU
            GnssStatus.CONSTELLATION_QZSS -> GnssConstellationType.QZSS
            else -> GnssConstellationType.UNKNOWN
        }
    }
}
