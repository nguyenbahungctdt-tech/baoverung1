import Foundation
import Combine
import Network

struct NtripConfig: Codable, Equatable {
    var enableDgps: Bool = false
    var host: String = ""
    var port: Int = 2101
    var mountPoint: String = ""
    var username: String = ""
    var password: String = ""
}

enum NtripStatus: String {
    case disconnected = "Ngắt kết nối"
    case connecting = "Đang kết nối..."
    case connected = "Đã kết nối"
    case error = "Lỗi kết nối"
}

struct DgpsPositionSolution {
    var latitude: Double
    var longitude: Double
    var altitude: Double
    var accuracyMeters: Double
    var mode: String // "SPP", "DGPS", "IOS_NATIVE"
    var ageSeconds: Double
}

/// Bộ lọc Kalman 2D cho tọa độ GPS dưới tán rừng (tương đương ForestryCanopyFilter.kt)
final class ForestryCanopyFilter {
    private var lat: Double = .nan
    private var lon: Double = .nan
    private var varianceM2: Double = 0.0
    private var lastTimeMs: Int64 = 0

    func reset() {
        lat = .nan
        lon = .nan
        varianceM2 = 0.0
        lastTimeMs = 0
    }

    func process(latitude: Double, longitude: Double, accuracy: Float, timeMs: Int64) -> (lat: Double, lon: Double, accuracy: Float) {
        let clampedAcc = max(Double(accuracy), 1.0)
        if lat.isNaN || lon.isNaN || lastTimeMs == 0 {
            lat = latitude
            lon = longitude
            varianceM2 = clampedAcc * clampedAcc
            lastTimeMs = timeMs
            return (lat, lon, Float(sqrt(varianceM2)))
        }

        let dtSec = max(Double(timeMs - lastTimeMs) / 1000.0, 0.1)
        let qMetersPerSec = 1.5 // vận tốc đi bộ tuần tra dưới tán rừng
        varianceM2 += dtSec * qMetersPerSec * qMetersPerSec

        let rVar = clampedAcc * clampedAcc
        let kGain = varianceM2 / (varianceM2 + rVar)
        lat += kGain * (latitude - lat)
        lon += kGain * (longitude - lon)
        varianceM2 *= (1.0 - kGain)
        lastTimeMs = timeMs
        return (lat, lon, Float(sqrt(max(varianceM2, 0.5))))
    }
}

final class PhaseSmoothedDgpsEngine {
    func statusMessage() -> String {
        "iOS sử dụng định vị hợp nhất CoreLocation (không hỗ trợ GNSS carrier phase thô)."
    }
}

/// Stub cho GnssRawCollector.kt (Apple CoreLocation không cung cấp dữ liệu GnssMeasurement)
final class GnssRawCollectorStub {
    let isSupportedOnPlatform = false
    let unavailableReason = "Apple CoreLocation không mở dữ liệu GNSS raw / pseudorange."
}

final class Rtcm3Decoder {
    private(set) var receivedBytesCount: Int = 0
    private(set) var framesDetected: Int = 0

    func feed(_ data: Data) {
        receivedBytesCount += data.count
        for byte in data where byte == 0xD3 {
            framesDetected += 1
        }
    }
}

final class NtripClient: ObservableObject {
    @Published private(set) var status: NtripStatus = .disconnected
    @Published private(set) var statusDetail: String = "Chưa kết nối"
    @Published private(set) var bytesReceived: Int = 0

    private var connection: NWConnection?
    private let decoder = Rtcm3Decoder()

    func connect(config: NtripConfig) {
        disconnect()
        guard let port = NWEndpoint.Port(rawValue: UInt16(clamping: config.port)),
              !config.host.trimmingCharacters(in: .whitespaces).isEmpty else {
            status = .error
            statusDetail = "Địa chỉ máy chủ hoặc cổng không hợp lệ"
            return
        }

        status = .connecting
        statusDetail = "Đang kết nối \(config.host):\(config.port)..."
        let conn = NWConnection(host: NWEndpoint.Host(config.host), port: port, using: .tcp)
        connection = conn

        conn.stateUpdateHandler = { [weak self] state in
            DispatchQueue.main.async {
                guard let self else { return }
                switch state {
                case .ready:
                    self.status = .connected
                    self.statusDetail = "Đã kết nối mountpoint /\(config.mountPoint)"
                    self.sendHttpRequest(config: config)
                    self.receiveLoop()
                case .failed(let error):
                    self.status = .error
                    self.statusDetail = error.localizedDescription
                case .cancelled:
                    self.status = .disconnected
                    self.statusDetail = "Đã ngắt kết nối"
                default:
                    break
                }
            }
        }
        conn.start(queue: .global(qos: .utility))
    }

    private func sendHttpRequest(config: NtripConfig) {
        let authRaw = "\(config.username):\(config.password)"
        let authBase64 = Data(authRaw.utf8).base64EncodedString()
        let req = [
            "GET /\(config.mountPoint) HTTP/1.0",
            "User-Agent: NTRIP BaoVeRung-iOS/1.22",
            "Authorization: Basic \(authBase64)",
            "Connection: close",
            "", ""
        ].joined(separator: "\r\n")
        connection?.send(content: req.data(using: .utf8), completion: .contentProcessed({ _ in }))
    }

    private func receiveLoop() {
        connection?.receive(minimumIncompleteLength: 1, maximumLength: 4096) { [weak self] data, _, isComplete, error in
            guard let self else { return }
            if let data, !data.isEmpty {
                self.decoder.feed(data)
                DispatchQueue.main.async {
                    self.bytesReceived = self.decoder.receivedBytesCount
                }
            }
            if isComplete || error != nil {
                DispatchQueue.main.async {
                    if self.status == .connected {
                        self.status = .disconnected
                        self.statusDetail = "Máy chủ đã đóng kết nối"
                    }
                }
                return
            }
            self.receiveLoop()
        }
    }

    func disconnect() {
        connection?.cancel()
        connection = nil
        status = .disconnected
        statusDetail = "Đã ngắt kết nối"
    }
}
