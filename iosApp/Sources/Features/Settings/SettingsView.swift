import SwiftUI

struct SettingsView: View {
    @EnvironmentObject private var viewModel: MainViewModel
    @Environment(\.dismiss) private var dismiss
    @State private var showCoordSelector = false
    @State private var watermarkSettings: WatermarkSettings = WatermarkSettings()

    var body: some View {
        Form {
            Section("Hệ tọa độ mặc định") {
                Button {
                    showCoordSelector = true
                } label: {
                    HStack {
                        VStack(alignment: .leading) {
                            Text(viewModel.activeCoordinateSystem.name).foregroundColor(.primary)
                            Text(String(format: "KTT: %.2f° • Múi: %d°", viewModel.vn2000CentralMeridian, viewModel.vn2000ZoneDegrees))
                                .font(.caption).foregroundColor(.secondary)
                        }
                        Spacer()
                        Image(systemName: "chevron.right").foregroundColor(.secondary)
                    }
                }
            }

            Section("Hiển thị lớp bản đồ") {
                Toggle("Hiện nhãn dữ liệu", isOn: $viewModel.showDataLabelsGlobal)
                Toggle("Hiện nhãn lớp GIS", isOn: $viewModel.showGisLabelsGlobal)
                Toggle("Hiện Điểm mốc", isOn: $viewModel.showPointsGlobal)
                Toggle("Hiện Tracklog", isOn: $viewModel.showTracklogsGlobal)
                Toggle("Hiện Vùng / Polygon", isOn: $viewModel.showPolygonsGlobal)
                Toggle("Hiện Biên bản sự vụ", isOn: $viewModel.showIncidentsGlobal)
                Toggle("Hiện Điều tra ĐTV", isOn: $viewModel.showFloraFaunaGlobal)
                Toggle("Hiện Tác động thiên nhiên", isOn: $viewModel.showNaturalImpactGlobal)
            }

            Section("Màn hình & GPS") {
                Toggle("Giữ sáng màn hình khi tuần tra", isOn: $viewModel.keepScreenOn)
                    .onChange(of: viewModel.keepScreenOn) { _ in viewModel.applyKeepScreenOn() }
            }

            Section("Đóng dấu ảnh (Watermark)") {
                Toggle("Hiện thông tin trên ảnh", isOn: $watermarkSettings.showInfo)
                Toggle("Hiện tên cán bộ", isOn: $watermarkSettings.showOfficer)
                Toggle("Hiện tọa độ WGS-84", isOn: $watermarkSettings.showWgs84)
                Toggle("Hiện tọa độ VN-2000", isOn: $watermarkSettings.showVn2000)
                Toggle("Hiện cao độ", isOn: $watermarkSettings.showAltitude)
                Toggle("Hiện hướng la bàn", isOn: $watermarkSettings.showDirection)
                Toggle("Hiện logo", isOn: $watermarkSettings.showLogo)
                Picker("Tỷ lệ khung ảnh", selection: $watermarkSettings.aspectRatio) {
                    ForEach(["9:16", "3:4", "1:1", "FULL"], id: \.self) { Text($0).tag($0) }
                }
            }

            Section("Sao lưu") {
                Button("Sao lưu cơ sở dữ liệu vào Tệp (Files)") {
                    AppDatabase.shared.backupToDocuments()
                    viewModel.statusBanner = "Đã sao lưu SQLite vào BaoVeRung/.backup/"
                }
            }
        }
        .navigationTitle("Cài đặt")
        .onAppear {
            watermarkSettings = viewModel.repository.prefs.loadWatermarkSettings()
        }
        .onDisappear {
            viewModel.repository.prefs.saveWatermarkSettings(watermarkSettings)
            let p = viewModel.repository.prefs
            p.showDataLabelsGlobal = viewModel.showDataLabelsGlobal
            p.showGisLabelsGlobal = viewModel.showGisLabelsGlobal
            p.showPointsGlobal = viewModel.showPointsGlobal
            p.showTracklogsGlobal = viewModel.showTracklogsGlobal
            p.showPolygonsGlobal = viewModel.showPolygonsGlobal
            p.showIncidentsGlobal = viewModel.showIncidentsGlobal
            p.showFloraFaunaGlobal = viewModel.showFloraFaunaGlobal
            p.showNaturalImpactGlobal = viewModel.showNaturalImpactGlobal
        }
        .toolbar {
            ToolbarItem(placement: .cancellationAction) { Button("Đóng") { dismiss() } }
        }
        .sheet(isPresented: $showCoordSelector) {
            CoordinateSystemSelectorView(selected: Binding(
                get: { viewModel.activeCoordinateSystem },
                set: { viewModel.updateCoordinateSystem($0) }
            ))
        }
    }
}
