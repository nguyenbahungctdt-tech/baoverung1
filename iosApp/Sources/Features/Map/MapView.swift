import SwiftUI
import MapLibre
import CoreLocation

/// Dựng lại 1:1 theo ảnh chụp thực tế từ Samsung SM_S711B (01_initial.png, 13_camera_live.png, 17_plus.png)
struct MapView: View {
    @EnvironmentObject private var viewModel: MainViewModel
    @ObservedObject private var tracking = LocationTrackingService.shared

    let onOpenCamera: () -> Void
    let onOpenPatrolForm: () -> Void
    let onOpenDailyJournal: () -> Void
    let onOpenFloraFauna: () -> Void
    let onOpenNaturalImpact: () -> Void
    let onOpenConverter: () -> Void
    let onOpenCompass: () -> Void
    let onOpenMapExtract: () -> Void
    let onOpenGisTab: () -> Void
    let onOpenSettings: () -> Void

    @State private var centerTarget = CLLocationCoordinate2D(latitude: 12.454054, longitude: 107.618048)
    @State private var mapCenter = CLLocationCoordinate2D(latitude: 12.454054, longitude: 107.618048)
    @State private var currentZoom: Double = 18.0
    @State private var zoomDeltaToken: (delta: Double, seq: Int) = (0, 0)
    @State private var resetNorthToken: Int = 0
    @State private var recenterToken: Int = 0
    @State private var trackTitleInput: String = "Tracklog tuần tra"
    @State private var showBaseMapModal = false
    @State private var showPlusMenu = false
    @State private var showNkMenu = false
    @State private var showCoordSelector = false
    @State private var isHudExpanded = true
    @State private var showMeasureBar = false
    @State private var measureAreaMode = false
    @State private var measurePoints: [GpsPoint] = []

    // 5 exact basemaps matching live Android video (f_006)
    private let baseMapOptions: [(key: String, title: String, desc: String, icon: String)] = [
        ("GOOGLE_SAT", "Ảnh vệ tinh Google", "Ảnh chụp vệ tinh độ phân giải cao", "globe.asia.australia.fill"),
        ("HYBRID", "Vệ tinh + Địa danh", "Ảnh vệ tinh kèm tên đường, địa giới", "square.3.layers.3d"),
        ("GOOGLE_ROAD", "Bản đồ đường bộ", "Bản đồ giao thông, sông suối rõ nét", "map.fill"),
        ("SATELLITE", "Ảnh vệ tinh Esri", "Nguồn ảnh vệ tinh ArcGIS toàn cầu", "globe"),
        ("OSM", "Bản đồ OSM", "Bản đồ địa hình & đường mòn cộng đồng", "point.topleft.down.curvedto.point.bottomright.up")
    ]

