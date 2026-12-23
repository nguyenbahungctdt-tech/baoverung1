import Foundation

final class SurveyRepository {
    let db = AppDatabase.shared
    let prefs = UserPreferencesManager()

    func loadAllWaypoints() -> [WaypointEntity] { (try? db.waypointDao.fetchAll()) ?? [] }
    func loadAllTracks() -> [TrackLogEntity] { (try? db.trackLogDao.fetchAll()) ?? [] }
    func loadAllPatrols() -> [PatrolLogEntity] { (try? db.patrolLogDao.fetchAll()) ?? [] }
    func loadAllJournals() -> [DailyJournalEntity] { (try? db.dailyJournalDao.fetchAll()) ?? [] }
    func loadAllPolygons() -> [PolygonEntity] { (try? db.polygonDao.fetchAll()) ?? [] }
    func loadAllFloraFauna() -> [FloraFaunaLogEntity] { (try? db.floraFaunaLogDao.fetchAll()) ?? [] }
    func loadAllNaturalImpacts() -> [NaturalImpactLogEntity] { (try? db.naturalImpactLogDao.fetchAll()) ?? [] }
    func loadAllGisLayers() -> [GisLayerEntity] { (try? db.gisLayerDao.fetchAll()) ?? [] }
    func loadPendingEmails() -> [EmailQueueEntity] { (try? db.emailQueueDao.fetchPending()) ?? [] }

    func importGisFile(url: URL) throws -> GisLayerEntity {
        let ext = url.pathExtension.lowercased()
        let dest = StorageUtils.gisDirectory().appendingPathComponent(url.lastPathComponent)
        let scoped = url.startAccessingSecurityScopedResource()
        defer { if scoped { url.stopAccessingSecurityScopedResource() } }

        if FileManager.default.fileExists(atPath: dest.path) {
            try FileManager.default.removeItem(at: dest)
        }
        try FileManager.default.copyItem(at: url, to: dest)

        let fileType: String
        switch ext {
        case "geojson", "json": fileType = "GEOJSON"
        case "kml": fileType = "KML"
        case "gpx": fileType = "GPX"
        case "csv": fileType = "CSV"
        case "mbtiles": fileType = "MBTILES"
        case "shp": fileType = "SHP"
        case "tab": fileType = "TAB"
        case "mif": fileType = "MIF"
        case "dxf": fileType = "DXF"
        case "dgn": fileType = "DGN"
        default: fileType = ext.uppercased()
        }

        var layer = GisLayerEntity(
            name: url.deletingPathExtension().lastPathComponent,
            fileType: fileType,
            filePath: dest.path,
            centralMeridian: prefs.vn2000CentralMeridian,
            zoneDegrees: prefs.vn2000ZoneDegrees,
            coordinateSystem: prefs.activeCoordinateSystem
        )
        let layerId = try db.gisLayerDao.insert(layer)
        layer.id = layerId

        let parsed: [GisFeature]
        switch fileType {
        case "GEOJSON": parsed = (try? GeoJsonParser.parse(url: dest, layerId: layerId)) ?? []
        case "KML": parsed = (try? KmlParser.parse(url: dest, layerId: layerId)) ?? []
        case "GPX": parsed = (try? GpxParser.parse(url: dest, layerId: layerId)) ?? []
        case "CSV": parsed = (try? CsvGisParser.parse(url: dest, layerId: layerId, centralMeridian: layer.centralMeridian, zoneDegrees: layer.zoneDegrees)) ?? []
        default: parsed = []
        }

        if !parsed.isEmpty {
            let encoder = JSONEncoder()
            let entities: [GisFeatureEntity] = parsed.map { f in
                let ptsJson = (try? encoder.encode(f.points)).flatMap { String(data: $0, encoding: .utf8) } ?? "[]"
                let attrJson = (try? JSONSerialization.data(withJSONObject: f.attributes)).flatMap { String(data: $0, encoding: .utf8) } ?? "{}"
                return GisFeatureEntity(
                    uid: nil,
                    featureId: f.id,
                    layerId: layerId,
                    shapeType: f.shapeType.rawValue,
                    pointsJson: ptsJson,
                    attributesJson: attrJson,
                    minLat: f.minLat,
                    maxLat: f.maxLat,
                    minLon: f.minLon,
                    maxLon: f.maxLon
                )
            }
            try db.gisFeatureDao.insertBatch(entities)
        }
        return layer
    }

    func decodePoints(from json: String) -> [GpsPoint] {
        guard let data = json.data(using: .utf8) else { return [] }
        return (try? JSONDecoder().decode([GpsPoint].self, from: data)) ?? []
    }

    func encodePoints(_ points: [GpsPoint]) -> String {
        guard let data = try? JSONEncoder().encode(points),
              let str = String(data: data, encoding: .utf8) else { return "[]" }
        return str
    }

    func clearCaches() {
        db.backupToDocuments()
    }
}
