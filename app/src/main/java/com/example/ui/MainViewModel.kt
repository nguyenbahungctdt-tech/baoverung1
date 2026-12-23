package com.baoverung.app.ui

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.content.Intent
import android.content.ServiceConnection
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.IBinder
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.baoverung.app.data.local.entity.*
import com.baoverung.app.data.model.GisFeature
import com.baoverung.app.data.model.GpsPoint
import com.baoverung.app.data.model.UserSession
import com.baoverung.app.data.model.TrackLogUiModel
import com.baoverung.app.data.model.PolygonUiModel
import com.baoverung.app.gis.GisAreaCalculator
import com.baoverung.app.gis.GpxExporter
import com.baoverung.app.gis.CoordinateSystemConverter
import com.baoverung.app.gis.CoordinateSystemConverter.toNonAccent
import com.baoverung.app.repository.SurveyRepository
import com.baoverung.app.service.GpxTrackingService
import com.baoverung.app.util.EmailSenderHelper
import com.baoverung.app.util.PhotoAttachmentScanner
import com.baoverung.app.util.ReportNamingHelper
import com.baoverung.app.util.WordExportHelper
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import java.io.File
import java.text.SimpleDateFormat
import java.util.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class MeasurementMode {
    NONE, DISTANCE, AREA, NAVIGATION, GPX_DISTANCE, GPX_AREA, MAP_DOWNLOAD
}

enum class SyncStatus {
    SYNCED,    // All items synced
    PENDING,   // Some items waiting for sync
    SYNCING    // Sync in progress
}

data class MapFocusEvent(
    val lat: Double,
    val lon: Double,
    val zoom: Float,
    val timestamp: Long = System.currentTimeMillis()
)

class MainViewModel(application: Application) : AndroidViewModel(application), SensorEventListener {
    private var gisImportJob: kotlinx.coroutines.Job? = null
    val repository = SurveyRepository(application)
    fun getExportDirectory(): File = repository.getExportDirectory()
    private val cloudRepository = com.baoverung.app.repository.CloudSyncRepository()
    private var activeKeyMonitoringListener: com.google.firebase.database.ValueEventListener? = null
    private var currentMonitoredKey: String? = null

    private val _userSession = MutableStateFlow(
        repository.getUserSession().let { saved ->
            if (saved.isLoggedIn && !saved.isOfflineMode && saved.registrationKey.isNotBlank()) {
                saved
            } else {
                UserSession(
                    userId = "usr_guest",
                    displayName = "Khách",
                    email = "",
                    phoneNumber = "",
                    unit = "BQL/Công ty/ KL",
                    department = "Trạm/Phân trường/Tổ/Đội",
                    isLoggedIn = true,
                    isOfflineMode = true
                )
            }
        }
    )
    val userSession: StateFlow<UserSession> = _userSession.asStateFlow()

    private val _compassAzimuth = MutableStateFlow(0f)
    val compassAzimuth: StateFlow<Float> = _compassAzimuth.asStateFlow()

    private val sensorManager = application.getSystemService(Context.SENSOR_SERVICE) as SensorManager

    private val _currentLocation = MutableStateFlow<GpsPoint?>(null)
    val currentLocation: StateFlow<GpsPoint?> = _currentLocation.asStateFlow()

    private val _satellitesCount = MutableStateFlow(0)
    val satellitesCount: StateFlow<Int> = _satellitesCount.asStateFlow()

    private val _satellitesVisible = MutableStateFlow(0)
    val satellitesVisible: StateFlow<Int> = _satellitesVisible.asStateFlow()

    private val _satelliteDetails = MutableStateFlow<List<com.baoverung.app.data.model.SatelliteInfo>>(emptyList())
    val satelliteDetails: StateFlow<List<com.baoverung.app.data.model.SatelliteInfo>> = _satelliteDetails.asStateFlow()

    private val _accelerometerValues = MutableStateFlow(floatArrayOf(0f, 0f, 0f))
    val accelerometerValues: StateFlow<FloatArray> = _accelerometerValues.asStateFlow()

    private val _gravityValues = MutableStateFlow(floatArrayOf(0f, 0f, 0f))
    val gravityValues: StateFlow<FloatArray> = _gravityValues.asStateFlow()

