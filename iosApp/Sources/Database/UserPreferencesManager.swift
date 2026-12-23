import Foundation
import Security
import UIKit

final class UserPreferencesManager {
    private let defaults = UserDefaults.standard

    private enum Keys {
        static let activeCoordSystem = "active_coordinate_system"
        static let vn2000Province = "vn2000_province_name"
        static let vn2000CentralMeridian = "vn2000_central_meridian"
        static let vn2000ZoneDegrees = "vn2000_zone_degrees"
        static let userSession = "user_session_json"
        static let deviceId = "bvr_device_id"
        static let hasAcceptedDisclosure = "has_accepted_permission_disclosure"
        static let distanceUnit = "distance_unit"
        static let areaUnit = "area_unit"
        static let gpsFilterDistance = "gps_filter_distance"
        static let trackingIntervalSeconds = "tracking_interval_seconds"
        static let antennaHeight = "antenna_height"
        static let keepScreenOn = "keep_screen_on"
        static let defaultIncidentLeader = "default_incident_leader"
        static let defaultIncidentField = "default_incident_field"
        static let watermarkSettings = "watermark_settings_json"
        static let ntripConfig = "ntrip_config_json"
        static let mapBaseStyle = "map_base_style"
        static let showDataLabelsGlobal = "show_data_labels_global"
        static let showGisLabelsGlobal = "show_gis_labels_global"
        static let showPointsGlobal = "show_points_global"
        static let showTracklogsGlobal = "show_tracklogs_global"
        static let showPolygonsGlobal = "show_polygons_global"
        static let showIncidentsGlobal = "show_incidents_global"
        static let showFloraFaunaGlobal = "show_flora_fauna_global"
        static let showNaturalImpactGlobal = "show_natural_impact_global"
        static let showDailyJournalsGlobal = "show_daily_journals_global"
    }

    var activeCoordinateSystem: String {
        get { defaults.string(forKey: Keys.activeCoordSystem) ?? "-1001" }
        set { defaults.set(newValue, forKey: Keys.activeCoordSystem) }
    }

    var vn2000ProvinceName: String {
        get { defaults.string(forKey: Keys.vn2000Province) ?? "UTM Zone 48N" }
        set { defaults.set(newValue, forKey: Keys.vn2000Province) }
    }

    var vn2000CentralMeridian: Double {
        get {
            let v = defaults.double(forKey: Keys.vn2000CentralMeridian)
            return v == 0 ? 105.0 : v
        }
        set { defaults.set(newValue, forKey: Keys.vn2000CentralMeridian) }
    }

    var vn2000ZoneDegrees: Int {
        get {
            let v = defaults.integer(forKey: Keys.vn2000ZoneDegrees)
            return (v == 3 || v == 6) ? v : 6
        }
        set { defaults.set(newValue, forKey: Keys.vn2000ZoneDegrees) }
    }

    var hasAcceptedDisclosure: Bool {
        get { defaults.bool(forKey: Keys.hasAcceptedDisclosure) }
        set { defaults.set(newValue, forKey: Keys.hasAcceptedDisclosure) }
    }

    var distanceUnit: String {
        get { defaults.string(forKey: Keys.distanceUnit) ?? "m" }
        set { defaults.set(newValue, forKey: Keys.distanceUnit) }
    }

    var areaUnit: String {
        get { defaults.string(forKey: Keys.areaUnit) ?? "ha" }
        set { defaults.set(newValue, forKey: Keys.areaUnit) }
    }

    var gpsFilterDistance: Float {
        get {
            let v = defaults.float(forKey: Keys.gpsFilterDistance)
            return v > 0 ? v : 5.0
        }
        set { defaults.set(newValue, forKey: Keys.gpsFilterDistance) }
    }

    var trackingIntervalSeconds: Int {
        get {
            let v = defaults.integer(forKey: Keys.trackingIntervalSeconds)
            return v > 0 ? v : 5
        }
        set { defaults.set(newValue, forKey: Keys.trackingIntervalSeconds) }
    }

    var antennaHeight: Double {
        get { defaults.double(forKey: Keys.antennaHeight) }
        set { defaults.set(newValue, forKey: Keys.antennaHeight) }
    }

    var keepScreenOn: Bool {
        get { defaults.object(forKey: Keys.keepScreenOn) as? Bool ?? true }
        set { defaults.set(newValue, forKey: Keys.keepScreenOn) }
    }

