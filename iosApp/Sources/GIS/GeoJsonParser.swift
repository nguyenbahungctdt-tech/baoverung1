import Foundation

enum GeoJsonParser {
    static func parse(url: URL, layerId: Int64) throws -> [GisFeature] {
        let data = try Data(contentsOf: url)
        return parse(data: data, layerId: layerId)
    }

    static func parse(data: Data, layerId: Int64) -> [GisFeature] {
        guard let root = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              let features = root["features"] as? [[String: Any]] else {
            return []
        }

        var result: [GisFeature] = []
        for (idx, item) in features.enumerated() {
            guard let geom = item["geometry"] as? [String: Any],
                  let type = geom["type"] as? String else { continue }
            var attrs: [String: String] = [:]
            if let props = item["properties"] as? [String: Any] {
                for (k, v) in props {
                    attrs[k] = "\(v)"
                }
            }
            let fid = (item["id"] as? String) ?? "\(layerId)_\(idx)"

            switch type {
            case "Point":
                if let c = geom["coordinates"] as? [Double], c.count >= 2 {
                    let pt = GpsPoint(latitude: c[1], longitude: c[0], altitude: c.count > 2 ? c[2] : 0)
                    result.append(makeFeature(id: fid, layerId: layerId, type: .point, points: [pt], attrs: attrs))
                }
            case "LineString":
                if let coords = geom["coordinates"] as? [[Double]] {
                    let pts = coords.compactMap { $0.count >= 2 ? GpsPoint(latitude: $0[1], longitude: $0[0]) : nil }
                    if !pts.isEmpty {
                        result.append(makeFeature(id: fid, layerId: layerId, type: .line, points: pts, attrs: attrs))
                    }
                }
            case "Polygon":
                if let rings = geom["coordinates"] as? [[[Double]]], let outer = rings.first {
                    let pts = outer.compactMap { $0.count >= 2 ? GpsPoint(latitude: $0[1], longitude: $0[0]) : nil }
                    if !pts.isEmpty {
                        result.append(makeFeature(id: fid, layerId: layerId, type: .polygon, points: pts, attrs: attrs))
                    }
                }
            case "MultiPolygon":
                if let polys = geom["coordinates"] as? [[[[Double]]]] {
                    for (pIdx, rings) in polys.enumerated() {
                        if let outer = rings.first {
                            let pts = outer.compactMap { $0.count >= 2 ? GpsPoint(latitude: $0[1], longitude: $0[0]) : nil }
                            if !pts.isEmpty {
                                result.append(makeFeature(id: "\(fid)_\(pIdx)", layerId: layerId, type: .polygon, points: pts, attrs: attrs))
                            }
                        }
                    }
                }
            case "MultiLineString":
                if let lines = geom["coordinates"] as? [[[Double]]] {
                    for (lIdx, coords) in lines.enumerated() {
                        let pts = coords.compactMap { $0.count >= 2 ? GpsPoint(latitude: $0[1], longitude: $0[0]) : nil }
                        if !pts.isEmpty {
                            result.append(makeFeature(id: "\(fid)_\(lIdx)", layerId: layerId, type: .line, points: pts, attrs: attrs))
                        }
                    }
                }
            default:
                continue
            }
        }
        return result
    }

    private static func makeFeature(id: String, layerId: Int64, type: GisShapeType, points: [GpsPoint], attrs: [String: String]) -> GisFeature {
        let lats = points.map(\.latitude)
        let lons = points.map(\.longitude)
        let centroid = GisAreaCalculator.calculatePolygonCentroid(points)
        return GisFeature(
            id: id,
            layerId: layerId,
            shapeType: type,
            points: points,
            attributes: attrs,
            minLat: lats.min() ?? 0,
            maxLat: lats.max() ?? 0,
            minLon: lons.min() ?? 0,
            maxLon: lons.max() ?? 0,
            centroidLat: centroid.latitude,
            centroidLon: centroid.longitude
        )
    }
}
