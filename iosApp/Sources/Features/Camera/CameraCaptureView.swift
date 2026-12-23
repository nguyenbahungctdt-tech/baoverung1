import SwiftUI
import AVFoundation

final class CameraController: NSObject, ObservableObject, AVCapturePhotoCaptureDelegate {
    let session = AVCaptureSession()
    private let output = AVCapturePhotoOutput()
    @Published var capturedImage: UIImage?
    @Published var errorMessage: String?
    @Published var flashMode: AVCaptureDevice.FlashMode = .off
    @Published var isUsingFront = false
    @Published var zoomFactor: CGFloat = 1.0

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

    func setZoom(_ factor: CGFloat) {
        zoomFactor = factor
        guard let device = (session.inputs.first as? AVCaptureDeviceInput)?.device else { return }
        DispatchQueue.global(qos: .userInitiated).async {
            do {
                try device.lockForConfiguration()
                device.videoZoomFactor = min(max(factor, 1.0), min(device.activeFormat.videoMaxZoomFactor, 5.0))
                device.unlockForConfiguration()
            } catch {}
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
        let v = PreviewUIView()
        v.videoPreviewLayer.session = session
        v.videoPreviewLayer.videoGravity = .resizeAspectFill
        return v
    }
    func updateUIView(_ uiView: PreviewUIView, context: Context) {}
    final class PreviewUIView: UIView {
        override class var layerClass: AnyClass { AVCaptureVideoPreviewLayer.self }
        var videoPreviewLayer: AVCaptureVideoPreviewLayer { layer as! AVCaptureVideoPreviewLayer }
    }
}

/// Dựng lại 1:1 theo ảnh chụp trực tiếp Samsung SM_S711B (w05_compass.png & w06_nk_menu.png)
struct CameraCaptureView: View {
    @EnvironmentObject private var viewModel: MainViewModel
    @ObservedObject private var tracking = LocationTrackingService.shared
    @StateObject private var camera = CameraController()
    @Environment(\.dismiss) private var dismiss

    @State private var noteTitle = ""
    @State private var showGrid = false
    @State private var showCompassOverlay = true
    @State private var showSettingsModal = false
    @State private var settingsTab = 0 // 0: Nội dung, 1: Logo & Tên, 2: Ảnh & Kiểu
    @State private var watermarkSettings = WatermarkSettings()

    private let posOptions: [(key: String, label: String, arrow: String)] = [
        ("TOP_LEFT", "Góc trên trái", "↖"),
        ("TOP_RIGHT", "Góc trên phải", "↗"),
        ("BOTTOM_LEFT", "Góc dưới trái", "↙"),
        ("BOTTOM_RIGHT", "Góc dưới phải", "↘")
    ]

