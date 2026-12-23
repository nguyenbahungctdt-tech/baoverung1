import Foundation
import CoreLocation

struct GpsPoint: Codable, Equatable, Identifiable {
    var id: Double { Double(timestampUtc) + latitude * 1e-3 + longitude * 1e-6 }
    var latitude: Double
    var longitude: Double
    var altitude: Double = 0.0
    var speed: Float = 0.0
    var accuracy: Float = 0.0
    var satellitesCount: Int = 0
    var timestampUtc: Int64 = Int64(Date().timeIntervalSince1970 * 1000)

    var coordinate: CLLocationCoordinate2D {
        CLLocationCoordinate2D(latitude: latitude, longitude: longitude)
    }

    enum CodingKeys: String, CodingKey {
        case latitude, longitude, altitude, speed, accuracy, satellitesCount, timestampUtc
    }
}

struct SatelliteInfo: Codable, Identifiable {
    var id: Int { svid }
    var svid: Int
    var constellationType: Int
    var azimuth: Float
    var elevation: Float
    var cn0DbHz: Float
    var usedInFix: Bool
}

enum GisShapeType: String, Codable {
    case point = "POINT"
    case line = "LINE"
    case polygon = "POLYGON"
}

struct GisFeature: Identifiable {
    var id: String = ""
    var layerId: Int64 = 0
    var shapeType: GisShapeType
    var points: [GpsPoint]
    var attributes: [String: String] = [:]
    var minLat: Double = 0.0
    var maxLat: Double = 0.0
    var minLon: Double = 0.0
    var maxLon: Double = 0.0
    var centroidLat: Double = 0.0
    var centroidLon: Double = 0.0
    var holes: [[GpsPoint]] = []
}

struct GisStreamingProgress {
    var layerId: Int64 = 0
    var layerName: String = ""
    var renderedCount: Int = 0
    var totalCount: Int = 0
    var isFinished: Bool = false
}

struct TrackLogUiModel: Identifiable {
    var id: Int64
    var title: String
    var fullPoints: [GpsPoint]
    var sampledPoints: [GpsPoint]
    var displayColorHex: String
    var totalDistanceMeters: Double
    var startTimeUtc: Int64
    var category: String = "GPX"
    var minLat: Double = 0.0
    var maxLat: Double = 0.0
    var minLon: Double = 0.0
    var maxLon: Double = 0.0
}

struct PolygonUiModel: Identifiable {
    var id: Int64
    var title: String
    var points: [GpsPoint]
    var centroidLat: Double
    var centroidLon: Double
    var centroidVn2000X: Double = 0.0
    var centroidVn2000Y: Double = 0.0
    var areaSquareMeters: Double
    var areaHa: Double = 0.0
    var displayColorHex: String
    var minLat: Double = 0.0
    var maxLat: Double = 0.0
    var minLon: Double = 0.0
    var maxLon: Double = 0.0
    var compartment: String = ""
    var subCompartment: String = ""
    var plot: String = ""
    var forestCategory: String = ""
    var landTypeCode: String = ""
    var forestOwner: String = ""
}

struct AttributeTableData {
    var layerId: Int64 = 0
    var layerName: String = ""
    var fileType: String = ""
    var coordinateSystem: String = ""
    var columns: [String] = []
    var rows: [FeatureRowItem] = []
}

struct FeatureRowItem: Identifiable {
    var id: String
    var centroidLat: Double
    var centroidLon: Double
    var attributes: [String: String]
}

struct MapExtractData: Codable, Identifiable {
    var id: String = UUID().uuidString
    var title: String
    var officerName: String
    var unit: String
    var department: String
    var province: String
    var district: String
    var commune: String
    var compartment: String
    var subCompartment: String
    var plot: String
    var areaHa: Double
    var centralMeridian: Double
    var zoneDegrees: Int
    var points: [GpsPoint]
    var timestampUtc: Int64 = Int64(Date().timeIntervalSince1970 * 1000)
}