    var defaultIncidentLeader: String {
        get { defaults.string(forKey: Keys.defaultIncidentLeader) ?? "" }
        set { defaults.set(newValue, forKey: Keys.defaultIncidentLeader) }
    }

    var defaultIncidentField: String {
        get { defaults.string(forKey: Keys.defaultIncidentField) ?? "Lâm nghiệp" }
        set { defaults.set(newValue, forKey: Keys.defaultIncidentField) }
    }

    var mapBaseStyle: String {
        get { defaults.string(forKey: Keys.mapBaseStyle) ?? "SATELLITE" }
        set { defaults.set(newValue, forKey: Keys.mapBaseStyle) }
    }

    var showDataLabelsGlobal: Bool {
        get { defaults.object(forKey: Keys.showDataLabelsGlobal) as? Bool ?? true }
        set { defaults.set(newValue, forKey: Keys.showDataLabelsGlobal) }
    }

    var showGisLabelsGlobal: Bool {
        get { defaults.object(forKey: Keys.showGisLabelsGlobal) as? Bool ?? true }
        set { defaults.set(newValue, forKey: Keys.showGisLabelsGlobal) }
    }

    var showPointsGlobal: Bool {
        get { defaults.object(forKey: Keys.showPointsGlobal) as? Bool ?? true }
        set { defaults.set(newValue, forKey: Keys.showPointsGlobal) }
    }

    var showTracklogsGlobal: Bool {
        get { defaults.object(forKey: Keys.showTracklogsGlobal) as? Bool ?? true }
        set { defaults.set(newValue, forKey: Keys.showTracklogsGlobal) }
    }

    var showPolygonsGlobal: Bool {
        get { defaults.object(forKey: Keys.showPolygonsGlobal) as? Bool ?? true }
        set { defaults.set(newValue, forKey: Keys.showPolygonsGlobal) }
    }

    var showIncidentsGlobal: Bool {
        get { defaults.object(forKey: Keys.showIncidentsGlobal) as? Bool ?? true }
        set { defaults.set(newValue, forKey: Keys.showIncidentsGlobal) }
    }

    var showFloraFaunaGlobal: Bool {
        get { defaults.object(forKey: Keys.showFloraFaunaGlobal) as? Bool ?? true }
        set { defaults.set(newValue, forKey: Keys.showFloraFaunaGlobal) }
    }

    var showNaturalImpactGlobal: Bool {
        get { defaults.object(forKey: Keys.showNaturalImpactGlobal) as? Bool ?? true }
        set { defaults.set(newValue, forKey: Keys.showNaturalImpactGlobal) }
    }

    var showDailyJournalsGlobal: Bool {
        get { defaults.object(forKey: Keys.showDailyJournalsGlobal) as? Bool ?? true }
        set { defaults.set(newValue, forKey: Keys.showDailyJournalsGlobal) }
    }

    func loadUserSession() -> UserSession {
        guard let data = defaults.data(forKey: Keys.userSession),
              let session = try? JSONDecoder().decode(UserSession.self, from: data) else {
            return UserSession()
        }
        return session
    }

    func saveUserSession(_ session: UserSession) {
        if let data = try? JSONEncoder().encode(session) {
            defaults.set(data, forKey: Keys.userSession)
        }
    }

    func loadWatermarkSettings() -> WatermarkSettings {
        guard let data = defaults.data(forKey: Keys.watermarkSettings),
              let settings = try? JSONDecoder().decode(WatermarkSettings.self, from: data) else {
            return WatermarkSettings()
        }
        return settings
    }

    func saveWatermarkSettings(_ settings: WatermarkSettings) {
        if let data = try? JSONEncoder().encode(settings) {
            defaults.set(data, forKey: Keys.watermarkSettings)
        }
    }

    func getNtripConfig() -> NtripConfig {
        guard let data = defaults.data(forKey: Keys.ntripConfig),
              let config = try? JSONDecoder().decode(NtripConfig.self, from: data) else {
            return NtripConfig()
        }
        return config
    }

    func saveNtripConfig(_ config: NtripConfig) {
        if let data = try? JSONEncoder().encode(config) {
            defaults.set(data, forKey: Keys.ntripConfig)
        }
    }

    func getDeviceId() -> String {
        if let existing = defaults.string(forKey: Keys.deviceId), !existing.isEmpty {
            return existing
        }
        let vendorId = UIDevice.current.identifierForVendor?.uuidString ?? UUID().uuidString
        let stableId = "ios-\(vendorId)"
        defaults.set(stableId, forKey: Keys.deviceId)
        return stableId
    }
}
