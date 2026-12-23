import Foundation
import BackgroundTasks

enum BackgroundSyncManager {
    static let refreshTaskId = "com.baoverung.app.sync"

    static func register() {
        BGTaskScheduler.shared.register(forTaskWithIdentifier: refreshTaskId, using: nil) { task in
            task.setTaskCompleted(success: true)
            scheduleNextSync()
        }
    }

    static func scheduleNextSync() {
        let req = BGAppRefreshTaskRequest(identifier: refreshTaskId)
        req.earliestBeginDate = Date(timeIntervalSinceNow: 60 * 60 * 4)
        try? BGTaskScheduler.shared.submit(req)
    }
}
