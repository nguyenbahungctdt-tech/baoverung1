import Foundation
import GRDB

final class AppDatabase {
    static let dbName = "baoverung_survey_gis.db"
    static let shared: AppDatabase = {
        do {
            return try AppDatabase()
        } catch {
            fatalError("Failed to initialize AppDatabase: \(error)")
        }
    }()

    let dbQueue: DatabaseQueue
    let dbURL: URL

    lazy var waypointDao = WaypointDao(dbQueue)
    lazy var trackLogDao = TrackLogDao(dbQueue)
    lazy var patrolLogDao = PatrolLogDao(dbQueue)
    lazy var emailQueueDao = EmailQueueDao(dbQueue)
    lazy var gisLayerDao = GisLayerDao(dbQueue)
    lazy var dailyJournalDao = DailyJournalDao(dbQueue)
    lazy var polygonDao = PolygonDao(dbQueue)
    lazy var gisFeatureDao = GisFeatureDao(dbQueue)
    lazy var floraFaunaLogDao = FloraFaunaLogDao(dbQueue)
    lazy var naturalImpactLogDao = NaturalImpactLogDao(dbQueue)

    private init() throws {
        let appSupport = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
        try FileManager.default.createDirectory(at: appSupport, withIntermediateDirectories: true)
        dbURL = appSupport.appendingPathComponent(Self.dbName)
        Self.restoreFromBackupIfNeeded(to: dbURL)

        var config = Configuration()
        config.foreignKeysEnabled = false
        dbQueue = try DatabaseQueue(path: dbURL.path, configuration: config)
        try migrator.migrate(dbQueue)
    }

