import SwiftUI

/// Khớp 1:1 LoginScreen.kt (gradient banner 210pt, logo tròn 64pt/52pt app_icon_forestry, card 18pt, key status strip)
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
    @State private var isEditingProfile = false

    private let units = [
        "Công ty TNHH MTV ĐTPT ĐẠI THÀNH",
        "Công ty TNHH MTV Lâm nghiệp Đức Hoà",
        "Khác"
    ]

    var body: some View {
        ScrollView {
            ZStack(alignment: .top) {
                // Gradient Header Banner (210pt) matching LoginScreen.kt
                LinearGradient(
                    colors: [
                        AppColors.forestGreenMain,
                        AppColors.forestGreenMain.opacity(0.82),
                        Color.clear
                    ],
                    startPoint: .top,
                    endPoint: .bottom
                )
                .frame(height: 210)
                .ignoresSafeArea(edges: .top)

                VStack(spacing: 14) {
                    // Compact Brand Header Row
                    HStack(spacing: 14) {
                        BrandLogoCircle(outerSize: 64, innerSize: 52)

                        VStack(alignment: .leading, spacing: 2) {
                            Text("BẢO VỆ RỪNG")
                                .font(.system(size: 20, weight: .black))
                                .tracking(1.2)
                                .foregroundColor(.white)
                            Text("Hồ sơ Cán bộ & Cấu hình Đồng bộ")
                                .font(.system(size: 12, weight: .medium))
                                .foregroundColor(.white.opacity(0.9))
                        }

                        Spacer()

                        HStack(spacing: 4) {
                            Image(systemName: viewModel.userSession.isActivated() ? "checkmark.shield.fill" : "wifi.slash")
                                .font(.system(size: 11))
                            Text(viewModel.userSession.isActivated() ? "Đã kích hoạt" : "Chưa đăng ký")
                                .font(.system(size: 10, weight: .bold))
                        }
                        .foregroundColor(.white)
                        .padding(.horizontal, 10)
                        .padding(.vertical, 5)
                        .background(viewModel.userSession.isActivated()
                                    ? AppColors.forestGreenDark.opacity(0.88)
                                    : Color.black.opacity(0.28))
                        .overlay(RoundedRectangle(cornerRadius: 20).stroke(Color.white.opacity(0.4), lineWidth: 1))
                        .cornerRadius(20)
                    }
                    .padding(.top, 16)

                    // Officer Profile Card (18pt rounded)
                    let isActivated = viewModel.userSession.isActivated()
                    VStack(spacing: 12) {
                        HStack(spacing: 12) {
                            ZStack {
                                Circle()
                                    .fill(isActivated ? AppColors.forestGreenLight : Color(hex: "#22F59E0B"))
                                    .frame(width: 46, height: 46)
                                Image(systemName: isActivated ? "person.text.rectangle.fill" : "person.crop.circle")
                                    .font(.system(size: 22))
                                    .foregroundColor(isActivated ? AppColors.forestGreenMain : Color(hex: "#F59E0B"))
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
                            Button {
                                isEditingProfile.toggle()
                            } label: {
                                Image(systemName: isEditingProfile ? "xmark" : "pencil")
                                    .foregroundColor(AppColors.forestGreenMain)
                                    .padding(8)
                            }
                        }

                        // Device & Key Status Strip (#10B981 / #F59E0B)
                        VStack(alignment: .leading, spacing: 4) {
                            HStack {
                                Label(isActivated ? "Bản quyền hợp lệ" : "Chế độ Ngoại tuyến",
                                      systemImage: isActivated ? "key.fill" : "exclamationmark.triangle.fill")
                                    .font(.system(size: 12, weight: .bold))
                                    .foregroundColor(isActivated ? Color(hex: "#059669") : Color(hex: "#D97706"))
                                Spacer()
                                if !viewModel.userSession.expiryDate.isEmpty {
                                    Text("HSD: \(viewModel.userSession.expiryDate)")
                                        .font(.caption2.bold())
                                        .foregroundColor(.secondary)
                                }
                            }
                            Text("Mã thiết bị: \(viewModel.repository.prefs.getDeviceId())")
                                .font(.system(size: 10.5, design: .monospaced))
                                .foregroundColor(.secondary)
                                .lineLimit(1)
                        }
                        .padding(10)
                        .background(isActivated ? Color(hex: "#1810B981") : Color(hex: "#18F59E0B"))
                        .overlay(
                            RoundedRectangle(cornerRadius: 10)
                                .stroke((isActivated ? Color(hex: "#10B981") : Color(hex: "#F59E0B")).opacity(0.4), lineWidth: 1)
                        )
                        .cornerRadius(10)

                        Button {
                            viewModel.keyPromptHint = "Nhập mã Key do quản trị viên cấp để bật đồng bộ Firebase."
                            viewModel.showKeyPromptSheet = true
                        } label: {
                            Label(isActivated ? "ĐỔI MÃ KEY KÍCH HOẠT" : "NHẬP MÃ KEY KÍCH HOẠT", systemImage: "key.horizontal.fill")
                                .font(.system(size: 13, weight: .bold))
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 11)
                                .background(AppColors.forestGreenMain)
                                .foregroundColor(.white)
                                .cornerRadius(12)
                        }

                        if isEditingProfile {
                            VStack(spacing: 10) {
                                Divider()
                                TextField("Họ và tên", text: $name).textFieldStyle(.roundedBorder)
                                TextField("Email", text: $email).textFieldStyle(.roundedBorder)
                                    .keyboardType(.emailAddress).autocapitalization(.none)
                                TextField("Số điện thoại", text: $phone).textFieldStyle(.roundedBorder)
                                    .keyboardType(.phonePad)
                                Menu {
                                    ForEach(units, id: \.self) { u in Button(u) { unit = u } }
                                } label: {
                                    HStack {
                                        Text(unit.isEmpty ? "Chọn đơn vị..." : unit)
                                            .foregroundColor(unit.isEmpty ? .secondary : .primary)
                                            .lineLimit(1)
                                        Spacer()
                                        Image(systemName: "chevron.down").font(.caption)
                                    }
                                    .padding(10)
                                    .background(Color(.tertiarySystemBackground))
                                    .cornerRadius(8)
                                }
                                TextField("Bộ phận (Trạm / Phân trường / Tổ)", text: $department).textFieldStyle(.roundedBorder)
                                Button("Lưu hồ sơ cán bộ") {
                                    var s = viewModel.userSession
                                    s.displayName = name
                                    s.email = email
                                    s.phoneNumber = phone
                                    s.unit = unit
                                    s.department = department
                                    s.isLoggedIn = true
                                    viewModel.saveUserSession(s)
                                    isEditingProfile = false
                                    viewModel.statusBanner = "Đã lưu hồ sơ cán bộ"
                                }
                                .buttonStyle(.borderedProminent)
                                .tint(AppColors.forestGreenMain)
                            }
                        }
                    }
                    .padding(16)
                    .background(Color(.systemBackground))
                    .overlay(RoundedRectangle(cornerRadius: 18).stroke(Color.gray.opacity(0.2), lineWidth: 0.7))
                    .cornerRadius(18)
                    .shadow(color: .black.opacity(0.08), radius: 8, y: 3)

                    // Tools & Sync Card
                    VStack(spacing: 0) {
                        actionRow(icon: "icloud.and.arrow.up.fill", color: Color(hex: "#0284C7"), title: "Đồng bộ dữ liệu lên Firebase", subtitle: "Tải lên điểm mốc, tracklog & biên bản chưa đồng bộ") {
                            viewModel.syncAllPending()
                        }
                        Divider().padding(.leading, 56)
                        actionRow(icon: "globe.asia.australia.fill", color: Color(hex: "#2E7D32"), title: "Chuyển đổi hệ tọa độ VN-2000", subtitle: "WGS-84 / DMS / UTM / 63 tỉnh thành TT24/2025", action: onOpenConverter)
                        Divider().padding(.leading, 56)
                        actionRow(icon: "antenna.radiowaves.left.and.right", color: Color(hex: "#FF9800"), title: "Cấu hình NTRIP / DGPS", subtitle: "Kết nối máy chủ RTCM3 trạm Base", action: onOpenNtrip)
                        Divider().padding(.leading, 56)
                        actionRow(icon: "gearshape.fill", color: Color(hex: "#475569"), title: "Cài đặt ứng dụng & Watermark", subtitle: "Hệ chiếu, màu/nhãn bản đồ, mẫu đóng dấu ảnh", action: onOpenSettings)
                    }
                    .background(Color(.systemBackground))
                    .overlay(RoundedRectangle(cornerRadius: 18).stroke(Color.gray.opacity(0.2), lineWidth: 0.7))
                    .cornerRadius(18)
                    .shadow(color: .black.opacity(0.06), radius: 6, y: 2)

                    Text("Bảo Vệ Rừng • Phiên bản iOS 1.22 (Build 22)")
                        .font(.caption2)
                        .foregroundColor(.secondary)
                        .padding(.top, 4)
                }
                .padding(.horizontal, 16)
                .padding(.bottom, 24)
            }
        }
        .background(Color(.systemGroupedBackground))
        .onAppear {
            let s = viewModel.userSession
            name = s.displayName
            email = s.email
            phone = s.phoneNumber
            unit = s.unit
            department = s.department
        }
    }

    private func actionRow(icon: String, color: Color, title: String, subtitle: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 12) {
                ZStack {
                    RoundedRectangle(cornerRadius: 10)
                        .fill(color.opacity(0.14))
                        .frame(width: 36, height: 36)
                    Image(systemName: icon)
                        .foregroundColor(color)
                        .font(.system(size: 16))
                }
                VStack(alignment: .leading, spacing: 2) {
                    Text(title).font(.system(size: 14, weight: .semibold)).foregroundColor(.primary)
                    Text(subtitle).font(.system(size: 11)).foregroundColor(.secondary).lineLimit(1)
                }
                Spacer()
                Image(systemName: "chevron.right").font(.caption).foregroundColor(.secondary)
            }
            .padding(.horizontal, 14)
            .padding(.vertical, 12)
        }
    }
}
