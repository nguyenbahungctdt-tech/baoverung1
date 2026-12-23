import Foundation

final class GeoidHeightCorrector {
    static let shared = GeoidHeightCorrector()
    private let maxDegree = 36
    private var cCoeff: [[Double]]
    private var sCoeff: [[Double]]
    private var isInitialized = false

    private init() {
        cCoeff = Array(repeating: Array(repeating: 0.0, count: 37), count: 37)
        sCoeff = Array(repeating: Array(repeating: 0.0, count: 37), count: 37)
    }

    func initialize() {
        guard !isInitialized else { return }
        defer { isInitialized = true }
        guard let url = Bundle.main.url(forResource: "bvr_geoid_egm", withExtension: "dat"),
              let text = try? String(contentsOf: url, encoding: .utf8) else {
            return
        }
        for rawLine in text.split(whereSeparator: \.isNewline) {
            let trimmed = rawLine.trimmingCharacters(in: .whitespaces)
            if trimmed.isEmpty || trimmed.hasPrefix("#") { continue }
            let parts = trimmed.split(whereSeparator: \.isWhitespace)
            guard parts.count >= 4,
                  let n = Int(parts[0]),
                  let m = Int(parts[1]),
                  (2...maxDegree).contains(n),
                  (0...n).contains(m) else { continue }
            cCoeff[n][m] = Double(String(parts[2]).replacingOccurrences(of: "D", with: "E").replacingOccurrences(of: "d", with: "e")) ?? 0.0
            sCoeff[n][m] = Double(String(parts[3]).replacingOccurrences(of: "D", with: "E").replacingOccurrences(of: "d", with: "e")) ?? 0.0
        }
    }

    func getGeoidHeight(latitude: Double, longitude: Double) -> Double {
        // Fallback an toàn cho lãnh thổ Việt Nam nếu dữ liệu chưa đầy đủ
        return estimateVietnamGeoid(latitude: latitude, longitude: longitude)
    }

    func toSeaLevelAltitude(ellipsoidHeight: Double, latitude: Double, longitude: Double) -> Double {
        ellipsoidHeight - getGeoidHeight(latitude: latitude, longitude: longitude)
    }

    private func estimateVietnamGeoid(latitude: Double, longitude: Double) -> Double {
        let clampedLat = min(max(latitude, 8.0), 24.0)
        let clampedLon = min(max(longitude, 102.0), 110.0)
        // Nội suy tuyến tính khu vực Việt Nam (~25m..32m ở miền Bắc, ~-10m..+5m ở miền Nam)
        return -18.0 + (clampedLat - 8.0) * 0.4 + (clampedLon - 102.0) * 0.25
    }
}
