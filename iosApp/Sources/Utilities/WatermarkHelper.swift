import Foundation
import UIKit
import ImageIO
import MobileCoreServices
import UniformTypeIdentifiers

struct WatermarkSettings: Codable, Equatable {
    var showInfo: Bool = true
    var position: String = "BOTTOM_LEFT"
    var showOfficer: Bool = true
    var showDepartmentUnit: Bool = true
    var showTime: Bool = true
    var showAddress: Bool = true
    var showWgs84: Bool = true
    var showVn2000: Bool = true
    var showAltitude: Bool = true
    var showDirection: Bool = true
    var showAccuracy: Bool = true
    var labelColorHex: String = "#FFD700"
    var labelSize: CGFloat = 11.0
    var aspectRatio: String = "9:16"
    var imageQuality: CGFloat = 0.90
    var maxDimension: CGFloat = 2400
    var showSeparateStamp: Bool = false
    var separateStampPosition: String = "TOP_LEFT"
    var showLogo: Bool = true
    var logoType: String = "DEFAULT" // DEFAULT, SHIELD, PINE, STAR, CUSTOM, NONE
    var customLogoPath: String = ""
    var customLogoText: String = "Ứng dụng Bảo vệ rừng"
}

enum WatermarkHelper {
    static func cropToAspectRatio(_ image: UIImage, ratio: String) -> UIImage {
        let target: CGFloat?
        switch ratio {
        case "9:16": target = 9.0 / 16.0
        case "3:4": target = 3.0 / 4.0
        case "1:1": target = 1.0
        default: target = nil
        }
        guard let targetRatio = target else { return image }
        let w = image.size.width
        let h = image.size.height
        let current = w / max(h, 1)
        if abs(current - targetRatio) < 0.01 { return image }

        let cropRect: CGRect
        if current > targetRatio {
            let newW = h * targetRatio
            cropRect = CGRect(x: (w - newW) / 2.0, y: 0, width: newW, height: h)
        } else {
            let newH = w / targetRatio
            cropRect = CGRect(x: 0, y: (h - newH) / 2.0, width: w, height: newH)
        }

        let renderer = UIGraphicsImageRenderer(size: cropRect.size)
        return renderer.image { _ in
            image.draw(at: CGPoint(x: -cropRect.origin.x, y: -cropRect.origin.y))
        }
    }

