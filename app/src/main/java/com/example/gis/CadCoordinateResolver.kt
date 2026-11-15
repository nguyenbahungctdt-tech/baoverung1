package com.baoverung.app.gis

import android.util.Log
import com.baoverung.app.data.model.GpsPoint
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max

/**
 * Chọn MỘT phép biến đổi tọa độ duy nhất cho toàn bộ một file CAD/GIS (DXF, DWG, DGN, ...),
 * thay vì đoán lại từng điểm. Nhờ đó mọi đỉnh của cùng đường/vùng được biến đổi giống nhau,
 * hình dạng và vị trí tương đối luôn đúng.
 *
 * Quy ước đầu vào: x = hoành độ/kinh độ (Easting/Lon), y = tung độ/vĩ độ (Northing/Lat) như trong file.
 */
object CadCoordinateResolver {
    private const val TAG = "CadCoordinateResolver"

    enum class Kind { GEOGRAPHIC, VN2000, LOCAL }

    class Transform(
        val kind: Kind,
        val swap: Boolean,
        val scale: Double,
        val cm: Double,
        val zd: Int,
        val anchorX: Double = 0.0,
        val anchorY: Double = 0.0,
        val anchorLat: Double = 0.0,
        val anchorLon: Double = 0.0,
        val datumShift: DatumShift? = null
    ) {
        override fun toString() = "Transform(kind=$kind, swap=$swap, scale=$scale, cm=$cm, zd=$zd)"
    }

    private val SCALES = doubleArrayOf(1.0, 0.001, 0.01, 0.1, 10.0, 100.0, 1000.0)

    private fun isGeoPair(lon: Double, lat: Double) = lon in 100.0..112.0 && lat in 8.0..24.0

    private fun vnRange(e: Double, n: Double) = e in 50000.0..950000.0 && n in 500000.0..2800000.0