    var body: some View {
        ZStack {
            if viewModel.is3DMode {
                Terrain3DWebView(
                    centerLat: mapCenter.latitude,
                    centerLon: mapCenter.longitude
                )
                .ignoresSafeArea(edges: .top)
            } else {
                MapLibreContainerView(
                    baseStyle: viewModel.mapBaseStyle,
                    waypoints: viewModel.showPointsGlobal ? viewModel.waypoints : [],
                    activeTrackPoints: tracking.trackedPoints,
                    savedTracks: viewModel.showTracklogsGlobal ? viewModel.trackLogs : [],
                    recenterCoordinate: centerTarget,
                    recenterToken: recenterToken,
                    zoomDeltaToken: zoomDeltaToken,
                    resetNorthToken: resetNorthToken,
                    onCameraChanged: { center, zoom in
                        mapCenter = center
                        currentZoom = zoom
                    }
                )
                .ignoresSafeArea(edges: .top)
            }

            // Center white crosshair with red target dot (01_initial.png)
            ZStack {
                Rectangle().fill(Color.white).frame(width: 26, height: 2)
                Rectangle().fill(Color.white).frame(width: 2, height: 26)
                Circle().fill(Color.white).frame(width: 14, height: 14)
                Circle().fill(Color(hex: "#DC2626")).frame(width: 9, height: 9)
                Circle().fill(Color.white).frame(width: 3, height: 3)
            }
            .shadow(color: .black.opacity(0.6), radius: 2)
            .allowsHitTesting(false)

            // Main HUD Overlay matching Samsung screenshot 1:1
            VStack(spacing: 0) {
                // Top Row: SatelliteStatusBar (transparent) | 4 neon-bordered circular buttons
                HStack(alignment: .top) {
                    VStack(alignment: .leading, spacing: 6) {
                        SatelliteStatusBarView(
                            location: tracking.currentLocation,
                            isSynced: viewModel.waypoints.allSatisfy(\.isSynced)
                        )
                        if showMeasureBar {
                            compactMeasureBar
                                .padding(.top, 4)
                        }
                        if tracking.isTracking {
                            Button { viewModel.showTracklogDialog = true } label: {
                                HStack(spacing: 6) {
                                    if tracking.isPaused {
                                        Image(systemName: "pause.fill").font(.system(size: 11)).foregroundColor(.white)
                                    } else {
                                        Circle().fill(Color(hex: "#FCA5A5")).frame(width: 8, height: 8)
                                    }
                                    Text(tracking.isPaused
                                         ? "Tracklog tạm dừng (\(tracking.trackedPoints.count) điểm) • Chạm điều khiển"
                                         : "Đang ghi Tracklog (\(tracking.trackedPoints.count) điểm) • Chạm điều khiển")
                                        .font(.system(size: 11, weight: .semibold))
                                        .foregroundColor(.white)
                                }
                                .padding(.horizontal, 10)
                                .padding(.vertical, 5)
                                .background(tracking.isPaused ? Color(hex: "#E6B45309") : Color(hex: "#E6B91C1C"))
                                .overlay(RoundedRectangle(cornerRadius: 20).stroke(Color.white.opacity(0.35), lineWidth: 1))
                                .cornerRadius(20)
                            }
                        }
                    }

                    Spacer()

                    HStack(spacing: 8) {
                        neonCircleView(border: Color(hex: "#F59E0B")) {
                            showBaseMapModal = true
                        } content: {
                            MapPinBadgeIcon(color: Color(hex: "#FACC15"), size: 19)
                        }
                        neonCircleView(border: Color(hex: "#4ADE80"), action: onOpenGisTab) {
                            LayersDiamondIcon(color: Color(hex: "#4ADE80"), size: 19)
                        }
                        neonCircleView(border: Color(hex: "#38BDF8")) {
                            viewModel.syncAllPending()
                        } content: {
                            SyncCircleIcon(color: Color(hex: "#38BDF8"), size: 19)
                        }
                        neonCircleBtn(icon: "gearshape.fill", iconColor: Color(hex: "#38BDF8"), border: Color(hex: "#38BDF8"), action: onOpenSettings)
                    }
                }
                .padding(.horizontal, 10)
                .padding(.top, 8)

                // Right vertical zoom & tools strip (exact order from 01_initial.png)
                HStack {
                    Spacer()
                    VStack(spacing: 8) {
                        Button {
                            zoomDeltaToken = (1.0, zoomDeltaToken.seq + 1)
                        } label: {
                            Image(systemName: "plus")
                                .font(.system(size: 20, weight: .bold))
                                .foregroundColor(.white)
                                .frame(width: 34, height: 32)
                                .shadow(color: .black.opacity(0.8), radius: 2)
                        }
                        Button {
                            zoomDeltaToken = (-1.0, zoomDeltaToken.seq + 1)
                        } label: {
                            Image(systemName: "minus")
                                .font(.system(size: 20, weight: .bold))
                                .foregroundColor(.white)
                                .frame(width: 34, height: 28)
                                .shadow(color: .black.opacity(0.8), radius: 2)
                        }
                        neonCircleView(size: 36, border: Color(hex: "#4ADE80")) {
                            viewModel.is3DMode.toggle()
                        } content: {
                            Cube3DIcon(color: Color(hex: "#4ADE80"), size: 24)
                        }
                        neonCircleView(size: 36, border: Color(hex: "#38BDF8")) {
                            if tracking.isTracking {
                                viewModel.showTracklogDialog = true
                            } else {
                                tracking.startTracking()
                            }
                        } content: {
                            RadarRingsIcon(color: Color(hex: "#38BDF8"), size: 20)
                        }
                        neonCircleView(size: 36, border: Color(hex: "#38BDF8"), action: onOpenCompass) {
                            DualNeedleCompassIcon(size: 20)
                        }
                        neonCircleView(size: 36, border: Color(hex: "#EF4444")) {
                            resetNorthToken += 1
                        } content: {
                            NorthArrowBIcon(color: Color(hex: "#F87171"), size: 22)
                        }
                        neonCircleView(size: 36, border: Color(hex: "#38BDF8")) {
                            if let cur = tracking.currentLocation {
                                centerTarget = cur.coordinate
                                recenterToken += 1
                            } else {
                                tracking.requestWhenInUseAuthorization()
                            }
                        } content: {
                            GpsCrosshairIcon(color: Color(hex: "#38BDF8"), size: 20)
                        }
                    }
                    .padding(.trailing, 10)
                    .padding(.top, 10)
                }

                Spacer()

                // Bottom Row: Coordinate HUD Card (left) + Camera / NK / + FABs (right)
                HStack(alignment: .bottom) {
                    coordinateHudCard
                        .padding(.leading, 10)
                        .padding(.bottom, 10)

                    Spacer()

                    VStack(spacing: 12) {
                        // Gold Camera FAB
                        neonCircleBtn(
                            icon: "camera.fill",
                            size: 54,
                            iconSize: 22,
                            fill: Color(hex: "#CC0F172A"),
                            iconColor: Color(hex: "#FACC15"),
                            border: Color(hex: "#FACC15"),
                            borderWidth: 2,
                            action: onOpenCamera
                        )

                        // Cyan NK (Nhật ký) Popup Card matching live Samsung a01_data_expanded.png!
                        Button {
                            withAnimation(.spring(response: 0.25, dampingFraction: 0.8)) {
                                showNkMenu.toggle()
                                if showNkMenu { showPlusMenu = false }
                            }
                        } label: {
                            ClipboardNKIcon(color: Color(hex: "#38BDF8"), size: 30)
                                .frame(width: 54, height: 54)
                                .background(Circle().fill(Color(hex: "#CC0F172A")))
                                .overlay(Circle().stroke(Color(hex: "#38BDF8"), lineWidth: 2))
                                .shadow(radius: 5)
                        }

                        // Expandable '+' vertical pill (exact match to 17_plus.png!)
                        if showPlusMenu {
                            VStack(spacing: 12) {
                                neonCircleView(size: 42, border: Color(hex: "#4ADE80")) {
                                    showPlusMenu = false
                                    withAnimation { showMeasureBar = true }
                                } content: {
                                    PolygonNodeIcon(color: Color(hex: "#4ADE80"), size: 20)
                                }
                                neonCircleBtn(icon: "figure.hiking", size: 42, iconColor: Color(hex: "#FB923C"), border: Color(hex: "#38BDF8")) {
                                    showPlusMenu = false
                                    if tracking.isTracking {
                                        viewModel.showTracklogDialog = true
                                    } else {
                                        tracking.startTracking()
                                    }
                                }
                                neonCircleBtn(icon: "mappin.and.ellipse", size: 42, iconColor: Color(hex: "#C084FC"), border: Color(hex: "#C084FC")) {
                                    showPlusMenu = false
                                    viewModel.showAddWaypointSheet = true
                                }
                            }
                            .padding(.vertical, 8)
                            .padding(.horizontal, 6)
                            .background(Color(hex: "#CC0F172A"))
                            .cornerRadius(28)
                            .transition(.scale.combined(with: .opacity))
                        }

                        // Bottom-right '+' / Red 'X' toggle FAB
                        neonCircleBtn(
                            icon: showPlusMenu ? "xmark" : "plus",
                            size: 54,
                            iconSize: 24,
                            fill: Color(hex: "#CC0F172A"),
                            iconColor: showPlusMenu ? .white : Color(hex: "#4ADE80"),
                            border: showPlusMenu ? Color(hex: "#FCA5A5") : Color(hex: "#4ADE80"),
                            borderWidth: 2
                        ) {
                            withAnimation(.spring(response: 0.25, dampingFraction: 0.8)) {
                                showPlusMenu.toggle()
                                if showPlusMenu { showNkMenu = false }
                            }
                        }
                    }
                    .padding(.trailing, 10)
                    .padding(.bottom, 10)
                }
            }

            // Floating Dark NK Menu Card matching live Samsung a01_data_expanded.png
            if showNkMenu {
                Color.black.opacity(0.2).ignoresSafeArea().onTapGesture {
                    withAnimation { showNkMenu = false }
                }
                VStack {
                    Spacer()
                    HStack {
                        Spacer()
                        VStack(alignment: .leading, spacing: 12) {
                            nkMenuRow(icon: "calendar", ring: Color(hex: "#38BDF8"), title: "Nhật ký ngày") {
                                showNkMenu = false; onOpenDailyJournal()
                            }
                            nkMenuRow(icon: "exclamationmark.triangle.fill", ring: Color(hex: "#EF4444"), title: "Nhật ký sự vụ") {
                                showNkMenu = false; onOpenPatrolForm()
                            }
                            nkMenuRow(icon: "pawprint.fill", ring: Color(hex: "#4ADE80"), title: "Nhật ký động thực vật") {
                                showNkMenu = false; onOpenFloraFauna()
                            }
                            nkMenuRow(icon: "flame.fill", ring: Color(hex: "#FB923C"), title: "Tác động tự nhiên") {
                                showNkMenu = false; onOpenNaturalImpact()
                            }
                            Divider().background(Color.white.opacity(0.15))
                            nkMenuRow(icon: "doc.richtext.fill", ring: Color(hex: "#A78BFA"), title: "Sơ đồ trích lục PDF") {
                                showNkMenu = false; onOpenMapExtract()
                            }
                            nkMenuRow(icon: "arrow.left.arrow.right", ring: Color(hex: "#FACC15"), title: "Chuyển đổi tọa độ") {
                                showNkMenu = false; onOpenConverter()
                            }
                        }
                        .padding(14)
                        .background(Color(hex: "#D90F172A"))
                        .overlay(RoundedRectangle(cornerRadius: 18).stroke(Color.white.opacity(0.15), lineWidth: 1))
                        .cornerRadius(18)
                        .shadow(color: .black.opacity(0.5), radius: 10)
                        .padding(.trailing, 72)
                        .padding(.bottom, 76)
                    }
                }
                .transition(.scale.combined(with: .opacity))
            }

            // Basemap selector modal
            if showBaseMapModal {
                Color.black.opacity(0.45).ignoresSafeArea().onTapGesture { showBaseMapModal = false }
                VStack(spacing: 10) {
                    HStack {
                        Image(systemName: "globe").foregroundColor(Color(hex: "#34D399"))
                        Text("CHỌN BẢN ĐỒ NỀN").font(.system(size: 13, weight: .bold)).foregroundColor(.white)
                        Spacer()
                        Button { showBaseMapModal = false } label: {
                            Image(systemName: "xmark").foregroundColor(Color(hex: "#94A3B8"))
                        }
                    }
                    .padding(.bottom, 4)

                    ForEach(baseMapOptions, id: \.key) { item in
                        let isSelected = viewModel.mapBaseStyle == item.key
                        Button {
                            viewModel.mapBaseStyle = item.key
                            viewModel.repository.prefs.mapBaseStyle = item.key
                            showBaseMapModal = false
                        } label: {
                            HStack(spacing: 12) {
                                ZStack {
                                    Circle().fill(isSelected ? Color(hex: "#10B981") : Color(hex: "#334155")).frame(width: 36, height: 36)
                                    Image(systemName: item.icon).font(.system(size: 15)).foregroundColor(.white)
                                }
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(item.title).font(.system(size: 13, weight: .bold)).foregroundColor(.white)
                                    Text(item.desc).font(.system(size: 10.5)).foregroundColor(Color(hex: "#94A3B8")).lineLimit(1)
                                }
                                Spacer()
                                if isSelected {
                                    Image(systemName: "checkmark.circle.fill").foregroundColor(Color(hex: "#34D399"))
                                }
                            }
                            .padding(10)
                            .background(isSelected ? Color(hex: "#2910B981") : Color(hex: "#1E293B"))
                            .overlay(RoundedRectangle(cornerRadius: 12).stroke(isSelected ? Color(hex: "#10B981") : Color(hex: "#334155"), lineWidth: 1))
                            .cornerRadius(12)
                        }
                    }
                }
                .padding(16)
                .background(Color(hex: "#0F172A"))
                .overlay(RoundedRectangle(cornerRadius: 18).stroke(Color(hex: "#10B981"), lineWidth: 1.2))
                .cornerRadius(18)
                .padding(.horizontal, 24)
            }
        }
        .sheet(isPresented: $showCoordSelector) {
            CoordinateSystemSelectorView(selected: Binding(
                get: { viewModel.activeCoordinateSystem },
                set: { viewModel.updateCoordinateSystem($0) }
            ))
        }
        .alert("Điều khiển Tracklog", isPresented: $viewModel.showTracklogDialog) {
            TextField("Tên tuyến tuần tra", text: $trackTitleInput)
            Button(tracking.isPaused ? "Tiếp tục ghi" : "Tạm dừng") { tracking.togglePause() }
            Button("Lưu & Kết thúc") { viewModel.stopAndSaveGpxTracking(title: trackTitleInput) }
            Button("Hủy", role: .cancel) {}
        }
    }

    /// Coordinate HUD Card khớp 1:1 từ 01_initial.png & 13_camera_live.png
    private var coordinateHudCard: some View {
        let loc = tracking.currentLocation
        let sys = viewModel.activeCoordinateSystem
        let userCoord = loc.map { CoordinateSystemConverter.fromWgs84(lat: $0.latitude, lon: $0.longitude, system: sys) }
        let centerCoord = CoordinateSystemConverter.fromWgs84(lat: mapCenter.latitude, lon: mapCenter.longitude, system: sys)
        let accuracy = loc?.accuracy ?? 99
        let goodGps = accuracy <= 10

        return VStack(alignment: .leading, spacing: 5) {
            Button {
                showCoordSelector = true
            } label: {
                HStack(spacing: 6) {
                    Text(sys.name.replacingOccurrences(of: " (2025)", with: ""))
                        .font(.system(size: 12.5, weight: .bold))
                        .foregroundColor(Color(hex: "#38BDF8"))
                        .lineLimit(1)
                    Image(systemName: isHudExpanded ? "chevron.up" : "chevron.down")
                        .font(.system(size: 11, weight: .bold))
                        .foregroundColor(.white)
                        .onTapGesture { withAnimation { isHudExpanded.toggle() } }
                }
            }

            if let userCoord {
                Text(String(format: "X: %.1f  Y: %.1f", userCoord.x, userCoord.y))
                    .font(.system(size: 15, weight: .heavy, design: .rounded))
                    .foregroundColor(.white)
            } else {
                Text(String(format: "X: %.1f  Y: %.1f", centerCoord.x, centerCoord.y))
                    .font(.system(size: 15, weight: .heavy, design: .rounded))
                    .foregroundColor(.white)
            }

            if isHudExpanded {
                if let loc {
                    Text(String(format: "Vị trí WGS84: %.6f, %.6f", loc.latitude, loc.longitude))
                        .font(.system(size: 10.5, weight: .medium))
                        .foregroundColor(Color(hex: "#38BDF8"))
                }
                Text(String(format: "Tâm X: %.1f  Y: %.1f", centerCoord.x, centerCoord.y))
                    .font(.system(size: 10.5))
                    .foregroundColor(Color(hex: "#CBD5E1"))

                HStack(spacing: 8) {
                    Text(loc == nil ? "±--m" : String(format: "±%.1fm", accuracy))
                        .font(.system(size: 10.5, weight: .bold))
                        .foregroundColor(.white)
                        .padding(.horizontal, 7)
                        .padding(.vertical, 3)
                        .background(goodGps ? Color(hex: "#388E3C") : Color(hex: "#B91C1C"))
                        .cornerRadius(6)
                    Text(String(format: "Cao: %.1fm", loc?.altitude ?? 0))
                        .font(.system(size: 10.5, weight: .semibold))
                        .foregroundColor(.white)
                    Text(String(format: "Zoom: %.1f", currentZoom))
                        .font(.system(size: 10.5, weight: .semibold))
                        .foregroundColor(Color(hex: "#38BDF8"))
                }
                .padding(.top, 2)
            }
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 10)
        .background(Color(hex: "#B80F172A"))
        .overlay(
            RoundedRectangle(cornerRadius: 14)
                .stroke(Color.white.opacity(0.2), lineWidth: 0.8)
        )
        .cornerRadius(14)
    }

    /// Thanh đo đạc gọn nhẹ khớp 1:1 frame f_015 trong video
    private var compactMeasureBar: some View {
        let len = GisAreaCalculator.calculatePathLength(measurePoints)
        let areaHa = GisAreaCalculator.calculatePolygonArea(measurePoints) / 10000.0
        return VStack(spacing: 6) {
            HStack(spacing: 6) {
                Button { measureAreaMode = false } label: {
                    Label("Khoảng cách", systemImage: "ruler")
                        .font(.system(size: 10.5, weight: .bold))
                        .padding(.horizontal, 8).padding(.vertical, 5)
                        .background(!measureAreaMode ? Color(hex: "#0284C7") : Color(hex: "#1E293B"))
                        .foregroundColor(.white).cornerRadius(8)
                }
                Button { measureAreaMode = true } label: {
                    Label("Diện tích", systemImage: "square.dashed")
                        .font(.system(size: 10.5, weight: .bold))
                        .padding(.horizontal, 8).padding(.vertical, 5)
                        .background(measureAreaMode ? Color(hex: "#059669") : Color(hex: "#1E293B"))
                        .foregroundColor(.white).cornerRadius(8)
                }
                Spacer()
                Button {
                    showMeasureBar = false
                    measurePoints.removeAll()
                } label: {
                    Image(systemName: "xmark").font(.caption.bold()).foregroundColor(.white)
                }
            }
            HStack(spacing: 8) {
                Text(measureAreaMode
                     ? String(format: "%.3f ha (%.0f m²)", areaHa, areaHa * 10000)
                     : String(format: "%.1f m (%d điểm)", len, measurePoints.count))
                    .font(.system(size: 12.5, weight: .heavy))
                    .foregroundColor(measureAreaMode ? Color(hex: "#34D399") : Color(hex: "#38BDF8"))
                Spacer()
                Button {
                    let pt = tracking.currentLocation ?? GpsPoint(latitude: mapCenter.latitude, longitude: mapCenter.longitude)
                    measurePoints.append(pt)
                } label: {
                    Text("+ Điểm")
                        .font(.system(size: 11, weight: .bold))
                        .padding(.horizontal, 10).padding(.vertical, 5)
                        .background(Color(hex: "#059669")).foregroundColor(.white).cornerRadius(8)
                }
                Button {
                    if measurePoints.count >= 2 {
                        let ptsJson = viewModel.repository.encodePoints(measurePoints)
                        if measureAreaMode && measurePoints.count >= 3 {
                            let c = GisAreaCalculator.calculatePolygonCentroid(measurePoints)
                            let vn = CoordinateSystemConverter.wgs84ToVn2000(lat: c.latitude, lon: c.longitude, cm: viewModel.vn2000CentralMeridian, zd: viewModel.vn2000ZoneDegrees)
                            let poly = PolygonEntity(
                                id: nil, title: "Vùng đo \(viewModel.polygons.count + 1)",
                                pointsJson: ptsJson,
                                areaSquareMeters: areaHa * 10000, areaHa: areaHa,
                                perimeterMeters: GisAreaCalculator.calculatePolygonPerimeter(measurePoints),
                                centroidLat: c.latitude, centroidLon: c.longitude,
                                centroidVn2000X: vn.x, centroidVn2000Y: vn.y,
                                userEmail: viewModel.userSession.email
                            )
                            _ = try? viewModel.repository.db.polygonDao.insert(poly)
                        } else {
                            let trk = TrackLogEntity(
                                id: nil, title: "Đo khoảng cách \(viewModel.trackLogs.count + 1)",
                                startTimeUtc: Int64(Date().timeIntervalSince1970 * 1000),
                                endTimeUtc: Int64(Date().timeIntervalSince1970 * 1000),
                                totalDistanceMeters: len, pointsJson: ptsJson,
                                userEmail: viewModel.userSession.email, category: "MEASURE"
                            )
                            _ = try? viewModel.repository.db.trackLogDao.insert(trk)
                        }
                        viewModel.refreshAllData()
                        viewModel.statusBanner = "Đã lưu kết quả đo đạc"
                        measurePoints.removeAll()
                        showMeasureBar = false
                    }
                } label: {
                    Text("Lưu")
                        .font(.system(size: 11, weight: .bold))
                        .padding(.horizontal, 10).padding(.vertical, 5)
                        .background(Color(hex: "#0284C7")).foregroundColor(.white).cornerRadius(8)
                }
            }
        }
        .padding(10)
        .background(Color(hex: "#E60F172A"))
        .overlay(RoundedRectangle(cornerRadius: 12).stroke(Color(hex: "#10B981").opacity(0.6), lineWidth: 1))
        .cornerRadius(12)
        .frame(maxWidth: 290)
    }

    private func nkMenuRow(icon: String, ring: Color, title: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 12) {
                ZStack {
                    Circle().fill(Color(hex: "#0F172A")).frame(width: 34, height: 34)
                    Circle().stroke(ring, lineWidth: 1.5).frame(width: 34, height: 34)
                    Image(systemName: icon).font(.system(size: 14, weight: .semibold)).foregroundColor(ring)
                }
                Text(title)
                    .font(.system(size: 13.5, weight: .bold))
                    .foregroundColor(.white)
                Spacer(minLength: 8)
            }
        }
    }

    private func neonCircleBtn(
        icon: String,
        size: CGFloat = 38,
        iconSize: CGFloat = 17,
        fill: Color = Color(hex: "#BF0F172A"),
        iconColor: Color = .white,
        border: Color,
        borderWidth: CGFloat = 1.5,
        action: @escaping () -> Void
    ) -> some View {
        Button(action: action) {
            Image(systemName: icon)
                .font(.system(size: iconSize, weight: .semibold))
                .foregroundColor(iconColor)
                .frame(width: size, height: size)
                .background(Circle().fill(fill))
                .overlay(Circle().stroke(border, lineWidth: borderWidth))
                .shadow(color: .black.opacity(0.45), radius: 4, y: 2)
        }
    }

    private func neonCircleView<Content: View>(
        size: CGFloat = 38,
        fill: Color = Color(hex: "#BF0F172A"),
        border: Color,
        borderWidth: CGFloat = 1.5,
        action: @escaping () -> Void,
        @ViewBuilder content: () -> Content
    ) -> some View {
        Button(action: action) {
            content()
                .frame(width: size, height: size)
                .background(Circle().fill(fill))
                .overlay(Circle().stroke(border, lineWidth: borderWidth))
                .shadow(color: .black.opacity(0.45), radius: 4, y: 2)
        }
    }
}

