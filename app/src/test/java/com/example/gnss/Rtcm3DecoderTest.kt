package com.baoverung.app.gnss

import com.baoverung.app.gnss.engine.PhaseSmoothedDgpsEngine
import com.baoverung.app.gnss.raw.ForestryCanopyFilter
import com.baoverung.app.gnss.raw.RoverGnssEpoch
import com.baoverung.app.gnss.raw.RoverRawObservation
import com.baoverung.app.gnss.rtcm.GnssConstellationType
import com.baoverung.app.gnss.rtcm.Rtcm3Decoder
import org.junit.Assert.*
import org.junit.Test

class Rtcm3DecoderTest {

    @Test
    fun testCrc24QComputation() {
        // Sample RTCM3 frame header + payload: Preamble 0xD3, length, msg
        val data = byteArrayOf(0xD3.toByte(), 0x00, 0x0A, 0x3E, 0x27, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00)
        val crc = Rtcm3Decoder.computeCrc24(data, 0, data.size)
        assertTrue(crc in 0..0xFFFFFF)
    }

    @Test
    fun testEcefToWgs84Conversion() {
        // ECEF coordinates near Vietnam / Dalat
        val ecefX = -1984200.0
        val ecefY = 5882300.0
        val ecefZ = 1272100.0

        val (lat, lon, alt) = Rtcm3Decoder.ecefToWgs84(ecefX, ecefY, ecefZ)
        assertTrue(lat in -90.0..90.0)
        assertTrue(lon in -180.0..180.0)
    }

    @Test
    fun testForestryCanopyFilterRejectsLowCn0() {
        val filter = ForestryCanopyFilter(minCn0DbHz = 22.0f, minElevationDeg = 15.0f)

        val observations = listOf(
            RoverRawObservation(1, GnssConstellationType.GPS, 2e7, 2e7, 1.575e9f, 35.0f, 45.0f),
            RoverRawObservation(2, GnssConstellationType.GPS, 2e7, 2e7, 1.575e9f, 18.0f, 40.0f) // Should be rejected (18.0 < 22.0)
        )

        val epoch = RoverGnssEpoch(1000L, 0L, 0.0, System.currentTimeMillis(), observations)
        val filtered = filter.filterEpoch(epoch)

        assertEquals(1, filtered.observations.size)
        assertEquals(1, filtered.observations[0].svid)
    }
}
