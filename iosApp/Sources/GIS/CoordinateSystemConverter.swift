import Foundation

struct CoordinateSystem: Identifiable, Hashable {
    let id: String
    let name: String
    let projection: String // WGS84, UTM, VN2000, EPSG
    let centralMeridian: Double
    let zoneDegrees: Int
}

struct DatumShift {
    let dx: Double
    let dy: Double
    let dz: Double
    var rx: Double = 0.0
    var ry: Double = 0.0
    var rz: Double = 0.0
    var ds: Double = 0.0
    var is7Param: Bool = false
}

struct Vn2000Metadata {
    let centralMeridian: Double
    let zoneDegrees: Int
    let datumShift: DatumShift?
}

final class CoordinateSystemConverter {
    static let shared = CoordinateSystemConverter()

    static let aWGS84 = 6378137.0
    static let fWGS84 = 1.0 / 298.257223563

    /// Chuẩn 7 tham số Bursa-Wolf BTNMT Việt Nam (khớp 1:1 Android CoordinateSystemConverter.kt)
    static let defaultShift = DatumShift(
        dx: -191.90441429,
        dy: -39.30318279,
        dz: -111.45032835,
        rx: -0.00928836 * (.pi / (180.0 * 3600.0)),
        ry: 0.01975479 * (.pi / (180.0 * 3600.0)),
        rz: -0.00427372 * (.pi / (180.0 * 3600.0)),
        ds: 0.252906278 * 1e-6,
        is7Param: true
    )

    private(set) var systems: [CoordinateSystem] = []
    private var isInitialized = false

    private init() {}

    func initialize() {
        guard !isInitialized else { return }
        var loaded: [CoordinateSystem] = [
            CoordinateSystem(id: "WGS84", name: "WGS-84 Quốc tế (Độ thập phân - Decimal)", projection: "WGS84", centralMeridian: 0.0, zoneDegrees: 0),
            CoordinateSystem(id: "WGS84_DMS", name: "WGS-84 Quốc tế (Độ Phút Giây - DMS)", projection: "WGS84", centralMeridian: 0.0, zoneDegrees: 0),
            CoordinateSystem(id: "EPSG:32648", name: "WGS-84 / UTM Zone 48N (KTT 105°E)", projection: "UTM", centralMeridian: 105.0, zoneDegrees: 6),
            CoordinateSystem(id: "EPSG:32649", name: "WGS-84 / UTM Zone 49N (KTT 111°E)", projection: "UTM", centralMeridian: 111.0, zoneDegrees: 6),
            CoordinateSystem(id: "-1001", name: "VN-2000 / UTM Zone 48N (KTT 105°E, múi 6°)", projection: "VN2000", centralMeridian: 105.0, zoneDegrees: 6),
            CoordinateSystem(id: "-1002", name: "VN-2000 / UTM Zone 49N (KTT 111°E, múi 6°)", projection: "VN2000", centralMeridian: 111.0, zoneDegrees: 6),
            CoordinateSystem(id: "-1003", name: "VN-2000 / UTM Zone 50N (KTT 117°E, múi 6°)", projection: "VN2000", centralMeridian: 117.0, zoneDegrees: 6)
        ]

        loadCrsJson(resourceName: "bvr_vn2000_crs", defaultProj: "VN2000", into: &loaded)
        loadCrsJson(resourceName: "bvr_epsg_crs", defaultProj: "EPSG", into: &loaded)

        var seen = Set<String>()
        systems = loaded.filter { seen.insert($0.id).inserted }
        isInitialized = true
    }

