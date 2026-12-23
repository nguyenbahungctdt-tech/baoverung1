import SwiftUI

struct DailyJournalFormView: View {
    @EnvironmentObject private var viewModel: MainViewModel
    @ObservedObject private var tracking = LocationTrackingService.shared
    @Environment(\.dismiss) private var dismiss

    @State private var dateStr = ReportNamingHelper.formatDayKey(Int64(Date().timeIntervalSince1970 * 1000))
    @State private var patrolTeam = ""
    @State private var patrolRoute = ""
    @State private var compartment = ""
    @State private var subCompartment = ""
    @State private var plot = ""
    @State private var patrolArea = ""
    @State private var forestCategory = "Rừng phòng hộ"
    @State private var forestOwner = ""
    @State private var weather = ""
    @State private var fireRiskLevel = "Cấp II"
    @State private var content = ""
    @State private var workVolume = ""
    @State private var notes = ""
    @State private var selectedColorHex = "#FF2E7D32"
    @State private var exportedDocxURL: URL?
    @State private var showMail = false
    @State private var showExtract = false
    private let journalColors = ["#1976D2", "#2E7D32", "#DC2626", "#EAB308", "#9333EA", "#EA580C"]

    private var displayDate: String {
        let p = dateStr.split(separator: "-")
        return p.count == 3 ? "\(p[2])/\(p[1])/\(p[0])" : dateStr
    }

