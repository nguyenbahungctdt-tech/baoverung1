import SwiftUI

struct WaypointsAndTracksView: View {
    @EnvironmentObject private var viewModel: MainViewModel
    let onOpenPatrolForm: () -> Void
    let onOpenDailyJournal: () -> Void
    let onOpenFloraFauna: () -> Void
    let onOpenNaturalImpact: () -> Void
    var onReturnToMap: (() -> Void)? = nil

    enum DataSection: String, CaseIterable {
        case waypoints = "Điểm mốc"
        case tracks = "Tracklog"
        case patrols = "Biên bản"
        case journals = "Nhật ký"
        case flora = "ĐTV"
        case impacts = "Tác động"

        var icon: String {
            switch self {
            case .waypoints: return "mappin.circle.fill"
            case .tracks: return "point.topleft.down.curvedto.point.bottomright.up"
            case .patrols: return "exclamationmark.triangle.fill"
            case .journals: return "book.fill"
            case .flora: return "leaf.fill"
            case .impacts: return "flame.fill"
            }
        }

        var tint: Color {
            switch self {
            case .waypoints: return Color(hex: "#1976D2")
            case .tracks: return Color(hex: "#FF9800")
            case .patrols: return Color(hex: "#D32F2F")
            case .journals: return Color(hex: "#2E7D32")
            case .flora: return Color(hex: "#388E3C")
            case .impacts: return Color(hex: "#E64A19")
            }
        }
    }

