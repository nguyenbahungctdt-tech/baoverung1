import SwiftUI
import AVFoundation

final class CameraController: NSObject, ObservableObject, AVCapturePhotoCaptureDelegate {
    let session = AVCaptureSession()
    private let output = AVCapturePhotoOutput()
    @Published var capturedImage: UIImage?
    @Published var errorMessage: String?
    @Published var flashMode: AVCaptureDevice.FlashMode = .off
    @Published var isUsingFront = false

    func configure() {
        AVCaptureDevice.requestAccess(for: .video) { granted in
            guard granted else {
                DispatchQueue.main.async { self.errorMessage = "Vui lòng cấp quyền Camera trong Cài đặt." }
                return
            }
            self.setupSession(position: self.isUsingFront ? .front : .back)
        }
    }

    private func setupSession(position: AVCaptureDevice.Position) {
        DispatchQueue.global(qos: .userInitiated).async {
            self.session.beginConfiguration()
            self.session.sessionPreset = .photo
            for input in self.session.inputs { self.session.removeInput(input) }
            if let device = AVCaptureDevice.default(.builtInWideAngleCamera, for: .video, position: position),
               let input = try? AVCaptureDeviceInput(device: device),
               self.session.canAddInput(input) {
                self.session.addInput(input)
            }
            if self.session.outputs.isEmpty, self.session.canAddOutput(self.output) {
                self.session.addOutput(self.output)
            }
            self.session.commitConfiguration()
            if !self.session.isRunning { self.session.startRunning() }
        }
    }

    func flipCamera() {
        isUsingFront.toggle()
        setupSession(position: isUsingFront ? .front : .back)
    }

    func cycleFlash() {
        switch flashMode {
        case .off: flashMode = .on
        case .on: flashMode = .auto
        default: flashMode = .off
        }
    }

    func stop() {
        DispatchQueue.global(qos: .userInitiated).async {
            if self.session.isRunning { self.session.stopRunning() }
        }
    }

    func takePhoto() {
        let settings = AVCapturePhotoSettings()
        if let device = (session.inputs.first as? AVCaptureDeviceInput)?.device,
           device.hasFlash,
           output.supportedFlashModes.contains(flashMode) {
            settings.flashMode = flashMode
        }
        output.capturePhoto(with: settings, delegate: self)
    }

    func photoOutput(_ output: AVCapturePhotoOutput, didFinishProcessingPhoto photo: AVCapturePhoto, error: Error?) {
        if let error {
            DispatchQueue.main.async { self.errorMessage = error.localizedDescription }
            return
        }
        guard let data = photo.fileDataRepresentation(), let image = UIImage(data: data) else { return }
        DispatchQueue.main.async { self.capturedImage = image }
    }
}

struct CameraPreviewView: UIViewRepresentable {
    let session: AVCaptureSession

    func makeUIView(context: Context) -> PreviewUIView {
        let view = PreviewUIView()
        view.videoPreviewLayer.session = session
        view.videoPreviewLayer.videoGravity = .resizeAspectFill
        return view
    }

    func updateUIView(_ uiView: PreviewUIView, context: Context) {}

    final class PreviewUIView: UIView {
        override class var layerClass: AnyClass { AVCaptureVideoPreviewLayer.self }
        var videoPreviewLayer: AVCaptureVideoPreviewLayer { layer as! AVCaptureVideoPreviewLayer }
    }
}

/// Khớp 1:1 CameraCaptureScreen.kt (#4ADE80 crosshair, #22C55E/#EF4444 GPS pill, #FACC15 flash, #38BDF8 compass, live watermark card)
struct CameraCaptureView: View {
    @EnvironmentObject private var viewModel: MainViewModel
    @ObservedObject private var tracking = LocationTrackingService.shared
    @StateObject private var camera = CameraController()
    @Environment(\.dismiss) private var dismiss

    @State private var noteTitle = ""
    @State private var showGrid = true
    @State private var showCompassOverlay = true
    @State private var showQuickSettings = false
    @State private var watermarkSettings = WatermarkSettings()

