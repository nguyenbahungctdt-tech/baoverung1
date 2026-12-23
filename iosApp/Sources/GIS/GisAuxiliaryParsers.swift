import Foundation

struct PrjMetadata {
    var centralMeridian: Double = 105.0
    var zoneDegrees: Int = 6
    var datumName: String = "VN-2000"
}

enum PrjParser {
    static func parse(wkt: String) -> PrjMetadata {
        var meta = PrjMetadata()
        if let range = wkt.range(of: #"central_meridian",\s*([0-9.]+)"#, options: [.regularExpression, .caseInsensitive]) {
            let sub = String(wkt[range]).split(separator: ",").last?.trimmingCharacters(in: .whitespaces) ?? "105.0"
            meta.centralMeridian = Double(sub) ?? 105.0
        }
        if let range = wkt.range(of: #"scale_factor",\s*([0-9.]+)"#, options: [.regularExpression, .caseInsensitive]) {
            let sub = String(wkt[range]).split(separator: ",").last?.trimmingCharacters(in: .whitespaces) ?? "0.9996"
            let k = Double(sub) ?? 0.9996
            meta.zoneDegrees = k < 0.9997 ? 6 : 3
        }
        if wkt.localizedCaseInsensitiveContains("WGS") && !wkt.localizedCaseInsensitiveContains("VN") {
            meta.datumName = "WGS-84"
        }
        return meta
    }
}

enum SpatialExportHelper {
    static func exportWaypointsGeoJson(_ waypoints: [WaypointEntity]) -> Data? {
        let features: [[String: Any]] = waypoints.map { wp in
            [
                "type": "Feature",
                "geometry": ["type": "Point", "coordinates": [wp.longitude, wp.latitude, wp.altitude]],
                "properties": [
                    "title": wp.title,
                    "description": wp.description,
                    "vn2000X": wp.vn2000X,
                    "vn2000Y": wp.vn2000Y,
                    "compartment": wp.compartment,
                    "subCompartment": wp.subCompartment,
                    "plot": wp.plot,
                    "category": wp.category
                ]
            ]
        }
        let collection: [String: Any] = ["type": "FeatureCollection", "features": features]
        return try? JSONSerialization.data(withJSONObject: collection, options: [.prettyPrinted])
    }
}

enum SatelliteTileHttpClient {
    static let session: URLSession = {
        let cfg = URLSessionConfiguration.default
        cfg.timeoutIntervalForRequest = 15
        cfg.httpAdditionalHeaders = ["User-Agent": "BaoVeRung-iOS/1.22"]
        return URLSession(configuration: cfg)
    }()
}

enum DwgCloudConverter {
    static func convertDwg(fileURL: URL, serverEndpoint: String) async throws -> URL {
        guard let endpoint = URL(string: serverEndpoint) else {
            throw URLError(.badURL)
        }
        var request = URLRequest(url: endpoint)
        request.httpMethod = "POST"
        let boundary = "Boundary-\(UUID().uuidString)"
        request.setValue("multipart/form-data; boundary=\(boundary)", forHTTPHeaderField: "Content-Type")
        var body = Data()
        body.append("--\(boundary)\r\n".data(using: .utf8)!)
        body.append("Content-Disposition: form-data; name=\"file\"; filename=\"\(fileURL.lastPathComponent)\"\r\n".data(using: .utf8)!)
        body.append("Content-Type: application/octet-stream\r\n\r\n".data(using: .utf8)!)
        body.append(try Data(contentsOf: fileURL))
        body.append("\r\n--\(boundary)--\r\n".data(using: .utf8)!)
        request.httpBody = body

        let (data, response) = try await SatelliteTileHttpClient.session.data(for: request)
        guard let http = response as? HTTPURLResponse, (200...299).contains(http.statusCode) else {
            throw URLError(.badServerResponse)
        }
        let outURL = StorageUtils.gisDirectory().appendingPathComponent(fileURL.deletingPathExtension().lastPathComponent + ".geojson")
        try data.write(to: outURL)
        return outURL
    }
}

// MARK: - Stubs chờ port chi tiết giai đoạn tiếp theo (tham chiếu SYNC_MANIFEST.md)
enum ShapefileParser { static func parse(url: URL, layerId: Int64) throws -> [GisFeature] { [] } }
enum MapInfoTabParser { static func parse(url: URL, layerId: Int64) throws -> [GisFeature] { [] } }
enum MifParser { static func parse(url: URL, layerId: Int64) throws -> [GisFeature] { [] } }
enum DxfParser { static func parse(url: URL, layerId: Int64) throws -> [GisFeature] { [] } }
enum DgnParser { static func parse(url: URL, layerId: Int64) throws -> [GisFeature] { [] } }
enum CadCoordinateResolver {}
enum ContourLayerManager {}
enum PatternStyleManager {}
enum RasterParser {}
enum TileDownloader {}
enum GoogleDriveFolderDownloader {}
enum ZipExporter {}
enum MapInfoEncodingConverter {}
enum NativeGdalParser {}
enum BvrCadDgnNative {}