    private func loadCrsJson(resourceName: String, defaultProj: String, into target: inout [CoordinateSystem]) {
        guard let url = Bundle.main.url(forResource: resourceName, withExtension: "json"),
              let data = try? Data(contentsOf: url),
              let json = try? JSONSerialization.jsonObject(with: data) else {
            return
        }

        let array: [[String: Any]]
        if let dict = json as? [String: Any], let value = dict["value"] as? [[String: Any]] {
            array = value
        } else if let raw = json as? [[String: Any]] {
            array = raw
        } else {
            return
        }

        for (index, obj) in array.enumerated() {
            let epsg = obj["epsg"] as? Int ?? 0
            let name = obj["name"] as? String ?? ""
            let proj4 = obj["proj4"] as? String ?? ""
            let sysId = epsg < 0 ? "\(epsg)" : (epsg > 0 ? "EPSG:\(epsg)" : "SYS_\(index)")
            guard !name.isEmpty else { continue }

            var cm = 107.75
            var zone = 3
            if let range = proj4.range(of: #"lon_0=([0-9.]+)"#, options: .regularExpression) {
                let match = String(proj4[range]).replacingOccurrences(of: "lon_0=", with: "")
                cm = Double(match) ?? 107.75
            } else if proj4.contains("zone=48") {
                cm = 105.0; zone = 6
            } else if proj4.contains("zone=49") {
                cm = 111.0; zone = 6
            } else if proj4.contains("zone=50") {
                cm = 117.0; zone = 6
            }
            if proj4.contains("k=0.9996") || proj4.contains("zone=") {
                zone = 6
            }
            target.append(CoordinateSystem(
                id: sysId,
                name: name,
                projection: name.localizedCaseInsensitiveContains("VN-2000") ? "VN2000" : defaultProj,
                centralMeridian: cm,
                zoneDegrees: zone
            ))
        }
    }

    func getActiveSystem(id: String, cm: Double = 105.0, zd: Int = 6, province: String = "UTM Zone 48N") -> CoordinateSystem {
        if !isInitialized { initialize() }
        let cleanId = id.isEmpty ? "-1001" : id
        if let found = systems.first(where: { $0.id == cleanId || $0.id == id }) {
            return found
        }
        if let defaultUtm = systems.first(where: { $0.id == "-1001" }) {
            return defaultUtm
        }
        return CoordinateSystem(id: cleanId, name: "VN-2000 (\(province))", projection: "VN2000", centralMeridian: cm, zoneDegrees: zd)
    }

    static func vn2000ToWgs84(eX: Double, nY: Double, cm: Double, zd: Int, shift: DatumShift? = nil) -> (lat: Double, lon: Double) {
        let k0 = zd == 6 ? 0.9996 : 0.9999
        let (lLat, lLon) = inverseTransverseMercator(x: eX, y: nY, cm: cm, k0: k0, a: aWGS84, f: fWGS84)
        return applyDatumShift(lat: lLat, lon: lLon, inverse: false, shift: shift ?? defaultShift)
    }

    static func wgs84ToVn2000(lat: Double, lon: Double, cm: Double, zd: Int) -> (x: Double, y: Double) {
        let (lLat, lLon) = applyDatumShift(lat: lat, lon: lon, inverse: true, shift: defaultShift)
        let k0 = zd == 6 ? 0.9996 : 0.9999
        return transverseMercator(lat: lLat, lon: lLon, cm: cm, k0: k0, a: aWGS84, f: fWGS84)
    }

    static func wgs84ToUtm(lat: Double, lon: Double, cm: Double) -> (x: Double, y: Double) {
        transverseMercator(lat: lat, lon: lon, cm: cm, k0: 0.9996, a: aWGS84, f: fWGS84)
    }

    static func utmToWgs84(x: Double, y: Double, cm: Double) -> (lat: Double, lon: Double) {
        inverseTransverseMercator(x: x, y: y, cm: cm, k0: 0.9996, a: aWGS84, f: fWGS84)
    }

    static func toWgs84(x: Double, y: Double, system: CoordinateSystem) -> (lat: Double, lon: Double) {
        switch system.projection {
        case "WGS84": return (y, x)
        case "UTM": return utmToWgs84(x: x, y: y, cm: system.centralMeridian)
        case "VN2000": return vn2000ToWgs84(eX: x, nY: y, cm: system.centralMeridian, zd: system.zoneDegrees)
        default: return (y, x)
        }
    }

