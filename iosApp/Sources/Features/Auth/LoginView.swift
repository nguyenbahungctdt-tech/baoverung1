import SwiftUI

/// Dựng lại 1:1 theo ảnh chụp thực tế từ Samsung SM_S711B (16_basemap.png — màn hình HỒ SƠ)
struct LoginView: View {
    @EnvironmentObject private var viewModel: MainViewModel
    let onOpenSettings: () -> Void
    let onOpenNtrip: () -> Void
    let onOpenConverter: () -> Void

    @State private var name = ""
    @State private var email = ""
    @State private var phone = ""
    @State private var unit = ""
    @State private var department = ""
    @State private var reportRecipient = "nguyenbahung.ctdt@gmail.com"
    @State private var isEditingProfile = false
    @State private var autoDriveSync = true

    private let units = [
        "Công ty TNHH MTV ĐTPT ĐẠI THÀNH",
        "Công ty TNHH MTV Lâm nghiệp Đức Hoà",
        "Khác"
    ]

    var body: some View {
        ScrollView {
            ZStack(alignment: .top) {
                LinearGradient(
                    colors: [
                        Color(hex: "#3E7B43"),
                        Color(hex: "#4C8E51").opacity(0.85),
                        Color.clear
                    ],
                    startPoint: .top,
                    endPoint: .bottom
                )
                .frame(height: 220)
                .ignoresSafeArea(edges: .top)

                VStack(spacing: 14) {
                    // Header Brand Row
                    HStack(spacing: 14) {
                        BrandLogoCircle(outerSize: 64, innerSize: 52)
                        VStack(alignment: .leading, spacing: 2) {
                            Text("BẢO VỆ RỪNG")
                                .font(.system(size: 20, weight: .black))
                                .tracking(1.1)
                                .foregroundColor(.white)
                            Text("Hồ sơ Cán bộ & Cấu hình Đồng bộ")
                                .font(.system(size: 12, weight: .medium))
                                .foregroundColor(.white.opacity(0.92))
                        }
                        Spacer()
                        HStack(spacing: 4) {
                            Image(systemName: viewModel.userSession.isActivated() ? "checkmark.shield.fill" : "wifi.slash")
                                .font(.system(size: 11))
                            Text(viewModel.userSession.isActivated() ? "Đã kích hoạt" : "Chưa đăng ký")
                                .font(.system(size: 10.5, weight: .bold))
                        }
                        .foregroundColor(.white)
                        .padding(.horizontal, 10)
                        .padding(.vertical, 6)
                        .background(viewModel.userSession.isActivated()
                                    ? Color(hex: "#1B5E20").opacity(0.9)
                                    : Color.black.opacity(0.28))
                        .overlay(RoundedRectangle(cornerRadius: 20).stroke(Color.white.opacity(0.45), lineWidth: 1))
                        .cornerRadius(20)
                    }
                    .padding(.top, 14)

                    // CARD 1: Officer Info + Key Box + Icon-labeled rows + 3 Action Buttons
                    let isActivated = viewModel.userSession.isActivated()
                    VStack(spacing: 12) {
                        HStack(spacing: 12) {
                            ZStack {
                                Circle().fill(Color(hex: "#E8F5E9")).frame(width: 46, height: 46)
                                Image(systemName: "person.text.rectangle.fill")
                                    .font(.system(size: 20))
                                    .foregroundColor(Color(hex: "#2E7D32"))
                            }
                            VStack(alignment: .leading, spacing: 2) {
                                Text(viewModel.userSession.effectiveName())
                                    .font(.system(size: 17, weight: .heavy))
                                    .lineLimit(1)
                                Text("\(viewModel.userSession.effectiveDepartment()) • \(viewModel.userSession.effectiveUnit())")
                                    .font(.system(size: 12))
                                    .foregroundColor(.secondary)
                                    .lineLimit(1)
                            }
                            Spacer()
                            Button { isEditingProfile.toggle() } label: {
                                Image(systemName: isEditingProfile ? "xmark" : "pencil")
                                    .foregroundColor(Color(hex: "#2E7D32"))
                                    .padding(6)
                            }
                        }

                        // Key Strip matching live Samsung 16_basemap.png
                        VStack(alignment: .leading, spacing: 5) {
                            HStack {
                                Text(isActivated ? "KEY: \(viewModel.userSession.registrationKey)" : "CHƯA KÍCH HOẠT KEY")
                                    .font(.system(size: 12.5, weight: .heavy))
                                    .foregroundColor(isActivated ? Color(hex: "#2E7D32") : Color(hex: "#D97706"))
                                Spacer()
                                if !viewModel.userSession.expiryDate.isEmpty {
                                    Text("HSD: \(viewModel.userSession.expiryDate)")
                                        .font(.system(size: 12, weight: .semibold))
                                        .foregroundColor(.primary)
                                }
                            }
                            Text("ID thiết bị: \(viewModel.repository.prefs.getDeviceId())")
                                .font(.system(size: 11, design: .monospaced))
                                .foregroundColor(.secondary)
                                .lineLimit(1)
                        }
                        .padding(12)
                        .background(isActivated ? Color(hex: "#EAF7F0") : Color(hex: "#FEF3C7"))
                        .overlay(RoundedRectangle(cornerRadius: 12).stroke(isActivated ? Color(hex: "#66BB6A") : Color(hex: "#F59E0B"), lineWidth: 1))
                        .cornerRadius(12)

                        // Icon-labeled profile rows matching 16_basemap.png
                        VStack(spacing: 9) {
                            infoRow(icon: "person.fill", label: "Tên:", value: viewModel.userSession.effectiveName())
                            infoRow(icon: "envelope.fill", label: "Gmail:", value: viewModel.userSession.email.isEmpty ? "Chưa nhập" : viewModel.userSession.email)
                            infoRow(icon: "phone.fill", label: "Số điện thoại:", value: viewModel.userSession.phoneNumber.isEmpty ? "Chưa nhập" : viewModel.userSession.phoneNumber)
                            infoRow(icon: "building.2.fill", label: "Đơn vị:", value: viewModel.userSession.effectiveUnit())
                            infoRow(icon: "tree.fill", label: "Bộ phận:", value: viewModel.userSession.effectiveDepartment())
                        }
                        .padding(.vertical, 2)

                        if isEditingProfile {
                            VStack(spacing: 8) {
                                Divider()
                                TextField("Họ và tên", text: $name).textFieldStyle(.roundedBorder)
                                TextField("Gmail", text: $email).textFieldStyle(.roundedBorder).keyboardType(.emailAddress).textInputAutocapitalization(.never)
                                TextField("Số điện thoại", text: $phone).textFieldStyle(.roundedBorder).keyboardType(.phonePad)
                                Menu {
                                    ForEach(units, id: \.self) { u in Button(u) { unit = u } }
                                } label: {
                                    HStack {
                                        Text(unit.isEmpty ? "Chọn đơn vị..." : unit).lineLimit(1)
                                        Spacer()
                                        Image(systemName: "chevron.down").font(.caption)
                                    }
                                    .padding(10)
                                    .background(Color(.tertiarySystemBackground))
                                    .cornerRadius(8)
                                }
                                TextField("Bộ phận", text: $department).textFieldStyle(.roundedBorder)
                                Button("Lưu hồ sơ") {
                                    var s = viewModel.userSession
                                    s.displayName = name; s.email = email; s.phoneNumber = phone
                                    s.unit = unit; s.department = department; s.isLoggedIn = true
                                    viewModel.saveUserSession(s)
                                    isEditingProfile = false
                                }
                                .buttonStyle(.borderedProminent)
                                .tint(AppColors.forestGreenMain)
                            }
                        }

                        // 3-Button Action Row: ĐỒNG BỘ | LÀM MỚI | Logout
                        HStack(spacing: 8) {
                            Button { viewModel.syncAllPending() } label: {
                                HStack(spacing: 5) {
                                    Image(systemName: "arrow.triangle.2.circlepath.icloud.fill")
                                    Text("ĐỒNG BỘ").font(.system(size: 12.5, weight: .bold))
                                }
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 11)
                                .background(AppColors.forestGreenMain)
                                .foregroundColor(.white)
                                .cornerRadius(12)
                            }
                            Button {
                                viewModel.refreshAllData()
                                viewModel.statusBanner = "Đã làm mới dữ liệu cục bộ"
                            } label: {
                                HStack(spacing: 5) {
                                    Image(systemName: "arrow.clockwise")
                                    Text("LÀM MỚI").font(.system(size: 12.5, weight: .bold))
                                }
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 11)
                                .foregroundColor(AppColors.forestGreenDark)
                                .overlay(RoundedRectangle(cornerRadius: 12).stroke(AppColors.forestGreenMain.opacity(0.6), lineWidth: 1))
                            }
                            Button {
                                viewModel.showKeyPromptSheet = true
                            } label: {
                                Image(systemName: "rectangle.portrait.and.arrow.right")
                                    .font(.system(size: 16, weight: .semibold))
                                    .foregroundColor(Color(hex: "#DC2626"))
                                    .frame(width: 46, height: 42)
                                    .overlay(RoundedRectangle(cornerRadius: 12).stroke(Color(hex: "#DC2626").opacity(0.45), lineWidth: 1))
                            }
                        }
                    }
                    .padding(16)
                    .background(Color.white)
                    .cornerRadius(18)
                    .shadow(color: .black.opacity(0.08), radius: 8, y: 3)

                    // CARD 2: SAO LƯU GOOGLE DRIVE (16_basemap.png)
                    VStack(alignment: .leading, spacing: 10) {
                        HStack {
                            Label("SAO LƯU GOOGLE DRIVE", systemImage: "icloud.fill")
                                .font(.system(size: 13.5, weight: .heavy))
                                .foregroundColor(AppColors.forestGreenDark)
                            Spacer()
                            Text("Cục bộ / Tệp")
                                .font(.caption2.bold())
                                .padding(.horizontal, 10).padding(.vertical, 4)
                                .background(Color(hex: "#E8F5E9"))
                                .foregroundColor(AppColors.forestGreenMain)
                                .cornerRadius(12)
                        }
                        HStack {
                            VStack(alignment: .leading, spacing: 2) {
                                Text("Thư mục: BaoVeRung/.backup/").font(.subheadline.bold())
                                Text("Tự động sao lưu SQLite khi ẩn ứng dụng").font(.caption).foregroundColor(.secondary)
                            }
                            Spacer()
                            Toggle("", isOn: $autoDriveSync).labelsHidden().tint(AppColors.forestGreenMain)
                        }
                        .padding(12)
                        .background(Color(hex: "#F5F7F5"))
                        .cornerRadius(12)

                        Button {
                            AppDatabase.shared.backupToDocuments()
                            viewModel.statusBanner = "Đã sao lưu cơ sở dữ liệu thành công"
                        } label: {
                            Label("SAO LƯU NGAY", systemImage: "arrow.triangle.2.circlepath")
                                .font(.system(size: 12.5, weight: .bold))
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 10)
                                .background(AppColors.forestGreenMain)
                                .foregroundColor(.white)
                                .cornerRadius(10)
                        }
                    }
                    .padding(16)
                    .background(Color.white)
                    .cornerRadius(18)
                    .shadow(color: .black.opacity(0.06), radius: 6, y: 2)

                    // CARD 3: CẤU HÌNH BÁO CÁO EMAIL (16_basemap.png)
                    VStack(alignment: .leading, spacing: 10) {
                        HStack {
                            Label("CẤU HÌNH BÁO CÁO EMAIL", systemImage: "envelope.badge.fill")
                                .font(.system(size: 13.5, weight: .heavy))
                                .foregroundColor(AppColors.forestGreenDark)
                            Spacer()
                            Text("Chờ gửi: \(viewModel.pendingEmails.count)")
                                .font(.caption2.bold())
                                .padding(.horizontal, 10).padding(.vertical, 4)
                                .background(Color(hex: "#ECEFF1"))
                                .cornerRadius(12)
                        }
                        TextField("Email nhận báo cáo thực địa mặc định", text: $reportRecipient)
                            .textFieldStyle(.roundedBorder)
                            .keyboardType(.emailAddress)
                            .textInputAutocapitalization(.never)
                        HStack {
                            Text("Tự động đính kèm tệp Word, GPX & ảnh hiện trường")
                                .font(.caption2)
                                .foregroundColor(.secondary)
                            Spacer()
                            Button {
                                EmailSenderHelper.openMailto(
                                    to: reportRecipient,
                                    subject: "Báo cáo thực địa - Bảo Vệ Rừng",
                                    body: "Báo cáo tuần tra từ \(viewModel.userSession.effectiveName()) (\(viewModel.userSession.effectiveUnit()))."
                                )
                            } label: {
                                Label("GỬI NGAY", systemImage: "paperplane.fill")
                                    .font(.system(size: 11.5, weight: .bold))
                                    .padding(.horizontal, 14)
                                    .padding(.vertical, 9)
                                    .background(AppColors.forestGreenMain)
                                    .foregroundColor(.white)
                                    .cornerRadius(10)
                            }
                        }
                    }
                    .padding(16)
                    .background(Color.white)
                    .cornerRadius(18)
                    .shadow(color: .black.opacity(0.06), radius: 6, y: 2)

                    // Author / Version Footer Card matching w2_01_map.png
                    HStack(spacing: 12) {
                        Image("app_icon_forestry")
                            .resizable()
                            .scaledToFill()
                            .frame(width: 48, height: 48)
                            .clipShape(RoundedRectangle(cornerRadius: 12))
                        VStack(alignment: .leading, spacing: 2) {
                            Text("PHẦN MỀM CHUYÊN NGÀNH LÂM NGHIỆP")
                                .font(.system(size: 12.5, weight: .heavy))
                                .foregroundColor(AppColors.forestGreenMain)
                            Text("Hệ thống tuần tra & GIS Bảo vệ rừng • v1.22")
                                .font(.system(size: 11))
                                .foregroundColor(.secondary)
                            Text("Tác giả: Nguyễn Bá Hưng • ĐT: 0983.407.464")
                                .font(.system(size: 11, weight: .bold))
                                .foregroundColor(.primary)
                        }
                        Spacer()
                    }
                    .padding(14)
                    .background(Color(hex: "#EEF3EE"))
                    .cornerRadius(16)

                    // Quick Tools Card
                    VStack(spacing: 0) {
                        toolRow(icon: "globe.asia.australia.fill", color: AppColors.forestGreenMain, title: "Chuyển đổi tọa độ VN-2000", action: onOpenConverter)
                        Divider().padding(.leading, 50)
                        toolRow(icon: "antenna.radiowaves.left.and.right", color: Color(hex: "#FF9800"), title: "Cấu hình NTRIP / DGPS", action: onOpenNtrip)
                        Divider().padding(.leading, 50)
                        toolRow(icon: "gearshape.fill", color: Color(hex: "#475569"), title: "Cài đặt ứng dụng & Watermark", action: onOpenSettings)
                    }
                    .background(Color.white)
                    .cornerRadius(18)
                    .shadow(color: .black.opacity(0.06), radius: 6, y: 2)

                    Text("Bảo Vệ Rừng • iOS 1.22 (Build 22)")
                        .font(.caption2).foregroundColor(.secondary)
                        .padding(.bottom, 16)
                }
                .padding(.horizontal, 14)
            }
        }
        .background(AppColors.surfaceLight)
        .onAppear {
            let s = viewModel.userSession
            name = s.displayName; email = s.email; phone = s.phoneNumber
            unit = s.unit; department = s.department
        }
    }

    private func infoRow(icon: String, label: String, value: String) -> some View {
        HStack(spacing: 10) {
            Image(systemName: icon)
                .font(.system(size: 13))
                .foregroundColor(Color(hex: "#689F38"))
                .frame(width: 20)
            Text(label)
                .font(.system(size: 12.5))
                .foregroundColor(.secondary)
                .frame(width: 96, alignment: .leading)
            Text(value)
                .font(.system(size: 13, weight: .bold))
                .foregroundColor(.primary)
                .lineLimit(1)
            Spacer()
        }
    }

    private func toolRow(icon: String, color: Color, title: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 12) {
                Image(systemName: icon).foregroundColor(color).frame(width: 26)
                Text(title).font(.system(size: 14, weight: .semibold)).foregroundColor(.primary)
                Spacer()
                Image(systemName: "chevron.right").font(.caption).foregroundColor(.secondary)
            }
            .padding(.horizontal, 14)
            .padding(.vertical, 13)
        }
    }
}
