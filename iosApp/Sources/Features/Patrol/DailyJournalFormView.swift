import SwiftUI

struct DailyJournalFormView: View {
    @EnvironmentObject private var viewModel: MainViewModel
    @ObservedObject private var tracking = LocationTrackingService.shared
    @Environment(\.dismiss) private var dismiss

    @State private var dateStr = ReportNamingHelper.formatDayKey(Int64(Date().timeIntervalSince1970 * 1000))
    @State private var patrolTeam = ""
    @State private var patrolRoute = ""
    @State private var compartment = ""
    @State private var weather = ""
    @State private var fireRiskLevel = "Cấp II"
    @State private var content = ""
    @State private var workVolume = ""
    @State private var notes = ""

    var body: some View {
        Form {
            Section("Thông tin ngày tuần tra") {
                TextField("Ngày (YYYY-MM-DD)", text: $dateStr)
                TextField("Thành phần đoàn tuần tra", text: $patrolTeam)
                TextField("Tuyến tuần tra", text: $patrolRoute)
                TextField("Tiểu khu / Khoảnh", text: $compartment)
                HStack {
                    TextField("Thời tiết", text: $weather)
                    Button("Tự động") {
                        if let loc = tracking.currentLocation {
                            Task { weather = await WeatherHelper.fetchCurrentWeather(lat: loc.latitude, lon: loc.longitude) }
                        }
                    }
                    .font(.caption.bold())
                }
                Picker("Cấp dự báo cháy rừng", selection: $fireRiskLevel) {
                    ForEach(["Cấp I", "Cấp II", "Cấp III", "Cấp IV", "Cấp V"], id: \.self) { Text($0).tag($0) }
                }
            }
            Section("Nội dung thực hiện") {
                TextField("Nội dung tuần tra", text: $content, axis: .vertical)
                TextField("Khối lượng công việc", text: $workVolume)
                TextField("Ghi chú", text: $notes, axis: .vertical)
            }
        }
        .navigationTitle("Nhật ký hằng ngày")
        .toolbar {
            ToolbarItem(placement: .cancellationAction) { Button("Hủy") { dismiss() } }
            ToolbarItem(placement: .confirmationAction) {
                Button("Lưu") {
                    let entity = DailyJournalEntity(
                        id: nil,
                        dateStr: dateStr,
                        content: content,
                        notes: notes,
                        userEmail: viewModel.userSession.email,
                        weather: weather,
                        patrolTeam: patrolTeam,
                        patrolCompartment: compartment,
                        patrolRoute: patrolRoute,
                        fireRiskLevel: fireRiskLevel,
                        compartment: compartment,
                        workVolume: workVolume
                    )
                    viewModel.saveDailyJournal(entity)
                    dismiss()
                }
            }
        }
    }
}
