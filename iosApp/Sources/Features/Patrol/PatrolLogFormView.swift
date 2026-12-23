import SwiftUI

struct PatrolLogFormView: View {
    @EnvironmentObject private var viewModel: MainViewModel
    @ObservedObject private var tracking = LocationTrackingService.shared
    @Environment(\.dismiss) private var dismiss

    // Đúng danh sách Điều luật Lâm nghiệp khớp frame f_011 trong video
    private let incidentTypes = [
        "Phá rừng trái pháp luật (Điều 23)",
        "Vi phạm quy định về bảo vệ động vật rừng (Điều 24)",
        "Vận chuyển lâm sản trái pháp luật (Điều 25)",
        "Tàng trữ, mua bán, chế biến lâm sản trái luật (Điều 26)",
        "Vi phạm quy định về phòng cháy và chữa cháy rừng (Điều 20)",
        "Vi phạm các quy định chung của Nhà nước về bảo vệ rừng (Điều 19)",
        "Phá hủy công trình bảo vệ và phát triển rừng (Điều 22)",
        "Khác"
    ]

    @State private var incidentType = "Phá rừng trái pháp luật (Điều 23)"
    @State private var violationField = "Lâm nghiệp"
    @State private var leaderName = ""
    @State private var province = "Lâm Đồng"
    @State private var district = ""
    @State private var commune = ""
    @State private var forestOwner = ""
    @State private var forestCategory = "Rừng phòng hộ"
    @State private var compartment = ""
    @State private var subCompartment = ""
    @State private var plot = ""
    @State private var violatorName = ""
    @State private var violatorIdCard = ""
    @State private var violatorAddress = ""
    @State private var violatorPhone = ""
    @State private var confiscatedTools = ""
    @State private var confiscatedVolume = ""
    @State private var legalBasis = ""
    @State private var onSiteRecordings = ""
    @State private var onSiteAction = ""
    @State private var notes = ""

    @State private var sigTeamPath = ""
    @State private var sigViolatorPath = ""
    @State private var sigCreatorPath = ""
    @State private var activeSigSlot: String?

    @State private var exportedDocxURL: URL?
    @State private var showMail = false
    @State private var showExtract = false
    @State private var showShare = false

