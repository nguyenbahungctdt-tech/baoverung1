import SwiftUI

struct FloraFaunaFormView: View {
    @EnvironmentObject private var viewModel: MainViewModel
    @ObservedObject private var tracking = LocationTrackingService.shared
    @Environment(\.dismiss) private var dismiss

    @State private var vietnameseName = ""
    @State private var scientificName = ""
    @State private var protectionGroup = "IA"
    @State private var iucnStatus = "LC"
    @State private var count = ""
    @State private var habitatType = ""
    @State private var appearanceDescription = ""
    @State private var features = ""
    @State private var compartment = ""
    @State private var subCompartment = ""
    @State private var plot = ""

    var body: some View {
        Form {
            LocationSummaryBanner(
                location: tracking.currentLocation,
                centralMeridian: viewModel.vn2000CentralMeridian,
                zoneDegrees: viewModel.vn2000ZoneDegrees
            )
            Section("Thông tin loài") {
                TextField("Tên tiếng Việt", text: $vietnameseName)
                TextField("Tên khoa học", text: $scientificName)
                Picker("Nhóm bảo vệ (NĐ 85/2025)", selection: $protectionGroup) {
                    ForEach(["IA", "IB", "IIA", "IIB", "Thông thường"], id: \.self) { Text($0).tag($0) }
                }
                Picker("Tình trạng IUCN", selection: $iucnStatus) {
                    ForEach(["LC", "VU", "EN", "CR", "EW", "EX"], id: \.self) { Text($0).tag($0) }
                }
                TextField("Số lượng / Mật độ", text: $count)
                TextField("Sinh cảnh", text: $habitatType)
            }
            Section("Đặc điểm & Vị trí") {
                TextField("Mô tả hình thái", text: $appearanceDescription, axis: .vertical)
                TextField("Đặc điểm nhận dạng", text: $features, axis: .vertical)
                TextField("Tiểu khu", text: $compartment)
                TextField("Khoảnh", text: $subCompartment)
                TextField("Lô", text: $plot)
            }
        }
        .navigationTitle("Điều tra ĐTV")
        .toolbar {
            ToolbarItem(placement: .cancellationAction) { Button("Hủy") { dismiss() } }
            ToolbarItem(placement: .confirmationAction) {
                Button("Lưu") {
                    let loc = tracking.currentLocation ?? GpsPoint(latitude: 11.9404, longitude: 108.4378)
                    let vn = CoordinateSystemConverter.wgs84ToVn2000(lat: loc.latitude, lon: loc.longitude, cm: viewModel.vn2000CentralMeridian, zd: viewModel.vn2000ZoneDegrees)
                    let entity = FloraFaunaLogEntity(
                        id: nil,
                        officerName: viewModel.userSession.effectiveName(),
                        latitude: loc.latitude,
                        longitude: loc.longitude,
                        altitude: loc.altitude,
                        vn2000X: vn.x,
                        vn2000Y: vn.y,
                        accuracy: loc.accuracy,
                        satellitesCount: loc.satellitesCount,
                        appearanceDescription: appearanceDescription,
                        features: features,
                        count: count,
                        habitatType: habitatType,
                        userEmail: viewModel.userSession.email,
                        vietnameseName: vietnameseName,
                        scientificName: scientificName,
                        protectionGroup: protectionGroup,
                        iucnStatus: iucnStatus,
                        compartment: compartment,
                        subCompartment: subCompartment,
                        plot: plot
                    )
                    viewModel.saveFloraFauna(entity)
                    dismiss()
                }
            }
        }
    }
}