    /**
     * @param xs,ys mẫu tọa độ thô (tối đa vài chục nghìn điểm là đủ)
     * @param preferSwapForVn2000 true nếu muốn ưu tiên coi X là Northing khi mơ hồ
     */
    fun resolve(xs: DoubleArray, ys: DoubleArray, cm: Double, zd: Int, datumShift: DatumShift? = null): Transform {
        val safeCm = if (cm > 0.0) cm else 105.0
        val safeZd = if (zd > 0) zd else 6
        val n = minOf(xs.size, ys.size)
        val vx = ArrayList<Double>(n)
        val vy = ArrayList<Double>(n)
        for (i in 0 until n) {
            val x = xs[i]; val y = ys[i]
            if (x.isNaN() || y.isNaN() || x.isInfinite() || y.isInfinite()) continue
            if (x == 0.0 && y == 0.0) continue
            vx.add(x); vy.add(y)
        }
        if (vx.isEmpty()) return Transform(Kind.GEOGRAPHIC, false, 1.0, safeCm, safeZd)

        // 1. Địa lý WGS-84 (kể cả khi bị hoán X/Y) — quyết định một lần
        var geoNormal = 0
        var geoSwapped = 0
        for (i in vx.indices) {
            if (isGeoPair(vx[i], vy[i])) geoNormal++
            if (isGeoPair(vy[i], vx[i])) geoSwapped++
        }
        val total = vx.size
        if (geoNormal >= total * 0.8) return Transform(Kind.GEOGRAPHIC, false, 1.0, safeCm, safeZd)
        if (geoSwapped >= total * 0.8) return Transform(Kind.GEOGRAPHIC, true, 1.0, safeCm, safeZd)

        // 2. VN-2000 theo mét (hoặc mm/km): tìm hệ số tỉ lệ + hoán X/Y TỐT NHẤT cho cả file
        var bestFrac = 0.0
        var bestScale = 1.0
        var bestSwap = false
        for (s in SCALES) {
            for (swap in booleanArrayOf(false, true)) {
                var ok = 0
                for (i in vx.indices) {
                    val e = (if (swap) vy[i] else vx[i]) * s
                    val nn = (if (swap) vx[i] else vy[i]) * s
                    if (vnRange(e, nn)) ok++
                }
                val frac = ok.toDouble() / total
                if (frac > bestFrac + 1e-9) {
                    bestFrac = frac; bestScale = s; bestSwap = swap
                }
            }
        }
        if (bestFrac >= 0.5) {
            // Kiểm chứng điểm trung vị thật sự (sau khi sort) rơi vào Việt Nam
            val sx = vx.sorted()
            val sy = vy.sorted()
            val mx = sx[sx.size / 2]
            val my = sy[sy.size / 2]
            val e = (if (bestSwap) my else mx) * bestScale
            val nn = (if (bestSwap) mx else my) * bestScale
            val (lat, lon) = CoordinateSystemConverter.vn2000ToWgs84(e, nn, safeCm, safeZd, datumShift)
            if (lat in 8.0..24.0 && lon in 100.0..115.0) {
                return Transform(Kind.VN2000, bestSwap, bestScale, safeCm, safeZd, datumShift = datumShift)
            }
            if (lat in 5.0..26.0 && lon in 95.0..120.0) {
                return Transform(Kind.VN2000, bestSwap, bestScale, safeCm, safeZd, datumShift = datumShift)
            }
        }

        // 3. Đã nằm trong biên độ địa lý toàn cầu (không phải VN) → giữ nguyên
        var maxAbsX = 0.0; var maxAbsY = 0.0
        for (i in vx.indices) { maxAbsX = max(maxAbsX, abs(vx[i])); maxAbsY = max(maxAbsY, abs(vy[i])) }
        if (maxAbsX <= 180.0 && maxAbsY <= 90.0) return Transform(Kind.GEOGRAPHIC, false, 1.0, safeCm, safeZd)

        // 4. Tọa độ cục bộ: giữ NGUYÊN hình dạng (mét), neo điểm trung vị vào vị trí mặc định theo kinh tuyến trục
        val sx = vx.sorted()
        val sy = vy.sorted()
        val mx = sx[sx.size / 2]
        val my = sy[sy.size / 2]
        val refNY = refNorthing(safeCm)
        val (aLat, aLon) = CoordinateSystemConverter.vn2000ToWgs84(500000.0, refNY, safeCm, safeZd)
        Log.w(TAG, "Tọa độ CAD cục bộ (không có georeference). Neo tại ($aLat, $aLon)")
        return Transform(Kind.LOCAL, false, 1.0, safeCm, safeZd, mx, my, aLat, aLon)
    }

    fun refNorthing(cm: Double): Double = when {
        cm <= 104.5 -> 2400000.0
        cm <= 106.0 -> 2300000.0
        cm <= 107.0 -> 2000000.0
        cm <= 108.0 -> 1750000.0
        cm <= 108.5 -> 1450000.0
        else -> 1200000.0
    }

    /** Áp dụng phép biến đổi; trả null nếu điểm không hợp lệ. */
    fun apply(t: Transform, x: Double, y: Double): GpsPoint? {
        if (x.isNaN() || y.isNaN() || x.isInfinite() || y.isInfinite()) return null
        val lat: Double
        val lon: Double
        when (t.kind) {
            Kind.GEOGRAPHIC -> {
                lat = if (t.swap) x else y
                lon = if (t.swap) y else x
            }
            Kind.VN2000 -> {
                val e = (if (t.swap) y else x) * t.scale
                val n = (if (t.swap) x else y) * t.scale
                val r = CoordinateSystemConverter.vn2000ToWgs84(e, n, t.cm, t.zd, t.datumShift)
                lat = r.first; lon = r.second
            }
            Kind.LOCAL -> {
                val dLat = (y - t.anchorY) / 111320.0
                val dLon = (x - t.anchorX) / (111320.0 * cos(Math.toRadians(t.anchorLat)))
                lat = t.anchorLat + dLat
                lon = t.anchorLon + dLon
            }
        }
        if (lat.isNaN() || lon.isNaN() || lat.isInfinite() || lon.isInfinite()) return null
        if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
        if (lat == 0.0 && lon == 0.0) return null
        return GpsPoint(lat, lon)
    }
}
