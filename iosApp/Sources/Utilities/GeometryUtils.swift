import Foundation

enum GeometryUtils {
    static func isPointInPolygon(lat: Double, lon: Double, polygon: [GpsPoint]) -> Bool {
        guard polygon.count >= 3 else { return false }
        var inside = false
        var j = polygon.count - 1
        for i in 0..<polygon.count {
            let yi = polygon[i].latitude
            let xi = polygon[i].longitude
            let yj = polygon[j].latitude
            let xj = polygon[j].longitude
            let intersects = ((yi > lat) != (yj > lat))
                && (lon < (xj - xi) * (lat - yi) / ((yj - yi) == 0 ? 1e-12 : (yj - yi)) + xi)
            if intersects { inside.toggle() }
            j = i
        }
        return inside
    }

    static func formatCompassDirection(_ degrees: Double) -> String {
        let normalized = fmod(fmod(degrees, 360.0) + 360.0, 360.0)
        let dirs = ["B", "ĐB", "Đ", "ĐN", "N", "TN", "T", "TB"]
        let idx = min(max(Int((normalized + 22.5) / 45.0) % 8, 0), 7)
        return String(format: "%.0f° %@", normalized, dirs[idx])
    }
}
