import Foundation
import FirebaseCore
import FirebaseDatabase
import FirebaseStorage

struct KeyValidationResult {
    var isValid: Bool
    var message: String? = nil
    var permissions: String = "FULL"
    var autoGpx: Bool = false
    var canSync: Bool = true
    var isNetworkError: Bool = false
    var isNewActivation: Bool = false
    var registeredName: String = ""
    var registeredEmail: String = ""
    var registeredPhone: String = ""
    var registeredUnit: String = ""
    var registeredDept: String = ""
}

final class CloudSyncRepository {
    static let shared = CloudSyncRepository()

    private var isFirebaseReady: Bool {
        FirebaseApp.app() != nil
    }

    private func dbRef() -> DatabaseReference? {
        guard isFirebaseReady else { return nil }
        return Database.database().reference()
    }

    private func storageRef() -> StorageReference? {
        guard isFirebaseReady else { return nil }
        return Storage.storage().reference()
    }

    private init() {}

    func sanitizeKey(_ input: String) -> String {
        input.trimmingCharacters(in: .whitespacesAndNewlines)
            .replacingOccurrences(of: ".", with: "_")
            .replacingOccurrences(of: "#", with: "_")
            .replacingOccurrences(of: "$", with: "_")
            .replacingOccurrences(of: "[", with: "_")
            .replacingOccurrences(of: "]", with: "_")
            .replacingOccurrences(of: "/", with: "-")
    }

    private func buildOfficerKey(unit: String, dept: String, name: String, fallback: String = "CanBo") -> String {
        let raw = "\(unit.trimmingCharacters(in: .whitespaces))_\(dept.trimmingCharacters(in: .whitespaces))_\(name.trimmingCharacters(in: .whitespaces))"
        let clean = sanitizeKey(raw)
        return clean.isEmpty ? fallback : clean
    }

    private func uploadPhotoFiles(localPaths: String?, remotePrefix: String) async -> String? {
        guard let storage = storageRef(), let localPaths, !localPaths.isEmpty else { return nil }
        let paths = PhotoAttachmentScanner.splitPaths(localPaths)
        var urls: [String] = []
        for (idx, path) in paths.enumerated() {
            let fileURL = URL(fileURLWithPath: path)
            guard FileManager.default.fileExists(atPath: fileURL.path) else { continue }
            let remotePath = paths.count > 1 ? "\(remotePrefix)_\(idx).jpg" : "\(remotePrefix).jpg"
            let ref = storage.child(remotePath)
            do {
                _ = try await ref.putFileAsync(from: fileURL)
                let downloadURL = try await ref.downloadURL()
                urls.append(downloadURL.absoluteString)
            } catch {
                print("[CloudSync] Upload photo failed: \(error.localizedDescription)")
            }
        }
        return urls.isEmpty ? nil : urls.joined(separator: "|")
    }

    func updatePersonnelInfo(user: UserSession) async {
        guard let ref = dbRef() else { return }
        let officerKey = buildOfficerKey(unit: user.unit, dept: user.department, name: user.displayName)
        let payload: [String: Any] = [
            "name": user.displayName,
            "phone": user.phoneNumber,
            "email": user.email,
            "unit": user.unit,
            "department": user.department,
            "registrationKey": user.registrationKey,
            "lastActive": Int64(Date().timeIntervalSince1970 * 1000),
            "permissions": user.permissions,
            "canSync": user.canSync,
            "platform": "iOS"
        ]
        try? await ref.child("GlobalOfficers").child(officerKey).setValue(payload)
    }

    func syncWaypoint(user: UserSession, wp: WaypointEntity, cm: Double, province: String, zone: Int, systemName: String = "VN2000") async -> Bool {
        guard !user.isOfflineMode, let ref = dbRef(), let id = wp.id else { return false }
        let dateStr = ReportNamingHelper.formatDayKey(wp.timestampUtc)
        let sUnit = sanitizeKey(user.unit).isEmpty ? "DonVi" : sanitizeKey(user.unit)
        let sOfficer = sanitizeKey(user.displayName).isEmpty ? "CanBo" : sanitizeKey(user.displayName)
        let path = "Units/\(sUnit)/\(sOfficer)/Surveys/\(dateStr)/Waypoints/\(id)"

        let cleanOfficer = ReportNamingHelper.cleanOfficerName(user.displayName)
        let remotePrefix = "SurveyMedia/\(sUnit)/\(sOfficer)/\(dateStr)/diemmoc_\(cleanOfficer)_\(ReportNamingHelper.formatDate(wp.timestampUtc))_id\(id)"
        let cloudPhotoUrl = await uploadPhotoFiles(localPaths: wp.photoPath, remotePrefix: remotePrefix)

        let data: [String: Any] = [
            "id": id,
            "title": wp.title,
            "description": wp.description,
            "latitude": wp.latitude,
            "longitude": wp.longitude,
            "altitude": wp.altitude,
            "vn2000X": wp.vn2000X,
            "vn2000Y": wp.vn2000Y,
            "coordSystem": systemName,
            "centralMeridian": cm,
            "province": province,
            "timestamp": wp.timestampUtc,
            "photoUrl": cloudPhotoUrl ?? (wp.photoPath ?? ""),
            "displayColorHex": wp.displayColorHex,
            "department": user.department,
            "compartment": wp.compartment,
            "subCompartment": wp.subCompartment,
            "plot": wp.plot,
            "forestOwner": wp.forestOwner
        ]
        do {
            try await ref.child(path).setValue(data)
            await updatePersonnelInfo(user: user)
            return true
        } catch {
            print("[CloudSync] WP sync error: \(error.localizedDescription)")
            return false
        }
    }

