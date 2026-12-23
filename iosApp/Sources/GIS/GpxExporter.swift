import Foundation

enum GpxExporter {
    static func exportTrack(title: String, points: [GpsPoint]) -> String {
        let iso = ISO8601DateFormatter()
        let safeTitle = title
            .replacingOccurrences(of: "&", with: "&amp;")
            .replacingOccurrences(of: "<", with: "&lt;")
            .replacingOccurrences(of: ">", with: "&gt;")
        var lines: [String] = [
            "<?xml version=\"1.0\" encoding=\"UTF-8\"?>",
            "<gpx version=\"1.1\" creator=\"BaoVeRung-iOS\" xmlns=\"http://www.topografix.com/GPX/1/1\">",
            "  <trk>",
            "    <name>\(safeTitle)</name>",
            "    <trkseg>"
        ]
        for pt in points {
            let date = Date(timeIntervalSince1970: Double(pt.timestampUtc) / 1000.0)
            lines.append(String(format: "      <trkpt lat=\"%.7f\" lon=\"%.7f\"><ele>%.2f</ele><time>%@</time></trkpt>", pt.latitude, pt.longitude, pt.altitude, iso.string(from: date)))
        }
        lines.append(contentsOf: ["    </trkseg>", "  </trk>", "</gpx>"])
        return lines.joined(separator: "\n")
    }

    static func saveTrackToFile(title: String, points: [GpsPoint], filename: String) throws -> URL {
        let dir = StorageUtils.gpxDirectory()
        try FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        let url = dir.appendingPathComponent(filename.hasSuffix(".gpx") ? filename : "\(filename).gpx")
        try exportTrack(title: title, points: points).write(to: url, atomically: true, encoding: .utf8)
        return url
    }
}
