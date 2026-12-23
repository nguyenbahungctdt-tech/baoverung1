import Foundation

enum ReportNamingHelper {
    static func cleanOfficerName(_ name: String) -> String {
        let normalized = name.folding(options: [.diacriticInsensitive, .caseInsensitive], locale: Locale(identifier: "vi_VN"))
            .replacingOccurrences(of: "đ", with: "d")
            .replacingOccurrences(of: "Đ", with: "D")
        let allowed = normalized.replacingOccurrences(of: "[^A-Za-z0-9_]", with: "_", options: .regularExpression)
        let collapsed = allowed.replacingOccurrences(of: "_+", with: "_", options: .regularExpression)
        return collapsed.trimmingCharacters(in: CharacterSet(charactersIn: "_")).isEmpty ? "CanBo" : collapsed.trimmingCharacters(in: CharacterSet(charactersIn: "_"))
    }

    static func formatDate(_ timestampUtc: Int64) -> String {
        let df = DateFormatter()
        df.dateFormat = "yyyyMMdd_HHmm"
        return df.string(from: Date(timeIntervalSince1970: Double(timestampUtc) / 1000.0))
    }

    static func formatDayKey(_ timestampUtc: Int64) -> String {
        let df = DateFormatter()
        df.dateFormat = "yyyy-MM-dd"
        return df.string(from: Date(timeIntervalSince1970: Double(timestampUtc) / 1000.0))
    }

    static func formatDisplayDateTime(_ timestampUtc: Int64) -> String {
        let df = DateFormatter()
        df.dateFormat = "dd/MM/yyyy HH:mm:ss"
        return df.string(from: Date(timeIntervalSince1970: Double(timestampUtc) / 1000.0))
    }
}
