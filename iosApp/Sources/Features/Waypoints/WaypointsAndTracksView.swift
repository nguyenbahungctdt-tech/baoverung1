import SwiftUI

/// Dựng lại 1:1 theo ảnh chụp thực tế từ Samsung SM_S711B (10_data_tab.png)
struct WaypointsAndTracksView: View {
    @EnvironmentObject private var viewModel: MainViewModel
    let onOpenPatrolForm: () -> Void
    let onOpenDailyJournal: () -> Void
    let onOpenFloraFauna: () -> Void
    let onOpenNaturalImpact: () -> Void
    var onReturnToMap: (() -> Void)? = nil

    enum DataSection: String, CaseIterable {
        case byDate = "THEO NGÀY"
        case photos = "HÌNH ẢNH"
        case waypoints = "ĐIỂM"
        case tracks = "TRACKLOG"
        case patrols = "SỰ VỤ"
        case journals = "NHẬT KÝ"
        case flora = "ĐTV"
        case impacts = "TÁC ĐỘNG"

        var icon: String {
            switch self {
            case .byDate: return "calendar"
            case .photos: return "camera.fill"
            case .waypoints: return "mappin.circle.fill"
            case .tracks: return "figure.walk"
            case .patrols: return "exclamationmark.triangle.fill"
            case .journals: return "book.fill"
            case .flora: return "leaf.fill"
            case .impacts: return "flame.fill"
            }
        }
    }

    @State private var selectedSection: DataSection = .byDate
    @State private var expandedDates = Set<String>()
    @State private var mailAttachments: [URL] = []
    @State private var mailSubject = ""
    @State private var showMail = false
    @State private var pendingDeleteDay: String?

    private var totalCount: Int {
        viewModel.waypoints.count + viewModel.trackLogs.count + viewModel.patrolLogs.count
            + viewModel.dailyJournals.count + viewModel.floraFaunaLogs.count + viewModel.naturalImpactLogs.count
    }

    private var groupedByDate: [(dayKey: String, displayDate: String, items: [String])] {
        var map: [String: [String]] = [:]
        let df = DateFormatter()
        df.dateFormat = "dd/MM/yyyy"
        func add(ts: Int64, label: String) {
            let key = ReportNamingHelper.formatDayKey(ts)
            map[key, default: []].append(label)
        }
        viewModel.waypoints.forEach { add(ts: $0.timestampUtc, label: "Điểm: \($0.title)") }
        viewModel.trackLogs.forEach { add(ts: $0.startTimeUtc, label: String(format: "Tracklog: %@ (%.0fm)", $0.title, $0.totalDistanceMeters)) }
        viewModel.patrolLogs.forEach { add(ts: $0.discoveryTimeUtc, label: "Sự vụ: \($0.incidentType)") }
        viewModel.dailyJournals.forEach { add(ts: $0.timestampUtc, label: "Nhật ký: \($0.dateStr)") }
        viewModel.floraFaunaLogs.forEach { add(ts: $0.timestampUtc, label: "ĐTV: \($0.vietnameseName)") }
        viewModel.naturalImpactLogs.forEach { add(ts: $0.timestampUtc, label: "Tác động: \($0.impactType)") }

        return map.keys.sorted(by: >).map { key in
            let parts = key.split(separator: "-")
            let display = parts.count == 3 ? "\(parts[2])/\(parts[1])/\(parts[0])" : key
            return (key, display, map[key] ?? [])
        }
    }

