import SwiftUI

struct NtripSettingsView: View {
    @StateObject private var vm = NtripSettingsViewModel()
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        Form {
            Section("Lưu ý nền tảng iOS") {
                Text("Apple CoreLocation không mở dữ liệu GNSS carrier phase thô. NTRIP vẫn hỗ trợ kiểm tra kết nối TCP/RTCM3 từ trạm Base.")
                    .font(.caption)
                    .foregroundColor(.secondary)
            }
            Section("Cấu hình máy chủ NTRIP") {
                Toggle("Bật chế độ DGPS / NTRIP", isOn: $vm.config.enableDgps)
                TextField("Host / IP", text: $vm.config.host)
                    .textInputAutocapitalization(.never)
                TextField("Cổng (Port)", value: $vm.config.port, format: .number)
                    .keyboardType(.numberPad)
                TextField("Mountpoint", text: $vm.config.mountPoint)
                    .textInputAutocapitalization(.never)
                TextField("Tài khoản", text: $vm.config.username)
                    .textInputAutocapitalization(.never)
                SecureField("Mật khẩu", text: $vm.config.password)
            }
            Section("Trạng thái") {
                HStack {
                    Text("Kết nối:")
                    Spacer()
                    Text(vm.client.status.rawValue)
                        .foregroundColor(vm.client.status == .connected ? AppColors.forestGreenMain : .secondary)
                }
                Text(vm.client.statusDetail).font(.caption).foregroundColor(.secondary)
                Text("Đã nhận: \(vm.client.bytesReceived) bytes").font(.caption)
                Button(vm.client.status == .connected ? "Ngắt kết nối" : "Kết nối & Kiểm tra") {
                    vm.toggleConnection()
                }
            }
        }
        .navigationTitle("Cài đặt NTRIP")
        .toolbar {
            ToolbarItem(placement: .cancellationAction) { Button("Đóng") { vm.save(); dismiss() } }
        }
    }
}
