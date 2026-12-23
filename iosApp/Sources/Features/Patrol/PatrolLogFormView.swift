import SwiftUI

struct PatrolLogFormView: View {
    @EnvironmentObject private var viewModel: MainViewModel
    @ObservedObject private var tracking = LocationTrackingService.shared
    @Environment(\.dismiss) private var dismiss

    private let incidentTypes = [
        "Phá rừng trái pháp luật",
        "Khai thác gỗ trái phép",
        "Lấn chiếm đất rừng",
        "Cháy rừng",
        "Săn bẫy ĐTVHD",
        "Vận chuyển lâm sản trái phép",
        "Khác"
    ]

    @State private var incidentType = "Phá rừng trái pháp luật"
    @State private var violationField = "Lâm nghiệp"
    @State private var leaderName = ""
    @State private var province = ""
    @State private var district = ""
    @State private var commune = ""
    @State private var compartment = ""
    @State private var subCompartment = ""
    @State private var plot = ""
    @State private var violatorName = ""
    @State private var violatorIdCard = ""
    @State private var confiscatedTools = ""
    @State private var confiscatedVolume = ""
    @State private var onSiteRecordings = ""
    @State private var onSiteAction = ""
    @State private var notes = ""
    @State private var showSignaturePad = false
    @State private var signaturePath = ""

    var body: some View {
        Form {
            LocationSummaryBanner(
                location: tracking.currentLocation,
                centralMeridian: viewModel.vn2000CentralMeridian,
                zoneDegrees: viewModel.vn2000ZoneDegrees
            )
            Section("Thông tin sự vụ") {
                Picker("Loại vi phạm", selection: $incidentType) {
                    ForEach(incidentTypes, id: \.self) { Text($0).tag($0) }
                }
                Picker("Lĩnh vực", selection: $violationField) {
                    Text("Lâm nghiệp").tag("Lâm nghiệp")
                    Text("Đất đai").tag("Đất đai")
                }
                TextField("Trưởng đoàn / Cán bộ lập biên bản", text: $leaderName)
            }
            Section("Địa điểm xảy ra") {
                TextField("Tỉnh/TP", text: $province)
                TextField("Huyện/Thị xã", text: $district)
                TextField("Xã/Phường", text: $commune)
                TextField("Tiểu khu", text: $compartment)
                TextField("Khoảnh", text: $subCompartment)
                TextField("Lô", text: $plot)
            }
            Section("Đối tượng & Tang vật") {
                TextField("Họ tên người vi phạm", text: $violatorName)
                TextField("CCCD/CMND", text: $violatorIdCard)
                TextField("Tang vật/phương tiện tạm giữ", text: $confiscatedTools)
                TextField("Khối lượng lâm sản", text: $confiscatedVolume)
            }
            Section("Ghi nhận & Xử lý") {
                TextField("Ghi nhận tại hiện trường", text: $onSiteRecordings, axis: .vertical)
                TextField("Biện pháp xử lý tại chỗ", text: $onSiteAction, axis: .vertical)
                TextField("Ghi chú", text: $notes, axis: .vertical)
                Button(signaturePath.isEmpty ? "Ký xác nhận biên bản" : "Đã ký xác nhận (Ký lại)") {
                    showSignaturePad = true
                }
            }
        }
        .navigationTitle("Biên bản sự vụ")
        .onAppear {
            if leaderName.isEmpty { leaderName = viewModel.userSession.effectiveName() }
        }
        .sheet(isPresented: $showSignaturePad) {
            SignaturePadView(title: "Chữ ký người lập biên bản") { path in
                signaturePath = path
            }
        }
        .toolbar {
            ToolbarItem(placement: .cancellationAction) { Button("Hủy") { dismiss() } }
            ToolbarItem(placement: .confirmationAction) {
                Button("Lưu") {
                    let loc = tracking.currentLocation ?? GpsPoint(latitude: 11.9404, longitude: 108.4378)
                    let vn = CoordinateSystemConverter.wgs84ToVn2000(lat: loc.latitude, lon: loc.longitude, cm: viewModel.vn2000CentralMeridian, zd: viewModel.vn2000ZoneDegrees)
                    let entity = PatrolLogEntity(
                        id: nil,
                        incidentType: incidentType,
                        latitude: loc.latitude,
                        longitude: loc.longitude,
                        altitude: loc.altitude,
                        vn2000X: vn.x,
                        vn2000Y: vn.y,
                        accuracy: loc.accuracy,
                        satellitesCount: loc.satellitesCount,
                        leaderName: leaderName,
                        violatorName: violatorName,
                        violatorIdCard: violatorIdCard,
                        confiscatedTools: confiscatedTools,
                        onSiteAction: onSiteAction,
                        onSiteRecordings: onSiteRecordings,
                        notes: notes,
                        violationField: violationField,
                        userEmail: viewModel.userSession.email,
                        province: province,
                        district: district,
                        commune: commune,
                        compartment: compartment,
                        subCompartment: subCompartment,
                        plot: plot,
                        confiscatedVolume: confiscatedVolume,
                        signatureCreatorPath: signaturePath
                    )
                    viewModel.savePatrolLog(entity)
                    dismiss()
                }
            }
        }
    }
}
