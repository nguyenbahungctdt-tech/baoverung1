import SwiftUI

struct PatrolDarkHeader: View {
    let title: String
    let subtitle: String
    let onBack: () -> Void
    var onSave: (() -> Void)? = nil

    var body: some View {
        HStack(spacing: 10) {
            Button(action: onBack) {
                Image(systemName: "arrow.left")
                    .font(.system(size: 18, weight: .bold))
                    .foregroundColor(.white)
            }
            VStack(alignment: .leading, spacing: 2) {
                Text(title)
                    .font(.system(size: 15, weight: .black))
                    .foregroundColor(.white)
                    .lineLimit(1)
                Text(subtitle)
                    .font(.system(size: 11.5, weight: .semibold))
                    .foregroundColor(Color(hex: "#4ADE80"))
                    .lineLimit(1)
            }
            Spacer()
            if let onSave {
                Button(action: onSave) {
                    Text("LƯU")
                        .font(.system(size: 12, weight: .black))
                        .padding(.horizontal, 14)
                        .padding(.vertical, 7)
                        .background(Color(hex: "#52B788"))
                        .foregroundColor(Color(hex: "#0F172A"))
                        .cornerRadius(10)
                }
            }
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 12)
        .background(Color(hex: "#0F172A"))
    }
}

struct OutlinedIconField: View {
    let icon: String
    let placeholder: String
    @Binding var text: String
    var axis: Axis = .horizontal

    var body: some View {
        HStack(alignment: .top, spacing: 10) {
            Image(systemName: icon)
                .foregroundColor(Color(hex: "#475569"))
                .frame(width: 20)
                .padding(.top, 2)
            TextField(placeholder, text: $text, axis: axis)
                .font(.system(size: 14))
                .lineLimit(axis == .vertical ? 2...5 : 1...1)
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 13)
        .background(Color.white)
        .overlay(RoundedRectangle(cornerRadius: 12).stroke(Color.gray.opacity(0.45), lineWidth: 1))
        .cornerRadius(12)
    }
}

struct LocationSummaryBanner: View {
    let location: GpsPoint?
    let centralMeridian: Double
    let zoneDegrees: Int

    var body: some View {
        Section("Vị trí hiện trường") {
            if let loc = location {
                let vn = CoordinateSystemConverter.wgs84ToVn2000(lat: loc.latitude, lon: loc.longitude, cm: centralMeridian, zd: zoneDegrees)
                Text(String(format: "WGS-84: %.6f, %.6f", loc.latitude, loc.longitude)).font(.caption)
                Text(String(format: "VN-2000: X=%.2f, Y=%.2f", vn.x, vn.y))
                    .font(.caption.bold())
                    .foregroundColor(AppColors.forestGreenMain)
            } else {
                Text("Chưa có tín hiệu GPS — sẽ dùng tọa độ mặc định khi lưu.")
                    .font(.caption).foregroundColor(.orange)
            }
        }
    }
}
