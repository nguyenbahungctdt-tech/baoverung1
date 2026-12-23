import SwiftUI

struct MapExtractSheet: View {
    @EnvironmentObject private var viewModel: MainViewModel
    @Environment(\.dismiss) private var dismiss

    @State private var title = "Sơ đồ trích lục hiện trường"
    @State private var forestOwner = ""
    @State private var province = "Lâm Đồng"
    @State private var district = ""
    @State private var commune = ""
    @State private var compartment = ""
    @State private var subCompartment = ""
    @State private var plot = ""
    @State private var isLandscape = true
    @State private var scale = 2000
    @State private var useFractionLabel = false
    @State private var customMode = false
    @State private var fracNum = ""
    @State private var fracDen = ""
    @State private var generatedURL: URL?
    @State private var showMail = false
    @State private var errorMsg: String?

    var body: some View {
        VStack(spacing: 0) {
            PatrolDarkHeader(
                title: "SƠ ĐỒ TRÍCH LỤC BẢN ĐỒ (PDF)",
                subtitle: "Khổ A4 \(isLandscape ? "Ngang" : "Dọc") • Tỷ lệ 1:\(scale)",
                onBack: { dismiss() }
            )

            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    // 2 mode tabs matching f_016: Tự động (Chuẩn) | Tùy chọn chi tiết
                    Picker("Chế độ", selection: $customMode) {
                        Text("Tự động (Chuẩn)").tag(false)
                        Text("Tùy chọn chi tiết").tag(true)
                    }
                    .pickerStyle(.segmented)

                    SectionBannerTitle(icon: "doc.richtext.fill", title: "KHỔ GIẤY A4 & TỶ LỆ TRÍCH LỤC")
                    HStack(spacing: 10) {
                        Picker("Khổ giấy", selection: $isLandscape) {
                            Text("A4 Ngang").tag(true)
                            Text("A4 Dọc").tag(false)
                        }
                        .pickerStyle(.segmented)
                        Menu {
                            ForEach([500, 1000, 2000, 5000], id: \.self) { s in Button("1:\(s)") { scale = s } }
                        } label: {
                            Text("1:\(scale)")
                                .font(.system(size: 13, weight: .bold))
                                .padding(.horizontal, 14).padding(.vertical, 8)
                                .background(Color.white)
                                .overlay(RoundedRectangle(cornerRadius: 8).stroke(AppColors.forestGreenMain, lineWidth: 1))
                        }
                    }

                    Toggle("Nhãn kép dạng phân số (Tử / Mẫu)", isOn: $useFractionLabel)
                        .tint(AppColors.forestGreenMain)
                    if useFractionLabel {
                        HStack(spacing: 8) {
                            TextField("Tử số (VD: Lô 12)", text: $fracNum).textFieldStyle(.roundedBorder)
                            TextField("Mẫu số (VD: 2,5 ha)", text: $fracDen).textFieldStyle(.roundedBorder)
                        }
                    }

                    SectionBannerTitle(icon: "info.circle.fill", title: "THÔNG TIN LÔ & HÀNH CHÍNH")
                    OutlinedIconField(icon: "textformat", placeholder: "Tiêu đề sơ đồ", text: $title)
                    OutlinedIconField(icon: "building.2.fill", placeholder: "Chủ rừng / Lâm phần", text: $forestOwner)
                    CompartmentTripleRow(compartment: $compartment, subCompartment: $subCompartment, plot: $plot)
                    OutlinedIconField(icon: "mappin.circle.fill", placeholder: "Xã / Phường", text: $commune)
                    OutlinedIconField(icon: "map.fill", placeholder: "Huyện / Thị xã", text: $district)
                    OutlinedIconField(icon: "globe", placeholder: "Tỉnh / TP", text: $province)

                    Button {
                        generate()
                    } label: {
                        Label("TẠO FILE PDF TRÍCH LỤC", systemImage: "doc.badge.plus")
                            .font(.system(size: 13.5, weight: .bold))
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 12)
                            .background(AppColors.forestGreenMain)
                            .foregroundColor(.white)
                            .cornerRadius(12)
                    }

                    if let generatedURL {
                        VStack(spacing: 8) {
                            Text("Đã xuất: \(generatedURL.lastPathComponent)")
                                .font(.caption.bold()).foregroundColor(AppColors.forestGreenDark)
                            HStack(spacing: 10) {
                                ShareLink(item: generatedURL) {
                                    Label("Chia sẻ / Lưu Tệp", systemImage: "square.and.arrow.up")
                                        .font(.caption.bold())
                                        .frame(maxWidth: .infinity)
                                        .padding(.vertical, 10)
                                        .background(Color(hex: "#1D4ED8"))
                                        .foregroundColor(.white)
                                        .cornerRadius(10)
                                }
                                Button {
                                    if EmailSenderHelper.canSendMail() {
                                        showMail = true
                                    } else {
                                        EmailSenderHelper.openMailto(to: "nguyenbahung.ctdt@gmail.com", subject: title, body: "Sơ đồ trích lục: \(generatedURL.lastPathComponent)")
                                    }
                                } label: {
                                    Label("Gửi Gmail / Mail", systemImage: "envelope.fill")
                                        .font(.caption.bold())
                                        .frame(maxWidth: .infinity)
                                        .padding(.vertical, 10)
                                        .background(Color(hex: "#D97706"))
                                        .foregroundColor(.white)
                                        .cornerRadius(10)
                                }
                            }
                        }
                        .padding(12)
                        .background(Color(hex: "#E8F5E9"))
                        .cornerRadius(12)
                    }

                    if let errorMsg {
                        Text(errorMsg).foregroundColor(.red).font(.caption)
                    }
                }
                .padding(14)
            }
            .background(AppColors.surfaceLight)
        }
        .toolbar(.hidden, for: .navigationBar)
        .sheet(isPresented: $showMail) {
            if let generatedURL {
                MailComposeSheet(
                    recipients: ["nguyenbahung.ctdt@gmail.com"],
                    subject: title,
                    body: "Đính kèm Sơ đồ trích lục PDF từ ứng dụng Bảo Vệ Rừng.",
                    attachmentURLs: [generatedURL]
                )
            }
        }
    }

    private func generate() {
        let pts = viewModel.trackingService.trackedPoints.isEmpty
            ? (viewModel.trackingService.currentLocation.map { [$0] } ?? [])
            : viewModel.trackingService.trackedPoints
        let areaHa = GisAreaCalculator.calculatePolygonArea(pts) / 10000.0
        let data = MapExtractData(
            title: title,
            officerName: viewModel.userSession.effectiveName(),
            unit: viewModel.userSession.effectiveUnit(),
            department: viewModel.userSession.effectiveDepartment(),
            province: province,
            district: district,
            commune: commune,
            compartment: compartment,
            subCompartment: subCompartment,
            plot: plot,
            areaHa: areaHa,
            centralMeridian: viewModel.vn2000CentralMeridian,
            zoneDegrees: viewModel.vn2000ZoneDegrees,
            points: pts
        )
        do {
            generatedURL = try MapExtractPdfGenerator.generatePdf(
                data: data,
                isLandscape: isLandscape,
                scale: scale,
                labelFractionNumerator: useFractionLabel ? fracNum : "",
                labelFractionDenominator: useFractionLabel ? fracDen : "",
                forestOwner: forestOwner
            )
            errorMsg = nil
        } catch {
            errorMsg = error.localizedDescription
        }
    }
}
