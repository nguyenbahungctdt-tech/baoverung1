import SwiftUI

struct LocationSummaryBanner: View {
    let location: GpsPoint?
    let centralMeridian: Double
    let zoneDegrees: Int

    var body: some View {
        Section("Vị trí hiện trường") {
            if let loc = location {
                let vn = CoordinateSystemConverter.wgs84ToVn2000(lat: loc.latitude, lon: loc.longitude, cm: centralMeridian, zd: zoneDegrees)
                Text(String(format: "WGS-84: %.6f, %.6f", loc.latitude, loc.longitude))
                    .font(.caption)
                Text(String(format: "VN-2000: X=%.2f, Y=%.2f", vn.x, vn.y))
                    .font(.caption.bold())
                    .foregroundColor(AppColors.forestGreenMain)
            } else {
                Text("Chưa có tín hiệu GPS — sẽ dùng tọa độ mặc định khi lưu.")
                    .font(.caption)
                    .foregroundColor(.orange)
            }
        }
    }
}
