package com.baoverung.app.util

import androidx.compose.ui.geometry.Offset
import kotlin.math.*

object GeometryUtils {
    /**
     * Calculates the minimum distance in METERS from GPS point (lat, lon) to segment (lat1, lon1) - (lat2, lon2)
     * using Double precision and local projection.
     */
    fun distToSegmentMetersDouble(
        pLat: Double, pLon: Double,
        aLat: Double, aLon: Double,
        bLat: Double, bLon: Double
    ): Double {
        val midLatRad = Math.toRadians((aLat + bLat) / 2.0)
        val cosMidLat = kotlin.math.cos(midLatRad).coerceAtLeast(0.01)
        val mPerDegLat = 111320.0
        val mPerDegLon = 111320.0 * cosMidLat

        val px = (pLon - aLon) * mPerDegLon
        val py = (pLat - aLat) * mPerDegLat
        val bx = (bLon - aLon) * mPerDegLon
        val by = (bLat - aLat) * mPerDegLat

        val l2 = bx * bx + by * by
        if (l2 < 1e-12) return kotlin.math.hypot(px, py)

        var t = (px * bx + py * by) / l2
        t = t.coerceIn(0.0, 1.0)

        val projX = t * bx
        val projY = t * by
        return kotlin.math.hypot(px - projX, py - projY)
    }

    /**
     * Point-in-polygon using Double precision coordinates (even-odd + non-zero winding fallback
     * for self-overlapping / duplicate-ring DGN/SHP polygons).
     */
    fun isPointInPolygonDouble(
        pLat: Double, pLon: Double,
        poly: List<com.baoverung.app.data.model.GpsPoint>
    ): Boolean {
        if (poly.size < 3) return false
        var inside = false
        var winding = 0
        var j = poly.size - 1
        for (i in poly.indices) {
            val pi = poly[i]
            val pj = poly[j]
            if (pi.latitude != pj.latitude || pi.longitude != pj.longitude) {
                if ((pi.latitude > pLat) != (pj.latitude > pLat)) {
                    val denom = pj.latitude - pi.latitude
                    if (denom != 0.0) {
                        if (pLon < (pj.longitude - pi.longitude) * (pLat - pi.latitude) / denom + pi.longitude) {
                            inside = !inside
                        }
                    }
                }
                // Non-zero winding rule
                val isLeft = (pj.longitude - pi.longitude) * (pLat - pi.latitude) -
                    (pLon - pi.longitude) * (pj.latitude - pi.latitude)
                if (pi.latitude <= pLat) {
                    if (pj.latitude > pLat && isLeft > 0.0) winding++
                } else {
                    if (pj.latitude <= pLat && isLeft < 0.0) winding--
                }
            }
            j = i
        }
        return inside || winding != 0
    }

    /**
     * Calculates the minimum distance from point P to line segment AB
     */
    fun distToSegment(p: Offset, a: Offset, b: Offset): Float {
        val l2 = (b.x - a.x).pow(2) + (b.y - a.y).pow(2)
        if (l2 == 0f) return sqrt((p.x - a.x).pow(2) + (p.y - a.y).pow(2))
        
        var t = ((p.x - a.x) * (b.x - a.x) + (p.y - a.y) * (b.y - a.y)) / l2
        t = max(0f, min(1f, t))
        
        val projection = Offset(
            a.x + t * (b.x - a.x),
            a.y + t * (b.y - a.y)
        )
        
        return sqrt((p.x - projection.x).pow(2) + (p.y - projection.y).pow(2))
    }

    fun isPointInPolygon(p: Offset, poly: List<Offset>): Boolean {
        var inside = false
        var j = poly.size - 1
        for (i in poly.indices) {
            if (((poly[i].y > p.y) != (poly[j].y > p.y)) &&
                (p.x < (poly[j].x - poly[i].x) * (p.y - poly[i].y) / (poly[j].y - poly[i].y) + poly[i].x)
            ) {
                inside = !inside
            }
            j = i
        }
        return inside
    }

    /**
     * Douglas-Peucker simplification algorithm
     * Reduces the number of points in a curve while keeping its shape.
     */
    fun simplifyPoints(points: List<Offset>, epsilon: Float): List<Offset> {
        if (points.size < 3) return points

        var maxDist = 0f
        var index = -1
        val end = points.size - 1

        for (i in 1 until end) {
            val d = distToSegment(points[i], points[0], points[end])
            if (d > maxDist) {
                index = i
                maxDist = d
            }
        }

        return if (maxDist > epsilon && index > 0 && index < end) {
            val left = simplifyPoints(points.subList(0, index + 1), epsilon)
            val right = simplifyPoints(points.subList(index, points.size), epsilon)
            left.dropLast(1) + right
        } else {
            listOf(points[0], points[end])
        }
    }
}