    private var migrator: DatabaseMigrator {
        var migrator = DatabaseMigrator()
        migrator.registerMigration("v25_initial_schema") { db in
            try db.create(table: "waypoints", ifNotExists: true) { t in
                t.autoIncrementedPrimaryKey("id")
                t.column("title", .text).notNull()
                t.column("description", .text).notNull()
                t.column("latitude", .double).notNull()
                t.column("longitude", .double).notNull()
                t.column("altitude", .double).notNull()
                t.column("vn2000X", .double).notNull()
                t.column("vn2000Y", .double).notNull()
                t.column("accuracy", .double).notNull()
                t.column("satellitesCount", .integer).notNull()
                t.column("photoPath", .text)
                t.column("displayOrder", .integer).notNull().defaults(to: 0)
                t.column("timestampUtc", .integer).notNull()
                t.column("userEmail", .text).notNull()
                t.column("category", .text).notNull().defaults(to: "Lâm nghiệp")
                t.column("displayColorHex", .text).notNull().defaults(to: "#FF1976D2")
                t.column("isSynced", .boolean).notNull().defaults(to: false)
                t.column("compartment", .text).notNull().defaults(to: "")
                t.column("subCompartment", .text).notNull().defaults(to: "")
                t.column("plot", .text).notNull().defaults(to: "")
                t.column("forestOwner", .text).notNull().defaults(to: "")
                t.column("iconType", .text).notNull().defaults(to: "")
            }

            try db.create(table: "track_logs", ifNotExists: true) { t in
                t.autoIncrementedPrimaryKey("id")
                t.column("title", .text).notNull()
                t.column("startTimeUtc", .integer).notNull()
                t.column("endTimeUtc", .integer).notNull().defaults(to: 0)
                t.column("totalDistanceMeters", .double).notNull().defaults(to: 0.0)
                t.column("pointsJson", .text).notNull()
                t.column("sampledPointsJson", .text)
                t.column("userEmail", .text).notNull()
                t.column("gpxFilePath", .text)
                t.column("isExportedGpx", .boolean).notNull().defaults(to: false)
                t.column("isSentEmail", .boolean).notNull().defaults(to: false)
                t.column("displayColorHex", .text).notNull().defaults(to: "#FFFF3D00")
                t.column("category", .text).notNull().defaults(to: "GPX")
                t.column("isSynced", .boolean).notNull().defaults(to: false)
            }

            try db.create(table: "patrol_logs", ifNotExists: true) { t in
                t.autoIncrementedPrimaryKey("id")
                t.column("incidentType", .text).notNull()
                t.column("discoveryTimeUtc", .integer).notNull()
                t.column("latitude", .double).notNull()
                t.column("longitude", .double).notNull()
                t.column("altitude", .double).notNull().defaults(to: 0.0)
                t.column("vn2000X", .double).notNull()
                t.column("vn2000Y", .double).notNull()
                t.column("accuracy", .double).notNull()
                t.column("satellitesCount", .integer).notNull()
                t.column("leaderName", .text).notNull()
                t.column("violationTime", .text).notNull().defaults(to: "")
                t.column("violationLocation", .text).notNull().defaults(to: "")
                t.column("violatorName", .text).notNull().defaults(to: "")
                t.column("violatorIdCard", .text).notNull().defaults(to: "")
                t.column("violatorAddress", .text).notNull().defaults(to: "")
                t.column("violatorPhone", .text).notNull().defaults(to: "")
                t.column("confiscatedTools", .text).notNull().defaults(to: "")
                t.column("relatedPersons", .text).notNull().defaults(to: "")
                t.column("onSiteAction", .text).notNull().defaults(to: "")
                t.column("onSiteRecordings", .text).notNull().defaults(to: "")
                t.column("notes", .text).notNull().defaults(to: "")
                t.column("photoPath", .text)
                t.column("violationField", .text).notNull().defaults(to: "Lâm nghiệp")
                t.column("userEmail", .text).notNull()
                t.column("isSentEmail", .boolean).notNull().defaults(to: false)
                t.column("displayColorHex", .text).notNull().defaults(to: "#FFD32F2F")
                t.column("isSynced", .boolean).notNull().defaults(to: false)
                t.column("province", .text).notNull().defaults(to: "")
                t.column("district", .text).notNull().defaults(to: "")
                t.column("commune", .text).notNull().defaults(to: "")
                t.column("forestOwner", .text).notNull().defaults(to: "")
                t.column("compartment", .text).notNull().defaults(to: "")
                t.column("subCompartment", .text).notNull().defaults(to: "")
                t.column("plot", .text).notNull().defaults(to: "")
                t.column("forestCategory", .text).notNull().defaults(to: "")
                t.column("confiscatedVolume", .text).notNull().defaults(to: "")
                t.column("legalBasis", .text).notNull().defaults(to: "")
                t.column("iconType", .text).notNull().defaults(to: "")
                t.column("signatureTeamPath", .text).notNull().defaults(to: "")
                t.column("signatureViolatorPath", .text).notNull().defaults(to: "")
                t.column("signatureCreatorPath", .text).notNull().defaults(to: "")
                t.column("mapExtractPdfPath", .text).notNull().defaults(to: "")
            }

            try db.create(table: "daily_journals", ifNotExists: true) { t in
                t.autoIncrementedPrimaryKey("id")
                t.column("dateStr", .text).notNull()
                t.column("timestampUtc", .integer).notNull()
                t.column("content", .text).notNull().defaults(to: "")
                t.column("notes", .text).notNull().defaults(to: "")
                t.column("userEmail", .text).notNull()
                t.column("linkedDataJson", .text).notNull().defaults(to: "")
                t.column("weather", .text).notNull().defaults(to: "")
                t.column("patrolTeam", .text).notNull().defaults(to: "")
                t.column("patrolCompartment", .text).notNull().defaults(to: "")
                t.column("displayColorHex", .text).notNull().defaults(to: "#FF1976D2")
                t.column("isSynced", .boolean).notNull().defaults(to: false)
                t.column("province", .text).notNull().defaults(to: "")
                t.column("district", .text).notNull().defaults(to: "")
                t.column("commune", .text).notNull().defaults(to: "")
                t.column("forestOwner", .text).notNull().defaults(to: "")
                t.column("patrolRoute", .text).notNull().defaults(to: "")
                t.column("fireRiskLevel", .text).notNull().defaults(to: "")
                t.column("mapExtractPdfPath", .text).notNull().defaults(to: "")
                t.column("compartment", .text).notNull().defaults(to: "")
                t.column("subCompartment", .text).notNull().defaults(to: "")
                t.column("plot", .text).notNull().defaults(to: "")
                t.column("forestCategory", .text).notNull().defaults(to: "")
                t.column("workVolume", .text).notNull().defaults(to: "")
            }

            try db.create(table: "email_queue", ifNotExists: true) { t in
                t.autoIncrementedPrimaryKey("id")
                t.column("recipientEmail", .text).notNull().defaults(to: "nguyenbahung.ctdt@gmail.com")
                t.column("senderEmail", .text).notNull()
                t.column("subject", .text).notNull()
                t.column("body", .text).notNull()
                t.column("attachmentPath", .text)
                t.column("createdAtUtc", .integer).notNull()
                t.column("isSent", .boolean).notNull().defaults(to: false)
                t.column("attemptCount", .integer).notNull().defaults(to: 0)
                t.column("lastError", .text)
            }

            try db.create(table: "gis_layers", ifNotExists: true) { t in
                t.autoIncrementedPrimaryKey("id")
                t.column("name", .text).notNull()
                t.column("fileType", .text).notNull()
                t.column("filePath", .text).notNull()
                t.column("isVisible", .boolean).notNull().defaults(to: true)
                t.column("opacity", .double).notNull().defaults(to: 0.8)
                t.column("strokeColorHex", .text).notNull().defaults(to: "#FF2E7D32")
                t.column("strokeWidth", .double).notNull().defaults(to: 2.0)
                t.column("strokeStyle", .text).notNull().defaults(to: "solid")
                t.column("fillColorHex", .text).notNull().defaults(to: "#00000000")
                t.column("pointColorHex", .text).notNull().defaults(to: "#FF1976D2")
                t.column("pointSize", .double).notNull().defaults(to: 12.0)
                t.column("centralMeridian", .double).notNull().defaults(to: 105.0)
                t.column("zoneDegrees", .integer).notNull().defaults(to: 6)
                t.column("priority", .integer).notNull().defaults(to: 0)
                t.column("coordinateSystem", .text).notNull().defaults(to: "VN2000")
                t.column("labelColumn", .text)
                t.column("colorMode", .text).notNull().defaults(to: "DEFAULT")
                t.column("colorColumn", .text)
            }

            try db.create(table: "polygons", ifNotExists: true) { t in
                t.autoIncrementedPrimaryKey("id")
                t.column("title", .text).notNull()
                t.column("description", .text).notNull().defaults(to: "")
                t.column("pointsJson", .text).notNull()
                t.column("areaSquareMeters", .double).notNull().defaults(to: 0.0)
                t.column("areaHa", .double).notNull().defaults(to: 0.0)
                t.column("perimeterMeters", .double).notNull().defaults(to: 0.0)
                t.column("centroidLat", .double).notNull().defaults(to: 0.0)
                t.column("centroidLon", .double).notNull().defaults(to: 0.0)
                t.column("centroidVn2000X", .double).notNull().defaults(to: 0.0)
                t.column("centroidVn2000Y", .double).notNull().defaults(to: 0.0)
                t.column("timestampUtc", .integer).notNull()
                t.column("userEmail", .text).notNull()
                t.column("displayColorHex", .text).notNull().defaults(to: "#FF1976D2")
                t.column("isSynced", .boolean).notNull().defaults(to: false)
                t.column("province", .text).notNull().defaults(to: "")
                t.column("district", .text).notNull().defaults(to: "")
                t.column("commune", .text).notNull().defaults(to: "")
                t.column("forestOwner", .text).notNull().defaults(to: "")
                t.column("compartment", .text).notNull().defaults(to: "")
                t.column("subCompartment", .text).notNull().defaults(to: "")
                t.column("plot", .text).notNull().defaults(to: "")
                t.column("forestCategory", .text).notNull().defaults(to: "")
                t.column("landTypeCode", .text).notNull().defaults(to: "")
            }

            try db.create(table: "flora_fauna_logs", ifNotExists: true) { t in
                t.autoIncrementedPrimaryKey("id")
                t.column("officerName", .text).notNull()
                t.column("timestampUtc", .integer).notNull()
                t.column("latitude", .double).notNull()
                t.column("longitude", .double).notNull()
                t.column("altitude", .double).notNull().defaults(to: 0.0)
                t.column("vn2000X", .double).notNull()
                t.column("vn2000Y", .double).notNull()
                t.column("accuracy", .double).notNull()
                t.column("satellitesCount", .integer).notNull()
                t.column("appearanceDescription", .text).notNull()
                t.column("features", .text).notNull()
                t.column("count", .text).notNull()
                t.column("habitatType", .text).notNull()
                t.column("temperature", .text).notNull().defaults(to: "")
                t.column("humidity", .text).notNull().defaults(to: "")
                t.column("canopyCover", .text).notNull().defaults(to: "")
                t.column("surroundingPlants", .text).notNull().defaults(to: "")
                t.column("specimens", .text).notNull().defaults(to: "")
                t.column("photoPath", .text)
                t.column("userEmail", .text).notNull()
                t.column("displayColorHex", .text).notNull().defaults(to: "#FF2E7D32")
                t.column("isSynced", .boolean).notNull().defaults(to: false)
                t.column("vietnameseName", .text).notNull().defaults(to: "")
                t.column("scientificName", .text).notNull().defaults(to: "")
                t.column("protectionGroup", .text).notNull().defaults(to: "")
                t.column("iucnStatus", .text).notNull().defaults(to: "")
                t.column("treeHeight", .text).notNull().defaults(to: "")
                t.column("diameterDbh", .text).notNull().defaults(to: "")
                t.column("density", .text).notNull().defaults(to: "")
                t.column("compartment", .text).notNull().defaults(to: "")
                t.column("subCompartment", .text).notNull().defaults(to: "")
                t.column("plot", .text).notNull().defaults(to: "")
                t.column("iconType", .text).notNull().defaults(to: "")
                t.column("forestCategory", .text).notNull().defaults(to: "")
                t.column("forestOwner", .text).notNull().defaults(to: "")
                t.column("notes", .text).notNull().defaults(to: "")
                t.column("signatureReviewerPath", .text).notNull().defaults(to: "")
                t.column("signatureCreatorPath", .text).notNull().defaults(to: "")
                t.column("mapExtractPdfPath", .text).notNull().defaults(to: "")
            }

            try db.create(table: "natural_impact_logs", ifNotExists: true) { t in
                t.autoIncrementedPrimaryKey("id")
                t.column("officerName", .text).notNull()
                t.column("timestampUtc", .integer).notNull()
                t.column("latitude", .double).notNull()
                t.column("longitude", .double).notNull()
                t.column("altitude", .double).notNull().defaults(to: 0.0)
                t.column("vn2000X", .double).notNull()
                t.column("vn2000Y", .double).notNull()
                t.column("accuracy", .double).notNull()
                t.column("satellitesCount", .integer).notNull()
                t.column("cause", .text).notNull()
                t.column("otherCause", .text).notNull().defaults(to: "")
                t.column("affectedArea", .text).notNull().defaults(to: "")
                t.column("affectedAreaHa", .double).notNull().defaults(to: 0.0)
                t.column("statusBefore", .text).notNull().defaults(to: "")
                t.column("statusAfter", .text).notNull().defaults(to: "")
                t.column("resourceDamage", .text).notNull().defaults(to: "")
                t.column("occurrenceTime", .text).notNull().defaults(to: "")
                t.column("photoPath", .text)
                t.column("userEmail", .text).notNull()
                t.column("displayColorHex", .text).notNull().defaults(to: "#FFFBC02D")
                t.column("isSynced", .boolean).notNull().defaults(to: false)
                t.column("impactType", .text).notNull().defaults(to: "")
                t.column("fireSeverity", .text).notNull().defaults(to: "")
                t.column("damagedForestType", .text).notNull().defaults(to: "")
                t.column("compartment", .text).notNull().defaults(to: "")
                t.column("subCompartment", .text).notNull().defaults(to: "")
                t.column("plot", .text).notNull().defaults(to: "")
                t.column("iconType", .text).notNull().defaults(to: "")
                t.column("forestCategory", .text).notNull().defaults(to: "")
                t.column("forestOwner", .text).notNull().defaults(to: "")
                t.column("damageVolume", .text).notNull().defaults(to: "")
                t.column("remediationProposal", .text).notNull().defaults(to: "")
                t.column("notes", .text).notNull().defaults(to: "")
                t.column("signatureReviewerPath", .text).notNull().defaults(to: "")
                t.column("signatureCreatorPath", .text).notNull().defaults(to: "")
                t.column("mapExtractPdfPath", .text).notNull().defaults(to: "")
            }

            try db.create(table: "gis_features", ifNotExists: true) { t in
                t.autoIncrementedPrimaryKey("uid")
                t.column("featureId", .text).notNull()
                t.column("layerId", .integer).notNull()
                t.column("shapeType", .text).notNull()
                t.column("pointsJson", .text).notNull()
                t.column("attributesJson", .text).notNull()
                t.column("minLat", .double).notNull()
                t.column("maxLat", .double).notNull()
                t.column("minLon", .double).notNull()
                t.column("maxLon", .double).notNull()
            }
            try db.create(
                index: "idx_spatial_search",
                on: "gis_features",
                columns: ["layerId", "minLat", "maxLat", "minLon", "maxLon"],
                ifNotExists: true
            )
        }
        return migrator
    }

