import SwiftUI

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

    var body: some View {
        NavigationStack {
            Form {
                Section("Trạng thái kích hoạt") {
                    HStack {
                        Image(systemName: viewModel.userSession.isActivated() ? "checkmark.seal.fill" : "exclamationmark.shield.fill")
                            .foregroundColor(viewModel.userSession.isActivated() ? AppColors.forestGreenMain : .orange)
                        VStack(alignment: .leading) {
                            Text(viewModel.userSession.isActivated() ? "Đã kích hoạt bản quyền" : "Chế độ Ngoại tuyến / Chưa kích hoạt")
                                .font(.headline)
                            if !viewModel.userSession.expiryDate.isEmpty {
                                Text("Hạn dùng: \(viewModel.userSession.expiryDate)")
                                    .font(.caption).foregroundColor(.secondary)
                            }
                        }
                    }
                    Button(viewModel.userSession.isActivated() ? "Đổi mã Key kích hoạt" : "Nhập mã Key kích hoạt") {
                        viewModel.keyPromptHint = "Nhập mã Key do quản trị viên cấp để bật đồng bộ Firebase."
                        viewModel.showKeyPromptSheet = true
                    }
                }

                Section("Thông tin cán bộ") {
                    TextField("Họ và tên", text: $name)
                    TextField("Email", text: $email).keyboardType(.emailAddress).autocapitalization(.none)
                    TextField("Số điện thoại", text: $phone).keyboardType(.phonePad)
                    TextField("Đơn vị (BQL / Công ty / Kiểm lâm)", text: $unit)
                    TextField("Bộ phận (Trạm / Phân trường / Tổ)", text: $department)
                    Button("Lưu thông tin hồ sơ") {
                        var s = viewModel.userSession
                        s.displayName = name
                        s.email = email
                        s.phoneNumber = phone
                        s.unit = unit
                        s.department = department
                        s.isLoggedIn = true
                        viewModel.saveUserSession(s)
                        viewModel.statusBanner = "Đã lưu hồ sơ cán bộ"
                    }
                    .foregroundColor(AppColors.forestGreenMain)
                }

                Section("Công cụ & Cài đặt") {
                    Button(action: onOpenSettings) {
                        Label("Cài đặt ứng dụng & Watermark", systemImage: "gearshape.fill")
                    }
                    Button(action: onOpenConverter) {
                        Label("Chuyển đổi tọa độ VN-2000", systemImage: "globe.asia.australia.fill")
                    }
                    Button(action: onOpenNtrip) {
                        Label("Cấu hình NTRIP / DGPS", systemImage: "antenna.radiowaves.left.and.right")
                    }
                    Button {
                        viewModel.syncAllPending()
                    } label: {
                        Label("Đồng bộ dữ liệu lên Firebase", systemImage: "icloud.and.arrow.up.fill")
                    }
                }

                Section("Thông tin phiên bản") {
                    HStack {
                        Text("Phiên bản iOS")
                        Spacer()
                        Text("1.22 (Build 22)").foregroundColor(.secondary)
                    }
                    HStack {
                        Text("Mã thiết bị")
                        Spacer()
                        Text(viewModel.repository.prefs.getDeviceId())
                            .font(.caption2)
                            .foregroundColor(.secondary)
                            .lineLimit(1)
                    }
                }
            }
            .navigationTitle("Hồ sơ & Hệ thống")
            .onAppear {
                let s = viewModel.userSession
                name = s.displayName
                email = s.email
                phone = s.phoneNumber
                unit = s.unit
                department = s.department
            }
        }
    }
}