    var body: some View {
        VStack(spacing: 0) {
            PatrolDarkHeader(
                title: "BIÊN BẢN SỰ VỤ VI PHẠM",
                subtitle: "Trưởng đoàn: \(leaderName.isEmpty ? viewModel.userSession.effectiveName() : leaderName)",
                onBack: { dismiss() },
                onSave: { _ = saveEntity(); dismiss() }
            )

            ScrollView {
                VStack(alignment: .leading, spacing: 11) {
                    LocationSummaryBanner(location: tracking.currentLocation, centralMeridian: viewModel.vn2000CentralMeridian, zoneDegrees: viewModel.vn2000ZoneDegrees)

                    SectionBannerTitle(icon: "exclamationmark.triangle.fill", title: "THÔNG TIN SỰ VỤ & ĐỊA BÀN")
                    Picker("Loại vi phạm", selection: $incidentType) {
                        ForEach(incidentTypes, id: \.self) { Text($0).tag($0) }
                    }
                    .padding(10).background(Color.white).cornerRadius(12)
                    .overlay(RoundedRectangle(cornerRadius: 12).stroke(Color.gray.opacity(0.45), lineWidth: 1))

                    Picker("Lĩnh vực", selection: $violationField) {
                        Text("Lâm nghiệp").tag("Lâm nghiệp")
                        Text("Đất đai").tag("Đất đai")
                    }
                    .pickerStyle(.segmented)

                    OutlinedIconField(icon: "person.badge.shield.checkmark.fill", placeholder: "Trưởng đoàn / Cán bộ lập", text: $leaderName)
                    CompartmentTripleRow(compartment: $compartment, subCompartment: $subCompartment, plot: $plot)
                    OutlinedIconField(icon: "mappin.and.ellipse", placeholder: "Xã / Phường", text: $commune)
                    OutlinedIconField(icon: "map.fill", placeholder: "Huyện / Thị xã", text: $district)
                    OutlinedIconField(icon: "globe", placeholder: "Tỉnh / TP", text: $province)
                    OutlinedIconField(icon: "building.2.fill", placeholder: "Chủ rừng / Lâm phần", text: $forestOwner)

                    SectionBannerTitle(icon: "person.fill", title: "THÔNG TIN NGƯỜI VI PHẠM")
                    OutlinedIconField(icon: "person.fill", placeholder: "Họ tên người vi phạm", text: $violatorName)
                    OutlinedIconField(icon: "creditcard.fill", placeholder: "CCCD / CMND", text: $violatorIdCard)
                    OutlinedIconField(icon: "house.fill", placeholder: "Địa chỉ thường trú", text: $violatorAddress)
                    OutlinedIconField(icon: "phone.fill", placeholder: "Số điện thoại", text: $violatorPhone)

                    SectionBannerTitle(icon: "hammer.fill", title: "TANG VẬT & XỬ LÝ TẠI CHỖ")
                    OutlinedIconField(icon: "wrench.and.screwdriver.fill", placeholder: "Tang vật / phương tiện tạm giữ", text: $confiscatedTools)
                    OutlinedIconField(icon: "scalemass.fill", placeholder: "Khối lượng lâm sản thu giữ", text: $confiscatedVolume)
                    OutlinedIconField(icon: "building.columns.fill", placeholder: "Căn cứ pháp lý", text: $legalBasis)
                    OutlinedIconField(icon: "doc.text.fill", placeholder: "Ghi nhận tại hiện trường", text: $onSiteRecordings, axis: .vertical)
                    OutlinedIconField(icon: "checkmark.shield.fill", placeholder: "Biện pháp xử lý tại chỗ", text: $onSiteAction, axis: .vertical)
                    OutlinedIconField(icon: "note.text", placeholder: "Ghi chú thêm", text: $notes, axis: .vertical)

                    SectionBannerTitle(icon: "signature", title: "CHỮ KÝ XÁC NHẬN (3 BÊN)")
                    HStack(spacing: 8) {
                        sigBtn(title: "Đoàn KT", filled: !sigTeamPath.isEmpty) { activeSigSlot = "TEAM" }
                        sigBtn(title: "Vi phạm", filled: !sigViolatorPath.isEmpty) { activeSigSlot = "VIOLATOR" }
                        sigBtn(title: "Người lập", filled: !sigCreatorPath.isEmpty) { activeSigSlot = "CREATOR" }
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
        .onAppear { if leaderName.isEmpty { leaderName = viewModel.userSession.effectiveName() } }
        .sheet(isPresented: Binding(get: { activeSigSlot != nil }, set: { if !$0 { activeSigSlot = nil } })) {
            let slot = activeSigSlot ?? "CREATOR"
            SignaturePadView(title: slot == "TEAM" ? "Chữ ký Đoàn kiểm tra" : (slot == "VIOLATOR" ? "Chữ ký Cá nhân vi phạm" : "Chữ ký Người lập")) { path in
                if slot == "TEAM" { sigTeamPath = path }
                else if slot == "VIOLATOR" { sigViolatorPath = path }
                else { sigCreatorPath = path }
            }
        }
        .sheet(isPresented: $showExtract) { NavigationStack { MapExtractSheet() }.environmentObject(viewModel) }
        .sheet(isPresented: $showMail) {
            if let url = exportedDocxURL {
                MailComposeSheet(
                    recipients: ["nguyenbahung.ctdt@gmail.com"],
                    subject: "Biên bản sự vụ: \(incidentType)",
                    body: "Đính kèm biên bản sự vụ vi phạm (.docx) lập bởi \(leaderName).",
                    attachmentURLs: [url]
                )
            }
        }
    }

    private func sigBtn(title: String, filled: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            VStack(spacing: 3) {
                Image(systemName: filled ? "checkmark.seal.fill" : "pencil.and.outline")
                Text(title).font(.caption2.bold())
            }
            .frame(maxWidth: .infinity).padding(.vertical, 10)
            .background(filled ? Color(hex: "#E8F5E9") : Color.white)
            .foregroundColor(filled ? AppColors.forestGreenMain : .primary)
            .overlay(RoundedRectangle(cornerRadius: 10).stroke(filled ? AppColors.forestGreenMain : Color.gray.opacity(0.4), lineWidth: 1))
            .cornerRadius(10)
        }
    }

    private func saveEntity() -> PatrolLogEntity {
        let loc = tracking.currentLocation ?? GpsPoint(latitude: 12.4540, longitude: 107.6180)
        let vn = CoordinateSystemConverter.wgs84ToVn2000(lat: loc.latitude, lon: loc.longitude, cm: viewModel.vn2000CentralMeridian, zd: viewModel.vn2000ZoneDegrees)
        let entity = PatrolLogEntity(
            id: nil,
            incidentType: incidentType,
            latitude: loc.latitude,
            longitude: loc.longitude,
            altitude: loc.altitude,
            vn2000X: vn.x,
            vn2000Y: vn.y,
            accuracy: loc.accuracy,
            satellitesCount: loc.satellitesCount,
            leaderName: leaderName,
            violatorName: violatorName,
            violatorIdCard: violatorIdCard,
            violatorAddress: violatorAddress,
            violatorPhone: violatorPhone,
            confiscatedTools: confiscatedTools,
            onSiteAction: onSiteAction,
            onSiteRecordings: onSiteRecordings,
            notes: notes,
            violationField: violationField,
            userEmail: viewModel.userSession.email,
            province: province,
            district: district,
            commune: commune,
            forestOwner: forestOwner,
            compartment: compartment,
            subCompartment: subCompartment,
            plot: plot,
            forestCategory: forestCategory,
            confiscatedVolume: confiscatedVolume,
            legalBasis: legalBasis,
            signatureTeamPath: sigTeamPath,
            signatureViolatorPath: sigViolatorPath,
            signatureCreatorPath: sigCreatorPath
        )
        viewModel.savePatrolLog(entity)
        return entity
    }

    private func exportDocx(sendAfter: Bool) {
        let entity = saveEntity()
        if let url = try? WordExportHelper.exportPatrolLogToDocx(entity, user: viewModel.userSession, province: province) {
            exportedDocxURL = url
            viewModel.statusBanner = "Đã xuất Word: \(url.lastPathComponent)"
            if sendAfter {
                if EmailSenderHelper.canSendMail() {
                    showMail = true
                } else {
                    EmailSenderHelper.openMailto(to: "nguyenbahung.ctdt@gmail.com", subject: "Biên bản sự vụ: \(incidentType)", body: "Tệp Word đã lưu: \(url.lastPathComponent)")
                }
            }
        }
    }
}
