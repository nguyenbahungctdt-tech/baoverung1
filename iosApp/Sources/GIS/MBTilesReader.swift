import Foundation
import SQLite3

final class MBTilesReader {
    let path: String
    private var db: OpaquePointer?

    init?(path: String) {
        self.path = path
        if sqlite3_open_v2(path, &db, SQLITE_OPEN_READONLY, nil) != SQLITE_OK {
            return nil
        }
    }

    deinit {
        if let db { sqlite3_close(db) }
    }

    func metadata() -> [String: String] {
        var result: [String: String] = [:]
        guard let db else { return result }
        var stmt: OpaquePointer?
        if sqlite3_prepare_v2(db, "SELECT name, value FROM metadata", -1, &stmt, nil) == SQLITE_OK {
            while sqlite3_step(stmt) == SQLITE_ROW {
                if let namePtr = sqlite3_column_text(stmt, 0),
                   let valuePtr = sqlite3_column_text(stmt, 1) {
                    result[String(cString: namePtr)] = String(cString: valuePtr)
                }
            }
        }
        sqlite3_finalize(stmt)
        return result
    }

    func tileData(z: Int, x: Int, yXYZ: Int) -> Data? {
        guard let db else { return nil }
        let tmsY = (1 << z) - 1 - yXYZ
        var stmt: OpaquePointer?
        defer { sqlite3_finalize(stmt) }
        guard sqlite3_prepare_v2(
            db,
            "SELECT tile_data FROM tiles WHERE zoom_level = ? AND tile_column = ? AND tile_row = ? LIMIT 1",
            -1, &stmt, nil
        ) == SQLITE_OK else { return nil }

        sqlite3_bind_int(stmt, 1, Int32(z))
        sqlite3_bind_int(stmt, 2, Int32(x))
        sqlite3_bind_int(stmt, 3, Int32(tmsY))

        guard sqlite3_step(stmt) == SQLITE_ROW,
              let bytes = sqlite3_column_blob(stmt, 0) else { return nil }
        let count = Int(sqlite3_column_bytes(stmt, 0))
        return Data(bytes: bytes, count: count)
    }
}