    var body: some View {
        ZStack {
            Color.black.ignoresSafeArea()
            if let img = camera.capturedImage {
                VStack(spacing: 12) {
                    Image(uiImage: img).resizable().scaledToFit().frame(maxHeight: .infinity)
                    TextField("Ghi chú ảnh hiện trường", text: $noteTitle)
                        .textFieldStyle(.roundedBorder)
                        .padding(.horizontal)
                    HStack(spacing: 16) {
                        Button("Chụp lại") { camera.capturedImage = nil }
                            .buttonStyle(.bordered).tint(.white)
                        Button("Lưu & Đóng dấu") { saveCaptured(raw: img) }
                            .buttonStyle(.borderedProminent).tint(AppColors.forestGreenMain)
                    }
                    .padding(.bottom, 24)
                }
            } else {
                CameraPreviewView(session: camera.session).ignoresSafeArea()

                if showGrid {
                    GeometryReader { geo in
                        Path { p in
                            let w = geo.size.width, h = geo.size.height
                            p.move(to: CGPoint(x: w / 3, y: 0)); p.addLine(to: CGPoint(x: w / 3, y: h))
                            p.move(to: CGPoint(x: 2 * w / 3, y: 0)); p.addLine(to: CGPoint(x: 2 * w / 3, y: h))
                            p.move(to: CGPoint(x: 0, y: h / 3)); p.addLine(to: CGPoint(x: w, y: h / 3))
                            p.move(to: CGPoint(x: 0, y: 2 * h / 3)); p.addLine(to: CGPoint(x: w, y: 2 * h / 3))
                        }
                        .stroke(Color.white.opacity(0.35), lineWidth: 0.8)
                    }
                    .ignoresSafeArea().allowsHitTesting(false)
                }

                VStack(spacing: 8) {
                    // Top Bar matching w06_nk_menu.png: [X] [● GPS ±14.3m]   [Flash|Grid|Compass|Flip|Tune]
                    let gpsGood = (tracking.currentLocation?.accuracy ?? 999) <= 20
                    HStack(spacing: 8) {
                        Button { camera.stop(); dismiss() } label: {
                            Image(systemName: "xmark")
                                .font(.system(size: 16, weight: .bold))
                                .foregroundColor(.white)
                                .frame(width: 38, height: 38)
                                .background(Circle().fill(Color(hex: "#B30F172A")))
                                .overlay(Circle().stroke(Color.white.opacity(0.25), lineWidth: 1))
                        }

                        HStack(spacing: 6) {
                            Circle()
                                .fill(gpsGood ? Color(hex: "#22C55E") : Color(hex: "#EF4444"))
                                .frame(width: 8, height: 8)
                            Text(tracking.currentLocation.map { String(format: "GPS ±%.1fm", $0.accuracy) } ?? "GPS --")
                                .font(.system(size: 12, weight: .bold))
                                .foregroundColor(.white)
                        }
                        .padding(.horizontal, 12)
                        .padding(.vertical, 8)
                        .background(Color(hex: "#B30F172A"))
                        .overlay(
                            RoundedRectangle(cornerRadius: 20)
                                .stroke((gpsGood ? Color(hex: "#22C55E") : Color(hex: "#EF4444")).opacity(0.8), lineWidth: 1)
                        )
                        .cornerRadius(20)

                        Spacer()

                        // Unified right tool pill (5 icons)
                        HStack(spacing: 14) {
                            Button { camera.cycleFlash() } label: {
                                Image(systemName: camera.flashMode == .on ? "bolt.fill" : (camera.flashMode == .auto ? "bolt.badge.a.fill" : "bolt.slash.fill"))
                                    .foregroundColor(camera.flashMode == .off ? .white : Color(hex: "#FACC15"))
                            }
                            Button { showGrid.toggle() } label: {
                                Image(systemName: "grid")
                                    .foregroundColor(showGrid ? Color(hex: "#4ADE80") : .white)
                            }
                            Button { showCompassOverlay.toggle() } label: {
                                Image(systemName: "safari.fill")
                                    .foregroundColor(showCompassOverlay ? Color(hex: "#38BDF8") : .white)
                            }
                            Button { camera.flipCamera() } label: {
                                Image(systemName: "arrow.triangle.2.circlepath.camera")
                                    .foregroundColor(.white)
                            }
                            Button { withAnimation { showSettingsModal = true } } label: {
                                Image(systemName: "slider.horizontal.3")
                                    .foregroundColor(Color(hex: "#38BDF8"))
                            }
                        }
                        .font(.system(size: 16, weight: .semibold))
                        .padding(.horizontal, 14)
                        .padding(.vertical, 9)
                        .background(Color(hex: "#B30F172A"))
                        .overlay(RoundedRectangle(cornerRadius: 22).stroke(Color.white.opacity(0.18), lineWidth: 1))
                        .cornerRadius(22)
                    }
                    .padding(.horizontal, 12)
                    .padding(.top, 8)

                    // Second Centered Pill: Compass • Altitude • Ratio (w06_nk_menu.png)
                    if showCompassOverlay {
                        HStack(spacing: 10) {
                            HStack(spacing: 4) {
                                Image(systemName: "safari.fill").foregroundColor(Color(hex: "#38BDF8"))
                                Text(GeometryUtils.formatCompassDirection(tracking.headingDegrees))
                                    .foregroundColor(Color(hex: "#FACC15"))
                                    .font(.system(size: 12, weight: .bold))
                            }
                            Text("•").foregroundColor(Color(hex: "#64748B"))
                            HStack(spacing: 4) {
                                Image(systemName: "mountain.2.fill").foregroundColor(Color(hex: "#4ADE80"))
                                Text(String(format: "%.0f m", tracking.currentLocation?.altitude ?? 0))
                                    .foregroundColor(.white)
                                    .font(.system(size: 12, weight: .bold))
                            }
                            Text("•").foregroundColor(Color(hex: "#64748B"))
                            Text(watermarkSettings.aspectRatio)
                                .foregroundColor(Color(hex: "#94A3B8"))
                                .font(.system(size: 12, weight: .bold))
                        }
                        .padding(.horizontal, 14)
                        .padding(.vertical, 6)
                        .background(Color(hex: "#B30F172A"))
                        .overlay(RoundedRectangle(cornerRadius: 16).stroke(Color(hex: "#38BDF8").opacity(0.45), lineWidth: 1))
                        .cornerRadius(16)
                    }

                    // Mini-map badge top-left matching w06_nk_menu.png
                    if watermarkSettings.showSeparateStamp {
                        HStack {
                            VStack(spacing: 0) {
                                ZStack {
                                    RoundedRectangle(cornerRadius: 10)
                                        .fill(Color(hex: "#EBF2F7"))
                                        .frame(width: 96, height: 74)
                                    Image(systemName: "mappin.circle.fill")
                                        .font(.system(size: 26))
                                        .foregroundColor(Color(hex: "#EF4444"))
                                    Text("Bản đồ")
                                        .font(.system(size: 9, weight: .bold))
                                        .foregroundColor(Color(hex: "#0284C7"))
                                        .offset(y: 26)
                                }
                                Text(tracking.currentLocation.map { String(format: "%.4f, %.4f", $0.latitude, $0.longitude) } ?? "Đang định vị")
                                    .font(.system(size: 8.5, weight: .bold))
                                    .foregroundColor(.white)
                                    .padding(.vertical, 4)
                                    .frame(width: 96)
                                    .background(Color(hex: "#1E293B"))
                            }
                            .cornerRadius(10)
                            .overlay(RoundedRectangle(cornerRadius: 10).stroke(Color.white.opacity(0.5), lineWidth: 1))
                            .padding(.leading, 12)
                            Spacer()
                        }
                    }

                    Spacer()

                    if let err = camera.errorMessage {
                        Text(err).foregroundColor(.red).font(.caption).padding(.horizontal)
                    }

                    // Live Watermark Preview Card (exact match to w06_nk_menu.png)
                    if watermarkSettings.showInfo {
                        liveWatermarkPreview
                            .padding(.horizontal, 12)
                    }

                    // Zoom Pill: 1x (green circle) | 2x | 5x
                    HStack(spacing: 8) {
                        ForEach([CGFloat(1.0), 2.0, 5.0], id: \.self) { z in
                            let selected = abs(camera.zoomFactor - z) < 0.2
                            Button { camera.setZoom(z) } label: {
                                Text("\(Int(z))x")
                                    .font(.system(size: 12, weight: .bold))
                                    .foregroundColor(selected ? Color(hex: "#0F172A") : .white)
                                    .frame(width: 34, height: 30)
                                    .background(selected ? Color(hex: "#4ADE80") : Color.clear)
                                    .cornerRadius(15)
                            }
                        }
                    }
                    .padding(4)
                    .background(Color(hex: "#CC0F172A"))
                    .overlay(RoundedRectangle(cornerRadius: 20).stroke(Color.white.opacity(0.18), lineWidth: 1))
                    .cornerRadius(20)

                    // Bottom 3-Button Bar matching w06_nk_menu.png: [Đóng dấu: BẬT] [BIG WHITE SHUTTER] [Cấu hình]
                    HStack {
                        Button {
                            watermarkSettings.showInfo.toggle()
                            viewModel.repository.prefs.saveWatermarkSettings(watermarkSettings)
                        } label: {
                            VStack(spacing: 5) {
                                ZStack {
                                    Circle()
                                        .fill(watermarkSettings.showInfo ? Color(hex: "#14532D").opacity(0.75) : Color(hex: "#1E293B"))
                                        .frame(width: 48, height: 48)
                                        .overlay(Circle().stroke(watermarkSettings.showInfo ? Color(hex: "#4ADE80") : Color.gray, lineWidth: 1.5))
                                    Image(systemName: watermarkSettings.showInfo ? "checkmark.seal.fill" : "seal")
                                        .font(.system(size: 20))
                                        .foregroundColor(watermarkSettings.showInfo ? Color(hex: "#4ADE80") : .white)
                                }
                                Text(watermarkSettings.showInfo ? "Đóng dấu: BẬT" : "Đóng dấu: TẮT")
                                    .font(.system(size: 10.5, weight: .bold))
                                    .foregroundColor(watermarkSettings.showInfo ? Color(hex: "#4ADE80") : .white)
                            }
                        }
                        .frame(maxWidth: .infinity)

                        Button { camera.takePhoto() } label: {
                            ZStack {
                                Circle().strokeBorder(.white, lineWidth: 3.5).frame(width: 78, height: 78)
                                Circle().fill(.white).frame(width: 64, height: 64)
                                Image(systemName: "camera.fill")
                                    .font(.system(size: 24))
                                    .foregroundColor(Color(hex: "#0F172A"))
                            }
                        }
                        .frame(maxWidth: .infinity)

                        Button { withAnimation { showSettingsModal = true } } label: {
                            VStack(spacing: 5) {
                                ZStack {
                                    Circle()
                                        .fill(Color(hex: "#0C4A6E").opacity(0.65))
                                        .frame(width: 48, height: 48)
                                        .overlay(Circle().stroke(Color(hex: "#38BDF8"), lineWidth: 1.5))
                                    Image(systemName: "gearshape.fill")
                                        .font(.system(size: 20))
                                        .foregroundColor(Color(hex: "#38BDF8"))
                                }
                                Text("Cấu hình")
                                    .font(.system(size: 10.5, weight: .bold))
                                    .foregroundColor(Color(hex: "#38BDF8"))
                            }
                        }
                        .frame(maxWidth: .infinity)
                    }
                    .padding(.horizontal, 12)
                    .padding(.bottom, 22)
                }
            }

            // In-place Dark Modal matching w05_compass.png: CÀI ĐẶT MÁY ẢNH & ĐÓNG DẤU
            if showSettingsModal {
                Color.black.opacity(0.55).ignoresSafeArea().onTapGesture {
                    viewModel.repository.prefs.saveWatermarkSettings(watermarkSettings)
                    showSettingsModal = false
                }
                cameraSettingsModal
                    .transition(.move(edge: .bottom).combined(with: .opacity))
            }
        }
        .onAppear {
            watermarkSettings = viewModel.repository.prefs.loadWatermarkSettings()
            camera.configure()
        }
        .onDisappear { camera.stop() }
    }

