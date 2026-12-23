import Foundation
import CoreLocation
import Combine

final class LocationTrackingService: NSObject, ObservableObject, CLLocationManagerDelegate {
    static let shared = LocationTrackingService()

    private let manager = CLLocationManager()
    private let canopyFilter = ForestryCanopyFilter()
    private let prefs = UserPreferencesManager()

    @Published var authorizationStatus: CLAuthorizationStatus = .notDetermined
    @Published var currentLocation: GpsPoint?
    @Published var headingDegrees: Double = 0.0
    @Published var isTracking: Bool = false
    @Published var isPaused: Bool = false
    @Published var trackedPoints: [GpsPoint] = []
    @Published var trackedDistanceMeters: Double = 0.0

    private var trackingStartTimeUtc: Int64 = 0
    private var lastRecordedTimeMs: Int64 = 0

    override private init() {
        super.init()
        manager.delegate = self
        manager.desiredAccuracy = kCLLocationAccuracyBestForNavigation
        manager.distanceFilter = kCLDistanceFilterNone
        manager.activityType = .fitness
        manager.pausesLocationUpdatesAutomatically = false
        authorizationStatus = manager.authorizationStatus
        recoverDraftIfAny()
    }

    func requestWhenInUseAuthorization() {
        manager.requestWhenInUseAuthorization()
    }

    func requestAlwaysAuthorization() {
        manager.requestAlwaysAuthorization()
    }

    func startUpdates() {
        let status = manager.authorizationStatus
        authorizationStatus = status
        if status == .authorizedAlways || status == .authorizedWhenInUse {
            manager.startUpdatingLocation()
            if CLLocationManager.headingAvailable() {
                manager.startUpdatingHeading()
            }
        }
    }

    func stopHeadingUpdates() {
        manager.stopUpdatingHeading()
    }

    func startTracking() {
        isTracking = true
        isPaused = false
        trackedPoints = []
        trackedDistanceMeters = 0.0
        trackingStartTimeUtc = Int64(Date().timeIntervalSince1970 * 1000)
        lastRecordedTimeMs = 0
        canopyFilter.reset()
        manager.allowsBackgroundLocationUpdates = true
        manager.showsBackgroundLocationIndicator = true
        startUpdates()
    }

    func togglePause() {
        isPaused.toggle()
    }

    func stopAndSaveTracking(title: String, userEmail: String) -> TrackLogEntity? {
        let pointsToSave = trackedPoints
        let start = trackingStartTimeUtc > 0 ? trackingStartTimeUtc : Int64(Date().timeIntervalSince1970 * 1000)
        let end = Int64(Date().timeIntervalSince1970 * 1000)
        let dist = trackedDistanceMeters

        isTracking = false
        isPaused = false
        trackedPoints = []
        trackedDistanceMeters = 0.0
        manager.allowsBackgroundLocationUpdates = false
        manager.showsBackgroundLocationIndicator = false
        try? FileManager.default.removeItem(at: StorageUtils.trackDraftURL())

        guard !pointsToSave.isEmpty else { return nil }
        let repo = SurveyRepository()
        let sampled = GeometrySimplifier.simplify(pointsToSave, epsilonMeters: 4.0)
        let entity = TrackLogEntity(
            id: nil,
            title: title,
            startTimeUtc: start,
            endTimeUtc: end,
            totalDistanceMeters: dist,
            pointsJson: repo.encodePoints(pointsToSave),
            sampledPointsJson: repo.encodePoints(sampled),
            userEmail: userEmail
        )
        _ = try? repo.db.trackLogDao.insert(entity)
        return entity
    }

    // MARK: - CLLocationManagerDelegate
    func locationManagerDidChangeAuthorization(_ manager: CLLocationManager) {
        DispatchQueue.main.async {
            self.authorizationStatus = manager.authorizationStatus
            if manager.authorizationStatus == .authorizedWhenInUse || manager.authorizationStatus == .authorizedAlways {
                self.startUpdates()
            }
        }
    }

    func locationManager(_ manager: CLLocationManager, didUpdateHeading newHeading: CLHeading) {
        let h = newHeading.trueHeading >= 0 ? newHeading.trueHeading : newHeading.magneticHeading
        DispatchQueue.main.async {
            self.headingDegrees = h
        }
    }

    func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
        guard let loc = locations.last, loc.horizontalAccuracy >= 0 else { return }
        let nowMs = Int64(loc.timestamp.timeIntervalSince1970 * 1000)
        let filtered = canopyFilter.process(
            latitude: loc.coordinate.latitude,
            longitude: loc.coordinate.longitude,
            accuracy: Float(loc.horizontalAccuracy),
            timeMs: nowMs
        )
        let mslAlt = GeoidHeightCorrector.shared.toSeaLevelAltitude(
            ellipsoidHeight: loc.altitude,
            latitude: filtered.lat,
            longitude: filtered.lon
        )
        let gpsPt = GpsPoint(
            latitude: filtered.lat,
            longitude: filtered.lon,
            altitude: mslAlt,
            speed: Float(max(loc.speed, 0)),
            accuracy: filtered.accuracy,
            satellitesCount: loc.horizontalAccuracy < 10 ? 12 : (loc.horizontalAccuracy < 25 ? 7 : 4),
            timestampUtc: nowMs
        )

        DispatchQueue.main.async {
            self.currentLocation = gpsPt
            guard self.isTracking && !self.isPaused else { return }

            let minIntervalMs = Int64(self.prefs.trackingIntervalSeconds * 1000)
            let minDist = Double(self.prefs.gpsFilterDistance)
            if let last = self.trackedPoints.last {
                let d = GisAreaCalculator.calculateDistance(lat1: last.latitude, lon1: last.longitude, lat2: gpsPt.latitude, lon2: gpsPt.longitude)
                if d < minDist && (nowMs - self.lastRecordedTimeMs) < minIntervalMs {
                    return
                }
                self.trackedDistanceMeters += d
            }
            self.trackedPoints.append(gpsPt)
            self.lastRecordedTimeMs = nowMs
            self.saveDraft()
        }
    }

    private func saveDraft() {
        guard let data = try? JSONEncoder().encode(trackedPoints) else { return }
        try? data.write(to: StorageUtils.trackDraftURL())
    }

    private func recoverDraftIfAny() {
        guard let data = try? Data(contentsOf: StorageUtils.trackDraftURL()),
              let pts = try? JSONDecoder().decode([GpsPoint].self, from: data),
              !pts.isEmpty else { return }
        trackedPoints = pts
        trackedDistanceMeters = GisAreaCalculator.calculatePathLength(pts)
        isTracking = true
        isPaused = true
    }
}
