import SwiftUI

struct NaturalImpactFormView: View {
    @EnvironmentObject private var viewModel: MainViewModel
    @ObservedObject private var tracking = LocationTrackingService.shared
    @Environment(\.dismiss) private var dismiss

    @State private var impactType = "Cháy rừng"
    @State private var fireSeverity = "Trung bình"
    @State private var cause = "Thời tiết hanh khô"
    @State private var damagedForestType = "Rừng phòng hộ"
    @State private var affectedAreaHaStr = ""
    @State private var damageVolume = ""
    @State private var resourceDamage = ""
    @State private var remediationProposal = ""
    @State private var compartment = ""
    @State private var subCompartment = ""
    @State private var plot = ""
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
                title: "TÁC ĐỘNG THIÊN NHIÊN / CHÁY RỪNG",
                subtitle: "Cán bộ: \(viewModel.userSession.effectiveName())",
                onBack: { dismiss() },
                onSave: { _ = saveEntity(); dismiss() }
            )

            ScrollView {
                VStack(alignment: .leading, spacing: 11) {
                    LocationSummaryBanner(location: tracking.currentLocation, centralMeridian: viewModel.vn2000CentralMeridian, zoneDegrees: viewModel.vn2000ZoneDegrees)

                    SectionBannerTitle(icon: "flame.fill", title: "PHÂN LOẠI & MỨC ĐỘ THIỆT HẠI")
                    HStack(spacing: 8) {
                        Menu {
                            ForEach(["Cháy rừng", "Sạt lở đất", "Sâu bệnh hại", "Bão lũ", "Khác"], id: \.self) { t in Button(t) { impactType = t } }
                        } label: {
                            HStack {
                                Text(impactType).font(.subheadline.bold()).foregroundColor(.primary)
                                Spacer()
                                Image(systemName: "arrowtriangle.down.fill").font(.caption2).foregroundColor(.secondary)
                            }
                            .padding(11).background(Color.white)
                            .overlay(RoundedRectangle(cornerRadius: 12).stroke(Color.gray.opacity(0.45), lineWidth: 1))
                        }
                        Menu {
                            ForEach(["Nhẹ", "Trung bình", "Nặng", "Đặc biệt nghiêm trọng"], id: \.self) { s in Button(s) { fireSeverity = s } }
                        } label: {
                            HStack {
                                Text("Mức: \(fireSeverity)").font(.subheadline.bold()).foregroundColor(.primary)
                                Spacer()
                                Image(systemName: "arrowtriangle.down.fill").font(.caption2).foregroundColor(.secondary)
                            }
                            .padding(11).background(Color.white)
                            .overlay(RoundedRectangle(cornerRadius: 12).stroke(Color.gray.opacity(0.45), lineWidth: 1))
                        }
                    }

                    OutlinedIconField(icon: "exclamationmark.circle.fill", placeholder: "Nguyên nhân xảy ra", text: $cause)
                    HStack(spacing: 8) {
                        TextField("Diện tích (ha)", text: $affectedAreaHaStr).keyboardType(.decimalPad)
                            .padding(11).background(Color.white).overlay(RoundedRectangle(cornerRadius: 12).stroke(Color.gray.opacity(0.45), lineWidth: 1))
                        TextField("Khối lượng thiệt hại", text: $damageVolume)
                            .padding(11).background(Color.white).overlay(RoundedRectangle(cornerRadius: 12).stroke(Color.gray.opacity(0.45), lineWidth: 1))
                    }

                    SectionBannerTitle(icon: "map.fill", title: "VỊ TRÍ & ĐỀ XUẤT KHẮC PHỤC")
                    CompartmentTripleRow(compartment: $compartment, subCompartment: $subCompartment, plot: $plot)
                    OutlinedIconField(icon: "tree.fill", placeholder: "Loại rừng bị thiệt hại", text: $damagedForestType)
                    OutlinedIconField(icon: "doc.text.fill", placeholder: "Thiệt hại tài nguyên", text: $resourceDamage, axis: .vertical)
                    OutlinedIconField(icon: "wrench.and.screwdriver.fill", placeholder: "Đề xuất biện pháp khắc phục", text: $remediationProposal, axis: .vertical)
                    OutlinedIconField(icon: "note.text", placeholder: "Ghi chú thêm", text: $notes, axis: .vertical)

                    SectionBannerTitle(icon: "signature", title: "CHỮ KÝ XÁC NHẬN")
                    HStack(spacing: 10) {
                        sigBtn(title: "Người kiểm tra", filled: !sigReviewer.isEmpty) { activeSigSlot = "REV" }
                        sigBtn(title: "Người lập phiếu", filled: !sigCreator.isEmpty) { activeSigSlot = "CRE" }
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
            SignaturePadView(title: slot == "REV" ? "Chữ ký Người kiểm tra" : "Chữ ký Người lập phiếu") { path in
                if slot == "REV" { sigReviewer = path } else { sigCreator = path }
            }
        }
        .sheet(isPresented: $showExtract) { NavigationStack { MapExtractSheet() }.environmentObject(viewModel) }
        .sheet(isPresented: $showMail) {
            if let url = exportedDocxURL {
                MailComposeSheet(
                    recipients: ["nguyenbahung.ctdt@gmail.com"],
                    subject: "Tác động thiên nhiên: \(impactType)",
                    body: "Đính kèm phiếu ghi nhận tác động thiên nhiên (.docx).",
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

    private func saveEntity() -> NaturalImpactLogEntity {
        let loc = tracking.currentLocation ?? GpsPoint(latitude: 12.4540, longitude: 107.6180)
        let vn = CoordinateSystemConverter.wgs84ToVn2000(lat: loc.latitude, lon: loc.longitude, cm: viewModel.vn2000CentralMeridian, zd: viewModel.vn2000ZoneDegrees)
        let ha = Double(affectedAreaHaStr.replacingOccurrences(of: ",", with: ".")) ?? 0.0
        let entity = NaturalImpactLogEntity(
            id: nil,
            officerName: viewModel.userSession.effectiveName(),
            latitude: loc.latitude,
            longitude: loc.longitude,
            altitude: loc.altitude,
            vn2000X: vn.x,
            vn2000Y: vn.y,
            accuracy: loc.accuracy,
            satellitesCount: loc.satellitesCount,
            cause: cause,
            affectedArea: affectedAreaHaStr,
            affectedAreaHa: ha,
            resourceDamage: resourceDamage,
            userEmail: viewModel.userSession.email,
            impactType: impactType,
            fireSeverity: fireSeverity,
            damagedForestType: damagedForestType,
            compartment: compartment,
            subCompartment: subCompartment,
            plot: plot,
            damageVolume: damageVolume,
            remediationProposal: remediationProposal,
            notes: notes,
            signatureReviewerPath: sigReviewer,
            signatureCreatorPath: sigCreator
        )
        viewModel.saveNaturalImpact(entity)
        return entity
    }

    private func exportDocx(sendAfter: Bool) {
        let entity = saveEntity()
        if let url = try? WordExportHelper.exportNaturalImpactLogToDocx(entity, user: viewModel.userSession) {
            exportedDocxURL = url
            viewModel.statusBanner = "Đã xuất Word: \(url.lastPathComponent)"
            if sendAfter {
                if EmailSenderHelper.canSendMail() { showMail = true }
                else { EmailSenderHelper.openMailto(to: "nguyenbahung.ctdt@gmail.com", subject: "Tác động TN: \(impactType)", body: "Tệp Word: \(url.lastPathComponent)") }
            }
        }
    }
}
