import Foundation

final class KmlParser: NSObject, XMLParserDelegate {
    private let layerId: Int64
    private var features: [GisFeature] = []
    private var currentElement = ""
    private var currentText = ""
    private var currentName = ""
    private var currentDesc = ""
    private var currentCoords = ""
    private var inPlacemark = false
    private var shapeType: GisShapeType = .point

    private init(layerId: Int64) {
        self.layerId = layerId
    }

    static func parse(url: URL, layerId: Int64) throws -> [GisFeature] {
        let data = try Data(contentsOf: url)
        return parse(data: data, layerId: layerId)
    }

    static func parse(data: Data, layerId: Int64) -> [GisFeature] {
        let handler = KmlParser(layerId: layerId)
        let parser = XMLParser(data: data)
        parser.delegate = handler
        parser.parse()
        return handler.features
    }

    func parser(_ parser: XMLParser, didStartElement elementName: String, namespaceURI: String?, qualifiedName qName: String?, attributes attributeDict: [String: String] = [:]) {
        currentElement = elementName
        currentText = ""
        if elementName == "Placemark" {
            inPlacemark = true
            currentName = ""
            currentDesc = ""
            currentCoords = ""
            shapeType = .point
        } else if inPlacemark {
            if elementName == "Polygon" { shapeType = .polygon }
            else if elementName == "LineString" { shapeType = .line }
            else if elementName == "Point" { shapeType = .point }
        }
    }

    func parser(_ parser: XMLParser, foundCharacters string: String) {
        currentText += string
    }

    func parser(_ parser: XMLParser, didEndElement elementName: String, namespaceURI: String?, qualifiedName qName: String?) {
        let trimmed = currentText.trimmingCharacters(in: .whitespacesAndNewlines)
        if inPlacemark {
            if elementName == "name" { currentName = trimmed }
            else if elementName == "description" { currentDesc = trimmed }
            else if elementName == "coordinates" { currentCoords = trimmed }
            else if elementName == "Placemark" {
                let pts = parseCoordinates(currentCoords)
                if !pts.isEmpty {
                    let lats = pts.map(\.latitude)
                    let lons = pts.map(\.longitude)
                    let c = GisAreaCalculator.calculatePolygonCentroid(pts)
                    features.append(GisFeature(
                        id: "\(layerId)_\(features.count)",
                        layerId: layerId,
                        shapeType: shapeType,
                        points: pts,
                        attributes: ["name": currentName, "description": currentDesc],
                        minLat: lats.min() ?? 0,
                        maxLat: lats.max() ?? 0,
                        minLon: lons.min() ?? 0,
                        maxLon: lons.max() ?? 0,
                        centroidLat: c.latitude,
                        centroidLon: c.longitude
                    ))
                }
                inPlacemark = false
            }
        }
        currentText = ""
    }

    private func parseCoordinates(_ raw: String) -> [GpsPoint] {
        raw.split(whereSeparator: { $0.isWhitespace || $0.isNewline }).compactMap { token in
            let parts = token.split(separator: ",")
            guard parts.count >= 2, let lon = Double(parts[0]), let lat = Double(parts[1]) else { return nil }
            let alt = parts.count > 2 ? (Double(parts[2]) ?? 0.0) : 0.0
            return GpsPoint(latitude: lat, longitude: lon, altitude: alt)
        }
    }
}
