import SwiftUI

struct FloraFaunaFormView: View {
    @EnvironmentObject private var viewModel: MainViewModel
    @ObservedObject private var tracking = LocationTrackingService.shared
    @Environment(\.dismiss) private var dismiss

    @State private var vietnameseName = ""
    @State private var scientificName = ""
    @State private var protectionGroup = "IA"
    @State private var iucnStatus = "LC"
    @State private var count = ""
    @State private var density = ""
    @State private var treeHeight = ""
    @State private var diameterDbh = ""
    @State private var habitatType = ""
    @State private var canopyCover = ""
    @State private var appearanceDescription = ""
    @State private var features = ""
    @State private var compartment = ""
    @State private var subCompartment = ""
    @State private var plot = ""
    @State private var forestCategory = "Rừng đặc dụng"
    @State private var forestOwner = ""
    @State private var notes = ""
    @State private var sigReviewer = ""
    @State private var sigCreator = ""
    @State private var activeSigSlot: String?
    @State private var exportedDocxURL: URL?
    @State private var showMail = false
    @State private var showExtract = false

    var body: some View {
        VStack(spacing: 0) {
            PatrolDarkHeader(
                title: "ĐIỀU TRA ĐỘNG - THỰC VẬT RỪNG",
                subtitle: "Cán bộ: \(viewModel.userSession.effectiveName())",
                onBack: { dismiss() },
                onSave: { _ = saveEntity(); dismiss() }
            )

            ScrollView {
                VStack(alignment: .leading, spacing: 11) {
                    LocationSummaryBanner(location: tracking.currentLocation, centralMeridian: viewModel.vn2000CentralMeridian, zoneDegrees: viewModel.vn2000ZoneDegrees)

                    SectionBannerTitle(icon: "leaf.fill", title: "THÔNG TIN LOÀI (NĐ 85/2025 & IUCN)")
                    OutlinedIconField(icon: "leaf.fill", placeholder: "Tên tiếng Việt", text: $vietnameseName)
                    OutlinedIconField(icon: "textformat.abc", placeholder: "Tên khoa học", text: $scientificName)

                    HStack(spacing: 8) {
                        Menu {
                            ForEach(["IA", "IB", "IIA", "IIB", "Thông thường"], id: \.self) { g in Button(g) { protectionGroup = g } }
                        } label: {
                            HStack {
                                Text("Nhóm: \(protectionGroup)").font(.subheadline.bold()).foregroundColor(.primary)
                                Spacer()
                                Image(systemName: "arrowtriangle.down.fill").font(.caption2).foregroundColor(.secondary)
                            }
                            .padding(11).background(Color.white)
                            .overlay(RoundedRectangle(cornerRadius: 12).stroke(Color.gray.opacity(0.45), lineWidth: 1))
                        }
                        Menu {
                            ForEach(["LC", "VU", "EN", "CR", "EW", "EX"], id: \.self) { s in Button(s) { iucnStatus = s } }
                        } label: {
                            HStack {
                                Text("IUCN: \(iucnStatus)").font(.subheadline.bold()).foregroundColor(.primary)
                                Spacer()
                                Image(systemName: "arrowtriangle.down.fill").font(.caption2).foregroundColor(.secondary)
                            }
                            .padding(11).background(Color.white)
                            .overlay(RoundedRectangle(cornerRadius: 12).stroke(Color.gray.opacity(0.45), lineWidth: 1))
                        }
                    }

                    HStack(spacing: 8) {
                        TextField("Số lượng", text: $count).padding(11).background(Color.white).overlay(RoundedRectangle(cornerRadius: 12).stroke(Color.gray.opacity(0.45), lineWidth: 1))
                        TextField("Mật độ", text: $density).padding(11).background(Color.white).overlay(RoundedRectangle(cornerRadius: 12).stroke(Color.gray.opacity(0.45), lineWidth: 1))
                    }
                    HStack(spacing: 8) {
                        TextField("Cao H (m)", text: $treeHeight).padding(11).background(Color.white).overlay(RoundedRectangle(cornerRadius: 12).stroke(Color.gray.opacity(0.45), lineWidth: 1))
                        TextField("D13 (cm)", text: $diameterDbh).padding(11).background(Color.white).overlay(RoundedRectangle(cornerRadius: 12).stroke(Color.gray.opacity(0.45), lineWidth: 1))
                    }

                    SectionBannerTitle(icon: "map.fill", title: "SINH CẢNH & ĐỊA BÀN")
                    CompartmentTripleRow(compartment: $compartment, subCompartment: $subCompartment, plot: $plot)
                    OutlinedIconField(icon: "tree.fill", placeholder: "Sinh cảnh", text: $habitatType)
                    OutlinedIconField(icon: "sun.max.fill", placeholder: "Độ tàn che (%)", text: $canopyCover)
                    OutlinedIconField(icon: "building.2.fill", placeholder: "Chủ rừng / Lâm phần", text: $forestOwner)
                    OutlinedIconField(icon: "doc.text.fill", placeholder: "Mô tả hình thái", text: $appearanceDescription, axis: .vertical)
                    OutlinedIconField(icon: "eye.fill", placeholder: "Đặc điểm nhận dạng", text: $features, axis: .vertical)
                    OutlinedIconField(icon: "note.text", placeholder: "Ghi chú thêm", text: $notes, axis: .vertical)

                    SectionBannerTitle(icon: "signature", title: "CHỮ KÝ XÁC NHẬN")
                    HStack(spacing: 10) {
                        sigBtn(title: "Người kiểm tra", filled: !sigReviewer.isEmpty) { activeSigSlot = "REV" }
                        sigBtn(title: "Người điều tra", filled: !sigCreator.isEmpty) { activeSigSlot = "CRE" }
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
        .sheet(isPresented: Binding(get: { activeSigSlot != nil }, set: { if !$0 { activeSigSlot = nil } })) {
            let slot = activeSigSlot ?? "CRE"
            SignaturePadView(title: slot == "REV" ? "Chữ ký Người kiểm tra" : "Chữ ký Người điều tra") { path in
                if slot == "REV" { sigReviewer = path } else { sigCreator = path }
            }
        }
        .sheet(isPresented: $showExtract) { NavigationStack { MapExtractSheet() }.environmentObject(viewModel) }
        .sheet(isPresented: $showMail) {
            if let url = exportedDocxURL {
                MailComposeSheet(
                    recipients: ["nguyenbahung.ctdt@gmail.com"],
                    subject: "Điều tra ĐTV: \(vietnameseName)",
                    body: "Đính kèm phiếu điều tra động thực vật (.docx).",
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

    private func saveEntity() -> FloraFaunaLogEntity {
        let loc = tracking.currentLocation ?? GpsPoint(latitude: 12.4540, longitude: 107.6180)
        let vn = CoordinateSystemConverter.wgs84ToVn2000(lat: loc.latitude, lon: loc.longitude, cm: viewModel.vn2000CentralMeridian, zd: viewModel.vn2000ZoneDegrees)
        let entity = FloraFaunaLogEntity(
            id: nil,
            officerName: viewModel.userSession.effectiveName(),
            latitude: loc.latitude,
            longitude: loc.longitude,
            altitude: loc.altitude,
            vn2000X: vn.x,
            vn2000Y: vn.y,
            accuracy: loc.accuracy,
            satellitesCount: loc.satellitesCount,
            appearanceDescription: appearanceDescription,
            features: features,
            count: count,
            habitatType: habitatType,
            canopyCover: canopyCover,
            userEmail: viewModel.userSession.email,
            vietnameseName: vietnameseName,
            scientificName: scientificName,
            protectionGroup: protectionGroup,
            iucnStatus: iucnStatus,
            treeHeight: treeHeight,
            diameterDbh: diameterDbh,
            density: density,
            compartment: compartment,
            subCompartment: subCompartment,
            plot: plot,
            forestCategory: forestCategory,
            forestOwner: forestOwner,
            notes: notes,
            signatureReviewerPath: sigReviewer,
            signatureCreatorPath: sigCreator
        )
        viewModel.saveFloraFauna(entity)
        return entity
    }

    private func exportDocx(sendAfter: Bool) {
        let entity = saveEntity()
        if let url = try? WordExportHelper.exportFloraFaunaLogToDocx(entity, user: viewModel.userSession) {
            exportedDocxURL = url
            viewModel.statusBanner = "Đã xuất Word: \(url.lastPathComponent)"
            if sendAfter {
                if EmailSenderHelper.canSendMail() { showMail = true }
                else { EmailSenderHelper.openMailto(to: "nguyenbahung.ctdt@gmail.com", subject: "Điều tra ĐTV: \(vietnameseName)", body: "Tệp Word: \(url.lastPathComponent)") }
            }
        }
    }
}
