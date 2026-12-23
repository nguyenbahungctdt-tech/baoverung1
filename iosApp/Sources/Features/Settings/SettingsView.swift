import SwiftUI

/// Dựng lại 1:1 theo ảnh chụp thực tế từ Samsung SM_S711B (w02b_map_settings_scroll.png)
struct SettingsView: View {
    @EnvironmentObject private var viewModel: MainViewModel
    @Environment(\.dismiss) private var dismiss

    @State private var showCoordSelector = false
    @State private var watermarkSettings = WatermarkSettings()
    @State private var distanceUnit = "Auto"
    @State private var areaUnit = "Auto"
    @State private var gpsFilterDist: Float = 0
    @State private var trackingInterval: Int = 5
    @State private var antennaHeight: Double = 0.0
    @State private var showViewCone = true
    @State private var showLookRay = false
    @State private var showMoveRay = false
    @State private var showMoveRadar = true
    @State private var showCompassArrow = true
    @State private var showSatInfo = true
    @State private var showZoomBtns = true
    @State private var showRotateBtn = true
    @State private var showZoomLevel = true
    @State private var showCenterCross = true
    @State private var useAGps = false
    @State private var shakeToCenter = false

    var body: some View {
        ScrollView {
            VStack(spacing: 14) {
                // Card 1: HỆ CHIẾU HIỂN THỊ CHÍNH
                sectionCard(icon: "globe", title: "HỆ CHIẾU HIỂN THỊ CHÍNH", subtitle: "Áp dụng cho thanh tọa độ, thông tin đối tượng & đo đạc") {
                    Button { showCoordSelector = true } label: {
                        HStack {
                            Image(systemName: "map.fill").foregroundColor(AppColors.forestGreenMain)
                            Text(viewModel.activeCoordinateSystem.name)
                                .font(.system(size: 14, weight: .bold))
                                .foregroundColor(AppColors.forestGreenDark)
                                .lineLimit(1)
                            Spacer()
                            Image(systemName: "chevron.down").foregroundColor(AppColors.forestGreenMain)
                        }
                        .padding(12)
                        .overlay(RoundedRectangle(cornerRadius: 12).stroke(AppColors.forestGreenMain.opacity(0.6), lineWidth: 1))
                    }
                }

                // Card 2: GIAO DIỆN & LA BÀN BẢN ĐỒ (2-column compact toggle grid matching w02b_map_settings_scroll.png)
                sectionCard(icon: "safari.fill", title: "GIAO DIỆN & LA BÀN BẢN ĐỒ", subtitle: "Tùy chỉnh các công cụ điều hướng hiển thị trên màn hình bản đồ") {
                    LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())], spacing: 8) {
                        compactToggle("Quạt góc nhìn", isOn: $showViewCone)
                        compactToggle("Tia hướng nhìn", isOn: $showLookRay)
                        compactToggle("Tia hướng di chuyển", isOn: $showMoveRay)
                        compactToggle("Radar di chuyển", isOn: $showMoveRadar)
                        compactToggle("La bàn chỉ hướng", isOn: $showCompassArrow)
                        compactToggle("Thông số vệ tinh", isOn: $showSatInfo)
                        compactToggle("Nút thu phóng (+/-)", isOn: $showZoomBtns)
                        compactToggle("Nút xoay bản đồ", isOn: $showRotateBtn)
                        compactToggle("Chỉ số mức Zoom", isOn: $showZoomLevel)
                        compactToggle("Tâm bản đồ (+)", isOn: $showCenterCross)
                    }
                }

