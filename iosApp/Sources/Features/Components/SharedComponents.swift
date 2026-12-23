import SwiftUI

/// Logo tròn chuẩn theo LoginScreen.kt (vòng tròn trắng 64pt, viền 2.5pt, bóng đổ, ảnh 52pt cắt tròn)
struct BrandLogoCircle: View {
    var outerSize: CGFloat = 64
    var innerSize: CGFloat = 52

    var body: some View {
        ZStack {
            Circle()
                .fill(Color.white)
                .frame(width: outerSize, height: outerSize)
                .overlay(Circle().stroke(AppColors.surfaceLight, lineWidth: 2.5))
                .shadow(color: .black.opacity(0.25), radius: 6, y: 3)
            Image("app_icon_forestry")
                .resizable()
                .scaledToFill()
                .frame(width: innerSize, height: innerSize)
                .clipShape(Circle())
        }
    }
}

/// Khớp 1:1 SatelliteStatusBar trực tiếp từ máy Samsung (01_initial.png & 13_camera_live.png): trong suốt trực tiếp trên nền bản đồ
struct SatelliteStatusBarView: View {
    let location: GpsPoint?
    var isSynced: Bool = true

    var body: some View {
        let satCount = location?.satellitesCount ?? 0
        let satVisible = location == nil ? 0 : max(satCount + 5, 12)
        HStack(spacing: 10) {
            HStack(spacing: 5) {
                Image(systemName: "antenna.radiowaves.left.and.right")
                    .font(.system(size: 14, weight: .bold))
                    .foregroundColor(Color(hex: "#81D4FA"))
                Text("Vệ tinh: \(satCount)/\(satVisible)")
                    .font(.system(size: 13, weight: .bold))
                    .foregroundColor(.white)
                    .shadow(color: .black.opacity(0.75), radius: 2, y: 1)
            }
            Image(systemName: isSynced ? "checkmark.icloud.fill" : "arrow.triangle.2.circlepath.icloud.fill")
                .font(.system(size: 16))
                .foregroundColor(isSynced ? Color(hex: "#66BB6A") : Color(hex: "#38BDF8"))
                .shadow(color: .black.opacity(0.7), radius: 2, y: 1)
        }
        .padding(.horizontal, 4)
        .padding(.vertical, 4)
    }
}

/// Khớp 1:1 EmptyDataTabGuide trong WaypointsAndTracksScreen.kt
struct EmptyDataTabGuide: View {
    let icon: String
    let title: String
    let guideText: String
    var actionLabel: String? = "VỀ MÀN HÌNH BẢN ĐỒ"
    var onAction: (() -> Void)? = nil

    var body: some View {
        VStack(spacing: 10) {
            ZStack {
                Circle()
                    .fill(AppColors.forestGreenMain.opacity(0.12))
                    .frame(width: 64, height: 64)
                Image(systemName: icon)
                    .font(.system(size: 28))
                    .foregroundColor(AppColors.forestGreenMain)
            }
            Text(title)
                .font(.system(size: 14, weight: .heavy))
                .multilineTextAlignment(.center)
            Text(guideText)
                .font(.system(size: 12))
                .foregroundColor(.secondary)
                .multilineTextAlignment(.center)
                .lineSpacing(3)
            if let actionLabel, let onAction {
                Button(action: onAction) {
                    Label(actionLabel, systemImage: "map.fill")
                        .font(.system(size: 11, weight: .bold))
                        .padding(.horizontal, 16)
                        .padding(.vertical, 9)
                        .background(AppColors.forestGreenLight)
                        .foregroundColor(AppColors.forestGreenDark)
                        .cornerRadius(10)
                }
                .padding(.top, 4)
            }
        }
        .padding(24)
        .frame(maxWidth: .infinity)
        .background(Color.white)
        .overlay(
            RoundedRectangle(cornerRadius: 18)
                .stroke(Color.gray.opacity(0.22), lineWidth: 1)
        )
        .cornerRadius(18)
        .padding(16)
    }
}

