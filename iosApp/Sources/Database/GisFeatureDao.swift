import Foundation
import GRDB

final class GisFeatureDao {
    private let dbQueue: DatabaseQueue
    init(_ dbQueue: DatabaseQueue) { self.dbQueue = dbQueue }

    func insertBatch(_ features: [GisFeatureEntity]) throws {
        try dbQueue.write { db in
            for var item in features {
                try item.insert(db)
            }
        }
    }

    func fetchByLayer(layerId: Int64, limit: Int = 5000) throws -> [GisFeatureEntity] {
        try dbQueue.read { db in
            try GisFeatureEntity
                .filter(Column("layerId") == layerId)
                .limit(limit)
                .fetchAll(db)
        }
    }

    func fetchInBounds(
        layerId: Int64,
        minLat: Double,
        maxLat: Double,
        minLon: Double,
        maxLon: Double,
        limit: Int = 3000
    ) throws -> [GisFeatureEntity] {
        try dbQueue.read { db in
            try GisFeatureEntity
                .filter(
                    Column("layerId") == layerId &&
                    Column("maxLat") >= minLat &&
                    Column("minLat") <= maxLat &&
                    Column("maxLon") >= minLon &&
                    Column("minLon") <= maxLon
                )
                .limit(limit)
                .fetchAll(db)
        }
    }

    func countByLayer(layerId: Int64) throws -> Int {
        try dbQueue.read { db in
            try GisFeatureEntity.filter(Column("layerId") == layerId).fetchCount(db)
        }
    }

    func deleteByLayer(layerId: Int64) throws {
        try dbQueue.write { db in
            try db.execute(sql: "DELETE FROM gis_features WHERE layerId = ?", arguments: [layerId])
        }
    }
}
