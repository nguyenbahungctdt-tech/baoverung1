import Foundation
import Combine
import UIKit
import FirebaseDatabase

@MainActor
final class MainViewModel: ObservableObject {
    let repository = SurveyRepository()
    let trackingService = LocationTrackingService.shared
    let cloudSync = CloudSyncRepository.shared

    @Published var userSession: UserSession
    @Published var activeCoordSystemId: String
    @Published var vn2000Province: String
    @Published var vn2000CentralMeridian: Double
    @Published var vn2000ZoneDegrees: Int
    @Published var mapBaseStyle: String
    @Published var keepScreenOn: Bool

    @Published var waypoints: [WaypointEntity] = []
    @Published var trackLogs: [TrackLogEntity] = []
    @Published var polygons: [PolygonEntity] = []
    @Published var patrolLogs: [PatrolLogEntity] = []
    @Published var dailyJournals: [DailyJournalEntity] = []
    @Published var floraFaunaLogs: [FloraFaunaLogEntity] = []
    @Published var naturalImpactLogs: [NaturalImpactLogEntity] = []
    @Published var gisLayers: [GisLayerEntity] = []
    @Published var pendingEmails: [EmailQueueEntity] = []

    @Published var is3DMode: Bool = false
    @Published var showTracklogDialog: Bool = false
    @Published var showAddWaypointSheet: Bool = false
    @Published var showPermissionDisclosure: Bool = false
    @Published var showKeyPromptSheet: Bool = false
    @Published var keyPromptHint: String = ""
    @Published var statusBanner: String?

    @Published var showDataLabelsGlobal: Bool
    @Published var showGisLabelsGlobal: Bool
    @Published var showPointsGlobal: Bool
    @Published var showTracklogsGlobal: Bool
    @Published var showPolygonsGlobal: Bool
    @Published var showIncidentsGlobal: Bool
    @Published var showFloraFaunaGlobal: Bool
    @Published var showNaturalImpactGlobal: Bool
    @Published var showDailyJournalsGlobal: Bool

    private var monitoredKey: String?
    private var keyObserverHandle: DatabaseHandle?

    init() {
        let prefs = repository.prefs
        userSession = prefs.loadUserSession()
        activeCoordSystemId = prefs.activeCoordinateSystem
        vn2000Province = prefs.vn2000ProvinceName
        vn2000CentralMeridian = prefs.vn2000CentralMeridian
        vn2000ZoneDegrees = prefs.vn2000ZoneDegrees
        mapBaseStyle = prefs.mapBaseStyle
        keepScreenOn = prefs.keepScreenOn

        showDataLabelsGlobal = prefs.showDataLabelsGlobal
        showGisLabelsGlobal = prefs.showGisLabelsGlobal
        showPointsGlobal = prefs.showPointsGlobal
        showTracklogsGlobal = prefs.showTracklogsGlobal
        showPolygonsGlobal = prefs.showPolygonsGlobal
        showIncidentsGlobal = prefs.showIncidentsGlobal
        showFloraFaunaGlobal = prefs.showFloraFaunaGlobal
        showNaturalImpactGlobal = prefs.showNaturalImpactGlobal
        showDailyJournalsGlobal = prefs.showDailyJournalsGlobal

        showPermissionDisclosure = !prefs.hasAcceptedDisclosure
        refreshAllData()
        applyKeepScreenOn()
    }

    func refreshAllData() {
        waypoints = repository.loadAllWaypoints()
        trackLogs = repository.loadAllTracks()
        polygons = repository.loadAllPolygons()
        patrolLogs = repository.loadAllPatrols()
        dailyJournals = repository.loadAllJournals()
        floraFaunaLogs = repository.loadAllFloraFauna()
        naturalImpactLogs = repository.loadAllNaturalImpacts()
        gisLayers = repository.loadAllGisLayers()
        pendingEmails = repository.loadPendingEmails()
    }

    var activeCoordinateSystem: CoordinateSystem {
        CoordinateSystemConverter.shared.getActiveSystem(
            id: activeCoordSystemId,
            cm: vn2000CentralMeridian,
            zd: vn2000ZoneDegrees,
            province: vn2000Province
        )
    }

