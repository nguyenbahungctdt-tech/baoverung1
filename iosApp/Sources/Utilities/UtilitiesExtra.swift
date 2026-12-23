import Foundation
import UIKit
import MessageUI

enum WeatherHelper {
    static func fetchCurrentWeather(lat: Double, lon: Double) async -> String {
        guard let url = URL(string: String(format: "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f&current_weather=true", lat, lon)) else {
            return "Không rõ"
        }
        do {
            let (data, _) = try await SatelliteTileHttpClient.session.data(from: url)
            if let root = try JSONSerialization.jsonObject(with: data) as? [String: Any],
               let current = root["current_weather"] as? [String: Any],
               let temp = current["temperature"] as? Double {
                return String(format: "%.1f°C", temp)
            }
        } catch {}
        return "Không rõ"
    }
}

enum MapExtractPdfGenerator {
    static func generatePdf(data: MapExtractData) throws -> URL {
        let pageRect = CGRect(x: 0, y: 0, width: 595, height: 842) // A4
        let renderer = UIGraphicsPDFRenderer(bounds: pageRect)
        let outURL = StorageUtils.pdfDirectory().appendingPathComponent("trichluc_\(ReportNamingHelper.formatDate(data.timestampUtc)).pdf")

        try renderer.writePDF(to: outURL) { ctx in
            ctx.beginPage()
            let titleAttrs: [NSAttributedString.Key: Any] = [.font: UIFont.boldSystemFont(ofSize: 18), .foregroundColor: UIColor.black]
            let bodyAttrs: [NSAttributedString.Key: Any] = [.font: UIFont.systemFont(ofSize: 12), .foregroundColor: UIColor.darkGray]
            ("SƠ ĐỒ TRÍCH LỤC BẢN ĐỒ - BẢO VỆ RỪNG" as NSString).draw(at: CGPoint(x: 40, y: 40), withAttributes: titleAttrs)

            let info = """
            Tiêu đề: \(data.title)
            Cán bộ thực hiện: \(data.officerName)
            Đơn vị: \(data.unit) - \(data.department)
            Địa bàn: Lô \(data.plot), Khoảnh \(data.subCompartment), TK \(data.compartment), \(data.commune), \(data.district), \(data.province)
            Diện tích: \(String(format: "%.4f ha", data.areaHa))
            Hệ quy chiếu: VN-2000 (KTT \(data.centralMeridian)°, múi \(data.zoneDegrees)°)
            Số đỉnh tọa độ: \(data.points.count)
            """
            (info as NSString).draw(in: CGRect(x: 40, y: 80, width: 515, height: 220), withAttributes: bodyAttrs)

            // Vẽ khung sơ đồ ranh giới đơn giản
            let mapFrame = CGRect(x: 40, y: 310, width: 515, height: 420)
            ctx.cgContext.setStrokeColor(UIColor.black.cgColor)
            ctx.cgContext.setLineWidth(1.5)
            ctx.cgContext.stroke(mapFrame)

            if data.points.count >= 2 {
                let lats = data.points.map(\.latitude)
                let lons = data.points.map(\.longitude)
                if let minLat = lats.min(), let maxLat = lats.max(), let minLon = lons.min(), let maxLon = lons.max() {
                    let spanLon = max(maxLon - minLon, 1e-6)
                    let spanLat = max(maxLat - minLat, 1e-6)
                    let inner = mapFrame.insetBy(dx: 30, dy: 30)
                    ctx.cgContext.setStrokeColor(UIColor(hex: "#2E7D32").cgColor)
                    ctx.cgContext.setFillColor(UIColor(hex: "#2E7D32").withAlphaComponent(0.2).cgColor)
                    ctx.cgContext.setLineWidth(2.0)
                    ctx.cgContext.beginPath()
                    for (idx, pt) in data.points.enumerated() {
                        let px = inner.minX + CGFloat((pt.longitude - minLon) / spanLon) * inner.width
                        let py = inner.maxY - CGFloat((pt.latitude - minLat) / spanLat) * inner.height
                        if idx == 0 { ctx.cgContext.move(to: CGPoint(x: px, y: py)) }
                        else { ctx.cgContext.addLine(to: CGPoint(x: px, y: py)) }
                    }
                    if data.points.count >= 3 {
                        ctx.cgContext.closePath()
                        ctx.cgContext.drawPath(using: .fillStroke)
                    } else {
                        ctx.cgContext.strokePath()
                    }
                }
            }
        }
        return outURL
    }
}

enum WordExportHelper {
    /// Tạo tệp báo cáo văn bản (RTF/TXT tương thích Word trên iOS thay cho Apache POI)
    static func exportPatrolReport(_ log: PatrolLogEntity) throws -> URL {
        let content = """
        BIÊN BẢN GHI NHẬN SỰ VỤ VI PHẠM
        Loại vụ việc: \(log.incidentType)
        Lĩnh vực: \(log.violationField)
        Thời gian phát hiện: \(ReportNamingHelper.formatDisplayDateTime(log.discoveryTimeUtc))
        Cán bộ lập biên bản: \(log.leaderName)
        Tọa độ WGS-84: \(log.latitude), \(log.longitude)
        Tọa độ VN-2000: X=\(String(format: "%.2f", log.vn2000X)), Y=\(String(format: "%.2f", log.vn2000Y))
        Địa điểm: Lô \(log.plot), Khoảnh \(log.subCompartment), TK \(log.compartment), \(log.commune), \(log.district), \(log.province)
        Người vi phạm: \(log.violatorName) (\(log.violatorIdCard))
        Tang vật/phương tiện tạm giữ: \(log.confiscatedTools)
        Khối lượng lâm sản: \(log.confiscatedVolume)
        Ghi nhận hiện trường: \(log.onSiteRecordings)
        Biện pháp xử lý tại chỗ: \(log.onSiteAction)
        Ghi chú: \(log.notes)
        """
        let outURL = StorageUtils.rootDirectory().appendingPathComponent("bienban_\(log.id ?? 0).txt")
        try content.write(to: outURL, atomically: true, encoding: .utf8)
        return outURL
    }
}

enum PhotoAttachmentScanner {
    static func splitPaths(_ raw: String?) -> [String] {
        guard let raw, !raw.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else { return [] }
        return raw.split(separator: "|").map { $0.trimmingCharacters(in: .whitespaces) }.filter { !$0.isEmpty }
    }

    static func joinPaths(_ paths: [String]) -> String {
        paths.filter { !$0.isEmpty }.joined(separator: "|")
    }
}

enum EmailSenderHelper {
    static func openMailto(to: String, subject: String, body: String) {
        var comps = URLComponents()
        comps.scheme = "mailto"
        comps.path = to
        comps.queryItems = [
            URLQueryItem(name: "subject", value: subject),
            URLQueryItem(name: "body", value: body)
        ]
        if let url = comps.url {
            DispatchQueue.main.async { UIApplication.shared.open(url) }
        }
    }
}

enum DocumentPickerHelper {}