    var body: some View {
        ZStack {
            Color.black.ignoresSafeArea()
            if let img = camera.capturedImage {
                VStack(spacing: 12) {
                    Image(uiImage: img)
                        .resizable()
                        .scaledToFit()
                        .frame(maxHeight: .infinity)
                    TextField("Ghi chú ảnh hiện trường", text: $noteTitle)
                        .textFieldStyle(.roundedBorder)
                        .padding(.horizontal)
                    HStack(spacing: 16) {
                        Button("Chụp lại") { camera.capturedImage = nil }
                            .buttonStyle(.bordered)
                            .tint(.white)
                        Button("Lưu & Đóng dấu") { saveCaptured(raw: img) }
                            .buttonStyle(.borderedProminent)
                            .tint(AppColors.forestGreenMain)
                    }
                    .padding(.bottom, 24)
                }
            } else {
                CameraPreviewView(session: camera.session)
                    .ignoresSafeArea()

                // 3x3 Grid + Center Crosshair (#4ADE80 80%)
                GeometryReader { geo in
                    Path { p in
                        let w = geo.size.width, h = geo.size.height
                        if showGrid {
                            p.move(to: CGPoint(x: w / 3, y: 0)); p.addLine(to: CGPoint(x: w / 3, y: h))
                            p.move(to: CGPoint(x: 2 * w / 3, y: 0)); p.addLine(to: CGPoint(x: 2 * w / 3, y: h))
                            p.move(to: CGPoint(x: 0, y: h / 3)); p.addLine(to: CGPoint(x: w, y: h / 3))
                            p.move(to: CGPoint(x: 0, y: 2 * h / 3)); p.addLine(to: CGPoint(x: w, y: 2 * h / 3))
                        }
                    }
                    .stroke(Color.white.opacity(0.35), lineWidth: 0.8)

                    Path { p in
                        let cx = geo.size.width / 2, cy = geo.size.height / 2, r: CGFloat = 14
                        p.move(to: CGPoint(x: cx - r, y: cy)); p.addLine(to: CGPoint(x: cx + r, y: cy))
                        p.move(to: CGPoint(x: cx, y: cy - r)); p.addLine(to: CGPoint(x: cx, y: cy + r))
                    }
                    .stroke(Color(hex: "#4ADE80").opacity(0.85), lineWidth: 1.5)
                }
                .ignoresSafeArea()
                .allowsHitTesting(false)

                VStack(spacing: 10) {
                    // Top Toolbar
                    let gpsGood = (tracking.currentLocation?.accuracy ?? 999) <= 15
                    HStack(spacing: 8) {
                        toolbarButton(icon: "xmark", tint: .white) {
                            camera.stop()
                            dismiss()
                        }
                        HStack(spacing: 6) {
                            Circle()
                                .fill(gpsGood ? Color(hex: "#22C55E") : Color(hex: "#EF4444"))
                                .frame(width: 8, height: 8)
                            Text(tracking.currentLocation.map { String(format: "±%.1fm", $0.accuracy) } ?? "No GPS")
                                .font(.system(size: 11, weight: .bold))
                                .foregroundColor(.white)
                        }
                        .padding(.horizontal, 10)
                        .padding(.vertical, 6)
                        .background(Color(hex: "#B30F172A"))
                        .overlay(
                            RoundedRectangle(cornerRadius: 16)
                                .stroke((gpsGood ? Color(hex: "#22C55E") : Color(hex: "#EF4444")).opacity(0.75), lineWidth: 1)
                        )
                        .cornerRadius(16)

                        Spacer()

                        toolbarButton(
                            icon: camera.flashMode == .on ? "bolt.fill" : (camera.flashMode == .auto ? "bolt.badge.a.fill" : "bolt.slash.fill"),
                            tint: camera.flashMode == .off ? .white : Color(hex: "#FACC15")
                        ) { camera.cycleFlash() }

                        toolbarButton(icon: "grid", tint: showGrid ? Color(hex: "#4ADE80") : .white) { showGrid.toggle() }
                        toolbarButton(icon: "safari.fill", tint: showCompassOverlay ? Color(hex: "#38BDF8") : .white) { showCompassOverlay.toggle() }
                        toolbarButton(icon: "camera.rotate.fill", tint: .white) { camera.flipCamera() }
                        toolbarButton(icon: "slider.horizontal.3", tint: Color(hex: "#38BDF8")) { showQuickSettings = true }
                    }
                    .padding(.horizontal, 12)
                    .padding(.top, 8)

                    // Compass & Elevation Pill
                    if showCompassOverlay {
                        HStack(spacing: 12) {
                            HStack(spacing: 4) {
                                Image(systemName: "safari.fill").foregroundColor(Color(hex: "#38BDF8"))
                                Text(GeometryUtils.formatCompassDirection(tracking.headingDegrees))
                                    .foregroundColor(Color(hex: "#FACC15"))
                                    .font(.system(size: 11.5, weight: .bold))
                            }
                            HStack(spacing: 4) {
                                Image(systemName: "mountain.2.fill").foregroundColor(Color(hex: "#4ADE80"))
                                Text(String(format: "%.0f m", tracking.currentLocation?.altitude ?? 0))
                                    .foregroundColor(.white)
                                    .font(.system(size: 11.5, weight: .bold))
                            }
                        }
                        .padding(.horizontal, 12)
                        .padding(.vertical, 5)
                        .background(Color(hex: "#B30F172A"))
                        .overlay(
                            RoundedRectangle(cornerRadius: 14)
                                .stroke(Color(hex: "#38BDF8").opacity(0.45), lineWidth: 1)
                        )
                        .cornerRadius(14)
                    }

                    Spacer()

                    if let err = camera.errorMessage {
                        Text(err).foregroundColor(.red).font(.caption).padding(.horizontal)
                    }

                    // Live Watermark Card Preview matching WatermarkHelper
                    if watermarkSettings.showInfo {
                        liveWatermarkPreview
                            .padding(.horizontal, 12)
                    }

                    // Capture shutter button
                    Button { camera.takePhoto() } label: {
                        ZStack {
                            Circle().strokeBorder(.white, lineWidth: 4.5).frame(width: 74, height: 74)
                            Circle().fill(AppColors.forestGreenMain).frame(width: 60, height: 60)
                            Image(systemName: "camera.fill").foregroundColor(.white).font(.title3)
                        }
                    }
                    .padding(.bottom, 26)
                }
            }
        }
        .onAppear {
            watermarkSettings = viewModel.repository.prefs.loadWatermarkSettings()
            camera.configure()
        }
        .onDisappear { camera.stop() }
        .sheet(isPresented: $showQuickSettings) {
            NavigationStack {
                Form {
                    Toggle("Hiện thẻ Watermark", isOn: $watermarkSettings.showInfo)
                    Toggle("Hiện tên cán bộ", isOn: $watermarkSettings.showOfficer)
                    Toggle("Hiện WGS-84", isOn: $watermarkSettings.showWgs84)
                    Toggle("Hiện VN-2000", isOn: $watermarkSettings.showVn2000)
                    Toggle("Hiện logo", isOn: $watermarkSettings.showLogo)
                    Picker("Kiểu logo", selection: $watermarkSettings.logoType) {
                        Text("Mặc định (Logo app)").tag("DEFAULT")
                        Text("Khiên Kiểm lâm").tag("SHIELD")
                        Text("Cây thông").tag("PINE")
                        Text("Ngôi sao").tag("STAR")
                        Text("Ẩn").tag("NONE")
                    }
                    Picker("Tỷ lệ khung", selection: $watermarkSettings.aspectRatio) {
                        ForEach(["9:16", "3:4", "1:1", "FULL"], id: \.self) { Text($0).tag($0) }
                    }
                }
                .navigationTitle("Tùy chỉnh đóng dấu")
                .toolbar {
                    ToolbarItem(placement: .confirmationAction) {
                        Button("Xong") {
                            viewModel.repository.prefs.saveWatermarkSettings(watermarkSettings)
                            showQuickSettings = false
                        }
                    }
                }
            }
            .presentationDetents([.medium])
        }
    }

