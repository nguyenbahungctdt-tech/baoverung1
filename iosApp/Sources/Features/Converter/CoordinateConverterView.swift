import SwiftUI

struct CoordinateConverterView: View {
    @Environment(\.dismiss) private var dismiss
    @State private var selectedSystem: CoordinateSystem = CoordinateSystemConverter.shared.getActiveSystem(id: "-1001")
    @State private var showPicker = false
    @State private var wgsLat = "11.940400"
    @State private var wgsLon = "108.437800"
    @State private var vnX = ""
    @State private var vnY = ""
    @State private var dmsOutput = ""

    var body: some View {
        Form {
            Section("Hệ tọa độ đích (VN-2000 / UTM / EPSG)") {
                Button {
                    showPicker = true
                } label: {
                    HStack {
                        VStack(alignment: .leading) {
                            Text(selectedSystem.name).foregroundColor(.primary)
                            Text(String(format: "KTT: %.2f° • Múi: %d°", selectedSystem.centralMeridian, selectedSystem.zoneDegrees))
                                .font(.caption).foregroundColor(.secondary)
                        }
                        Spacer()
                        Image(systemName: "chevron.right").foregroundColor(.secondary)
                    }
                }
            }

            Section("WGS-84 (Độ thập phân)") {
                TextField("Vĩ độ (Lat)", text: $wgsLat).keyboardType(.decimalPad)
                TextField("Kinh độ (Lon)", text: $wgsLon).keyboardType(.decimalPad)
                Button("Chuyển WGS-84 → \(selectedSystem.projection)") {
                    guard let lat = Double(wgsLat.replacingOccurrences(of: ",", with: ".")),
                          let lon = Double(wgsLon.replacingOccurrences(of: ",", with: ".")) else { return }
                    let out = CoordinateSystemConverter.fromWgs84(lat: lat, lon: lon, system: selectedSystem)
                    vnX = String(format: "%.3f", out.x)
                    vnY = String(format: "%.3f", out.y)
                    dmsOutput = "Lat: \(CoordinateSystemConverter.formatDecimalToDms(lat)) | Lon: \(CoordinateSystemConverter.formatDecimalToDms(lon))"
                }
            }

            Section("Tọa độ phẳng (X / Y)") {
                TextField("X (Easting / Kinh tuyến)", text: $vnX).keyboardType(.decimalPad)
                TextField("Y (Northing / Xích đạo)", text: $vnY).keyboardType(.decimalPad)
                Button("Chuyển \(selectedSystem.projection) → WGS-84") {
                    guard let x = Double(vnX.replacingOccurrences(of: ",", with: ".")),
                          let y = Double(vnY.replacingOccurrences(of: ",", with: ".")) else { return }
                    let out = CoordinateSystemConverter.toWgs84(x: x, y: y, system: selectedSystem)
                    wgsLat = String(format: "%.6f", out.lat)
                    wgsLon = String(format: "%.6f", out.lon)
                    dmsOutput = "Lat: \(CoordinateSystemConverter.formatDecimalToDms(out.lat)) | Lon: \(CoordinateSystemConverter.formatDecimalToDms(out.lon))"
                }
            }

            if !dmsOutput.isEmpty {
                Section("Độ - Phút - Giây (DMS)") {
                    Text(dmsOutput).font(.caption.monospaced())
                }
            }
        }
        .navigationTitle("Chuyển đổi tọa độ")
        .toolbar {
            ToolbarItem(placement: .cancellationAction) { Button("Đóng") { dismiss() } }
        }
        .sheet(isPresented: $showPicker) {
            CoordinateSystemSelectorView(selected: $selectedSystem)
        }
    }
}