struct MapLibreContainerView: UIViewRepresentable {
    let baseStyle: String
    let waypoints: [WaypointEntity]
    let activeTrackPoints: [GpsPoint]
    let savedTracks: [TrackLogEntity]
    let recenterCoordinate: CLLocationCoordinate2D
    let recenterToken: Int
    let zoomDeltaToken: (delta: Double, seq: Int)
    let resetNorthToken: Int
    let onCameraChanged: (CLLocationCoordinate2D, Double) -> Void

    func makeCoordinator() -> Coordinator { Coordinator(onCameraChanged: onCameraChanged) }

    func makeUIView(context: Context) -> MLNMapView {
        let mapView = MLNMapView(frame: .zero, styleURL: Self.blankStyleURL())
        mapView.delegate = context.coordinator
        mapView.showsUserLocation = true
        mapView.setCenter(recenterCoordinate, zoomLevel: 15, animated: false)
        context.coordinator.lastStyle = baseStyle
        return mapView
    }

    private static func blankStyleURL() -> URL? {
        let json = """
        {"version":8,"name":"BVR-Blank","sources":{},"layers":[{"id":"bg","type":"background","paint":{"background-color":"#0F172A"}}]}
        """
        let url = FileManager.default.temporaryDirectory.appendingPathComponent("bvr_blank_style.json")
        if !FileManager.default.fileExists(atPath: url.path) {
            try? json.data(using: .utf8)?.write(to: url)
        }
        return url
    }