    val waypoints = repository.waypointsFlow.catch { emit(emptyList()) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val trackLogs = repository.trackLogsFlow.catch { emit(emptyList()) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    
    val trackLogsUi = trackLogs.map { list ->
        list.map { entity ->
            val pts = repository.parseTrackPoints(entity.pointsJson)
            val sPts = repository.parseTrackPoints(entity.sampledPointsJson ?: "")
            TrackLogUiModel(
                id = entity.id,
                title = entity.title,
                fullPoints = pts,
                sampledPoints = sPts,
                displayColorHex = entity.displayColorHex,
                totalDistanceMeters = entity.totalDistanceMeters,
                startTimeUtc = entity.startTimeUtc,
                category = entity.category.ifEmpty { "GPX" },
                minLat = if (pts.isEmpty()) 0.0 else pts.minOf { it.latitude },
                maxLat = if (pts.isEmpty()) 0.0 else pts.maxOf { it.latitude },
                minLon = if (pts.isEmpty()) 0.0 else pts.minOf { it.longitude },
                maxLon = if (pts.isEmpty()) 0.0 else pts.maxOf { it.longitude }
            )
        }
    }.catch { emit(emptyList()) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val patrolLogs = repository.patrolLogsFlow.catch { emit(emptyList()) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val floraFaunaLogs = repository.floraFaunaLogsFlow.catch { emit(emptyList()) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val naturalImpactLogs = repository.naturalImpactLogsFlow.catch { emit(emptyList()) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val polygons = repository.polygonsFlow.catch { emit(emptyList()) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val polygonsUi = polygons.map { list ->
        val currentSys = com.baoverung.app.gis.CoordinateSystemConverter.getActiveSystem(repository.prefs)
        list.map { entity ->
            val pts = repository.parseTrackPoints(entity.pointsJson)
            val (rawVx, rawVy) = com.baoverung.app.gis.CoordinateSystemConverter.fromWgs84(entity.centroidLat, entity.centroidLon, currentSys)
            val vx = if (rawVx.isNaN() || rawVx.isInfinite()) 0.0 else rawVx
            val vy = if (rawVy.isNaN() || rawVy.isInfinite()) 0.0 else rawVy
            PolygonUiModel(
                id = entity.id,
                title = entity.title,
                points = pts,
                centroidLat = if (entity.centroidLat.isNaN()) 0.0 else entity.centroidLat,
                centroidLon = if (entity.centroidLon.isNaN()) 0.0 else entity.centroidLon,
                centroidVn2000X = vx,
                centroidVn2000Y = vy,
                areaSquareMeters = if (entity.areaSquareMeters.isNaN()) 0.0 else entity.areaSquareMeters,
                areaHa = if (entity.areaHa.isNaN()) 0.0 else entity.areaHa,
                displayColorHex = entity.displayColorHex,
                minLat = if (pts.isEmpty()) 0.0 else pts.minOf { it.latitude },
                maxLat = if (pts.isEmpty()) 0.0 else pts.maxOf { it.latitude },
                minLon = if (pts.isEmpty()) 0.0 else pts.minOf { it.longitude },
                maxLon = if (pts.isEmpty()) 0.0 else pts.maxOf { it.longitude },
                compartment = entity.compartment,
                subCompartment = entity.subCompartment,
                plot = entity.plot,
                forestCategory = entity.forestCategory,
                landTypeCode = entity.landTypeCode,
                forestOwner = entity.forestOwner
            )
        }
    }.catch { emit(emptyList()) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val dailyJournals = repository.dailyJournalsFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val emailQueue = repository.emailQueueFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val gisLayers = repository.gisLayersFlow.map { layers ->
        layers.filterNotNull().sortedBy { it.priority }
    }.catch { e ->
        Log.e("MainViewModel", "Error in gisLayers flow: ${e.message}", e)
        emit(emptyList())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _activeCoordinateSystem = MutableStateFlow(repository.prefs.activeCoordinateSystem)
    val activeCoordinateSystem: StateFlow<String> = _activeCoordinateSystem.asStateFlow()

    private val _gisRefreshTrigger = MutableStateFlow(0)
    val gisRefreshVersion: StateFlow<Int> = _gisRefreshTrigger.asStateFlow()
    private val _mapBounds = MutableStateFlow<CoordinateSystemConverter.RectD?>(null)

    val gisFeaturesMap = combine(gisLayers, _gisRefreshTrigger) { layers, _ ->
        val featMap = mutableMapOf<Long, List<GisFeature>>()
        for (layer in layers) {
            try {
                if (layer.isVisible && layer.fileType != "MBTILES" && layer.fileType != "SQLITE") {
                    featMap[layer.id] = repository.getFeaturesForLayer(layer)
                }
            } catch (e: Exception) {
                Log.e("MainViewModel", "Error getting features for layer ${layer.id}: ${e.message}")
            }
        }
        featMap.toMap()
    }.flowOn(Dispatchers.IO).catch { emit(emptyMap()) }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    private val _gisStreamingProgress = MutableStateFlow<com.baoverung.app.data.model.GisStreamingProgress?>(null)
    val gisStreamingProgress: StateFlow<com.baoverung.app.data.model.GisStreamingProgress?> = _gisStreamingProgress.asStateFlow()

    fun updateGisStreamingProgress(progress: com.baoverung.app.data.model.GisStreamingProgress?) {
        _gisStreamingProgress.value = progress
    }

    private val _mbtilesReaders = MutableStateFlow<Map<Long, com.baoverung.app.gis.MBTilesReader>>(emptyMap())
    val mbtilesReaders: StateFlow<Map<Long, com.baoverung.app.gis.MBTilesReader>> = _mbtilesReaders.asStateFlow()

    private val _measurementMode = MutableStateFlow(MeasurementMode.NONE)
    val measurementMode: StateFlow<MeasurementMode> = _measurementMode.asStateFlow()

    private val _measurementPoints = MutableStateFlow<List<GpsPoint>>(emptyList())
    val measurementPoints: StateFlow<List<GpsPoint>> = _measurementPoints.asStateFlow()

    private val _targetNavPoint = MutableStateFlow<GpsPoint?>(null)
    val targetNavPoint: StateFlow<GpsPoint?> = _targetNavPoint.asStateFlow()

    val selectedMapSource = MutableStateFlow(repository.prefs.selectedMapSource)

    private val _isTrackingGpx = MutableStateFlow(false)
    val isTrackingGpx: StateFlow<Boolean> = _isTrackingGpx.asStateFlow()

    private val _isTrackPaused = MutableStateFlow(false)
    val isTrackPaused: StateFlow<Boolean> = _isTrackPaused.asStateFlow()

    private val _showTracklogControlDialog = MutableStateFlow(false)
    val showTracklogControlDialog: StateFlow<Boolean> = _showTracklogControlDialog.asStateFlow()

    fun setShowTracklogControlDialog(show: Boolean) {
        _showTracklogControlDialog.value = show
    }

    private val _trackedPoints = MutableStateFlow<List<GpsPoint>>(emptyList())
    val trackedPoints: StateFlow<List<GpsPoint>> = _trackedPoints.asStateFlow()

    private val _previewTrackPoints = MutableStateFlow<List<GpsPoint>>(emptyList())
    val previewTrackPoints: StateFlow<List<GpsPoint>> = _previewTrackPoints.asStateFlow()

    private val _mapFocusRequest = MutableSharedFlow<MapFocusEvent>(replay = 1)
    val mapFocusRequest = _mapFocusRequest.asSharedFlow()

    private val _externalSelectRequest = MutableStateFlow<Any?>(null)
    val externalSelectRequest: StateFlow<Any?> = _externalSelectRequest.asStateFlow()

    private val _vn2000CentralMeridian = MutableStateFlow(repository.prefs.vn2000CentralMeridian)
    val vn2000CentralMeridian: StateFlow<Double> = _vn2000CentralMeridian.asStateFlow()

    private val _vn2000ZoneDegrees = MutableStateFlow(repository.prefs.vn2000ZoneDegrees)
    val vn2000ZoneDegrees: StateFlow<Int> = _vn2000ZoneDegrees.asStateFlow()

    private val _vn2000ProvinceName = MutableStateFlow(repository.prefs.vn2000ProvinceName)
    val vn2000ProvinceName: StateFlow<String> = _vn2000ProvinceName.asStateFlow()

    // Map UI States
    private val _showZoomControls: MutableStateFlow<Boolean> = MutableStateFlow(repository.prefs.showZoomControls)
    val showZoomControls: StateFlow<Boolean> = _showZoomControls.asStateFlow()

    private val _showRotationControls: MutableStateFlow<Boolean> = MutableStateFlow(repository.prefs.showRotationControls)
    val showRotationControls: StateFlow<Boolean> = _showRotationControls.asStateFlow()

    private val _showCompass: MutableStateFlow<Boolean> = MutableStateFlow(repository.prefs.showCompass)
    val showCompass: StateFlow<Boolean> = _showCompass.asStateFlow()

    private val _showZoomLevel: MutableStateFlow<Boolean> = MutableStateFlow(repository.prefs.showZoomLevel)
    val showZoomLevel: StateFlow<Boolean> = _showZoomLevel.asStateFlow()

    private val _showMapCenter: MutableStateFlow<Boolean> = MutableStateFlow(repository.prefs.showMapCenter)
    val showMapCenter: StateFlow<Boolean> = _showMapCenter.asStateFlow()

    private val _showSatelliteInfo: MutableStateFlow<Boolean> = MutableStateFlow(repository.prefs.showSatelliteInfo)
    val showSatelliteInfo: StateFlow<Boolean> = _showSatelliteInfo.asStateFlow()

    private val _showViewAngle: MutableStateFlow<Boolean> = MutableStateFlow(repository.prefs.showViewAngle)
    val showViewAngle: StateFlow<Boolean> = _showViewAngle.asStateFlow()

    private val _showViewLine: MutableStateFlow<Boolean> = MutableStateFlow(repository.prefs.showViewLine)
    val showViewLine: StateFlow<Boolean> = _showViewLine.asStateFlow()

    private val _showMoveDirection: MutableStateFlow<Boolean> = MutableStateFlow(repository.prefs.showMoveDirection)
    val showMoveDirection: StateFlow<Boolean> = _showMoveDirection.asStateFlow()

    private val _showMoveLine: MutableStateFlow<Boolean> = MutableStateFlow(repository.prefs.showMoveLine)
    val showMoveLine: StateFlow<Boolean> = _showMoveLine.asStateFlow()

    private val _showDataLabelsGlobal: MutableStateFlow<Boolean> = MutableStateFlow(repository.prefs.showDataLabelsGlobal)
    val showDataLabelsGlobal: StateFlow<Boolean> = _showDataLabelsGlobal.asStateFlow()

    private val _showGisLabelsGlobal: MutableStateFlow<Boolean> = MutableStateFlow(repository.prefs.showGisLabelsGlobal)
    val showGisLabelsGlobal: StateFlow<Boolean> = _showGisLabelsGlobal.asStateFlow()

    private val _showLabelsGlobal: MutableStateFlow<Boolean> = MutableStateFlow(repository.prefs.showLabelsGlobal)
    val showLabelsGlobal: StateFlow<Boolean> = _showLabelsGlobal.asStateFlow()

    private val _showImagesGlobal: MutableStateFlow<Boolean> = MutableStateFlow(repository.prefs.showImagesGlobal)
    val showImagesGlobal: StateFlow<Boolean> = _showImagesGlobal.asStateFlow()

    private val _showPointsGlobal: MutableStateFlow<Boolean> = MutableStateFlow(repository.prefs.showPointsGlobal)
    val showPointsGlobal: StateFlow<Boolean> = _showPointsGlobal.asStateFlow()

    private val _showTracklogsGlobal: MutableStateFlow<Boolean> = MutableStateFlow(repository.prefs.showTracklogsGlobal)
    val showTracklogsGlobal: StateFlow<Boolean> = _showTracklogsGlobal.asStateFlow()

    fun buildMapUiSettings(): com.baoverung.app.ui.map.MapUiSettings {
        val p = repository.prefs
        return com.baoverung.app.ui.map.MapUiSettings(
            showZoomControls = p.showZoomControls,
            showRotationControls = p.showRotationControls,
            showCompass = p.showCompass,
            showSatelliteInfo = p.showSatelliteInfo,
            showZoomLevel = p.showZoomLevel,
            showMapCenter = p.showMapCenter,
            showViewAngle = p.showViewAngle,
            showViewLine = p.showViewLine,
            showMoveDirection = p.showMoveDirection,
            showMoveLine = p.showMoveLine,
            showDataLabelsGlobal = p.showDataLabelsGlobal,
            showGisLabelsGlobal = p.showGisLabelsGlobal,
            showLabelsGlobal = p.showLabelsGlobal,
            showImagesGlobal = p.showImagesGlobal,
            showPointsGlobal = p.showPointsGlobal,
            showTracklogsGlobal = p.showTracklogsGlobal,
            showLinesGlobal = p.showLinesGlobal,
            showPolygonsGlobal = p.showPolygonsGlobal,
            showIncidentsGlobal = p.showIncidentsGlobal,
            showFloraFaunaGlobal = p.showFloraFaunaGlobal,
            showNaturalImpactGlobal = p.showNaturalImpactGlobal,
            showEditedDataGlobal = p.showEditedDataGlobal,
            imageIconType = p.imageIconType,
            imageIconSize = p.imageIconSize,
            imageColor = p.imageColor,
            showImageLabels = p.showImageLabels,
            imageFontSize = p.imageLabelSize,
            pointIconType = p.pointIconType,
            pointIconSize = p.pointIconSize,
            pointColor = p.pointColor,
            showPointLabels = p.showPointLabels,
            pointFontSize = p.pointLabelSize,
            tracklogWidth = p.tracklogWidth,
            tracklogColor = p.tracklogColor,
            tracklogStyle = p.tracklogStyle,
            showTracklogLabels = p.showTracklogLabels,
            showTracklogValue = p.showTracklogValue,
            tracklogFontSize = p.tracklogFontSize,
            lineWidth = p.lineWidth,
            lineColor = p.lineColor,
            lineStyle = p.lineStyle,
            showLineLabels = p.showLineLabels,
            showLineValue = p.showLineValue,
            lineFontSize = p.lineFontSize,
            polygonWidth = p.polygonWidth,
            polygonBoundaryColor = p.polygonBoundaryColor,
            polygonFillColor = p.polygonFillColor,
            polygonStyle = p.polygonStyle,
            showPolygonLabels = p.showPolygonLabels,
            showPolygonValue = p.showPolygonValue,
            polygonFontSize = p.polygonFontSize,
            incidentIconType = p.incidentIconType,
            incidentIconSize = p.incidentIconSize,
            incidentColor = p.incidentColor,
            showIncidentLabels = p.showIncidentLabels,
            incidentFontSize = p.incidentFontSize,
            floraFaunaIconType = p.floraFaunaIconType,
            floraFaunaIconSize = p.floraFaunaIconSize,
            floraFaunaColor = p.floraFaunaColor,
            showFloraFaunaLabels = p.showFloraFaunaLabels,
            floraFaunaFontSize = p.floraFaunaFontSize,
            naturalImpactIconType = p.naturalImpactIconType,
            naturalImpactIconSize = p.naturalImpactIconSize,
            naturalImpactColor = p.naturalImpactColor,
            showNaturalImpactLabels = p.showNaturalImpactLabels,
            naturalImpactFontSize = p.naturalImpactFontSize,
            editedLineVisible = p.editedLineVisible,
            editedLineColor = p.editedLineColor,
            editedLineWidth = p.editedLineWidth,
            editedLineStyle = p.editedLineStyle,
            editedLineShowLabels = p.editedLineShowLabels,
            editedLineShowValue = p.editedLineShowValue,
            editedLineFontSize = p.editedLineFontSize,
            editedPolygonVisible = p.editedPolygonVisible,
            editedPolygonBoundaryColor = p.editedPolygonBoundaryColor,
            editedPolygonFillColor = p.editedPolygonFillColor,
            editedPolygonWidth = p.editedPolygonWidth,
            editedPolygonStyle = p.editedPolygonStyle,
            editedPolygonShowLabels = p.editedPolygonShowLabels,
            editedPolygonShowArea = p.editedPolygonShowArea,
            editedPolygonFontSize = p.editedPolygonFontSize,
            editedGisVisible = p.editedGisVisible,
            editedGisBoundaryColor = p.editedGisBoundaryColor,
            editedGisFillColor = p.editedGisFillColor,
            editedGisWidth = p.editedGisWidth,
            editedGisStyle = p.editedGisStyle,
            editedGisShowLabels = p.editedGisShowLabels,
            editedGisShowArea = p.editedGisShowArea,
            editedGisFontSize = p.editedGisFontSize,
            distanceUnit = p.distanceUnit,
            areaUnit = p.areaUnit
        )
    }

    private val _uiSettings = MutableStateFlow(buildMapUiSettings())
    val uiSettings: StateFlow<com.baoverung.app.ui.map.MapUiSettings> = _uiSettings.asStateFlow()

    fun refreshUiSettings() {
        _uiSettings.value = buildMapUiSettings()
    }

    private val _showLinesGlobal: MutableStateFlow<Boolean> = MutableStateFlow(repository.prefs.showLinesGlobal)
    val showLinesGlobal: StateFlow<Boolean> = _showLinesGlobal.asStateFlow()

    private val _showPolygonsGlobal: MutableStateFlow<Boolean> = MutableStateFlow(repository.prefs.showPolygonsGlobal)
    val showPolygonsGlobal: StateFlow<Boolean> = _showPolygonsGlobal.asStateFlow()

    private val _showIncidentsGlobal: MutableStateFlow<Boolean> = MutableStateFlow(repository.prefs.showIncidentsGlobal)
    val showIncidentsGlobal: StateFlow<Boolean> = _showIncidentsGlobal.asStateFlow()

    private val _showDailyJournalsGlobal: MutableStateFlow<Boolean> = MutableStateFlow(repository.prefs.showDailyJournalsGlobal)
    val showDailyJournalsGlobal: StateFlow<Boolean> = _showDailyJournalsGlobal.asStateFlow()

    private val _showFloraFaunaGlobal: MutableStateFlow<Boolean> = MutableStateFlow(repository.prefs.showFloraFaunaGlobal)
    val showFloraFaunaGlobal: StateFlow<Boolean> = _showFloraFaunaGlobal.asStateFlow()

    private val _showNaturalImpactGlobal: MutableStateFlow<Boolean> = MutableStateFlow(repository.prefs.showNaturalImpactGlobal)
    val showNaturalImpactGlobal: StateFlow<Boolean> = _showNaturalImpactGlobal.asStateFlow()

    private val _showEditedDataGlobal: MutableStateFlow<Boolean> = MutableStateFlow(repository.prefs.showEditedDataGlobal)
    val showEditedDataGlobal: StateFlow<Boolean> = _showEditedDataGlobal.asStateFlow()

    // Category Settings
    private val _imageIconType: MutableStateFlow<String> = MutableStateFlow(repository.prefs.imageIconType)
    val imageIconType: StateFlow<String> = _imageIconType.asStateFlow()

    private val _imageIconSize: MutableStateFlow<Int> = MutableStateFlow(repository.prefs.imageIconSize)
    val imageIconSize: StateFlow<Int> = _imageIconSize.asStateFlow()

    private val _imageColor: MutableStateFlow<String> = MutableStateFlow(repository.prefs.imageColor)
    val imageColor: StateFlow<String> = _imageColor.asStateFlow()

    private val _showImageLabels: MutableStateFlow<Boolean> = MutableStateFlow(repository.prefs.showImageLabels)
    val showImageLabels: StateFlow<Boolean> = _showImageLabels.asStateFlow()

    private val _imageLabelSize: MutableStateFlow<Int> = MutableStateFlow(repository.prefs.imageLabelSize)
    val imageLabelSize: StateFlow<Int> = _imageLabelSize.asStateFlow()

    private val _imageQuality: MutableStateFlow<Int> = MutableStateFlow(repository.prefs.imageQuality)
    val imageQuality: StateFlow<Int> = _imageQuality.asStateFlow()

    private val _imageResize: MutableStateFlow<Int> = MutableStateFlow(repository.prefs.imageResize)
    val imageResize: StateFlow<Int> = _imageResize.asStateFlow()

    private val _pointIconType: MutableStateFlow<String> = MutableStateFlow(repository.prefs.pointIconType)
    val pointIconType: StateFlow<String> = _pointIconType.asStateFlow()

    private val _pointIconSize: MutableStateFlow<Int> = MutableStateFlow(repository.prefs.pointIconSize)
    val pointIconSize: StateFlow<Int> = _pointIconSize.asStateFlow()

    private val _pointColor: MutableStateFlow<String> = MutableStateFlow(repository.prefs.pointColor)
    val pointColor: StateFlow<String> = _pointColor.asStateFlow()

    private val _showPointLabels: MutableStateFlow<Boolean> = MutableStateFlow(repository.prefs.showPointLabels)
    val showPointLabels: StateFlow<Boolean> = _showPointLabels.asStateFlow()

    private val _pointLabelSize: MutableStateFlow<Int> = MutableStateFlow(repository.prefs.pointLabelSize)
    val pointLabelSize: StateFlow<Int> = _pointLabelSize.asStateFlow()

    private val _tracklogColor: MutableStateFlow<String> = MutableStateFlow(repository.prefs.tracklogColor)
    val tracklogColor: StateFlow<String> = _tracklogColor.asStateFlow()

    private val _tracklogWidth: MutableStateFlow<Float> = MutableStateFlow(repository.prefs.tracklogWidth)
    val tracklogWidth: StateFlow<Float> = _tracklogWidth.asStateFlow()

    private val _tracklogStyle: MutableStateFlow<String> = MutableStateFlow(repository.prefs.tracklogStyle)
    val tracklogStyle: StateFlow<String> = _tracklogStyle.asStateFlow()

    private val _showTracklogLabels: MutableStateFlow<Boolean> = MutableStateFlow(repository.prefs.showTracklogLabels)
    val showTracklogLabels: StateFlow<Boolean> = _showTracklogLabels.asStateFlow()

    private val _showTracklogValue: MutableStateFlow<Boolean> = MutableStateFlow(repository.prefs.showTracklogValue)
    val showTracklogValue: StateFlow<Boolean> = _showTracklogValue.asStateFlow()

    private val _tracklogFontSize: MutableStateFlow<Int> = MutableStateFlow(repository.prefs.tracklogFontSize)
    val tracklogFontSize: StateFlow<Int> = _tracklogFontSize.asStateFlow()

    private val _lineColor: MutableStateFlow<String> = MutableStateFlow(repository.prefs.lineColor)
    val lineColor: StateFlow<String> = _lineColor.asStateFlow()

    private val _lineWidth: MutableStateFlow<Float> = MutableStateFlow(repository.prefs.lineWidth)
    val lineWidth: StateFlow<Float> = _lineWidth.asStateFlow()

    private val _lineStyle: MutableStateFlow<String> = MutableStateFlow(repository.prefs.lineStyle)
    val lineStyle: StateFlow<String> = _lineStyle.asStateFlow()

    private val _showLineLabels: MutableStateFlow<Boolean> = MutableStateFlow(repository.prefs.showLineLabels)
    val showLineLabels: StateFlow<Boolean> = _showLineLabels.asStateFlow()

    private val _showLineValue: MutableStateFlow<Boolean> = MutableStateFlow(repository.prefs.showLineValue)
    val showLineValue: StateFlow<Boolean> = _showLineValue.asStateFlow()

    private val _lineFontSize: MutableStateFlow<Int> = MutableStateFlow(repository.prefs.lineFontSize)
    val lineFontSize: StateFlow<Int> = _lineFontSize.asStateFlow()

    private val _polygonBoundaryColor: MutableStateFlow<String> = MutableStateFlow(repository.prefs.polygonBoundaryColor)
    val polygonBoundaryColor: StateFlow<String> = _polygonBoundaryColor.asStateFlow()

    private val _polygonFillColor: MutableStateFlow<String> = MutableStateFlow(repository.prefs.polygonFillColor)
    val polygonFillColor: StateFlow<String> = _polygonFillColor.asStateFlow()

    private val _polygonWidth: MutableStateFlow<Float> = MutableStateFlow(repository.prefs.polygonWidth)
    val polygonWidth: StateFlow<Float> = _polygonWidth.asStateFlow()

    private val _polygonStyle: MutableStateFlow<String> = MutableStateFlow(repository.prefs.polygonStyle)
    val polygonStyle: StateFlow<String> = _polygonStyle.asStateFlow()

    private val _showPolygonLabels: MutableStateFlow<Boolean> = MutableStateFlow(repository.prefs.showPolygonLabels)
    val showPolygonLabels: StateFlow<Boolean> = _showPolygonLabels.asStateFlow()

    private val _showPolygonValue: MutableStateFlow<Boolean> = MutableStateFlow(repository.prefs.showPolygonValue)
    val showPolygonValue: StateFlow<Boolean> = _showPolygonValue.asStateFlow()

    private val _polygonFontSize: MutableStateFlow<Int> = MutableStateFlow(repository.prefs.polygonFontSize)
    val polygonFontSize: StateFlow<Int> = _polygonFontSize.asStateFlow()

    private val _incidentColor: MutableStateFlow<String> = MutableStateFlow(repository.prefs.incidentColor)
    val incidentColor: StateFlow<String> = _incidentColor.asStateFlow()

    private val _incidentIconType: MutableStateFlow<String> = MutableStateFlow(repository.prefs.incidentIconType)
    val incidentIconType: StateFlow<String> = _incidentIconType.asStateFlow()

    private val _incidentIconSize: MutableStateFlow<Int> = MutableStateFlow(repository.prefs.incidentIconSize)
    val incidentIconSize: StateFlow<Int> = _incidentIconSize.asStateFlow()

    private val _showIncidentLabels: MutableStateFlow<Boolean> = MutableStateFlow(repository.prefs.showIncidentLabels)
    val showIncidentLabels: StateFlow<Boolean> = _showIncidentLabels.asStateFlow()

    private val _incidentFontSize: MutableStateFlow<Int> = MutableStateFlow(repository.prefs.incidentFontSize)
    val incidentFontSize: StateFlow<Int> = _incidentFontSize.asStateFlow()

    private val _floraFaunaColor: MutableStateFlow<String> = MutableStateFlow(repository.prefs.floraFaunaColor)
    val floraFaunaColor: StateFlow<String> = _floraFaunaColor.asStateFlow()

    private val _floraFaunaIconType: MutableStateFlow<String> = MutableStateFlow(repository.prefs.floraFaunaIconType)
    val floraFaunaIconType: StateFlow<String> = _floraFaunaIconType.asStateFlow()

    private val _floraFaunaIconSize: MutableStateFlow<Int> = MutableStateFlow(repository.prefs.floraFaunaIconSize)
    val floraFaunaIconSize: StateFlow<Int> = _floraFaunaIconSize.asStateFlow()

    private val _showFloraFaunaLabels: MutableStateFlow<Boolean> = MutableStateFlow(repository.prefs.showFloraFaunaLabels)
    val showFloraFaunaLabels: StateFlow<Boolean> = _showFloraFaunaLabels.asStateFlow()

    private val _floraFaunaFontSize: MutableStateFlow<Int> = MutableStateFlow(repository.prefs.floraFaunaFontSize)
    val floraFaunaFontSize: StateFlow<Int> = _floraFaunaFontSize.asStateFlow()

    private val _naturalImpactColor: MutableStateFlow<String> = MutableStateFlow(repository.prefs.naturalImpactColor)
    val naturalImpactColor: StateFlow<String> = _naturalImpactColor.asStateFlow()

    private val _naturalImpactIconType: MutableStateFlow<String> = MutableStateFlow(repository.prefs.naturalImpactIconType)
    val naturalImpactIconType: StateFlow<String> = _naturalImpactIconType.asStateFlow()

    private val _naturalImpactIconSize: MutableStateFlow<Int> = MutableStateFlow(repository.prefs.naturalImpactIconSize)
    val naturalImpactIconSize: StateFlow<Int> = _naturalImpactIconSize.asStateFlow()

    private val _showNaturalImpactLabels: MutableStateFlow<Boolean> = MutableStateFlow(repository.prefs.showNaturalImpactLabels)
    val showNaturalImpactLabels: StateFlow<Boolean> = _showNaturalImpactLabels.asStateFlow()

    private val _naturalImpactFontSize: MutableStateFlow<Int> = MutableStateFlow(repository.prefs.naturalImpactFontSize)
    val naturalImpactFontSize: StateFlow<Int> = _naturalImpactFontSize.asStateFlow()

    private val _landmarkColor: MutableStateFlow<String> = MutableStateFlow(repository.prefs.landmarkColor)
    val landmarkColor: StateFlow<String> = _landmarkColor.asStateFlow()

    private val _landmarkIconType: MutableStateFlow<String> = MutableStateFlow(repository.prefs.landmarkIconType)
    val landmarkIconType: StateFlow<String> = _landmarkIconType.asStateFlow()

    private val _landmarkIconSize: MutableStateFlow<Int> = MutableStateFlow(repository.prefs.landmarkIconSize)
    val landmarkIconSize: StateFlow<Int> = _landmarkIconSize.asStateFlow()

    private val _showLandmarkLabels: MutableStateFlow<Boolean> = MutableStateFlow(repository.prefs.showLandmarkLabels)
    val showLandmarkLabels: StateFlow<Boolean> = _showLandmarkLabels.asStateFlow()

    private val _showLandmarkCode: MutableStateFlow<Boolean> = MutableStateFlow(repository.prefs.showLandmarkCode)
    val showLandmarkCode: StateFlow<Boolean> = _showLandmarkCode.asStateFlow()

    private val _landmarkLabelSize: MutableStateFlow<Int> = MutableStateFlow(repository.prefs.landmarkLabelSize)
    val landmarkLabelSize: StateFlow<Int> = _landmarkLabelSize.asStateFlow()

    private val _distanceUnit: MutableStateFlow<String> = MutableStateFlow(repository.prefs.distanceUnit)
    val distanceUnit: StateFlow<String> = _distanceUnit.asStateFlow()

    private val _areaUnit: MutableStateFlow<String> = MutableStateFlow(repository.prefs.areaUnit)
    val areaUnit: StateFlow<String> = _areaUnit.asStateFlow()

    private val _gpsFilterDistance: MutableStateFlow<Float> = MutableStateFlow(repository.prefs.gpsFilterDistance)
    val gpsFilterDistance: StateFlow<Float> = _gpsFilterDistance.asStateFlow()

    private val _trackingIntervalSeconds: MutableStateFlow<Int> = MutableStateFlow(repository.prefs.trackingIntervalSeconds)
    val trackingIntervalSeconds: StateFlow<Int> = _trackingIntervalSeconds.asStateFlow()

    private val _antennaHeight: MutableStateFlow<Float> = MutableStateFlow(repository.prefs.antennaHeight)
    val antennaHeight: StateFlow<Float> = _antennaHeight.asStateFlow()

    private val _useAGps: MutableStateFlow<Boolean> = MutableStateFlow(repository.prefs.useAGps)
    val useAGps: StateFlow<Boolean> = _useAGps.asStateFlow()

    private val _shakeToMoveMap: MutableStateFlow<Boolean> = MutableStateFlow(repository.prefs.shakeToMoveMap)
    val shakeToMoveMap: StateFlow<Boolean> = _shakeToMoveMap.asStateFlow()

    private val _keepScreenOn: MutableStateFlow<Boolean> = MutableStateFlow(repository.prefs.keepScreenOn)
    val keepScreenOn: StateFlow<Boolean> = _keepScreenOn.asStateFlow()

    private val _fixMbTilesDisplay: MutableStateFlow<Boolean> = MutableStateFlow(repository.prefs.fixMbTilesDisplay)
    val fixMbTilesDisplay: StateFlow<Boolean> = _fixMbTilesDisplay.asStateFlow()

    private val _defaultIncidentLeader: MutableStateFlow<String> = MutableStateFlow(repository.prefs.defaultIncidentLeader)
    val defaultIncidentLeader: StateFlow<String> = _defaultIncidentLeader.asStateFlow()

    private val _defaultIncidentField: MutableStateFlow<String> = MutableStateFlow(repository.prefs.defaultIncidentField)
    val defaultIncidentField: StateFlow<String> = _defaultIncidentField.asStateFlow()

    private val _syncStatus: MutableStateFlow<SyncStatus> = MutableStateFlow(SyncStatus.SYNCED)
    val syncStatus: StateFlow<SyncStatus> = _syncStatus.asStateFlow()

    var trackingService: GpxTrackingService? = null
    private var isBound = false

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val binder = service as GpxTrackingService.LocalBinder
            trackingService = binder.getService()
            isBound = true
            viewModelScope.launch { trackingService?.currentLocation?.collect { _currentLocation.value = it } }
            viewModelScope.launch { trackingService?.isTracking?.collect { _isTrackingGpx.value = it } }
            viewModelScope.launch { trackingService?.isPaused?.collect { _isTrackPaused.value = it } }
            viewModelScope.launch { trackingService?.trackedPoints?.collect { _trackedPoints.value = it } }
            viewModelScope.launch { trackingService?.satellitesCount?.collect { _satellitesCount.value = it } }
            viewModelScope.launch { trackingService?.satellitesVisible?.collect { _satellitesVisible.value = it } }
            viewModelScope.launch { trackingService?.satelliteDetails?.collect { _satelliteDetails.value = it } }
        }
        override fun onServiceDisconnected(name: ComponentName?) { trackingService = null; isBound = false }
    }

    private var sensorsRegistered = false

    fun setSensorsActive(active: Boolean) {
        if (active) {
            if (sensorsRegistered) return
            sensorsRegistered = true
            val rotSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            if (rotSensor != null) {
                sensorManager.registerListener(this, rotSensor, SensorManager.SENSOR_DELAY_NORMAL)
            } else {
                sensorManager.getDefaultSensor(Sensor.TYPE_ORIENTATION)?.also { sensor ->
                    sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_NORMAL)
                }
            }
            sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.also { sensor ->
                sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI)
            }
            sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY)?.also { sensor ->
                sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI)
            }
            trackingService?.setAppForegroundState(true)
        } else {
            if (!sensorsRegistered) return
            sensorsRegistered = false
            sensorManager.unregisterListener(this)
            trackingService?.setAppForegroundState(false)
        }
    }

    fun startLocationUpdates() { trackingService?.startLocationListening() }

    init {
        com.baoverung.app.gis.CoordinateSystemConverter.initialize(application)
        setSensorsActive(true)
        val serviceIntent = Intent(application, GpxTrackingService::class.java)
        application.bindService(serviceIntent, serviceConnection, Context.BIND_AUTO_CREATE)

        viewModelScope.launch {
            gisLayers.collect { layers ->
                val currentReaderMap = _mbtilesReaders.value.toMutableMap()
                for (layer in layers) {
                    if (layer.isVisible) {
                        if ((layer.fileType == "MBTILES" || layer.fileType == "SQLITE") && !currentReaderMap.containsKey(layer.id)) {
                            currentReaderMap[layer.id] = com.baoverung.app.gis.MBTilesReader(File(layer.filePath))
                        }
                    }
                }
                _mbtilesReaders.value = currentReaderMap
            }
        }

        if (_currentLocation.value == null) {
            _currentLocation.value = GpsPoint(latitude = repository.prefs.lastMapLat, longitude = repository.prefs.lastMapLon, altitude = 1480.0, speed = 0f, accuracy = 3.5f, satellitesCount = 14)
        }
        viewModelScope.launch { _mapFocusRequest.emit(MapFocusEvent(repository.prefs.lastMapLat, repository.prefs.lastMapLon, repository.prefs.lastMapZoom)) }

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val layers = repository.db.gisLayerDao().getAllGisLayersList()
                for (layer in layers) {
                    if (layer.fileType != "WMS_TMS") {
                        val file = File(layer.filePath)
                        if (!file.exists()) {
                            Log.w("MainViewModel", "Cleaning missing GIS layer from DB: ${layer.name} (${layer.filePath})")
                            repository.deleteGisLayer(layer.id)
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e("MainViewModel", "Startup layer cleanup error: ${e.message}")
            }
        }

        checkAndSyncDefaultLayersForUnit(_userSession.value.unit)

        // --- Optimized Maintenance Loop (Grouped for performance) ---
        viewModelScope.launch {
            var tick = 0L
            while (true) {
                // 1. Measurement updates (every 2s)
                if (_measurementMode.value == MeasurementMode.GPX_DISTANCE || _measurementMode.value == MeasurementMode.GPX_AREA) {
                    _currentLocation.value?.let { loc ->
                        val lastPoint = _measurementPoints.value.lastOrNull()
                        if (lastPoint == null || com.baoverung.app.gis.GisAreaCalculator.calculateDistance(lastPoint.latitude, lastPoint.longitude, loc.latitude, loc.longitude) > 2.0) {
                            _measurementPoints.value = _measurementPoints.value + loc
                        }
                    }
                }

                // 2. Sync Status (every 10s)
                if (tick % 5 == 0L) updateSyncStatus()

                // 3. Auto Report (every 30s)
                if (tick % 15 == 0L) checkAndRunDailyAutoReportExport(getApplication())

                // 4. Cloud Sync (every 60s)
                if (tick % 30 == 0L) runCloudSync()

                // 5. Key Validity (every 300s)
                if (tick % 150 == 0L) checkKeyValidityInBackground()

                // 6. Auto-GPX Idle Restart Check (every 60s)
                if (tick % 30 == 0L) checkAutoGpxIdleRestart()

                tick++
                kotlinx.coroutines.delay(2000L)
            }
        }


        viewModelScope.launch {
            userSession.collect { session ->
                if (session.isLoggedIn && !session.isOfflineMode && session.registrationKey.isNotEmpty()) {
                    startKeyMonitoring(session.registrationKey)
                } else {
                    stopKeyMonitoring()
                }
            }
        }
    }

    private suspend fun updateSyncStatus() = withContext(Dispatchers.IO) {
        try {
            if (_syncStatus.value == SyncStatus.SYNCING) return@withContext
            val hasUnsynced = repository.getUnsyncedWaypoints().isNotEmpty() ||
                    repository.getUnsyncedTracks().isNotEmpty() ||
                    repository.getUnsyncedPatrols().isNotEmpty() ||
                    repository.getUnsyncedJournals().isNotEmpty() ||
                    repository.getUnsyncedFloraFauna().isNotEmpty() ||
                    repository.getUnsyncedNaturalImpacts().isNotEmpty()
            
            _syncStatus.value = if (hasUnsynced) SyncStatus.PENDING else SyncStatus.SYNCED
        } catch (_: Throwable) {}
    }


    private suspend fun runCloudSync() = withContext(Dispatchers.IO) {
        try {
            val session = _userSession.value
            if (!session.isActivated()) return@withContext

            // Trigger automatic Google Drive sync for new field photos and report packages
            try {
                com.baoverung.app.service.GoogleDriveSyncWorker.triggerImmediateSync(getApplication())
            } catch (e: Exception) {
                Log.e("MainViewModel", "Drive sync worker trigger failed: ${e.message}")
            }
            
            // Always sync personnel/officer info (BVR Force Data)
            try {
                cloudRepository.updatePersonnelInfo(session)
            } catch (e: Exception) {
                Log.e("MainViewModel", "Update personnel info failed: ${e.message}")
            }

            // Only sync heavy field data if allowed by the activation key configuration on web admin
            if (!session.canSync) {
                Log.d("MainViewModel", "Field data sync is disabled from Web Admin for this key.")
                updateSyncStatus()
                return@withContext
            }

            val cm = _vn2000CentralMeridian.value
            val prov = _vn2000ProvinceName.value
            val zone = _vn2000ZoneDegrees.value
            
            val currentSystem = com.baoverung.app.gis.CoordinateSystemConverter.SYSTEMS.find { it.id == _activeCoordinateSystem.value }
                ?: com.baoverung.app.gis.CoordinateSystemConverter.SYSTEMS.firstOrNull() ?: com.baoverung.app.gis.CoordinateSystemConverter.getActiveSystem(_activeCoordinateSystem.value)
            val systemName = currentSystem.name

            _syncStatus.value = SyncStatus.SYNCING
            repository.getUnsyncedWaypoints().forEach { if (cloudRepository.syncWaypoint(session, it, cm, prov, zone, systemName)) repository.markWaypointSynced(it.id) }
            repository.getUnsyncedTracks().forEach { if (cloudRepository.syncTrack(session, it, cm, prov, zone, systemName)) repository.markTrackSynced(it.id) }
            repository.getUnsyncedPolygons().forEach { if (cloudRepository.syncPolygon(session, it, cm, prov, zone, systemName)) repository.markPolygonSynced(it.id) }
            repository.getUnsyncedPatrols().forEach { if (cloudRepository.syncPatrol(session, it, cm, prov, zone, systemName)) repository.markPatrolSynced(it.id) }
            repository.getUnsyncedJournals().forEach { if (cloudRepository.syncDailyJournal(session, it, cm, prov, zone, systemName)) repository.markJournalSynced(it.id) }
            repository.getUnsyncedFloraFauna().forEach { if (cloudRepository.syncFloraFauna(session, it, cm, prov, zone, systemName)) repository.markFloraFaunaSynced(it.id) }
            repository.getUnsyncedNaturalImpacts().forEach { if (cloudRepository.syncNaturalImpact(session, it, cm, prov, zone, systemName)) repository.markNaturalImpactSynced(it.id) }
            syncPendingMapExtracts(session)

            if (session.registrationKey.isNotBlank()) {
                try {
                    FirebaseDatabase.getInstance().reference
                        .child("ActivationKeys")
                        .child(session.registrationKey)
                        .child("lastSyncAt")
                        .setValue(System.currentTimeMillis())
                } catch (_: Exception) {}
            }
        } catch (e: Exception) { 
            Log.e("MainViewModel", "runCloudSync error: ${e.message}")
        } finally {
            updateSyncStatus()
        }
    }

    private suspend fun syncPendingMapExtracts(session: UserSession) {
        try {
            val expDir = repository.getExportDirectory()
            val pendingFiles = expDir.listFiles { _, name -> name.startsWith("pending_extract_") && name.endsWith(".json") } ?: return
            for (metaFile in pendingFiles) {
                try {
                    val obj = org.json.JSONObject(metaFile.readText())
                    val pdfFile = File(obj.optString("pdfPath", ""))
                    if (!pdfFile.exists()) {
                        metaFile.delete()
                        continue
                    }
                    val ptsArr = obj.optJSONArray("points") ?: org.json.JSONArray()
                    val pts = mutableListOf<GpsPoint>()
                    for (idx in 0 until ptsArr.length()) {
                        val p = ptsArr.optJSONObject(idx) ?: continue
                        pts.add(GpsPoint(p.optDouble("lat", 0.0), p.optDouble("lon", 0.0)))
                    }
                    val data = com.baoverung.app.util.MapExtractData(
                        title = obj.optString("title", "Trích lục bản đồ"),
                        objectName = obj.optString("objectName", ""),
                        subCompartment = obj.optString("subCompartment", ""),
                        compartment = obj.optString("compartment", ""),
                        subZone = obj.optString("subZone", ""),
                        forestOwner = obj.optString("forestOwner", ""),
                        administrativeLocation = obj.optString("administrativeLocation", ""),
                        centerWgs84 = GpsPoint(obj.optDouble("centerLat", 0.0), obj.optDouble("centerLon", 0.0)),
                        centerVn2000 = obj.optDouble("centerVx", 0.0) to obj.optDouble("centerVy", 0.0),
                        points = pts,
                        scale = obj.optInt("scale", 2000),
                        officerName = obj.optString("officerName", ""),
                        department = obj.optString("department", ""),
                        unit = obj.optString("unit", ""),
                        timestamp = obj.optLong("timestamp", System.currentTimeMillis()),
                        centralMeridian = obj.optDouble("centralMeridian", 107.75),
                        coordinateSystemName = obj.optString("coordinateSystemName", "VN-2000")
                    )
                    if (cloudRepository.syncMapExtract(session, data, pdfFile)) {
                        metaFile.delete()
                    }
                } catch (e: Exception) {
                    Log.e("MainViewModel", "syncPendingMapExtracts item error: ${e.message}")
                }
            }
        } catch (e: Exception) {
            Log.e("MainViewModel", "syncPendingMapExtracts error: ${e.message}")
        }
    }

    private suspend fun checkKeyValidityInBackground() {
        val session = _userSession.value
        if (!session.isLoggedIn || session.isOfflineMode) return
        
        val key = session.registrationKey.ifEmpty {
            getApplication<Application>().getSharedPreferences("baoverung_prefs", Context.MODE_PRIVATE).getString("last_key", "") ?: ""
        }
        if (key.isEmpty()) {
            withContext(Dispatchers.Main) {
                logout()
                android.widget.Toast.makeText(getApplication(), "Chưa có mã kích hoạt. Vui lòng đăng ký mã key!", android.widget.Toast.LENGTH_LONG).show()
            }
            return
        }
        
        val androidId = android.provider.Settings.Secure.getString(getApplication<Application>().contentResolver, android.provider.Settings.Secure.ANDROID_ID) ?: "unknown"
        val result = cloudRepository.verifyActivationKey(key, androidId, isLogin = false)
        if (!result.isValid) {
            if (!result.isNetworkError) {
                withContext(Dispatchers.Main) {
                    logout()
                    android.widget.Toast.makeText(getApplication(), "Mã kích hoạt bị hủy hoặc hết hạn: ${result.message}", android.widget.Toast.LENGTH_LONG).show()
                }
            }
        } else {
            val restoredName = if (session.displayName.isBlank() || session.displayName == "Khách") result.registeredName.ifBlank { session.displayName } else session.displayName
            val restoredEmail = if (session.email.isBlank() || session.email == "khach@daithanhforest.vn") result.registeredEmail.ifBlank { session.email } else session.email
            val restoredPhone = session.phoneNumber.ifBlank { result.registeredPhone }
            val restoredUnit = if (session.unit.isBlank() || session.unit == "BQL/Công ty/ KL") result.registeredUnit.ifBlank { session.unit } else session.unit
            val restoredDept = if (session.department.isBlank() || session.department == "Trạm/Phân trường/Tổ/Đội") result.registeredDept.ifBlank { session.department } else session.department
            if (result.message != session.expiryDate || result.permissions != session.permissions || result.canSync != session.canSync ||
                restoredName != session.displayName || restoredEmail != session.email || restoredPhone != session.phoneNumber ||
                restoredUnit != session.unit || restoredDept != session.department) {
                val updatedSession = session.copy(
                    displayName = restoredName,
                    email = restoredEmail,
                    phoneNumber = restoredPhone,
                    unit = restoredUnit,
                    department = restoredDept,
                    expiryDate = result.message ?: session.expiryDate,
                    permissions = result.permissions,
                    canSync = result.canSync,
                    autoGpx = result.autoGpx
                )
                repository.saveUserSession(updatedSession)
                _userSession.value = updatedSession
            }
        }
    }

    fun activateWithKey(rawKey: String, onResult: (com.baoverung.app.repository.KeyValidationResult) -> Unit) {
        val cleanKey = rawKey.trim().uppercase()
        if (cleanKey.isBlank()) {
            onResult(com.baoverung.app.repository.KeyValidationResult(false, "Vui lòng nhập mã Key!"))
            return
        }
        viewModelScope.launch {
            val androidId = android.provider.Settings.Secure.getString(getApplication<Application>().contentResolver, android.provider.Settings.Secure.ANDROID_ID) ?: "unknown"
            val result = withContext(Dispatchers.IO) {
                cloudRepository.verifyActivationKey(cleanKey, androidId, isLogin = true, userInfo = null)
            }
            if (result.isValid) {
                val prefs = getApplication<Application>().getSharedPreferences("baoverung_prefs", Context.MODE_PRIVATE)
                prefs.edit().putString("last_key", cleanKey).apply()
                val session = UserSession(
                    userId = "usr_${System.currentTimeMillis()}",
                    displayName = result.registeredName.ifBlank { "Khách" },
                    email = result.registeredEmail,
                    phoneNumber = result.registeredPhone,
                    unit = result.registeredUnit.ifBlank { "BQL/Công ty/ KL" },
                    department = result.registeredDept.ifBlank { "Trạm/Phân trường/Tổ/Đội" },
                    registrationKey = cleanKey,
                    expiryDate = result.message ?: "",
                    permissions = result.permissions,
                    autoGpx = result.autoGpx,
                    canSync = result.canSync,
                    loginTimestamp = System.currentTimeMillis(),
                    photoUrl = "",
                    isLoggedIn = true,
                    isOfflineMode = false
                )
                repository.saveUserSession(session)
                _userSession.value = session
            }
            onResult(result)
        }
    }

    fun updateUserProfile(
        name: String,
        email: String,
        phone: String,
        unit: String,
        dept: String,
        onResult: (Boolean, String) -> Unit
    ) {
        val session = _userSession.value
        val cleanName = name.trim()
        val cleanEmail = email.trim()
        val cleanPhone = phone.trim()
        val cleanUnit = unit.trim()
        val cleanDept = dept.trim()
        if (cleanName.isBlank() || cleanEmail.isBlank() || cleanPhone.isBlank() || cleanUnit.isBlank() || cleanDept.isBlank()) {
            onResult(false, "Vui lòng nhập đầy đủ Tên, Gmail, SĐT, Đơn vị và Bộ phận!")
            return
        }
        viewModelScope.launch {
            val androidId = android.provider.Settings.Secure.getString(getApplication<Application>().contentResolver, android.provider.Settings.Secure.ANDROID_ID) ?: "unknown"
            val (ok, msg) = if (session.isActivated()) {
                withContext(Dispatchers.IO) {
                    cloudRepository.updateProfileForKey(
                        key = session.registrationKey,
                        deviceId = androidId,
                        name = cleanName,
                        email = cleanEmail,
                        phone = cleanPhone,
                        unit = cleanUnit,
                        dept = cleanDept
                    )
                }
            } else {
                true to "Đã lưu thông tin cục bộ!"
            }
            if (ok) {
                val updated = session.copy(
                    displayName = cleanName,
                    email = cleanEmail,
                    phoneNumber = cleanPhone,
                    unit = cleanUnit,
                    department = cleanDept
                )
                repository.saveUserSession(updated)
                _userSession.value = updated
                val prefs = getApplication<Application>().getSharedPreferences("baoverung_prefs", Context.MODE_PRIVATE)
                prefs.edit()
                    .putString("last_name", cleanName)
                    .putString("last_email", cleanEmail)
                    .putString("last_phone", cleanPhone)
                    .putString("last_unit", cleanUnit)
                    .putString("last_dept", cleanDept)
                    .apply()
            }
            onResult(ok, msg)
        }
    }

    fun login(email: String, displayName: String, phoneNumber: String, unit: String, department: String, registrationKey: String, expiry: String, perms: String, autoGpx: Boolean, canSync: Boolean) {
        val session = UserSession(
            userId = "usr_${System.currentTimeMillis()}", 
            displayName = displayName, 
            email = email, 
            phoneNumber = phoneNumber, 
            unit = unit, 
            department = department, 
            registrationKey = registrationKey,
            expiryDate = expiry, 
            permissions = perms, 
            autoGpx = autoGpx,
            canSync = canSync,
            loginTimestamp = System.currentTimeMillis(), 
            photoUrl = "", 
            isLoggedIn = true, 
            isOfflineMode = false
        )
        repository.saveUserSession(session); _userSession.value = session
        checkAndSyncDefaultLayersForUnit(unit)
    }

    fun continueAsOfflineGuest() {
        val session = UserSession(
            userId = "usr_guest",
            displayName = "Khách",
            email = "",
            phoneNumber = "",
            unit = "BQL/Công ty/ KL",
            department = "Trạm/Phân trường/Tổ/Đội",
            photoUrl = "",
            isLoggedIn = true,
            isOfflineMode = true
        )
        _userSession.value = session
    }

    fun logout() { 
        stopKeyMonitoring()
        repository.prefs.clearSession()
        continueAsOfflineGuest()
    }

    fun startGpxTracking(context: Context? = null) {
        if (isReadOnlyUser()) { notifyReadOnlyRestriction(context); return }
        val intent = Intent(getApplication(), GpxTrackingService::class.java).apply { 
            action = GpxTrackingService.ACTION_START_TRACKING 
        }
        androidx.core.content.ContextCompat.startForegroundService(getApplication(), intent)
        trackingService?.startTracking()
    }

    fun pauseGpxTracking() {
        trackingService?.pauseTracking()
        _isTrackPaused.value = true
        try {
            val appCtx = getApplication<Application>()
            appCtx.startService(Intent(appCtx, GpxTrackingService::class.java).apply {
                action = GpxTrackingService.ACTION_PAUSE_TRACKING
            })
        } catch (_: Throwable) {}
    }

    fun resumeGpxTracking() {
        trackingService?.resumeTracking()
        _isTrackPaused.value = false
        try {
            val appCtx = getApplication<Application>()
            appCtx.startService(Intent(appCtx, GpxTrackingService::class.java).apply {
                action = GpxTrackingService.ACTION_RESUME_TRACKING
            })
        } catch (_: Throwable) {}
    }

    fun cancelGpxTracking(context: Context? = null) {
        val appCtx = getApplication<Application>()
        _showTracklogControlDialog.value = false
        _isTrackPaused.value = false
        try {
            val draftFile = java.io.File(appCtx.filesDir, "active_tracklog_draft.json")
            if (draftFile.exists()) draftFile.delete()
        } catch (_: Throwable) {}
        try {
            trackingService?.cancelTracking()
            appCtx.startService(Intent(appCtx, GpxTrackingService::class.java).apply {
                action = GpxTrackingService.ACTION_CANCEL_TRACKING
            })
        } catch (_: Throwable) {}
        android.widget.Toast.makeText(context ?: appCtx, "Đã hủy ghi Tracklog", android.widget.Toast.LENGTH_SHORT).show()
    }

    fun stopAndSaveGpxTracking(title: String, context: Context? = null) {
        if (isReadOnlyUser()) { notifyReadOnlyRestriction(context); return }
        _showTracklogControlDialog.value = false
        _isTrackPaused.value = false
        val appCtx = getApplication<Application>()
        val servicePoints = trackingService?.trackedPoints?.value ?: emptyList()
        val draftFile = java.io.File(appCtx.filesDir, "active_tracklog_draft.json")
        val points = if (servicePoints.isNotEmpty()) {
            servicePoints
        } else if (draftFile.exists()) {
            try { repository.parseTrackPointsFromJson(draftFile.readText()) } catch (_: Exception) { emptyList() }
        } else {
            emptyList()
        }

        if (com.baoverung.app.gis.GisAreaCalculator.calculatePathLength(points) < 5.0) {
            android.widget.Toast.makeText(context ?: appCtx, "Đường quá ngắn!", android.widget.Toast.LENGTH_SHORT).show()
            try {
                trackingService?.stopTracking()
                appCtx.startService(Intent(appCtx, GpxTrackingService::class.java).apply { action = GpxTrackingService.ACTION_STOP_TRACKING })
            } catch (_: Throwable) {}
            if (draftFile.exists()) try { draftFile.delete() } catch (_: Exception) {}
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val finalTitle = if (title.isBlank() || title.startsWith("Tracklog") || title.startsWith("vet")) {
                    val count = repository.db.trackLogDao().getAllTrackLogsList().size + 1
                    "Track $count"
                } else {
                    title
                }
                
                repository.saveTrackLog(
                    title = finalTitle,
                    startTimeUtc = if (points.isNotEmpty()) points.first().timestampUtc else System.currentTimeMillis(),
                    endTimeUtc = System.currentTimeMillis(),
                    points = points,
                    category = "GPX"
                )
                if (draftFile.exists()) try { draftFile.delete() } catch (_: Exception) {}
                withContext(Dispatchers.Main) {
                    android.widget.Toast.makeText(appCtx, "Đã lưu Tracklog: $finalTitle", android.widget.Toast.LENGTH_SHORT).show()
                }
                runCloudSync()
            } catch (e: Throwable) {
                Log.e("MainViewModel", "Error in stopAndSaveGpxTracking: ${e.message}", e)
                withContext(Dispatchers.Main) {
                    android.widget.Toast.makeText(appCtx, "Lỗi lưu Tracklog: ${e.localizedMessage}", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        }
        try {
            trackingService?.stopTracking()
            appCtx.startService(Intent(appCtx, GpxTrackingService::class.java).apply { action = GpxTrackingService.ACTION_STOP_TRACKING })
        } catch (_: Throwable) {}
    }

    fun saveWaypoint(title: String, desc: String, lat: Double, lon: Double, shouldReport: Boolean, photoPath: String?, context: Context? = null, watermarkSettings: com.baoverung.app.util.WatermarkHelper.WatermarkSettings = com.baoverung.app.util.WatermarkHelper.WatermarkSettings()) {
        if (isReadOnlyUser()) { notifyReadOnlyRestriction(context); return }
        val appCtx = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val finalPhotoPath = if (photoPath != null && (context ?: appCtx) != null) {
                    val photoIdx = repository.getTodayPhotoCount() + 1
                    val photoName = if (title.isBlank() || title.startsWith("Ảnh") || title.startsWith("Hình")) "Hình $photoIdx" else title
                    processPhotoWithWatermark(context ?: appCtx, photoPath, currentLocation.value ?: GpsPoint(lat, lon), photoName, watermarkSettings)
                } else photoPath
                val count = repository.db.waypointDao().getAllWaypointsList().size + 1
                val finalTitle = if (title.isBlank()) "Điểm $count" else title
                val savedId = repository.saveWaypoint(
                    title = finalTitle,
                    description = desc,
                    latitude = lat,
                    longitude = lon,
                    altitude = currentLocation.value?.altitude ?: 0.0,
                    accuracy = currentLocation.value?.accuracy ?: 0f,
                    satellitesCount = currentLocation.value?.satellitesCount ?: 0,
                    photoPath = finalPhotoPath
                )
                withContext(Dispatchers.Main) {
                    android.widget.Toast.makeText(appCtx, "Đã lưu điểm: $finalTitle", android.widget.Toast.LENGTH_SHORT).show()
                }
                runCloudSync()
                if (shouldReport && context != null) {
                    if (_userSession.value.isActivated()) {
                        val savedWp = repository.db.waypointDao().getById(savedId)
                        if (savedWp != null) {
                            sendWaypointReport(context, savedWp)
                        }
                    } else {
                        withContext(Dispatchers.Main) {
                            android.widget.Toast.makeText(appCtx, "Đã lưu điểm. Gửi báo cáo Gmail yêu cầu kích hoạt mã Key.", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            } catch (e: Throwable) {
                Log.e("MainViewModel", "Error in saveWaypoint: ${e.message}", e)
                withContext(Dispatchers.Main) {
                    android.widget.Toast.makeText(appCtx, "Lỗi lưu điểm khảo sát: ${e.localizedMessage}", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private suspend fun saveOrResolvePhotoPath(
        context: Context,
        path: String,
        index: Int,
        prefix: String,
        watermarkSettings: com.baoverung.app.util.WatermarkHelper.WatermarkSettings = _watermarkSettings.value
    ): String = withContext(Dispatchers.IO) {
        if (path.isBlank()) return@withContext path
        val cleanPath = if (path.startsWith("file://")) android.net.Uri.parse(path).path ?: path else path
        if (cleanPath.contains("TEMP_IMG_") || cleanPath.contains("/cache/") || cleanPath.contains("\\cache\\")) {
            val loc = currentLocation.value ?: GpsPoint(0.0, 0.0)
            return@withContext processPhotoWithWatermark(context, cleanPath, loc, "${prefix}_${index + 1}", watermarkSettings)
        }
        if (path.startsWith("content://")) {
            // Đã nằm trong MediaStore Bộ sưu tập thì giữ nguyên URI để tránh nhân bản file
            if (path.startsWith("content://media/")) {
                return@withContext path
            }
            return@withContext try {
                val uri = android.net.Uri.parse(path)
                val realPath = com.baoverung.app.util.UriPathHelper.getRealPathFromURI(context, uri)
                if (!realPath.isNullOrBlank()) {
                    val f = java.io.File(realPath)
                    if (f.exists() && f.length() > 0L) {
                        return@withContext realPath
                    }
                }
                val bmp = context.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it) }
                if (bmp != null) {
                    val officerName = _userSession.value.displayName.ifEmpty { "CanBo" }
                        .toNonAccent().replace(" ", "").replace("[^a-zA-Z0-9]".toRegex(), "")
                    val idx = repository.getNextPhotoIndex()
                    val saved = com.baoverung.app.util.StorageUtils.saveImageToPublicStorage(
                        context = context,
                        bitmap = bmp,
                        fileName = "${officerName}_${prefix}_${idx}_${index + 1}.jpg",
                        quality = watermarkSettings.imageQuality.coerceIn(10, 100)
                    )
                    bmp.recycle()
                    saved ?: path
                } else path
            } catch (_: Exception) {
                path
            }
        }
        return@withContext cleanPath
    }

    fun savePatrolLog(
        context: Context,
        incidentType: String,
        leaderName: String,
        violationTime: String,
        violationLocation: String,
        violatorName: String,
        violatorIdCard: String,
        violatorAddress: String,
        violatorPhone: String,
        confiscatedTools: String,
        relatedPersons: String,
        onSiteAction: String,
        onSiteRecordings: String,
        notes: String,
        photoPaths: List<String>,
        violationField: String,
        shouldReport: Boolean,
        logId: Long? = null,
        watermarkSettings: com.baoverung.app.util.WatermarkHelper.WatermarkSettings = com.baoverung.app.util.WatermarkHelper.WatermarkSettings(),
        selectedExtractPdfPaths: List<String> = emptyList(),
        province: String = "",
        district: String = "",
        commune: String = "",
        forestOwner: String = "",
        compartment: String = "",
        subCompartment: String = "",
        plot: String = "",
        forestCategory: String = "",
        confiscatedVolume: String = "",
        legalBasis: String = "",
        signatureTeamPath: String = "",
        signatureViolatorPath: String = "",
        signatureCreatorPath: String = ""
    ) {
        if (isReadOnlyUser()) { notifyReadOnlyRestriction(context); return }
        val appCtx = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val savedPaths = photoPaths.mapIndexed { index, path ->
                    saveOrResolvePhotoPath(appCtx, path, index, "suvu", watermarkSettings)
                }
                val watermarkedPathString = if (savedPaths.isNotEmpty()) savedPaths.joinToString("|") else null
                val exactIncidentType = incidentType.trim()
                val extractPathString = com.baoverung.app.util.MapExtractAttachmentHelper.joinExtractPdfPathStrings(selectedExtractPdfPaths)

                val finalLogId = repository.savePatrolLog(
                    incidentType = exactIncidentType,
                    lat = currentLocation.value?.latitude ?: 0.0,
                    lon = currentLocation.value?.longitude ?: 0.0,
                    alt = currentLocation.value?.altitude ?: 0.0,
                    acc = currentLocation.value?.accuracy ?: 0f,
                    sat = currentLocation.value?.satellitesCount ?: 0,
                    leader = leaderName,
                    vTime = violationTime,
                    vLoc = violationLocation,
                    vName = violatorName,
                    vId = violatorIdCard,
                    vAddr = violatorAddress,
                    vPhone = violatorPhone,
                    tools = confiscatedTools,
                    persons = relatedPersons,
                    action = onSiteAction,
                    recs = onSiteRecordings,
                    notes = notes,
                    photo = watermarkedPathString,
                    field = violationField,
                    logId = logId,
                    province = province,
                    district = district,
                    commune = commune,
                    forestOwner = forestOwner,
                    compartment = compartment,
                    subCompartment = subCompartment,
                    plot = plot,
                    forestCategory = forestCategory,
                    confiscatedVolume = confiscatedVolume,
                    legalBasis = legalBasis,
                    signatureTeamPath = signatureTeamPath,
                    signatureViolatorPath = signatureViolatorPath,
                    signatureCreatorPath = signatureCreatorPath,
                    mapExtractPdfPath = extractPathString
                )
                withContext(Dispatchers.Main) {
                    android.widget.Toast.makeText(appCtx, "Đã lưu nhật ký sự vụ!", android.widget.Toast.LENGTH_SHORT).show()
                }
                runCloudSync()
                if (shouldReport) {
                    val savedLog = repository.db.patrolLogDao().getById(finalLogId)
                    if (savedLog != null) {
                        val extractFiles = selectedExtractPdfPaths.map { File(it) }.filter { it.exists() && it.length() > 0L }
                        sendPatrolLogEmail(context, savedLog, extractFiles)
                    }
                }
            } catch (e: Throwable) {
                Log.e("MainViewModel", "Error in savePatrolLog: ${e.message}", e)
                withContext(Dispatchers.Main) {
                    android.widget.Toast.makeText(appCtx, "Lỗi lưu nhật ký sự vụ: ${e.localizedMessage}", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    fun saveFloraFaunaLog(
        context: Context,
        appearance: String,
        features: String,
        count: String,
        habitat: String,
        temp: String,
        humidity: String,
        canopy: String,
        surroundPlants: String,
        specimens: String,
        photoPaths: List<String>,
        logId: Long? = null,
        shouldReport: Boolean = false,
        vietnameseName: String = "",
        scientificName: String = "",
        protectionGroup: String = "",
        iucnStatus: String = "",
        treeHeight: String = "",
        diameterDbh: String = "",
        density: String = "",
        compartment: String = "",
        subCompartment: String = "",
        plot: String = "",
        forestCategory: String = "",
        forestOwner: String = "",
        notes: String = "",
        signatureReviewerPath: String = "",
        signatureCreatorPath: String = "",
        selectedExtractPdfPaths: List<String> = emptyList()
    ) {
        if (isReadOnlyUser()) { notifyReadOnlyRestriction(context); return }
        val appCtx = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val savedPaths = photoPaths.mapIndexed { index, path ->
                    saveOrResolvePhotoPath(appCtx, path, index, "dongthucvat")
                }
                val watermarkedPathString = if (savedPaths.isNotEmpty()) savedPaths.joinToString("|") else null
                val exactAppearance = appearance.trim()
                val extractPathString = com.baoverung.app.util.MapExtractAttachmentHelper.joinExtractPdfPathStrings(selectedExtractPdfPaths)

                val finalLogId = repository.saveFloraFaunaLog(
                    lat = currentLocation.value?.latitude ?: 0.0,
                    lon = currentLocation.value?.longitude ?: 0.0,
                    alt = currentLocation.value?.altitude ?: 0.0,
                    acc = currentLocation.value?.accuracy ?: 0f,
                    sat = currentLocation.value?.satellitesCount ?: 0,
                    officer = _userSession.value.displayName,
                    appearance = exactAppearance,
                    features = features,
                    count = count,
                    habitat = habitat,
                    temp = temp,
                    humidity = humidity,
                    canopy = canopy,
                    surroundPlants = surroundPlants,
                    specimens = specimens,
                    photo = watermarkedPathString,
                    logId = logId,
                    vietnameseName = vietnameseName.trim(),
                    scientificName = scientificName.trim(),
                    protectionGroup = protectionGroup.trim(),
                    iucnStatus = iucnStatus.trim(),
                    treeHeight = treeHeight.trim(),
                    diameterDbh = diameterDbh.trim(),
                    density = density.trim(),
                    compartment = compartment.trim(),
                    subCompartment = subCompartment.trim(),
                    plot = plot.trim(),
                    forestCategory = forestCategory.trim(),
                    forestOwner = forestOwner.trim(),
                    notes = notes.trim(),
                    signatureReviewerPath = signatureReviewerPath,
                    signatureCreatorPath = signatureCreatorPath,
                    mapExtractPdfPath = extractPathString
                )
                withContext(Dispatchers.Main) {
                    android.widget.Toast.makeText(appCtx, "Đã lưu nhật ký động thực vật!", android.widget.Toast.LENGTH_SHORT).show()
                }
                runCloudSync()
                if (shouldReport) {
                    val savedEntity = repository.db.floraFaunaLogDao().getById(finalLogId)
                    if (savedEntity != null) {
                        sendFloraFaunaReport(context, savedEntity)
                    }
                }
            } catch (e: Throwable) {
                Log.e("MainViewModel", "Error in saveFloraFaunaLog: ${e.message}", e)
                withContext(Dispatchers.Main) {
                    android.widget.Toast.makeText(appCtx, "Lỗi lưu nhật ký động thực vật: ${e.localizedMessage}", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    fun saveNaturalImpactLog(
        context: Context,
        cause: String,
        otherCause: String,
        area: String,
        before: String,
        after: String,
        damage: String,
        time: String,
        photoPaths: List<String>,
        logId: Long? = null,
        shouldReport: Boolean = false,
        affectedAreaHa: Double = 0.0,
        impactType: String = "",
        fireSeverity: String = "",
        damagedForestType: String = "",
        compartment: String = "",
        subCompartment: String = "",
        plot: String = "",
        forestCategory: String = "",
        forestOwner: String = "",
        damageVolume: String = "",
        remediationProposal: String = "",
        notes: String = "",
        signatureReviewerPath: String = "",
        signatureCreatorPath: String = "",
        selectedExtractPdfPaths: List<String> = emptyList()
    ) {
        if (isReadOnlyUser()) { notifyReadOnlyRestriction(context); return }
        val appCtx = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val savedPaths = photoPaths.mapIndexed { index, path ->
                    saveOrResolvePhotoPath(appCtx, path, index, "tacdong")
                }
                val watermarkedPathString = if (savedPaths.isNotEmpty()) savedPaths.joinToString("|") else null
                val extractPathString = com.baoverung.app.util.MapExtractAttachmentHelper.joinExtractPdfPathStrings(selectedExtractPdfPaths)

                val finalLogId = repository.saveNaturalImpactLog(
                    lat = currentLocation.value?.latitude ?: 0.0,
                    lon = currentLocation.value?.longitude ?: 0.0,
                    alt = currentLocation.value?.altitude ?: 0.0,
                    acc = currentLocation.value?.accuracy ?: 0f,
                    sat = currentLocation.value?.satellitesCount ?: 0,
                    officer = _userSession.value.displayName,
                    cause = cause.trim(),
                    otherCause = otherCause.trim(),
                    area = area.trim(),
                    before = before.trim(),
                    after = after.trim(),
                    damage = damage.trim(),
                    time = time.trim(),
                    photo = watermarkedPathString,
                    logId = logId,
                    affectedAreaHa = affectedAreaHa,
                    impactType = impactType.trim(),
                    fireSeverity = fireSeverity.trim(),
                    damagedForestType = damagedForestType.trim(),
                    compartment = compartment.trim(),
                    subCompartment = subCompartment.trim(),
                    plot = plot.trim(),
                    forestCategory = forestCategory.trim(),
                    forestOwner = forestOwner.trim(),
                    damageVolume = damageVolume.trim(),
                    remediationProposal = remediationProposal.trim(),
                    notes = notes.trim(),
                    signatureReviewerPath = signatureReviewerPath,
                    signatureCreatorPath = signatureCreatorPath,
                    mapExtractPdfPath = extractPathString
                )
                withContext(Dispatchers.Main) {
                    android.widget.Toast.makeText(appCtx, "Đã lưu nhật ký tác động tự nhiên!", android.widget.Toast.LENGTH_SHORT).show()
                }
                runCloudSync()
                if (shouldReport) {
                    val savedEntity = repository.db.naturalImpactLogDao().getById(finalLogId)
                    if (savedEntity != null) {
                        sendNaturalImpactReport(context, savedEntity)
                    }
                }
            } catch (e: Throwable) {
                Log.e("MainViewModel", "Error in saveNaturalImpactLog: ${e.message}", e)
                withContext(Dispatchers.Main) {
                    android.widget.Toast.makeText(appCtx, "Lỗi lưu nhật ký tác động tự nhiên: ${e.localizedMessage}", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private suspend fun getAddressFromLocation(lat: Double, lon: Double): String = withContext(Dispatchers.IO) {
        try {
            val geocoder = android.location.Geocoder(getApplication(), java.util.Locale.getDefault())
            val addresses = geocoder.getFromLocation(lat, lon, 1)
            if (!addresses.isNullOrEmpty()) {
                val addr = addresses[0]
                val subLocality = addr.subLocality ?: ""
                val locality = addr.locality ?: ""
                val subAdminArea = addr.subAdminArea ?: ""
                val adminArea = addr.adminArea ?: ""
                
                listOf(subLocality, locality, subAdminArea, adminArea)
                    .filter { it.isNotEmpty() }
                    .joinToString(", ")
            } else "Vị trí không xác định"
        } catch (e: Exception) {
            "Ngoại tuyến - Không có địa chỉ"
        }
    }

    private suspend fun processPhotoWithWatermark(context: Context, photoPath: String, gps: GpsPoint, fileNameHint: String? = null, watermarkSettings: com.baoverung.app.util.WatermarkHelper.WatermarkSettings = com.baoverung.app.util.WatermarkHelper.WatermarkSettings()): String = withContext(Dispatchers.IO) {
        if (photoPath.isBlank()) return@withContext photoPath
        try {
            val uri = if (photoPath.startsWith("content://") || photoPath.startsWith("file://")) {
                android.net.Uri.parse(photoPath)
            } else {
                android.net.Uri.fromFile(java.io.File(photoPath))
            }
            val exifOrientation = try {
                if (photoPath.startsWith("/") || photoPath.startsWith("file://")) {
                    val p = if (photoPath.startsWith("file://")) photoPath.removePrefix("file://") else photoPath
                    android.media.ExifInterface(p).getAttributeInt(
                        android.media.ExifInterface.TAG_ORIENTATION,
                        android.media.ExifInterface.ORIENTATION_NORMAL
                    )
                } else {
                    context.contentResolver.openInputStream(uri)?.use { s ->
                        android.media.ExifInterface(s).getAttributeInt(
                            android.media.ExifInterface.TAG_ORIENTATION,
                            android.media.ExifInterface.ORIENTATION_NORMAL
                        )
                    } ?: android.media.ExifInterface.ORIENTATION_NORMAL
                }
            } catch (e: Exception) {
                android.media.ExifInterface.ORIENTATION_NORMAL
            }

            val inputStream = try {
                context.contentResolver.openInputStream(uri)
            } catch (e: Exception) {
                if (photoPath.startsWith("/")) try { java.io.FileInputStream(java.io.File(photoPath)) } catch (ex: Exception) { null } else null
            }
            val originalBitmap = inputStream?.use { android.graphics.BitmapFactory.decodeStream(it) }
            if (originalBitmap == null) return@withContext photoPath

            val rotationDegrees = when (exifOrientation) {
                android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
            val uprightBitmap = if (rotationDegrees != 0f) {
                val matrix = android.graphics.Matrix().apply { postRotate(rotationDegrees) }
                android.graphics.Bitmap.createBitmap(originalBitmap, 0, 0, originalBitmap.width, originalBitmap.height, matrix, true)
            } else {
                originalBitmap
            }
            
            val currentSystem = com.baoverung.app.gis.CoordinateSystemConverter.SYSTEMS.find { it.id == _activeCoordinateSystem.value }
                ?: com.baoverung.app.gis.CoordinateSystemConverter.SYSTEMS.find { it.projection == "VN2000" }
                ?: com.baoverung.app.gis.CoordinateSystemConverter.SYSTEMS.firstOrNull() ?: com.baoverung.app.gis.CoordinateSystemConverter.getActiveSystem(_activeCoordinateSystem.value)
            
            val (vx, vy) = com.baoverung.app.gis.CoordinateSystemConverter.fromWgs84(gps.latitude, gps.longitude, currentSystem)
            
            val logo = android.graphics.BitmapFactory.decodeResource(context.resources, com.baoverung.app.R.drawable.app_icon_forestry)
            val address = getAddressFromLocation(gps.latitude, gps.longitude)
            
            val mapTileBitmap = if (watermarkSettings.showSeparateStamp) {
                com.baoverung.app.util.WatermarkHelper.fetchGoogleMapTile(gps.latitude, gps.longitude)
            } else null

            val croppedBitmap = com.baoverung.app.util.WatermarkHelper.cropToAspectRatio(uprightBitmap, watermarkSettings.aspectRatio)
            val deptUnit = listOf(_userSession.value.department.trim(), _userSession.value.unit.trim()).filter { it.isNotBlank() }.joinToString(" - ")
            val watermarkedBitmap = com.baoverung.app.util.WatermarkHelper.drawWatermark(
                source = croppedBitmap, 
                wgs84 = "${String.format(java.util.Locale.US, "%.6f°", gps.latitude)}, ${String.format(java.util.Locale.US, "%.6f°", gps.longitude)}", 
                localCoord = "x: ${String.format(java.util.Locale.US, "%.2f", vx)}, y: ${String.format(java.util.Locale.US, "%.2f", vy)}", 
                altitude = gps.altitude, 
                time = java.text.SimpleDateFormat("HH:mm - dd/MM/yyyy - EEEE", java.util.Locale.getDefault()).format(java.util.Date()), 
                direction = _compassAzimuth.value, 
                userName = _userSession.value.displayName.ifEmpty { "Cán bộ" }, 
                unitName = deptUnit.ifEmpty { _userSession.value.unit }, 
                systemName = currentSystem.name, 
                accuracy = gps.accuracy,
                logo = logo,
                address = address,
                settings = watermarkSettings,
                maxDimension = watermarkSettings.maxDimension,
                mapSnapshot = mapTileBitmap,
                latitude = gps.latitude,
                longitude = gps.longitude
            )
            
            val officerName = _userSession.value.displayName.ifEmpty { "CanBo" }
            val cleanOfficerName = officerName.toNonAccent()
                .replace(" ", "")
                .replace("[^a-zA-Z0-9]".toRegex(), "")
            val photoIndex = repository.getNextPhotoIndex()
            val fileName = "${cleanOfficerName}_$photoIndex.jpg"

            val publicPath = com.baoverung.app.util.StorageUtils.saveImageToPublicStorage(
                context = context,
                bitmap = watermarkedBitmap,
                fileName = fileName,
                quality = watermarkSettings.imageQuality.coerceIn(10, 100),
                latitude = gps.latitude,
                longitude = gps.longitude,
                altitude = gps.altitude
            )

            try {
                val rawPath = if (photoPath.startsWith("file://")) android.net.Uri.parse(photoPath).path ?: "" else photoPath
                if (rawPath.contains("cache") || rawPath.contains("TEMP_IMG_")) {
                    val sourceFile = File(rawPath)
                    if (sourceFile.exists()) sourceFile.delete()
                }
            } catch (_: Exception) {}

            return@withContext publicPath ?: photoPath
        } catch (e: Exception) { return@withContext photoPath }
    }

    fun updateMapState(lat: Double, lon: Double, zoom: Float) {
        repository.prefs.lastMapLat = lat; repository.prefs.lastMapLon = lon; repository.prefs.lastMapZoom = zoom
    }

    fun updateMapBounds(minLat: Double, maxLat: Double, minLon: Double, maxLon: Double) {
        _mapBounds.value = CoordinateSystemConverter.RectD(minLon, minLat, maxLon, maxLat)
    }

    fun forceSyncNow(context: Context) {
        viewModelScope.launch { if (_userSession.value.isOfflineMode) return@launch; try { runCloudSync(); android.widget.Toast.makeText(context, "Đã đồng bộ!", android.widget.Toast.LENGTH_SHORT).show() } catch (e: Exception) { e.printStackTrace() } }
    }

    fun forceResetSyncStatus(context: Context) {
        viewModelScope.launch {
            repository.resetWaypointsSyncStatus()
            repository.resetTracksSyncStatus()
            repository.resetPolygonsSyncStatus()
            repository.resetPatrolsSyncStatus()
            repository.resetJournalsSyncStatus()
            repository.resetFloraFaunaSyncStatus()
            repository.resetNaturalImpactsSyncStatus()
            runCloudSync()
        }
    }

    fun checkAndRunDailyAutoReportExport(context: Context) {
        val todayStr = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()).format(java.util.Date())
        val isPast17h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY) >= 17
        
        if (isPast17h && repository.prefs.lastAutoReportExportDate != todayStr) {
            viewModelScope.launch(Dispatchers.IO) {
                try {
                    if (!repository.prefs.isAutoEmailReportEnabled) {
                        repository.prefs.lastAutoReportExportDate = todayStr
                        return@launch
                    }

                    // 1. Tạo gói báo cáo đầy đủ (Word, GPX, Ảnh thực địa, Tệp ZIP)
                    val pkg = repository.exportFullDailyReportPackage()

                    val now = System.currentTimeMillis()
                    repository.prefs.lastDriveSyncTimestamp = now
                    repository.prefs.lastAutoReportExportDate = todayStr

                    // 3. Thông báo / Báo cáo tự động qua Notification Gmail sau 17h
                    val recipient = repository.prefs.defaultRecipientEmail
                    val todayJournalCount = dailyJournals.value.count { it.dateStr == todayStr || java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()).format(java.util.Date(it.timestampUtc)) == todayStr }
                    val details = "Báo cáo tổng hợp tự động 17h ngày $todayStr\n" +
                            "- Điểm mốc khảo sát: ${repository.getTodayWaypointCount()}\n" +
                            "- Tuyến đường tuần tra: ${repository.getTodayTrackCount()}\n" +
                            "- Vùng diện tích: ${repository.getTodayPolygonCount()}\n" +
                            "- Vụ việc tuần tra: ${patrolLogs.value.count { java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()).format(java.util.Date(it.discoveryTimeUtc)) == todayStr }}\n" +
                            "- Động thực vật: ${floraFaunaLogs.value.count { java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()).format(java.util.Date(it.timestampUtc)) == todayStr }}\n" +
                            "- Tác động TN: ${naturalImpactLogs.value.count { java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()).format(java.util.Date(it.timestampUtc)) == todayStr }}\n" +
                            "- Hình ảnh hiện trường: ${pkg.photoFiles.size} ảnh\n" +
                            "- Nhật ký công tác ngày: ${if (todayJournalCount > 0) "Đã hoàn thành" else "Chưa lập"}" +
                            (if (pkg.mapExtractFiles.isNotEmpty()) "\n- Sơ đồ trích lục đính kèm: ${pkg.mapExtractFiles.size} tệp (${pkg.mapExtractFiles.joinToString(", ") { it.name }})" else "") +
                            if (pkg.zipFile != null) "\n(Gói dữ liệu lớn > 10MB: Toàn bộ ${pkg.photoFiles.size} hình ảnh (.jpg, .png) và dữ liệu đã được nén an toàn trong tệp .ZIP đính kèm)" else ""
                    
                    val attachPaths = if (pkg.zipFile != null) {
                        "${pkg.summaryReportFile.absolutePath}|${pkg.zipFile.absolutePath}"
                    } else {
                        pkg.allAttachmentFiles.joinToString("|") { it.absolutePath }
                    }
                    EmailSenderHelper.showReportNotification(context, recipient, "[BẢO VỆ RỪNG] Báo cáo tự động 17h - $todayStr", generateReportBody("BÁO CÁO ĐỊNH KỲ TỰ ĐỘNG (17H)", details), attachPaths)
                } catch (e: Throwable) {
                    Log.e("MainViewModel", "checkAndRunDailyAutoReportExport error: ${e.message}", e)
                }
            }
        }
    }

    fun setMeasurementMode(m: MeasurementMode) { _measurementMode.value = m; if (m == MeasurementMode.NONE) { _measurementPoints.value = emptyList(); _targetNavPoint.value = null } }
    fun addMeasurementPoint(p: GpsPoint) { _measurementPoints.value = _measurementPoints.value + p }
    fun undoMeasurementPoint() {
        val current = _measurementPoints.value
        if (current.isNotEmpty()) {
            _measurementPoints.value = current.dropLast(1)
        }
    }
    fun deleteMeasurementPoint(index: Int) {
        val current = _measurementPoints.value
        if (index in current.indices) {
            _measurementPoints.value = current.filterIndexed { i, _ -> i != index }
        }
    }
    fun updateMeasurementPoint(index: Int, p: GpsPoint) {
        val current = _measurementPoints.value.toMutableList()
        if (index in current.indices) {
            current[index] = p
            _measurementPoints.value = current
        }
    }
    fun clearMeasurementPoints() { _measurementPoints.value = emptyList() }
    fun setTargetNavPoint(p: GpsPoint?) { _targetNavPoint.value = p; if (p != null) { _measurementMode.value = MeasurementMode.NAVIGATION; viewModelScope.launch { _mapFocusRequest.emit(MapFocusEvent(p.latitude, p.longitude, 18f)) } } }
    fun setPreviewTrackLog(t: TrackLogEntity?) { if (t == null) _previewTrackPoints.value = emptyList() else { _previewTrackPoints.value = repository.parseTrackPoints(t.pointsJson); if (_previewTrackPoints.value.isNotEmpty()) viewModelScope.launch { _mapFocusRequest.emit(MapFocusEvent(_previewTrackPoints.value[0].latitude, _previewTrackPoints.value[0].longitude, 15f)) } } }
    fun setPreviewTrackLogUi(trk: TrackLogUiModel?) {
        if (trk == null) {
            _previewTrackPoints.value = emptyList()
        } else {
            _previewTrackPoints.value = trk.fullPoints
            if (_previewTrackPoints.value.isNotEmpty()) {
                viewModelScope.launch {
                    _mapFocusRequest.emit(MapFocusEvent(_previewTrackPoints.value[0].latitude, _previewTrackPoints.value[0].longitude, 15f))
                }
            }
        }
    }
    fun clearPreviewTrackLog() { _previewTrackPoints.value = emptyList() }
    fun clearExternalSelectRequest() { _externalSelectRequest.value = null }

    fun focusAndSelectGisFeature(feat: GisFeature) {
        val lat = if (feat.centroidLat != 0.0) feat.centroidLat else feat.points.firstOrNull()?.latitude ?: return
        val lon = if (feat.centroidLon != 0.0) feat.centroidLon else feat.points.firstOrNull()?.longitude ?: return
        _externalSelectRequest.value = feat
        viewModelScope.launch { _mapFocusRequest.emit(MapFocusEvent(lat, lon, 17f)) }
    }

    fun focusAndSelectGisFeatureById(layerId: Long, featureId: String, fallbackLat: Double, fallbackLon: Double) {
        val realFeat = gisFeaturesMap.value[layerId]?.find { it.id == featureId }
        if (realFeat != null) {
            focusAndSelectGisFeature(realFeat)
        } else {
            viewModelScope.launch {
                val layerEntity = gisLayers.value.find { it.id == layerId }
                val loaded = if (layerEntity != null) repository.getFeaturesForLayer(layerEntity).find { it.id == featureId } else null
                if (loaded != null) {
                    focusAndSelectGisFeature(loaded)
                } else if (fallbackLat != 0.0 && fallbackLon != 0.0) {
                    _mapFocusRequest.emit(MapFocusEvent(fallbackLat, fallbackLon, 17f))
                }
            }
        }
    }

    fun focusAndSelectSurveyItem(item: Any) {
        val pos: Pair<Double, Double>? = when (item) {
            is WaypointEntity -> item.latitude to item.longitude
            is PolygonEntity -> {
                val pts = repository.parseTrackPoints(item.pointsJson)
                val lat = if (item.centroidLat != 0.0) item.centroidLat else pts.firstOrNull()?.latitude ?: 0.0
                val lon = if (item.centroidLon != 0.0) item.centroidLon else pts.firstOrNull()?.longitude ?: 0.0
                if (lat != 0.0 && lon != 0.0) lat to lon else null
            }
            is TrackLogEntity -> {
                val pts = repository.parseTrackPoints(item.pointsJson).ifEmpty { repository.parseTrackPoints(item.sampledPointsJson ?: "") }
                pts.firstOrNull()?.let { it.latitude to it.longitude }
            }
            is PatrolLogEntity -> if (item.latitude != 0.0 && item.longitude != 0.0) item.latitude to item.longitude else null
            is FloraFaunaLogEntity -> if (item.latitude != 0.0 && item.longitude != 0.0) item.latitude to item.longitude else null
            is NaturalImpactLogEntity -> if (item.latitude != 0.0 && item.longitude != 0.0) item.latitude to item.longitude else null
            else -> null
        }
        if (pos != null) {
            _externalSelectRequest.value = item
            viewModelScope.launch { _mapFocusRequest.emit(MapFocusEvent(pos.first, pos.second, 17.5f)) }
        }
    }
    fun isReadOnlyUser(): Boolean = _userSession.value.permissions == "VIEW_ONLY"
    private fun notifyReadOnlyRestriction(c: Context?) { android.widget.Toast.makeText(c ?: getApplication(), "Tài khoản không có quyền lưu dữ liệu (Chế độ Xem).", android.widget.Toast.LENGTH_LONG).show() }
    fun isGuestUser(): Boolean = !_userSession.value.isActivated()

    private val _hiddenWaypointIds = MutableStateFlow<Set<Long>>(emptySet()); val hiddenWaypointIds = _hiddenWaypointIds.asStateFlow()
    private val _hiddenTrackLogIds = MutableStateFlow<Set<Long>>(emptySet()); val hiddenTrackLogIds = _hiddenTrackLogIds.asStateFlow()
    private val _hiddenPatrolLogIds = MutableStateFlow<Set<Long>>(emptySet()); val hiddenPatrolLogIds = _hiddenPatrolLogIds.asStateFlow()
    private val _hiddenFloraFaunaIds = MutableStateFlow<Set<Long>>(emptySet()); val hiddenFloraFaunaIds = _hiddenFloraFaunaIds.asStateFlow()
    private val _hiddenNaturalImpactIds = MutableStateFlow<Set<Long>>(emptySet()); val hiddenNaturalImpactIds = _hiddenNaturalImpactIds.asStateFlow()
    private val _hiddenPolygonIds = MutableStateFlow<Set<Long>>(emptySet()); val hiddenPolygonIds = _hiddenPolygonIds.asStateFlow()
    
    fun toggleWaypointVisibility(id: Long) { _hiddenWaypointIds.value = if (_hiddenWaypointIds.value.contains(id)) _hiddenWaypointIds.value - id else _hiddenWaypointIds.value + id }
    fun toggleTrackLogVisibility(id: Long) { _hiddenTrackLogIds.value = if (_hiddenTrackLogIds.value.contains(id)) _hiddenTrackLogIds.value - id else _hiddenTrackLogIds.value + id }
    fun togglePatrolLogVisibility(id: Long) { _hiddenPatrolLogIds.value = if (_hiddenPatrolLogIds.value.contains(id)) _hiddenPatrolLogIds.value - id else _hiddenPatrolLogIds.value + id }
    fun toggleFloraFaunaVisibility(id: Long) { _hiddenFloraFaunaIds.value = if (_hiddenFloraFaunaIds.value.contains(id)) _hiddenFloraFaunaIds.value - id else _hiddenFloraFaunaIds.value + id }
    fun toggleNaturalImpactVisibility(id: Long) { _hiddenNaturalImpactIds.value = if (_hiddenNaturalImpactIds.value.contains(id)) _hiddenNaturalImpactIds.value - id else _hiddenNaturalImpactIds.value + id }
    fun togglePolygonVisibility(id: Long) { _hiddenPolygonIds.value = if (_hiddenPolygonIds.value.contains(id)) _hiddenPolygonIds.value - id else _hiddenPolygonIds.value + id }
    
    fun setAllWaypointsVisible(v: Boolean) { _hiddenWaypointIds.value = if (v) emptySet() else waypoints.value.map { it.id }.toSet() }
    fun setAllTrackLogsVisible(v: Boolean) { _hiddenTrackLogIds.value = if (v) emptySet() else trackLogs.value.map { it.id }.toSet() }
    fun setAllPatrolLogsVisible(v: Boolean) { _hiddenPatrolLogIds.value = if (v) emptySet() else patrolLogs.value.map { it.id }.toSet() }
    fun setAllFloraFaunaVisible(v: Boolean) { _hiddenFloraFaunaIds.value = if (v) emptySet() else floraFaunaLogs.value.map { it.id }.toSet() }
    fun setAllNaturalImpactVisible(v: Boolean) { _hiddenNaturalImpactIds.value = if (v) emptySet() else naturalImpactLogs.value.map { it.id }.toSet() }
    fun setAllPolygonsVisible(v: Boolean) { _hiddenPolygonIds.value = if (v) emptySet() else polygons.value.map { it.id }.toSet() }
    fun setAllGisLayersVisible(v: Boolean) { 
        viewModelScope.launch { 
            gisLayers.value.forEach { layer -> 
                if (layer.isVisible != v) repository.toggleGisLayerVisibility(layer) 
            } 
        } 
    }
    fun updateWaypointColor(id: Long, c: String) { viewModelScope.launch { repository.updateWaypointColor(id, c) } }
    fun updateWaypointStyle(id: Long, iconType: String, c: String) { viewModelScope.launch { repository.updateWaypointStyle(id, iconType, c) } }
    fun updateWaypointTitle(id: Long, t: String) { viewModelScope.launch { repository.updateWaypointTitle(id, t) } }
    fun updateTrackLogColor(id: Long, c: String) { viewModelScope.launch { repository.updateTrackLogColor(id, c) } }
    fun updateTrackLogTitle(id: Long, t: String) { viewModelScope.launch { repository.updateTrackLogTitle(id, t) } }
    fun updatePatrolLogColor(id: Long, c: String) { viewModelScope.launch { repository.updatePatrolLogColor(id, c) } }
    fun updatePatrolLogStyle(id: Long, iconType: String, c: String) { viewModelScope.launch { repository.updatePatrolLogStyle(id, iconType, c) } }
    fun updatePatrolLogTitle(id: Long, t: String) { viewModelScope.launch { repository.updatePatrolLogTitle(id, t) } }
    fun updateFloraFaunaColor(id: Long, c: String) { viewModelScope.launch { repository.updateFloraFaunaColor(id, c) } }
    fun updateFloraFaunaStyle(id: Long, iconType: String, c: String) { viewModelScope.launch { repository.updateFloraFaunaStyle(id, iconType, c) } }
    fun updateNaturalImpactColor(id: Long, c: String) { viewModelScope.launch { repository.updateNaturalImpactColor(id, c) } }
    fun updateNaturalImpactStyle(id: Long, iconType: String, c: String) { viewModelScope.launch { repository.updateNaturalImpactStyle(id, iconType, c) } }
    fun updateDailyJournalColor(id: Long, c: String) { viewModelScope.launch { repository.updateDailyJournalColor(id, c) } }
    fun deleteWaypoint(id: Long) { viewModelScope.launch { repository.deleteWaypoint(id) } }
    fun deleteTrackLog(id: Long) { viewModelScope.launch { repository.deleteTrackLog(id) } }
    fun deletePatrolLog(id: Long) { viewModelScope.launch { repository.deletePatrolLog(id) } }
    fun deleteFloraFaunaLog(id: Long) { viewModelScope.launch { repository.deleteFloraFaunaLog(id) } }
    fun deleteNaturalImpactLog(id: Long) { viewModelScope.launch { repository.deleteNaturalImpactLog(id) } }
    fun deletePolygon(id: Long) { viewModelScope.launch { repository.deletePolygon(id) } }
    fun clearAllCloudData(context: Context) {
        viewModelScope.launch {
            val success = cloudRepository.clearAllCloudData()
            withContext(Dispatchers.Main) {
                if (success) android.widget.Toast.makeText(context, "Đã xóa toàn bộ dữ liệu thực địa trên Web!", android.widget.Toast.LENGTH_LONG).show()
                else android.widget.Toast.makeText(context, "Lỗi khi xóa dữ liệu Web!", android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }
    fun updatePolygonColor(id: Long, c: String) { viewModelScope.launch { repository.updatePolygonColor(id, c) } }
    fun updatePolygonTitle(id: Long, t: String) { viewModelScope.launch { repository.updatePolygonTitle(id, t) } }
    fun updatePolygonPoints(id: Long, points: List<com.baoverung.app.data.model.GpsPoint>) {
        viewModelScope.launch {
            repository.updatePolygonPoints(id, points)
            val existing = repository.db.polygonDao().getById(id)
            if (existing != null && !existing.title.endsWith("Đã sửa")) {
                val baseTitle = existing.title.ifBlank { "Vùng $id" }
                repository.updatePolygonTitle(id, "$baseTitle Đã sửa")
            }
            _hiddenPolygonIds.value = _hiddenPolygonIds.value - id // Dữ liệu khảo sát: xóa khỏi ẩn để HIỆN NGAY TRÊN BẢN ĐỒ
            runCloudSync()
        }
    }
    fun updateTrackPoints(id: Long, points: List<com.baoverung.app.data.model.GpsPoint>) {
        viewModelScope.launch {
            repository.updateTrackPoints(id, points)
            val existing = repository.db.trackLogDao().getById(id)
            if (existing != null && !existing.title.endsWith("Đã sửa")) {
                val prefix = if (existing.category == "LINE") "Đường" else "Track"
                val baseTitle = existing.title.ifBlank { "$prefix $id" }
                repository.updateTrackLogTitle(id, "$baseTitle Đã sửa")
            }
            _hiddenTrackLogIds.value = _hiddenTrackLogIds.value - id // Dữ liệu khảo sát: xóa khỏi ẩn để HIỆN NGAY TRÊN BẢN ĐỒ
            runCloudSync()
        }
    }

    fun saveManualPolygonFromGis(title: String, description: String, points: List<com.baoverung.app.data.model.GpsPoint>) {
        viewModelScope.launch(Dispatchers.IO) {
            val stt = repository.db.polygonDao().getAllPolygonsList().size + 1
            val finalTitle = if (title.isBlank()) "Gis $stt Đã sửa" else if (title.endsWith("Đã sửa")) title else "$title Đã sửa"
            val newId = repository.savePolygon(finalTitle, description, points)
            if (newId > 0L) {
                _hiddenPolygonIds.value = _hiddenPolygonIds.value + newId // Dữ liệu GIS sửa: TỰ ĐỘNG ẨN TRÊN BẢN ĐỒ (Bật mắt mới hiện)
            }
            runCloudSync()
        }
    }

    fun saveManualTrackFromGis(title: String, points: List<com.baoverung.app.data.model.GpsPoint>) {
        viewModelScope.launch(Dispatchers.IO) {
            val stt = repository.db.trackLogDao().getAllTrackLogsList().size + 1
            val finalTitle = if (title.isBlank()) "Gis $stt Đã sửa" else if (title.endsWith("Đã sửa")) title else "$title Đã sửa"
            val newId = repository.saveTrackLog(
                title = finalTitle,
                startTimeUtc = System.currentTimeMillis(),
                endTimeUtc = System.currentTimeMillis(),
                points = points,
                category = "EDITED_GIS_LINE"
            )
            if (newId > 0L) {
                _hiddenTrackLogIds.value = _hiddenTrackLogIds.value + newId // Dữ liệu GIS sửa: TỰ ĐỘNG ẨN TRÊN BẢN ĐỒ (Bật mắt mới hiện)
            }
            runCloudSync()
        }
    }
    fun updateWaypointLocation(id: Long, lat: Double, lon: Double) { viewModelScope.launch { repository.updateWaypointLocation(id, lat, lon); runCloudSync() } }
    fun deleteDailyJournal(id: Long) { viewModelScope.launch { repository.deleteDailyJournal(id) } }

    fun saveDailyJournal(journal: com.baoverung.app.data.local.entity.DailyJournalEntity, context: Context? = null, shouldReport: Boolean = false) {
        if (isReadOnlyUser()) { notifyReadOnlyRestriction(context); return }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val savedId = repository.saveDailyJournal(
                    date = journal.dateStr,
                    content = journal.content,
                    notes = journal.notes,
                    weather = journal.weather,
                    team = journal.patrolTeam,
                    compartment = journal.patrolCompartment,
                    color = journal.displayColorHex,
                    editId = journal.id.takeIf { it > 0L },
                    province = journal.province,
                    district = journal.district,
                    commune = journal.commune,
                    forestOwner = journal.forestOwner,
                    patrolRoute = journal.patrolRoute,
                    fireRiskLevel = journal.fireRiskLevel,
                    forestCompartment = journal.compartment,
                    subCompartment = journal.subCompartment,
                    plot = journal.plot,
                    forestCategory = journal.forestCategory,
                    workVolume = journal.workVolume,
                    mapExtractPdfPath = journal.mapExtractPdfPath
                )
                runCloudSync()
                context?.let {
                    withContext(Dispatchers.Main) {
                        android.widget.Toast.makeText(it, "Đã lưu nhật ký hằng ngày!", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
                if (shouldReport && context != null) {
                    val savedJournal = repository.getDailyJournalById(savedId) ?: journal.copy(id = savedId)
                    sendDailyJournalViaGmail(context, savedJournal)
                }
            } catch (e: Throwable) {
                Log.e("MainViewModel", "saveDailyJournal error: ${e.message}", e)
            }
        }
    }

    suspend fun getDailyJournalById(id: Long): com.baoverung.app.data.local.entity.DailyJournalEntity? {
        return repository.getDailyJournalById(id)
    }

    fun getAutoWeather(): String {
        return com.baoverung.app.util.WeatherHelper.getWeatherAutoInfo()
    }

    fun sendDailyJournalViaGmail(context: Context, journal: com.baoverung.app.data.local.entity.DailyJournalEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val user = _userSession.value
                val cleanOfficer = ReportNamingHelper.cleanOfficerName(user.displayName)
                val dateStr = ReportNamingHelper.formatDate(journal.dateStr)
                val sysName = com.baoverung.app.gis.CoordinateSystemConverter.SYSTEMS.find { it.id == _activeCoordinateSystem.value }?.name ?: _activeCoordinateSystem.value
                val reportFileName = ReportNamingHelper.dailyJournalWord(cleanOfficer, dateStr)
                val reportFile = File(repository.getExportDirectory(), reportFileName)
                val extractPdfs = com.baoverung.app.util.MapExtractAttachmentHelper.resolveExtractPdfFiles(context, journal.mapExtractPdfPath)

                WordExportHelper.exportDailyJournalToWord(
                    context = context,
                    journal = journal,
                    systemName = sysName,
                    officerName = user.displayName,
                    unitName = user.unit,
                    departmentName = user.department,
                    email = user.email,
                    phone = user.phoneNumber,
                    outputFile = reportFile
                )

                val recipient = repository.prefs.defaultRecipientEmail
                val subject = ReportNamingHelper.dailyJournalEmailSubject(user.displayName, journal.dateStr)
                val tkKhLo = listOfNotNull(
                    journal.compartment.takeIf { it.isNotBlank() }?.let { "TK $it" },
                    journal.subCompartment.takeIf { it.isNotBlank() }?.let { "Khoảnh $it" },
                    journal.plot.takeIf { it.isNotBlank() }?.let { "Lô $it" }
                ).joinToString(", ")
                val unitLine = listOf(user.unit, user.department).filter { it.isNotBlank() }.joinToString(" - ")
                val detailLines = mutableListOf<String>()
                detailLines.add("- Ngày nhật ký: ${journal.dateStr}")
                if (user.displayName.isNotBlank() || unitLine.isNotBlank()) {
                    detailLines.add("- Cán bộ thực hiện: ${listOf(user.displayName, unitLine.takeIf { it.isNotBlank() }?.let { "($it)" }).filterNotNull().joinToString(" ")}")
                }
                if (journal.weather.isNotBlank()) detailLines.add("- Thời tiết: ${journal.weather}")
                if (journal.fireRiskLevel.isNotBlank()) detailLines.add("- Cấp dự báo cháy rừng: ${journal.fireRiskLevel}")
                if (journal.patrolTeam.isNotBlank()) detailLines.add("- Đoàn tuần tra: ${journal.patrolTeam}")
                if (journal.patrolRoute.isNotBlank()) detailLines.add("- Tuyến tuần tra: ${journal.patrolRoute}")
                if (tkKhLo.isNotBlank()) detailLines.add("- Tiểu khu / Khoảnh / Lô: $tkKhLo")
                if (journal.patrolCompartment.isNotBlank()) detailLines.add("- Khu vực tuần tra: ${journal.patrolCompartment}")
                if (journal.forestCategory.isNotBlank()) detailLines.add("- Loại rừng: ${journal.forestCategory}")
                if (journal.forestOwner.isNotBlank()) detailLines.add("- Lâm phần: ${journal.forestOwner}")
                if (journal.workVolume.isNotBlank()) detailLines.add("- Khối lượng công việc: ${journal.workVolume}")
                if (extractPdfs.isNotEmpty()) detailLines.add("- Sơ đồ trích lục đính kèm: ${extractPdfs.joinToString(", ") { it.name }}")
                if (journal.content.isNotBlank()) {
                    detailLines.add("NỘI DUNG NHẬT KÝ TUẦN TRA:")
                    detailLines.add(journal.content)
                }
                if (journal.notes.isNotBlank()) {
                    detailLines.add("GHI CHÚ & KIẾN NGHỊ:")
                    detailLines.add(journal.notes)
                }
                val details = detailLines.joinToString("\n")
                val body = generateReportBody(ReportNamingHelper.TITLE_DAILY_JOURNAL_WORD, details)
                val attachmentsList = mutableListOf<String>()
                if (reportFile.exists()) attachmentsList.add(reportFile.absolutePath)
                extractPdfs.forEach { attachmentsList.add(it.absolutePath) }
                val attachmentPaths = attachmentsList.joinToString("|")
                withContext(Dispatchers.Main) {
                    EmailSenderHelper.sendEmail(context, recipient, subject, body, attachmentPaths)
                }
            } catch (e: Throwable) {
                Log.e("MainViewModel", "sendDailyJournalViaGmail error: ${e.message}", e)
                withContext(Dispatchers.Main) {
                    android.widget.Toast.makeText(context, "Lỗi khi gửi báo cáo nhật ký: ${e.message}", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    fun onMapExtractPdfGenerated(pdfFile: File, data: com.baoverung.app.util.MapExtractData, context: Context? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val expDir = repository.getExportDirectory()
                if (!expDir.exists()) expDir.mkdirs()
                val targetPdf = if (pdfFile.parentFile?.absolutePath != expDir.absolutePath) {
                    val dest = File(expDir, pdfFile.name)
                    if (pdfFile.exists()) {
                        pdfFile.copyTo(dest, overwrite = true)
                    }
                    dest
                } else {
                    pdfFile
                }
                val user = _userSession.value
                val pendingMeta = File(expDir, "pending_extract_${data.timestamp}.json")
                try {
                    val ptsArr = org.json.JSONArray()
                    data.points.forEach { pt ->
                        ptsArr.put(org.json.JSONObject().apply {
                            put("lat", pt.latitude)
                            put("lon", pt.longitude)
                        })
                    }
                    val obj = org.json.JSONObject().apply {
                        put("pdfPath", targetPdf.absolutePath)
                        put("title", data.title)
                        put("objectName", data.objectName)
                        put("subCompartment", data.subCompartment)
                        put("compartment", data.compartment)
                        put("subZone", data.subZone)
                        put("forestOwner", data.forestOwner)
                        put("administrativeLocation", data.administrativeLocation)
                        put("centerLat", data.centerWgs84.latitude)
                        put("centerLon", data.centerWgs84.longitude)
                        put("centerVx", data.centerVn2000.first)
                        put("centerVy", data.centerVn2000.second)
                        put("points", ptsArr)
                        put("scale", data.scale)
                        put("officerName", data.officerName)
                        put("department", data.department)
                        put("unit", data.unit)
                        put("timestamp", data.timestamp)
                        put("centralMeridian", data.centralMeridian)
                        put("coordinateSystemName", data.coordinateSystemName)
                    }
                    pendingMeta.writeText(obj.toString())
                } catch (_: Throwable) {}

                val syncSuccess = if (user.isActivated() && user.canSync) {
                    cloudRepository.syncMapExtract(user, data, targetPdf)
                } else false
                if (syncSuccess) {
                    try { pendingMeta.delete() } catch (_: Throwable) {}
                    Log.i("MainViewModel", "Đã đồng bộ sơ đồ trích lục lên Web-Admin: ${targetPdf.name}")
                }
                com.baoverung.app.service.GoogleDriveSyncWorker.triggerImmediateSync(context ?: getApplication())
            } catch (e: Throwable) {
                Log.e("MainViewModel", "onMapExtractPdfGenerated error: ${e.message}", e)
            }
        }
    }

    suspend fun getLinkedDataSummaryForDate(date: String): String {
        return repository.getLinkedDataSummaryForDate(date)
    }

    fun sendWaypointReport(c: Context, wp: WaypointEntity) { 
        viewModelScope.launch(Dispatchers.IO) { 
            try {
                val user = _userSession.value
                val currentSystem = com.baoverung.app.gis.CoordinateSystemConverter.SYSTEMS.find { it.id == _activeCoordinateSystem.value }
                    ?: com.baoverung.app.gis.CoordinateSystemConverter.SYSTEMS.firstOrNull() ?: com.baoverung.app.gis.CoordinateSystemConverter.getActiveSystem(_activeCoordinateSystem.value)
                val (vx, vy) = CoordinateSystemConverter.fromWgs84(wp.latitude, wp.longitude, currentSystem)
                val cleanOfficer = ReportNamingHelper.cleanOfficerName(user.displayName)
                val dateStr = ReportNamingHelper.formatDate(wp.timestampUtc)
                val photos = com.baoverung.app.util.PhotoAttachmentScanner.extractPhotosFromPathString(c, wp.photoPath)
                val details = "Điểm mốc: ${wp.title}\nMô tả: ${wp.description}\nThời gian: ${java.text.SimpleDateFormat("dd/MM/yyyy HH:mm", java.util.Locale.getDefault()).format(java.util.Date(wp.timestampUtc))}\nTọa độ WGS84: ${wp.latitude}, ${wp.longitude}\nTọa độ phẳng: x=${String.format("%.2f", vx)}, y=${String.format("%.2f", vy)} (${currentSystem.name})\nHình ảnh hiện trường: ${photos.size} ảnh"
                
                val gpxFileName = ReportNamingHelper.waypointGpx(cleanOfficer, dateStr, wp.id)
                val gpxFile = File(repository.getExportDirectory(), gpxFileName)
                GpxExporter.exportWaypointToGpx(wp, gpxFile)
                val attachments = (listOf(gpxFile.absolutePath) + photos.map { it.absolutePath }).joinToString("|")
                val subject = ReportNamingHelper.waypointEmailSubject(wp.title, cleanOfficer, dateStr)
                withContext(Dispatchers.Main) {
                    EmailSenderHelper.sendEmail(c, repository.prefs.defaultRecipientEmail, subject, generateReportBody(ReportNamingHelper.TITLE_WAYPOINT_WORD, details), attachments) 
                }
            } catch (e: Throwable) {
                Log.e("MainViewModel", "sendWaypointReport error: ${e.message}", e)
                withContext(Dispatchers.Main) {
                    android.widget.Toast.makeText(c, "Lỗi khi gửi báo cáo điểm mốc: ${e.message}", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        } 
    }

    fun sendPolygonReport(c: Context, p: PolygonEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val user = _userSession.value
                val currentSystem = com.baoverung.app.gis.CoordinateSystemConverter.SYSTEMS.find { it.id == _activeCoordinateSystem.value }
                    ?: com.baoverung.app.gis.CoordinateSystemConverter.SYSTEMS.firstOrNull() ?: com.baoverung.app.gis.CoordinateSystemConverter.getActiveSystem(_activeCoordinateSystem.value)
                val (vx, vy) = CoordinateSystemConverter.fromWgs84(p.centroidLat, p.centroidLon, currentSystem)
                val cleanOfficer = ReportNamingHelper.cleanOfficerName(user.displayName)
                val dateStr = ReportNamingHelper.formatDate(p.timestampUtc)
                val gpxFileName = ReportNamingHelper.polygonGpx(cleanOfficer, dateStr, p.id)
                val gpxFile = File(repository.getExportDirectory(), gpxFileName)
                GpxExporter.exportPolygonToGpx(p, gpxFile)
                val details = "Vùng kiểm tra: ${p.title}\nDiện tích: ${GisAreaCalculator.formatArea(p.areaSquareMeters, repository.prefs.areaUnit)}\nChu vi: ${GisAreaCalculator.formatDistance(p.perimeterMeters, repository.prefs.distanceUnit)}\nTọa độ trung tâm (WGS84): ${p.centroidLat}, ${p.centroidLon}\nTọa độ trung tâm phẳng: x=${String.format("%.2f", vx)}, y=${String.format("%.2f", vy)} (${currentSystem.name})"
                val attachments = gpxFile.absolutePath
                val subject = ReportNamingHelper.polygonEmailSubject(p.title, cleanOfficer, dateStr)
                withContext(Dispatchers.Main) {
                    EmailSenderHelper.sendEmail(c, repository.prefs.defaultRecipientEmail, subject, generateReportBody(ReportNamingHelper.TITLE_POLYGON_WORD, details), attachments)
                }
            } catch (e: Throwable) {
                Log.e("MainViewModel", "sendPolygonReport error: ${e.message}", e)
                withContext(Dispatchers.Main) {
                    android.widget.Toast.makeText(c, "Lỗi khi gửi báo cáo vùng: ${e.message}", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    fun sendTrackLogReport(c: Context, t: TrackLogEntity) { 
        viewModelScope.launch(Dispatchers.IO) { 
            try {
                val user = _userSession.value
                val cleanOfficer = ReportNamingHelper.cleanOfficerName(user.displayName)
                val dateStr = ReportNamingHelper.formatDate(t.startTimeUtc)
                val details = "Vệt tuần tra (Tracklog): ${t.title}\nChiều dài: ${GisAreaCalculator.formatDistance(t.totalDistanceMeters, repository.prefs.distanceUnit)}\nBắt đầu: ${java.text.SimpleDateFormat("dd/MM/yyyy HH:mm", java.util.Locale.getDefault()).format(java.util.Date(t.startTimeUtc))}"
                val gpxFileName = ReportNamingHelper.trackGpx(cleanOfficer, dateStr, t.id)
                val targetGpx = File(repository.getExportDirectory(), gpxFileName)
                if (!t.gpxFilePath.isNullOrBlank() && File(t.gpxFilePath).exists()) {
                    File(t.gpxFilePath).copyTo(targetGpx, overwrite = true)
                } else {
                    val pts = repository.parseTrackPoints(t.pointsJson)
                    if (pts.isNotEmpty()) {
                        GpxExporter.exportTrackLogToGpx(t, pts, targetGpx, user.displayName, user.phoneNumber)
                    }
                }
                val gpxFileToAttach = if (targetGpx.exists()) targetGpx else t.gpxFilePath?.let { File(it) }
                val attachments = gpxFileToAttach?.absolutePath ?: ""
                val subject = ReportNamingHelper.trackEmailSubject(t.title, cleanOfficer, dateStr)
                withContext(Dispatchers.Main) {
                    EmailSenderHelper.sendEmail(c, repository.prefs.defaultRecipientEmail, subject, generateReportBody(ReportNamingHelper.TITLE_TRACK_WORD, details), attachments) 
                }
            } catch (e: Throwable) {
                Log.e("MainViewModel", "sendTrackLogReport error: ${e.message}", e)
                withContext(Dispatchers.Main) {
                    android.widget.Toast.makeText(c, "Lỗi khi gửi báo cáo Tracklog: ${e.message}", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        } 
    }

    fun sendDailyReportByDate(c: Context, d: String) { 
        viewModelScope.launch(Dispatchers.IO) { 
            try {
                val user = _userSession.value
                val cleanOfficer = ReportNamingHelper.cleanOfficerName(user.displayName)
                val sdf = java.text.SimpleDateFormat("dd/MM/yyyy", java.util.Locale.getDefault())
                fun isEditedItem(title: String?, desc: String? = null, category: String? = null): Boolean {
                    val t = title.orEmpty().trim()
                    val descStr = desc.orEmpty()
                    return t.endsWith("Đã sửa", ignoreCase = true) ||
                        t.contains("Đã sửa", ignoreCase = true) ||
                        t.startsWith("GIS_") ||
                        descStr.contains("[ĐÃ SỬA]", ignoreCase = true) ||
                        descStr.contains("Đã sửa", ignoreCase = true) ||
                        category == "EDITED_LINE" ||
                        category == "EDITED_GIS_LINE"
                }
                val dateWaypoints = waypoints.value.filter { sdf.format(java.util.Date(it.timestampUtc)) == d && !isEditedItem(it.title, it.description) }
                val dateTracks = trackLogs.value.filter { sdf.format(java.util.Date(it.startTimeUtc)) == d && !isEditedItem(it.title, category = it.category) }
                val datePatrols = patrolLogs.value.filter { sdf.format(java.util.Date(it.discoveryTimeUtc)) == d && !isEditedItem(it.incidentType, it.notes) }
                val dateFF = floraFaunaLogs.value.filter { sdf.format(java.util.Date(it.timestampUtc)) == d }
                val dateNI = naturalImpactLogs.value.filter { sdf.format(java.util.Date(it.timestampUtc)) == d }
                val datePolygons = polygons.value.filter { sdf.format(java.util.Date(it.timestampUtc)) == d && !isEditedItem(it.title, it.description) }
                val isoFmt = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault())
                val isoDate = try { sdf.parse(d)?.let { isoFmt.format(it) } ?: "" } catch (_: Exception) { "" }
                val dayJournal = dailyJournals.value.find {
                    it.dateStr == d ||
                        (isoDate.isNotEmpty() && it.dateStr == isoDate) ||
                        sdf.format(java.util.Date(it.timestampUtc)) == d
                }

                val pkg = repository.exportFilteredDailyReportPackage(
                    waypoints = dateWaypoints,
                    tracks = dateTracks,
                    patrols = datePatrols,
                    polygons = datePolygons,
                    date = d,
                    floraFauna = dateFF,
                    impacts = dateNI,
                    journal = dayJournal
                )
                val details = "Báo cáo tổng hợp dữ liệu thực địa ngày: $d\n" +
                        "- Số lượng điểm khảo sát: ${dateWaypoints.size}\n" +
                        "- Số lượng Tracklog: ${dateTracks.size}\n" +
                        "- Số lượng vụ việc tuần tra: ${datePatrols.size}\n" +
                        "- Số lượng ghi nhận động thực vật: ${dateFF.size}\n" +
                        "- Số lượng tác động tự nhiên: ${dateNI.size}\n" +
                        "- Số lượng vùng diện tích: ${datePolygons.size}\n" +
                        "- Số lượng hình ảnh hiện trường đính kèm: ${pkg.photoFiles.size} ảnh\n" +
                        "- Nhật ký công tác ngày: ${if (dayJournal != null) "Đã hoàn thành" else "Chưa lập"}" +
                        (if (pkg.mapExtractFiles.isNotEmpty()) "\n- Sơ đồ trích lục đính kèm: ${pkg.mapExtractFiles.size} tệp (${pkg.mapExtractFiles.joinToString(", ") { it.name }})" else "") +
                        if (pkg.zipFile != null) "\n(Gói dữ liệu lớn > 10MB: Đã nén trọn vẹn 100% hình ảnh, báo cáo Word và GPX vào file .ZIP đính kèm)" else ""
                
                val attachmentPaths = if (pkg.zipFile != null) {
                    "${pkg.summaryReportFile.absolutePath}|${pkg.zipFile.absolutePath}"
                } else {
                    pkg.allAttachmentFiles.joinToString("|") { it.absolutePath }
                }
                val subject = ReportNamingHelper.dailyReportEmailSubject(cleanOfficer, d)
                withContext(Dispatchers.Main) {
                    EmailSenderHelper.sendEmail(c, repository.prefs.defaultRecipientEmail, subject, generateReportBody(ReportNamingHelper.TITLE_DAILY_REPORT_WORD, details), attachmentPaths) 
                }
            } catch (e: Throwable) {
                Log.e("MainViewModel", "sendDailyReportByDate error: ${e.message}", e)
                withContext(Dispatchers.Main) {
                    android.widget.Toast.makeText(c, "Lỗi khi tạo báo cáo ngày $d: ${e.message}", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        } 
    }

    fun deleteAllDataByDate(context: Context, dateStr: String) {
        if (isReadOnlyUser()) {
            notifyReadOnlyRestriction(context)
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val sdf = java.text.SimpleDateFormat("dd/MM/yyyy", java.util.Locale.getDefault())
                val isoFmt = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault())
                val isoDate = try { sdf.parse(dateStr)?.let { isoFmt.format(it) } ?: "" } catch (_: Exception) { "" }

                val dateWaypoints = waypoints.value.filter { sdf.format(java.util.Date(it.timestampUtc)) == dateStr }
                val dateTracks = trackLogs.value.filter { sdf.format(java.util.Date(it.startTimeUtc)) == dateStr }
                val datePatrols = patrolLogs.value.filter { sdf.format(java.util.Date(it.discoveryTimeUtc)) == dateStr }
                val dateFF = floraFaunaLogs.value.filter { sdf.format(java.util.Date(it.timestampUtc)) == dateStr }
                val dateNI = naturalImpactLogs.value.filter { sdf.format(java.util.Date(it.timestampUtc)) == dateStr }
                val datePolygons = polygons.value.filter { sdf.format(java.util.Date(it.timestampUtc)) == dateStr }
                val dateJournals = dailyJournals.value.filter {
                    it.dateStr == dateStr ||
                        (isoDate.isNotEmpty() && it.dateStr == isoDate) ||
                        sdf.format(java.util.Date(it.timestampUtc)) == dateStr
                }

                dateWaypoints.forEach { repository.deleteWaypoint(it.id) }
                dateTracks.forEach { repository.deleteTrackLog(it.id) }
                datePatrols.forEach { repository.deletePatrolLog(it.id) }
                dateFF.forEach { repository.deleteFloraFaunaLog(it.id) }
                dateNI.forEach { repository.deleteNaturalImpactLog(it.id) }
                datePolygons.forEach { repository.deletePolygon(it.id) }
                dateJournals.forEach { repository.deleteDailyJournal(it.id) }

                val deletedCount = dateWaypoints.size + dateTracks.size + datePatrols.size +
                    dateFF.size + dateNI.size + datePolygons.size + dateJournals.size

                withContext(Dispatchers.Main) {
                    android.widget.Toast.makeText(
                        context,
                        "Đã xóa toàn bộ $deletedCount mục dữ liệu ngày $dateStr",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                }
            } catch (e: Throwable) {
                Log.e("MainViewModel", "deleteAllDataByDate error: ${e.message}", e)
                withContext(Dispatchers.Main) {
                    android.widget.Toast.makeText(
                        context,
                        "Lỗi khi xóa dữ liệu ngày $dateStr: ${e.message}",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }
    fun sendPendingEmails(c: Context) { viewModelScope.launch(Dispatchers.IO) { try { val list = repository.emailQueueFlow.first(); if (list.isEmpty()) return@launch; EmailSenderHelper.sendEmailQueueBatch(c, list); list.forEach { repository.markEmailSent(it.id) } } catch (e: Throwable) { e.printStackTrace() } } }

    fun sendPatrolLogEmail(c: Context, p: PatrolLogEntity, selectedExtractPdfs: List<File> = emptyList()) { 
        viewModelScope.launch(Dispatchers.IO) { 
            try {
                val user = _userSession.value
                val cleanOfficer = ReportNamingHelper.cleanOfficerName(user.displayName)
                val dateStr = ReportNamingHelper.formatDate(p.discoveryTimeUtc)
                val sysName = com.baoverung.app.gis.CoordinateSystemConverter.SYSTEMS.find { it.id == _activeCoordinateSystem.value }?.name ?: _activeCoordinateSystem.value
                val reportFileName = ReportNamingHelper.patrolWord(cleanOfficer, dateStr, p.id)
                val reportFile = File(repository.getExportDirectory(), reportFileName)
                WordExportHelper.exportPatrolLogToWord(
                    context = c,
                    log = p,
                    systemName = sysName,
                    unitName = user.unit,
                    departmentName = user.department,
                    email = user.email,
                    phone = user.phoneNumber,
                    outputFile = reportFile
                )
                val gpxFileName = ReportNamingHelper.patrolGpx(cleanOfficer, dateStr, p.id)
                val gpxFile = File(repository.getExportDirectory(), gpxFileName)
                GpxExporter.exportPatrolLogToGpx(p, gpxFile)

                val sysObj = com.baoverung.app.gis.CoordinateSystemConverter.SYSTEMS.find { it.id == _activeCoordinateSystem.value } ?: com.baoverung.app.gis.CoordinateSystemConverter.SYSTEMS.firstOrNull() ?: com.baoverung.app.gis.CoordinateSystemConverter.getActiveSystem(_activeCoordinateSystem.value)
                val (vx, vy) = com.baoverung.app.gis.CoordinateSystemConverter.fromWgs84(p.latitude, p.longitude, sysObj)
                val photos = com.baoverung.app.util.PhotoAttachmentScanner.extractPhotosFromPathString(c, p.photoPath)
                val extractPdfs = (com.baoverung.app.util.MapExtractAttachmentHelper.resolveExtractPdfFiles(c, p.mapExtractPdfPath) + selectedExtractPdfs)
                    .filter { it.exists() && it.length() > 0L }
                    .distinctBy { it.name.lowercase() }
                val tkKhLo = listOfNotNull(
                    p.compartment.takeIf { it.isNotBlank() }?.let { "TK $it" },
                    p.subCompartment.takeIf { it.isNotBlank() }?.let { "Khoảnh $it" },
                    p.plot.takeIf { it.isNotBlank() }?.let { "Lô $it" }
                ).joinToString(", ")
                val extractInfoLine = if (extractPdfs.isNotEmpty()) "\nSơ đồ trích lục đính kèm: ${extractPdfs.joinToString(", ") { it.name }}" else ""
                val details = buildString {
                    if (p.incidentType.isNotBlank()) appendLine("Sự vụ: ${p.incidentType}")
                    if (p.violationLocation.isNotBlank()) appendLine("Địa điểm: ${p.violationLocation}")
                    if (tkKhLo.isNotBlank()) appendLine("Tiểu khu / Khoảnh / Lô: $tkKhLo")
                    if (p.forestCategory.isNotBlank()) appendLine("Loại rừng: ${p.forestCategory}")
                    if (p.forestOwner.isNotBlank()) appendLine("Lâm phần: ${p.forestOwner}")
                    if (p.confiscatedVolume.isNotBlank()) appendLine("Khối lượng: ${p.confiscatedVolume}")
                    appendLine("Tọa độ: X=${String.format("%.2f", vx)}, Y=${String.format("%.2f", vy)} ($sysName)")
                    append("Hình ảnh hiện trường: ${photos.size} ảnh$extractInfoLine")
                }
                
                val attachmentList = mutableListOf<String>()
                if (reportFile.exists()) attachmentList.add(reportFile.absolutePath)
                if (gpxFile.exists()) attachmentList.add(gpxFile.absolutePath)
                photos.forEach { attachmentList.add(it.absolutePath) }
                extractPdfs.forEach { attachmentList.add(it.absolutePath) }
                val attachments = attachmentList.joinToString("|")
                val subject = ReportNamingHelper.patrolEmailSubject(p.incidentType, cleanOfficer, dateStr)
                withContext(Dispatchers.Main) {
                    EmailSenderHelper.sendEmail(c, repository.prefs.defaultRecipientEmail, subject, generateReportBody(ReportNamingHelper.TITLE_PATROL_WORD, details), attachments) 
                }
            } catch (e: Throwable) {
                Log.e("MainViewModel", "sendPatrolLogEmail error: ${e.message}", e)
                withContext(Dispatchers.Main) {
                    android.widget.Toast.makeText(c, "Lỗi khi gửi biên bản sự vụ: ${e.message}", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        } 
    }

    fun sendFloraFaunaReport(c: Context, log: com.baoverung.app.data.local.entity.FloraFaunaLogEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val user = _userSession.value
                val cleanOfficer = ReportNamingHelper.cleanOfficerName(user.displayName)
                val dateStr = ReportNamingHelper.formatDate(log.timestampUtc)
                val sysName = com.baoverung.app.gis.CoordinateSystemConverter.SYSTEMS.find { it.id == _activeCoordinateSystem.value }?.name ?: _activeCoordinateSystem.value
                val sysObj = com.baoverung.app.gis.CoordinateSystemConverter.SYSTEMS.find { it.id == _activeCoordinateSystem.value } ?: com.baoverung.app.gis.CoordinateSystemConverter.SYSTEMS.firstOrNull() ?: com.baoverung.app.gis.CoordinateSystemConverter.getActiveSystem(_activeCoordinateSystem.value)
                val (vx, vy) = com.baoverung.app.gis.CoordinateSystemConverter.fromWgs84(log.latitude, log.longitude, sysObj)
                val reportFileName = ReportNamingHelper.floraFaunaWord(cleanOfficer, dateStr, log.id)
                val reportFile = File(repository.getExportDirectory(), reportFileName)
                WordExportHelper.exportFloraFaunaLogToWord(
                    context = c,
                    log = log,
                    systemName = sysName,
                    unitName = user.unit,
                    departmentName = user.department,
                    email = user.email,
                    phone = user.phoneNumber,
                    outputFile = reportFile
                )
                val gpxFileName = ReportNamingHelper.floraFaunaGpx(cleanOfficer, dateStr, log.id)
                val gpxFile = File(repository.getExportDirectory(), gpxFileName)
                GpxExporter.exportFloraFaunaToGpx(log, gpxFile)

                val speciesName = log.vietnameseName.ifEmpty { log.scientificName.ifEmpty { log.appearanceDescription } }
                val photos = com.baoverung.app.util.PhotoAttachmentScanner.extractPhotosFromPathString(c, log.photoPath)
                val extractPdfs = com.baoverung.app.util.MapExtractAttachmentHelper.resolveExtractPdfFiles(c, log.mapExtractPdfPath)
                val extractInfoLine = if (extractPdfs.isNotEmpty()) "\nSơ đồ trích lục đính kèm: ${extractPdfs.joinToString(", ") { it.name }}" else ""
                val tkKhLo = listOfNotNull(
                    log.compartment.takeIf { it.isNotBlank() }?.let { "TK $it" },
                    log.subCompartment.takeIf { it.isNotBlank() }?.let { "Khoảnh $it" },
                    log.plot.takeIf { it.isNotBlank() }?.let { "Lô $it" }
                ).joinToString(", ")
                val details = buildString {
                    if (speciesName.isNotBlank()) appendLine("Động thực vật: $speciesName")
                    if (log.protectionGroup.isNotBlank()) appendLine("Phân nhóm: ${log.protectionGroup}")
                    if (log.count.isNotBlank()) appendLine("Số lượng: ${log.count}")
                    if (log.habitatType.isNotBlank()) appendLine("Sinh cảnh: ${log.habitatType}")
                    if (log.forestCategory.isNotBlank()) appendLine("Loại rừng: ${log.forestCategory}")
                    if (log.forestOwner.isNotBlank()) appendLine("Lâm phần: ${log.forestOwner}")
                    if (tkKhLo.isNotBlank()) appendLine("Tiểu khu / Khoảnh / Lô: $tkKhLo")
                    appendLine("Tọa độ: X=${String.format("%.1f", vx)}, Y=${String.format("%.1f", vy)} ($sysName)")
                    append("Hình ảnh hiện trường: ${photos.size} ảnh$extractInfoLine")
                }
                
                val attachmentList = mutableListOf<String>()
                if (reportFile.exists()) attachmentList.add(reportFile.absolutePath)
                if (gpxFile.exists()) attachmentList.add(gpxFile.absolutePath)
                photos.forEach { attachmentList.add(it.absolutePath) }
                extractPdfs.forEach { attachmentList.add(it.absolutePath) }
                val attachments = attachmentList.joinToString("|")
                val subject = ReportNamingHelper.floraFaunaEmailSubject(speciesName, cleanOfficer, dateStr)
                withContext(Dispatchers.Main) {
                    EmailSenderHelper.sendEmail(c, repository.prefs.defaultRecipientEmail, subject, generateReportBody(ReportNamingHelper.TITLE_FLORA_FAUNA_WORD, details), attachments)
                }
            } catch (e: Throwable) {
                Log.e("MainViewModel", "sendFloraFaunaReport error: ${e.message}", e)
                withContext(Dispatchers.Main) {
                    android.widget.Toast.makeText(c, "Lỗi khi gửi phiếu ghi nhận động thực vật: ${e.message}", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    fun sendNaturalImpactReport(c: Context, log: com.baoverung.app.data.local.entity.NaturalImpactLogEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val user = _userSession.value
                val cleanOfficer = ReportNamingHelper.cleanOfficerName(user.displayName)
                val dateStr = ReportNamingHelper.formatDate(log.timestampUtc)
                val sysName = com.baoverung.app.gis.CoordinateSystemConverter.SYSTEMS.find { it.id == _activeCoordinateSystem.value }?.name ?: _activeCoordinateSystem.value
                val sysObj = com.baoverung.app.gis.CoordinateSystemConverter.SYSTEMS.find { it.id == _activeCoordinateSystem.value } ?: com.baoverung.app.gis.CoordinateSystemConverter.SYSTEMS.firstOrNull() ?: com.baoverung.app.gis.CoordinateSystemConverter.getActiveSystem(_activeCoordinateSystem.value)
                val (vx, vy) = com.baoverung.app.gis.CoordinateSystemConverter.fromWgs84(log.latitude, log.longitude, sysObj)
                val reportFileName = ReportNamingHelper.naturalImpactWord(cleanOfficer, dateStr, log.id)
                val reportFile = File(repository.getExportDirectory(), reportFileName)
                WordExportHelper.exportNaturalImpactLogToWord(
                    context = c,
                    log = log,
                    systemName = sysName,
                    unitName = user.unit,
                    departmentName = user.department,
                    email = user.email,
                    phone = user.phoneNumber,
                    outputFile = reportFile
                )
                val gpxFileName = ReportNamingHelper.naturalImpactGpx(cleanOfficer, dateStr, log.id)
                val gpxFile = File(repository.getExportDirectory(), gpxFileName)
                GpxExporter.exportNaturalImpactToGpx(log, gpxFile)

                val finalCause = if (log.cause == "Khác") log.otherCause else log.cause
                val impactLabel = listOf(log.impactType, finalCause).map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" - ")
                val photos = com.baoverung.app.util.PhotoAttachmentScanner.extractPhotosFromPathString(c, log.photoPath)
                val extractPdfs = com.baoverung.app.util.MapExtractAttachmentHelper.resolveExtractPdfFiles(c, log.mapExtractPdfPath)
                val extractInfoLine = if (extractPdfs.isNotEmpty()) "\nSơ đồ trích lục đính kèm: ${extractPdfs.joinToString(", ") { it.name }}" else ""
                val tkKhLo = listOfNotNull(
                    log.compartment.takeIf { it.isNotBlank() }?.let { "TK $it" },
                    log.subCompartment.takeIf { it.isNotBlank() }?.let { "Khoảnh $it" },
                    log.plot.takeIf { it.isNotBlank() }?.let { "Lô $it" }
                ).joinToString(", ")
                val details = buildString {
                    if (impactLabel.isNotBlank()) appendLine("Tác động tự nhiên: $impactLabel")
                    if (log.affectedArea.isNotBlank() || log.affectedAreaHa > 0) {
                        val areaStr = listOfNotNull(
                            log.affectedArea.takeIf { it.isNotBlank() },
                            log.affectedAreaHa.takeIf { it > 0.0 }?.let { "$it ha" }
                        ).joinToString(" / ")
                        appendLine("Diện tích: $areaStr")
                    }
                    if (log.resourceDamage.isNotBlank()) appendLine("Thiệt hại: ${log.resourceDamage}")
                    if (log.damageVolume.isNotBlank()) appendLine("Khối lượng thiệt hại: ${log.damageVolume}")
                    if (log.forestCategory.isNotBlank()) appendLine("Loại rừng: ${log.forestCategory}")
                    if (log.forestOwner.isNotBlank()) appendLine("Lâm phần: ${log.forestOwner}")
                    if (tkKhLo.isNotBlank()) appendLine("Tiểu khu / Khoảnh / Lô: $tkKhLo")
                    appendLine("Tọa độ: X=${String.format("%.1f", vx)}, Y=${String.format("%.1f", vy)} ($sysName)")
                    append("Hình ảnh hiện trường: ${photos.size} ảnh$extractInfoLine")
                }
                
                val attachmentList = mutableListOf<String>()
                if (reportFile.exists()) attachmentList.add(reportFile.absolutePath)
                if (gpxFile.exists()) attachmentList.add(gpxFile.absolutePath)
                photos.forEach { attachmentList.add(it.absolutePath) }
                extractPdfs.forEach { attachmentList.add(it.absolutePath) }
                val attachments = attachmentList.joinToString("|")
                val subject = ReportNamingHelper.naturalImpactEmailSubject(impactLabel, cleanOfficer, dateStr)
                withContext(Dispatchers.Main) {
                    EmailSenderHelper.sendEmail(c, repository.prefs.defaultRecipientEmail, subject, generateReportBody(ReportNamingHelper.TITLE_NATURAL_IMPACT_WORD, details), attachments)
                }
            } catch (e: Throwable) {
                Log.e("MainViewModel", "sendNaturalImpactReport error: ${e.message}", e)
                withContext(Dispatchers.Main) {
                    android.widget.Toast.makeText(c, "Lỗi khi gửi phiếu tác động tự nhiên: ${e.message}", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    fun updateGisLayerOpacity(l: GisLayerEntity, o: Float) { 
        viewModelScope.launch { 
            repository.updateGisLayerOpacity(l, o) 
            _gisRefreshTrigger.value++
        } 
    }
    fun toggleGisLayer(l: GisLayerEntity) { 
        viewModelScope.launch { 
            repository.toggleGisLayerVisibility(l) 
            _gisRefreshTrigger.value++
        } 
    }
    fun updateGisLayerName(id: Long, name: String) { viewModelScope.launch { repository.updateGisLayerName(id, name) } }
    fun updateGisLayerLabelColumn(id: Long, column: String?) { 
        gisImportJob?.cancel()
        gisImportJob = viewModelScope.launch(Dispatchers.IO) { 
            repository.updateGisLayerLabelColumn(id, column)
            triggerLayerCaching(id, openLabelDialogWhenDone = false)
        } 
    }
    fun moveGisLayerUp(l: GisLayerEntity) {
        viewModelScope.launch {
            val list = gisLayers.value; val idx = list.indexOf(l)
            if (idx > 0) { val prev = list[idx - 1]; repository.updateGisLayerPriority(l.id, prev.priority); repository.updateGisLayerPriority(prev.id, l.priority) }
        }
    }
    fun moveGisLayerDown(l: GisLayerEntity) {
        viewModelScope.launch {
            val list = gisLayers.value; val idx = list.indexOf(l)
            if (idx < list.size - 1) { val next = list[idx + 1]; repository.updateGisLayerPriority(l.id, next.priority); repository.updateGisLayerPriority(next.id, l.priority) }
        }
    }
    fun updateGisLayerCoordSys(id: Long, cm: Double, zd: Int) {
        gisImportJob?.cancel()
        gisImportJob = viewModelScope.launch(Dispatchers.IO) {
            repository.updateGisLayerCoordSys(id, cm, zd)
            triggerLayerCaching(id, openLabelDialogWhenDone = false)
        }
    }
    fun setActiveCoordinateSystem(sys: String) {
        repository.prefs.activeCoordinateSystem = sys
        _activeCoordinateSystem.value = sys
        reloadMapForCoordinateSystemChange()
    }

    private fun reloadMapForCoordinateSystemChange() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                repository.clearCaches()
                val currentLayers = repository.db.gisLayerDao().getAllGisLayersList()
                val activeSysId = _activeCoordinateSystem.value
                val targetCm = if (activeSysId == "WGS84") 0.0 else _vn2000CentralMeridian.value
                val targetZd = _vn2000ZoneDegrees.value
                for (layer in currentLayers) {
                    if (layer.isVisible && layer.fileType != "MBTILES" && layer.fileType != "SQLITE" && layer.fileType != "RASTER" && layer.fileType != "WMS_TMS") {
                        repository.updateGisLayerCoordSys(layer.id, targetCm, targetZd)
                        val updatedLayer = repository.db.gisLayerDao().getAllGisLayersList().find { it.id == layer.id }
                        if (updatedLayer != null) {
                            repository.cacheLayerFeatures(updatedLayer)
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e("MainViewModel", "reloadMapForCoordinateSystemChange error: ${e.message}")
            } finally {
                withContext(Dispatchers.Main) {
                    _gisRefreshTrigger.value += 1
                }
            }
        }
    }
    fun addGisLayer(n: String, t: String, p: String, cm: Double = 105.0, zd: Int = 6, c: Context? = null, label: String? = null) { 
        if (isReadOnlyUser()) { notifyReadOnlyRestriction(c); return }
        viewModelScope.launch {
            val maxPriority = gisLayers.value.maxOfOrNull { it.priority } ?: 0
            val id = repository.addGisLayer(n, t, p, cm, zd, maxPriority + 1, label)
            triggerLayerCaching(id)
        } 
    }

    data class ImportState(
        val fileName: String = "",
        val currentProgress: Int = 0,
        val totalCount: Int = 0,
        val currentLabelProgress: Int = 0,
        val totalLabelCount: Int = 0,
        val loadingPhase: Int = 1, // 1: Objects, 2: Labels
        val isMetadataScan: Boolean = false,
        val isFullLoading: Boolean = false,
        val fields: List<String> = emptyList(),
        val filePath: String = "",
        val fileType: String = "",
        val errorMessage: String? = null,
        val isSuccess: Boolean = false,
        val layerId: Long = 0,
        val showCoordSysConfirmDialog: Boolean = false,
        val detectedFeatureCount: Int = 0,
        val suggestedCm: Double = 105.0,
        val suggestedZd: Int = 6,
        val stagedPath: String = "",
        val pendingName: String = "",
        val pendingFileType: String = "",
        val newlyImportedLayer: GisLayerEntity? = null
    )
    private val _importState = MutableStateFlow(ImportState()); val importState: StateFlow<ImportState> = _importState.asStateFlow()

    data class DriveDownloadState(
        val folderTitle: String = "",
        val isListing: Boolean = false,
        val files: List<com.baoverung.app.gis.GoogleDriveFolderDownloader.DriveGisEntry> = emptyList(),
        val isDownloading: Boolean = false,
        val currentFileIndex: Int = 0,
        val totalFilesToDownload: Int = 0,
        val currentFileName: String = "",
        val downloadedBytes: Long = 0L,
        val totalBytes: Long = -1L,
        val statusMessage: String = "",
        val errorMessage: String? = null,
        val completedCount: Int = 0,
        val lastImportedLayerId: Long? = null
    )

    private val _driveDownloadState = MutableStateFlow(DriveDownloadState())
    val driveDownloadState: StateFlow<DriveDownloadState> = _driveDownloadState.asStateFlow()
    private var driveDownloadJob: kotlinx.coroutines.Job? = null

    fun fetchDriveGisFiles(
        folderId: String = com.baoverung.app.gis.GoogleDriveFolderDownloader.DEFAULT_GIS_FOLDER_ID
    ) {
        if (!_userSession.value.isActivated()) {
            _driveDownloadState.update {
                it.copy(
                    isListing = false,
                    errorMessage = "Chức năng tải bản đồ GIS trực tuyến yêu cầu kích hoạt mã Key."
                )
            }
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            _driveDownloadState.update {
                it.copy(
                    isListing = true,
                    errorMessage = null,
                    statusMessage = "",
                    completedCount = if (it.isDownloading) it.completedCount else 0,
                    lastImportedLayerId = if (it.isDownloading) it.lastImportedLayerId else null
                )
            }
            try {
                val (folderTitle, entries) = com.baoverung.app.gis.GoogleDriveFolderDownloader.listGisFilesInFolder(folderId)
                _driveDownloadState.update {
                    it.copy(
                        folderTitle = folderTitle.ifBlank { "Kho bản đồ GIS trực tuyến" },
                        isListing = false,
                        files = entries,
                        errorMessage = null
                    )
                }
                // Truy vấn dung lượng nền cho các tệp để hiển thị chi tiết trước khi tải
                for (entry in entries.take(20)) {
                    val size = com.baoverung.app.gis.GoogleDriveFolderDownloader.probeFileSize(entry.fileId)
                    if (size > 0L) {
                        _driveDownloadState.update { state ->
                            if (state.files.none { f -> f.fileId == entry.fileId }) state
                            else state.copy(
                                files = state.files.map { f ->
                                    if (f.fileId == entry.fileId) f.copy(sizeBytes = size) else f
                                }
                            )
                        }
                    }
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (e: Exception) {
                _driveDownloadState.update {
                    it.copy(
                        isListing = false,
                        errorMessage = e.message ?: "Không thể tải danh sách tệp từ Google Drive."
                    )
                }
            }
        }
    }

    fun cancelDriveGisDownload() {
        driveDownloadJob?.cancel()
        driveDownloadJob = null
        _driveDownloadState.update {
            it.copy(
                isDownloading = false,
                statusMessage = "Đã hủy tải bản đồ.",
                downloadedBytes = 0L,
                totalBytes = -1L
            )
        }
    }

    fun zoomToLayerById(layerId: Long, onReady: () -> Unit = {}) {
        viewModelScope.launch {
            val layer = withContext(Dispatchers.IO) {
                repository.db.gisLayerDao().getAllGisLayersList().find { it.id == layerId }
            }
            if (layer != null) {
                zoomToLayer(layer)
                onReady()
            }
        }
    }

    fun downloadAndImportDriveGisFiles(
        context: Context,
        entries: List<com.baoverung.app.gis.GoogleDriveFolderDownloader.DriveGisEntry>
    ) {
        if (!_userSession.value.isActivated()) {
            _driveDownloadState.update {
                it.copy(
                    isDownloading = false,
                    errorMessage = "Chức năng tải bản đồ GIS trực tuyến yêu cầu kích hoạt mã Key."
                )
            }
            return
        }
        if (isReadOnlyUser()) {
            notifyReadOnlyRestriction(context)
            return
        }
        if (entries.isEmpty()) return

        driveDownloadJob?.cancel()
        driveDownloadJob = viewModelScope.launch(Dispatchers.IO) {
            val appCtx = context.applicationContext
            val driveRootDir = File(appCtx.filesDir, "imported_gis/drive_maps").apply { mkdirs() }
            var importedCount = 0
            var lastLayerId: Long? = null

            _driveDownloadState.update {
                it.copy(
                    isDownloading = true,
                    currentFileIndex = 0,
                    totalFilesToDownload = entries.size,
                    currentFileName = "",
                    downloadedBytes = 0L,
                    totalBytes = -1L,
                    statusMessage = "Đang chuẩn bị tải ${entries.size} tệp bản đồ GIS...",
                    errorMessage = null,
                    completedCount = 0,
                    lastImportedLayerId = null
                )
            }

            try {
                entries.forEachIndexed { idx, entry ->
                    val safeDirName = "item_${System.currentTimeMillis()}_$idx"
                    val itemDir = File(driveRootDir, safeDirName).apply { mkdirs() }
                    val safePrimaryName = entry.name.replace(Regex("[\\\\/:*?\"<>|]"), "_")
                    val destPrimaryFile = File(itemDir, safePrimaryName)

                    _driveDownloadState.update {
                        it.copy(
                            currentFileIndex = idx + 1,
                            currentFileName = entry.name,
                            downloadedBytes = 0L,
                            totalBytes = entry.sizeBytes,
                            statusMessage = "Đang tải ${entry.name} (${idx + 1}/${entries.size})..."
                        )
                    }

                    com.baoverung.app.gis.GoogleDriveFolderDownloader.downloadFile(
                        fileId = entry.fileId,
                        destFile = destPrimaryFile,
                        expectedExtension = entry.extension
                    ) { readBytes, total ->
                        _driveDownloadState.update { st ->
                            st.copy(
                                downloadedBytes = readBytes,
                                totalBytes = if (total > 0L) total else st.totalBytes
                            )
                        }
                    }

                    for (comp in entry.companionFiles) {
                        val safeCompName = comp.name.replace(Regex("[\\\\/:*?\"<>|]"), "_")
                        val destCompFile = File(itemDir, safeCompName)
                        _driveDownloadState.update {
                            it.copy(statusMessage = "Đang tải tệp phụ trợ ${comp.name}...")
                        }
                        com.baoverung.app.gis.GoogleDriveFolderDownloader.downloadFile(
                            fileId = comp.fileId,
                            destFile = destCompFile,
                            expectedExtension = comp.name.substringAfterLast(".", "")
                        )
                    }

                    _driveDownloadState.update {
                        it.copy(statusMessage = "Đang nạp ${entry.name} vào lớp GIS...")
                    }

                    val importedIds = importDownloadedLocalGisFile(appCtx, destPrimaryFile)
                    if (importedIds.isNotEmpty()) {
                        importedCount += importedIds.size
                        lastLayerId = importedIds.last()
                    }
                }

                withContext(Dispatchers.Main) {
                    _driveDownloadState.update {
                        it.copy(
                            isDownloading = false,
                            completedCount = importedCount,
                            lastImportedLayerId = lastLayerId,
                            statusMessage = "Đã tải và nạp thành công $importedCount lớp bản đồ GIS!",
                            errorMessage = null
                        )
                    }
                    android.widget.Toast.makeText(
                        appCtx,
                        "Đã tải & nạp $importedCount lớp GIS ngoại tuyến!",
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (e: Exception) {
                _driveDownloadState.update {
                    it.copy(
                        isDownloading = false,
                        errorMessage = e.message ?: "Lỗi khi tải tệp bản đồ từ Google Drive."
                    )
                }
            }
        }
    }

    /** Nạp tệp GIS đã tải về máy (hỗ trợ cả giải nén ZIP an toàn) và thay thế lớp trùng tên cùng định dạng. */
    private suspend fun importDownloadedLocalGisFile(context: Context, localFile: File): List<Long> {
        val ext = localFile.extension.lowercase()
        if (ext == "zip") {
            val extractDir = File(localFile.parentFile, "unzipped_${localFile.nameWithoutExtension}").apply { mkdirs() }
            val canonicalExtractRoot = extractDir.canonicalFile
            java.util.zip.ZipInputStream(localFile.inputStream().buffered()).use { zis ->
                var zipEntry = zis.nextEntry
                while (zipEntry != null) {
                    if (!zipEntry.isDirectory) {
                        val outFile = File(canonicalExtractRoot, zipEntry.name).canonicalFile
                        if (!outFile.path.startsWith(canonicalExtractRoot.path + File.separator)) {
                            throw SecurityException("Đường dẫn trong tệp ZIP không hợp lệ: ${zipEntry.name}")
                        }
                        outFile.parentFile?.mkdirs()
                        outFile.outputStream().use { out -> zis.copyTo(out) }
                    }
                    zis.closeEntry()
                    zipEntry = zis.nextEntry
                }
            }
            val innerPrimaryFiles = extractDir.walkTopDown()
                .filter { it.isFile }
                .filter {
                    val t = com.baoverung.app.gis.GoogleDriveFolderDownloader.detectGisFileType(it.name)
                    t != null && t != "ZIP"
                }
                .toList()
            val addedIds = mutableListOf<Long>()
            for (innerFile in innerPrimaryFiles) {
                addedIds.addAll(importDownloadedLocalGisFile(context, innerFile))
            }
            return addedIds
        }

        val gisType = com.baoverung.app.gis.GoogleDriveFolderDownloader.detectGisFileType(localFile.name) ?: return emptyList()
        val layerName = localFile.nameWithoutExtension
        val matchingTypes = if (gisType == "MBTILES") setOf("MBTILES", "SQLITE") else setOf(gisType)

        // Xóa lớp cũ cùng tên và cùng định dạng để cập nhật sạch thay vì tạo bản sao trùng
        val existingLayers = repository.db.gisLayerDao().getAllGisLayersList()
        for (old in existingLayers) {
            if (old.name.equals(layerName, ignoreCase = true) && old.fileType.uppercase() in matchingTypes) {
                _mbtilesReaders.value[old.id]?.close()
                _mbtilesReaders.update { it - old.id }
                repository.deleteGisLayer(old.id)
                try {
                    val oldFile = File(old.filePath)
                    if (oldFile.exists() && oldFile.absolutePath.contains("drive_maps")) {
                        val parentItemDir = oldFile.parentFile
                        if (parentItemDir != null && parentItemDir.parentFile?.name == "drive_maps") {
                            parentItemDir.deleteRecursively()
                        } else {
                            oldFile.delete()
                        }
                    }
                } catch (_: Throwable) {}
            }
        }

        val sysDefaultCm = repository.prefs.vn2000CentralMeridian
        val sysDefaultZd = repository.prefs.vn2000ZoneDegrees
        val nextPriority = (repository.db.gisLayerDao().getAllGisLayersList().maxOfOrNull { it.priority } ?: 0) + 1

        val layerId: Long = when (gisType) {
            "MBTILES", "RASTER" -> {
                val id = repository.addGisLayer(layerName, gisType, localFile.absolutePath, 0.0, 0, nextPriority, null)
                _gisRefreshTrigger.value++
                id
            }
            "KML", "GEOJSON", "GPX" -> {
                val id = repository.addGisLayer(layerName, gisType, localFile.absolutePath, 0.0, 0, nextPriority, null)
                val layer = repository.db.gisLayerDao().getAllGisLayersList().find { it.id == id }
                if (layer != null) repository.cacheLayerFeatures(layer)
                _gisRefreshTrigger.value++
                id
            }
            "SHP" -> {
                val staged = com.baoverung.app.gis.ShapefileSafHelper.stageFileSetFromFile(context, localFile)
                val stagedPath = staged.shpPath
                    ?: throw IllegalStateException(
                        if (staged.missingExtensions.isNotEmpty())
                            "Thiếu bộ tệp Shapefile (.SHP/.DBF/.SHX): ${staged.missingExtensions.joinToString(", ")}"
                        else staged.error ?: "Không thể nạp tệp Shapefile."
                    )
                var cm = sysDefaultCm
                var zd = sysDefaultZd
                val parent = File(stagedPath).parentFile
                val base = File(stagedPath).nameWithoutExtension
                val prjFile = listOf("$base.prj", "$base.PRJ", "${base.lowercase()}.prj", "${base.uppercase()}.PRJ")
                    .mapNotNull { if (parent != null) File(parent, it) else null }
                    .firstOrNull { it.exists() }
                if (prjFile != null) {
                    try {
                        com.baoverung.app.gis.PrjParser.parsePrjText(prjFile.readText())?.let {
                            cm = it.centralMeridian
                            zd = it.zoneDegrees
                        }
                    } catch (_: Exception) {}
                }
                val id = repository.addGisLayer(layerName, "SHP", stagedPath, cm, zd, nextPriority, null)
                val layer = repository.db.gisLayerDao().getAllGisLayersList().find { it.id == id }
                if (layer != null) repository.cacheLayerFeatures(layer)
                _gisRefreshTrigger.value++
                id
            }
            "TAB" -> {
                val staged = com.baoverung.app.gis.MapInfoSafHelper.stageFileSetFromFile(context, localFile)
                val stagedPath = staged.tabPath
                    ?: throw IllegalStateException(
                        if (staged.missingExtensions.isNotEmpty())
                            "Thiếu bộ tệp MapInfo (.TAB/.MAP/.ID/.DAT): ${staged.missingExtensions.joinToString(", ")}"
                        else staged.error ?: "Không thể nạp tệp MapInfo."
                    )
                var cm = sysDefaultCm
                var zd = sysDefaultZd
                try {
                    val tabText = File(stagedPath).readText()
                    CoordinateSystemConverter.extractVn2000Metadata(tabText)?.let {
                        cm = it.centralMeridian
                        zd = it.zoneDegrees
                    }
                } catch (_: Exception) {}
                val id = repository.addGisLayer(layerName, "TAB", stagedPath, cm, zd, nextPriority, null)
                val layer = repository.db.gisLayerDao().getAllGisLayersList().find { it.id == id }
                if (layer != null) repository.cacheLayerFeatures(layer)
                _gisRefreshTrigger.value++
                id
            }
            else -> {
                val id = repository.addGisLayer(layerName, gisType, localFile.absolutePath, sysDefaultCm, sysDefaultZd, nextPriority, null)
                val layer = repository.db.gisLayerDao().getAllGisLayersList().find { it.id == id }
                if (layer != null) repository.cacheLayerFeatures(layer)
                _gisRefreshTrigger.value++
                id
            }
        }
        return listOf(layerId)
    }

    private fun countGisFeatures(file: File, extension: String): Int {
        return try {
            when (extension.lowercase()) {
                "shp" -> {
                    val base = file.nameWithoutExtension
                    val parent = file.parentFile
                    val dbfFile = listOf("$base.dbf", "$base.DBF", "${base.lowercase()}.dbf", "${base.uppercase()}.DBF")
                        .mapNotNull { if (parent != null) File(parent, it) else null }
                        .firstOrNull { it.exists() }
                    if (dbfFile != null) {
                        java.io.RandomAccessFile(dbfFile, "r").use { raf ->
                            val header = ByteArray(32)
                            raf.readFully(header)
                            val hb = java.nio.ByteBuffer.wrap(header).order(java.nio.ByteOrder.LITTLE_ENDIAN)
                            hb.getInt(4)
                        }
                    } else {
                        val shxFile = listOf("$base.shx", "$base.SHX", "${base.lowercase()}.shx", "${base.uppercase()}.SHX")
                            .mapNotNull { if (parent != null) File(parent, it) else null }
                            .firstOrNull { it.exists() }
                        if (shxFile != null && shxFile.length() > 100L) ((shxFile.length() - 100L) / 8L).toInt() else 0
                    }
                }
                "tab", "mif" -> {
                    val base = file.nameWithoutExtension
                    val parent = file.parentFile
                    val datFile = listOf("$base.dat", "$base.DAT", "${base.lowercase()}.dat", "${base.uppercase()}.DAT")
                        .mapNotNull { if (parent != null) File(parent, it) else null }
                        .firstOrNull { it.exists() }
                    if (datFile != null) {
                        java.io.RandomAccessFile(datFile, "r").use { raf ->
                            val header = ByteArray(32)
                            raf.readFully(header)
                            val hb = java.nio.ByteBuffer.wrap(header).order(java.nio.ByteOrder.LITTLE_ENDIAN)
                            hb.getInt(4)
                        }
                    } else {
                        val idFile = listOf("$base.id", "$base.ID", "${base.lowercase()}.id", "${base.uppercase()}.ID")
                            .mapNotNull { if (parent != null) File(parent, it) else null }
                            .firstOrNull { it.exists() }
                        if (idFile != null) (idFile.length() / 4).toInt() else 0
                    }
                }
                "kml" -> {
                    var count = 0
                    file.bufferedReader().useLines { lines ->
                        lines.forEach { line ->
                            if (line.contains("<Placemark", ignoreCase = true)) count++
                        }
                    }
                    if (count > 0) count else 1
                }
                "kmz" -> {
                    var count = 0
                    java.util.zip.ZipInputStream(file.inputStream().buffered()).use { zis ->
                        var entry = zis.nextEntry
                        while (entry != null) {
                            if (!entry.isDirectory && entry.name.endsWith(".kml", ignoreCase = true)) {
                                val reader = java.io.BufferedReader(java.io.InputStreamReader(zis))
                                var line = reader.readLine()
                                while (line != null) {
                                    if (line.contains("<Placemark", ignoreCase = true)) count++
                                    line = reader.readLine()
                                }
                            }
                            zis.closeEntry()
                            entry = zis.nextEntry
                        }
                    }
                    if (count > 0) count else 1
                }
                "gpx" -> {
                    var count = 0
                    file.bufferedReader().useLines { lines ->
                        lines.forEach { line ->
                            if (line.contains("<trkpt", ignoreCase = true) || line.contains("<wpt", ignoreCase = true)) count++
                        }
                    }
                    if (count > 0) count else 1
                }
                "geojson", "json", "topojson", "esrijson" -> {
                    if (file.length() <= 4L * 1024L * 1024L) {
                        val json = org.json.JSONObject(file.readText())
                        if (json.has("features")) json.getJSONArray("features").length() else 1
                    } else {
                        var count = 0
                        file.bufferedReader().useLines { lines ->
                            lines.forEach { line ->
                                if (line.contains("\"Feature\"") || line.contains("\"geometry\"")) count++
                            }
                        }
                        if (count > 0) count else 1
                    }
                }
                "dxf" -> {
                    // Đếm nhanh trong ASCII DXF, tránh parse lại toàn bộ tọa độ trước khi xác nhận hệ chiếu
                    val head = ByteArray(24)
                    val n = file.inputStream().use { it.read(head) }
                    val isBin = n >= 18 && String(head, 0, 18, Charsets.US_ASCII) == "AutoCAD Binary DXF"
                    if (isBin) {
                        1
                    } else {
                        var count = 0
                        file.bufferedReader().useLines { lines ->
                            var prevLine = ""
                            lines.forEach { line ->
                                val t = line.trim()
                                if (prevLine == "0" && (t == "LINE" || t == "LWPOLYLINE" || t == "POLYLINE" || t == "POINT" || t == "CIRCLE" || t == "ARC" || t == "TEXT" || t == "MTEXT" || t == "HATCH" || t == "INSERT")) {
                                    count++
                                }
                                prevLine = t
                            }
                        }
                        if (count > 0) count else 1
                    }
                }
                "dwg" -> 1
                "dgn" -> com.baoverung.app.gis.DgnParser.estimateDgnFeatureCountFast(file)
                else -> 0
            }
        } catch (e: Exception) { 0 }
    }

    fun confirmImportWithCoordSys(selectedCm: Double, selectedZd: Int) {
        val state = _importState.value
        val pathToImport = state.stagedPath.ifEmpty { state.filePath }
        if (pathToImport.isEmpty()) return

        _importState.update { it.copy(showCoordSysConfirmDialog = false, isFullLoading = true) }

        gisImportJob?.cancel()
        gisImportJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                val maxPriority = gisLayers.value.maxOfOrNull { it.priority } ?: 0
                val id = repository.addGisLayer(
                    state.pendingName.ifEmpty { state.fileName.substringBeforeLast(".") },
                    state.pendingFileType.ifEmpty { state.fileType },
                    pathToImport,
                    selectedCm,
                    selectedZd,
                    maxPriority + 1,
                    null
                )
                triggerLayerCaching(id)
            } catch (ce: kotlinx.coroutines.CancellationException) {
                Log.i("MainViewModel", "Import cancelled")
                throw ce
            } catch (e: Exception) {
                _importState.update { it.copy(isFullLoading = false, errorMessage = "Lỗi nạp: ${e.message}") }
            }
        }
    }

    fun importGisLayerUnified(context: Context, source: Any) {
        if (isReadOnlyUser()) { notifyReadOnlyRestriction(context); return }
        viewModelScope.launch(Dispatchers.IO) {
            val fileName: String
            val sourceUri: Uri?
            val sourceFile: File?

            when (source) {
                is Uri -> {
                    sourceUri = source
                    sourceFile = null
                    var resolvedName: String? = null
                    try {
                        context.contentResolver.query(source, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                            if (cursor.moveToFirst()) {
                                val idx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                                if (idx != -1) {
                                    resolvedName = cursor.getString(idx)
                                }
                            }
                        }
                    } catch (_: Throwable) {}
                    if (resolvedName.isNullOrBlank()) {
                        val path = source.path ?: ""
                        val seg = source.lastPathSegment ?: path
                        resolvedName = android.net.Uri.decode(seg).substringAfterLast("/").substringAfterLast(":")
                    }
                    fileName = resolvedName?.ifBlank { "file_gis" } ?: "file_gis"
                }
                is File -> {
                    sourceUri = null
                    sourceFile = source
                    fileName = source.name
                }
                else -> return@launch
            }

            var extension = fileName.substringAfterLast(".", "").lowercase()
            if (extension.isEmpty() || extension == fileName.lowercase()) {
                try {
                    val isStream = sourceUri?.let { context.contentResolver.openInputStream(it) } ?: sourceFile?.inputStream()
                    isStream?.use { ins ->
                        val head = ByteArray(8)
                        val r = ins.read(head)
                        if (r >= 8) {
                            if (head[0] == 0xD0.toByte() && head[1] == 0xCF.toByte() && head[2] == 0x11.toByte() && head[3] == 0xE0.toByte()) {
                                extension = "dgn"
                            } else if (head[0] == 0x08.toByte() && (head[1] == 0x08.toByte() || head[1] == 0x09.toByte() || head[1] == 0x0A.toByte())) {
                                extension = "dgn"
                            }
                        }
                    }
                } catch (_: Throwable) {}
            }
            val name = if (fileName.contains(".")) fileName.substringBeforeLast(".") else fileName
            
            withContext(Dispatchers.Main) {
                _importState.value = ImportState(fileName = fileName, isFullLoading = true, fileType = extension.uppercase())
            }
            
            val sysDefaultCm = repository.prefs.vn2000CentralMeridian
            val sysDefaultZd = repository.prefs.vn2000ZoneDegrees

            try {
                if (extension == "csv" || extension == "txt") {
                    val stream = sourceUri?.let { context.contentResolver.openInputStream(it) } ?: sourceFile?.inputStream()
                    if (stream != null) {
                        val features = com.baoverung.app.gis.CsvGisParser.parseCsv(stream, 0L)
                        if (features.isNotEmpty()) {
                            _importState.update { it.copy(
                                showCoordSysConfirmDialog = true,
                                suggestedCm = sysDefaultCm,
                                suggestedZd = sysDefaultZd,
                                filePath = sourceUri?.toString() ?: sourceFile?.absolutePath ?: "",
                                fileType = "CSV"
                            )}
                            return@launch
                        } else {
                            _importState.update { it.copy(isFullLoading = false, errorMessage = "Tệp CSV rỗng hoặc không đúng định dạng (cần cột Lat, Lon).") }
                            return@launch
                        }
                    }
                }
                
                if (extension == "tab") {
                    // Handle MapInfo with staging (4-file set)
                    val result = if (sourceUri != null) {
                        com.baoverung.app.gis.MapInfoSafHelper.stageFileSet(context, sourceUri)
                    } else {
                        com.baoverung.app.gis.MapInfoSafHelper.stageFileSetFromFile(context, sourceFile!!)
                    }
                    
                    val stagedPath = result.tabPath
                    
                    if (stagedPath == null) {
                        val errorMsg = if (result.missingExtensions.isNotEmpty()) {
                            "Thiếu bộ tệp MapInfo (.TAB, .MAP, .ID, .DAT) trong cùng một thư mục.\n\nThiếu: ${result.missingExtensions.joinToString(", ")}"
                        } else {
                            result.error ?: "Không thể nạp tệp MapInfo."
                        }
                        _importState.update { it.copy(isFullLoading = false, errorMessage = errorMsg) }
                        return@launch
                    }

                    var tabCm = sysDefaultCm
                    var tabZd = sysDefaultZd
                    try {
                        val tabText = File(stagedPath).readText()
                        CoordinateSystemConverter.extractVn2000Metadata(tabText)?.let {
                            tabCm = it.centralMeridian
                            tabZd = it.zoneDegrees
                        }
                    } catch (e: Exception) {}

                    _importState.update {
                        it.copy(
                            showCoordSysConfirmDialog = true,
                            suggestedCm = tabCm,
                            suggestedZd = tabZd,
                            stagedPath = stagedPath,
                            pendingName = name,
                            pendingFileType = "TAB",
                            isFullLoading = false
                        )
                    }
                } else if (extension == "shp") {
                    val result = if (sourceUri != null) {
                        com.baoverung.app.gis.ShapefileSafHelper.stageFileSet(context, sourceUri)
                    } else {
                        com.baoverung.app.gis.ShapefileSafHelper.stageFileSetFromFile(context, sourceFile!!)
                    }

                    val stagedPath = result.shpPath

                    if (stagedPath == null) {
                        val errorMsg = if (result.missingExtensions.isNotEmpty()) {
                            "Thiếu bộ tệp QGIS (.SHP, .DBF, .SHX) trong cùng một thư mục.\n\nThiếu: ${result.missingExtensions.joinToString(", ")}"
                        } else {
                            result.error ?: "Không thể nạp tệp Shapefile."
                        }
                        _importState.update { it.copy(isFullLoading = false, errorMessage = errorMsg) }
                        return@launch
                    }

                    var shpCm = sysDefaultCm
                    var shpZd = sysDefaultZd
                    val parentFile = File(stagedPath).parentFile
                    val base = File(stagedPath).nameWithoutExtension
                    val prjFile = listOf("$base.prj", "$base.PRJ", "${base.lowercase()}.prj", "${base.uppercase()}.PRJ")
                        .mapNotNull { if (parentFile != null) File(parentFile, it) else null }
                        .firstOrNull { it.exists() }

                    if (prjFile != null) {
                        try {
                            com.baoverung.app.gis.PrjParser.parsePrjText(prjFile.readText())?.let {
                                shpCm = it.centralMeridian
                                shpZd = it.zoneDegrees
                            }
                        } catch (e: Exception) {}
                    }

                    _importState.update {
                        it.copy(
                            showCoordSysConfirmDialog = true,
                            suggestedCm = shpCm,
                            suggestedZd = shpZd,
                            stagedPath = stagedPath,
                            pendingName = name,
                            pendingFileType = "SHP",
                            isFullLoading = false
                        )
                    }
                } else if (extension in listOf("mif", "dxf", "dwg", "dgn", "gtp")) {
                    val destDir = File(context.filesDir, "imported_gis/singles")
                    destDir.mkdirs()
                    val cleanFileName = if (fileName.endsWith(".$extension", ignoreCase = true)) fileName else "$fileName.$extension"
                    val destFile = File(destDir, "gis_${System.currentTimeMillis()}_$cleanFileName")
                    
                    if (sourceUri != null) {
                        context.contentResolver.openInputStream(sourceUri)?.use { input ->
                            destFile.outputStream().use { output -> input.copyTo(output) }
                        }
                    } else {
                        sourceFile!!.inputStream().use { input ->
                            destFile.outputStream().use { output -> input.copyTo(output) }
                        }
                        // Nếu là file DGN có kèm file thuộc tính FAMIS (.txt) cùng thư mục thì sao chép kèm sang destDir
                        if (extension == "dgn") {
                            try {
                                val srcParent = sourceFile.parentFile
                                val srcBase = sourceFile.nameWithoutExtension
                                srcParent?.listFiles { f ->
                                    f.isFile && f.extension.equals("txt", ignoreCase = true) &&
                                        (f.nameWithoutExtension.contains(srcBase, ignoreCase = true) ||
                                            f.nameWithoutExtension.contains("famis", ignoreCase = true) ||
                                            f.nameWithoutExtension.contains("thuoctinh", ignoreCase = true))
                                }?.forEach { txtFile ->
                                    val destTxt = File(destDir, txtFile.name)
                                    txtFile.copyTo(destTxt, overwrite = true)
                                }
                            } catch (_: Throwable) {}
                        }
                    }

                    val type = when(extension) {
                        "mif" -> "MIF"
                        "dxf" -> "DXF"
                        "dwg" -> "DWG"
                        "dgn" -> "DGN"
                        "gtp" -> "GTP"
                        else -> extension.uppercase()
                    }

                    _importState.update {
                        it.copy(
                            showCoordSysConfirmDialog = true,
                            suggestedCm = sysDefaultCm,
                            suggestedZd = sysDefaultZd,
                            stagedPath = destFile.absolutePath,
                            pendingName = name,
                            pendingFileType = type,
                            isFullLoading = false
                        )
                    }
                } else if (extension in listOf("kml", "kmz", "geojson", "json", "gpx")) {
                    val destDir = File(context.filesDir, "imported_gis/singles")
                    destDir.mkdirs()
                    val destFile = File(destDir, "gis_${System.currentTimeMillis()}_$fileName")
                    
                    if (sourceUri != null) {
                        context.contentResolver.openInputStream(sourceUri)?.use { input ->
                            destFile.outputStream().use { output -> input.copyTo(output) }
                        }
                    } else {
                        sourceFile!!.inputStream().use { input ->
                            destFile.outputStream().use { output -> input.copyTo(output) }
                        }
                        // Nếu là file DGN có kèm file thuộc tính FAMIS (.txt) cùng thư mục thì sao chép kèm sang destDir
                        if (extension == "dgn") {
                            try {
                                val srcParent = sourceFile.parentFile
                                val srcBase = sourceFile.nameWithoutExtension
                                srcParent?.listFiles { f ->
                                    f.isFile && f.extension.equals("txt", ignoreCase = true) &&
                                        (f.nameWithoutExtension.contains(srcBase, ignoreCase = true) ||
                                            f.nameWithoutExtension.contains("famis", ignoreCase = true) ||
                                            f.nameWithoutExtension.contains("thuoctinh", ignoreCase = true))
                                }?.forEach { txtFile ->
                                    val destTxt = File(destDir, txtFile.name)
                                    txtFile.copyTo(destTxt, overwrite = true)
                                }
                            } catch (_: Throwable) {}
                        }
                    }

                    val type = when(extension) {
                        "kml", "kmz" -> "KML"
                        "geojson", "json" -> "GEOJSON"
                        "gpx" -> "GPX"
                        else -> extension.uppercase()
                    }

                    val maxPriority = gisLayers.value.maxOfOrNull { it.priority } ?: 0
                    val id = repository.addGisLayer(name, type, destFile.absolutePath, 0.0, 0, maxPriority + 1, labelColumn = null)
                    triggerLayerCaching(id)
                } else {
                    // Handle MBTILES / RASTER
                    val destDir = File(context.filesDir, "imported_gis/singles")
                    destDir.mkdirs()
                    val destFile = File(destDir, "gis_${System.currentTimeMillis()}_$fileName")
                    
                    if (sourceUri != null) {
                        context.contentResolver.openInputStream(sourceUri)?.use { input ->
                            destFile.outputStream().use { output -> input.copyTo(output) }
                        }
                    } else {
                        sourceFile!!.inputStream().use { input ->
                            destFile.outputStream().use { output -> input.copyTo(output) }
                        }
                        // Nếu là file DGN có kèm file thuộc tính FAMIS (.txt) cùng thư mục thì sao chép kèm sang destDir
                        if (extension == "dgn") {
                            try {
                                val srcParent = sourceFile.parentFile
                                val srcBase = sourceFile.nameWithoutExtension
                                srcParent?.listFiles { f ->
                                    f.isFile && f.extension.equals("txt", ignoreCase = true) &&
                                        (f.nameWithoutExtension.contains(srcBase, ignoreCase = true) ||
                                            f.nameWithoutExtension.contains("famis", ignoreCase = true) ||
                                            f.nameWithoutExtension.contains("thuoctinh", ignoreCase = true))
                                }?.forEach { txtFile ->
                                    val destTxt = File(destDir, txtFile.name)
                                    txtFile.copyTo(destTxt, overwrite = true)
                                }
                            } catch (_: Throwable) {}
                        }
                    }

                    val type = when(extension) {
                        "mbtiles", "sqlite", "sqlitedb" -> "MBTILES"
                        else -> "RASTER"
                    }

                    val maxPriority = gisLayers.value.maxOfOrNull { it.priority } ?: 0
                    val id = repository.addGisLayer(name, type, destFile.absolutePath, 0.0, 0, maxPriority + 1, labelColumn = null)
                    val layer = repository.db.gisLayerDao().getAllGisLayersList().find { it.id == id }
                    withContext(Dispatchers.Main) {
                        _importState.value = ImportState()
                        _gisRefreshTrigger.value++
                        if (layer != null) {
                            zoomToLayer(layer)
                        }
                        android.widget.Toast.makeText(getApplication(), "Nạp thành công lớp $name!", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: Exception) {
                _importState.update { it.copy(isFullLoading = false, errorMessage = "Lỗi nạp: ${e.message}") }
            }
        }
    }

    private suspend fun triggerLayerCaching(
        layerId: Long,
        openLabelDialogWhenDone: Boolean = true,
        onComplete: (() -> Unit)? = null
    ) {
        val layer = repository.db.gisLayerDao().getAllGisLayersList().find { it.id == layerId }
        if (layer != null) {
            withContext(Dispatchers.Main) {
                _importState.update {
                    it.copy(
                        fileName = layer.name,
                        layerId = layerId,
                        isFullLoading = true,
                        isMetadataScan = false,
                        currentProgress = 0,
                        totalCount = 0
                    )
                }
            }

            try {
                var lastUpdate = 0L
                repository.cacheLayerFeatures(layer) { cur, tot ->
                    val now = System.currentTimeMillis()
                    if (now - lastUpdate > 100 || cur == tot) {
                        _importState.update { 
                            it.copy(
                                fileName = layer.name,
                                layerId = layerId,
                                isFullLoading = true,
                                loadingPhase = 1,
                                currentProgress = cur, 
                                totalCount = tot 
                            ) 
                        }
                        lastUpdate = now
                    }
                }
                
                val finalCount = repository.db.gisFeatureDao().getCountByLayer(layerId)

                // Phase 2: Attribute label scan and level linking progress
                _importState.update {
                    it.copy(
                        fileName = layer.name,
                        layerId = layerId,
                        isFullLoading = true,
                        loadingPhase = 2,
                        currentProgress = finalCount,
                        totalCount = finalCount,
                        currentLabelProgress = finalCount,
                        totalLabelCount = finalCount
                    )
                }
                kotlinx.coroutines.delay(250)

                withContext(Dispatchers.Main) {
                    _importState.value = ImportState(
                        isSuccess = true,
                        newlyImportedLayer = if (openLabelDialogWhenDone) layer else null
                    )
                    _gisRefreshTrigger.value++ 
                    zoomToLayer(layer)
                    onComplete?.invoke()
                    val msg = "Nạp thành công $finalCount đối tượng và nhãn thuộc tính cho lớp ${layer.name}!"
                    android.widget.Toast.makeText(getApplication(), msg, android.widget.Toast.LENGTH_LONG).show()
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                Log.i("MainViewModel", "Layer caching cancelled for layer $layerId")
                throw ce
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    _importState.update { 
                        it.copy(
                            isFullLoading = false, 
                            errorMessage = e.message ?: "Không thể nạp dữ liệu từ tệp."
                        ) 
                    }
                }
            }
        }
    }

    fun clearNewlyImportedLayer() {
        _importState.update { it.copy(newlyImportedLayer = null) }
    }

    fun cancelImport() {
        val job = gisImportJob
        gisImportJob = null
        job?.cancel()

        val state = _importState.value
        if (state.layerId != 0L) {
            viewModelScope.launch(Dispatchers.IO) {
                kotlinx.coroutines.delay(200)
                val count = repository.db.gisFeatureDao().getCountByLayer(state.layerId)
                withContext(Dispatchers.Main) {
                    _gisRefreshTrigger.value++
                    _importState.value = ImportState()
                    if (count > 0) {
                        val layer = repository.db.gisLayerDao().getAllGisLayersList().find { it.id == state.layerId }
                        if (layer != null) zoomToLayer(layer)
                        android.widget.Toast.makeText(getApplication(), "Đã dừng nạp. Giữ lại $count đối tượng đã nạp.", android.widget.Toast.LENGTH_LONG).show()
                    } else {
                        android.widget.Toast.makeText(getApplication(), "Đã hủy nạp lớp.", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
            }
        } else {
            _importState.value = ImportState()
        }
    }

    fun finalizeGisImport(cm: Double = 0.0, zd: Int = 0, label: String?) {
        val state = _importState.value
        if (state.layerId == 0L) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val layer = repository.db.gisLayerDao().getAllGisLayersList().find { it.id == state.layerId }
                if (layer != null) {
                    if (cm != 0.0 && (layer.centralMeridian != cm || layer.zoneDegrees != zd)) {
                        repository.updateGisLayerCoordSys(state.layerId, cm, zd)
                    }
                    if (label != null) {
                        repository.updateGisLayerLabelColumn(state.layerId, label)
                    }
                }
                
                withContext(Dispatchers.Main) {
                    _importState.value = ImportState()
                    _gisRefreshTrigger.value++
                    
                    val layer = repository.db.gisLayerDao().getAllGisLayersList().find { it.id == state.layerId }
                    if (layer != null) {
                        zoomToLayer(layer)
                    }
                    
                    android.widget.Toast.makeText(getApplication(), "Đã nạp và cấu hình thành công!", android.widget.Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                if (e !is kotlinx.coroutines.CancellationException) {
                    withContext(Dispatchers.Main) {
                        _importState.value = state.copy(errorMessage = "Lỗi cấu hình: ${e.message}")
                    }
                }
            }
        }
    }

    fun cancelDownloadMap() {
        downloadJob?.cancel()
        downloadJob = null
        _importState.value = ImportState()
    }

    private var downloadJob: kotlinx.coroutines.Job? = null

    fun downloadMapArea(points: List<com.baoverung.app.data.model.GpsPoint>, minZoom: Int, maxZoom: Int, mapSource: String) {
        if (points.isEmpty()) return
        
        val minLat = points.minOf { it.latitude }
        val maxLat = points.maxOf { it.latitude }
        val minLon = points.minOf { it.longitude }
        val maxLon = points.maxOf { it.longitude }
        
        downloadJob?.cancel()
        downloadJob = viewModelScope.launch(Dispatchers.IO) {
            val urlTemplate = when {
                mapSource.contains("Satellite") -> "https://mt1.google.com/vt/lyrs=s&x={x}&y={y}&z={z}"
                mapSource.contains("Street") || mapSource.contains("Đường") -> "https://mt1.google.com/vt/lyrs=m&x={x}&y={y}&z={z}"
                mapSource.contains("Terrain") -> "https://mt1.google.com/vt/lyrs=p&x={x}&y={y}&z={z}"
                mapSource.contains("Hybrid") -> "https://mt1.google.com/vt/lyrs=y&x={x}&y={y}&z={z}"
                mapSource.contains("Esri") -> "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}"
                mapSource.contains("OpenStreetMap") -> "https://tile.openstreetmap.org/{z}/{x}/{y}.png"
                else -> "https://mt1.google.com/vt/lyrs=s&x={x}&y={y}&z={z}"
            }

            val fileName = "Map_Offline_${System.currentTimeMillis()}.mbtiles"
            val outputFile = File(repository.getExportDirectory(), fileName)

            _importState.value = ImportState(fileName = fileName, isFullLoading = true)
            
            try {
                com.baoverung.app.gis.TileDownloader.downloadArea(
                    outputFile = outputFile,
                    minLat = minLat,
                    maxLat = maxLat,
                    minLon = minLon,
                    maxLon = maxLon,
                    minZoom = minZoom,
                    maxZoom = maxZoom,
                    urlTemplate = urlTemplate
                ) { current, total ->
                    _importState.value = _importState.value.copy(currentProgress = current, totalCount = total)
                }

                addGisLayer(fileName.substringBeforeLast("."), "MBTILES", outputFile.absolutePath)
                
                withContext(Dispatchers.Main) {
                    _importState.value = ImportState()
                    android.widget.Toast.makeText(getApplication(), "Tải bản đồ thành công!", android.widget.Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    _importState.value = ImportState(errorMessage = "Lỗi khi tải: ${e.message}")
                }
            }
        }
    }

    fun reloadAndZoomToLayer(l: GisLayerEntity, onComplete: (() -> Unit)? = null) {
        gisImportJob?.cancel()
        gisImportJob = viewModelScope.launch(Dispatchers.IO) {
            if (!l.isVisible) {
                repository.updateGisLayerVisibility(l.id, true)
            }
            if (l.fileType == "MBTILES" || l.fileType == "SQLITE" || l.fileType == "RASTER" || l.fileType == "WMS_TMS") {
                withContext(Dispatchers.Main) {
                    _gisRefreshTrigger.value++
                    zoomToLayer(l.copy(isVisible = true))
                    onComplete?.invoke()
                }
            } else {
                triggerLayerCaching(l.id, openLabelDialogWhenDone = false, onComplete = onComplete)
            }
        }
    }

    fun fitToAllLayers(onComplete: (() -> Unit)? = null) {
        gisImportJob?.cancel()
        gisImportJob = viewModelScope.launch(Dispatchers.IO) {
            val allLayers = repository.db.gisLayerDao().getAllGisLayersList()
            val targetLayers = allLayers.filter { it.isVisible }.ifEmpty { allLayers }
            if (targetLayers.isEmpty()) {
                withContext(Dispatchers.Main) { onComplete?.invoke() }
                return@launch
            }

            for (layer in targetLayers) {
                if (!layer.isVisible) {
                    repository.updateGisLayerVisibility(layer.id, true)
                }
                if (layer.fileType != "MBTILES" && layer.fileType != "SQLITE" && layer.fileType != "RASTER" && layer.fileType != "WMS_TMS") {
                    withContext(Dispatchers.Main) {
                        _importState.update {
                            it.copy(
                                fileName = layer.name,
                                layerId = layer.id,
                                isFullLoading = true,
                                isMetadataScan = false,
                                loadingPhase = 1,
                                currentProgress = 0,
                                totalCount = 0
                            )
                        }
                    }
                    var lastUpdate = 0L
                    repository.cacheLayerFeatures(layer) { cur, tot ->
                        val now = System.currentTimeMillis()
                        if (now - lastUpdate > 100 || cur == tot) {
                            _importState.update {
                                it.copy(
                                    fileName = layer.name,
                                    layerId = layer.id,
                                    isFullLoading = true,
                                    loadingPhase = 1,
                                    currentProgress = cur,
                                    totalCount = tot
                                )
                            }
                            lastUpdate = now
                        }
                    }
                    val count = repository.db.gisFeatureDao().getCountByLayer(layer.id)
                    _importState.update {
                        it.copy(
                            fileName = layer.name,
                            layerId = layer.id,
                            isFullLoading = true,
                            loadingPhase = 2,
                            currentProgress = count,
                            totalCount = count,
                            currentLabelProgress = count,
                            totalLabelCount = count
                        )
                    }
                    kotlinx.coroutines.delay(200)
                }
            }

            val vectorLayerIds = targetLayers
                .filter { it.fileType != "MBTILES" && it.fileType != "SQLITE" && it.fileType != "RASTER" && it.fileType != "WMS_TMS" }
                .map { it.id }

            withContext(Dispatchers.Main) {
                _importState.value = ImportState()
                _gisRefreshTrigger.value++
                if (vectorLayerIds.isNotEmpty()) {
                    val extent = repository.getExtentForLayers(vectorLayerIds)
                    if (extent != null && (extent.minLat != 0.0 || extent.maxLat != 0.0)) {
                        val centerLat = (extent.minLat + extent.maxLat) / 2.0
                        val centerLon = (extent.minLon + extent.maxLon) / 2.0
                        val latDiff = kotlin.math.abs(extent.maxLat - extent.minLat)
                        val lonDiff = kotlin.math.abs(extent.maxLon - extent.minLon)
                        val maxSpan = kotlin.math.max(latDiff, lonDiff)
                        val idealZoom = when {
                            maxSpan > 2.0 -> 9f
                            maxSpan > 1.0 -> 11f
                            maxSpan > 0.3 -> 13f
                            maxSpan > 0.05 -> 15f
                            else -> 16f
                        }
                        repository.prefs.lastMapLat = centerLat
                        repository.prefs.lastMapLon = centerLon
                        repository.prefs.lastMapZoom = idealZoom
                        updateMapState(centerLat, centerLon, idealZoom)
                        _mapFocusRequest.emit(MapFocusEvent(centerLat, centerLon, idealZoom))
                    }
                } else {
                    val firstRaster = targetLayers.firstOrNull()
                    if (firstRaster != null) {
                        zoomToLayer(firstRaster)
                    }
                }
                onComplete?.invoke()
                android.widget.Toast.makeText(getApplication(), "Đã nạp lại và định vị tất cả các lớp!", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }

    suspend fun searchGisFeatures(query: String, layerId: Long? = null): List<GisFeature> {
        return repository.searchFeaturesByAttribute(query, layerId)
    }

    fun updateGisLayerStyle(
        id: Long,
        pointColor: String,
        pointSize: Float,
        strokeColor: String,
        strokeWidth: Float,
        strokeStyle: String,
        fillColor: String,
        opacity: Float,
        colorMode: String = "DEFAULT",
        colorColumn: String? = null
    ) {
        viewModelScope.launch {
            repository.updateGisLayerStyle(id, pointColor, pointSize, strokeColor, strokeWidth, strokeStyle, fillColor, opacity, colorMode, colorColumn)
            _gisRefreshTrigger.value++
        }
    }

    fun updateGisLayerColorColumn(id: Long, column: String?) {
        viewModelScope.launch {
            repository.updateGisLayerColorColumn(id, column)
            _gisRefreshTrigger.value++
        }
    }

    fun updateGisLayerColorMode(id: Long, colorMode: String) {
        viewModelScope.launch {
            repository.updateGisLayerColorMode(id, colorMode)
            _gisRefreshTrigger.value++
        }
    }

    fun deleteGisLayer(id: Long) { viewModelScope.launch { repository.deleteGisLayer(id); _gisRefreshTrigger.value++ } }
    fun deleteAllGisLayers() {
        viewModelScope.launch(Dispatchers.IO) {
            val currentLayers = gisLayers.value
            currentLayers.forEach { layer ->
                repository.deleteGisLayer(layer.id)
            }
            _gisRefreshTrigger.value++
            withContext(Dispatchers.Main) {
                android.widget.Toast.makeText(getApplication(), "Đã xóa tất cả lớp GIS", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }
    fun deleteGisFeature(layerId: Long, featureId: String) { viewModelScope.launch { repository.deleteGisFeature(layerId, featureId); _gisRefreshTrigger.value++ } }
    fun updateGisLayerColors(id: Long, stroke: String, fill: String) { 
        viewModelScope.launch { 
            repository.updateGisLayerColors(id, stroke, fill)
            _gisRefreshTrigger.value++
        } 
    }
    suspend fun getLayerFieldNames(layer: GisLayerEntity): List<String> = repository.getLayerFieldNames(layer)
    suspend fun getSampleAttributesForLayer(layer: GisLayerEntity): Map<String, String> = repository.getSampleAttributesForLayer(layer)

    suspend fun getLayerAttributeTable(layerId: Long): com.baoverung.app.data.model.AttributeTableData {
        return repository.getLayerAttributeTable(layerId)
    }

    fun startNavigationToTarget(lat: Double, lon: Double, title: String = "") {
        if (lat == 0.0 && lon == 0.0) return
        val target = GpsPoint(latitude = lat, longitude = lon)
        setTargetNavPoint(target)
        updateMapState(lat, lon, 17f)
    }
    fun checkAndSyncDefaultLayersForUnit(unit: String) {
        viewModelScope.launch {
            val layers = repository.db.gisLayerDao().getAllGisLayersList()
            layers.filter { it.filePath.contains("default_map_Kk2025.mbtiles") || it.filePath.contains("default_map_SDD.mbtiles") }
                  .forEach { repository.deleteGisLayer(it.id) }
            repository.prefs.isDefaultLayerImported = false
            repository.prefs.isDefaultSddLayerImported = false
        }
    }

    fun zoomToLayer(l: GisLayerEntity) {
        viewModelScope.launch {
            if (!l.isVisible) {
                repository.updateGisLayerVisibility(l.id, true)
            }
            if (l.fileType == "MBTILES" || l.fileType == "SQLITE") {
                val reader = _mbtilesReaders.value[l.id] ?: com.baoverung.app.gis.MBTilesReader(File(l.filePath))
                val b = reader.getBounds()
                if (b != null && b.size >= 4 && (b[0] != 0.0 || b[1] != 0.0)) {
                    val centerLat = (b[1] + b[3]) / 2.0
                    val centerLon = (b[0] + b[2]) / 2.0
                    repository.prefs.lastMapLat = centerLat
                    repository.prefs.lastMapLon = centerLon
                    repository.prefs.lastMapZoom = 15f
                    updateMapState(centerLat, centerLon, 15f)
                    _mapFocusRequest.emit(MapFocusEvent(centerLat, centerLon, 15f))
                } else {
                    repository.prefs.lastMapLat = 11.9404
                    repository.prefs.lastMapLon = 108.4378
                    repository.prefs.lastMapZoom = 14f
                    updateMapState(11.9404, 108.4378, 14f)
                    _mapFocusRequest.emit(MapFocusEvent(11.9404, 108.4378, 14f))
                }
            } else {
                var extent = repository.getLayerExtent(l.id)
                if (extent == null || (extent.minLat == 0.0 && extent.maxLat == 0.0)) {
                    val dbEntities = repository.db.gisFeatureDao().getFeaturesByLayer(l.id)
                    val validDb = dbEntities.filter { it.minLat != 0.0 && it.minLon != 0.0 }
                    if (validDb.isNotEmpty()) {
                        extent = com.baoverung.app.data.local.dao.ExtentResult(
                            validDb.minOf { it.minLat },
                            validDb.maxOf { it.maxLat },
                            validDb.minOf { it.minLon },
                            validDb.maxOf { it.maxLon }
                        )
                    } else {
                        val features = repository.loadFeaturesFromLayer(l)
                        if (features.isNotEmpty()) {
                            val validPts = features.flatMap { it.points }.filter { it.latitude != 0.0 && it.longitude != 0.0 }
                            if (validPts.isNotEmpty()) {
                                extent = com.baoverung.app.data.local.dao.ExtentResult(
                                    validPts.minOf { it.latitude },
                                    validPts.maxOf { it.latitude },
                                    validPts.minOf { it.longitude },
                                    validPts.maxOf { it.longitude }
                                )
                            }
                        }
                    }
                }

                if (extent != null && (extent.minLat != 0.0 || extent.maxLat != 0.0)) {
                    val centerLat = (extent.minLat + extent.maxLat) / 2.0
                    val centerLon = (extent.minLon + extent.maxLon) / 2.0
                    if (centerLat in -90.0..90.0 && centerLon in -180.0..180.0 && (centerLat != 0.0 || centerLon != 0.0)) {
                        val latDiff = kotlin.math.abs(extent.maxLat - extent.minLat)
                        val lonDiff = kotlin.math.abs(extent.maxLon - extent.minLon)
                        val maxSpan = kotlin.math.max(latDiff, lonDiff)
                        val idealZoom = when {
                            maxSpan > 2.0 -> 9f
                            maxSpan > 1.0 -> 11f
                            maxSpan > 0.3 -> 13f
                            maxSpan > 0.05 -> 15f
                            else -> 16f
                        }
                        repository.prefs.lastMapLat = centerLat
                        repository.prefs.lastMapLon = centerLon
                        repository.prefs.lastMapZoom = idealZoom
                        updateMapState(centerLat, centerLon, idealZoom)
                        _mapFocusRequest.emit(MapFocusEvent(centerLat, centerLon, idealZoom))
                    }
                } else {
                    val features = repository.loadFeaturesFromLayer(l)
                    if (features.isNotEmpty()) {
                        val allPts = features.flatMap { it.points }.filter { it.latitude != 0.0 && it.longitude != 0.0 }
                        if (allPts.isNotEmpty()) {
                            val minLat = allPts.minOf { it.latitude }
                            val maxLat = allPts.maxOf { it.latitude }
                            val minLon = allPts.minOf { it.longitude }
                            val maxLon = allPts.maxOf { it.longitude }
                            val centerLat = (minLat + maxLat) / 2.0
                            val centerLon = (minLon + maxLon) / 2.0
                            repository.prefs.lastMapLat = centerLat
                            repository.prefs.lastMapLon = centerLon
                            repository.prefs.lastMapZoom = 16f
                            updateMapState(centerLat, centerLon, 16f)
                            _mapFocusRequest.emit(MapFocusEvent(centerLat, centerLon, 16f))
                        }
                    }
                }
            }
        }
    }

    fun checkDriveSyncReminder(context: Context) {
        if (repository.prefs.isGoogleDriveConnected) {
            viewModelScope.launch {
                if (repository.hasUnsyncedSurveyData()) {
                    withContext(Dispatchers.Main) {
                        android.widget.Toast.makeText(
                            context,
                            "Nhắc nhở: Có dữ liệu mới chưa đồng bộ lên Google Drive. Bấm 'Đồng bộ Cloud' trong Cài đặt nếu cần.",
                            android.widget.Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        }
    }
    fun saveManualTrack(title: String, context: Context? = null) {
        if (isReadOnlyUser()) { notifyReadOnlyRestriction(context); return }
        val appCtx = getApplication<Application>()
        val mode = _measurementMode.value
        val isAreaMode = mode == MeasurementMode.AREA || mode == MeasurementMode.GPX_AREA
        val points = _measurementPoints.value.toList()
        if (isAreaMode && points.size < 3) {
            android.widget.Toast.makeText(context ?: appCtx, "Cần ít nhất 3 điểm để lưu vùng diện tích!", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        if (!isAreaMode && points.size < 2) {
            android.widget.Toast.makeText(context ?: appCtx, "Cần ít nhất 2 điểm để lưu vệt đo khoảng cách!", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        _measurementPoints.value = emptyList()
        _measurementMode.value = MeasurementMode.NONE
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (isAreaMode) {
                    val area = com.baoverung.app.gis.GisAreaCalculator.calculatePolygonArea(points)
                    val count = repository.getTodayPolygonCount() + 1
                    val finalTitle = if (title.isBlank()) "Vùng $count" else title.trim()
                    repository.savePolygon(
                        title = finalTitle,
                        description = "Đo diện tích: ${GisAreaCalculator.formatArea(area, repository.prefs.areaUnit)}",
                        points = points
                    )
                    withContext(Dispatchers.Main) {
                        android.widget.Toast.makeText(appCtx, "Đã lưu vùng diện tích: $finalTitle", android.widget.Toast.LENGTH_SHORT).show()
                    }
                } else {
                    val count = repository.getTodayTrackCount() + 1
                    val finalTitle = if (title.isBlank()) "Đường $count" else title.trim()
                    repository.saveTrackLog(
                        title = finalTitle,
                        startTimeUtc = System.currentTimeMillis(),
                        endTimeUtc = System.currentTimeMillis(),
                        points = points,
                        category = "LINE"
                    )
                    withContext(Dispatchers.Main) {
                        android.widget.Toast.makeText(appCtx, "Đã lưu đường đo: $finalTitle", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
                runCloudSync()
            } catch (e: Throwable) {
                Log.e("MainViewModel", "Error in saveManualTrack: ${e.message}", e)
                withContext(Dispatchers.Main) {
                    android.widget.Toast.makeText(appCtx, "Lỗi lưu đo vẽ: ${e.localizedMessage}", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
    fun updateVn2000Settings(p: String, c: Double, z: Int) {
        repository.prefs.vn2000ProvinceName = p
        repository.prefs.vn2000CentralMeridian = c
        repository.prefs.vn2000ZoneDegrees = z
        _vn2000ProvinceName.value = p
        _vn2000CentralMeridian.value = c
        _vn2000ZoneDegrees.value = z
        reloadMapForCoordinateSystemChange()
    }

    fun updateFontEncoding(e: String) { repository.prefs.fontEncoding = e }
    fun updateShowViewAngle(v: Boolean) { repository.prefs.showViewAngle = v; _showViewAngle.value = v; refreshUiSettings() }
    fun updateShowViewLine(v: Boolean) { repository.prefs.showViewLine = v; _showViewLine.value = v; refreshUiSettings() }
    fun updateShowMoveDirection(v: Boolean) { repository.prefs.showMoveDirection = v; _showMoveDirection.value = v; refreshUiSettings() }
    fun updateShowMoveLine(v: Boolean) { repository.prefs.showMoveLine = v; _showMoveLine.value = v; refreshUiSettings() }
    fun updateShowCompass(v: Boolean) { repository.prefs.showCompass = v; _showCompass.value = v; refreshUiSettings() }
    fun updateShowSatelliteInfo(v: Boolean) { repository.prefs.showSatelliteInfo = v; _showSatelliteInfo.value = v; refreshUiSettings() }
    fun updateShowZoomControls(v: Boolean) { repository.prefs.showZoomControls = v; _showZoomControls.value = v; refreshUiSettings() }
    fun updateShowRotationControls(v: Boolean) { repository.prefs.showRotationControls = v; _showRotationControls.value = v; refreshUiSettings() }
    fun updateShowZoomLevel(v: Boolean) { repository.prefs.showZoomLevel = v; _showZoomLevel.value = v; refreshUiSettings() }
    fun updateShowMapCenter(v: Boolean) { repository.prefs.showMapCenter = v; _showMapCenter.value = v; refreshUiSettings() }

    fun updateShowDataLabelsGlobal(v: Boolean) { repository.prefs.showDataLabelsGlobal = v; repository.prefs.showLabelsGlobal = v; _showDataLabelsGlobal.value = v; _showLabelsGlobal.value = v; refreshUiSettings() }
    fun updateShowGisLabelsGlobal(v: Boolean) { repository.prefs.showGisLabelsGlobal = v; _showGisLabelsGlobal.value = v; refreshUiSettings() }
    fun updateShowLabelsGlobal(v: Boolean) { updateShowDataLabelsGlobal(v) }
    fun updateShowImagesGlobal(v: Boolean) { repository.prefs.showImagesGlobal = v; _showImagesGlobal.value = v; refreshUiSettings() }
    fun updateShowPointsGlobal(v: Boolean) { repository.prefs.showPointsGlobal = v; _showPointsGlobal.value = v; refreshUiSettings() }
    fun updateShowTracklogsGlobal(v: Boolean) { repository.prefs.showTracklogsGlobal = v; _showTracklogsGlobal.value = v; refreshUiSettings() }
    fun updateShowLinesGlobal(v: Boolean) { repository.prefs.showLinesGlobal = v; _showLinesGlobal.value = v; refreshUiSettings() }
    fun updateShowPolygonsGlobal(v: Boolean) { repository.prefs.showPolygonsGlobal = v; _showPolygonsGlobal.value = v; refreshUiSettings() }
    fun updateShowIncidentsGlobal(v: Boolean) { repository.prefs.showIncidentsGlobal = v; _showIncidentsGlobal.value = v; refreshUiSettings() }
    fun updateShowDailyJournalsGlobal(v: Boolean) { repository.prefs.showDailyJournalsGlobal = v; _showDailyJournalsGlobal.value = v; refreshUiSettings() }
    fun updateShowFloraFaunaGlobal(v: Boolean) { repository.prefs.showFloraFaunaGlobal = v; _showFloraFaunaGlobal.value = v; refreshUiSettings() }
    fun updateShowNaturalImpactGlobal(v: Boolean) { repository.prefs.showNaturalImpactGlobal = v; _showNaturalImpactGlobal.value = v; refreshUiSettings() }
    fun updateShowEditedDataGlobal(v: Boolean) { repository.prefs.showEditedDataGlobal = v; _showEditedDataGlobal.value = v; refreshUiSettings() }

    fun updateImageIconType(t: String) { repository.prefs.imageIconType = t; _imageIconType.value = t; refreshUiSettings() }
    fun updateImageIconSize(s: Int) { repository.prefs.imageIconSize = s; _imageIconSize.value = s; refreshUiSettings() }
    fun updateImageColor(c: String) { repository.prefs.imageColor = c; _imageColor.value = c; refreshUiSettings(); viewModelScope.launch { repository.updateAllImagesColor(c) } }
    fun updateShowImageLabels(v: Boolean) { repository.prefs.showImageLabels = v; _showImageLabels.value = v; refreshUiSettings() }
    fun updateImageLabelSize(s: Int) { repository.prefs.imageLabelSize = s; _imageLabelSize.value = s; refreshUiSettings() }
    fun updateImageQuality(q: Int) { repository.prefs.imageQuality = q; _imageQuality.value = q }
    fun updateImageResize(r: Int) { repository.prefs.imageResize = r; _imageResize.value = r }

    fun updatePointIconType(t: String) { repository.prefs.pointIconType = t; _pointIconType.value = t; refreshUiSettings() }
    fun updatePointIconSize(s: Int) { repository.prefs.pointIconSize = s; _pointIconSize.value = s; refreshUiSettings() }
    fun updatePointColor(c: String) { repository.prefs.pointColor = c; _pointColor.value = c; refreshUiSettings(); viewModelScope.launch { repository.updateAllWaypointsColor(c) } }
    fun updateShowPointLabels(v: Boolean) { repository.prefs.showPointLabels = v; _showPointLabels.value = v; refreshUiSettings() }
    fun updatePointLabelSize(s: Int) { repository.prefs.pointLabelSize = s; _pointLabelSize.value = s; refreshUiSettings() }

    fun updateTracklogColor(c: String) { repository.prefs.tracklogColor = c; _tracklogColor.value = c; refreshUiSettings(); viewModelScope.launch { repository.updateAllTracksColor(c) } }
    fun updateTracklogWidth(w: Float) { repository.prefs.tracklogWidth = w; _tracklogWidth.value = w; refreshUiSettings() }
    fun updateTracklogStyle(s: String) { repository.prefs.tracklogStyle = s; _tracklogStyle.value = s; refreshUiSettings() }
    fun updateShowTracklogLabels(v: Boolean) { repository.prefs.showTracklogLabels = v; _showTracklogLabels.value = v; refreshUiSettings() }
    fun updateShowTracklogValue(v: Boolean) { repository.prefs.showTracklogValue = v; _showTracklogValue.value = v; refreshUiSettings() }
    fun updateTracklogFontSize(s: Int) { repository.prefs.tracklogFontSize = s; _tracklogFontSize.value = s; refreshUiSettings() }

    fun updateLineColor(c: String) { repository.prefs.lineColor = c; _lineColor.value = c; refreshUiSettings(); viewModelScope.launch { repository.updateAllLinesColor(c) } }
    fun updateLineWidth(w: Float) { repository.prefs.lineWidth = w; _lineWidth.value = w; refreshUiSettings() }
    fun updateLineStyle(s: String) { repository.prefs.lineStyle = s; _lineStyle.value = s; refreshUiSettings() }
    fun updateShowLineLabels(v: Boolean) { repository.prefs.showLineLabels = v; _showLineLabels.value = v; refreshUiSettings() }
    fun updateShowLineValue(v: Boolean) { repository.prefs.showLineValue = v; _showLineValue.value = v; refreshUiSettings() }
    fun updateLineFontSize(s: Int) { repository.prefs.lineFontSize = s; _lineFontSize.value = s; refreshUiSettings() }

    fun updatePolygonBoundaryColor(c: String) { repository.prefs.polygonBoundaryColor = c; _polygonBoundaryColor.value = c; refreshUiSettings(); viewModelScope.launch { repository.updateAllPolygonsColor(c) } }
    fun updatePolygonFillColor(c: String) { repository.prefs.polygonFillColor = c; _polygonFillColor.value = c; refreshUiSettings() }
    fun updatePolygonWidth(w: Float) { repository.prefs.polygonWidth = w; _polygonWidth.value = w; refreshUiSettings() }
    fun updatePolygonStyle(s: String) { repository.prefs.polygonStyle = s; _polygonStyle.value = s; refreshUiSettings() }
    fun updateShowPolygonLabels(v: Boolean) { repository.prefs.showPolygonLabels = v; _showPolygonLabels.value = v; refreshUiSettings() }
    fun updateShowPolygonValue(v: Boolean) { repository.prefs.showPolygonValue = v; _showPolygonValue.value = v; refreshUiSettings() }
    fun updatePolygonFontSize(s: Int) { repository.prefs.polygonFontSize = s; _polygonFontSize.value = s; refreshUiSettings() }

    fun updateIncidentColor(c: String) { repository.prefs.incidentColor = c; _incidentColor.value = c; refreshUiSettings(); viewModelScope.launch { repository.updateAllIncidentsColor(c) } }
    fun updateIncidentIconType(t: String) { repository.prefs.incidentIconType = t; _incidentIconType.value = t; refreshUiSettings() }
    fun updateIncidentIconSize(s: Int) { repository.prefs.incidentIconSize = s; _incidentIconSize.value = s; refreshUiSettings() }
    fun updateShowIncidentLabels(v: Boolean) { repository.prefs.showIncidentLabels = v; _showIncidentLabels.value = v; refreshUiSettings() }
    fun updateIncidentFontSize(s: Int) { repository.prefs.incidentFontSize = s; _incidentFontSize.value = s; refreshUiSettings() }

    fun updateFloraFaunaColor(c: String) { repository.prefs.floraFaunaColor = c; _floraFaunaColor.value = c; refreshUiSettings(); viewModelScope.launch { repository.updateAllFloraFaunaColor(c) } }
    fun updateFloraFaunaIconType(t: String) { repository.prefs.floraFaunaIconType = t; _floraFaunaIconType.value = t; refreshUiSettings() }
    fun updateFloraFaunaIconSize(s: Int) { repository.prefs.floraFaunaIconSize = s; _floraFaunaIconSize.value = s; refreshUiSettings() }
    fun updateShowFloraFaunaLabels(v: Boolean) { repository.prefs.showFloraFaunaLabels = v; _showFloraFaunaLabels.value = v; refreshUiSettings() }
    fun updateFloraFaunaFontSize(s: Int) { repository.prefs.floraFaunaFontSize = s; _floraFaunaFontSize.value = s; refreshUiSettings() }

    fun updateNaturalImpactColor(c: String) { repository.prefs.naturalImpactColor = c; _naturalImpactColor.value = c; refreshUiSettings(); viewModelScope.launch { repository.updateAllNaturalImpactColor(c) } }
    fun updateNaturalImpactIconType(t: String) { repository.prefs.naturalImpactIconType = t; _naturalImpactIconType.value = t; refreshUiSettings() }
    fun updateNaturalImpactIconSize(s: Int) { repository.prefs.naturalImpactIconSize = s; _naturalImpactIconSize.value = s; refreshUiSettings() }
    fun updateShowNaturalImpactLabels(v: Boolean) { repository.prefs.showNaturalImpactLabels = v; _showNaturalImpactLabels.value = v; refreshUiSettings() }
    fun updateNaturalImpactFontSize(s: Int) { repository.prefs.naturalImpactFontSize = s; _naturalImpactFontSize.value = s; refreshUiSettings() }

    fun updateLandmarkColor(c: String) { repository.prefs.landmarkColor = c; _landmarkColor.value = c; refreshUiSettings() }
    fun updateLandmarkIconType(t: String) { repository.prefs.landmarkIconType = t; _landmarkIconType.value = t; refreshUiSettings() }
    fun updateLandmarkIconSize(s: Int) { repository.prefs.landmarkIconSize = s; _landmarkIconSize.value = s; refreshUiSettings() }
    fun updateShowLandmarkLabels(v: Boolean) { repository.prefs.showLandmarkLabels = v; _showLandmarkLabels.value = v; refreshUiSettings() }
    fun updateShowLandmarkCode(v: Boolean) { repository.prefs.showLandmarkCode = v; _showLandmarkCode.value = v; refreshUiSettings() }
    fun updateLandmarkLabelSize(s: Int) { repository.prefs.landmarkLabelSize = s; _landmarkLabelSize.value = s; refreshUiSettings() }

    fun updateClusterLandmarks(v: Boolean) { repository.prefs.clusterLandmarks = v }
    fun updateQuickCreateLandmark(v: Boolean) { repository.prefs.quickCreateLandmark = v }

    fun updateDistanceUnit(u: String) { repository.prefs.distanceUnit = u; _distanceUnit.value = u; refreshUiSettings() }
    fun updateAreaUnit(u: String) { repository.prefs.areaUnit = u; _areaUnit.value = u; refreshUiSettings() }
    fun updateGpsFilterDistance(d: Float) { repository.prefs.gpsFilterDistance = d; _gpsFilterDistance.value = d }
    fun updateTrackingIntervalSeconds(s: Int) { repository.prefs.trackingIntervalSeconds = s; _trackingIntervalSeconds.value = s }
    fun updateAntennaHeight(h: Float) { repository.prefs.antennaHeight = h; _antennaHeight.value = h }
    fun updateUseAGps(v: Boolean) { repository.prefs.useAGps = v; _useAGps.value = v }
    fun updateLongPressOnMapEnabled(v: Boolean) { repository.prefs.longPressOnMapEnabled = v }
    fun updateGetAddressOnPress(v: Boolean) { repository.prefs.getAddressOnPress = v }
    fun updateShakeToMoveMap(v: Boolean) { repository.prefs.shakeToMoveMap = v; _shakeToMoveMap.value = v }
    fun updateKeepScreenOn(v: Boolean) { repository.prefs.keepScreenOn = v; _keepScreenOn.value = v }
    fun updateFixMbTilesDisplay(v: Boolean) { repository.prefs.fixMbTilesDisplay = v; _fixMbTilesDisplay.value = v }

    fun updateDefaultIncidentLeader(s: String) { repository.prefs.defaultIncidentLeader = s; _defaultIncidentLeader.value = s }
    fun updateDefaultIncidentField(s: String) { repository.prefs.defaultIncidentField = s; _defaultIncidentField.value = s }

    // Watermark
    private val _watermarkSettings = MutableStateFlow(repository.prefs.getWatermarkSettings())
    val watermarkSettings: StateFlow<com.baoverung.app.util.WatermarkHelper.WatermarkSettings> = _watermarkSettings.asStateFlow()

    fun updateWatermarkSettings(s: com.baoverung.app.util.WatermarkHelper.WatermarkSettings) {
        repository.prefs.saveWatermarkSettings(s)
        _watermarkSettings.value = s
    }

    private fun formatKtt(valcm: Double): String { val d = valcm.toInt(); val m = Math.round((valcm - d) * 60).toInt(); return "${d}°${if (m < 10) "0$m" else m}'" }
    private fun generateReportBody(h: String, d: String): String { 
        val user = _userSession.value
        val timeNow = java.text.SimpleDateFormat("HH:mm:ss dd/MM/yyyy", java.util.Locale.getDefault()).format(java.util.Date())
        val currentSystem = com.baoverung.app.gis.CoordinateSystemConverter.SYSTEMS.find { it.id == _activeCoordinateSystem.value }
            ?: com.baoverung.app.gis.CoordinateSystemConverter.SYSTEMS.firstOrNull() ?: com.baoverung.app.gis.CoordinateSystemConverter.getActiveSystem(_activeCoordinateSystem.value)
        return "$h\n----------------------------------------------------\nHệ tọa độ: ${currentSystem.name}\nTHỜI GIAN BÁO CÁO: $timeNow\n\nCHI TIẾT DỮ LIỆU:\n$d\n\nTHÔNG TIN CÁN BỘ BÁO CÁO:\n- Họ và tên: ${user.displayName}\n- Đơn vị: ${user.unit}\n- Bộ phận: ${user.department}\n- Email: ${user.email}\n- Số điện thoại: ${user.phoneNumber}\n\n----------------------------------------------------\n(Báo cáo chuyên nghiệp được trích xuất từ Ứng dụng Bảo vệ rừng)"
    }

    private val rotationMatrix = FloatArray(9)
    private val remappedMatrix = FloatArray(9)
    private val orientationAngles = FloatArray(3)
    private var lastCompassEmitTime = 0L
    private var lastAccelEmitTime = 0L
    private var lastGravityEmitTime = 0L

    override fun onSensorChanged(e: SensorEvent?) {
        if (e == null) return
        val now = System.currentTimeMillis()
        when (e.sensor.type) {
            Sensor.TYPE_ROTATION_VECTOR -> {
                if (now - lastCompassEmitTime < 180L) return
                SensorManager.getRotationMatrixFromVector(rotationMatrix, e.values)
                SensorManager.remapCoordinateSystem(rotationMatrix, SensorManager.AXIS_X, SensorManager.AXIS_Z, remappedMatrix)
                SensorManager.getOrientation(remappedMatrix, orientationAngles)
                val rawAzimuth = (Math.toDegrees(orientationAngles[0].toDouble()).toFloat() + 360f) % 360f
                
                // Circular low-pass filter + deadband to save battery and prevent redundant OpenGL redraws
                val currentAz = _compassAzimuth.value
                var diff = rawAzimuth - currentAz
                while (diff < -180f) diff += 360f
                while (diff > 180f) diff -= 360f
                if (kotlin.math.abs(diff) >= 1.8f) {
                    lastCompassEmitTime = now
                    _compassAzimuth.value = (currentAz + diff * 0.45f + 360f) % 360f
                }
            }
            Sensor.TYPE_ORIENTATION -> {
                if (now - lastCompassEmitTime < 180L) return
                val rawAzimuth = (e.values[0] + 360f) % 360f
                var diff = rawAzimuth - _compassAzimuth.value
                while (diff < -180f) diff += 360f
                while (diff > 180f) diff -= 360f
                if (kotlin.math.abs(diff) >= 1.8f) {
                    lastCompassEmitTime = now
                    _compassAzimuth.value = rawAzimuth
                }
            }
            Sensor.TYPE_ACCELEROMETER -> {
                if (now - lastAccelEmitTime >= 100L) {
                    lastAccelEmitTime = now
                    val prev = _accelerometerValues.value
                    if (prev.size >= 3 && (prev[0] != 0f || prev[1] != 0f || prev[2] != 0f)) {
                        _accelerometerValues.value = floatArrayOf(
                            prev[0] * 0.6f + e.values[0] * 0.4f,
                            prev[1] * 0.6f + e.values[1] * 0.4f,
                            prev[2] * 0.6f + e.values[2] * 0.4f
                        )
                    } else {
                        _accelerometerValues.value = e.values.clone()
                    }
                }
            }
            Sensor.TYPE_GRAVITY -> {
                if (now - lastGravityEmitTime >= 100L) {
                    lastGravityEmitTime = now
                    val prev = _gravityValues.value
                    if (prev.size >= 3 && (prev[0] != 0f || prev[1] != 0f || prev[2] != 0f)) {
                        _gravityValues.value = floatArrayOf(
                            prev[0] * 0.6f + e.values[0] * 0.4f,
                            prev[1] * 0.6f + e.values[1] * 0.4f,
                            prev[2] * 0.6f + e.values[2] * 0.4f
                        )
                    } else {
                        _gravityValues.value = e.values.clone()
                    }
                }
            }
        }
    }
    override fun onAccuracyChanged(s: Sensor?, a: Int) {}
    private fun checkAutoGpxIdleRestart() {
        val session = _userSession.value
        if (!session.isLoggedIn || session.isOfflineMode || !session.autoGpx) return
        
        if (!_isTrackingGpx.value) {
            val lastActivity = repository.prefs.lastGpxActivityTime
            val now = System.currentTimeMillis()
            // If idle for more than 1 hour (3600000 ms), restart
            if (now - lastActivity > 3600000L) {
                viewModelScope.launch(Dispatchers.Main) {
                    startGpxTracking()
                    android.widget.Toast.makeText(getApplication(), "Tự động kích hoạt lại Tracklog (sau 1 giờ tạm dừng).", android.widget.Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun startKeyMonitoring(key: String) {
        if (currentMonitoredKey == key) return; stopKeyMonitoring(); currentMonitoredKey = key; val ref = FirebaseDatabase.getInstance().reference.child("ActivationKeys").child(key)
        activeKeyMonitoringListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (!snapshot.exists()) {
                    viewModelScope.launch(Dispatchers.Main) {
                        logout()
                        android.widget.Toast.makeText(getApplication(), "Mã Key đã bị xóa khỏi hệ thống.", android.widget.Toast.LENGTH_LONG).show()
                    }
                    return
                }
                val isActive = snapshot.child("isActive").value as? Boolean ?: false
                val boundId = snapshot.child("deviceId").value as? String ?: ""
                if (boundId.isEmpty()) {
                    viewModelScope.launch(Dispatchers.Main) {
                        logout()
                        android.widget.Toast.makeText(getApplication(), "Mã Key đã được Admin reset. Vui lòng kích hoạt lại!", android.widget.Toast.LENGTH_LONG).show()
                    }
                    return
                }
                val remotePerms = snapshot.child("permissions").value as? String ?: "FULL"
                val expiryTs = (snapshot.child("expiryTimestamp").value as? Long) ?: 0L
                val remoteAutoGpx = snapshot.child("autoGpx").value as? Boolean ?: false
                val remoteCanSync = snapshot.child("canSync").value as? Boolean ?: true
                
                val currentSession = _userSession.value
                if (currentSession.isLoggedIn && !currentSession.isOfflineMode) {
                    val formattedExpiry = if (expiryTs > 0) java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()).format(java.util.Date(expiryTs)) else currentSession.expiryDate
                    
                    if (remotePerms != currentSession.permissions || formattedExpiry != currentSession.expiryDate || remoteAutoGpx != currentSession.autoGpx || remoteCanSync != currentSession.canSync) {
                        viewModelScope.launch(Dispatchers.Main) { 
                            repository.prefs.updatePermissions(remotePerms)
                            repository.prefs.updateExpiryDate(formattedExpiry)
                            
                            // Correctly update UserSession and Prefs for autoGpx and canSync
                            val prefs = getApplication<Application>().getSharedPreferences("baoverung_prefs", Context.MODE_PRIVATE)
                            prefs.edit()
                                .putBoolean("user_auto_gpx", remoteAutoGpx)
                                .putBoolean("user_can_sync", remoteCanSync)
                                .apply()

                            _userSession.value = currentSession.copy(
                                permissions = remotePerms, 
                                expiryDate = formattedExpiry,
                                autoGpx = remoteAutoGpx,
                                canSync = remoteCanSync
                            )
                            android.widget.Toast.makeText(getApplication(), "Cập nhật cấu hình từ máy chủ.", android.widget.Toast.LENGTH_SHORT).show()
                            
                            if (remoteAutoGpx && !currentSession.autoGpx && !_isTrackingGpx.value) {
                                startGpxTracking()
                            }
                        }
                    }
                }
                if (!isActive) { viewModelScope.launch(Dispatchers.Main) { logout(); android.widget.Toast.makeText(getApplication(), "Tài khoản đã bị khóa.", android.widget.Toast.LENGTH_LONG).show() }; return }
                val androidId = android.provider.Settings.Secure.getString(getApplication<Application>().contentResolver, android.provider.Settings.Secure.ANDROID_ID) ?: ""
                if (boundId.isNotEmpty() && androidId.isNotEmpty() && boundId != androidId) { viewModelScope.launch(Dispatchers.Main) { logout(); android.widget.Toast.makeText(getApplication(), "Tài khoản đã kích hoạt trên thiết bị khác.", android.widget.Toast.LENGTH_LONG).show() }; return }
                if (expiryTs > 0 && System.currentTimeMillis() > expiryTs) {
                    viewModelScope.launch(Dispatchers.Main) { logout(); android.widget.Toast.makeText(getApplication(), "Hết hạn sử dụng.", android.widget.Toast.LENGTH_LONG).show() }
                }
            }
            override fun onCancelled(error: DatabaseError) { Log.e("MainViewModel", "Key monitoring cancelled: ${error.message}") }
        }
        ref.addValueEventListener(activeKeyMonitoringListener!!)
    }

    private fun stopKeyMonitoring() { currentMonitoredKey?.let { key -> activeKeyMonitoringListener?.let { listener -> FirebaseDatabase.getInstance().reference.child("ActivationKeys").child(key).removeEventListener(listener) } }; activeKeyMonitoringListener = null; currentMonitoredKey = null }
    override fun onCleared() { super.onCleared(); sensorManager.unregisterListener(this); stopKeyMonitoring(); try { if (isBound) { getApplication<Application>().unbindService(serviceConnection); isBound = false } } catch (e: Exception) {} }
}
