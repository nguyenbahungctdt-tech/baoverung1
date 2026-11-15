package com.baoverung.app.gis

import com.baoverung.app.data.model.GpsPoint
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Thuật toán đơn giản hóa hình học Ramer-Douglas-Peucker (RDP)
 * Giúp tối ưu hóa render các file GIS nặng có hàng nghìn đỉnh khi zoom xa.
 */
object GeometrySimplifier {

    /**
     * Lấy ngưỡng sai số epsilon (tính bằng độ kinh/vĩ độ) theo mức thu phóng Zoom
     */
    fun getEpsilonForZoom(zoomLevel: Float): Double {
        return when {
            zoomLevel < 10.5f -> 0.0012  // Toàn tỉnh / toàn quốc (~130m)
            zoomLevel < 12.5f -> 0.0005  // Toàn huyện (~55m)
            zoomLevel < 14.0f -> 0.00018 // Toàn xã / tiểu khu (~20m)
            zoomLevel < 15.5f -> 0.00005 // Cấp khoảnh (~5.5m)
            else -> 0.0                 // Cận cảnh: 100% chi tiết gốc
        }
    }

    /**
     * Rút gọn danh sách tọa độ đỉnh theo thuật toán Douglas-Peucker
     */
    fun simplify(points: List<GpsPoint>, epsilon: Double, isClosed: Boolean = false): List<GpsPoint> {
        if (points.size <= 4 || epsilon <= 0.0) return points

        val isPolygonClosed = isClosed || (
            points.size >= 4 &&
            abs(points.first().latitude - points.last().latitude) < 1e-7 &&
            abs(points.first().longitude - points.last().longitude) < 1e-7
        )

        return if (isPolygonClosed) {
            // Với đa giác khép kín, giữ cố định đỉnh đầu/cuối
            val openList = points.dropLast(1)
            val simplified = douglasPeucker(openList, epsilon)
            if (simplified.size >= 3) {
                simplified + simplified.first()
            } else {
                points
            }
        } else {
            douglasPeucker(points, epsilon)
        }
    }

    private fun douglasPeucker(points: List<GpsPoint>, epsilon: Double): List<GpsPoint> {
        if (points.size <= 2) return points

        var maxDist = 0.0
        var maxIndex = 0
        val first = points.first()
        val last = points.last()

        for (i in 1 until points.size - 1) {
            val dist = perpendicularDistance(points[i], first, last)
            if (dist > maxDist) {
                maxDist = dist
                maxIndex = i
            }
        }

        return if (maxDist > epsilon) {
            val left = douglasPeucker(points.subList(0, maxIndex + 1), epsilon)
            val right = douglasPeucker(points.subList(maxIndex, points.size), epsilon)
            left.dropLast(1) + right
        } else {
            listOf(first, last)
        }
    }

    private fun perpendicularDistance(pt: GpsPoint, start: GpsPoint, end: GpsPoint): Double {
        val dx = end.longitude - start.longitude
        val dy = end.latitude - start.latitude

        val lineLenSq = dx * dx + dy * dy
        if (lineLenSq == 0.0) {
            val px = pt.longitude - start.longitude
            val py = pt.latitude - start.latitude
            return sqrt(px * px + py * py)
        }

        val num = abs(dy * pt.longitude - dx * pt.latitude + end.longitude * start.latitude - end.latitude * start.longitude)
        return num / sqrt(lineLenSq)
    }
}