    func updateUIView(_ mapView: MLNMapView, context: Context) {
        if let style = mapView.style {
            context.coordinator.ensureBaseRaster(on: style, mode: baseStyle)
        }
        if context.coordinator.lastRecenterToken != recenterToken {
            context.coordinator.lastRecenterToken = recenterToken
            mapView.setCenter(recenterCoordinate, zoomLevel: max(mapView.zoomLevel, 17), animated: true)
        }
        if context.coordinator.lastZoomSeq != zoomDeltaToken.seq {
            context.coordinator.lastZoomSeq = zoomDeltaToken.seq
            mapView.setZoomLevel(max(2, min(22, mapView.zoomLevel + zoomDeltaToken.delta)), animated: true)
        }
        if context.coordinator.lastNorthToken != resetNorthToken {
            context.coordinator.lastNorthToken = resetNorthToken
            mapView.setDirection(0, animated: true)
        }

        if let existing = mapView.annotations {
            mapView.removeAnnotations(existing)
        }
        let annos: [MLNPointAnnotation] = waypoints.map { wp in
            let a = MLNPointAnnotation()
            a.coordinate = CLLocationCoordinate2D(latitude: wp.latitude, longitude: wp.longitude)
            a.title = wp.title
            a.subtitle = wp.description
            return a
        }
        if !annos.isEmpty { mapView.addAnnotations(annos) }

        if activeTrackPoints.count >= 2 {
            var coords = activeTrackPoints.map(\.coordinate)
            let polyline = MLNPolyline(coordinates: &coords, count: UInt(coords.count))
            mapView.addAnnotation(polyline)
        }
    }