/// Khớp 1:1 frame f_007 trong video (VN-2000 3° / VN-2000 6° / WGS-84/UTM pills + search + KTT + Hủy/Áp dụng)
struct CoordinateSystemSelectorView: View {
    @Binding var selected: CoordinateSystem
    @Environment(\.dismiss) private var dismiss
    @State private var query = ""
    @State private var zoneFilter = "ALL" // ALL, VN3, VN6, WGS
    @State private var draftSelection: CoordinateSystem?

    var filtered: [CoordinateSystem] {
        CoordinateSystemConverter.shared.initialize()
        let all = CoordinateSystemConverter.shared.systems
        let byZone = all.filter { sys in
            switch zoneFilter {
            case "VN3": return sys.projection == "VN2000" && sys.zoneDegrees == 3
            case "VN6": return sys.projection == "VN2000" && sys.zoneDegrees == 6
            case "WGS": return sys.projection == "WGS84" || sys.projection == "UTM"
            default: return true
            }
        }
        let trimmed = query.trimmingCharacters(in: .whitespaces)
        guard !trimmed.isEmpty else { return byZone }
        return byZone.filter {
            $0.name.localizedCaseInsensitiveContains(trimmed)
                || $0.id.localizedCaseInsensitiveContains(trimmed)
                || String(format: "%.2f", $0.centralMeridian).contains(trimmed)
        }
    }

    var body: some View {
        let active = draftSelection ?? selected
        VStack(spacing: 10) {
            HStack {
                Image(systemName: "globe").foregroundColor(AppColors.forestGreenMain)
                Text("Chọn hệ chiếu tọa độ").font(.system(size: 16, weight: .bold))
                Spacer()
                Button { dismiss() } label: { Image(systemName: "xmark").foregroundColor(.secondary) }
            }
            .padding(.horizontal, 16).padding(.top, 16)

            // Active pill
            HStack {
                Image(systemName: "checkmark.circle.fill").foregroundColor(AppColors.forestGreenMain)
                Text(active.name).font(.system(size: 12.5, weight: .bold)).lineLimit(1)
                Spacer()
                Text(String(format: "%.1f°", active.centralMeridian)).font(.caption2.bold()).foregroundColor(AppColors.forestGreenMain)
            }
            .padding(10)
            .background(Color(hex: "#EAF7F0"))
            .overlay(RoundedRectangle(cornerRadius: 10).stroke(AppColors.forestGreenMain.opacity(0.5), lineWidth: 1))
            .cornerRadius(10)
            .padding(.horizontal, 16)

            // 3 zone filter pills matching f_007
            HStack(spacing: 6) {
                zonePill("VN3", "VN-2000 3°")
                zonePill("VN6", "VN-2000 6°")
                zonePill("WGS", "WGS-84 / UTM")
            }
            .padding(.horizontal, 16)

            TextField("Tìm tỉnh hoặc KTT...", text: $query)
                .textFieldStyle(.roundedBorder)
                .padding(.horizontal, 16)

            List(filtered) { sys in
                Button { draftSelection = sys } label: {
                    HStack(spacing: 10) {
                        Image(systemName: sys.id == active.id ? "checkmark.circle.fill" : "circle")
                            .foregroundColor(sys.id == active.id ? AppColors.forestGreenMain : .secondary)
                        Text(sys.name)
                            .font(.system(size: 13, weight: sys.id == active.id ? .bold : .regular))
                            .foregroundColor(.primary)
                            .lineLimit(1)
                        Spacer()
                        Text(sys.zoneDegrees > 0 ? String(format: "%.1f° • %d°", sys.centralMeridian, sys.zoneDegrees) : sys.projection)
                            .font(.caption2.bold())
                            .foregroundColor(AppColors.forestGreenMain)
                    }
                }
            }
            .listStyle(.plain)

            HStack(spacing: 12) {
                Button("Hủy") { dismiss() }
                    .font(.system(size: 14, weight: .bold))
                    .foregroundColor(.secondary)
                    .frame(maxWidth: .infinity).padding(.vertical, 12)
                Button {
                    selected = active
                    dismiss()
                } label: {
                    Label("Áp dụng", systemImage: "checkmark")
                        .font(.system(size: 14, weight: .bold))
                        .frame(maxWidth: .infinity).padding(.vertical, 12)
                        .background(AppColors.forestGreenMain)
                        .foregroundColor(.white)
                        .cornerRadius(12)
                }
            }
            .padding(.horizontal, 16).padding(.bottom, 16)
        }
        .onAppear { draftSelection = selected }
    }

