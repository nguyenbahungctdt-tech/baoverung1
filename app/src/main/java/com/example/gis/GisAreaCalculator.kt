package com.baoverung.app.gis

import com.baoverung.app.data.model.GpsPoint
import kotlin.math.*

/**
 * Utility for GIS area and distance calculations using Great Circle and Shoelace algorithms.
 */
object GisAreaCalculator {

    private const val EARTH_RADIUS = 6378137.0 // Meters

    /**
     * Calculates distance between two WGS84 points in meters.
     */
    fun calculateDistance(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2.0) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
                sin(dLon / 2).pow(2.0)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return EARTH_RADIUS * c
    }

    /**
     * Calculates total path length in meters.
     */
    fun calculatePathLength(points: List<GpsPoint>): Double {
        if (points.size < 2) return 0.0
        var total = 0.0
        for (i in 0 until points.size - 1) {
            total += calculateDistance(points[i].latitude, points[i].longitude, points[i + 1].latitude, points[i + 1].longitude)
        }
        return total
    }

    /**
     * Calculates area of a WGS84 polygon in square meters.
     */
    fun calculatePolygonArea(points: List<GpsPoint>): Double {
        if (points.size < 3) return 0.0
        var area = 0.0
        for (i in points.indices) {
            val p1 = points[i]
            val p2 = points[(i + 1) % points.size]
            area += Math.toRadians(p2.longitude - p1.longitude) * (2 + sin(Math.toRadians(p1.latitude)) + sin(Math.toRadians(p2.latitude)))
        }
        area = area * EARTH_RADIUS * EARTH_RADIUS / 2.0
        return abs(area)
    }

    /**
     * Calculates perimeter of a WGS84 polygon in meters.
     */
    fun calculatePolygonPerimeter(points: List<GpsPoint>): Double {
        if (points.size < 2) return 0.0
        var perimeter = 0.0
        for (i in points.indices) {
            val p1 = points[i]
            val p2 = points[(i + 1) % points.size]
            perimeter += calculateDistance(p1.latitude, p1.longitude, p2.latitude, p2.longitude)
        }
        return perimeter
    }

    /**
     * Calculates the geometric center of mass (area centroid) of a polygon or points list.
     */
    fun calculateCentroid(points: List<GpsPoint>): GpsPoint {
        return calculatePolygonCentroid(points)
    }

    /**
     * Calculates the true geometric center of mass (area centroid) of a polygon using
     * Green's theorem with base-offset subtraction to prevent floating-point precision loss.
     */
    fun calculatePolygonCentroid(points: List<GpsPoint>): GpsPoint {
        if (points.isEmpty()) return GpsPoint(0.0, 0.0)
        if (points.size < 3) {
            val lat = points.map { it.latitude }.average()
            val lon = points.map { it.longitude }.average()
            return GpsPoint(lat, lon)
        }
        
        // Base-offset subtraction to eliminate numerical cancellation on WGS84 coordinates
        val baseLon = points[0].longitude
        val baseLat = points[0].latitude
        
        var signedArea = 0.0
        var cx = 0.0
        var cy = 0.0
        val n = points.size
        
        for (i in 0 until n) {
            val p0 = points[i]
            val p1 = points[(i + 1) % n]
            val x0 = p0.longitude - baseLon
            val y0 = p0.latitude - baseLat
            val x1 = p1.longitude - baseLon
            val y1 = p1.latitude - baseLat
            
            val a = (x0 * y1) - (x1 * y0)
            signedArea += a
            cx += (x0 + x1) * a
            cy += (y0 + y1) * a
        }
        signedArea *= 0.5
        
        if (kotlin.math.abs(signedArea) > 1e-14) {
            cx /= (6.0 * signedArea)
            cy /= (6.0 * signedArea)
            val finalLon = cx + baseLon
            val finalLat = cy + baseLat
            if (finalLat in -90.0..90.0 && finalLon in -180.0..180.0 && !finalLat.isNaN() && !finalLon.isNaN()) {
                // If centroid is inside the polygon, use it directly
                if (com.baoverung.app.util.GeometryUtils.isPointInPolygonDouble(finalLat, finalLon, points)) {
                    return GpsPoint(finalLat, finalLon)
                }
                
                // For concave/horseshoe polygons where centroid falls outside, find the internal center
                val internalPt = findInternalCenterPoint(points, finalLat, finalLon)
                if (internalPt != null) {
                    return internalPt
                }
                return GpsPoint(finalLat, finalLon)
            }
        }
        
        // Fallback to bounding box center
        val minLat = points.minOf { it.latitude }
        val maxLat = points.maxOf { it.latitude }
        val minLon = points.minOf { it.longitude }
        val maxLon = points.maxOf { it.longitude }
        val bboxCenter = GpsPoint((minLat + maxLat) / 2.0, (minLon + maxLon) / 2.0)
        if (com.baoverung.app.util.GeometryUtils.isPointInPolygonDouble(bboxCenter.latitude, bboxCenter.longitude, points)) {
            return bboxCenter
        }
        return findInternalCenterPoint(points, bboxCenter.latitude, bboxCenter.longitude) ?: bboxCenter
    }

    /**
     * Finds an internal point inside a polygon along a horizontal scanline through targetLat,
     * ensuring labels are always displayed INSIDE the polygon even for C-shaped or concave shapes.
     */
    private fun findInternalCenterPoint(points: List<GpsPoint>, targetLat: Double, targetLon: Double): GpsPoint? {
        val intersections = mutableListOf<Double>()
        val n = points.size
        for (i in 0 until n) {
            val p1 = points[i]
            val p2 = points[(i + 1) % n]
            if ((p1.latitude <= targetLat && p2.latitude > targetLat) ||
                (p2.latitude <= targetLat && p1.latitude > targetLat)) {
                val dy = p2.latitude - p1.latitude
                if (kotlin.math.abs(dy) > 1e-12) {
                    val x = p1.longitude + (targetLat - p1.latitude) * (p2.longitude - p1.longitude) / dy
                    intersections.add(x)
                }
            }
        }
        intersections.sort()
        if (intersections.size >= 2) {
            // Find the segment closest to targetLon
            var bestDist = Double.MAX_VALUE
            var bestMidX = targetLon
            for (j in 0 until intersections.size - 1 step 2) {
                val xLeft = intersections[j]
                val xRight = intersections[j + 1]
                val midX = (xLeft + xRight) / 2.0
                val d = kotlin.math.abs(midX - targetLon)
                if (d < bestDist) {
                    bestDist = d
                    bestMidX = midX
                }
            }
            return GpsPoint(targetLat, bestMidX)
        }
        // Fallback: return any internal vertex average with center
        return points.firstOrNull()
    }

    /**
     * Calculates the midpoint of a polyline at exactly 50% of its total path length.
     */
    fun calculatePolylineMidpoint(points: List<GpsPoint>): GpsPoint {
        if (points.isEmpty()) return GpsPoint(0.0, 0.0)
        if (points.size == 1) return points[0]
        
        val totalLength = calculatePathLength(points)
        if (totalLength <= 0.0) return points[points.size / 2]
        
        val halfLength = totalLength / 2.0
        var accumulated = 0.0
        for (i in 0 until points.size - 1) {
            val p1 = points[i]
            val p2 = points[i + 1]
            val segDist = calculateDistance(p1.latitude, p1.longitude, p2.latitude, p2.longitude)
            if (accumulated + segDist >= halfLength) {
                val remain = halfLength - accumulated
                val ratio = if (segDist > 0.0) (remain / segDist).coerceIn(0.0, 1.0) else 0.5
                val lat = p1.latitude + ratio * (p2.latitude - p1.latitude)
                val lon = p1.longitude + ratio * (p2.longitude - p1.longitude)
                return GpsPoint(lat, lon)
            }
            accumulated += segDist
        }
        return points[points.size / 2]
    }

    fun calculateBearing(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLon = Math.toRadians(lon2 - lon1)
        val y = sin(dLon) * cos(Math.toRadians(lat2))
        val x = cos(Math.toRadians(lat1)) * sin(Math.toRadians(lat2)) -
                sin(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * cos(dLon)
        val brng = Math.toDegrees(atan2(y, x))
        return (brng + 360) % 360
    }

    fun get8WindDirectionVietnamese(bearingDegrees: Double): String {
        val normalized = (bearingDegrees % 360 + 360) % 360
        return when {
            normalized >= 337.5 || normalized < 22.5 -> "Bắc"
            normalized >= 22.5 && normalized < 67.5 -> "Đông Bắc"
            normalized >= 67.5 && normalized < 112.5 -> "Đông"
            normalized >= 112.5 && normalized < 157.5 -> "Đông Nam"
            normalized >= 157.5 && normalized < 202.5 -> "Nam"
            normalized >= 202.5 && normalized < 247.5 -> "Tây Nam"
            normalized >= 247.5 && normalized < 292.5 -> "Tây"
            else -> "Tây Bắc"
        }
    }

    fun formatDistance(meters: Double, unit: String = "Auto"): String {
        return when (unit.lowercase().trim()) {
            "km" -> String.format(java.util.Locale.US, "%.2f km", meters / 1000.0)
            "m" -> String.format(java.util.Locale.US, "%.0f m", meters)
            else -> if (meters >= 1000.0) {
                String.format(java.util.Locale.US, "%.2f km", meters / 1000.0)
            } else {
                String.format(java.util.Locale.US, "%.0f m", meters)
            }
        }
    }

    fun formatArea(sqMeters: Double, unit: String = "Auto"): String {
        val ha = sqMeters / 10000.0
        return when (unit.lowercase().trim()) {
            "ha" -> String.format(java.util.Locale.US, "%.2f ha", ha)
            "m2", "m²" -> String.format(java.util.Locale.US, "%.0f m²", sqMeters)
            else -> if (ha >= 0.01) {
                String.format(java.util.Locale.US, "%.2f ha", ha)
            } else {
                String.format(java.util.Locale.US, "%.0f m²", sqMeters)
            }
        }
    }
}