    final class Coordinator: NSObject, MLNMapViewDelegate {
        var lastStyle = ""
        var lastRecenterToken = 0
        var lastZoomSeq = 0
        var lastNorthToken = 0
        let onCameraChanged: (CLLocationCoordinate2D, Double) -> Void

        init(onCameraChanged: @escaping (CLLocationCoordinate2D, Double) -> Void) {
            self.onCameraChanged = onCameraChanged
        }

        func mapView(_ mapView: MLNMapView, didFinishLoading style: MLNStyle) {
            ensureBaseRaster(on: style, mode: lastStyle)
        }

        func mapView(_ mapView: MLNMapView, regionDidChangeAnimated animated: Bool) {
            DispatchQueue.main.async {
                self.onCameraChanged(mapView.centerCoordinate, mapView.zoomLevel)
            }
        }

        func ensureBaseRaster(on style: MLNStyle, mode: String) {
            let sourceId = "bvr-base-source"
            let layerId = "bvr-base-layer"
            if lastStyle == mode && style.source(withIdentifier: sourceId) != nil { return }
            lastStyle = mode
            if let oldLayer = style.layer(withIdentifier: layerId) { style.removeLayer(oldLayer) }
            if let oldSource = style.source(withIdentifier: sourceId) { style.removeSource(oldSource) }
            let template: String
            switch mode {
            case "GOOGLE_SAT":
                template = "https://mt1.google.com/vt/lyrs=s&x={x}&y={y}&z={z}"
            case "GOOGLE_ROAD":
                template = "https://mt1.google.com/vt/lyrs=m&x={x}&y={y}&z={z}"
            case "OSM":
                template = "https://tile.openstreetmap.org/{z}/{x}/{y}.png"
            case "SATELLITE":
                template = "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}"
            default:
                template = "https://mt1.google.com/vt/lyrs=y&x={x}&y={y}&z={z}"
            }
            let source = MLNRasterTileSource(identifier: sourceId, tileURLTemplates: [template], options: [.tileSize: 256])
            let layer = MLNRasterStyleLayer(identifier: layerId, source: source)
            style.addSource(source)
            style.insertLayer(layer, at: 0)
        }

        func mapView(_ mapView: MLNMapView, strokeColorForShapeAnnotation annotation: MLNShape) -> UIColor {
            UIColor(hex: "#FF3D00")
        }

        func mapView(_ mapView: MLNMapView, lineWidthForPolylineAnnotation annotation: MLNPolyline) -> CGFloat {
            3.5
        }
    }
}
