import Foundation

enum GeometrySimplifier {
    static func simplify(_ points: [GpsPoint], epsilonMeters: Double = 3.0) -> [GpsPoint] {
        guard points.count > 2 else { return points }
        var maxDist = 0.0
        var index = 0
        let first = points[0]
        let last = points[points.count - 1]
        for i in 1..<(points.count - 1) {
            let d = perpendicularDistanceMeters(point: points[i], lineStart: first, lineEnd: last)
            if d > maxDist {
                maxDist = d
                index = i
            }
        }
        if maxDist > epsilonMeters {
            let left = simplify(Array(points[0...index]), epsilonMeters: epsilonMeters)
            let right = simplify(Array(points[index...(points.count - 1)]), epsilonMeters: epsilonMeters)
            return Array(left.dropLast()) + right
        }
        return [first, last]
    }

    private static func perpendicularDistanceMeters(point: GpsPoint, lineStart: GpsPoint, lineEnd: GpsPoint) -> Double {
        let cosLat = cos(point.latitude * .pi / 180.0)
        let mPerDegLat = 111132.0
        let mPerDegLon = 111320.0 * cosLat
        let px = (point.longitude - lineStart.longitude) * mPerDegLon
        let py = (point.latitude - lineStart.latitude) * mPerDegLat
        let ex = (lineEnd.longitude - lineStart.longitude) * mPerDegLon
        let ey = (lineEnd.latitude - lineStart.latitude) * mPerDegLat
        let lenSq = ex * ex + ey * ey
        if lenSq == 0 { return hypot(px, py) }
        let t = min(max((px * ex + py * ey) / lenSq, 0.0), 1.0)
        return hypot(px - t * ex, py - t * ey)
    }
}
