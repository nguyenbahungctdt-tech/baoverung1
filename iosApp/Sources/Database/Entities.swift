import Foundation
import GRDB

struct WaypointEntity: Codable, Identifiable, FetchableRecord, MutablePersistableRecord {
    static let databaseTableName = "waypoints"
    var id: Int64?
    var title: String
    var description: String
    var latitude: Double
    var longitude: Double
    var altitude: Double
    var vn2000X: Double
    var vn2000Y: Double
    var accuracy: Float
    var satellitesCount: Int
    var photoPath: String? = nil
    var displayOrder: Int = 0
    var timestampUtc: Int64 = Int64(Date().timeIntervalSince1970 * 1000)
    var userEmail: String
    var category: String = "Lâm nghiệp"
    var displayColorHex: String = "#FF1976D2"
    var isSynced: Bool = false
    var compartment: String = ""
    var subCompartment: String = ""
    var plot: String = ""
    var forestOwner: String = ""
    var iconType: String = ""

    mutating func didInsert(_ inserted: InsertionSuccess) { id = inserted.rowID }
}

struct TrackLogEntity: Codable, Identifiable, FetchableRecord, MutablePersistableRecord {
    static let databaseTableName = "track_logs"
    var id: Int64?
    var title: String
    var startTimeUtc: Int64
    var endTimeUtc: Int64 = 0
    var totalDistanceMeters: Double = 0.0
    var pointsJson: String
    var sampledPointsJson: String? = nil
    var userEmail: String
    var gpxFilePath: String? = nil
    var isExportedGpx: Bool = false
    var isSentEmail: Bool = false
    var displayColorHex: String = "#FFFF3D00"
    var category: String = "GPX"
    var isSynced: Bool = false

    mutating func didInsert(_ inserted: InsertionSuccess) { id = inserted.rowID }
}

struct PatrolLogEntity: Codable, Identifiable, FetchableRecord, MutablePersistableRecord {
    static let databaseTableName = "patrol_logs"
    var id: Int64?
    var incidentType: String
    var discoveryTimeUtc: Int64 = Int64(Date().timeIntervalSince1970 * 1000)
    var latitude: Double
    var longitude: Double
    var altitude: Double = 0.0
    var vn2000X: Double
    var vn2000Y: Double
    var accuracy: Float
    var satellitesCount: Int
    var leaderName: String
    var violationTime: String = ""
    var violationLocation: String = ""
    var violatorName: String = ""
    var violatorIdCard: String = ""
    var violatorAddress: String = ""
    var violatorPhone: String = ""
    var confiscatedTools: String = ""
    var relatedPersons: String = ""
    var onSiteAction: String = ""
    var onSiteRecordings: String = ""
    var notes: String = ""
    var photoPath: String? = nil
    var violationField: String = "Lâm nghiệp"
    var userEmail: String
    var isSentEmail: Bool = false
    var displayColorHex: String = "#FFD32F2F"
    var isSynced: Bool = false
    var province: String = ""
    var district: String = ""
    var commune: String = ""
    var forestOwner: String = ""
    var compartment: String = ""
    var subCompartment: String = ""
    var plot: String = ""
    var forestCategory: String = ""
    var confiscatedVolume: String = ""
    var legalBasis: String = ""
    var iconType: String = ""
    var signatureTeamPath: String = ""
    var signatureViolatorPath: String = ""
    var signatureCreatorPath: String = ""
    var mapExtractPdfPath: String = ""

    mutating func didInsert(_ inserted: InsertionSuccess) { id = inserted.rowID }
}

struct DailyJournalEntity: Codable, Identifiable, FetchableRecord, MutablePersistableRecord {
    static let databaseTableName = "daily_journals"
    var id: Int64?
    var dateStr: String
    var timestampUtc: Int64 = Int64(Date().timeIntervalSince1970 * 1000)
    var content: String = ""
    var notes: String = ""
    var userEmail: String
    var linkedDataJson: String = ""
    var weather: String = ""
    var patrolTeam: String = ""
    var patrolCompartment: String = ""
    var displayColorHex: String = "#FF1976D2"
    var isSynced: Bool = false
    var province: String = ""
    var district: String = ""
    var commune: String = ""
    var forestOwner: String = ""
    var patrolRoute: String = ""
    var fireRiskLevel: String = ""
    var mapExtractPdfPath: String = ""
    var compartment: String = ""
    var subCompartment: String = ""
    var plot: String = ""
    var forestCategory: String = ""
    var workVolume: String = ""

    mutating func didInsert(_ inserted: InsertionSuccess) { id = inserted.rowID }
}

struct EmailQueueEntity: Codable, Identifiable, FetchableRecord, MutablePersistableRecord {
    static let databaseTableName = "email_queue"
    var id: Int64?
    var recipientEmail: String = "nguyenbahung.ctdt@gmail.com"
    var senderEmail: String
    var subject: String
    var body: String
    var attachmentPath: String? = nil
    var createdAtUtc: Int64 = Int64(Date().timeIntervalSince1970 * 1000)
    var isSent: Bool = false
    var attemptCount: Int = 0
    var lastError: String? = nil

