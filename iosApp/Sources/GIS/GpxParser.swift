import Foundation

final class GpxParser: NSObject, XMLParserDelegate {
    private let layerId: Int64
    private var features: [GisFeature] = []
    private var currentElement = ""
    private var currentText = ""
    private var currentName = ""
    private var trackPoints: [GpsPoint] = []
    private var currentLat: Double?
    private var currentLon: Double?
    private var currentAlt: Double = 0.0
    private var inWpt = false
    private var inTrk = false

    private init(layerId: Int64) { self.layerId = layerId }

    static func parse(url: URL, layerId: Int64) throws -> [GisFeature] {
        parse(data: try Data(contentsOf: url), layerId: layerId)
    }

    static func parse(data: Data, layerId: Int64) -> [GisFeature] {
        let handler = GpxParser(layerId: layerId)
        let parser = XMLParser(data: data)
        parser.delegate = handler
        parser.parse()
        return handler.features
    }

    func parser(_ parser: XMLParser, didStartElement elementName: String, namespaceURI: String?, qualifiedName qName: String?, attributes attributeDict: [String: String] = [:]) {
        currentElement = elementName
        currentText = ""
        if elementName == "wpt" {
            inWpt = true
            currentLat = Double(attributeDict["lat"] ?? "")
            currentLon = Double(attributeDict["lon"] ?? "")
            currentAlt = 0
            currentName = ""
        } else if elementName == "trk" || elementName == "rte" {
            inTrk = true
            trackPoints = []
            currentName = ""
        } else if elementName == "trkpt" || elementName == "rtept" {
            currentLat = Double(attributeDict["lat"] ?? "")
            currentLon = Double(attributeDict["lon"] ?? "")
            currentAlt = 0
        }
    }

    func parser(_ parser: XMLParser, foundCharacters string: String) {
        currentText += string
    }

    func parser(_ parser: XMLParser, didEndElement elementName: String, namespaceURI: String?, qualifiedName qName: String?) {
        let trimmed = currentText.trimmingCharacters(in: .whitespacesAndNewlines)
        if elementName == "name" { currentName = trimmed }
        else if elementName == "ele" { currentAlt = Double(trimmed) ?? 0 }
        else if elementName == "wpt" {
            if let lat = currentLat, let lon = currentLon {
                let pt = GpsPoint(latitude: lat, longitude: lon, altitude: currentAlt)
                features.append(GisFeature(
                    id: "\(layerId)_wpt_\(features.count)",
                    layerId: layerId,
                    shapeType: .point,
                    points: [pt],
                    attributes: ["name": currentName],
                    minLat: lat, maxLat: lat, minLon: lon, maxLon: lon,
                    centroidLat: lat, centroidLon: lon
                ))
            }
            inWpt = false
        } else if elementName == "trkpt" || elementName == "rtept" {
            if let lat = currentLat, let lon = currentLon {
                trackPoints.append(GpsPoint(latitude: lat, longitude: lon, altitude: currentAlt))
            }
        } else if elementName == "trk" || elementName == "rte" {
            if !trackPoints.isEmpty {
                let lats = trackPoints.map(\.latitude)
                let lons = trackPoints.map(\.longitude)
                let c = GisAreaCalculator.calculatePolygonCentroid(trackPoints)
                features.append(GisFeature(
                    id: "\(layerId)_trk_\(features.count)",
                    layerId: layerId,
                    shapeType: .line,
                    points: trackPoints,
                    attributes: ["name": currentName],
                    minLat: lats.min() ?? 0, maxLat: lats.max() ?? 0,
                    minLon: lons.min() ?? 0, maxLon: lons.max() ?? 0,
                    centroidLat: c.latitude, centroidLon: c.longitude
                ))
            }
            inTrk = false
            trackPoints = []
        }
        currentText = ""
    }
}