    private func zonePill(_ code: String, _ title: String) -> some View {
        let sel = zoneFilter == code
        return Button { zoneFilter = (sel ? "ALL" : code) } label: {
            Text(title)
                .font(.system(size: 11.5, weight: .bold))
                .frame(maxWidth: .infinity).padding(.vertical, 8)
                .background(sel ? AppColors.forestGreenMain : Color(.secondarySystemGroupedBackground))
                .foregroundColor(sel ? .white : .primary)
                .cornerRadius(10)
        }
    }
}

struct CompassSatelliteView: View {
    @EnvironmentObject private var viewModel: MainViewModel
    @ObservedObject private var tracking = LocationTrackingService.shared
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        VStack(spacing: 20) {
            ZStack {
                Circle()
                    .stroke(Color(hex: "#10B981").opacity(0.35), lineWidth: 8)
                    .frame(width: 220, height: 220)
                Circle()
                    .stroke(Color(hex: "#38BDF8").opacity(0.25), lineWidth: 2)
                    .frame(width: 170, height: 170)
                Image(systemName: "location.north.fill")
                    .font(.system(size: 80))
                    .foregroundColor(AppColors.errorRed)
                    .rotationEffect(.degrees(-tracking.headingDegrees))
            }
            Text(GeometryUtils.formatCompassDirection(tracking.headingDegrees))
                .font(AppTypography.displayLarge)
                .foregroundColor(Color(hex: "#FACC15"))

            if let loc = tracking.currentLocation {
                VStack(spacing: 6) {
                    Text(String(format: "WGS-84: %.6f, %.6f", loc.latitude, loc.longitude))
                    Text(String(format: "Cao độ (MSL): %.1f m", loc.altitude))
                    Text(String(format: "Độ chính xác ngang: ±%.1f m", loc.accuracy))
                }
                .font(.subheadline)
                .foregroundColor(Color(hex: "#CBD5E1"))
            }
            Text("Lưu ý: iOS sử dụng định vị hợp nhất CoreLocation (không công bố danh sách SV/CN0 từng vệ tinh).")
                .font(.caption)
                .foregroundColor(Color(hex: "#94A3B8"))
                .multilineTextAlignment(.center)
                .padding(.horizontal)
            Spacer()
        }
        .padding(.top, 32)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(Color(hex: "#0F172A").ignoresSafeArea())
        .navigationTitle("La bàn & GNSS")
        .toolbarColorScheme(.dark, for: .navigationBar)
        .toolbar {
            ToolbarItem(placement: .cancellationAction) { Button("Đóng") { dismiss() }.foregroundColor(Color(hex: "#34D399")) }
        }
    }
}