    private var cameraSettingsModal: some View {
        VStack(spacing: 14) {
            HStack {
                ZStack {
                    Circle().fill(Color(hex: "#1E3A5F")).frame(width: 36, height: 36)
                    Image(systemName: "slider.horizontal.3").foregroundColor(Color(hex: "#38BDF8"))
                }
                VStack(alignment: .leading, spacing: 2) {
                    Text("CÀI ĐẶT MÁY ẢNH & ĐÓNG DẤU")
                        .font(.system(size: 14, weight: .black)).foregroundColor(.white)
                    Text("Tùy chỉnh thông tin, logo & chất lượng ảnh thực địa")
                        .font(.system(size: 10.5)).foregroundColor(Color(hex: "#94A3B8"))
                }
                Spacer()
                Button {
                    viewModel.repository.prefs.saveWatermarkSettings(watermarkSettings)
                    showSettingsModal = false
                } label: {
                    Image(systemName: "xmark").foregroundColor(Color(hex: "#CBD5E1"))
                }
            }

            // 3 Tabs: Nội dung | Logo & Tên | Ảnh & Kiểu
            HStack(spacing: 8) {
                tabPill(index: 0, title: "Nội dung")
                tabPill(index: 1, title: "Logo & Tên")
                tabPill(index: 2, title: "Ảnh & Kiểu")
            }

            ScrollView {
                VStack(spacing: 12) {
                    if settingsTab == 0 {
                        Toggle(isOn: $watermarkSettings.showInfo) {
                            VStack(alignment: .leading, spacing: 2) {
                                Text("Hiển thị khung đóng dấu lên ảnh").font(.system(size: 13, weight: .bold)).foregroundColor(.white)
                                Text("Tự động gắn tọa độ, thời gian & cán bộ vào ảnh chụp").font(.system(size: 10.5)).foregroundColor(Color(hex: "#94A3B8"))
                            }
                        }
                        .tint(Color(hex: "#4ADE80"))
                        .padding(12)
                        .background(Color(hex: "#162032"))
                        .overlay(RoundedRectangle(cornerRadius: 12).stroke(Color(hex: "#4ADE80").opacity(0.6), lineWidth: 1))
                        .cornerRadius(12)

                        Text("VỊ TRÍ KHUNG ĐÓNG DẤU")
                            .font(.system(size: 11, weight: .bold))
                            .foregroundColor(Color(hex: "#38BDF8"))
                            .frame(maxWidth: .infinity, alignment: .leading)

                        LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())], spacing: 8) {
                            ForEach(posOptions, id: \.key) { pos in
                                let sel = watermarkSettings.position == pos.key
                                Button { watermarkSettings.position = pos.key } label: {
                                    Text("\(pos.arrow) \(pos.label)")
                                        .font(.system(size: 12, weight: .bold))
                                        .foregroundColor(sel ? Color(hex: "#4ADE80") : .white)
                                        .frame(maxWidth: .infinity)
                                        .padding(.vertical, 11)
                                        .background(sel ? Color(hex: "#14532D").opacity(0.55) : Color(hex: "#1E293B"))
                                        .overlay(RoundedRectangle(cornerRadius: 10).stroke(sel ? Color(hex: "#4ADE80") : Color(hex: "#334155"), lineWidth: 1.2))
                                        .cornerRadius(10)
                                }
                            }
                        }

                        VStack(spacing: 8) {
                            darkToggle("Tên cán bộ thực hiện", isOn: $watermarkSettings.showOfficer)
                            darkToggle("Bộ phận - Đơn vị công tác", isOn: $watermarkSettings.showDepartmentUnit)
                            darkToggle("Thời gian chụp ảnh", isOn: $watermarkSettings.showTime)
                            darkToggle("Tọa độ WGS-84", isOn: $watermarkSettings.showWgs84)
                            darkToggle("Tọa độ VN-2000", isOn: $watermarkSettings.showVn2000)
                            darkToggle("Cao độ & Hướng la bàn", isOn: $watermarkSettings.showAltitude)
                            darkToggle("Tem bản đồ mini góc trên", isOn: $watermarkSettings.showSeparateStamp)
                        }
                        .padding(12)
                        .background(Color(hex: "#162032"))
                        .cornerRadius(12)
                    } else if settingsTab == 1 {
                        darkToggle("Hiển thị dòng Logo & Tên đơn vị/ứng dụng", isOn: $watermarkSettings.showLogo)
                        VStack(alignment: .leading, spacing: 8) {
                            Text("TÊN HIỂN THỊ CẠNH LOGO").font(.system(size: 10.5, weight: .bold)).foregroundColor(Color(hex: "#38BDF8"))
                            TextField("Tên ứng dụng / Đơn vị kiểm lâm", text: $watermarkSettings.customLogoText)
                                .textFieldStyle(.roundedBorder)
                            HStack(spacing: 8) {
                                Button("Mặc định: Bảo vệ rừng") { watermarkSettings.customLogoText = "Bảo vệ rừng" }
                                    .font(.caption2.bold()).padding(.horizontal, 10).padding(.vertical, 6)
                                    .background(Color(hex: "#1E293B")).foregroundColor(.white).cornerRadius(8)
                                Button("Kiểm lâm thực địa") { watermarkSettings.customLogoText = "Kiểm lâm thực địa" }
                                    .font(.caption2.bold()).padding(.horizontal, 10).padding(.vertical, 6)
                                    .background(Color(hex: "#1E293B")).foregroundColor(.white).cornerRadius(8)
                            }
                        }
                        Text("CHỌN HÌNH BIỂU TƯỢNG (LOGO)").font(.system(size: 10.5, weight: .bold)).foregroundColor(Color(hex: "#38BDF8")).frame(maxWidth: .infinity, alignment: .leading)
                        ForEach([
                            ("DEFAULT", "Logo Bảo vệ rừng", "Biểu tượng mặc định của ứng dụng"),
                            ("SHIELD", "Khiên Kiểm lâm", "Biểu tượng khiên bảo vệ màu xanh"),
                            ("PINE", "Cây thông", "Biểu tượng rừng lá kim"),
                            ("STAR", "Ngôi sao", "Biểu tượng sao vàng nền đỏ"),
                            ("NONE", "Ẩn biểu tượng", "Chỉ hiển thị dòng chữ")
                        ], id: \.0) { code, title, desc in
                            let sel = watermarkSettings.logoType == code
                            Button { watermarkSettings.logoType = code } label: {
                                HStack(spacing: 10) {
                                    Image("app_icon_forestry").resizable().scaledToFill()
                                        .frame(width: 28, height: 28).clipShape(RoundedRectangle(cornerRadius: 6))
                                        .opacity(code == "NONE" ? 0.25 : 1)
                                    VStack(alignment: .leading, spacing: 1) {
                                        Text(title).font(.system(size: 12.5, weight: .bold)).foregroundColor(.white)
                                        Text(desc).font(.system(size: 10)).foregroundColor(Color(hex: "#94A3B8"))
                                    }
                                    Spacer()
                                    Image(systemName: sel ? "checkmark.circle.fill" : "circle")
                                        .foregroundColor(sel ? Color(hex: "#4ADE80") : Color.gray)
                                }
                                .padding(10)
                                .background(sel ? Color(hex: "#14532D").opacity(0.45) : Color(hex: "#162032"))
                                .overlay(RoundedRectangle(cornerRadius: 10).stroke(sel ? Color(hex: "#4ADE80") : Color(hex: "#334155"), lineWidth: 1))
                                .cornerRadius(10)
                            }
                        }
                    } else {
                        Picker("Tỷ lệ khung hình", selection: $watermarkSettings.aspectRatio) {
                            ForEach(["9:16", "3:4", "1:1", "FULL"], id: \.self) { Text($0).tag($0) }
                        }
                        .pickerStyle(.segmented)
                        .colorScheme(.dark)
                        HStack {
                            Text("Chất lượng JPEG: \(Int(watermarkSettings.imageQuality * 100))%").foregroundColor(.white).font(.caption)
                            Slider(value: $watermarkSettings.imageQuality, in: 0.5...1.0).tint(Color(hex: "#4ADE80"))
                        }
                    }
                }
            }
            .frame(maxHeight: 380)

