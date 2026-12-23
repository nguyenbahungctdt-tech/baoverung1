import SwiftUI

struct WaypointsAndTracksView: View {
    @EnvironmentObject private var viewModel: MainViewModel
    let onOpenPatrolForm: () -> Void
    let onOpenDailyJournal: () -> Void
    let onOpenFloraFauna: () -> Void
    let onOpenNaturalImpact: () -> Void

    enum DataSection: String, CaseIterable {
        case waypoints = "Điểm mốc"
        case tracks = "Tracklog"
        case patrols = "Biên bản"
        case journals = "Nhật ký"
        case flora = "ĐTV"
        case impacts = "Tác động"
    }

    @State private var selectedSection: DataSection = .waypoints

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 8) {
                        ForEach(DataSection.allCases, id: \.self) { sec in
                            Button {
                                selectedSection = sec
                            } label: {
                                Text(sec.rawValue)
                                    .font(.caption.bold())
                                    .padding(.horizontal, 12)
                                    .padding(.vertical, 7)
                                    .background(selectedSection == sec ? AppColors.forestGreenMain : Color.gray.opacity(0.18))
                                    .foregroundColor(selectedSection == sec ? .white : .primary)
                                    .cornerRadius(16)
                            }
                        }
                    }
                    .padding(.horizontal, 12)
                    .padding(.vertical, 8)
                }

                List {
                    switch selectedSection {
                    case .waypoints:
                        ForEach(viewModel.waypoints) { wp in
                            VStack(alignment: .leading, spacing: 4) {
                                HStack {
                                    Text(wp.title).font(.headline)
                                    Spacer()
                                    if wp.isSynced {
                                        Image(systemName: "checkmark.icloud.fill").foregroundColor(AppColors.forestGreenMain)
                                    }
                                }
                                Text(String(format: "WGS84: %.5f, %.5f | VN2000: X=%.1f, Y=%.1f", wp.latitude, wp.longitude, wp.vn2000X, wp.vn2000Y))
                                    .font(.caption2).foregroundColor(.secondary)
                                if !wp.description.isEmpty {
                                    Text(wp.description).font(.caption)
                                }
                            }
                        }
                    case .tracks:
                        ForEach(viewModel.trackLogs) { trk in
                            VStack(alignment: .leading, spacing: 4) {
                                Text(trk.title).font(.headline)
                                Text(String(format: "Chiều dài: %.1f m • %@", trk.totalDistanceMeters, ReportNamingHelper.formatDisplayDateTime(trk.startTimeUtc)))
                                    .font(.caption).foregroundColor(.secondary)
                            }
                        }
                    case .patrols:
                        ForEach(viewModel.patrolLogs) { p in
                            VStack(alignment: .leading, spacing: 4) {
                                Text(p.incidentType).font(.headline)
                                Text("Lĩnh vực: \(p.violationField) • \(ReportNamingHelper.formatDisplayDateTime(p.discoveryTimeUtc))")
                                    .font(.caption).foregroundColor(.secondary)
                            }
                        }
                    case .journals:
                        ForEach(viewModel.dailyJournals) { j in
                            VStack(alignment: .leading, spacing: 4) {
                                Text("Nhật ký ngày \(j.dateStr)").font(.headline)
                                Text(j.content).font(.caption).lineLimit(2)
                            }
                        }
                    case .flora:
                        ForEach(viewModel.floraFaunaLogs) { f in
                            VStack(alignment: .leading, spacing: 4) {
                                Text(f.vietnameseName.isEmpty ? "Ghi nhận ĐTV" : f.vietnameseName).font(.headline)
                                Text("\(f.scientificName) • Nhóm: \(f.protectionGroup) • IUCN: \(f.iucnStatus)")
                                    .font(.caption).foregroundColor(.secondary)
                            }
                        }
                    case .impacts:
                        ForEach(viewModel.naturalImpactLogs) { imp in
                            VStack(alignment: .leading, spacing: 4) {
                                Text(imp.impactType.isEmpty ? imp.cause : imp.impactType).font(.headline)
                                Text(String(format: "Thiệt hại: %.2f ha", imp.affectedAreaHa))
                                    .font(.caption).foregroundColor(.secondary)
                            }
                        }
                    }
                }
            }
            .navigationTitle("Dữ liệu tuần tra")
            .toolbar {
                ToolbarItem(placement: .primaryAction) {
                    Menu {
                        Button("Thêm điểm mốc") { viewModel.showAddWaypointSheet = true }
                        Button("Lập biên bản sự vụ", action: onOpenPatrolForm)
                        Button("Ghi nhật ký ngày", action: onOpenDailyJournal)
                        Button("Điều tra ĐTV", action: onOpenFloraFauna)
                        Button("Tác động thiên nhiên", action: onOpenNaturalImpact)
                        Divider()
                        Button("Đồng bộ lên Firebase") { viewModel.syncAllPending() }
                    } label: {
                        Image(systemName: "plus.circle.fill")
                    }
                }
            }
        }
    }
}
