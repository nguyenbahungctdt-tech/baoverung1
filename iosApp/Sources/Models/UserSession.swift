import Foundation

struct UserSession: Codable, Equatable {
    var userId: String = ""
    var displayName: String = ""
    var email: String = ""
    var phoneNumber: String = ""
    var unit: String = ""
    var department: String = ""
    var registrationKey: String = ""
    var expiryDate: String = ""
    var permissions: String = "FULL" // FULL, VIEW_ONLY, SURVEY_ONLY
    var loginTimestamp: Int64 = 0
    var photoUrl: String = ""
    var autoGpx: Bool = false
    var canSync: Bool = true
    var isLoggedIn: Bool = false
    var isOfflineMode: Bool = false

    func isActivated() -> Bool {
        !isOfflineMode && !registrationKey.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
    }

    func isProfileFilled() -> Bool {
        let name = displayName.trimmingCharacters(in: .whitespacesAndNewlines)
        let mail = email.trimmingCharacters(in: .whitespacesAndNewlines)
        let phone = phoneNumber.trimmingCharacters(in: .whitespacesAndNewlines)
        let u = unit.trimmingCharacters(in: .whitespacesAndNewlines)
        let d = department.trimmingCharacters(in: .whitespacesAndNewlines)
        return !name.isEmpty && name != "Khách"
            && !mail.isEmpty && mail != "khach@daithanhforest.vn"
            && !phone.isEmpty
            && !u.isEmpty && u != "BQL/Công ty/ KL"
            && !d.isEmpty && d != "Trạm/Phân trường/Tổ/Đội"
    }

    func effectiveName() -> String {
        displayName.isEmpty ? "Khách" : displayName
    }

    func effectiveUnit() -> String {
        unit.isEmpty ? "BQL/Công ty/ KL" : unit
    }

    func effectiveDepartment() -> String {
        department.isEmpty ? "Trạm/Phân trường/Tổ/Đội" : department
    }

    func isComplete() -> Bool {
        if isOfflineMode { return true }
        return !email.isEmpty && !displayName.isEmpty && !phoneNumber.isEmpty && !unit.isEmpty && !registrationKey.isEmpty
    }
}
