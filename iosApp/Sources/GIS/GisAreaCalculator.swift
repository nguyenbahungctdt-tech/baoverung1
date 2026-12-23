import Foundation

enum GisAreaCalculator {
    private static let earthRadius = 6378137.0

    static func calculateDistance(lat1: Double, lon1: Double, lat2: Double, lon2: Double) -> Double {
        let dLat = (lat2 - lat1) * .pi / 180.0
        let dLon = (lon2 - lon1) * .pi / 180.0
        let a = pow(sin(dLat / 2.0), 2.0)
            + cos(lat1 * .pi / 180.0) * cos(lat2 * .pi / 180.0) * pow(sin(dLon / 2.0), 2.0)
        let c = 2.0 * atan2(sqrt(a), sqrt(max(0.0, 1.0 - a)))
        return earthRadius * c
    }

    static func calculatePathLength(_ points: [GpsPoint]) -> Double {
        guard points.count >= 2 else { return 0.0 }
        var total = 0.0
        for i in 0..<(points.count - 1) {
            total += calculateDistance(
                lat1: points[i].latitude, lon1: points[i].longitude,
                lat2: points[i + 1].latitude, lon2: points[i + 1].longitude
            )
        }
        return total
    }

    static func calculatePolygonArea(_ points: [GpsPoint]) -> Double {
        guard points.count >= 3 else { return 0.0 }
        var area = 0.0
        for i in 0..<points.count {
            let p1 = points[i]
            let p2 = points[(i + 1) % points.count]
            area += ((p2.longitude - p1.longitude) * .pi / 180.0)
                * (2.0 + sin(p1.latitude * .pi / 180.0) + sin(p2.latitude * .pi / 180.0))
        }
        return abs(area * earthRadius * earthRadius / 2.0)
    }

    static func calculatePolygonPerimeter(_ points: [GpsPoint]) -> Double {
        guard points.count >= 2 else { return 0.0 }
        var total = 0.0
        for i in 0..<points.count {
            let p1 = points[i]
            let p2 = points[(i + 1) % points.count]
            total += calculateDistance(lat1: p1.latitude, lon1: p1.longitude, lat2: p2.latitude, lon2: p2.longitude)
        }
        return total
    }

    static func calculatePolygonCentroid(_ points: [GpsPoint]) -> GpsPoint {
        guard !points.isEmpty else { return GpsPoint(latitude: 0, longitude: 0) }
        if points.count < 3 {
            let avgLat = points.map(\.latitude).reduce(0, +) / Double(points.count)
            let avgLon = points.map(\.longitude).reduce(0, +) / Double(points.count)
            return GpsPoint(latitude: avgLat, longitude: avgLon)
        }
        let baseLon = points[0].longitude
        let baseLat = points[0].latitude
        var signedArea = 0.0
        var cx = 0.0
        var cy = 0.0
        for i in 0..<points.count {
            let p0 = points[i]
            let p1 = points[(i + 1) % points.count]
            let x0 = p0.longitude - baseLon
            let y0 = p0.latitude - baseLat
            let x1 = p1.longitude - baseLon
            let y1 = p1.latitude - baseLat
            let a = (x0 * y1) - (x1 * y0)
            signedArea += a
            cx += (x0 + x1) * a
            cy += (y0 + y1) * a
        }
        signedArea *= 0.5
        if abs(signedArea) > 1e-14 {
            let finalLon = cx / (6.0 * signedArea) + baseLon
            let finalLat = cy / (6.0 * signedArea) + baseLat
            if finalLat.isFinite && finalLon.isFinite {
                return GpsPoint(latitude: finalLat, longitude: finalLon)
            }
        }
        let avgLat = points.map(\.latitude).reduce(0, +) / Double(points.count)
        let avgLon = points.map(\.longitude).reduce(0, +) / Double(points.count)
        return GpsPoint(latitude: avgLat, longitude: avgLon)
    }
}