    func updateCoordinateSystem(_ system: CoordinateSystem) {
        activeCoordSystemId = system.id
        vn2000Province = system.name
        vn2000CentralMeridian = system.centralMeridian
        vn2000ZoneDegrees = system.zoneDegrees
        repository.prefs.activeCoordinateSystem = system.id
        repository.prefs.vn2000ProvinceName = system.name
        repository.prefs.vn2000CentralMeridian = system.centralMeridian
        repository.prefs.vn2000ZoneDegrees = system.zoneDegrees
    }

    func acceptPermissionDisclosure() {
        repository.prefs.hasAcceptedDisclosure = true
        showPermissionDisclosure = false
        trackingService.requestWhenInUseAuthorization()
    }

    func applyKeepScreenOn() {
        UIApplication.shared.isIdleTimerDisabled = keepScreenOn
        repository.prefs.keepScreenOn = keepScreenOn
    }

    func saveUserSession(_ session: UserSession) {
        userSession = session
        repository.prefs.saveUserSession(session)
        if session.isActivated() {
            startKeyMonitoring(session.registrationKey)
        }
    }

    func logout() {
        stopKeyMonitoring()
        var cleared = UserSession()
        cleared.isLoggedIn = false
        saveUserSession(cleared)
    }

    func saveWaypoint(
        title: String,
        desc: String,
        lat: Double,
        lon: Double,
        altitude: Double = 0,
        accuracy: Float = 0,
        compartment: String = "",
        subCompartment: String = "",
        plot: String = "",
        forestOwner: String = "",
        photoPath: String? = nil
    ) {
        let vn = CoordinateSystemConverter.wgs84ToVn2000(lat: lat, lon: lon, cm: vn2000CentralMeridian, zd: vn2000ZoneDegrees)
        var wp = WaypointEntity(
            id: nil,
            title: title.isEmpty ? "Điểm mốc mới" : title,
            description: desc,
            latitude: lat,
            longitude: lon,
            altitude: altitude,
            vn2000X: vn.x,
            vn2000Y: vn.y,
            accuracy: accuracy,
            satellitesCount: accuracy > 0 && accuracy < 10 ? 12 : 6,
            photoPath: photoPath,
            userEmail: userSession.email,
            compartment: compartment,
            subCompartment: subCompartment,
            plot: plot,
            forestOwner: forestOwner
        )
        if let newId = try? repository.db.waypointDao.insert(wp) {
            wp.id = newId
            refreshAllData()
            statusBanner = "Đã lưu điểm mốc: \(wp.title)"
            if userSession.canSync && userSession.isActivated() {
                let sys = activeCoordinateSystem
                Task {
                    if await cloudSync.syncWaypoint(user: userSession, wp: wp, cm: sys.centralMeridian, province: vn2000Province, zone: sys.zoneDegrees, systemName: sys.name) {
                        try? repository.db.waypointDao.markSynced(id: newId)
                        refreshAllData()
                    }
                }
            }
        }
    }

    func savePatrolLog(_ entity: PatrolLogEntity) {
        let id = try? repository.db.patrolLogDao.upsert(entity)
        refreshAllData()
        statusBanner = "Đã lưu biên bản sự vụ"
        if let id, userSession.canSync && userSession.isActivated() {
            var copy = entity
            copy.id = id
            let sys = activeCoordinateSystem
            Task {
                if await cloudSync.syncPatrol(user: userSession, p: copy, cm: sys.centralMeridian, province: vn2000Province, zone: sys.zoneDegrees, systemName: sys.name) {
                    try? repository.db.patrolLogDao.markSynced(id: id)
                    refreshAllData()
                }
            }
        }
    }

    func saveDailyJournal(_ entity: DailyJournalEntity) {
        _ = try? repository.db.dailyJournalDao.upsert(entity)
        refreshAllData()
        statusBanner = "Đã lưu nhật ký tuần tra"
    }

