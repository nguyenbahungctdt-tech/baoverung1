import SwiftUI

struct MapExtractSheet: View {
    @EnvironmentObject private var viewModel: MainViewModel
    @Environment(\.dismiss) private var dismiss

    @State private var title = "Sơ đồ trích lục hiện trường"
    @State private var province = ""
    @State private var district = ""
    @State private var commune = ""
    @State private var compartment = ""
    @State private var subCompartment = ""
    @State private var plot = ""
    @State private var generatedURL: URL?
    @State private var errorMsg: String?

    var body: some View {
        Form {
            Section("Thông tin hành chính") {
                TextField("Tiêu đề sơ đồ", text: $title)
                TextField("Tỉnh/TP", text: $province)
                TextField("Quận/Huyện", text: $district)
                TextField("Xã/Phường", text: $commune)
                TextField("Tiểu khu", text: $compartment)
                TextField("Khoảnh", text: $subCompartment)
                TextField("Lô", text: $plot)
            }
            Section("Xuất PDF") {
                Button("Tạo Sơ đồ trích lục PDF") {
                    let pts = viewModel.trackingService.trackedPoints.isEmpty
                        ? (viewModel.trackingService.currentLocation.map { [$0] } ?? [])
                        : viewModel.trackingService.trackedPoints
                    let areaHa = GisAreaCalculator.calculatePolygonArea(pts) / 10000.0
                    let data = MapExtractData(
                        title: title,
                        officerName: viewModel.userSession.effectiveName(),
                        unit: viewModel.userSession.effectiveUnit(),
                        department: viewModel.userSession.effectiveDepartment(),
                        province: province,
                        district: district,
                        commune: commune,
                        compartment: compartment,
                        subCompartment: subCompartment,
                        plot: plot,
                        areaHa: areaHa,
                        centralMeridian: viewModel.vn2000CentralMeridian,
                        zoneDegrees: viewModel.vn2000ZoneDegrees,
                        points: pts
                    )
                    do {
                        generatedURL = try MapExtractPdfGenerator.generatePdf(data: data)
                        errorMsg = nil
                    } catch {
                        errorMsg = error.localizedDescription
                    }
                }
                if let generatedURL {
                    ShareLink(item: generatedURL) {
                        Label("Chia sẻ \(generatedURL.lastPathComponent)", systemImage: "square.and.arrow.up")
                    }
                }
                if let errorMsg {
                    Text(errorMsg).foregroundColor(.red).font(.caption)
                }
            }
        }
        .navigationTitle("Sơ đồ trích lục")
        .toolbar {
            ToolbarItem(placement: .cancellationAction) {
                Button("Đóng") { dismiss() }
            }
        }
    }
}
