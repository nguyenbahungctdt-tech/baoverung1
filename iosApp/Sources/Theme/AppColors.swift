import SwiftUI
import UIKit

enum AppColors {
    static let forestGreenMain = Color(hex: "#2E7D32")
    static let forestGreenLight = Color(hex: "#E8F5E9")
    static let forestGreenDark = Color(hex: "#1B5E20")

    static let earthBrown = Color(hex: "#8D6E63")
    static let earthBrownDark = Color(hex: "#4E342E")
    static let secondaryContainer = Color(hex: "#D7CCC8")

    static let mossGreen = Color(hex: "#689F38")
    static let deepForest = Color(hex: "#004D40")

    static let surfaceLight = Color(hex: "#FCFDF6")
    static let onSurfaceDark = Color(hex: "#1A1C19")
    static let errorRed = Color(hex: "#BA1A1A")

    // Bottom Navigation Bar palette from MainActivity.kt
    static let navBarBackground = Color(hex: "#0F172A")
    static let navBarSelected = Color(hex: "#34D399")
    static let navBarUnselected = Color(hex: "#94A3B8")
    static let navBarIndicator = Color(red: 16/255, green: 185/255, blue: 129/255, opacity: 0.18)

    static let watermarkGold = UIColor(hex: "#FFD700")
}

extension Color {
    init(hex: String) {
        let cleaned = hex.trimmingCharacters(in: CharacterSet.alphanumerics.inverted)
        var int: UInt64 = 0
        Scanner(string: cleaned).scanHexInt64(&int)
        let a, r, g, b: UInt64
        switch cleaned.count {
        case 3:
            (a, r, g, b) = (255, (int >> 8) * 17, (int >> 4 & 0xF) * 17, (int & 0xF) * 17)
        case 6:
            (a, r, g, b) = (255, int >> 16, int >> 8 & 0xFF, int & 0xFF)
        case 8:
            (a, r, g, b) = (int >> 24, int >> 16 & 0xFF, int >> 8 & 0xFF, int & 0xFF)
        default:
            (a, r, g, b) = (255, 46, 125, 50)
        }
        self.init(
            .sRGB,
            red: Double(r) / 255.0,
            green: Double(g) / 255.0,
            blue: Double(b) / 255.0,
            opacity: Double(a) / 255.0
        )
    }
}

extension UIColor {
    convenience init(hex: String) {
        let cleaned = hex.trimmingCharacters(in: CharacterSet.alphanumerics.inverted)
        var int: UInt64 = 0
        Scanner(string: cleaned).scanHexInt64(&int)
        let a, r, g, b: UInt64
        switch cleaned.count {
        case 6:
            (a, r, g, b) = (255, int >> 16, int >> 8 & 0xFF, int & 0xFF)
        case 8:
            (a, r, g, b) = (int >> 24, int >> 16 & 0xFF, int >> 8 & 0xFF, int & 0xFF)
        default:
            (a, r, g, b) = (255, 255, 215, 0)
        }
        self.init(
            red: CGFloat(r) / 255.0,
            green: CGFloat(g) / 255.0,
            blue: CGFloat(b) / 255.0,
            alpha: CGFloat(a) / 255.0
        )
    }

    var hexStringARGB: String {
        var r: CGFloat = 0, g: CGFloat = 0, b: CGFloat = 0, a: CGFloat = 0
        getRed(&r, green: &g, blue: &b, alpha: &a)
        return String(format: "#%02X%02X%02X%02X", Int(a * 255), Int(r * 255), Int(g * 255), Int(b * 255))
    }
}