    func saveFloraFauna(_ entity: FloraFaunaLogEntity) {
        _ = try? repository.db.floraFaunaLogDao.upsert(entity)
        refreshAllData()
        statusBanner = "Đã lưu ghi nhận ĐTV"
    }

    func saveNaturalImpact(_ entity: NaturalImpactLogEntity) {
        _ = try? repository.db.naturalImpactLogDao.upsert(entity)
        refreshAllData()
        statusBanner = "Đã lưu ghi nhận tác động thiên nhiên"
    }

    func stopAndSaveGpxTracking(title: String) {
        if let saved = trackingService.stopAndSaveTracking(title: title, userEmail: userSession.email) {
            refreshAllData()
            statusBanner = String(format: "Đã lưu tracklog %.1f m", saved.totalDistanceMeters)
        }
    }

    func importGisLayer(url: URL) {
        do {
            let layer = try repository.importGisFile(url: url)
            refreshAllData()
            statusBanner = "Đã nạp lớp GIS: \(layer.name) (\(layer.fileType))"
        } catch {
            statusBanner = "Lỗi nạp lớp GIS: \(error.localizedDescription)"
        }
    }

    func toggleGisLayerVisibility(_ layer: GisLayerEntity) {
        var updated = layer
        updated.isVisible.toggle()
        try? repository.db.gisLayerDao.update(updated)
        refreshAllData()
    }

    func updateGisLayerOpacity(_ layer: GisLayerEntity, opacity: Float) {
        var updated = layer
        updated.opacity = opacity
        try? repository.db.gisLayerDao.update(updated)
        refreshAllData()
    }

    func deleteGisLayer(_ layer: GisLayerEntity) {
        guard let id = layer.id else { return }
        try? repository.db.gisLayerDao.delete(id: id)
        refreshAllData()
    }

    func syncAllPending() {
        guard userSession.isActivated() && userSession.canSync else {
            keyPromptHint = "Vui lòng kích hoạt mã Key để đồng bộ dữ liệu lên máy chủ."
            showKeyPromptSheet = true
            return
        }
        let sys = activeCoordinateSystem
        Task {
            var count = 0
            for wp in waypoints where !wp.isSynced {
                if let id = wp.id, await cloudSync.syncWaypoint(user: userSession, wp: wp, cm: sys.centralMeridian, province: vn2000Province, zone: sys.zoneDegrees, systemName: sys.name) {
                    try? repository.db.waypointDao.markSynced(id: id)
                    count += 1
                }
            }
            for trk in trackLogs where !trk.isSynced {
                if let id = trk.id, await cloudSync.syncTrack(user: userSession, trk: trk, cm: sys.centralMeridian, province: vn2000Province, zone: sys.zoneDegrees, systemName: sys.name) {
                    try? repository.db.trackLogDao.markSynced(id: id)
                    count += 1
                }
            }
            for p in patrolLogs where !p.isSynced {
                if let id = p.id, await cloudSync.syncPatrol(user: userSession, p: p, cm: sys.centralMeridian, province: vn2000Province, zone: sys.zoneDegrees, systemName: sys.name) {
                    try? repository.db.patrolLogDao.markSynced(id: id)
                    count += 1
                }
            }
            refreshAllData()
            statusBanner = "Đã đồng bộ \(count) bản ghi lên Firebase."
        }
    }

    func startKeyMonitoring(_ key: String) {
        guard monitoredKey != key else { return }
        stopKeyMonitoring()
        monitoredKey = key
        keyObserverHandle = cloudSync.observeActivationKey(key: key) { [weak self] isActive, canSync in
            Task { @MainActor in
                guard let self else { return }
                if !isActive {
                    self.statusBanner = "Mã Key đã bị khóa trên hệ thống!"
                    self.logout()
                } else {
                    self.userSession.canSync = canSync
                    self.repository.prefs.saveUserSession(self.userSession)
                }
            }
        }
    }

    func stopKeyMonitoring() {
        if let key = monitoredKey, let handle = keyObserverHandle {
            cloudSync.removeObserver(key: key, handle: handle)
        }
        monitoredKey = nil
        keyObserverHandle = nil
    }
}
