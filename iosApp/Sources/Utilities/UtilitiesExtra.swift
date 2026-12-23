import Foundation
import SwiftUI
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

/// PDF Sơ đồ trích lục bản đồ chuẩn lâm nghiệp & địa chính (A4 Ngang 842x595 hoặc Dọc 595x842, tỷ lệ 1:500..1:5000, nhãn đơn/phân số, bảng tọa độ & 3 chữ ký)
enum MapExtractPdfGenerator {
    static func generatePdf(data: MapExtractData, isLandscape: Bool = true, scale: Int = 2000, labelFractionNumerator: String = "", labelFractionDenominator: String = "", forestOwner: String = "") throws -> URL {
        let pageW: CGFloat = isLandscape ? 842 : 595
        let pageH: CGFloat = isLandscape ? 595 : 842
        let pageRect = CGRect(x: 0, y: 0, width: pageW, height: pageH)
        let renderer = UIGraphicsPDFRenderer(bounds: pageRect)
        let outURL = StorageUtils.pdfDirectory().appendingPathComponent("TrichLuc_\(ReportNamingHelper.formatDate(data.timestampUtc)).pdf")

        try renderer.writePDF(to: outURL) { ctx in
            ctx.beginPage()
            let cg = ctx.cgContext

            // Outer double frame
            cg.setStrokeColor(UIColor.black.cgColor)
            cg.setLineWidth(1.6)
            cg.stroke(pageRect.insetBy(dx: 18, dy: 18))
            cg.setLineWidth(0.6)
            cg.stroke(pageRect.insetBy(dx: 22, dy: 22))

            // Title Header
            let titleAttrs: [NSAttributedString.Key: Any] = [.font: UIFont.boldSystemFont(ofSize: 16), .foregroundColor: UIColor(hex: "#1B5E20")]
            let subAttrs: [NSAttributedString.Key: Any] = [.font: UIFont.systemFont(ofSize: 10), .foregroundColor: UIColor.darkGray]
            let titleText = "SƠ ĐỒ TRÍCH LỤC HIỆN TRƯỜNG (\(data.title.uppercased()))"
            (titleText as NSString).draw(at: CGPoint(x: 34, y: 30), withAttributes: titleAttrs)
            let subText = "Tỷ lệ 1:\(scale) • Hệ quy chiếu: VN-2000 (KTT \(String(format: "%.2f°", data.centralMeridian)), múi \(data.zoneDegrees)°) • Ngày lập: \(ReportNamingHelper.formatDisplayDateTime(data.timestampUtc))"
            (subText as NSString).draw(at: CGPoint(x: 34, y: 52), withAttributes: subAttrs)

            // Layout map panel (left) + info panel (right) for landscape, stacked for portrait
            let mapFrame: CGRect
            let infoFrame: CGRect
            if isLandscape {
                mapFrame = CGRect(x: 34, y: 74, width: 510, height: pageH - 110)
                infoFrame = CGRect(x: 556, y: 74, width: pageW - 590, height: pageH - 110)
            } else {
                mapFrame = CGRect(x: 34, y: 74, width: pageW - 68, height: 390)
                infoFrame = CGRect(x: 34, y: 478, width: pageW - 68, height: pageH - 510)
            }

            // Grid lines inside map frame
            cg.setStrokeColor(UIColor.lightGray.withAlphaComponent(0.55).cgColor)
            cg.setLineWidth(0.5)
            for i in 1..<5 {
                let gx = mapFrame.minX + mapFrame.width * CGFloat(i) / 5.0
                let gy = mapFrame.minY + mapFrame.height * CGFloat(i) / 5.0
                cg.move(to: CGPoint(x: gx, y: mapFrame.minY)); cg.addLine(to: CGPoint(x: gx, y: mapFrame.maxY))
                cg.move(to: CGPoint(x: mapFrame.minX, y: gy)); cg.addLine(to: CGPoint(x: mapFrame.maxX, y: gy))
            }
            cg.strokePath()
            cg.setStrokeColor(UIColor.black.cgColor)
            cg.setLineWidth(1.2)
            cg.stroke(mapFrame)

            // North Arrow (B) top-right of mapFrame
            let nx = mapFrame.maxX - 28, ny = mapFrame.minY + 34
            ("B" as NSString).draw(at: CGPoint(x: nx - 4, y: ny - 26), withAttributes: [.font: UIFont.boldSystemFont(ofSize: 11), .foregroundColor: UIColor.red])
            cg.setStrokeColor(UIColor.red.cgColor); cg.setLineWidth(1.5)
            cg.move(to: CGPoint(x: nx, y: ny + 12)); cg.addLine(to: CGPoint(x: nx, y: ny - 10)); cg.strokePath()

            // Draw polygon / track / point geometry
            if data.points.count >= 2 {
                let lats = data.points.map(\.latitude), lons = data.points.map(\.longitude)
                if let minLat = lats.min(), let maxLat = lats.max(), let minLon = lons.min(), let maxLon = lons.max() {
                    let spanLon = max(maxLon - minLon, 1e-6), spanLat = max(maxLat - minLat, 1e-6)
                    let inner = mapFrame.insetBy(dx: 38, dy: 38)
                    cg.setStrokeColor(UIColor(hex: "#2E7D32").cgColor)
                    cg.setFillColor(UIColor(hex: "#2E7D32").withAlphaComponent(0.18).cgColor)
                    cg.setLineWidth(2.0)
                    cg.beginPath()
                    for (idx, pt) in data.points.enumerated() {
                        let px = inner.minX + CGFloat((pt.longitude - minLon) / spanLon) * inner.width
                        let py = inner.maxY - CGFloat((pt.latitude - minLat) / spanLat) * inner.height
                        if idx == 0 { cg.move(to: CGPoint(x: px, y: py)) } else { cg.addLine(to: CGPoint(x: px, y: py)) }
                    }
                    if data.points.count >= 3 { cg.closePath(); cg.drawPath(using: .fillStroke) } else { cg.strokePath() }

                    // Fraction label at centroid if provided
                    if !labelFractionNumerator.isEmpty || !labelFractionDenominator.isEmpty {
                        let cx = inner.midX, cy = inner.midY
                        let numAttrs: [NSAttributedString.Key: Any] = [.font: UIFont.boldSystemFont(ofSize: 10), .foregroundColor: UIColor.black]
                        let numS = (labelFractionNumerator as NSString).size(withAttributes: numAttrs)
                        let denS = (labelFractionDenominator as NSString).size(withAttributes: numAttrs)
                        (labelFractionNumerator as NSString).draw(at: CGPoint(x: cx - numS.width / 2, y: cy - numS.height - 2), withAttributes: numAttrs)
                        cg.setStrokeColor(UIColor.black.cgColor); cg.setLineWidth(0.9)
                        let lw = max(numS.width, denS.width, 28)
                        cg.move(to: CGPoint(x: cx - lw / 2, y: cy)); cg.addLine(to: CGPoint(x: cx + lw / 2, y: cy)); cg.strokePath()
                        (labelFractionDenominator as NSString).draw(at: CGPoint(x: cx - denS.width / 2, y: cy + 2), withAttributes: numAttrs)
                    }
                }
            } else if let only = data.points.first {
                cg.setFillColor(UIColor.red.cgColor)
                cg.fillEllipse(in: CGRect(x: mapFrame.midX - 6, y: mapFrame.midY - 6, width: 12, height: 12))
                let vn = CoordinateSystemConverter.wgs84ToVn2000(lat: only.latitude, lon: only.longitude, cm: data.centralMeridian, zd: data.zoneDegrees)
                (String(format: "X: %.1f | Y: %.1f", vn.x, vn.y) as NSString).draw(
                    at: CGPoint(x: mapFrame.midX - 55, y: mapFrame.midY + 12),
                    withAttributes: [.font: UIFont.boldSystemFont(ofSize: 10), .foregroundColor: UIColor.black]
                )
            }

            // Right/Bottom Info Panel
            cg.setStrokeColor(UIColor.black.cgColor); cg.setLineWidth(0.8); cg.stroke(infoFrame)
            ("THÔNG TIN LÔ / HIỆN TRƯỜNG" as NSString).draw(
                at: CGPoint(x: infoFrame.minX + 10, y: infoFrame.minY + 10),
                withAttributes: [.font: UIFont.boldSystemFont(ofSize: 11), .foregroundColor: UIColor(hex: "#1B5E20")]
            )
            let perimeter = GisAreaCalculator.calculatePolygonPerimeter(data.points)
            let infoBody = """
            Cán bộ: \(data.officerName)
            Đơn vị: \(data.department) - \(data.unit)
            Chủ rừng: \(forestOwner)
            Tiểu khu: \(data.compartment) | Khoảnh: \(data.subCompartment) | Lô: \(data.plot)
            Địa bàn: \(data.commune), \(data.district), \(data.province)
            Diện tích: \(String(format: "%.4f ha (%.0f m²)", data.areaHa, data.areaHa * 10000))
            Chu vi: \(String(format: "%.1f m", perimeter))
            Số đỉnh tọa độ: \(data.points.count)
            """
            (infoBody as NSString).draw(
                in: CGRect(x: infoFrame.minX + 10, y: infoFrame.minY + 32, width: infoFrame.width - 20, height: 180),
                withAttributes: [.font: UIFont.systemFont(ofSize: 9.5), .foregroundColor: UIColor.black]
            )

            // Signature area inside info panel bottom
            let sigY = infoFrame.maxY - 68
            cg.setStrokeColor(UIColor.lightGray.cgColor); cg.setLineWidth(0.6)
            cg.move(to: CGPoint(x: infoFrame.minX + 10, y: sigY - 8)); cg.addLine(to: CGPoint(x: infoFrame.maxX - 10, y: sigY - 8)); cg.strokePath()
            ("NGƯỜI LẬP TRÍCH LỤC" as NSString).draw(at: CGPoint(x: infoFrame.minX + 16, y: sigY), withAttributes: [.font: UIFont.boldSystemFont(ofSize: 9)])
            (data.officerName as NSString).draw(at: CGPoint(x: infoFrame.minX + 16, y: sigY + 42), withAttributes: [.font: UIFont.boldSystemFont(ofSize: 9.5)])
        }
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
    static func canSendMail() -> Bool {
        MFMailComposeViewController.canSendMail()
    }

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

/// SwiftUI Mail Composer (đính kèm trực tiếp .docx, .pdf, .gpx, .jpg)
struct MailComposeSheet: UIViewControllerRepresentable {
    let recipients: [String]
    let subject: String
    let body: String
    let attachmentURLs: [URL]
    @Environment(\.dismiss) private var dismiss

    func makeCoordinator() -> Coordinator { Coordinator(self) }

    func makeUIViewController(context: Context) -> MFMailComposeViewController {
        let vc = MFMailComposeViewController()
        vc.mailComposeDelegate = context.coordinator
        vc.setToRecipients(recipients)
        vc.setSubject(subject)
        vc.setMessageBody(body, isHTML: false)
        for url in attachmentURLs {
            if let data = try? Data(contentsOf: url) {
                let ext = url.pathExtension.lowercased()
                let mime: String
                switch ext {
                case "docx": mime = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                case "pdf": mime = "application/pdf"
                case "gpx": mime = "application/gpx+xml"
                case "jpg", "jpeg": mime = "image/jpeg"
                case "png": mime = "image/png"
                default: mime = "application/octet-stream"
                }
                vc.addAttachmentData(data, mimeType: mime, fileName: url.lastPathComponent)
            }
        }
        return vc
    }

    func updateUIViewController(_ uiViewController: MFMailComposeViewController, context: Context) {}

    final class Coordinator: NSObject, MFMailComposeViewControllerDelegate {
        let parent: MailComposeSheet
        init(_ parent: MailComposeSheet) { self.parent = parent }
        func mailComposeController(_ controller: MFMailComposeViewController, didFinishWith result: MFMailComposeResult, error: Error?) {
            parent.dismiss()
        }
    }
}

enum DocumentPickerHelper {}