                // Card 3: THÔNG SỐ ĐO ĐẠC & CẢM BIẾN GPS
                sectionCard(icon: "scope", title: "THÔNG SỐ ĐO ĐẠC & CẢM BIẾN GPS", subtitle: "Đơn vị tính toán và bộ lọc thu nhận tín hiệu vệ tinh") {
                    HStack {
                        Text("Đơn vị đo chiều dài").font(.system(size: 13.5, weight: .semibold))
                        Spacer()
                        Picker("", selection: $distanceUnit) {
                            ForEach(["Auto", "m", "km"], id: \.self) { Text($0).tag($0) }
                        }
                        .tint(AppColors.forestGreenMain)
                    }
                    HStack {
                        Text("Đơn vị đo diện tích").font(.system(size: 13.5, weight: .semibold))
                        Spacer()
                        Picker("", selection: $areaUnit) {
                            ForEach(["Auto", "m²", "ha", "km²"], id: \.self) { Text($0).tag($0) }
                        }
                        .tint(AppColors.forestGreenMain)
                    }
                    HStack(spacing: 8) {
                        metricTile(title: "Lọc GPS (m)", value: "\(Int(gpsFilterDist))m")
                        metricTile(title: "Chu kỳ ghi (s)", value: "\(trackingInterval)s")
                        metricTile(title: "Cao ăng-ten", value: String(format: "%.1fm", antennaHeight))
                    }
                    LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())], spacing: 8) {
                        compactToggle("Hỗ trợ A-GPS", isOn: $useAGps)
                        compactToggle("Lắc máy tìm vị trí", isOn: $shakeToCenter)
                    }
                    compactToggle("Giữ sáng màn hình tuần tra", isOn: $viewModel.keepScreenOn)
                        .onChange(of: viewModel.keepScreenOn) { _ in viewModel.applyKeepScreenOn() }
                }

                // Card 4: LỚP HIỂN THỊ DỮ LIỆU
                sectionCard(icon: "square.3.layers.3d", title: "LỚP HIỂN THỊ DỮ LIỆU", subtitle: "Bật/tắt đối tượng & nhãn hiển thị trên bản đồ") {
                    LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())], spacing: 8) {
                        compactToggle("Nhãn dữ liệu", isOn: $viewModel.showDataLabelsGlobal)
                        compactToggle("Nhãn lớp GIS", isOn: $viewModel.showGisLabelsGlobal)
                        compactToggle("Điểm mốc", isOn: $viewModel.showPointsGlobal)
                        compactToggle("Tracklog", isOn: $viewModel.showTracklogsGlobal)
                        compactToggle("Vùng / Polygon", isOn: $viewModel.showPolygonsGlobal)
                        compactToggle("Biên bản sự vụ", isOn: $viewModel.showIncidentsGlobal)
                        compactToggle("Điều tra ĐTV", isOn: $viewModel.showFloraFaunaGlobal)
                        compactToggle("Tác động TN", isOn: $viewModel.showNaturalImpactGlobal)
                    }
                }

                // Card 5: ĐÓNG DẤU ẢNH & SAO LƯU
                sectionCard(icon: "camera.badge.ellipsis", title: "ĐÓNG DẤU ẢNH & SAO LƯU", subtitle: "Tùy chỉnh watermark ảnh thực địa & sao lưu SQLite") {
                    LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())], spacing: 8) {
                        compactToggle("Hiện Watermark", isOn: $watermarkSettings.showInfo)
                        compactToggle("Tên cán bộ", isOn: $watermarkSettings.showOfficer)
                        compactToggle("WGS-84", isOn: $watermarkSettings.showWgs84)
                        compactToggle("VN-2000", isOn: $watermarkSettings.showVn2000)
                    }
                    Button {
                        AppDatabase.shared.backupToDocuments()
                        viewModel.statusBanner = "Đã sao lưu SQLite vào BaoVeRung/.backup/"
                    } label: {
                        Label("SAO LƯU DỮ LIỆU VÀO TỆP (FILES)", systemImage: "externaldrive.badge.checkmark")
                            .font(.system(size: 12.5, weight: .bold))
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 11)
                            .background(AppColors.forestGreenMain)
                            .foregroundColor(.white)
                            .cornerRadius(10)
                    }
                }
            }
            .padding(14)
        }
        .background(AppColors.surfaceLight)
        .navigationTitle("Cài đặt bản đồ & hệ thống")
        .navigationBarTitleDisplayMode(.inline)
        .onAppear {
            let p = viewModel.repository.prefs
            watermarkSettings = p.loadWatermarkSettings()
            distanceUnit = p.distanceUnit
            areaUnit = p.areaUnit
            gpsFilterDist = p.gpsFilterDistance
            trackingInterval = p.trackingIntervalSeconds
            antennaHeight = p.antennaHeight
        }
        .onDisappear {
            let p = viewModel.repository.prefs
            p.saveWatermarkSettings(watermarkSettings)
            p.distanceUnit = distanceUnit
            p.areaUnit = areaUnit
            p.gpsFilterDistance = gpsFilterDist
            p.trackingIntervalSeconds = trackingInterval
            p.antennaHeight = antennaHeight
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

    private func sectionCard<Content: View>(icon: String, title: String, subtitle: String, @ViewBuilder content: () -> Content) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: 10) {
                ZStack {
                    RoundedRectangle(cornerRadius: 10).fill(Color(hex: "#E8F5E9")).frame(width: 34, height: 34)
                    Image(systemName: icon).foregroundColor(AppColors.forestGreenMain).font(.system(size: 16))
                }
                VStack(alignment: .leading, spacing: 1) {
                    Text(title).font(.system(size: 13.5, weight: .heavy)).foregroundColor(AppColors.forestGreenDark)
                    Text(subtitle).font(.system(size: 10.5)).foregroundColor(.secondary)
                }
            }
            content()
        }
        .padding(14)
        .background(Color.white)
        .overlay(RoundedRectangle(cornerRadius: 16).stroke(Color.gray.opacity(0.18), lineWidth: 0.8))
        .cornerRadius(16)
        .shadow(color: .black.opacity(0.05), radius: 5, y: 2)
    }

    private func compactToggle(_ title: String, isOn: Binding<Bool>) -> some View {
        Toggle(isOn: isOn) {
            Text(title).font(.system(size: 11, weight: .semibold)).lineLimit(1)
        }
        .tint(AppColors.forestGreenMain)
        .padding(.horizontal, 10)
        .padding(.vertical, 6)
        .background(isOn.wrappedValue ? Color(hex: "#F1F8F2") : Color(hex: "#F3F4F6"))
        .overlay(RoundedRectangle(cornerRadius: 10).stroke(isOn.wrappedValue ? AppColors.forestGreenMain.opacity(0.4) : Color.gray.opacity(0.25), lineWidth: 1))
        .cornerRadius(10)
    }

    private func metricTile(title: String, value: String) -> some View {
        VStack(spacing: 3) {
            Text(title).font(.system(size: 10)).foregroundColor(.secondary)
            Text(value).font(.system(size: 14, weight: .heavy)).foregroundColor(AppColors.forestGreenMain)
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 10)
        .background(Color(hex: "#FCFDF6"))
        .overlay(RoundedRectangle(cornerRadius: 10).stroke(Color.gray.opacity(0.25), lineWidth: 1))
        .cornerRadius(10)
    }
}