    static func publicBackupURL() -> URL {
        let docs = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0]
        return docs.appendingPathComponent("BaoVeRung/.backup", isDirectory: true).appendingPathComponent(dbName)
    }

    private static func restoreFromBackupIfNeeded(to target: URL) {
        let fm = FileManager.default
        if let attrs = try? fm.attributesOfItem(atPath: target.path), (attrs[.size] as? Int64 ?? 0) > 0 {
            return
        }
        let backup = publicBackupURL()
        if fm.fileExists(atPath: backup.path) {
            try? fm.copyItem(at: backup, to: target)
        }
    }

    func backupToDocuments() {
        do {
            try dbQueue.writeWithoutTransaction { db in
                try db.execute(sql: "PRAGMA wal_checkpoint(TRUNCATE)")
            }
            let backup = Self.publicBackupURL()
            try FileManager.default.createDirectory(at: backup.deletingLastPathComponent(), withIntermediateDirectories: true)
            let tmp = backup.appendingPathExtension("tmp")
            if FileManager.default.fileExists(atPath: tmp.path) {
                try FileManager.default.removeItem(at: tmp)
            }
            try FileManager.default.copyItem(at: dbURL, to: tmp)
            if FileManager.default.fileExists(atPath: backup.path) {
                try FileManager.default.removeItem(at: backup)
            }
            try FileManager.default.moveItem(at: tmp, to: backup)
        } catch {
            print("[AppDatabase] Backup error: \(error)")
        }
    }
}
