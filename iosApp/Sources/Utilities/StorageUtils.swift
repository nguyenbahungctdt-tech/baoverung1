import Foundation

enum StorageUtils {
    static func rootDirectory() -> URL {
        let docs = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0]
        let dir = docs.appendingPathComponent("BaoVeRung", isDirectory: true)
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        return dir
    }

    static func photosDirectory() -> URL {
        let dir = rootDirectory().appendingPathComponent("Photos", isDirectory: true)
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        return dir
    }

    static func gpxDirectory() -> URL {
        let dir = rootDirectory().appendingPathComponent("GPX", isDirectory: true)
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        return dir
    }

    static func gisDirectory() -> URL {
        let dir = rootDirectory().appendingPathComponent("GIS", isDirectory: true)
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        return dir
    }

    static func pdfDirectory() -> URL {
        let dir = rootDirectory().appendingPathComponent("PDF", isDirectory: true)
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        return dir
    }

    static func signaturesDirectory() -> URL {
        let dir = rootDirectory().appendingPathComponent("Signatures", isDirectory: true)
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        return dir
    }

    static func trackDraftURL() -> URL {
        rootDirectory().appendingPathComponent("tracklog_draft.json")
    }
}
