import Foundation
import UIKit
import ImageIO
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
    static func loadDefaultLogo() -> UIImage? {
        if let asset = UIImage(named: "app_icon_forestry") { return asset }
        if let url = Bundle.main.url(forResource: "app_icon_forestry", withExtension: "jpg") {
            return UIImage(contentsOfFile: url.path)
        }
        return nil
    }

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

    /// Vẽ watermark khớp 1:1 template tối (#D90F172A, #6638BDF8, gradient #4ADE80 -> labelColor -> #38BDF8) từ Android WatermarkHelper.kt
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

        let renderer = UIGraphicsImageRenderer(size: outSize)
        return renderer.image { rendererCtx in
            let cg = rendererCtx.cgContext
            cropped.draw(in: CGRect(origin: .zero, size: outSize))
            guard settings.showInfo else { return }

            let width = outSize.width
            let height = outSize.height
            let denom = max(20.0, 38.0 - min(max(settings.labelSize - 11.0, -4.0), 12.0))
            let baseTextSize = width / denom

            let labelColor = UIColor(hex: settings.labelColorHex)
            let regularAttrs: [NSAttributedString.Key: Any] = [
                .font: UIFont.systemFont(ofSize: baseTextSize, weight: .regular),
                .foregroundColor: UIColor(hex: "#F8FAFC")
            ]
            let headerAttrs: [NSAttributedString.Key: Any] = [
                .font: UIFont.boldSystemFont(ofSize: baseTextSize * 1.12),
                .foregroundColor: UIColor(hex: "#4ADE80")
            ]
            let unitAttrs: [NSAttributedString.Key: Any] = [
                .font: UIFont.boldSystemFont(ofSize: baseTextSize * 0.92),
                .foregroundColor: UIColor(hex: "#CBD5E1")
            ]
            let boldAttrs: [NSAttributedString.Key: Any] = [
                .font: UIFont.boldSystemFont(ofSize: baseTextSize),
                .foregroundColor: labelColor
            ]
            let brandAttrs: [NSAttributedString.Key: Any] = [
                .font: UIFont.boldSystemFont(ofSize: baseTextSize * 0.92),
                .foregroundColor: UIColor(hex: "#E2E8F0")
            ]

            let outerMargin = width * 0.025
            let padX = width * 0.024
            let padY = width * 0.020
            let accentW = max(width * 0.007, 4.0)
            let contentOffsetLeft = padX + accentW + baseTextSize * 0.45
            let lineSpacing = baseTextSize * 0.55
            let rowHeight = baseTextSize + lineSpacing
            let iconSize = baseTextSize * 0.85
            let iconGap = baseTextSize * 1.25
            let logoSize = baseTextSize * 1.75

            let timeDf = DateFormatter()
            timeDf.dateFormat = "dd/MM/yyyy HH:mm:ss"
            let timeStr = timeDf.string(from: Date())
            let wgsText = String(format: "WGS-84: %.6f, %.6f", lat, lon)
            let vn = CoordinateSystemConverter.wgs84ToVn2000(lat: lat, lon: lon, cm: centralMeridian, zd: zoneDegrees)
            let vnText = String(format: "X: %.2f | Y: %.2f (%@)", vn.x, vn.y, provinceName)
            let officerText = user.effectiveName().uppercased()
            let unitText = "\(user.effectiveDepartment()) • \(user.effectiveUnit())"
            let hasBrandIcon = settings.showLogo && settings.logoType != "NONE"
            let brandText = settings.customLogoText.trimmingCharacters(in: .whitespaces)
            let showBrandRow = settings.showLogo && (hasBrandIcon || !brandText.isEmpty)

            let hasHeader = settings.showOfficer || (settings.showDepartmentUnit && !unitText.isEmpty) || settings.showTime
            let hasBody = (settings.showAddress && !address.isEmpty) || settings.showWgs84 || settings.showVn2000 || settings.showAccuracy || settings.showAltitude || settings.showDirection

            var lineWidths: [CGFloat] = []
            var totalH = padY * 2

            if settings.showOfficer {
                lineWidths.append((officerText as NSString).size(withAttributes: headerAttrs).width)
                totalH += rowHeight * 1.05
            }
            if settings.showDepartmentUnit && !unitText.isEmpty {
                lineWidths.append((unitText as NSString).size(withAttributes: unitAttrs).width)
                totalH += rowHeight * 0.95
            }
            if settings.showTime {
                lineWidths.append(iconGap + (timeStr as NSString).size(withAttributes: regularAttrs).width)
                totalH += rowHeight
            }
            if hasHeader && hasBody { totalH += rowHeight * 0.35 }
            if settings.showAddress && !address.isEmpty {
                lineWidths.append(iconGap + (address as NSString).size(withAttributes: regularAttrs).width)
                totalH += rowHeight
            }
            if settings.showWgs84 {
                lineWidths.append(iconGap + (wgsText as NSString).size(withAttributes: regularAttrs).width)
                totalH += rowHeight
            }
            if settings.showVn2000 {
                lineWidths.append(iconGap + (vnText as NSString).size(withAttributes: boldAttrs).width)
                totalH += rowHeight
            }
            let statsRowActive = settings.showAccuracy || settings.showAltitude || settings.showDirection
            var statsWidth: CGFloat = 0
            if statsRowActive {
                if settings.showAccuracy {
                    statsWidth += iconGap + (String(format: "±%.1f m", accuracy) as NSString).size(withAttributes: boldAttrs).width + baseTextSize * 1.1
                }
                if settings.showAltitude {
                    statsWidth += iconGap + (String(format: "%.0f m", altitude) as NSString).size(withAttributes: boldAttrs).width + baseTextSize * 1.1
                }
                if settings.showDirection {
                    statsWidth += iconGap + (GeometryUtils.formatCompassDirection(headingDegrees) as NSString).size(withAttributes: boldAttrs).width
                }
                lineWidths.append(statsWidth)
                totalH += rowHeight * 1.08
            }
            if showBrandRow {
                let bw = (hasBrandIcon ? logoSize + baseTextSize * 0.55 : 0) + (brandText as NSString).size(withAttributes: brandAttrs).width
                lineWidths.append(bw)
                totalH += max(logoSize, rowHeight) + rowHeight * 0.35
            }

            let maxCardW = width - outerMargin * 2
            let contentMaxW = lineWidths.max() ?? width * 0.4
            let boxW = min(maxCardW, contentOffsetLeft + contentMaxW + padX)
            let boxH = totalH

            let startX: CGFloat = settings.position.contains("RIGHT") ? width - boxW - outerMargin : outerMargin
            let startY: CGFloat = settings.position.contains("TOP") ? outerMargin : height - boxH - outerMargin
            let cardRect = CGRect(x: startX, y: startY, width: boxW, height: boxH)
            let cornerR = baseTextSize * 0.65

            // 1. Dark Slate Card Background (#D90F172A) + Border (#6638BDF8)
            let cardPath = UIBezierPath(roundedRect: cardRect, cornerRadius: cornerR)
            cg.setFillColor(UIColor(hex: "#D90F172A").cgColor)
            cg.addPath(cardPath.cgPath)
            cg.fillPath()

            cg.setStrokeColor(UIColor(hex: "#6638BDF8").cgColor)
            cg.setLineWidth(max(width / 600.0, 2.0))
            cg.addPath(cardPath.cgPath)
            cg.strokePath()

            // 2. Left Vertical Gradient Accent Bar (#4ADE80 -> labelColor -> #38BDF8)
            let accentRect = CGRect(
                x: startX + padX * 0.65,
                y: startY + padY * 0.85,
                width: accentW,
                height: max(8, boxH - padY * 1.7)
            )
            cg.saveGState()
            UIBezierPath(roundedRect: accentRect, cornerRadius: accentW / 2).addClip()
            if let grad = CGGradient(
                colorsSpace: CGColorSpaceCreateDeviceRGB(),
                colors: [UIColor(hex: "#4ADE80").cgColor, labelColor.cgColor, UIColor(hex: "#38BDF8").cgColor] as CFArray,
                locations: [0.0, 0.5, 1.0]
            ) {
                cg.drawLinearGradient(
                    grad,
                    start: CGPoint(x: accentRect.midX, y: accentRect.minY),
                    end: CGPoint(x: accentRect.midX, y: accentRect.maxY),
                    options: []
                )
            }
            cg.restoreGState()

            let tx = startX + contentOffsetLeft
            var cy = startY + padY

            if settings.showOfficer {
                (officerText as NSString).draw(at: CGPoint(x: tx, y: cy), withAttributes: headerAttrs)
                cy += rowHeight * 1.05
            }
            if settings.showDepartmentUnit && !unitText.isEmpty {
                (unitText as NSString).draw(at: CGPoint(x: tx, y: cy), withAttributes: unitAttrs)
                cy += rowHeight * 0.95
            }
            if settings.showTime {
                drawSymbol(cg, symbol: "clock", x: tx, y: cy + (baseTextSize - iconSize) * 0.5, size: iconSize, tint: UIColor(hex: "#94A3B8"))
                (timeStr as NSString).draw(at: CGPoint(x: tx + iconGap, y: cy), withAttributes: regularAttrs)
                cy += rowHeight
            }
            if hasHeader && hasBody {
                let divY = cy + rowHeight * 0.1
                cg.setStrokeColor(UIColor(hex: "#554ADE80").cgColor)
                cg.setLineWidth(max(width / 550.0, 1.5))
                cg.move(to: CGPoint(x: tx, y: divY))
                cg.addLine(to: CGPoint(x: startX + boxW - padX, y: divY))
                cg.strokePath()
                cy += rowHeight * 0.35
            }
            if settings.showAddress && !address.isEmpty {
                drawSymbol(cg, symbol: "mappin.circle.fill", x: tx, y: cy + (baseTextSize - iconSize) * 0.5, size: iconSize, tint: UIColor(hex: "#38BDF8"))
                (address as NSString).draw(at: CGPoint(x: tx + iconGap, y: cy), withAttributes: regularAttrs)
                cy += rowHeight
            }
            if settings.showWgs84 {
                drawSymbol(cg, symbol: "globe", x: tx, y: cy + (baseTextSize - iconSize) * 0.5, size: iconSize, tint: UIColor(hex: "#38BDF8"))
                (wgsText as NSString).draw(at: CGPoint(x: tx + iconGap, y: cy), withAttributes: regularAttrs)
                cy += rowHeight
            }
            if settings.showVn2000 {
                drawSymbol(cg, symbol: "number", x: tx, y: cy + (baseTextSize - iconSize) * 0.5, size: iconSize, tint: labelColor)
                (vnText as NSString).draw(at: CGPoint(x: tx + iconGap, y: cy), withAttributes: boldAttrs)
                cy += rowHeight
            }
            if statsRowActive {
                var sx = tx
                if settings.showAccuracy {
                    let s = String(format: "±%.1f m", accuracy)
                    drawSymbol(cg, symbol: "scope", x: sx, y: cy + (baseTextSize - iconSize) * 0.5, size: iconSize, tint: labelColor)
                    (s as NSString).draw(at: CGPoint(x: sx + iconGap, y: cy), withAttributes: boldAttrs)
                    sx += iconGap + (s as NSString).size(withAttributes: boldAttrs).width + baseTextSize * 1.1
                }
                if settings.showAltitude {
                    let s = String(format: "%.0f m", altitude)
                    drawSymbol(cg, symbol: "mountain.2.fill", x: sx, y: cy + (baseTextSize - iconSize) * 0.5, size: iconSize, tint: UIColor(hex: "#4ADE80"))
                    (s as NSString).draw(at: CGPoint(x: sx + iconGap, y: cy), withAttributes: boldAttrs)
                    sx += iconGap + (s as NSString).size(withAttributes: boldAttrs).width + baseTextSize * 1.1
                }
                if settings.showDirection {
                    let s = GeometryUtils.formatCompassDirection(headingDegrees)
                    drawSymbol(cg, symbol: "safari", x: sx, y: cy + (baseTextSize - iconSize) * 0.5, size: iconSize, tint: UIColor(hex: "#38BDF8"))
                    (s as NSString).draw(at: CGPoint(x: sx + iconGap, y: cy), withAttributes: boldAttrs)
                }
                cy += rowHeight * 1.08
            }

            if showBrandRow {
                let divY = cy + 2
                cg.setStrokeColor(UIColor(hex: "#33FFFFFF").cgColor)
                cg.setLineWidth(max(width / 650.0, 1.0))
                cg.move(to: CGPoint(x: tx, y: divY))
                cg.addLine(to: CGPoint(x: startX + boxW - padX, y: divY))
                cg.strokePath()
                cy += rowHeight * 0.25

                var bx = tx
                if hasBrandIcon {
                    let logoRect = CGRect(x: tx, y: cy, width: logoSize, height: logoSize)
                    switch settings.logoType {
                    case "SHIELD": drawShieldLogo(cg, rect: logoRect)
                    case "PINE": drawPineLogo(cg, rect: logoRect)
                    case "STAR": drawStarLogo(cg, rect: logoRect)
                    default:
                        let custom = (settings.logoType == "CUSTOM" && !settings.customLogoPath.isEmpty)
                            ? UIImage(contentsOfFile: settings.customLogoPath)
                            : loadDefaultLogo()
                        if let logoImg = custom {
                            cg.saveGState()
                            UIBezierPath(roundedRect: logoRect, cornerRadius: logoSize * 0.22).addClip()
                            logoImg.draw(in: logoRect)
                            cg.restoreGState()
                        } else {
                            drawShieldLogo(cg, rect: logoRect)
                        }
                    }
                    bx += logoSize + baseTextSize * 0.55
                }
                if !brandText.isEmpty {
                    let textH = (brandText as NSString).size(withAttributes: brandAttrs).height
                    (brandText as NSString).draw(at: CGPoint(x: bx, y: cy + (logoSize - textH) * 0.5), withAttributes: brandAttrs)
                }
            }
        }
    }

    private static func drawSymbol(_ cg: CGContext, symbol: String, x: CGFloat, y: CGFloat, size: CGFloat, tint: UIColor) {
        if let img = UIImage(systemName: symbol)?.withTintColor(tint, renderingMode: .alwaysOriginal) {
            img.draw(in: CGRect(x: x, y: y, width: size, height: size))
        }
    }

    private static func drawShieldLogo(_ cg: CGContext, rect: CGRect) {
        let bg = UIBezierPath(roundedRect: rect, cornerRadius: rect.width * 0.22)
        cg.setFillColor(UIColor(hex: "#166534").cgColor)
        cg.addPath(bg.cgPath); cg.fillPath()
        let cx = rect.midX, top = rect.minY + rect.height * 0.16, bottom = rect.maxY - rect.height * 0.14
        let left = rect.minX + rect.width * 0.22, right = rect.maxX - rect.width * 0.22, midY = rect.minY + rect.height * 0.52
        let p = UIBezierPath()
        p.move(to: CGPoint(x: cx, y: top))
        p.addLine(to: CGPoint(x: right, y: top + rect.height * 0.12))
        p.addLine(to: CGPoint(x: right, y: midY))
        p.addQuadCurve(to: CGPoint(x: cx, y: bottom), controlPoint: CGPoint(x: right, y: bottom - rect.height * 0.1))
        p.addQuadCurve(to: CGPoint(x: left, y: midY), controlPoint: CGPoint(x: left, y: bottom - rect.height * 0.1))
        p.addLine(to: CGPoint(x: left, y: top + rect.height * 0.12))
        p.close()
        cg.setFillColor(UIColor(hex: "#4ADE80").cgColor)
        cg.addPath(p.cgPath); cg.fillPath()
    }

    private static func drawPineLogo(_ cg: CGContext, rect: CGRect) {
        let bg = UIBezierPath(roundedRect: rect, cornerRadius: rect.width * 0.22)
        cg.setFillColor(UIColor(hex: "#14532D").cgColor)
        cg.addPath(bg.cgPath); cg.fillPath()
        let cx = rect.midX, w = rect.width, h = rect.height
        let p1 = UIBezierPath()
        p1.move(to: CGPoint(x: cx, y: rect.minY + h * 0.15))
        p1.addLine(to: CGPoint(x: cx + w * 0.26, y: rect.minY + h * 0.48))
        p1.addLine(to: CGPoint(x: cx - w * 0.26, y: rect.minY + h * 0.48))
        p1.close()
        let p2 = UIBezierPath()
        p2.move(to: CGPoint(x: cx, y: rect.minY + h * 0.36))
        p2.addLine(to: CGPoint(x: cx + w * 0.34, y: rect.minY + h * 0.74))
        p2.addLine(to: CGPoint(x: cx - w * 0.34, y: rect.minY + h * 0.74))
        p2.close()
        cg.setFillColor(UIColor(hex: "#4ADE80").cgColor)
        cg.addPath(p1.cgPath); cg.fillPath()
        cg.addPath(p2.cgPath); cg.fillPath()
        cg.setFillColor(UIColor(hex: "#FBBF24").cgColor)
        cg.fill(CGRect(x: cx - w * 0.07, y: rect.minY + h * 0.74, width: w * 0.14, height: h * 0.14))
    }

    private static func drawStarLogo(_ cg: CGContext, rect: CGRect) {
        let bg = UIBezierPath(roundedRect: rect, cornerRadius: rect.width * 0.22)
        cg.setFillColor(UIColor(hex: "#991B1B").cgColor)
        cg.addPath(bg.cgPath); cg.fillPath()
        let cx = rect.midX, cy = rect.midY
        let outerR = rect.width * 0.36, innerR = outerR * 0.42
        let p = UIBezierPath()
        for i in 0..<10 {
            let angle = (Double(i) * 36.0 - 90.0) * .pi / 180.0
            let r = i % 2 == 0 ? outerR : innerR
            let pt = CGPoint(x: cx + r * cos(angle), y: cy + r * sin(angle))
            if i == 0 { p.move(to: pt) } else { p.addLine(to: pt) }
        }
        p.close()
        cg.setFillColor(UIColor(hex: "#FFD700").cgColor)
        cg.addPath(p.cgPath); cg.fillPath()
    }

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
            if CGImageDestinationFinalize(dest) { return outURL }
        }
        try jpegData.write(to: outURL)
        return outURL
    }
}
