import SwiftUI

struct SatelliteStatusBarView: View {
    let location: GpsPoint?
    let system: CoordinateSystem
    let headingDegrees: Double
    let onTapCompass: () -> Void

    var body: some View {
        HStack(spacing: 10) {
            Image(systemName: location == nil ? "location.slash.fill" : "location.fill")
                .foregroundColor(location == nil ? .orange : AppColors.navBarSelected)
            VStack(alignment: .leading, spacing: 2) {
                if let loc = location {
                    let coord = CoordinateSystemConverter.fromWgs84(lat: loc.latitude, lon: loc.longitude, system: system)
                    if system.projection == "WGS84" {
                        Text(String(format: "%.6f, %.6f  ±%.1fm", loc.latitude, loc.longitude, loc.accuracy))
                            .font(.caption.bold())
                            .foregroundColor(.white)
                    } else {
                        Text(String(format: "X: %.1f | Y: %.1f  ±%.1fm", coord.x, coord.y, loc.accuracy))
                            .font(.caption.bold())
                            .foregroundColor(.white)
                    }
                    Text(String(format: "%@ • H: %.1fm • %@", system.name, loc.altitude, GeometryUtils.formatCompassDirection(headingDegrees)))
                        .font(.caption2)
                        .foregroundColor(.white.opacity(0.8))
                        .lineLimit(1)
                } else {
                    Text("Đang tìm tín hiệu GPS...")
                        .font(.caption.bold())
                        .foregroundColor(.white)
                }
            }
            Spacer()
            Button(action: onTapCompass) {
                Image(systemName: "safari.fill")
                    .font(.title3)
                    .foregroundColor(.yellow)
            }
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 8)
        .background(Color.black.opacity(0.68))
        .cornerRadius(12)
    }
}

struct CoordinateSystemSelectorView: View {
    @Binding var selected: CoordinateSystem
    @Environment(\.dismiss) private var dismiss
    @State private var query = ""

    var filtered: [CoordinateSystem] {
        CoordinateSystemConverter.shared.initialize()
        let all = CoordinateSystemConverter.shared.systems
        let trimmed = query.trimmingCharacters(in: .whitespaces)
        guard !trimmed.isEmpty else { return all }
        return all.filter {
            $0.name.localizedCaseInsensitiveContains(trimmed) || $0.id.localizedCaseInsensitiveContains(trimmed)
        }
    }

    var body: some View {
        NavigationStack {
            List(filtered) { sys in
                Button {
                    selected = sys
                    dismiss()
                } label: {
                    HStack {
                        VStack(alignment: .leading) {
                            Text(sys.name).foregroundColor(.primary)
                            Text(String(format: "%@ • KTT %.2f° • Múi %d°", sys.id, sys.centralMeridian, sys.zoneDegrees))
                                .font(.caption).foregroundColor(.secondary)
                        }
                        Spacer()
                        if sys.id == selected.id {
                            Image(systemName: "checkmark").foregroundColor(AppColors.forestGreenMain)
                        }
                    }
                }
            }
            .searchable(text: $query, prompt: "Tìm tỉnh hoặc mã EPSG...")
            .navigationTitle("Chọn hệ tọa độ")
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Đóng") { dismiss() } }
            }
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
                    .stroke(AppColors.forestGreenMain.opacity(0.3), lineWidth: 8)
                    .frame(width: 220, height: 220)
                Image(systemName: "location.north.fill")
                    .font(.system(size: 80))
                    .foregroundColor(AppColors.errorRed)
                    .rotationEffect(.degrees(-tracking.headingDegrees))
            }
            Text(GeometryUtils.formatCompassDirection(tracking.headingDegrees))
                .font(AppTypography.displayLarge)

            if let loc = tracking.currentLocation {
                VStack(spacing: 6) {
                    Text(String(format: "WGS-84: %.6f, %.6f", loc.latitude, loc.longitude))
                    Text(String(format: "Cao độ (MSL): %.1f m", loc.altitude))
                    Text(String(format: "Độ chính xác ngang: ±%.1f m", loc.accuracy))
                }
                .font(.subheadline)
                .foregroundColor(.secondary)
            }
            Text("Lưu ý: iOS sử dụng định vị hợp nhất CoreLocation (không công bố danh sách SV/CN0 từng vệ tinh).")
                .font(.caption)
                .foregroundColor(.secondary)
                .multilineTextAlignment(.center)
                .padding(.horizontal)
            Spacer()
        }
        .padding(.top, 32)
        .navigationTitle("La bàn & GNSS")
        .toolbar {
            ToolbarItem(placement: .cancellationAction) { Button("Đóng") { dismiss() } }
        }
    }
}

struct PermissionDisclosureSheet: View {
    let onAccept: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 16) {
            Image(systemName: "shield.lefthalf.filled")
                .font(.system(size: 48))
                .foregroundColor(AppColors.forestGreenMain)
            Text("Quyền truy cập cần thiết")
                .font(AppTypography.titleLarge)
            Text("Bảo Vệ Rừng cần các quyền sau để hoạt động đầy đủ ngoài thực địa:")
                .font(.subheadline)
                .foregroundColor(.secondary)

            disclosureRow(icon: "location.fill", title: "Vị trí & Vị trí chạy nền", desc: "Hiển thị tọa độ VN-2000/WGS-84 và ghi vết GPS tracklog liên tục kể cả khi tắt màn hình.")
            disclosureRow(icon: "camera.fill", title: "Máy ảnh & Thư viện ảnh", desc: "Chụp và lưu ảnh hiện trường đã đóng dấu tọa độ/thời gian.")
            disclosureRow(icon: "folder.fill", title: "Tệp & Lưu trữ cục bộ", desc: "Nhập lớp bản đồ GIS offline và sao lưu cơ sở dữ liệu.")

            Spacer()
            Button(action: onAccept) {
                Text("Đồng ý & Tiếp tục")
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