    static func fromWgs84(lat: Double, lon: Double, system: CoordinateSystem) -> (x: Double, y: Double) {
        switch system.projection {
        case "WGS84": return (lon, lat)
        case "UTM": return wgs84ToUtm(lat: lat, lon: lon, cm: system.centralMeridian)
        case "VN2000": return wgs84ToVn2000(lat: lat, lon: lon, cm: system.centralMeridian, zd: system.zoneDegrees)
        default: return (lon, lat)
        }
    }

    static func formatDecimalToDms(_ decimal: Double) -> String {
        let absV = abs(decimal)
        let d = Int(absV)
        let m = Int((absV - Double(d)) * 60.0)
        let s = max(0.0, (absV - Double(d) - Double(m) / 60.0) * 3600.0)
        let sign = decimal < 0 ? "-" : ""
        return "\(sign)\(d)°\(String(format: "%02d", m))'\(String(format: "%02d", Int(s)))\""
    }

    static func formatCoordinateDisplay(x: Double, y: Double, system: CoordinateSystem) -> String {
        if system.projection == "WGS84" {
            if system.id == "WGS84_DMS" {
                return "Lat: \(formatDecimalToDms(y)), Lon: \(formatDecimalToDms(x)) (\(system.name))"
            }
            return String(format: "Lat: %.6f, Lon: %.6f (%@)", y, x, system.name)
        }
        return String(format: "X: %.2f, Y: %.2f (%@)", x, y, system.name)
    }

    private static func applyDatumShift(lat: Double, lon: Double, inverse: Bool, shift: DatumShift) -> (Double, Double) {
        let sign = inverse ? -1.0 : 1.0
        let phi = lat * .pi / 180.0
        let lam = lon * .pi / 180.0
        let b = aWGS84 * (1.0 - fWGS84)
        let e2 = (aWGS84 * aWGS84 - b * b) / (aWGS84 * aWGS84)
        let n = aWGS84 / sqrt(1.0 - e2 * sin(phi) * sin(phi))
        let x = n * cos(phi) * cos(lam)
        let y = n * cos(phi) * sin(lam)
        let z = n * (1.0 - e2) * sin(phi)

        let dx = sign * shift.dx
        let dy = sign * shift.dy
        let dz = sign * shift.dz
        let s = 1.0 + sign * shift.ds

        let nx, ny, nz: Double
        if shift.is7Param {
            let rx = sign * shift.rx
            let ry = sign * shift.ry
            let rz = sign * shift.rz
            nx = dx + s * (x - rz * y + ry * z)
            ny = dy + s * (rz * x + y - rx * z)
            nz = dz + s * (-ry * x + rx * y + z)
        } else {
            nx = x + dx
            ny = y + dy
            nz = z + dz
        }

        let nlam = atan2(ny, nx)
        let p = sqrt(nx * nx + ny * ny)
        var nphi = atan2(nz, p * (1.0 - e2))
        for _ in 0..<10 {
            let nn = aWGS84 / sqrt(1.0 - e2 * sin(nphi) * sin(nphi))
            nphi = atan2(nz + e2 * nn * sin(nphi), p)
        }
        return (nphi * 180.0 / .pi, nlam * 180.0 / .pi)
    }