    var body: some View {
        VStack(spacing: 0) {
            // Dark #0F172A Top Header matching 10_data_tab.png
            VStack(spacing: 10) {
                HStack(spacing: 10) {
                    Button { onReturnToMap?() } label: {
                        Image(systemName: "arrow.left")
                            .font(.system(size: 18, weight: .bold))
                            .foregroundColor(.white)
                    }
                    VStack(alignment: .leading, spacing: 2) {
                        Text("QUẢN LÝ DỮ LIỆU THỰC ĐỊA")
                            .font(.system(size: 15.5, weight: .black))
                            .foregroundColor(.white)
                        Text("\(totalCount) đối tượng đã lưu • Chạm để xem hoặc bật/tắt")
                            .font(.system(size: 11))
                            .foregroundColor(Color(hex: "#94A3B8"))
                    }
                    Spacer()
                    Menu {
                        Button("Thêm điểm mốc") { viewModel.showAddWaypointSheet = true }
                        Button("Lập biên bản sự vụ", action: onOpenPatrolForm)
                        Button("Ghi nhật ký ngày", action: onOpenDailyJournal)
                        Button("Điều tra ĐTV", action: onOpenFloraFauna)
                        Button("Tác động thiên nhiên", action: onOpenNaturalImpact)
                        Divider()
                        Button("Đồng bộ lên Firebase") { viewModel.syncAllPending() }
                    } label: {
                        Image(systemName: "gearshape.fill")
                            .font(.system(size: 20))
                            .foregroundColor(Color(hex: "#52B788"))
                    }
                }
                .padding(.horizontal, 14)

                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 8) {
                        ForEach(DataSection.allCases, id: \.self) { sec in
                            let selected = selectedSection == sec
                            Button { selectedSection = sec } label: {
                                HStack(spacing: 5) {
                                    Image(systemName: sec.icon).font(.system(size: 11))
                                    Text(sec.rawValue).font(.system(size: 11, weight: .bold))
                                }
                                .padding(.horizontal, 12)
                                .padding(.vertical, 8)
                                .background(selected ? Color(hex: "#52B788") : Color(hex: "#1E293B"))
                                .foregroundColor(.white)
                                .cornerRadius(12)
                            }
                        }
                    }
                    .padding(.horizontal, 14)
                }
            }
            .padding(.top, 10)
            .padding(.bottom, 12)
            .background(Color(hex: "#0F172A").ignoresSafeArea(edges: .top))