    static func applyWatermark(
        to rawImage: UIImage,
        settings: WatermarkSettings,
        user: UserSession,
        lat: Double,
        lon: Double,
        altitude: Double,
        accuracy: Float,
        headingDegrees: Double,
        centralMeridian: Double,
        zoneDegrees: Int,
        provinceName: String,
        address: String = ""
    ) -> UIImage {
        let cropped = cropToAspectRatio(rawImage, ratio: settings.aspectRatio)
        let scaleDown = min(1.0, settings.maxDimension / max(cropped.size.width, cropped.size.height, 1.0))
        let outSize = CGSize(width: cropped.size.width * scaleDown, height: cropped.size.height * scaleDown)

        var lines: [String] = []
        if settings.showInfo {
            if settings.showOfficer {
                lines.append("Cán bộ: \(user.effectiveName())")
            }
            if settings.showDepartmentUnit {
                lines.append("\(user.effectiveDepartment()) - \(user.effectiveUnit())")
            }
            if settings.showTime {
                let df = DateFormatter()
                df.dateFormat = "dd/MM/yyyy HH:mm:ss"
                lines.append("Thời gian: \(df.string(from: Date()))")
            }
            if settings.showAddress && !address.isEmpty {
                lines.append("Địa điểm: \(address)")
            }
            if settings.showWgs84 {
                lines.append(String(format: "WGS-84: %.6f, %.6f", lat, lon))
            }
            if settings.showVn2000 {
                let vn = CoordinateSystemConverter.wgs84ToVn2000(lat: lat, lon: lon, cm: centralMeridian, zd: zoneDegrees)
                lines.append(String(format: "VN-2000 (%@): X=%.2f, Y=%.2f", provinceName, vn.x, vn.y))
            }
            var extras: [String] = []
            if settings.showAltitude { extras.append(String(format: "Cao độ: %.1fm", altitude)) }
            if settings.showDirection { extras.append("Hướng: \(GeometryUtils.formatCompassDirection(headingDegrees))") }
            if settings.showAccuracy { extras.append(String(format: "Sai số: ±%.1fm", accuracy)) }
            if !extras.isEmpty { lines.append(extras.joined(separator: " | ")) }
        }

        let renderer = UIGraphicsImageRenderer(size: outSize)
        return renderer.image { ctx in
            cropped.draw(in: CGRect(origin: .zero, size: outSize))
            guard !lines.isEmpty else { return }

            let fontSize = max(12.0, outSize.width * 0.022 * (settings.labelSize / 11.0))
            let font = UIFont.boldSystemFont(ofSize: fontSize)
            let textColor = UIColor(hex: settings.labelColorHex)
            let attrs: [NSAttributedString.Key: Any] = [
                .font: font,
                .foregroundColor: textColor
            ]

            let fullText = lines.joined(separator: "\n")
            let maxTextW = outSize.width - 40
            let textRect = (fullText as NSString).boundingRect(
                with: CGSize(width: maxTextW, height: outSize.height),
                options: [.usesLineFragmentOrigin, .usesFontLeading],
                attributes: attrs,
                context: nil
            )

            let pad: CGFloat = max(14, fontSize * 0.9)
            let boxW = min(outSize.width - 20, textRect.width + pad * 2)
            let boxH = textRect.height + pad * 2
            let originX: CGFloat = settings.position.contains("RIGHT") ? outSize.width - boxW - 12 : 12
            let originY: CGFloat = settings.position.contains("TOP") ? 12 : outSize.height - boxH - 12
            let bgRect = CGRect(x: originX, y: originY, width: boxW, height: boxH)

            ctx.cgContext.setFillColor(UIColor.black.withAlphaComponent(0.55).cgColor)
            let path = UIBezierPath(roundedRect: bgRect, cornerRadius: 10)
            ctx.cgContext.addPath(path.cgPath)
            ctx.cgContext.fillPath()

            (fullText as NSString).draw(
                in: bgRect.insetBy(dx: pad, dy: pad),
                withAttributes: attrs
            )

            if settings.showLogo && settings.logoType != "NONE" {
                let logoSize = max(36, outSize.width * 0.08)
                let logoRect = CGRect(x: outSize.width - logoSize - 16, y: 16, width: logoSize, height: logoSize)
                if settings.logoType == "CUSTOM", !settings.customLogoPath.isEmpty,
                   let custom = UIImage(contentsOfFile: settings.customLogoPath) {
                    custom.draw(in: logoRect)
                } else if let defaultLogo = UIImage(named: "app_icon_forestry.jpg") ?? Bundle.main.url(forResource: "app_icon_forestry", withExtension: "jpg").flatMap({ UIImage(contentsOfFile: $0.path) }) {
                    ctx.cgContext.saveGState()
                    UIBezierPath(roundedRect: logoRect, cornerRadius: logoSize / 2).addClip()
                    defaultLogo.draw(in: logoRect)
                    ctx.cgContext.restoreGState()
                }
            }
        }
    }

    /// Lưu ảnh JPEG có kèm metadata EXIF GPS
    static func saveGeotaggedJPEG(_ image: UIImage, lat: Double, lon: Double, altitude: Double, quality: CGFloat, filename: String) throws -> URL {
        let dir = StorageUtils.photosDirectory()
        let outURL = dir.appendingPathComponent(filename.hasSuffix(".jpg") ? filename : "\(filename).jpg")
        guard let jpegData = image.jpegData(compressionQuality: min(max(quality, 0.3), 1.0)) else {
            throw NSError(domain: "WatermarkHelper", code: -1, userInfo: [NSLocalizedDescriptionKey: "Không thể nén ảnh JPEG"])
        }

        if let source = CGImageSourceCreateWithData(jpegData as CFData, nil),
           let cgImage = CGImageSourceCreateImageAtIndex(source, 0, nil),
           let dest = CGImageDestinationCreateWithURL(outURL as CFURL, UTType.jpeg.identifier as CFString, 1, nil) {
            let gps: [String: Any] = [
                kCGImagePropertyGPSLatitude as String: abs(lat),
                kCGImagePropertyGPSLatitudeRef as String: lat >= 0 ? "N" : "S",
                kCGImagePropertyGPSLongitude as String: abs(lon),
                kCGImagePropertyGPSLongitudeRef as String: lon >= 0 ? "E" : "W",
                kCGImagePropertyGPSAltitude as String: abs(altitude),
                kCGImagePropertyGPSAltitudeRef as String: altitude >= 0 ? 0 : 1
            ]
            let props: [String: Any] = [
                kCGImageDestinationLossyCompressionQuality as String: quality,
                kCGImagePropertyGPSDictionary as String: gps
            ]
            CGImageDestinationAddImage(dest, cgImage, props as CFDictionary)
            if CGImageDestinationFinalize(dest) {
                return outURL
            }
        }

        try jpegData.write(to: outURL)
        return outURL
    }
}
