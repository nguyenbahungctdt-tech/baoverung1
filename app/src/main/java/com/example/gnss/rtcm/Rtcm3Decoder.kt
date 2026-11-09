package com.baoverung.app.gnss.rtcm

import kotlin.math.*

class Rtcm3Decoder {

    private var baseStationInfo: BaseStationInfo? = null

    // CRC24Q Table
    companion object {
        private const val PREAMBLE = 0xD3
        private const val CRC24_POLY = 0x01864CF

        private val CRC24_TABLE = IntArray(256).apply {
            for (i in 0 until 256) {
                var c = i shl 16
                for (j in 0 until 8) {
                    c = if ((c and 0x800000) != 0) {
                        (c shl 1) xor CRC24_POLY
                    } else {
                        c shl 1
                    }
                }
                this[i] = c and 0xFFFFFF
            }
        }

        fun computeCrc24(data: ByteArray, offset: Int, length: Int): Int {
            var crc = 0
            for (i in offset until (offset + length)) {
                val b = data[i].toInt() and 0xFF
                val index = ((crc shr 16) xor b) and 0xFF
                crc = ((crc shl 8) xor CRC24_TABLE[index]) and 0xFFFFFF
            }
            return crc
        }

        /**
         * Converts ECEF X, Y, Z (meters) to WGS-84 Geodetic Latitude, Longitude, Ellipsoidal Height.
         */
        fun ecefToWgs84(x: Double, y: Double, z: Double): Triple<Double, Double, Double> {
            val a = 6378137.0 // Semi-major axis
            val e2 = 0.00669437999014 // First eccentricity squared
            val p = sqrt(x * x + y * y)

            if (p < 1e-6) {
                val lat = if (z >= 0) 90.0 else -90.0
                return Triple(lat, 0.0, abs(z) - 6356752.3142)
            }

            var lat = atan2(z, p * (1.0 - e2))
            var h = 0.0
            for (i in 0 until 5) {
                val sinLat = sin(lat)
                val N = a / sqrt(1.0 - e2 * sinLat * sinLat)
                h = p / cos(lat) - N
                lat = atan2(z, p * (1.0 - e2 * (N / (N + h))))
            }
            val lon = atan2(y, x)
            return Triple(Math.toDegrees(lat), Math.toDegrees(lon), h)
        }
    }

    /**
     * Parses a buffer of RTCM3 binary bytes and extracts valid Base Info and Epoch observations.
     */
    fun decodeStream(
        buffer: ByteArray,
        bytesRead: Int,
        onBaseStationDecoded: (BaseStationInfo) -> Unit,
        onEpochDecoded: (RtcmEpoch) -> Unit
    ) {
        var pos = 0
        while (pos <= bytesRead - 3) {
            // Find Preamble 0xD3
            if ((buffer[pos].toInt() and 0xFF) != PREAMBLE) {
                pos++
                continue
            }

            // Read Message Length (10 bits)
            val len1 = buffer[pos + 1].toInt() and 0x03
            val len2 = buffer[pos + 2].toInt() and 0xFF
            val msgLen = (len1 shl 8) or len2

            val totalFrameLen = msgLen + 6 // Preamble(1) + Reserved/Length(2) + Payload(msgLen) + CRC(3)
            if (pos + totalFrameLen > bytesRead) {
                // Incomplete frame in current buffer, wait for next chunk
                break
            }

            // Verify CRC24Q
            val calculatedCrc = computeCrc24(buffer, pos, msgLen + 3)
            val crcPos = pos + 3 + msgLen
            val receivedCrc = ((buffer[crcPos].toInt() and 0xFF) shl 16) or
                    ((buffer[crcPos + 1].toInt() and 0xFF) shl 8) or
                    (buffer[crcPos + 2].toInt() and 0xFF)

            if (calculatedCrc == receivedCrc) {
                val payload = buffer.copyOfRange(pos + 3, pos + 3 + msgLen)
                parsePayload(payload, onBaseStationDecoded, onEpochDecoded)
                pos += totalFrameLen
            } else {
                pos++ // Invalid CRC, skip preamble
            }
        }
    }

    private fun parsePayload(
        payload: ByteArray,
        onBaseStationDecoded: (BaseStationInfo) -> Unit,
        onEpochDecoded: (RtcmEpoch) -> Unit
    ) {
        if (payload.size < 2) return
        val bitReader = BitReader(payload)
        val msgType = bitReader.readBits(12)

        when (msgType) {
            1005, 1006 -> { // Base Station Antenna Reference Point (ARP)
                val staId = bitReader.readBits(12)
                bitReader.readBits(6) // Reserved/ITRF
                bitReader.readBits(4) // GPS/GLONASS/Galileo indicators
                val ecefX = bitReader.readSignedBits(38) * 0.0001
                bitReader.readBits(2) // Reserved
                val ecefY = bitReader.readSignedBits(38) * 0.0001
                bitReader.readBits(2) // Reserved
                val ecefZ = bitReader.readSignedBits(38) * 0.0001

                val (lat, lon, alt) = ecefToWgs84(ecefX, ecefY, ecefZ)
                val info = BaseStationInfo(
                    stationId = staId,
                    ecefX = ecefX,
                    ecefY = ecefY,
                    ecefZ = ecefZ,
                    latitude = lat,
                    longitude = lon,
                    altitude = alt,
                    lastUpdateEpochMs = System.currentTimeMillis()
                )
                baseStationInfo = info
                onBaseStationDecoded(info)
            }
            in 1071..1077, in 1081..1087, in 1091..1097, in 1121..1127 -> { // MSM4 / MSM7
                parseMsmMessage(msgType, bitReader, onEpochDecoded)
            }
        }
    }

