import Foundation
import GRDB

final class WaypointDao {
    private let dbQueue: DatabaseQueue
    init(_ dbQueue: DatabaseQueue) { self.dbQueue = dbQueue }

    func fetchAll() throws -> [WaypointEntity] {
        try dbQueue.read { db in
            try WaypointEntity.order(Column("timestampUtc").desc).fetchAll(db)
        }
    }

    @discardableResult
    func insert(_ item: WaypointEntity) throws -> Int64 {
        var mutable = item
        try dbQueue.write { db in try mutable.insert(db) }
        return mutable.id ?? 0
    }

    func update(_ item: WaypointEntity) throws {
        try dbQueue.write { db in try item.update(db) }
    }

    func delete(id: Int64) throws {
        try dbQueue.write { db in _ = try WaypointEntity.deleteOne(db, key: id) }
    }

    func markSynced(id: Int64) throws {
        try dbQueue.write { db in
            try db.execute(sql: "UPDATE waypoints SET isSynced = 1 WHERE id = ?", arguments: [id])
        }
    }
}

final class TrackLogDao {
    private let dbQueue: DatabaseQueue
    init(_ dbQueue: DatabaseQueue) { self.dbQueue = dbQueue }

    func fetchAll() throws -> [TrackLogEntity] {
        try dbQueue.read { db in
            try TrackLogEntity.order(Column("startTimeUtc").desc).fetchAll(db)
        }
    }

    @discardableResult
    func insert(_ item: TrackLogEntity) throws -> Int64 {
        var mutable = item
        try dbQueue.write { db in try mutable.insert(db) }
        return mutable.id ?? 0
    }

    func delete(id: Int64) throws {
        try dbQueue.write { db in _ = try TrackLogEntity.deleteOne(db, key: id) }
    }

    func markSynced(id: Int64) throws {
        try dbQueue.write { db in
            try db.execute(sql: "UPDATE track_logs SET isSynced = 1 WHERE id = ?", arguments: [id])
        }
    }
}

final class PatrolLogDao {
    private let dbQueue: DatabaseQueue
    init(_ dbQueue: DatabaseQueue) { self.dbQueue = dbQueue }

    func fetchAll() throws -> [PatrolLogEntity] {
        try dbQueue.read { db in
            try PatrolLogEntity.order(Column("discoveryTimeUtc").desc).fetchAll(db)
        }
    }

    func fetchById(_ id: Int64) throws -> PatrolLogEntity? {
        try dbQueue.read { db in try PatrolLogEntity.fetchOne(db, key: id) }
    }

    @discardableResult
    func upsert(_ item: PatrolLogEntity) throws -> Int64 {
        var mutable = item
        try dbQueue.write { db in
            if mutable.id == nil {
                try mutable.insert(db)
            } else {
                try mutable.update(db)
            }
        }
        return mutable.id ?? 0
    }

    func delete(id: Int64) throws {
        try dbQueue.write { db in _ = try PatrolLogEntity.deleteOne(db, key: id) }
    }

    func markSynced(id: Int64) throws {
        try dbQueue.write { db in
            try db.execute(sql: "UPDATE patrol_logs SET isSynced = 1 WHERE id = ?", arguments: [id])
        }
    }
}

final class DailyJournalDao {
    private let dbQueue: DatabaseQueue
    init(_ dbQueue: DatabaseQueue) { self.dbQueue = dbQueue }

    func fetchAll() throws -> [DailyJournalEntity] {
        try dbQueue.read { db in
            try DailyJournalEntity.order(Column("timestampUtc").desc).fetchAll(db)
        }
    }

    func fetchById(_ id: Int64) throws -> DailyJournalEntity? {
        try dbQueue.read { db in try DailyJournalEntity.fetchOne(db, key: id) }
    }

    @discardableResult
    func upsert(_ item: DailyJournalEntity) throws -> Int64 {
        var mutable = item
        try dbQueue.write { db in
            if mutable.id == nil {
                try mutable.insert(db)
            } else {
                try mutable.update(db)
            }
        }
        return mutable.id ?? 0
    }

    func delete(id: Int64) throws {
        try dbQueue.write { db in _ = try DailyJournalEntity.deleteOne(db, key: id) }
    }

    func markSynced(id: Int64) throws {
        try dbQueue.write { db in
            try db.execute(sql: "UPDATE daily_journals SET isSynced = 1 WHERE id = ?", arguments: [id])
        }
    }
}

final class EmailQueueDao {
    private let dbQueue: DatabaseQueue
    init(_ dbQueue: DatabaseQueue) { self.dbQueue = dbQueue }

    func fetchPending() throws -> [EmailQueueEntity] {
        try dbQueue.read { db in
            try EmailQueueEntity.filter(Column("isSent") == false).order(Column("createdAtUtc").asc).fetchAll(db)
        }
    }