            Button {
                viewModel.repository.prefs.saveWatermarkSettings(watermarkSettings)
                showSettingsModal = false
            } label: {
                Label("HOÀN TẤT & ÁP DỤNG", systemImage: "checkmark")
                    .font(.system(size: 13.5, weight: .heavy))
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 13)
                    .background(Color(hex: "#52B788"))
                    .foregroundColor(Color(hex: "#0F172A"))
                    .cornerRadius(12)
            }
        }
        .padding(16)
        .background(Color(hex: "#0F172A"))
        .overlay(RoundedRectangle(cornerRadius: 20).stroke(Color(hex: "#334155"), lineWidth: 1))
        .cornerRadius(20)
        .padding(.horizontal, 14)
    }

    private func tabPill(index: Int, title: String) -> some View {
        let sel = settingsTab == index
        return Button { settingsTab = index } label: {
            Text(title)
                .font(.system(size: 12, weight: .bold))
                .frame(maxWidth: .infinity)
                .padding(.vertical, 9)
                .background(sel ? Color(hex: "#60BDF8") : Color(hex: "#162032"))
                .foregroundColor(sel ? Color(hex: "#0F172A") : .white)
                .cornerRadius(10)
        }
    }

    private func darkToggle(_ title: String, isOn: Binding<Bool>) -> some View {
        Toggle(title, isOn: isOn)
            .font(.system(size: 13, weight: .medium))
            .foregroundColor(.white)
            .tint(Color(hex: "#4ADE80"))
    }

    private var liveWatermarkPreview: some View {
        let loc = tracking.currentLocation
        let vn = loc.map { CoordinateSystemConverter.wgs84ToVn2000(lat: $0.latitude, lon: $0.longitude, cm: viewModel.vn2000CentralMeridian, zd: viewModel.vn2000ZoneDegrees) }
        return HStack(alignment: .top, spacing: 10) {
            RoundedRectangle(cornerRadius: 2)
                .fill(LinearGradient(
                    colors: [Color(hex: "#4ADE80"), Color(hex: watermarkSettings.labelColorHex), Color(hex: "#38BDF8")],
                    startPoint: .top, endPoint: .bottom
                ))
                .frame(width: 3.5)

            VStack(alignment: .leading, spacing: 3) {
                if watermarkSettings.showOfficer {
                    Text(viewModel.userSession.effectiveName().uppercased())
                        .font(.system(size: 12.5, weight: .heavy))
                        .foregroundColor(Color(hex: "#4ADE80"))
                }
                if watermarkSettings.showDepartmentUnit {
                    Text("\(viewModel.userSession.effectiveDepartment()) - \(viewModel.userSession.effectiveUnit())")
                        .font(.system(size: 10.5, weight: .semibold))
                        .foregroundColor(Color(hex: "#CBD5E1"))
                }
                if watermarkSettings.showTime {
                    HStack(spacing: 4) {
                        Image(systemName: "clock").font(.system(size: 9.5)).foregroundColor(Color(hex: "#94A3B8"))
                        Text(ReportNamingHelper.formatDisplayDateTime(Int64(Date().timeIntervalSince1970 * 1000)))
                            .font(.system(size: 10.5)).foregroundColor(Color(hex: "#F8FAFC"))
                    }
                }
                Rectangle().fill(Color(hex: "#554ADE80")).frame(height: 0.8).padding(.vertical, 2)
                if watermarkSettings.showWgs84, let loc {
                    HStack(spacing: 4) {
                        Image(systemName: "globe").font(.system(size: 10)).foregroundColor(Color(hex: "#38BDF8"))
                        Text(String(format: "%.6f°, %.6f°", loc.latitude, loc.longitude))
                            .font(.system(size: 10.5)).foregroundColor(Color(hex: "#E2E8F0"))
                    }
                }
                if watermarkSettings.showVn2000, let vn {
                    HStack(spacing: 4) {
                        Image(systemName: "number").font(.system(size: 10)).foregroundColor(Color(hex: watermarkSettings.labelColorHex))
                        Text(String(format: "x: %.2f, y: %.2f, %@", vn.x, vn.y, viewModel.vn2000Province))
                            .font(.system(size: 10.5, weight: .bold))
                            .foregroundColor(Color(hex: watermarkSettings.labelColorHex))
                    }
                }
                if let loc {
                    HStack(spacing: 10) {
                        Text(String(format: "⊕ ±%.1f m", loc.accuracy))
                        Text(String(format: "▲ %.0f m", loc.altitude))
                        Text("🧭 \(GeometryUtils.formatCompassDirection(tracking.headingDegrees))")
                    }
                    .font(.system(size: 10, weight: .bold))
                    .foregroundColor(Color(hex: watermarkSettings.labelColorHex))
                }
                if watermarkSettings.showLogo {
                    HStack(spacing: 6) {
                        Image("app_icon_forestry").resizable().scaledToFill()
                            .frame(width: 16, height: 16).clipShape(RoundedRectangle(cornerRadius: 4))
                        Text(watermarkSettings.customLogoText)
                            .font(.system(size: 10, weight: .bold))
                            .foregroundColor(Color(hex: "#E2E8F0"))
                    }
                    .padding(.top, 2)
                }
            }
            Spacer(minLength: 0)
        }
        .padding(10)
        .background(Color(hex: "#D90F172A"))
        .overlay(RoundedRectangle(cornerRadius: 12).stroke(Color(hex: "#6638BDF8"), lineWidth: 1))
        .cornerRadius(12)
    }

    private func saveCaptured(raw: UIImage) {
        let loc = tracking.currentLocation ?? GpsPoint(latitude: 12.4540, longitude: 107.6180)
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