            // Cream #FCFDF6 Body matching 10_data_tab.png
            ScrollView {
                VStack(spacing: 8) {
                    switch selectedSection {
                    case .byDate:
                        if groupedByDate.isEmpty {
                            EmptyDataTabGuide(icon: "calendar", title: "CHƯA CÓ DỮ LIỆU THỰC ĐỊA", guideText: "Quay lại bản đồ để chấm điểm, ghi tracklog, chụp ảnh hoặc lập biên bản tuần tra.", onAction: onReturnToMap)
                        } else {
                            ForEach(groupedByDate, id: \.dayKey) { group in
                                VStack(spacing: 0) {
                                    HStack {
                                        Button {
                                            if expandedDates.contains(group.dayKey) { expandedDates.remove(group.dayKey) }
                                            else { expandedDates.insert(group.dayKey) }
                                        } label: {
                                            HStack {
                                                Image(systemName: expandedDates.contains(group.dayKey) ? "chevron.down" : "chevron.right")
                                                    .font(.system(size: 12, weight: .bold))
                                                    .foregroundColor(AppColors.forestGreenMain)
                                                Text("NGÀY \(group.displayDate) (\(group.items.count) mục)")
                                                    .font(.system(size: 13.5, weight: .heavy))
                                                    .foregroundColor(AppColors.forestGreenDark)
                                                Spacer()
                                            }
                                        }
                                        .buttonStyle(.plain)
                                        Button {
                                            exportAndMailDay(group.dayKey, displayDate: group.displayDate)
                                        } label: {
                                            Image(systemName: "paperplane.fill")
                                                .font(.system(size: 15))
                                                .foregroundColor(AppColors.forestGreenMain)
                                                .padding(.horizontal, 6)
                                        }
                                        .buttonStyle(.plain)
                                        Button {
                                            pendingDeleteDay = group.dayKey
                                        } label: {
                                            Image(systemName: "trash.fill")
                                                .font(.system(size: 15))
                                                .foregroundColor(Color(hex: "#B91C1C"))
                                        }
                                        .buttonStyle(.plain)
                                    }
                                    .padding(.horizontal, 14)
                                    .padding(.vertical, 13)
                                    if expandedDates.contains(group.dayKey) {
                                        Divider().padding(.horizontal, 12)
                                        VStack(alignment: .leading, spacing: 6) {
                                            ForEach(Array(group.items.enumerated()), id: \.offset) { _, label in
                                                Text("• \(label)").font(.caption).foregroundColor(.primary)
                                            }
                                        }
                                        .frame(maxWidth: .infinity, alignment: .leading)
                                        .padding(12)
                                    }
                                }
                                .background(Color.white)
                                .overlay(RoundedRectangle(cornerRadius: 12).stroke(Color.gray.opacity(0.2), lineWidth: 1))
                                .cornerRadius(12)
                            }
                        }
                    case .photos:
                        let photoWps = viewModel.waypoints.filter { !($0.photoPath ?? "").isEmpty }
                        if photoWps.isEmpty {
                            EmptyDataTabGuide(icon: "camera.fill", title: "CHƯA CÓ HÌNH ẢNH HIỆN TRƯỜNG", guideText: "Nhấn nút Camera viền vàng trên màn hình bản đồ để chụp ảnh đóng dấu.", onAction: onReturnToMap)
                        } else {
                            ForEach(photoWps) { wp in
                                itemCard(icon: "camera.fill", tint: Color(hex: "#1976D2"), title: wp.title,
                                         subtitle: ReportNamingHelper.formatDisplayDateTime(wp.timestampUtc), synced: wp.isSynced)
                            }
                        }
                    case .waypoints:
                        if viewModel.waypoints.isEmpty {
                            EmptyDataTabGuide(icon: "mappin.and.ellipse", title: "CHƯA CÓ ĐIỂM MỐC", guideText: "Nhấn '+' trên bản đồ để chấm điểm mốc.", onAction: onReturnToMap)
                        } else {
                            ForEach(viewModel.waypoints) { wp in
                                itemCard(icon: "mappin.circle.fill", tint: Color(hex: "#1976D2"), title: wp.title,
                                         subtitle: String(format: "X=%.1f Y=%.1f • %.5f, %.5f", wp.vn2000X, wp.vn2000Y, wp.latitude, wp.longitude), synced: wp.isSynced)
                            }
                        }
                    case .tracks:
                        if viewModel.trackLogs.isEmpty {
                            EmptyDataTabGuide(icon: "figure.walk", title: "CHƯA CÓ TRACKLOG", guideText: "Nhấn '+' → Ghi Tracklog trên bản đồ để lưu tuyến tuần tra.", onAction: onReturnToMap)
                        } else {
                            ForEach(viewModel.trackLogs) { trk in
                                itemCard(icon: "figure.walk", tint: Color(hex: "#FF9800"), title: trk.title,
                                         subtitle: String(format: "%.1f m • %@", trk.totalDistanceMeters, ReportNamingHelper.formatDisplayDateTime(trk.startTimeUtc)), synced: trk.isSynced)
                            }
                        }
                    case .patrols:
                        if viewModel.patrolLogs.isEmpty {
                            EmptyDataTabGuide(icon: "exclamationmark.triangle.fill", title: "CHƯA CÓ BIÊN BẢN SỰ VỤ", guideText: "Nhấn nút 'NK' trên bản đồ để lập biên bản sự vụ.", onAction: onReturnToMap)
                        } else {
                            ForEach(viewModel.patrolLogs) { p in
                                itemCard(icon: "exclamationmark.triangle.fill", tint: Color(hex: "#D32F2F"), title: p.incidentType,
                                         subtitle: "\(p.violationField) • \(ReportNamingHelper.formatDisplayDateTime(p.discoveryTimeUtc))", synced: p.isSynced)
                            }
                        }
                    case .journals:
                        if viewModel.dailyJournals.isEmpty {
                            EmptyDataTabGuide(icon: "book.fill", title: "CHƯA CÓ NHẬT KÝ", guideText: "Nhấn 'NK' trên bản đồ để ghi nhật ký tuần tra.", onAction: onReturnToMap)
                        } else {
                            ForEach(viewModel.dailyJournals) { j in
                                itemCard(icon: "book.fill", tint: Color(hex: "#2E7D32"), title: "Nhật ký \(j.dateStr)",
                                         subtitle: "Cấp cháy: \(j.fireRiskLevel) • \(j.weather)", synced: j.isSynced)
                            }
                        }
                    case .flora:
                        if viewModel.floraFaunaLogs.isEmpty {
                            EmptyDataTabGuide(icon: "leaf.fill", title: "CHƯA CÓ GHI NHẬN ĐTV", guideText: "Nhấn 'NK' để tạo phiếu điều tra động thực vật.", onAction: onReturnToMap)
                        } else {
                            ForEach(viewModel.floraFaunaLogs) { f in
                                itemCard(icon: "leaf.fill", tint: Color(hex: "#388E3C"), title: f.vietnameseName.isEmpty ? "Ghi nhận ĐTV" : f.vietnameseName,
                                         subtitle: "\(f.scientificName) • \(f.protectionGroup)", synced: f.isSynced)
                            }
                        }
                    case .impacts:
                        if viewModel.naturalImpactLogs.isEmpty {
                            EmptyDataTabGuide(icon: "flame.fill", title: "CHƯA CÓ TÁC ĐỘNG THIÊN NHIÊN", guideText: "Nhấn 'NK' để ghi nhận cháy rừng, sạt lở, bão lũ.", onAction: onReturnToMap)
                        } else {
                            ForEach(viewModel.naturalImpactLogs) { imp in
                                itemCard(icon: "flame.fill", tint: Color(hex: "#E64A19"), title: imp.impactType.isEmpty ? imp.cause : imp.impactType,
                                         subtitle: String(format: "Thiệt hại: %.2f ha", imp.affectedAreaHa), synced: imp.isSynced)
                            }
                        }
                    }
                }
                .padding(12)
            }
            .background(AppColors.surfaceLight)
        }
        .sheet(isPresented: $showMail) {
            MailComposeSheet(
                recipients: ["nguyenbahung.ctdt@gmail.com"],
                subject: mailSubject,
                body: "Đính kèm Báo cáo tổng hợp tuần tra (.docx) và dữ liệu thực địa từ Bảo Vệ Rừng iOS.",
                attachmentURLs: mailAttachments
            )
        }
        .alert("Xóa dữ liệu ngày?", isPresented: Binding(get: { pendingDeleteDay != nil }, set: { if !$0 { pendingDeleteDay = nil } })) {
            Button("Xóa", role: .destructive) {
                if let dayKey = pendingDeleteDay { deleteDay(dayKey) }
                pendingDeleteDay = nil
            }
            Button("Hủy", role: .cancel) { pendingDeleteDay = nil }
        } message: {
            Text("Toàn bộ điểm mốc, tracklog, biên bản và nhật ký trong ngày này sẽ bị xóa khỏi thiết bị.")
        }
    }

    private func deleteDay(_ dayKey: String) {
        let db = viewModel.repository.db
        for wp in viewModel.waypoints where ReportNamingHelper.formatDayKey(wp.timestampUtc) == dayKey {
            if let id = wp.id { try? db.waypointDao.delete(id: id) }
        }
        for trk in viewModel.trackLogs where ReportNamingHelper.formatDayKey(trk.startTimeUtc) == dayKey {
            if let id = trk.id { try? db.trackLogDao.delete(id: id) }
        }
        for p in viewModel.patrolLogs where ReportNamingHelper.formatDayKey(p.discoveryTimeUtc) == dayKey {
            if let id = p.id { try? db.patrolLogDao.delete(id: id) }
        }
        for j in viewModel.dailyJournals where j.dateStr == dayKey || ReportNamingHelper.formatDayKey(j.timestampUtc) == dayKey {
            if let id = j.id { try? db.dailyJournalDao.delete(id: id) }
        }
        for f in viewModel.floraFaunaLogs where ReportNamingHelper.formatDayKey(f.timestampUtc) == dayKey {
            if let id = f.id { try? db.floraFaunaLogDao.delete(id: id) }
        }
        for imp in viewModel.naturalImpactLogs where ReportNamingHelper.formatDayKey(imp.timestampUtc) == dayKey {
            if let id = imp.id { try? db.naturalImpactLogDao.delete(id: id) }
        }
        viewModel.refreshAllData()
        viewModel.statusBanner = "Đã xóa dữ liệu ngày \(dayKey)"
    }

    private func exportAndMailDay(_ dayKey: String, displayDate: String) {
        let wps = viewModel.waypoints.filter { ReportNamingHelper.formatDayKey($0.timestampUtc) == dayKey }
        let trks = viewModel.trackLogs.filter { ReportNamingHelper.formatDayKey($0.startTimeUtc) == dayKey }
        let pats = viewModel.patrolLogs.filter { ReportNamingHelper.formatDayKey($0.discoveryTimeUtc) == dayKey }
        let jrs = viewModel.dailyJournals.filter { $0.dateStr == dayKey || ReportNamingHelper.formatDayKey($0.timestampUtc) == dayKey }
        let fls = viewModel.floraFaunaLogs.filter { ReportNamingHelper.formatDayKey($0.timestampUtc) == dayKey }
        let imps = viewModel.naturalImpactLogs.filter { ReportNamingHelper.formatDayKey($0.timestampUtc) == dayKey }

        var attachments: [URL] = []
        if let docx = try? WordExportHelper.exportComprehensiveDailyReport(
            dateKey: dayKey,
            user: viewModel.userSession,
            waypoints: wps,
            tracks: trks,
            patrols: pats,
            journals: jrs,
            flora: fls,
            impacts: imps
        ) {
            attachments.append(docx)
            viewModel.statusBanner = "Đã xuất báo cáo tổng hợp: \(docx.lastPathComponent)"
        }
        for wp in wps {
            if let p = wp.photoPath, FileManager.default.fileExists(atPath: p) {
                attachments.append(URL(fileURLWithPath: p))
            }
        }
        // Khớp c0e0f220 [6270]: chỉ xuất DUY NHẤT 1 file KhaoSat_<officer>_<dd_MM_yyyy>.gpx gộp toàn bộ tuyến trong ngày
        let allDayPoints = trks.flatMap { viewModel.repository.decodePoints(from: $0.pointsJson) }
        if !allDayPoints.isEmpty {
            let p = dayKey.split(separator: "-")
            let dmy = p.count == 3 ? "\(p[2])_\(p[1])_\(p[0])" : dayKey
            let officerSlug = ReportNamingHelper.cleanOfficerName(viewModel.userSession.effectiveName())
            if let gpx = try? GpxExporter.saveTrackToFile(
                title: "KhaoSat_\(officerSlug)_\(dmy)",
                points: allDayPoints,
                filename: "KhaoSat_\(officerSlug)_\(dmy).gpx"
            ) {
                attachments.append(gpx)
            }
        }

        if EmailSenderHelper.canSendMail(), !attachments.isEmpty {
            mailSubject = "Báo cáo tổng hợp ngày \(displayDate) - \(viewModel.userSession.effectiveName())"
            mailAttachments = attachments
            showMail = true
        } else {
            EmailSenderHelper.openMailto(
                to: "nguyenbahung.ctdt@gmail.com",
                subject: "Báo cáo tổng hợp ngày \(displayDate)",
                body: "Đã lưu báo cáo Word & tệp GPX trong thư mục BaoVeRung/Reports/."
            )
        }
    }

    private func itemCard(icon: String, tint: Color, title: String, subtitle: String, synced: Bool) -> some View {
        HStack(spacing: 12) {
            ZStack {
                Circle().fill(tint.opacity(0.14)).frame(width: 36, height: 36)
                Image(systemName: icon).foregroundColor(tint).font(.system(size: 15))
            }
            VStack(alignment: .leading, spacing: 2) {
                HStack {
                    Text(title).font(.system(size: 14, weight: .bold))
                    Spacer()
                    if synced { Image(systemName: "checkmark.icloud.fill").font(.caption).foregroundColor(Color(hex: "#66BB6A")) }
                }
                Text(subtitle).font(.caption2).foregroundColor(.secondary)
            }
        }
        .padding(12)
        .background(Color.white)
        .overlay(RoundedRectangle(cornerRadius: 12).stroke(Color.gray.opacity(0.18), lineWidth: 1))
        .cornerRadius(12)
    }
}