    var body: some View {
        VStack(spacing: 0) {
            PatrolDarkHeader(
                title: "NHẬT KÝ TUẦN TRA HẰNG NGÀY",
                subtitle: "\(displayDate) • Người lập: \(viewModel.userSession.effectiveName())",
                onBack: { dismiss() },
                onSave: { _ = saveEntity(); dismiss() }
            )

            ScrollView {
                VStack(alignment: .leading, spacing: 11) {
                    SectionBannerTitle(icon: "cloud.fill", title: "THÔNG TIN CHUNG, ĐỊA BÀN & THỜI TIẾT")

                    HStack(spacing: 10) {
                        Image(systemName: "cloud.fill").foregroundColor(Color(hex: "#475569")).frame(width: 20)
                        TextField("Tình hình thời tiết & Nhiệt độ", text: $weather).font(.system(size: 14))
                        Button {
                            if let loc = tracking.currentLocation {
                                Task { weather = await WeatherHelper.fetchCurrentWeather(lat: loc.latitude, lon: loc.longitude) }
                            }
                        } label: {
                            Image(systemName: "arrow.clockwise").foregroundColor(AppColors.forestGreenMain)
                        }
                    }
                    .padding(.horizontal, 12).padding(.vertical, 12)
                    .background(Color.white)
                    .overlay(RoundedRectangle(cornerRadius: 12).stroke(Color.gray.opacity(0.45), lineWidth: 1))
                    .cornerRadius(12)

                    Menu {
                        ForEach(["Cấp I", "Cấp II", "Cấp III", "Cấp IV", "Cấp V"], id: \.self) { lv in
                            Button(lv) { fireRiskLevel = lv }
                        }
                    } label: {
                        HStack(spacing: 10) {
                            Image(systemName: "flame.fill").foregroundColor(Color(hex: "#DC2626")).frame(width: 20)
                            VStack(alignment: .leading, spacing: 1) {
                                Text("Cấp dự báo cháy rừng (PCCR)").font(.caption2).foregroundColor(.secondary)
                                Text(fireRiskLevel).font(.system(size: 14, weight: .semibold)).foregroundColor(.primary)
                            }
                            Spacer()
                            Image(systemName: "arrowtriangle.down.fill").font(.caption2).foregroundColor(.secondary)
                        }
                        .padding(.horizontal, 12).padding(.vertical, 10)
                        .background(Color.white)
                        .overlay(RoundedRectangle(cornerRadius: 12).stroke(Color.gray.opacity(0.45), lineWidth: 1))
                        .cornerRadius(12)
                    }

                    OutlinedIconField(icon: "person.2.fill", placeholder: "Thành phần đoàn tuần tra", text: $patrolTeam)
                    OutlinedIconField(icon: "point.topleft.down.curvedto.point.bottomright.up", placeholder: "Tuyến tuần tra", text: $patrolRoute)
                    CompartmentTripleRow(compartment: $compartment, subCompartment: $subCompartment, plot: $plot)
                    OutlinedIconField(icon: "map.fill", placeholder: "Khu vực / Địa bàn tuần tra chung", text: $patrolArea)
                    Menu {
                        ForEach(["Rừng đặc dụng", "Rừng phòng hộ", "Rừng sản xuất", "Đất chưa có rừng"], id: \.self) { t in
                            Button(t) { forestCategory = t }
                        }
                    } label: {
                        HStack {
                            Text("Loại rừng: \(forestCategory)").font(.system(size: 14)).foregroundColor(.primary)
                            Spacer()
                            Image(systemName: "arrowtriangle.down.fill").font(.caption2).foregroundColor(.secondary)
                        }
                        .padding(12).background(Color.white)
                        .overlay(RoundedRectangle(cornerRadius: 12).stroke(Color.gray.opacity(0.45), lineWidth: 1))
                    }
                    OutlinedIconField(icon: "building.2.fill", placeholder: "Lâm phần / Chủ rừng", text: $forestOwner)
                    OutlinedIconField(icon: "doc.text.fill", placeholder: "Nội dung thực hiện", text: $content, axis: .vertical)
                    OutlinedIconField(icon: "chart.bar.fill", placeholder: "Khối lượng công việc", text: $workVolume)
                    OutlinedIconField(icon: "note.text", placeholder: "Ghi chú bổ sung & Đề xuất", text: $notes, axis: .vertical)

                    // Sơ đồ trích lục đính kèm + chọn 6 màu + 2 nút XUẤT WORD / BÁO CÁO GMAIL (khớp f_010)
                    VStack(alignment: .leading, spacing: 8) {
                        Text("SƠ ĐỒ TRÍCH LỤC ĐÍNH KÈM (TÙY CHỌN)")
                            .font(.system(size: 11.5, weight: .heavy))
                            .foregroundColor(AppColors.forestGreenMain)
                        Text("Chọn sơ đồ trích lục PDF để gửi kèm báo cáo.")
                            .font(.caption2).foregroundColor(.secondary)
                        Button { showExtract = true } label: {
                            Label("CHỌN SƠ ĐỒ TRÍCH LỤC (PDF)", systemImage: "doc.richtext.fill")
                                .font(.system(size: 12, weight: .bold))
                                .frame(maxWidth: .infinity).padding(.vertical, 10)
                                .foregroundColor(AppColors.forestGreenDark)
                                .overlay(RoundedRectangle(cornerRadius: 10).stroke(AppColors.forestGreenMain.opacity(0.6), lineWidth: 1))
                        }
                    }
                    .padding(12).background(Color(hex: "#F1F8F2")).cornerRadius(12)

                    Text("Màu sắc định dạng nhật ký").font(.system(size: 12, weight: .bold))
                    HStack(spacing: 12) {
                        ForEach(journalColors, id: \.self) { hex in
                            Circle()
                                .fill(Color(hex: hex))
                                .frame(width: 30, height: 30)
                                .overlay(Circle().stroke(Color.white, lineWidth: selectedColorHex.contains(hex.dropFirst()) ? 2.5 : 0))
                                .shadow(radius: selectedColorHex.contains(hex.dropFirst()) ? 3 : 0)
                                .onTapGesture { selectedColorHex = "#FF" + hex.dropFirst() }
                        }
                    }

                    HStack(spacing: 10) {
                        Button { exportDocx(sendAfter: false) } label: {
                            Label("XUẤT WORD", systemImage: "doc.fill")
                                .font(.system(size: 12.5, weight: .heavy))
                                .frame(maxWidth: .infinity).padding(.vertical, 12)
                                .background(Color(hex: "#795548")).foregroundColor(.white).cornerRadius(10)
                        }
                        Button { exportDocx(sendAfter: true) } label: {
                            Label("BÁO CÁO GMAIL", systemImage: "envelope.fill")
                                .font(.system(size: 12.5, weight: .heavy))
                                .frame(maxWidth: .infinity).padding(.vertical, 12)
                                .background(Color(hex: "#B91C1C")).foregroundColor(.white).cornerRadius(10)
                        }
                    }

                    if let exportedDocxURL {
                        ShareLink(item: exportedDocxURL) {
                            Label("Chia sẻ tệp Word: \(exportedDocxURL.lastPathComponent)", systemImage: "square.and.arrow.up")
                                .font(.caption.bold())
                                .frame(maxWidth: .infinity).padding(10)
                                .background(Color(hex: "#DBEAFE")).foregroundColor(Color(hex: "#1D4ED8")).cornerRadius(10)
                        }
                    }
                }
                .padding(14)
            }
            .background(AppColors.surfaceLight)

            ReportBottomActionBar(
                onSave: { _ = saveEntity(); dismiss() },
                onExportWord: { exportDocx(sendAfter: false) },
                onSendEmail: { exportDocx(sendAfter: true) },
                onMapExtract: { showExtract = true }
            )
        }
        .toolbar(.hidden, for: .navigationBar)
        .sheet(isPresented: $showExtract) { NavigationStack { MapExtractSheet() }.environmentObject(viewModel) }
        .sheet(isPresented: $showMail) {
            if let url = exportedDocxURL {
                MailComposeSheet(
                    recipients: ["nguyenbahung.ctdt@gmail.com"],
                    subject: "Nhật ký tuần tra ngày \(displayDate)",
                    body: "Đính kèm Nhật ký tuần tra hằng ngày (.docx) của \(viewModel.userSession.effectiveName()).",
                    attachmentURLs: [url]
                )
            }
        }
    }

    private func saveEntity() -> DailyJournalEntity {
        let entity = DailyJournalEntity(
            id: nil,
            dateStr: dateStr,
            content: content,
            notes: notes,
            userEmail: viewModel.userSession.email,
            weather: weather,
            patrolTeam: patrolTeam,
            patrolCompartment: compartment,
            displayColorHex: selectedColorHex,
            forestOwner: forestOwner,
            patrolRoute: patrolRoute,
            fireRiskLevel: fireRiskLevel,
            compartment: compartment,
            subCompartment: subCompartment,
            plot: plot,
            forestCategory: forestCategory,
            workVolume: workVolume
        )
        viewModel.saveDailyJournal(entity)
        return entity
    }

    private func exportDocx(sendAfter: Bool) {
        let entity = saveEntity()
        if let url = try? WordExportHelper.exportDailyJournalToDocx(entity, user: viewModel.userSession) {
            exportedDocxURL = url
            viewModel.statusBanner = "Đã xuất Word: \(url.lastPathComponent)"
            if sendAfter {
                if EmailSenderHelper.canSendMail() { showMail = true }
                else { EmailSenderHelper.openMailto(to: "nguyenbahung.ctdt@gmail.com", subject: "Nhật ký tuần tra \(displayDate)", body: "Tệp Word: \(url.lastPathComponent)") }
            }
        }
    }
}