    @discardableResult
    func insert(_ item: EmailQueueEntity) throws -> Int64 {
        var mutable = item
        try dbQueue.write { db in try mutable.insert(db) }
        return mutable.id ?? 0
    }

    func markSent(id: Int64) throws {
        try dbQueue.write { db in
            try db.execute(sql: "UPDATE email_queue SET isSent = 1 WHERE id = ?", arguments: [id])
        }
    }
}

final class GisLayerDao {
    private let dbQueue: DatabaseQueue
    init(_ dbQueue: DatabaseQueue) { self.dbQueue = dbQueue }

    func fetchAll() throws -> [GisLayerEntity] {
        try dbQueue.read { db in
            try GisLayerEntity.order(Column("priority").desc, Column("id").desc).fetchAll(db)
        }
    }

    @discardableResult
    func insert(_ item: GisLayerEntity) throws -> Int64 {
        var mutable = item
        try dbQueue.write { db in try mutable.insert(db) }
        return mutable.id ?? 0
    }

    func update(_ item: GisLayerEntity) throws {
        try dbQueue.write { db in try item.update(db) }
    }

    func delete(id: Int64) throws {
        try dbQueue.write { db in
            try db.execute(sql: "DELETE FROM gis_features WHERE layerId = ?", arguments: [id])
            _ = try GisLayerEntity.deleteOne(db, key: id)
        }
    }
}

final class PolygonDao {
    private let dbQueue: DatabaseQueue
    init(_ dbQueue: DatabaseQueue) { self.dbQueue = dbQueue }

    func fetchAll() throws -> [PolygonEntity] {
        try dbQueue.read { db in
            try PolygonEntity.order(Column("timestampUtc").desc).fetchAll(db)
        }
    }

    @discardableResult
    func insert(_ item: PolygonEntity) throws -> Int64 {
        var mutable = item
        try dbQueue.write { db in try mutable.insert(db) }
        return mutable.id ?? 0
    }

    func delete(id: Int64) throws {
        try dbQueue.write { db in _ = try PolygonEntity.deleteOne(db, key: id) }
    }

    func markSynced(id: Int64) throws {
        try dbQueue.write { db in
            try db.execute(sql: "UPDATE polygons SET isSynced = 1 WHERE id = ?", arguments: [id])
        }
    }
}

final class FloraFaunaLogDao {
    private let dbQueue: DatabaseQueue
    init(_ dbQueue: DatabaseQueue) { self.dbQueue = dbQueue }

    func fetchAll() throws -> [FloraFaunaLogEntity] {
        try dbQueue.read { db in
            try FloraFaunaLogEntity.order(Column("timestampUtc").desc).fetchAll(db)
        }
    }

    func fetchById(_ id: Int64) throws -> FloraFaunaLogEntity? {
        try dbQueue.read { db in try FloraFaunaLogEntity.fetchOne(db, key: id) }
    }

    @discardableResult
    func upsert(_ item: FloraFaunaLogEntity) throws -> Int64 {
        var mutable = item
        try dbQueue.write { db in
            if mutable.id == nil {
                try mutable.insert(db)
            } else {
                try mutable.update(db)
            }
        }
        return mutable.id ?? 0
    }

    func delete(id: Int64) throws {
        try dbQueue.write { db in _ = try FloraFaunaLogEntity.deleteOne(db, key: id) }
    }

    func markSynced(id: Int64) throws {
        try dbQueue.write { db in
            try db.execute(sql: "UPDATE flora_fauna_logs SET isSynced = 1 WHERE id = ?", arguments: [id])
        }
    }
}

final class NaturalImpactLogDao {
    private let dbQueue: DatabaseQueue
    init(_ dbQueue: DatabaseQueue) { self.dbQueue = dbQueue }

    func fetchAll() throws -> [NaturalImpactLogEntity] {
        try dbQueue.read { db in
            try NaturalImpactLogEntity.order(Column("timestampUtc").desc).fetchAll(db)
        }
    }

    func fetchById(_ id: Int64) throws -> NaturalImpactLogEntity? {
        try dbQueue.read { db in try NaturalImpactLogEntity.fetchOne(db, key: id) }
    }

    @discardableResult
    func upsert(_ item: NaturalImpactLogEntity) throws -> Int64 {
        var mutable = item
        try dbQueue.write { db in
            if mutable.id == nil {
                try mutable.insert(db)
            } else {
                try mutable.update(db)
            }
        }
        return mutable.id ?? 0
    }

    func delete(id: Int64) throws {
        try dbQueue.write { db in _ = try NaturalImpactLogEntity.deleteOne(db, key: id) }
    }

    func markSynced(id: Int64) throws {
        try dbQueue.write { db in
            try db.execute(sql: "UPDATE natural_impact_logs SET isSynced = 1 WHERE id = ?", arguments: [id])
        }
    }
}