    mutating func didInsert(_ inserted: InsertionSuccess) { id = inserted.rowID }
}

struct GisLayerEntity: Codable, Identifiable, FetchableRecord, MutablePersistableRecord {
    static let databaseTableName = "gis_layers"
    var id: Int64?
    var name: String
    var fileType: String
    var filePath: String
    var isVisible: Bool = true
    var opacity: Float = 0.8
    var strokeColorHex: String = "#FF2E7D32"
    var strokeWidth: Float = 2.0
    var strokeStyle: String = "solid"
    var fillColorHex: String = "#00000000"
    var pointColorHex: String = "#FF1976D2"
    var pointSize: Float = 12.0
    var centralMeridian: Double = 105.0
    var zoneDegrees: Int = 6
    var priority: Int = 0
    var coordinateSystem: String = "VN2000"
    var labelColumn: String? = nil
    var colorMode: String = "DEFAULT"
    var colorColumn: String? = nil

    mutating func didInsert(_ inserted: InsertionSuccess) { id = inserted.rowID }
}

struct PolygonEntity: Codable, Identifiable, FetchableRecord, MutablePersistableRecord {
    static let databaseTableName = "polygons"
    var id: Int64?
    var title: String
    var description: String = ""
    var pointsJson: String
    var areaSquareMeters: Double = 0.0
    var areaHa: Double = 0.0
    var perimeterMeters: Double = 0.0
    var centroidLat: Double = 0.0
    var centroidLon: Double = 0.0
    var centroidVn2000X: Double = 0.0
    var centroidVn2000Y: Double = 0.0
    var timestampUtc: Int64 = Int64(Date().timeIntervalSince1970 * 1000)
    var userEmail: String
    var displayColorHex: String = "#FF1976D2"
    var isSynced: Bool = false
    var province: String = ""
    var district: String = ""
    var commune: String = ""
    var forestOwner: String = ""
    var compartment: String = ""
    var subCompartment: String = ""
    var plot: String = ""
    var forestCategory: String = ""
    var landTypeCode: String = ""

    mutating func didInsert(_ inserted: InsertionSuccess) { id = inserted.rowID }
}

struct FloraFaunaLogEntity: Codable, Identifiable, FetchableRecord, MutablePersistableRecord {
    static let databaseTableName = "flora_fauna_logs"
    var id: Int64?
    var officerName: String
    var timestampUtc: Int64 = Int64(Date().timeIntervalSince1970 * 1000)
    var latitude: Double
    var longitude: Double
    var altitude: Double = 0.0
    var vn2000X: Double
    var vn2000Y: Double
    var accuracy: Float
    var satellitesCount: Int
    var appearanceDescription: String
    var features: String
    var count: String
    var habitatType: String
    var temperature: String = ""
    var humidity: String = ""
    var canopyCover: String = ""
    var surroundingPlants: String = ""
    var specimens: String = ""
    var photoPath: String? = nil
    var userEmail: String
    var displayColorHex: String = "#FF2E7D32"
    var isSynced: Bool = false
    var vietnameseName: String = ""
    var scientificName: String = ""
    var protectionGroup: String = ""
    var iucnStatus: String = ""
    var treeHeight: String = ""
    var diameterDbh: String = ""
    var density: String = ""
    var compartment: String = ""
    var subCompartment: String = ""
    var plot: String = ""
    var iconType: String = ""
    var forestCategory: String = ""
    var forestOwner: String = ""
    var notes: String = ""
    var signatureReviewerPath: String = ""
    var signatureCreatorPath: String = ""
    var mapExtractPdfPath: String = ""

    mutating func didInsert(_ inserted: InsertionSuccess) { id = inserted.rowID }
}

struct NaturalImpactLogEntity: Codable, Identifiable, FetchableRecord, MutablePersistableRecord {
    static let databaseTableName = "natural_impact_logs"
    var id: Int64?
    var officerName: String
    var timestampUtc: Int64 = Int64(Date().timeIntervalSince1970 * 1000)
    var latitude: Double
    var longitude: Double
    var altitude: Double = 0.0
    var vn2000X: Double
    var vn2000Y: Double
    var accuracy: Float
    var satellitesCount: Int
    var cause: String
    var otherCause: String = ""
    var affectedArea: String = ""
    var affectedAreaHa: Double = 0.0
    var statusBefore: String = ""
    var statusAfter: String = ""
    var resourceDamage: String = ""
    var occurrenceTime: String = ""
    var photoPath: String? = nil
    var userEmail: String
    var displayColorHex: String = "#FFFBC02D"
    var isSynced: Bool = false
    var impactType: String = ""
    var fireSeverity: String = ""
    var damagedForestType: String = ""
    var compartment: String = ""
    var subCompartment: String = ""
    var plot: String = ""
    var iconType: String = ""
    var forestCategory: String = ""
    var forestOwner: String = ""
    var damageVolume: String = ""
    var remediationProposal: String = ""
    var notes: String = ""
    var signatureReviewerPath: String = ""
    var signatureCreatorPath: String = ""
    var mapExtractPdfPath: String = ""

    mutating func didInsert(_ inserted: InsertionSuccess) { id = inserted.rowID }
}