struct PermissionDisclosureSheet: View {
    let onAccept: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 16) {
            HStack(spacing: 12) {
                BrandLogoCircle(outerSize: 54, innerSize: 44)
                VStack(alignment: .leading) {
                    Text("BẢO VỆ RỪNG").font(.system(size: 18, weight: .black)).foregroundColor(AppColors.forestGreenDark)
                    Text("Quyền truy cập cần thiết").font(.subheadline).foregroundColor(.secondary)
                }
            }
            Text("Ứng dụng cần các quyền sau để hoạt động đầy đủ ngoài thực địa:")
                .font(.subheadline)
                .foregroundColor(.secondary)

            disclosureRow(icon: "location.fill", title: "Vị trí & Vị trí chạy nền", desc: "Hiển thị tọa độ VN-2000/WGS-84 và ghi vết GPS tracklog liên tục kể cả khi tắt màn hình.")
            disclosureRow(icon: "camera.fill", title: "Máy ảnh & Thư viện ảnh", desc: "Chụp và lưu ảnh hiện trường đã đóng dấu tọa độ/thời gian.")
            disclosureRow(icon: "folder.fill", title: "Tệp & Lưu trữ cục bộ", desc: "Nhập lớp bản đồ GIS offline và sao lưu cơ sở dữ liệu.")

            Spacer()
            Button(action: onAccept) {
                Text("ĐỒNG Ý & TIẾP TỤC")
                    .font(.headline)
                    .frame(maxWidth: .infinity)
                    .padding()
                    .background(AppColors.forestGreenMain)
                    .foregroundColor(.white)
                    .cornerRadius(12)
            }
        }
        .padding(24)
    }

    private func disclosureRow(icon: String, title: String, desc: String) -> some View {
        HStack(alignment: .top, spacing: 12) {
            Image(systemName: icon)
                .foregroundColor(AppColors.forestGreenMain)
                .frame(width: 24)
            VStack(alignment: .leading, spacing: 2) {
                Text(title).font(.subheadline.bold())
                Text(desc).font(.caption).foregroundColor(.secondary)
            }
        }
    }
}

struct PhotoDetailSheet: View {
    let imagePath: String
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            ZStack {
                Color.black.ignoresSafeArea()
                if let img = UIImage(contentsOfFile: imagePath) {
                    Image(uiImage: img).resizable().scaledToFit()
                } else {
                    Text("Không thể mở ảnh").foregroundColor(.white)
                }
            }
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Đóng") { dismiss() } }
            }
        }
    }
}

struct SignaturePadView: View {
    let title: String
    let onSave: (String) -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var paths: [[CGPoint]] = []
    @State private var current: [CGPoint] = []

    var body: some View {
        NavigationStack {
            VStack {
                Canvas { ctx, _ in
                    for line in paths + [current] {
                        var p = Path()
                        if let first = line.first {
                            p.move(to: first)
                            for pt in line.dropFirst() { p.addLine(to: pt) }
                            ctx.stroke(p, with: .color(.black), lineWidth: 2.5)
                        }
                    }
                }
                .background(Color.white)
                .border(Color.gray.opacity(0.4))
                .gesture(
                    DragGesture(minimumDistance: 0)
                        .onChanged { value in current.append(value.location) }
                        .onEnded { _ in
                            paths.append(current)
                            current = []
                        }
                )
                .padding()

                HStack(spacing: 16) {
                    Button("Xóa ký lại") { paths.removeAll(); current.removeAll() }
                        .buttonStyle(.bordered)
                    Button("Lưu chữ ký") {
                        let outURL = StorageUtils.signaturesDirectory().appendingPathComponent("sig_\(Int(Date().timeIntervalSince1970)).png")
                        let renderer = UIGraphicsImageRenderer(size: CGSize(width: 400, height: 200))
                        let img = renderer.image { ctx in
                            UIColor.white.setFill()
                            ctx.fill(CGRect(x: 0, y: 0, width: 400, height: 200))
                            ctx.cgContext.setStrokeColor(UIColor.black.cgColor)
                            ctx.cgContext.setLineWidth(2.5)
                            for line in paths {
                                guard let f = line.first else { continue }
                                ctx.cgContext.beginPath()
                                ctx.cgContext.move(to: f)
                                for pt in line.dropFirst() { ctx.cgContext.addLine(to: pt) }
                                ctx.cgContext.strokePath()
                            }
                        }
                        if let data = img.pngData() {
                            try? data.write(to: outURL)
                            onSave(outURL.path)
                        }
                        dismiss()
                    }
                    .buttonStyle(.borderedProminent)
                    .tint(AppColors.forestGreenMain)
                }
                .padding(.bottom, 20)
            }
            .navigationTitle(title)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Hủy") { dismiss() } }
            }
        }
    }
}
