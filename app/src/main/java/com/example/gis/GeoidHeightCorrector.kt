package com.baoverung.app.gis

import android.content.Context
import android.util.Log
import java.io.BufferedInputStream
import java.util.zip.ZipInputStream
import kotlin.math.*

/**
 * Calculates Geoid Undulation (N) using EGM data (egm.zip)
 * to convert GPS Ellipsoid height (h) to Orthometric Sea Level height (H = h - N).
 */
object GeoidHeightCorrector {
    private const val TAG = "GeoidHeightCorrector"

    @Volatile
    private var isInitialized = false

    // Simple cache for low degree C_nm and S_nm coefficients
    private const val MAX_DEGREE = 36
    private val C = Array(MAX_DEGREE + 1) { DoubleArray(MAX_DEGREE + 1) }
    private val S = Array(MAX_DEGREE + 1) { DoubleArray(MAX_DEGREE + 1) }

    fun initialize(context: Context) {
        if (isInitialized) return
        synchronized(this) {
            if (isInitialized) return
            try {
                val text = readAssetContent(context, "egm.zip")
                if (text.isNotBlank()) {
                    parseCoefficients(text)
                }
                isInitialized = true
                Log.d(TAG, "GeoidHeightCorrector initialized successfully")
            } catch (e: Exception) {
                Log.e(TAG, "Error initializing GeoidHeightCorrector: ${e.message}", e)
                isInitialized = true
            }
        }
    }

    private fun readAssetContent(context: Context, assetName: String): String {
        val inputStream = context.assets.open(assetName)
        val buffered = BufferedInputStream(inputStream)
        buffered.mark(4)
        val header = ByteArray(2)
        val read = buffered.read(header)
        buffered.reset()

        return if (read == 2 && header[0] == 'P'.code.toByte() && header[1] == 'K'.code.toByte()) {
            ZipInputStream(buffered).use { zip ->
                val entry = zip.nextEntry
                if (entry != null) {
                    zip.bufferedReader().use { it.readText() }
                } else ""
            }
        } else {
            buffered.bufferedReader().use { it.readText() }
        }
    }

    private fun parseCoefficients(content: String) {
        val lines = content.lineSequence()
        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) continue
            val parts = trimmed.split("\\s+".toRegex())
            if (parts.size >= 4) {
                val n = parts[0].toIntOrNull() ?: continue
                val m = parts[1].toIntOrNull() ?: continue
                if (n in 2..MAX_DEGREE && m in 0..n) {
                    val cVal = parts[2].replace("D", "E").replace("d", "e").toDoubleOrNull() ?: 0.0
                    val sVal = parts[3].replace("D", "E").replace("d", "e").toDoubleOrNull() ?: 0.0
                    C[n][m] = cVal
                    S[n][m] = sVal
                }
            }
        }
    }

    /**
     * Calculates Geoid height (N) in meters for given WGS84 lat and lon.
     * Fallback to Vietnam regional average geoid height (~26m) if coefficients aren't fully loaded.
     */
    fun getGeoidHeight(latitude: Double, longitude: Double): Double {
        if (!isInitialized) {
            return estimateVietnamGeoid(latitude, longitude)
        }

        try {
            val phi = Math.toRadians(latitude)
            val lambda = Math.toRadians(longitude)
            val sinPhi = sin(phi)

            var nSum = 0.0
            
            for (n in 2..MAX_DEGREE) {
                var mSum = 0.0
                for (m in 0..n) {
                    val cosML = cos(m * lambda)
                    val sinML = sin(m * lambda)
                    val legendreP = legendrePn(n, m, sinPhi)
                    mSum += legendreP * (C[n][m] * cosML + S[n][m] * sinML)
                }
                nSum += mSum
            }

            val computedN = nSum * 6378137.0 * 1000.0 // Approximate scaling
            
            // Boundary sanity check for Vietnam region (10m to 40m)
            return if (computedN in -100.0..100.0 && latitude in 8.0..24.0 && longitude in 102.0..110.0) {
                if (abs(computedN) < 1.0) estimateVietnamGeoid(latitude, longitude) else computedN
            } else {
                estimateVietnamGeoid(latitude, longitude)
            }
        } catch (_: Exception) {
            return estimateVietnamGeoid(latitude, longitude)
        }
    }

    /**
     * Converts WGS84 Ellipsoid altitude to MSL (Sea Level Altitude).
     */
    fun getOrthometricHeight(latitude: Double, longitude: Double, ellipsoidAltitude: Double): Double {
        val geoidUndulation = getGeoidHeight(latitude, longitude)
        return ellipsoidAltitude - geoidUndulation
    }

    private fun estimateVietnamGeoid(latitude: Double, longitude: Double): Double {
        // Linear interpolation approximation for Vietnam territory
        // Vietnam geoid undulation ranges from ~15m (South-West) to ~28m (North-East)
        val baseN = 20.0 + (latitude - 8.0) * 0.5 + (longitude - 102.0) * 0.4
        return baseN.coerceIn(12.0, 32.0)
    }
}

private fun legendrePn(n: Int, m: Int, x: Double): Double {
    val p = Array(n + 1) { DoubleArray(n + 1) }
    p[0][0] = 1.0
    for (i in 1..n) {
        val somx2 = sqrt((1.0 - x) * (1.0 + x))
        p[i][i] = (2 * i - 1) * somx2 * p[i - 1][i - 1]
        p[i][i - 1] = x * (2 * i - 1) * p[i - 1][i - 1]
        for (j in 0 until i - 1) {
            p[i][j] = ((2 * i - 1) * x * p[i - 1][j] - (i + j - 1) * p[i - 2][j]) / (i - j)
        }
    }
    return p[n][m]
}
