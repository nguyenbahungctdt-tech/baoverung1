import Foundation
import GRDB

struct GisFeatureEntity: Codable, Identifiable, FetchableRecord, MutablePersistableRecord {
    static let databaseTableName = "gis_features"
    var id: Int64? { uid }
    var uid: Int64?
    var featureId: String
    var layerId: Int64
    var shapeType: String // POINT, LINE, POLYGON
    var pointsJson: String
    var attributesJson: String
    var minLat: Double
    var maxLat: Double
    var minLon: Double
    var maxLon: Double

    mutating func didInsert(_ inserted: InsertionSuccess) { uid = inserted.rowID }
}
