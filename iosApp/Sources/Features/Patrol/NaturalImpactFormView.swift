import SwiftUI

struct NaturalImpactFormView: View {
    @EnvironmentObject private var viewModel: MainViewModel
    @ObservedObject private var tracking = LocationTrackingService.shared
    @Environment(\.dismiss) private var dismiss

    @State private var impactType = "Cháy rừng"
    @State private var cause = "Thời tiết hanh khô"
    @State private var affectedAreaHaStr = ""
    @State private var resourceDamage = ""
    @State private var remediationProposal = ""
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
            Section("Thông tin tác động") {
                Picker("Loại tác động", selection: $impactType) {
                    ForEach(["Cháy rừng", "Sạt lở đất", "Sâu bệnh hại", "Bão lũ", "Khác"], id: \.self) { Text($0).tag($0) }
                }
                TextField("Nguyên nhân", text: $cause)
                TextField("Diện tích thiệt hại (ha)", text: $affectedAreaHaStr)
                    .keyboardType(.decimalPad)
                TextField("Thiệt hại tài nguyên", text: $resourceDamage, axis: .vertical)
                TextField("Đề xuất khắc phục", text: $remediationProposal, axis: .vertical)
            }
            Section("Vị trí") {
                TextField("Tiểu khu", text: $compartment)
                TextField("Khoảnh", text: $subCompartment)
                TextField("Lô", text: $plot)
            }
        }
        .navigationTitle("Tác động thiên nhiên")
        .toolbar {
            ToolbarItem(placement: .cancellationAction) { Button("Hủy") { dismiss() } }
            ToolbarItem(placement: .confirmationAction) {
                Button("Lưu") {
                    let loc = tracking.currentLocation ?? GpsPoint(latitude: 11.9404, longitude: 108.4378)
                    let vn = CoordinateSystemConverter.wgs84ToVn2000(lat: loc.latitude, lon: loc.longitude, cm: viewModel.vn2000CentralMeridian, zd: viewModel.vn2000ZoneDegrees)
                    let ha = Double(affectedAreaHaStr.replacingOccurrences(of: ",", with: ".")) ?? 0.0
                    let entity = NaturalImpactLogEntity(
                        id: nil,
                        officerName: viewModel.userSession.effectiveName(),
                        latitude: loc.latitude,
                        longitude: loc.longitude,
                        altitude: loc.altitude,
                        vn2000X: vn.x,
                        vn2000Y: vn.y,
                        accuracy: loc.accuracy,
                        satellitesCount: loc.satellitesCount,
                        cause: cause,
                        affectedArea: affectedAreaHaStr,
                        affectedAreaHa: ha,
                        resourceDamage: resourceDamage,
                        userEmail: viewModel.userSession.email,
                        impactType: impactType,
                        compartment: compartment,
                        subCompartment: subCompartment,
                        plot: plot,
                        remediationProposal: remediationProposal
                    )
                    viewModel.saveNaturalImpact(entity)
                    dismiss()
                }
            }
        }
    }
}
