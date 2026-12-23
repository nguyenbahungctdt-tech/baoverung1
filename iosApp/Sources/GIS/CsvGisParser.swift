import Foundation

enum CsvGisParser {
    static func parse(url: URL, layerId: Int64, centralMeridian: Double = 105.0, zoneDegrees: Int = 6) throws -> [GisFeature] {
        let text = try String(contentsOf: url, encoding: .utf8)
        let lines = text.split(whereSeparator: \.isNewline).map(String.init)
        guard lines.count > 1 else { return [] }
        let headers = lines[0].split(separator: ",").map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
        let lowerHeaders = headers.map { $0.lowercased() }

        let latIdx = lowerHeaders.firstIndex(where: { $0.contains("lat") || $0 == "y" })
        let lonIdx = lowerHeaders.firstIndex(where: { $0.contains("lon") || $0 == "x" })
        guard let li = latIdx, let lo = lonIdx else { return [] }

        var features: [GisFeature] = []
        for (i, line) in lines.dropFirst().enumerated() {
            let cols = line.split(separator: ",", omittingEmptySubsequences: false).map { $0.trimmingCharacters(in: .whitespaces) }
            guard li < cols.count, lo < cols.count,
                  let rawY = Double(cols[li]), let rawX = Double(cols[lo]) else { continue }
            let lat: Double
            let lon: Double
            if abs(rawY) > 90 || abs(rawX) > 180 {
                let wgs = CoordinateSystemConverter.vn2000ToWgs84(eX: rawX, nY: rawY, cm: centralMeridian, zd: zoneDegrees)
                lat = wgs.lat
                lon = wgs.lon
            } else {
                lat = rawY
                lon = rawX
            }
            var attrs: [String: String] = [:]
            for (hIdx, h) in headers.enumerated() where hIdx < cols.count {
                attrs[h] = cols[hIdx]
            }
            let pt = GpsPoint(latitude: lat, longitude: lon)
            features.append(GisFeature(
                id: "\(layerId)_csv_\(i)",
                layerId: layerId,
                shapeType: .point,
                points: [pt],
                attributes: attrs,
                minLat: lat, maxLat: lat, minLon: lon, maxLon: lon,
                centroidLat: lat, centroidLon: lon
            ))
        }
        return features
    }
}