    func syncTrack(user: UserSession, trk: TrackLogEntity, cm: Double, province: String, zone: Int, systemName: String = "VN2000") async -> Bool {
        guard !user.isOfflineMode, let ref = dbRef(), let id = trk.id else { return false }
        let dateStr = ReportNamingHelper.formatDayKey(trk.startTimeUtc)
        let sUnit = sanitizeKey(user.unit).isEmpty ? "DonVi" : sanitizeKey(user.unit)
        let sOfficer = sanitizeKey(user.displayName).isEmpty ? "CanBo" : sanitizeKey(user.displayName)
        let path = "Units/\(sUnit)/\(sOfficer)/Surveys/\(dateStr)/Tracks/\(id)"

        let data: [String: Any] = [
            "id": id,
            "title": trk.title,
            "startTime": trk.startTimeUtc,
            "endTime": trk.endTimeUtc,
            "distance": trk.totalDistanceMeters,
            "pointsJson": trk.pointsJson,
            "coordSystem": systemName,
            "centralMeridian": cm,
            "province": province,
            "category": trk.category,
            "displayColorHex": trk.displayColorHex,
            "department": user.department
        ]
        do {
            try await ref.child(path).setValue(data)
            await updatePersonnelInfo(user: user)
            return true
        } catch {
            return false
        }
    }

    func syncPatrol(user: UserSession, p: PatrolLogEntity, cm: Double, province: String, zone: Int, systemName: String = "VN2000") async -> Bool {
        guard !user.isOfflineMode, let ref = dbRef(), let id = p.id else { return false }
        let dateStr = ReportNamingHelper.formatDayKey(p.discoveryTimeUtc)
        let sUnit = sanitizeKey(user.unit).isEmpty ? "DonVi" : sanitizeKey(user.unit)
        let sOfficer = sanitizeKey(user.displayName).isEmpty ? "CanBo" : sanitizeKey(user.displayName)
        let cleanOfficer = ReportNamingHelper.cleanOfficerName(user.displayName)
        let path = "Units/\(sUnit)/\(sOfficer)/Surveys/\(dateStr)/Patrols/\(id)"

        let remotePrefix = "SurveyMedia/\(sUnit)/\(sOfficer)/\(dateStr)/bienban_suvu_\(cleanOfficer)_\(ReportNamingHelper.formatDate(p.discoveryTimeUtc))_id\(id)"
        let cloudPhotoUrl = await uploadPhotoFiles(localPaths: p.photoPath, remotePrefix: remotePrefix)

        let data: [String: Any] = [
            "id": id,
            "incidentType": p.incidentType,
            "discoveryTime": p.discoveryTimeUtc,
            "latitude": p.latitude,
            "longitude": p.longitude,
            "altitude": p.altitude,
            "vn2000X": p.vn2000X,
            "vn2000Y": p.vn2000Y,
            "leaderName": p.leaderName,
            "violationField": p.violationField,
            "violationLocation": p.violationLocation,
            "violatorName": p.violatorName,
            "confiscatedTools": p.confiscatedTools,
            "confiscatedVolume": p.confiscatedVolume,
            "onSiteAction": p.onSiteAction,
            "onSiteRecordings": p.onSiteRecordings,
            "notes": p.notes,
            "photoUrl": cloudPhotoUrl ?? (p.photoPath ?? ""),
            "coordSystem": systemName,
            "centralMeridian": cm,
            "province": p.province.isEmpty ? province : p.province,
            "district": p.district,
            "commune": p.commune,
            "compartment": p.compartment,
            "subCompartment": p.subCompartment,
            "plot": p.plot,
            "department": user.department
        ]
        do {
            try await ref.child(path).setValue(data)
            await updatePersonnelInfo(user: user)
            return true
        } catch {
            return false
        }
    }

