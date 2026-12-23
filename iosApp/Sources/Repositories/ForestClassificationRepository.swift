import Foundation

enum ForestClassificationRepository {
    struct ForestCodeInfo: Identifiable {
        let id: String
        let label: String
        let colorHex: String
    }

    static let defaultCodes: [ForestCodeInfo] = [
        ForestCodeInfo(id: "TXG", label: "Rừng gỗ tự nhiên núi đất giàu", colorHex: "#1B5E20"),
        ForestCodeInfo(id: "TXB", label: "Rừng gỗ tự nhiên núi đất trung bình", colorHex: "#2E7D32"),
        ForestCodeInfo(id: "TXN", label: "Rừng gỗ tự nhiên núi đất nghèo", colorHex: "#558B2F"),
        ForestCodeInfo(id: "TXP", label: "Rừng gỗ tự nhiên phục hồi", colorHex: "#8BC34A"),
        ForestCodeInfo(id: "RTG", label: "Rừng trồng gỗ", colorHex: "#66BB6A"),
        ForestCodeInfo(id: "TNK", label: "Rừng tre nứa", colorHex: "#9CCC65"),
        ForestCodeInfo(id: "DT1", label: "Đất trống nhóm 1", colorHex: "#FFF59D"),
        ForestCodeInfo(id: "DT2", label: "Đất trống nhóm 2", colorHex: "#FFE082"),
        ForestCodeInfo(id: "NNP", label: "Đất nông nghiệp", colorHex: "#FFCC80"),
        ForestCodeInfo(id: "MN", label: "Mặt nước", colorHex: "#64B5F6")
    ]

    static func colorHex(for code: String) -> String {
        let upper = code.trimmingCharacters(in: .whitespaces).uppercased()
        return defaultCodes.first(where: { $0.id == upper })?.colorHex ?? "#2E7D32"
    }
}
