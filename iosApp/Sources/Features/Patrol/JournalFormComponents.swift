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
                    .font(.system(size: 14.5, weight: .black))
                    .foregroundColor(.white)
                    .lineLimit(1)
                Text(subtitle)
                    .font(.system(size: 11, weight: .semibold))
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
        .padding(.vertical, 12)
        .background(Color.white)
        .overlay(RoundedRectangle(cornerRadius: 12).stroke(Color.gray.opacity(0.45), lineWidth: 1))
        .cornerRadius(12)
    }
}

struct CompartmentTripleRow: View {
    @Binding var compartment: String
    @Binding var subCompartment: String
    @Binding var plot: String

    var body: some View {
        HStack(spacing: 8) {
            TextField("Tiểu khu", text: $compartment)
                .padding(11).background(Color.white)
                .overlay(RoundedRectangle(cornerRadius: 12).stroke(Color.gray.opacity(0.45), lineWidth: 1))
            TextField("Khoảnh", text: $subCompartment)
                .padding(11).background(Color.white)
                .overlay(RoundedRectangle(cornerRadius: 12).stroke(Color.gray.opacity(0.45), lineWidth: 1))
            TextField("Lô", text: $plot)
                .padding(11).background(Color.white)
                .overlay(RoundedRectangle(cornerRadius: 12).stroke(Color.gray.opacity(0.45), lineWidth: 1))
        }
    }
}

struct SectionBannerTitle: View {
    let icon: String
    let title: String

    var body: some View {
        HStack(spacing: 8) {
            ZStack {
                Circle().fill(Color(hex: "#E8F5E9")).frame(width: 28, height: 28)
                Image(systemName: icon).foregroundColor(AppColors.forestGreenMain).font(.caption)
            }
            Text(title)
                .font(.system(size: 12, weight: .heavy))
                .foregroundColor(AppColors.forestGreenMain)
        }
        .padding(.top, 4)
    }
}

/// Thanh công cụ đáy thống nhất cho 4 biểu mẫu: [Lưu] [Xuất Word] [Gửi Mail] [Trích lục]
struct ReportBottomActionBar: View {
    let onSave: () -> Void
    let onExportWord: () -> Void
    let onSendEmail: () -> Void
    let onMapExtract: () -> Void

    var body: some View {
        HStack(spacing: 8) {
            barBtn(icon: "checkmark.circle.fill", label: "Lưu", bg: AppColors.forestGreenMain, fg: .white, action: onSave)
            barBtn(icon: "doc.fill", label: "Xuất Word", bg: Color(hex: "#1D4ED8"), fg: .white, action: onExportWord)
            barBtn(icon: "envelope.fill", label: "Gửi Mail", bg: Color(hex: "#D97706"), fg: .white, action: onSendEmail)
            barBtn(icon: "map.fill", label: "Trích lục", bg: Color(hex: "#0F172A"), fg: Color(hex: "#34D399"), action: onMapExtract)
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 10)
        .background(Color.white)
        .overlay(Rectangle().frame(height: 0.6).foregroundColor(Color.gray.opacity(0.25)), alignment: .top)
    }

    private func barBtn(icon: String, label: String, bg: Color, fg: Color, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            VStack(spacing: 3) {
                Image(systemName: icon).font(.system(size: 15))
                Text(label).font(.system(size: 10.5, weight: .bold))
            }
            .frame(maxWidth: .infinity)
            .padding(.vertical, 8)
            .background(bg)
            .foregroundColor(fg)
            .cornerRadius(10)
        }
    }
}

struct LocationSummaryBanner: View {
    let location: GpsPoint?
    let centralMeridian: Double
    let zoneDegrees: Int

    var body: some View {
        VStack(alignment: .leading, spacing: 3) {
            if let loc = location {
                let vn = CoordinateSystemConverter.wgs84ToVn2000(lat: loc.latitude, lon: loc.longitude, cm: centralMeridian, zd: zoneDegrees)
                Text(String(format: "VN-2000: X = %.2f | Y = %.2f (±%.1fm)", vn.x, vn.y, loc.accuracy))
                    .font(.system(size: 12, weight: .bold))
                    .foregroundColor(AppColors.forestGreenDark)
                Text(String(format: "WGS-84: %.6f, %.6f • Cao độ: %.1fm", loc.latitude, loc.longitude, loc.altitude))
                    .font(.system(size: 11))
                    .foregroundColor(.secondary)
            } else {
                Text("Đang chờ GPS — sẽ dùng tọa độ mặc định khi lưu.")
                    .font(.caption).foregroundColor(.orange)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(11)
        .background(Color(hex: "#E8F5E9"))
        .overlay(RoundedRectangle(cornerRadius: 12).stroke(AppColors.forestGreenMain.opacity(0.35), lineWidth: 1))
        .cornerRadius(12)
    }
}