    private var liveWatermarkPreview: some View {
        let loc = tracking.currentLocation
        let vn = loc.map { CoordinateSystemConverter.wgs84ToVn2000(lat: $0.latitude, lon: $0.longitude, cm: viewModel.vn2000CentralMeridian, zd: viewModel.vn2000ZoneDegrees) }
        return HStack(alignment: .top, spacing: 8) {
            RoundedRectangle(cornerRadius: 2)
                .fill(LinearGradient(
                    colors: [Color(hex: "#4ADE80"), Color(hex: watermarkSettings.labelColorHex), Color(hex: "#38BDF8")],
                    startPoint: .top, endPoint: .bottom
                ))
                .frame(width: 3.5)

            VStack(alignment: .leading, spacing: 2) {
                if watermarkSettings.showOfficer {
                    Text(viewModel.userSession.effectiveName().uppercased())
                        .font(.system(size: 11.5, weight: .heavy))
                        .foregroundColor(Color(hex: "#4ADE80"))
                }
                if watermarkSettings.showDepartmentUnit {
                    Text("\(viewModel.userSession.effectiveDepartment()) • \(viewModel.userSession.effectiveUnit())")
                        .font(.system(size: 9.5, weight: .semibold))
                        .foregroundColor(Color(hex: "#CBD5E1"))
                }
                if watermarkSettings.showWgs84, let loc {
                    Text(String(format: "WGS-84: %.6f, %.6f", loc.latitude, loc.longitude))
                        .font(.system(size: 9.5)).foregroundColor(Color(hex: "#E2E8F0"))
                }
                if watermarkSettings.showVn2000, let vn {
                    Text(String(format: "X: %.2f | Y: %.2f (%@)", vn.x, vn.y, viewModel.vn2000Province))
                        .font(.system(size: 9.5, weight: .bold))
                        .foregroundColor(Color(hex: watermarkSettings.labelColorHex))
                }
                if watermarkSettings.showLogo {
                    HStack(spacing: 5) {
                        Image("app_icon_forestry")
                            .resizable()
                            .scaledToFill()
                            .frame(width: 14, height: 14)
                            .clipShape(RoundedRectangle(cornerRadius: 3))
                        Text(watermarkSettings.customLogoText)
                            .font(.system(size: 9, weight: .bold))
                            .foregroundColor(Color(hex: "#E2E8F0"))
                    }
                    .padding(.top, 2)
                }
            }
            Spacer(minLength: 0)
        }
        .padding(8)
        .background(Color(hex: "#D90F172A"))
        .overlay(
            RoundedRectangle(cornerRadius: 10)
                .stroke(Color(hex: "#38BDF8").opacity(0.4), lineWidth: 1)
        )
        .cornerRadius(10)
    }

