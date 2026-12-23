import SwiftUI

struct ActivationKeySheet: View {
    @EnvironmentObject private var viewModel: MainViewModel
    @Environment(\.dismiss) private var dismiss

    let hint: String
    @State private var keyText = ""
    @State private var isChecking = false
    @State private var errorMsg: String?

    var body: some View {
        NavigationStack {
            Form {
                if !hint.isEmpty {
                    Section {
                        Text(hint).font(.caption).foregroundColor(.secondary)
                    }
                }
                Section("Mã kích hoạt") {
                    TextField("Nhập mã Key (VD: BVR-XXXX-...)", text: $keyText)
                        .textInputAutocapitalization(.characters)
                    if let errorMsg {
                        Text(errorMsg).font(.caption).foregroundColor(.red)
                    }
                    Button {
                        verify()
                    } label: {
                        if isChecking {
                            ProgressView()
                        } else {
                            Text("Xác thực & Kích hoạt")
                                .frame(maxWidth: .infinity)
                        }
                    }
                    .disabled(isChecking || keyText.trimmingCharacters(in: .whitespaces).isEmpty)
                }
                Section {
                    Button("Tiếp tục ở chế độ Ngoại tuyến") {
                        var s = viewModel.userSession
                        s.isOfflineMode = true
                        s.isLoggedIn = true
                        viewModel.saveUserSession(s)
                        dismiss()
                    }
                }
            }
            .navigationTitle("Kích hoạt Key")
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Đóng") { dismiss() } }
            }
        }
    }

    private func verify() {
        isChecking = true
        errorMsg = nil
        let deviceId = viewModel.repository.prefs.getDeviceId()
        let userInfo: [String: String] = [
            "name": viewModel.userSession.displayName,
            "email": viewModel.userSession.email,
            "phone": viewModel.userSession.phoneNumber,
            "unit": viewModel.userSession.unit,
            "dept": viewModel.userSession.department
        ]
        Task {
            let result = await CloudSyncRepository.shared.verifyActivationKey(
                key: keyText,
                deviceId: deviceId,
                isLogin: true,
                userInfo: userInfo
            )
            isChecking = false
            if result.isValid {
                var s = viewModel.userSession
                s.registrationKey = keyText.trimmingCharacters(in: .whitespaces)
                s.expiryDate = result.message ?? ""
                s.permissions = result.permissions
                s.autoGpx = result.autoGpx
                s.canSync = result.canSync
                s.isOfflineMode = false
                s.isLoggedIn = true
                if !result.registeredName.isEmpty { s.displayName = result.registeredName }
                if !result.registeredEmail.isEmpty { s.email = result.registeredEmail }
                if !result.registeredPhone.isEmpty { s.phoneNumber = result.registeredPhone }
                if !result.registeredUnit.isEmpty { s.unit = result.registeredUnit }
                if !result.registeredDept.isEmpty { s.department = result.registeredDept }
                viewModel.saveUserSession(s)
                viewModel.statusBanner = "Kích hoạt thành công! Hạn dùng: \(s.expiryDate)"
                dismiss()
            } else {
                errorMsg = result.message ?? "Mã Key không hợp lệ."
            }
        }
    }
}
