import SwiftUI

struct AddWaypointSheet: View {
    @EnvironmentObject private var viewModel: MainViewModel
    @ObservedObject private var tracking = LocationTrackingService.shared
    @Environment(\.dismiss) private var dismiss

    @State private var title = ""
    @State private var description = ""
    @State private var compartment = ""
    @State private var subCompartment = ""
    @State private var plot = ""
    @State private var forestOwner = ""

    var body: some View {
        let loc = tracking.currentLocation
        Form {
            Section("Tọa độ hiện tại") {
                if let loc {
                    let vn = CoordinateSystemConverter.wgs84ToVn2000(lat: loc.latitude, lon: loc.longitude, cm: viewModel.vn2000CentralMeridian, zd: viewModel.vn2000ZoneDegrees)
                    Text(String(format: "WGS-84: %.6f, %.6f", loc.latitude, loc.longitude))
                    Text(String(format: "VN-2000: X=%.2f, Y=%.2f", vn.x, vn.y))
                    Text(String(format: "Cao độ: %.1f m • Sai số: ±%.1f m", loc.altitude, loc.accuracy))
                        .font(.caption).foregroundColor(.secondary)
                } else {
                    Text("Đang chờ tín hiệu GPS...").foregroundColor(.orange)
                }
            }
            Section("Thông tin điểm mốc") {
                TextField("Tên điểm mốc", text: $title)
                TextField("Mô tả", text: $description)
                TextField("Tiểu khu", text: $compartment)
                TextField("Khoảnh", text: $subCompartment)
                TextField("Lô", text: $plot)
                TextField("Chủ rừng / Đơn vị", text: $forestOwner)
            }
        }
        .navigationTitle("Thêm điểm mốc")
        .toolbar {
            ToolbarItem(placement: .cancellationAction) { Button("Hủy") { dismiss() } }
            ToolbarItem(placement: .confirmationAction) {
                Button("Lưu") {
                    let lat = loc?.latitude ?? 11.9404
                    let lon = loc?.longitude ?? 108.4378
                    viewModel.saveWaypoint(
                        title: title,
                        desc: description,
                        lat: lat,
                        lon: lon,
                        altitude: loc?.altitude ?? 0,
                        accuracy: loc?.accuracy ?? 0,
                        compartment: compartment,
                        subCompartment: subCompartment,
                        plot: plot,
                        forestOwner: forestOwner
                    )
                    dismiss()
                }
            }
        }
    }
}
