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

    @State private var centerTarget: CLLocationCoordinate2D = CLLocationCoordinate2D(latitude: 11.9404, longitude: 108.4378)
    @State private var recenterToken: Int = 0
    @State private var trackTitleInput: String = "Tracklog tuần tra"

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

            // Top status bar
            VStack(spacing: 8) {
                SatelliteStatusBarView(
                    location: tracking.currentLocation,
                    system: viewModel.activeCoordinateSystem,
                    headingDegrees: tracking.headingDegrees,
                    onTapCompass: onOpenCompass
                )
                .padding(.horizontal, 12)
                .padding(.top, 8)

                Spacer()

                // Tracklog live banner
                if tracking.isTracking {
                    HStack(spacing: 10) {
                        Circle()
                            .fill(tracking.isPaused ? Color.orange : Color.red)
                            .frame(width: 10, height: 10)
                        Text(String(format: "%@ • %d điểm • %.1f m",
                                    tracking.isPaused ? "Tạm dừng" : "Đang ghi vết",
                                    tracking.trackedPoints.count,
                                    tracking.trackedDistanceMeters))
                            .font(.caption.bold())
                            .foregroundColor(.white)
                        Spacer()
                        Button(tracking.isPaused ? "Tiếp" : "Dừng") {
                            tracking.togglePause()
                        }
                        .font(.caption.bold())
                        .foregroundColor(.yellow)
                        Button("Lưu") {
                            viewModel.stopAndSaveGpxTracking(title: trackTitleInput)
                        }
                        .font(.caption.bold())
                        .foregroundColor(AppColors.navBarSelected)
                    }
                    .padding(.horizontal, 14)
                    .padding(.vertical, 10)
                    .background(Color.black.opacity(0.75))
                    .cornerRadius(12)
                    .padding(.horizontal, 12)
                }

                // Bottom quick actions
                HStack(alignment: .bottom) {
                    VStack(spacing: 10) {
                        mapRoundButton(icon: "plus.circle.fill", tint: AppColors.forestGreenMain) {
                            viewModel.showAddWaypointSheet = true
                        }
                        mapRoundButton(icon: "record.circle.fill", tint: tracking.isTracking ? .red : .orange) {
                            if tracking.isTracking {
                                viewModel.showTracklogDialog = true
                            } else {
                                tracking.startTracking()
                            }
                        }
                        mapRoundButton(icon: "camera.fill", tint: Color(hex: "#1976D2"), action: onOpenCamera)
                    }

                    Spacer()

                    VStack(spacing: 10) {
                        mapRoundButton(icon: viewModel.is3DMode ? "map.fill" : "cube.fill", tint: Color(hex: "#0F172A")) {
                            viewModel.is3DMode.toggle()
                        }
                        Menu {
                            Button("Biên bản sự vụ", action: onOpenPatrolForm)
                            Button("Nhật ký hằng ngày", action: onOpenDailyJournal)
                            Button("Điều tra động thực vật", action: onOpenFloraFauna)
                            Button("Tác động thiên nhiên", action: onOpenNaturalImpact)
                            Divider()
                            Button("Sơ đồ trích lục PDF", action: onOpenMapExtract)
                            Button("Chuyển đổi tọa độ", action: onOpenConverter)
                            Divider()
                            Button("Bản đồ vệ tinh") { viewModel.mapBaseStyle = "SATELLITE" }
                            Button("Bản đồ giao thông OSM") { viewModel.mapBaseStyle = "OSM" }
                        } label: {
                            Image(systemName: "ellipsis.circle.fill")
                                .font(.system(size: 22))
                                .foregroundColor(.white)
                                .frame(width: 46, height: 46)
                                .background(Circle().fill(AppColors.forestGreenDark))
                                .shadow(radius: 4)
                        }
                        mapRoundButton(icon: "location.fill", tint: Color(hex: "#0284C7")) {
                            if let cur = tracking.currentLocation {
                                centerTarget = cur.coordinate
                                recenterToken += 1
                            } else {
                                tracking.requestWhenInUseAuthorization()
                            }
                        }
                    }
                }
                .padding(.horizontal, 14)
                .padding(.bottom, 12)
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

    private func mapRoundButton(icon: String, tint: Color, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Image(systemName: icon)
                .font(.system(size: 20))
                .foregroundColor(.white)
                .frame(width: 46, height: 46)
                .background(Circle().fill(tint))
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
        {"version":8,"name":"BVR-Blank","sources":{},"layers":[{"id":"bg","type":"background","paint":{"background-color":"#1a2e22"}}]}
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
            if let oldLayer = style.layer(withIdentifier: layerId) {
                style.removeLayer(oldLayer)
            }
            if let oldSource = style.source(withIdentifier: sourceId) {
                style.removeSource(oldSource)
            }
            let template: String
            if mode == "OSM" {
                template = "https://tile.openstreetmap.org/{z}/{x}/{y}.png"
            } else {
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