    private func toolbarButton(icon: String, tint: Color, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Image(systemName: icon)
                .font(.system(size: 15, weight: .semibold))
                .foregroundColor(tint)
                .frame(width: 34, height: 34)
                .background(Circle().fill(Color.black.opacity(0.45)))
        }
    }

    private func saveCaptured(raw: UIImage) {
        let loc = tracking.currentLocation ?? GpsPoint(latitude: 11.9404, longitude: 108.4378)
        let watermarked = WatermarkHelper.applyWatermark(
            to: raw,
            settings: watermarkSettings,
            user: viewModel.userSession,
            lat: loc.latitude,
            lon: loc.longitude,
            altitude: loc.altitude,
            accuracy: loc.accuracy,
            headingDegrees: tracking.headingDegrees,
            centralMeridian: viewModel.vn2000CentralMeridian,
            zoneDegrees: viewModel.vn2000ZoneDegrees,
            provinceName: viewModel.vn2000Province
        )
        let filename = "bvr_\(ReportNamingHelper.formatDate(loc.timestampUtc))"
        if let savedURL = try? WatermarkHelper.saveGeotaggedJPEG(
            watermarked,
            lat: loc.latitude,
            lon: loc.longitude,
            altitude: loc.altitude,
            quality: watermarkSettings.imageQuality,
            filename: filename
        ) {
            UIImageWriteToSavedPhotosAlbum(watermarked, nil, nil, nil)
            viewModel.saveWaypoint(
                title: noteTitle.isEmpty ? "Ảnh thực địa \(filename)" : noteTitle,
                desc: "Chụp từ camera đóng dấu Bảo Vệ Rừng",
                lat: loc.latitude,
                lon: loc.longitude,
                altitude: loc.altitude,
                accuracy: loc.accuracy,
                photoPath: savedURL.path
            )
            camera.stop()
            dismiss()
        }
    }
}
