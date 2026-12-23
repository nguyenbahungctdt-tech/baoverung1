import SwiftUI
import AVFoundation
import Photos

final class CameraController: NSObject, ObservableObject, AVCapturePhotoCaptureDelegate {
    let session = AVCaptureSession()
    private let output = AVCapturePhotoOutput()
    @Published var capturedImage: UIImage?
    @Published var errorMessage: String?

    func configure() {
        AVCaptureDevice.requestAccess(for: .video) { granted in
            guard granted else {
                DispatchQueue.main.async { self.errorMessage = "Vui lòng cấp quyền Camera trong Cài đặt." }
                return
            }
            DispatchQueue.global(qos: .userInitiated).async {
                self.session.beginConfiguration()
                self.session.sessionPreset = .photo
                if let device = AVCaptureDevice.default(.builtInWideAngleCamera, for: .video, position: .back),
                   let input = try? AVCaptureDeviceInput(device: device),
                   self.session.canAddInput(input) {
                    self.session.addInput(input)
                }
                if self.session.canAddOutput(self.output) {
                    self.session.addOutput(self.output)
                }
                self.session.commitConfiguration()
                self.session.startRunning()
            }
        }
    }

    func stop() {
        DispatchQueue.global(qos: .userInitiated).async {
            if self.session.isRunning { self.session.stopRunning() }
        }
    }

    func takePhoto() {
        let settings = AVCapturePhotoSettings()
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

struct CameraCaptureView: View {
    @EnvironmentObject private var viewModel: MainViewModel
    @ObservedObject private var tracking = LocationTrackingService.shared
    @StateObject private var camera = CameraController()
    @Environment(\.dismiss) private var dismiss

    @State private var noteTitle = ""
    @State private var saveStatus: String?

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
                        Button("Lưu & Đóng dấu") {
                            saveCaptured(raw: img)
                        }
                        .buttonStyle(.borderedProminent)
                        .tint(AppColors.forestGreenMain)
                    }
                    .padding(.bottom, 24)
                }
            } else {
                CameraPreviewView(session: camera.session)
                    .ignoresSafeArea()
                VStack {
                    HStack {
                        Button {
                            camera.stop()
                            dismiss()
                        } label: {
                            Image(systemName: "xmark.circle.fill")
                                .font(.title)
                                .foregroundColor(.white)
                        }
                        Spacer()
                        if let loc = tracking.currentLocation {
                            Text(String(format: "%.5f, %.5f (±%.0fm)", loc.latitude, loc.longitude, loc.accuracy))
                                .font(.caption.bold())
                                .padding(.horizontal, 10)
                                .padding(.vertical, 4)
                                .background(Color.black.opacity(0.6))
                                .foregroundColor(.yellow)
                                .cornerRadius(8)
                        }
                    }
                    .padding()
                    Spacer()
                    if let err = camera.errorMessage {
                        Text(err).foregroundColor(.red).padding()
                    }
                    Button {
                        camera.takePhoto()
                    } label: {
                        Circle()
                            .strokeBorder(.white, lineWidth: 5)
                            .background(Circle().fill(AppColors.forestGreenMain))
                            .frame(width: 74, height: 74)
                    }
                    .padding(.bottom, 30)
                }
            }
        }
        .onAppear { camera.configure() }
        .onDisappear { camera.stop() }
    }

    private func saveCaptured(raw: UIImage) {
        let loc = tracking.currentLocation ?? GpsPoint(latitude: 11.9404, longitude: 108.4378)
        let settings = viewModel.repository.prefs.loadWatermarkSettings()
        let watermarked = WatermarkHelper.applyWatermark(
            to: raw,
            settings: settings,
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
            quality: settings.imageQuality,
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
