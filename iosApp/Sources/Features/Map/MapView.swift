import SwiftUI
import MapLibre
import CoreLocation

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

    @State private var centerTarget = CLLocationCoordinate2D(latitude: 11.9404, longitude: 108.4378)
    @State private var recenterToken: Int = 0
    @State private var trackTitleInput: String = "Tracklog tuần tra"
    @State private var showBaseMapModal = false

    private let baseMapOptions: [(key: String, title: String, desc: String, icon: String)] = [
        ("SATELLITE", "Vệ tinh (Esri Imagery)", "Ảnh vệ tinh độ phân giải cao phục vụ tuần tra rừng", "globe.asia.australia.fill"),
        ("HYBRID", "Kết hợp (Hybrid)", "Ảnh vệ tinh + nhãn hành chính/đường giao thông", "square.3.layers.3d"),
        ("OSM", "Giao thông (OSM)", "Bản đồ đường bộ OpenStreetMap", "map.fill")
    ]

    var body: some View {
        ZStack {
            if viewModel.is3DMode {
                Terrain3DWebView(
                    centerLat: tracking.currentLocation?.latitude ?? centerTarget.latitude,
                    centerLon: tracking.currentLocation?.longitude ?? centerTarget.longitude
                )
                .ignoresSafeArea(edges: .top)
            } else {
                MapLibreContainerView(
                    baseStyle: viewModel.mapBaseStyle,
                    waypoints: viewModel.showPointsGlobal ? viewModel.waypoints : [],
                    activeTrackPoints: tracking.trackedPoints,
                    savedTracks: viewModel.showTracklogsGlobal ? viewModel.trackLogs : [],
                    recenterCoordinate: centerTarget,
                    recenterToken: recenterToken
                )
                .ignoresSafeArea(edges: .top)
            }

            // Top HUD matching MapScreen.kt (lines 21590–21647)
            VStack(alignment: .leading, spacing: 6) {
                SatelliteStatusBarView(
                    location: tracking.currentLocation,
                    system: viewModel.activeCoordinateSystem,
                    headingDegrees: tracking.headingDegrees,
                    isSynced: viewModel.waypoints.allSatisfy(\.isSynced),
                    onTapCompass: onOpenCompass
                )
                .padding(.horizontal, 8)
                .padding(.top, 10)

                if tracking.isTracking {
                    Button {
                        viewModel.showTracklogDialog = true
                    } label: {
                        HStack(spacing: 6) {
                            if tracking.isPaused {
                                Image(systemName: "pause.fill")
                                    .font(.system(size: 11))
                                    .foregroundColor(.white)
                            } else {
                                Circle()
                                    .fill(Color(hex: "#FCA5A5"))
                                    .frame(width: 8, height: 8)
                            }
                            Text(tracking.isPaused
                                 ? "Tracklog tạm dừng (\(tracking.trackedPoints.count) điểm) • Chạm điều khiển"
                                 : String(format: "Đang ghi Tracklog (%d điểm • %.0fm) • Chạm điều khiển", tracking.trackedPoints.count, tracking.trackedDistanceMeters))
                                .font(.system(size: 11, weight: .semibold))
                                .foregroundColor(.white)
                        }
                        .padding(.horizontal, 10)
                        .padding(.vertical, 6)
                        .background(tracking.isPaused ? Color(hex: "#E6B45309") : Color(hex: "#E6B91C1C"))
                        .overlay(
                            RoundedRectangle(cornerRadius: 20)
                                .stroke(Color.white.opacity(0.35), lineWidth: 1)
                        )
                        .cornerRadius(20)
                        .shadow(radius: 4)
                    }
                    .padding(.horizontal, 8)
                }

                Spacer()

                // Floating action buttons matching Android APK tactical dark slate + emerald palette
                HStack(alignment: .bottom) {
                    VStack(spacing: 10) {
                        mapRoundButton(icon: "plus.circle.fill", tint: Color(hex: "#2E7D32"), border: Color(hex: "#4ADE80").opacity(0.6)) {
                            viewModel.showAddWaypointSheet = true
                        }
                        mapRoundButton(
                            icon: tracking.isTracking ? "stop.circle.fill" : "record.circle.fill",
                            tint: tracking.isTracking ? Color(hex: "#DC2626") : Color(hex: "#FF9800"),
                            border: Color.white.opacity(0.35)
                        ) {
                            if tracking.isTracking {
                                viewModel.showTracklogDialog = true
                            } else {
                                tracking.startTracking()
                            }
                        }
                        mapRoundButton(icon: "camera.fill", tint: Color(hex: "#1976D2"), border: Color(hex: "#38BDF8").opacity(0.6), action: onOpenCamera)
                    }

                    Spacer()

                    VStack(spacing: 10) {
                        mapRoundButton(
                            icon: "globe",
                            tint: Color(hex: "#0F172A"),
                            iconColor: Color(hex: "#34D399"),
                            border: Color(hex: "#10B981")
                        ) {
                            showBaseMapModal = true
                        }
                        mapRoundButton(
                            icon: viewModel.is3DMode ? "map.fill" : "cube.fill",
                            tint: Color(hex: "#0F172A"),
                            iconColor: viewModel.is3DMode ? Color(hex: "#34D399") : Color(hex: "#38BDF8"),
                            border: Color(hex: "#38BDF8").opacity(0.6)
                        ) {
                            viewModel.is3DMode.toggle()
                        }
                        Menu {
                            Button { onOpenPatrolForm() } label: { Label("Biên bản sự vụ", systemImage: "exclamationmark.triangle.fill") }
                            Button { onOpenDailyJournal() } label: { Label("Nhật ký hằng ngày", systemImage: "book.fill") }
                            Button { onOpenFloraFauna() } label: { Label("Điều tra động thực vật", systemImage: "leaf.fill") }
                            Button { onOpenNaturalImpact() } label: { Label("Tác động thiên nhiên", systemImage: "flame.fill") }
                            Divider()
                            Button { onOpenMapExtract() } label: { Label("Sơ đồ trích lục PDF", systemImage: "doc.richtext.fill") }
                            Button { onOpenConverter() } label: { Label("Chuyển đổi tọa độ", systemImage: "arrow.left.arrow.right") }
                        } label: {
                            Image(systemName: "square.grid.2x2.fill")
                                .font(.system(size: 20))
                                .foregroundColor(.white)
                                .frame(width: 46, height: 46)
                                .background(Circle().fill(Color(hex: "#1B5E20")))
                                .overlay(Circle().stroke(Color(hex: "#34D399").opacity(0.6), lineWidth: 1.2))
                                .shadow(radius: 4)
                        }
                        mapRoundButton(icon: "location.fill", tint: Color(hex: "#0284C7"), border: Color(hex: "#81D4FA").opacity(0.7)) {
                            if let cur = tracking.currentLocation {
                                centerTarget = cur.coordinate
                                recenterToken += 1
                            } else {
                                tracking.requestWhenInUseAuthorization()
                            }
                        }
                    }
                }
                .padding(.horizontal, 12)
                .padding(.bottom, 12)
            }

            // Basemap selector modal matching MapScreen.kt (lines 21911–21982)
            if showBaseMapModal {
                Color.black.opacity(0.45)
                    .ignoresSafeArea()
                    .onTapGesture { showBaseMapModal = false }

                VStack(spacing: 10) {
                    HStack {
                        Image(systemName: "globe")
                            .foregroundColor(Color(hex: "#34D399"))
                        Text("CHỌN BẢN ĐỒ NỀN")
                            .font(.system(size: 13, weight: .bold))
                            .foregroundColor(.white)
                        Spacer()
                        Button { showBaseMapModal = false } label: {
                            Image(systemName: "xmark")
                                .foregroundColor(Color(hex: "#94A3B8"))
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
                                    Circle()
                                        .fill(isSelected ? Color(hex: "#10B981") : Color(hex: "#334155"))
                                        .frame(width: 36, height: 36)
                                    Image(systemName: item.icon)
                                        .font(.system(size: 15))
                                        .foregroundColor(.white)
                                }
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(item.title)
                                        .font(.system(size: 13, weight: .bold))
                                        .foregroundColor(.white)
                                    Text(item.desc)
                                        .font(.system(size: 10.5))
                                        .foregroundColor(Color(hex: "#94A3B8"))
                                        .lineLimit(1)
                                }
                                Spacer()
                                if isSelected {
                                    Image(systemName: "checkmark.circle.fill")
                                        .foregroundColor(Color(hex: "#34D399"))
                                }
                            }
                            .padding(10)
                            .background(isSelected ? Color(hex: "#2910B981") : Color(hex: "#1E293B"))
                            .overlay(
                                RoundedRectangle(cornerRadius: 12)
                                    .stroke(isSelected ? Color(hex: "#10B981") : Color(hex: "#334155"), lineWidth: 1)
                            )
                            .cornerRadius(12)
                        }
                    }
                }
                .padding(16)
                .background(Color(hex: "#0F172A"))
                .overlay(
                    RoundedRectangle(cornerRadius: 18)
                        .stroke(Color(hex: "#10B981"), lineWidth: 1.2)
                )
                .cornerRadius(18)
                .padding(.horizontal, 24)
                .shadow(radius: 16)
            }
        }
        .alert("Điều khiển Tracklog", isPresented: $viewModel.showTracklogDialog) {
            TextField("Tên tuyến tuần tra", text: $trackTitleInput)
            Button(tracking.isPaused ? "Tiếp tục ghi" : "Tạm dừng") {
                tracking.togglePause()
            }
            Button("Lưu & Kết thúc") {
                viewModel.stopAndSaveGpxTracking(title: trackTitleInput)
            }
            Button("Hủy", role: .cancel) {}
        }
    }

    private func mapRoundButton(
        icon: String,
        tint: Color,
        iconColor: Color = .white,
        border: Color = .clear,
        action: @escaping () -> Void
    ) -> some View {
        Button(action: action) {
            Image(systemName: icon)
                .font(.system(size: 20))
                .foregroundColor(iconColor)
                .frame(width: 46, height: 46)
                .background(Circle().fill(tint))
                .overlay(Circle().stroke(border, lineWidth: 1.2))
                .shadow(radius: 4)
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

    func makeCoordinator() -> Coordinator { Coordinator() }

    func makeUIView(context: Context) -> MLNMapView {
        let mapView = MLNMapView(frame: .zero, styleURL: Self.blankStyleURL())
        mapView.delegate = context.coordinator
        mapView.showsUserLocation = true
        mapView.setCenter(recenterCoordinate, zoomLevel: 12, animated: false)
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
            mapView.setCenter(recenterCoordinate, zoomLevel: max(mapView.zoomLevel, 15), animated: true)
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

        func mapView(_ mapView: MLNMapView, didFinishLoading style: MLNStyle) {
            ensureBaseRaster(on: style, mode: lastStyle)
        }

        func ensureBaseRaster(on style: MLNStyle, mode: String) {
            let sourceId = "bvr-base-source"
            let layerId = "bvr-base-layer"
            if lastStyle == mode && style.source(withIdentifier: sourceId) != nil {
                return
            }
            lastStyle = mode
            if let oldLayer = style.layer(withIdentifier: layerId) { style.removeLayer(oldLayer) }
            if let oldSource = style.source(withIdentifier: sourceId) { style.removeSource(oldSource) }
            let template: String
            switch mode {
            case "OSM":
                template = "https://tile.openstreetmap.org/{z}/{x}/{y}.png"
            case "HYBRID":
                template = "https://mt1.google.com/vt/lyrs=y&x={x}&y={y}&z={z}"
            default:
                template = "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}"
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