    func verifyActivationKey(
        key: String,
        deviceId: String,
        isLogin: Bool = false,
        userInfo: [String: String]? = nil
    ) async -> KeyValidationResult {
        guard let ref = dbRef() else {
            return KeyValidationResult(isValid: false, message: "Firebase chưa được cấu hình (thiếu GoogleService-Info.plist).", isNetworkError: true)
        }
        let cleanKey = key.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !cleanKey.isEmpty else {
            return KeyValidationResult(isValid: false, message: "Vui lòng nhập mã Key.")
        }
        do {
            let snap = try await ref.child("ActivationKeys").child(cleanKey).getData()
            guard snap.exists(), let dict = snap.value as? [String: Any] else {
                return KeyValidationResult(isValid: false, message: "Mã Key không tồn tại trên hệ thống!")
            }
            let expiry = (dict["expiryTimestamp"] as? NSNumber)?.int64Value ?? 0
            let active = (dict["isActive"] as? Bool) ?? false
            let perms = (dict["permissions"] as? String) ?? "FULL"
            let boundId = (dict["deviceId"] as? String) ?? ""
            let autoGpx = (dict["autoGpx"] as? Bool) ?? false
            let canSync = (dict["canSync"] as? Bool) ?? true
            let dateStr = DateFormatter.localizedString(from: Date(timeIntervalSince1970: Double(expiry) / 1000.0), dateStyle: .short, timeStyle: .none)

            if !active { return KeyValidationResult(isValid: false, message: "Key bị khóa!") }
            if Int64(Date().timeIntervalSince1970 * 1000) > expiry {
                return KeyValidationResult(isValid: false, message: "Key hết hạn (\(dateStr))!")
            }

            let rName = (dict["registeredName"] as? String) ?? ""
            let rEmail = (dict["registeredEmail"] as? String) ?? ""
            let rPhone = (dict["registeredPhone"] as? String) ?? ""
            let rUnit = (dict["registeredUnit"] as? String) ?? ""
            let rDept = (dict["registeredDept"] as? String) ?? ""

            if boundId.isEmpty && isLogin {
                var updates: [String: Any] = ["deviceId": deviceId]
                if let u = userInfo {
                    updates["registeredName"] = u["name"] ?? ""
                    updates["registeredEmail"] = u["email"] ?? ""
                    updates["registeredPhone"] = u["phone"] ?? ""
                    updates["registeredUnit"] = u["unit"] ?? ""
                    updates["registeredDept"] = u["dept"] ?? ""
                }
                try await ref.child("ActivationKeys").child(cleanKey).updateChildValues(updates)
                return KeyValidationResult(
                    isValid: true, message: dateStr, permissions: perms, autoGpx: autoGpx, canSync: canSync,
                    isNewActivation: true,
                    registeredName: userInfo?["name"] ?? rName,
                    registeredEmail: userInfo?["email"] ?? rEmail,
                    registeredPhone: userInfo?["phone"] ?? rPhone,
                    registeredUnit: userInfo?["unit"] ?? rUnit,
                    registeredDept: userInfo?["dept"] ?? rDept
                )
            }

            if !boundId.isEmpty && boundId != deviceId {
                return KeyValidationResult(isValid: false, message: "Key đã được gắn với thiết bị khác!")
            }

            return KeyValidationResult(
                isValid: true, message: dateStr, permissions: perms, autoGpx: autoGpx, canSync: canSync,
                registeredName: rName, registeredEmail: rEmail, registeredPhone: rPhone,
                registeredUnit: rUnit, registeredDept: rDept
            )
        } catch {
            return KeyValidationResult(isValid: false, message: "Lỗi kết nối mạng: \(error.localizedDescription)", isNetworkError: true)
        }
    }

    func observeActivationKey(key: String, onUpdate: @escaping (Bool, Bool) -> Void) -> DatabaseHandle? {
        guard let ref = dbRef(), !key.isEmpty else { return nil }
        return ref.child("ActivationKeys").child(key).observe(.value) { snap in
            guard let dict = snap.value as? [String: Any] else { return }
            let isActive = dict["isActive"] as? Bool ?? false
            let canSync = dict["canSync"] as? Bool ?? true
            onUpdate(isActive, canSync)
        }
    }

    func removeObserver(key: String, handle: DatabaseHandle) {
        dbRef()?.child("ActivationKeys").child(key).removeObserver(withHandle: handle)
    }
}