    private static func transverseMercator(lat: Double, lon: Double, cm: Double, k0: Double, a: Double, f: Double) -> (Double, Double) {
        let e2 = 2 * f - f * f
        let ep2 = e2 / (1 - e2)
        let phi = lat * .pi / 180.0
        let lam = lon * .pi / 180.0
        let lam0 = cm * .pi / 180.0

        let n = a / sqrt(1.0 - e2 * sin(phi) * sin(phi))
        let t = tan(phi) * tan(phi)
        let c = ep2 * cos(phi) * cos(phi)
        let aa = (lam - lam0) * cos(phi)

        let e4 = e2 * e2
        let e6 = e4 * e2
        let m = a * (
            (1.0 - e2 / 4.0 - 3.0 * e4 / 64.0 - 5.0 * e6 / 256.0) * phi
            - (3.0 * e2 / 8.0 + 3.0 * e4 / 32.0 + 45.0 * e6 / 1024.0) * sin(2.0 * phi)
            + (15.0 * e4 / 256.0 + 45.0 * e6 / 1024.0) * sin(4.0 * phi)
            - (35.0 * e6 / 3072.0) * sin(6.0 * phi)
        )

        let aa2 = aa * aa
        let aa3 = aa2 * aa
        let aa4 = aa3 * aa
        let aa5 = aa4 * aa
        let aa6 = aa5 * aa

        let x = 500000.0 + k0 * n * (
            aa
            + (1.0 - t + c) * aa3 / 6.0
            + (5.0 - 18.0 * t + t * t + 72.0 * c - 58.0 * ep2) * aa5 / 120.0
        )
        let y = k0 * (
            m + n * tan(phi) * (
                aa2 / 2.0
                + (5.0 - t + 9.0 * c + 4.0 * c * c) * aa4 / 24.0
                + (61.0 - 58.0 * t + t * t + 600.0 * c - 330.0 * ep2) * aa6 / 720.0
            )
        )
        return (x, y)
    }

    private static func inverseTransverseMercator(x: Double, y: Double, cm: Double, k0: Double, a: Double, f: Double) -> (Double, Double) {
        let e2 = 2 * f - f * f
        let ep2 = e2 / (1 - e2)
        let lam0 = cm * .pi / 180.0
        let xx = x - 500000.0
        let m = y / k0

        let e4 = e2 * e2
        let e6 = e4 * e2
        let mu = m / (a * (1.0 - e2 / 4.0 - 3.0 * e4 / 64.0 - 5.0 * e6 / 256.0))
        let e1 = (1.0 - sqrt(1.0 - e2)) / (1.0 + sqrt(1.0 - e2))
        let e1_2 = e1 * e1
        let e1_3 = e1_2 * e1
        let e1_4 = e1_3 * e1

        let p1 = mu
            + (3.0 * e1 / 2.0 - 27.0 * e1_3 / 32.0) * sin(2.0 * mu)
            + (21.0 * e1_2 / 16.0 - 55.0 * e1_4 / 32.0) * sin(4.0 * mu)
            + (151.0 * e1_3 / 96.0) * sin(6.0 * mu)
            + (1097.0 * e1_4 / 512.0) * sin(8.0 * mu)

        let sinP1 = sin(p1)
        let n1 = a / sqrt(1.0 - e2 * sinP1 * sinP1)
        let t1 = tan(p1) * tan(p1)
        let c1 = ep2 * cos(p1) * cos(p1)
        let r1 = a * (1.0 - e2) / pow(1.0 - e2 * sinP1 * sinP1, 1.5)
        let d = xx / (n1 * k0)

        let d2 = d * d
        let d3 = d2 * d
        let d4 = d3 * d
        let d5 = d4 * d
        let d6 = d5 * d

        let lat = p1 - (n1 * tan(p1) / r1) * (
            d2 / 2.0
            - (5.0 + 3.0 * t1 + 10.0 * c1 - 4.0 * c1 * c1 - 9.0 * ep2) * d4 / 24.0
            + (61.0 + 90.0 * t1 + 298.0 * c1 + 45.0 * t1 * t1 - 252.0 * ep2 - 3.0 * c1 * c1) * d6 / 720.0
        )
        let lon = lam0 + (
            d
            - (1.0 + 2.0 * t1 + c1) * d3 / 6.0
            + (5.0 - 2.0 * c1 + 28.0 * t1 - 3.0 * c1 * c1 + 8.0 * ep2 + 24.0 * t1 * t1) * d5 / 120.0
        ) / cos(p1)
        return (lat * 180.0 / .pi, lon * 180.0 / .pi)
    }
}