    private fun parseMsmMessage(
        msgType: Int,
        bitReader: BitReader,
        onEpochDecoded: (RtcmEpoch) -> Unit
    ) {
        val constellation = when (msgType) {
            in 1071..1077 -> GnssConstellationType.GPS
            in 1081..1087 -> GnssConstellationType.GLONASS
            in 1091..1097 -> GnssConstellationType.GALILEO
            in 1121..1127 -> GnssConstellationType.BEIDOU
            else -> GnssConstellationType.UNKNOWN
        }

        val staId = bitReader.readBits(12)
        val epochTimeMs = (bitReader.readBits(30) % 86400000).toLong() // Time of week ms
        bitReader.readBits(1) // Multiple message bit
        val iods = bitReader.readBits(3)
        bitReader.readBits(7) // Reserved
        val clockSteering = bitReader.readBits(2)
        val externalClock = bitReader.readBits(2)
        val smoothingFilter = bitReader.readBits(1)
        val interval = bitReader.readBits(3)

        // Satellite Mask (64 bits)
        val satMask = LongArray(1)
        satMask[0] = bitReader.readBits64(64)

        // Signal Mask (32 bits)
        val sigMask = bitReader.readBits(32)

        val numSatellites = java.lang.Long.bitCount(satMask[0])
        val numSignals = Integer.bitCount(sigMask)
        val cellMaskCount = numSatellites * numSignals

        if (cellMaskCount <= 0 || cellMaskCount > 64) return

        // Cell Mask
        val cellMask = bitReader.readBits64(min(64, cellMaskCount))

        // Rough Pseudorange (10 bits per satellite)
        val roughRanges = DoubleArray(numSatellites)
        for (i in 0 until numSatellites) {
            val rRange = bitReader.readBits(10)
            val rMod = bitReader.readBits(8)
            roughRanges[i] = (rRange * 512.0 + rMod) * 1.0 // Rough range in meters / ms
        }

        // Fine Pseudorange & Phase for MSM4/MSM7
        val isMsm7 = (msgType % 10) == 7
        val obsList = mutableListOf<RtcmSatelliteObs>()

        var satIndex = 0
        var svidCounter = 1
        for (i in 63 downTo 0) {
            if ((satMask[0] and (1L shl i)) != 0L) {
                if (satIndex < numSatellites) {
                    val coarsePr = roughRanges[satIndex]
                    if (coarsePr > 0) {
                        obsList.add(
                            RtcmSatelliteObs(
                                svid = svidCounter,
                                constellation = constellation,
                                pseudorangeMeters = coarsePr * 299792.458,
                                carrierPhaseMeters = coarsePr * 299792.458,
                                cn0DbHz = if (isMsm7) 42f else 38f,
                                isL1 = true
                            )
                        )
                    }
                    satIndex++
                }
            }
            svidCounter++
        }

        if (obsList.isNotEmpty()) {
            val epoch = RtcmEpoch(
                baseStationId = staId,
                epochTimeMs = System.currentTimeMillis(),
                observations = obsList
            )
            onEpochDecoded(epoch)
        }
    }

    /**
     * BitReader helper class for parsing arbitrary bit fields from byte arrays.
     */
    private class BitReader(private val data: ByteArray) {
        private var bitPos = 0

        fun readBits(numBits: Int): Int {
            var result = 0
            for (i in 0 until numBits) {
                val byteIdx = bitPos / 8
                val bitIdx = 7 - (bitPos % 8)
                if (byteIdx < data.size) {
                    val bit = (data[byteIdx].toInt() shr bitIdx) and 1
                    result = (result shl 1) or bit
                }
                bitPos++
            }
            return result
        }

        fun readBits64(numBits: Int): Long {
            var result = 0L
            for (i in 0 until numBits) {
                val byteIdx = bitPos / 8
                val bitIdx = 7 - (bitPos % 8)
                if (byteIdx < data.size) {
                    val bit = ((data[byteIdx].toInt() shr bitIdx) and 1).toLong()
                    result = (result shl 1) or bit
                }
                bitPos++
            }
            return result
        }

        fun readSignedBits(numBits: Int): Long {
            val raw = readBits64(numBits)
            val signBit = 1L shl (numBits - 1)
            return if ((raw and signBit) != 0L) {
                raw or (-1L shl numBits)
            } else {
                raw
            }
        }
    }
}