    @State private var selectedSection: DataSection = .waypoints

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 8) {
                        ForEach(DataSection.allCases, id: \.self) { sec in
                            let selected = selectedSection == sec
                            Button { selectedSection = sec } label: {
                                HStack(spacing: 5) {
                                    Image(systemName: sec.icon).font(.system(size: 11))
                                    Text(sec.rawValue).font(.system(size: 11.5, weight: .bold))
                                }
                                .padding(.horizontal, 12)
                                .padding(.vertical, 7)
                                .background(selected ? sec.tint : Color(.secondarySystemGroupedBackground))
                                .foregroundColor(selected ? .white : .primary)
                                .cornerRadius(16)
                            }
                        }
                    }
                    .padding(.horizontal, 12)
                    .padding(.vertical, 8)
                }

                contentList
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
                        Image(systemName: "plus.circle.fill").foregroundColor(AppColors.forestGreenMain)
                    }
                }
            }
        }
    }

    @ViewBuilder
    private var contentList: some View {
        switch selectedSection {
        case .waypoints:
            if viewModel.waypoints.isEmpty {
                EmptyDataTabGuide(icon: "mappin.and.ellipse", title: "CHƯA CÓ ĐIỂM MỐC", guideText: "Nhấn '+' trên bản đồ hoặc chụp ảnh hiện trường để ghi nhận điểm mốc.", onAction: onReturnToMap)
                Spacer()
            } else {
                List(viewModel.waypoints) { wp in
                    rowCard(icon: wp.photoPath == nil ? "mappin.circle.fill" : "camera.fill", tint: Color(hex: "#1976D2"), title: wp.title,
                            subtitle: String(format: "WGS84: %.5f, %.5f | X=%.1f Y=%.1f", wp.latitude, wp.longitude, wp.vn2000X, wp.vn2000Y),
                            extra: wp.description, synced: wp.isSynced)
                }
            }
        case .tracks:
            if viewModel.trackLogs.isEmpty {
                EmptyDataTabGuide(icon: "point.topleft.down.curvedto.point.bottomright.up", title: "CHƯA CÓ TRACKLOG", guideText: "Bật nút ghi vết màu cam trên màn hình bản đồ để lưu tuyến tuần tra.", onAction: onReturnToMap)
                Spacer()
            } else {
                List(viewModel.trackLogs) { trk in
                    rowCard(icon: "point.topleft.down.curvedto.point.bottomright.up", tint: Color(hex: "#FF9800"), title: trk.title,
                            subtitle: String(format: "Chiều dài: %.1f m • %@", trk.totalDistanceMeters, ReportNamingHelper.formatDisplayDateTime(trk.startTimeUtc)),
                            extra: "", synced: trk.isSynced)
                }
            }
        case .patrols:
            if viewModel.patrolLogs.isEmpty {
                EmptyDataTabGuide(icon: "exclamationmark.triangle.fill", title: "CHƯA CÓ BIÊN BẢN SỰ VỤ", guideText: "Nhấn '+' để lập biên bản ghi nhận vụ việc vi phạm lâm nghiệp / đất đai.", onAction: onReturnToMap)
                Spacer()
            } else {
                List(viewModel.patrolLogs) { p in
                    rowCard(icon: "exclamationmark.triangle.fill", tint: Color(hex: "#D32F2F"), title: p.incidentType,
                            subtitle: "\(p.violationField) • \(ReportNamingHelper.formatDisplayDateTime(p.discoveryTimeUtc))",
                            extra: p.onSiteRecordings, synced: p.isSynced)
                }
            }
        case .journals:
            if viewModel.dailyJournals.isEmpty {
                EmptyDataTabGuide(icon: "book.fill", title: "CHƯA CÓ NHẬT KÝ TUẦN TRA", guideText: "Ghi chép tình hình thời tiết, tuyến đi và cấp dự báo cháy rừng hằng ngày.", onAction: onReturnToMap)
                Spacer()
            } else {
                List(viewModel.dailyJournals) { j in
                    rowCard(icon: "book.fill", tint: Color(hex: "#2E7D32"), title: "Nhật ký ngày \(j.dateStr)",
                            subtitle: "Cấp cháy: \(j.fireRiskLevel) • \(j.weather)",
                            extra: j.content, synced: j.isSynced)
                }
            }
        case .flora:
            if viewModel.floraFaunaLogs.isEmpty {
                EmptyDataTabGuide(icon: "leaf.fill", title: "CHƯA CÓ GHI NHẬN ĐỘNG THỰC VẬT", guideText: "Tạo phiếu điều tra loài theo nhóm IA/IB/IIA/IIB và sách đỏ IUCN.", onAction: onReturnToMap)
                Spacer()
            } else {
                List(viewModel.floraFaunaLogs) { f in
                    rowCard(icon: "leaf.fill", tint: Color(hex: "#388E3C"), title: f.vietnameseName.isEmpty ? "Ghi nhận ĐTV" : f.vietnameseName,
                            subtitle: "\(f.scientificName) • Nhóm \(f.protectionGroup) • \(f.iucnStatus)",
                            extra: f.habitatType, synced: f.isSynced)
                }
            }
        case .impacts:
            if viewModel.naturalImpactLogs.isEmpty {
                EmptyDataTabGuide(icon: "flame.fill", title: "CHƯA CÓ GHI NHẬN TÁC ĐỘNG THIÊN NHIÊN", guideText: "Ghi nhận cháy rừng, sạt lở, bão lũ, sâu bệnh hại và diện tích thiệt hại.", onAction: onReturnToMap)
                Spacer()
            } else {
                List(viewModel.naturalImpactLogs) { imp in
                    rowCard(icon: "flame.fill", tint: Color(hex: "#E64A19"), title: imp.impactType.isEmpty ? imp.cause : imp.impactType,
                            subtitle: String(format: "Thiệt hại: %.2f ha", imp.affectedAreaHa),
                            extra: imp.resourceDamage, synced: imp.isSynced)
                }
            }
        }
    }

    private func rowCard(icon: String, tint: Color, title: String, subtitle: String, extra: String, synced: Bool) -> some View {
        HStack(spacing: 12) {
            ZStack {
                Circle().fill(tint.opacity(0.14)).frame(width: 36, height: 36)
                Image(systemName: icon).foregroundColor(tint).font(.system(size: 15))
            }
            VStack(alignment: .leading, spacing: 3) {
                HStack {
                    Text(title).font(.system(size: 14, weight: .bold))
                    Spacer()
                    if synced {
                        Image(systemName: "checkmark.icloud.fill").font(.caption).foregroundColor(Color(hex: "#66BB6A"))
                    }
                }
                Text(subtitle).font(.caption2).foregroundColor(.secondary)
                if !extra.isEmpty {
                    Text(extra).font(.caption).lineLimit(1)
                }
            }
        }
        .padding(.vertical, 3)
    }
}
