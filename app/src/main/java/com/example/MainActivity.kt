package com.baoverung.app

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.install.model.UpdateAvailability
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.navigation.NavGraph.Companion.findStartDestination
import com.baoverung.app.data.model.GpsPoint
import com.baoverung.app.ui.MainViewModel
import com.baoverung.app.util.WatermarkHelper.WatermarkSettings
import com.baoverung.app.ui.camera.CameraCaptureScreen
import com.baoverung.app.ui.auth.LoginScreen
import com.baoverung.app.ui.converter.CoordinateConverterScreen
import com.baoverung.app.ui.gis_layers.GisLayersScreen
import com.baoverung.app.ui.map.MapScreen
import com.baoverung.app.ui.map.MapUiSettings
import com.baoverung.app.ui.patrol.PatrolLogFormScreen
import com.baoverung.app.ui.patrol.DailyJournalFormScreen
import com.baoverung.app.ui.patrol.FloraFaunaFormScreen
import com.baoverung.app.ui.patrol.NaturalImpactFormScreen
import com.baoverung.app.ui.settings.SettingsScreen
import com.baoverung.app.ui.theme.MyApplicationTheme
import com.baoverung.app.ui.waypoints.AddWaypointDialog
import com.baoverung.app.ui.waypoints.WaypointsAndTracksScreen
import com.baoverung.app.util.WordExportHelper
import com.baoverung.app.gis.SpatialExportHelper
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter

class MainActivity : ComponentActivity() {

    companion object {
        init {
            try {
                System.loadLibrary("carto_mobile_sdk")
            } catch (t: Throwable) {
                android.util.Log.e("MainActivity", "Failed to load carto_mobile_sdk", t)
            }
        }
    }

    private val viewModel: MainViewModel by viewModels()

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true) {
            viewModel.startLocationUpdates()
        }
    }

    private lateinit var quickPhotoUri: android.net.Uri
    private val quickPhotoLauncher = registerForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        if (success) {
            val loc = viewModel.currentLocation.value
            viewModel.saveWaypoint(
                title = "Ảnh thực địa ${System.currentTimeMillis() % 1000}",
                desc = "Chụp nhanh từ bản đồ",
                lat = loc?.latitude ?: 11.9404,
                lon = loc?.longitude ?: 108.4378,
                shouldReport = true,
                photoPath = quickPhotoUri.toString(),
                context = this
            )
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.setSensorsActive(true)
        viewModel.startLocationUpdates()
    }

    override fun onPause() {
        super.onPause()
        viewModel.setSensorsActive(false)
    }

    override fun onLowMemory() {
        super.onLowMemory()
        viewModel.repository.clearCaches()
        System.gc()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        
        try { com.baoverung.app.gis.CoordinateSystemConverter.initialize(this) } catch (e: Throwable) { android.util.Log.w("MainActivity", "Notice init CoordinateSystemConverter: ${e.message}") }
        try { com.baoverung.app.repository.ForestClassificationRepository.initialize(this) } catch (e: Throwable) { android.util.Log.w("MainActivity", "Notice init ForestClassificationRepository: ${e.message}") }
        try { com.baoverung.app.gis.GeoidHeightCorrector.initialize(this) } catch (e: Throwable) { android.util.Log.w("MainActivity", "Notice init GeoidHeightCorrector: ${e.message}") }
        try { com.baoverung.app.gis.NativeGdalParser.initGdalData(this) } catch (e: Throwable) { android.util.Log.w("MainActivity", "Notice init NativeGdalParser: ${e.message}") }
        try { com.baoverung.app.gis.PatternStyleManager.initialize(this) } catch (e: Throwable) { android.util.Log.w("MainActivity", "Notice init PatternStyleManager: ${e.message}") }

        val quickPhotoFile = java.io.File(cacheDir, "quick_photo.jpg")
        quickPhotoUri = androidx.core.content.FileProvider.getUriForFile(
            this,
            "$packageName.fileprovider",
            quickPhotoFile
        )

        // requestRequiredPermissions() is now handled after Prominent In-app Disclosure Dialog
        
        com.baoverung.app.service.AutoGpxRestartReceiver.scheduleNextCheck(this)

        val userPrefs = com.baoverung.app.data.local.UserPreferencesManager(this)
        if (userPrefs.isGoogleDriveConnected && userPrefs.isAutoDriveSyncEnabled) {
            com.baoverung.app.service.GoogleDriveSyncWorker.schedulePeriodicSync(this)
            viewModel.checkDriveSyncReminder(this)
        }

        androidx.camera.lifecycle.ProcessCameraProvider.getInstance(this)

        if (intent?.getBooleanExtra(com.baoverung.app.service.GpxTrackingService.EXTRA_OPEN_TRACKLOG_DIALOG, false) == true) {
            viewModel.setShowTracklogControlDialog(true)
        }

        lifecycle.addObserver(androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP) {
                lifecycleScope.launch(Dispatchers.IO) {
                    com.baoverung.app.data.local.AppDatabase.backupToPublicStorage(applicationContext)
                }
            } else if (event == androidx.lifecycle.Lifecycle.Event.ON_DESTROY) {
                if (viewModel.isTrackingGpx.value) {
                    viewModel.stopAndSaveGpxTracking("Tracklog tuần tra", this)
                }
            }
        })

        setContent {
            MyApplicationTheme {
                val navController = rememberNavController()

                var showVideoSplash by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(true) }
                var showPlayUpdateDialog by remember { mutableStateOf(false) }

                LaunchedEffect(Unit) {
                    if (hasMissingPermissions()) {
                        requestRequiredPermissions()
                    }
                    try {
                        val appUpdateManager = AppUpdateManagerFactory.create(this@MainActivity)
                        appUpdateManager.appUpdateInfo
                            .addOnSuccessListener { appUpdateInfo ->
                                if (appUpdateInfo.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE) {
                                    showPlayUpdateDialog = true
                                }
                            }
                    } catch (_: Throwable) {
                    }
                }

                val userSession by viewModel.userSession.collectAsStateWithLifecycle()
                val gisRefreshVersion by viewModel.gisRefreshVersion.collectAsStateWithLifecycle()
                val currentLocation by viewModel.currentLocation.collectAsStateWithLifecycle()
                val compassAzimuth by viewModel.compassAzimuth.collectAsStateWithLifecycle()
                val satellitesCount by viewModel.satellitesCount.collectAsStateWithLifecycle()
                val satellitesVisible by viewModel.satellitesVisible.collectAsStateWithLifecycle()
                val satelliteDetails by viewModel.satelliteDetails.collectAsStateWithLifecycle()
                val accelerometerValues by viewModel.accelerometerValues.collectAsStateWithLifecycle()
                val gravityValues by viewModel.gravityValues.collectAsStateWithLifecycle()

                val measurementMode by viewModel.measurementMode.collectAsStateWithLifecycle()
                val measurementPoints by viewModel.measurementPoints.collectAsStateWithLifecycle()
                val targetNavPoint by viewModel.targetNavPoint.collectAsStateWithLifecycle()

                val waypoints by viewModel.waypoints.collectAsStateWithLifecycle()
                val trackLogsUi by viewModel.trackLogsUi.collectAsStateWithLifecycle()
                val patrolLogs by viewModel.patrolLogs.collectAsStateWithLifecycle()
                val floraFaunaLogs by viewModel.floraFaunaLogs.collectAsStateWithLifecycle()
                val naturalImpactLogs by viewModel.naturalImpactLogs.collectAsStateWithLifecycle()
                val polygonsUi by viewModel.polygonsUi.collectAsStateWithLifecycle()
                val trackLogs by viewModel.trackLogs.collectAsStateWithLifecycle()
                val polygons by viewModel.polygons.collectAsStateWithLifecycle()
                val dailyJournals by viewModel.dailyJournals.collectAsStateWithLifecycle()
                val emailQueue by viewModel.emailQueue.collectAsStateWithLifecycle()
                val gisLayers by viewModel.gisLayers.collectAsStateWithLifecycle()
                val gisFeaturesMap by viewModel.gisFeaturesMap.collectAsStateWithLifecycle()
                val gisStreamingProgress by viewModel.gisStreamingProgress.collectAsStateWithLifecycle()
                val mbtilesReaders by viewModel.mbtilesReaders.collectAsStateWithLifecycle()
                val selectedMapSource by viewModel.selectedMapSource.collectAsStateWithLifecycle()
                val focusRequest by viewModel.mapFocusRequest.collectAsState(initial = null)

                val isTrackingGpx by viewModel.isTrackingGpx.collectAsStateWithLifecycle()
                val isTrackPaused by viewModel.isTrackPaused.collectAsStateWithLifecycle()
                val showTracklogControlDialog by viewModel.showTracklogControlDialog.collectAsStateWithLifecycle()
                val trackedPoints by viewModel.trackedPoints.collectAsStateWithLifecycle()
                val previewTrackPoints by viewModel.previewTrackPoints.collectAsStateWithLifecycle()

                val hiddenWaypointIds by viewModel.hiddenWaypointIds.collectAsStateWithLifecycle()
                val hiddenTrackLogIds by viewModel.hiddenTrackLogIds.collectAsStateWithLifecycle()
                val hiddenPatrolLogIds by viewModel.hiddenPatrolLogIds.collectAsStateWithLifecycle()
                val hiddenFloraFaunaIds by viewModel.hiddenFloraFaunaIds.collectAsStateWithLifecycle()
                val hiddenNaturalImpactIds by viewModel.hiddenNaturalImpactIds.collectAsStateWithLifecycle()
                val hiddenPolygonIds by viewModel.hiddenPolygonIds.collectAsStateWithLifecycle()

                val vn2000CM by viewModel.vn2000CentralMeridian.collectAsStateWithLifecycle()
                val vn2000Zone by viewModel.vn2000ZoneDegrees.collectAsStateWithLifecycle()
                val vn2000Prov by viewModel.vn2000ProvinceName.collectAsStateWithLifecycle()
                val activeCoordSystem by viewModel.activeCoordinateSystem.collectAsStateWithLifecycle()
                val activeSystemName = remember(activeCoordSystem, vn2000CM, vn2000Zone, vn2000Prov) {
                    com.baoverung.app.gis.CoordinateSystemConverter.getActiveSystem(activeCoordSystem, vn2000CM, vn2000Zone, vn2000Prov).name
                }
                val syncStatus by viewModel.syncStatus.collectAsStateWithLifecycle()
                val uiSettings by viewModel.uiSettings.collectAsStateWithLifecycle()
                val keepScreenOn by viewModel.keepScreenOn.collectAsStateWithLifecycle()

                LaunchedEffect(keepScreenOn) {
                    if (keepScreenOn) {
                        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    } else {
                        window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }

                var showAddWaypointDialog by remember { mutableStateOf(false) }
                var pickedWaypointLocation by remember { mutableStateOf<GpsPoint?>(null) }

                val navBackStackEntry by navController.currentBackStackEntryAsState()
                val currentRoute = navBackStackEntry?.destination?.route ?: "login"

                LaunchedEffect(currentRoute) {
                    viewModel.setSensorsActive(currentRoute == "map" || currentRoute == "camera_capture")
                }

                LaunchedEffect(showTracklogControlDialog, currentRoute, userSession.isLoggedIn) {
                    if (showTracklogControlDialog && userSession.isLoggedIn && currentRoute != "map") {
                        val popped = navController.popBackStack("map", inclusive = false)
                        if (!popped) {
                            navController.navigate("map") {
                                launchSingleTop = true
                            }
                        }
                    }
                }

                LaunchedEffect(userSession.isLoggedIn, userSession.autoGpx) {
                    if (userSession.isLoggedIn && !userSession.isOfflineMode && userSession.autoGpx) {
                        viewModel.startGpxTracking(this@MainActivity)
                    }
                }

                LaunchedEffect(viewModel.importState.collectAsStateWithLifecycle().value.isSuccess) {
                    val state = viewModel.importState.value
                    val imported = state.newlyImportedLayer
                    if (state.isSuccess && imported != null) {
                        navController.navigate("map") {
                            popUpTo("map") { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                }

                var centerLat by remember { mutableStateOf(viewModel.repository.prefs.lastMapLat) }
                var centerLon by remember { mutableStateOf(viewModel.repository.prefs.lastMapLon) }
                var zoomLevel by remember { mutableStateOf(viewModel.repository.prefs.lastMapZoom) }

                LaunchedEffect(focusRequest) {
                    focusRequest?.let { req ->
                        centerLat = req.lat
                        centerLon = req.lon
                        zoomLevel = req.zoom
                    }
                }

                var showKeyPromptDialog by remember { mutableStateOf(false) }
                var keyPromptHint by remember { mutableStateOf<String?>(null) }
                var hasShownStartupKeyPrompt by remember { mutableStateOf(false) }

                LaunchedEffect(showVideoSplash, userSession.registrationKey, userSession.isOfflineMode) {
                    if (!showVideoSplash && !hasShownStartupKeyPrompt && !userSession.isActivated()) {
                        hasShownStartupKeyPrompt = true
                        keyPromptHint = "Nhập mã Key để mở khóa đầy đủ, hoặc bấm Hủy để dùng Chế độ cơ bản."
                        showKeyPromptDialog = true
                    }
                }

                fun requireActivation(hint: String, onUnlocked: () -> Unit) {
                    if (userSession.isActivated()) {
                        onUnlocked()
                    } else {
                        keyPromptHint = hint
                        showKeyPromptDialog = true
                    }
                }

                if (showVideoSplash) {
                    com.baoverung.app.ui.splash.VideoSplashScreen(
                        onFinished = { showVideoSplash = false }
                    )
                } else {
                    Scaffold(
                        modifier = Modifier.fillMaxSize(),
                        contentWindowInsets = WindowInsets.safeDrawing,
                    bottomBar = {
                        if (currentRoute != "patrol_form" && (currentRoute != "login" || userSession.isLoggedIn) && currentRoute != "camera_capture") {
                            NavigationBar(
                                modifier = Modifier.testTag("bottom_nav_bar"),
                                containerColor = Color(0xFF0F172A),
                                contentColor = Color.White,
                                tonalElevation = 0.dp
                            ) {
                                NavigationBarItem(
                                    selected = currentRoute == "map",
                                    onClick = { 
                                        navController.navigate("map") { 
                                            popUpTo(navController.graph.findStartDestination().id) {
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                            restoreState = true
                                        } 
                                    },
                                    icon = { Icon(Icons.Default.Map, contentDescription = "Bản đồ") },
                                    label = { Text("BẢN ĐỒ", fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = Color(0xFF34D399),
                                        selectedTextColor = Color(0xFF34D399),
                                        unselectedIconColor = Color(0xFF94A3B8),
                                        unselectedTextColor = Color(0xFF94A3B8),
                                        indicatorColor = Color(0x2E10B981)
                                    )
                                )
                                NavigationBarItem(
                                    selected = currentRoute == "gis_layers",
                                    onClick = { 
                                        navController.navigate("gis_layers") {
                                            popUpTo(navController.graph.findStartDestination().id) {
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                            restoreState = true
                                        } 
                                    },
                                    icon = { Icon(Icons.Default.Layers, contentDescription = "Lớp GIS") },
                                    label = { Text("LỚP GIS", fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = Color(0xFF34D399),
                                        selectedTextColor = Color(0xFF34D399),
                                        unselectedIconColor = Color(0xFF94A3B8),
                                        unselectedTextColor = Color(0xFF94A3B8),
                                        indicatorColor = Color(0x2E10B981)
                                    )
                                )
                                if (true) {
                                    NavigationBarItem(
                                        selected = currentRoute == "waypoints_data",
                                        onClick = { 
                                            navController.navigate("waypoints_data") {
                                                popUpTo(navController.graph.findStartDestination().id) {
                                                    saveState = true
                                                }
                                                launchSingleTop = true
                                                restoreState = true
                                            } 
                                        },
                                        icon = { Icon(Icons.Default.FolderSpecial, contentDescription = "Dữ liệu") },
                                        label = { Text("DỮ LIỆU", fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = MaterialTheme.colorScheme.primary,
                                            selectedTextColor = MaterialTheme.colorScheme.primary,
                                            indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                        )
                                    )
                                }
                                NavigationBarItem(
                                    selected = currentRoute == "login",
                                    onClick = { 
                                        navController.navigate("login") {
                                            popUpTo(navController.graph.findStartDestination().id) {
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                            restoreState = true
                                        } 
                                    },
                                    icon = { Icon(Icons.Default.AccountCircle, contentDescription = "Hồ sơ") },
                                    label = { Text("HỒ SƠ", fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = Color(0xFF34D399),
                                        selectedTextColor = Color(0xFF34D399),
                                        unselectedIconColor = Color(0xFF94A3B8),
                                        unselectedTextColor = Color(0xFF94A3B8),
                                        indicatorColor = Color(0x2E10B981)
                                    )
                                )
                            }
                        }
                    }
                ) { innerPadding ->
                    val isMapRoute = currentRoute == "map"
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .consumeWindowInsets(innerPadding)
                    ) {
                        if (userSession.isLoggedIn) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .zIndex(if (isMapRoute) 1f else 0f)
                                    .graphicsLayer {
                                        alpha = if (isMapRoute) 1f else 0f
                                        translationX = if (isMapRoute) 0f else 99999f
                                    }
                            ) {
                            MapScreen(
                                isMapVisible = isMapRoute,
                                centerLat = centerLat,
                                centerLon = centerLon,
                                zoomLevel = zoomLevel,
                                onMapChange = { lat, lon, zoom ->
                                    centerLat = lat
                                    centerLon = lon
                                    zoomLevel = zoom
                                    viewModel.updateMapState(lat, lon, zoom)
                                },
                                onUpdateMapBounds = { minLat, maxLat, minLon, maxLon ->
                                    viewModel.updateMapBounds(minLat, maxLat, minLon, maxLon)
                                },
                                currentLocation = currentLocation,
                                compassAzimuth = compassAzimuth,
                                satellitesCount = satellitesCount,
                                satellitesVisible = satellitesVisible,
                                satelliteDetails = satelliteDetails,
                                accelerometerValues = accelerometerValues,
                                gravityValues = gravityValues,
                                measurementMode = measurementMode,
                                measurementPoints = measurementPoints,
                                targetNavPoint = targetNavPoint,
                                gisLayers = gisLayers,
                                gisFeaturesMap = gisFeaturesMap,
                                gisRefreshVersion = gisRefreshVersion,
                                gisStreamingProgress = gisStreamingProgress,
                                onUpdateGisStreamingProgress = { viewModel.updateGisStreamingProgress(it) },
                                mbtilesReaders = mbtilesReaders,
                                waypoints = waypoints,
                                trackLogs = trackLogsUi,
                                patrolLogs = patrolLogs,
                                floraFaunaLogs = floraFaunaLogs,
                                naturalImpactLogs = naturalImpactLogs,
                                polygons = polygonsUi,
                                hiddenWaypointIds = hiddenWaypointIds,
                                hiddenTrackLogIds = hiddenTrackLogIds,
                                hiddenPatrolLogIds = hiddenPatrolLogIds,
                                hiddenFloraFaunaIds = hiddenFloraFaunaIds,
                                hiddenNaturalImpactIds = hiddenNaturalImpactIds,
                                hiddenPolygonIds = hiddenPolygonIds,
                                isTrackingGpx = isTrackingGpx,
                                isTrackPaused = isTrackPaused,
                                showTracklogControlDialog = showTracklogControlDialog,
                                onOpenTracklogDialog = { viewModel.setShowTracklogControlDialog(true) },
                                onDismissTracklogDialog = { viewModel.setShowTracklogControlDialog(false) },
                                onPauseTracklog = { viewModel.pauseGpxTracking() },
                                onResumeTracklog = { viewModel.resumeGpxTracking() },
                                onSaveTracklog = { title -> viewModel.stopAndSaveGpxTracking(title, this@MainActivity) },
                                onCancelTracklog = { viewModel.cancelGpxTracking(this@MainActivity) },
                                trackedPoints = trackedPoints,
                                previewTrackPoints = previewTrackPoints,
                                onClearPreviewTrack = { viewModel.clearPreviewTrackLog() },
                                selectedMapSource = selectedMapSource,
                                onSelectMapSource = { src ->
                                    viewModel.repository.prefs.selectedMapSource = src
                                    viewModel.selectedMapSource.value = src
                                },
                                onSetMeasurementMode = { mode -> viewModel.setMeasurementMode(mode) },
                                onAddMeasurementPoint = { pt -> viewModel.addMeasurementPoint(pt) },
                                onUndoMeasurementPoint = { viewModel.undoMeasurementPoint() },
                                onDeleteMeasurementPoint = { idx -> viewModel.deleteMeasurementPoint(idx) },
                                onUpdateMeasurementPoint = { idx, pt -> viewModel.updateMeasurementPoint(idx, pt) },
                                onNavigateToPoint = { pt -> viewModel.setTargetNavPoint(pt) },
                                onClearMeasurement = { viewModel.clearMeasurementPoints() },
                                onToggleGpxTracking = {
                                    if (isTrackingGpx) {
                                        viewModel.setShowTracklogControlDialog(true)
                                    } else {
                                        if (userSession.permissions == "VIEW_ONLY") {
                                            android.widget.Toast.makeText(this@MainActivity, "Bạn không có quyền ghi Tracklog (Chỉ xem).", android.widget.Toast.LENGTH_LONG).show()
                                        } else {
                                            viewModel.startGpxTracking(this@MainActivity)
                                        }
                                    }
                                },
                                onOpenAddWaypoint = { 
                                    if (userSession.permissions == "VIEW_ONLY") {
                                        android.widget.Toast.makeText(this@MainActivity, "Bạn không có quyền thêm điểm (Chỉ xem).", android.widget.Toast.LENGTH_LONG).show()
                                    } else {
                                        pickedWaypointLocation = null
                                        showAddWaypointDialog = true 
                                    }
                                },
                                onLongPressCreateWaypoint = { lat, lon ->
                                    if (userSession.permissions == "VIEW_ONLY") {
                                        android.widget.Toast.makeText(this@MainActivity, "Bạn không có quyền thêm điểm (Chỉ xem).", android.widget.Toast.LENGTH_LONG).show()
                                    } else {
                                        pickedWaypointLocation = GpsPoint(latitude = lat, longitude = lon)
                                        showAddWaypointDialog = true
                                    }
                                },
                                onSaveWaypointDirect = { title, lat, lon, _ ->
                                    if (userSession.permissions == "VIEW_ONLY") {
                                        android.widget.Toast.makeText(this@MainActivity, "Bạn không có quyền thêm điểm (Chỉ xem).", android.widget.Toast.LENGTH_LONG).show()
                                    } else {
                                        viewModel.saveWaypoint(title, "Tạo từ bản đồ 3D", lat, lon, false, null, this@MainActivity)
                                    }
                                },
                                onOpenPatrolForm = { 
                                    requireActivation("Chức năng Nhật ký sự vụ yêu cầu kích hoạt mã Key.") {
                                        if (userSession.permissions == "VIEW_ONLY") {
                                            android.widget.Toast.makeText(this@MainActivity, "Bạn không có quyền tạo nhật ký (Chỉ xem).", android.widget.Toast.LENGTH_LONG).show()
                                        } else {
                                            navController.navigate("patrol_form") 
                                        }
                                    }
                                },
                                onOpenFloraFaunaForm = {
                                    requireActivation("Chức năng Nhật ký Động thực vật yêu cầu kích hoạt mã Key.") {
                                        if (userSession.permissions == "VIEW_ONLY") {
                                            android.widget.Toast.makeText(this@MainActivity, "Bạn không có quyền tạo nhật ký (Chỉ xem).", android.widget.Toast.LENGTH_LONG).show()
                                        } else {
                                            navController.navigate("flora_fauna_form")
                                        }
                                    }
                                },
                                onOpenNaturalImpactForm = {
                                    requireActivation("Chức năng Nhật ký Tác động tự nhiên yêu cầu kích hoạt mã Key.") {
                                        if (userSession.permissions == "VIEW_ONLY") {
                                            android.widget.Toast.makeText(this@MainActivity, "Bạn không có quyền tạo nhật ký (Chỉ xem).", android.widget.Toast.LENGTH_LONG).show()
                                        } else {
                                            navController.navigate("natural_impact_form")
                                        }
                                    }
                                },
                                onOpenDailyJournalForm = { 
                                    requireActivation("Chức năng Nhật ký ngày yêu cầu kích hoạt mã Key.") {
                                        if (userSession.permissions == "VIEW_ONLY") {
                                            android.widget.Toast.makeText(this@MainActivity, "Bạn không có quyền tạo nhật ký (Chỉ xem).", android.widget.Toast.LENGTH_LONG).show()
                                        } else {
                                            navController.navigate("daily_journal") 
                                        }
                                    }
                                },
                                onOpenGisLayers = { navController.navigate("gis_layers") },
                                onUpdatePolygonPoints = { id, pts -> viewModel.updatePolygonPoints(id, pts) },
                                onUpdateTrackPoints = { id, pts -> viewModel.updateTrackPoints(id, pts) },
                                onSaveManualPolygonFromGis = { title, desc, pts -> viewModel.saveManualPolygonFromGis(title, desc, pts) },
                                onSaveManualTrackFromGis = { title, pts -> viewModel.saveManualTrackFromGis(title, pts) },
                                onUpdatePolygonTitle = { id, t -> viewModel.updatePolygonTitle(id, t) },
                                onUpdateTrackTitle = { id, t -> viewModel.updateTrackLogTitle(id, t) },
                                onUpdateWaypointLocation = { id, lat, lon -> viewModel.updateWaypointLocation(id, lat, lon) },
                                onDeleteWaypoint = { id -> viewModel.deleteWaypoint(id) },
                                onDeleteTrackLog = { id -> viewModel.deleteTrackLog(id) },
                                onDeletePolygon = { id -> viewModel.deletePolygon(id) },
                                onDeletePatrolLog = { id -> viewModel.deletePatrolLog(id) },
                                onDeleteFloraFaunaLog = { id -> viewModel.deleteFloraFaunaLog(id) },
                                onDeleteNaturalImpactLog = { id -> viewModel.deleteNaturalImpactLog(id) },
                                onUpdateWaypointStyle = { id, iconType, color -> viewModel.updateWaypointStyle(id, iconType, color) },
                                onUpdatePatrolLogStyle = { id, iconType, color -> viewModel.updatePatrolLogStyle(id, iconType, color) },
                                onUpdateFloraFaunaStyle = { id, iconType, color -> viewModel.updateFloraFaunaStyle(id, iconType, color) },
                                onUpdateNaturalImpactStyle = { id, iconType, color -> viewModel.updateNaturalImpactStyle(id, iconType, color) },
                                onDeleteGisFeature = { layerId, featureId -> viewModel.deleteGisFeature(layerId, featureId) },
                                onMapExtractPdfGenerated = { file, data -> viewModel.onMapExtractPdfGenerated(file, data, this@MainActivity) },
                                exportDirectory = viewModel.getExportDirectory(),
                                onOpenCoordConverter = { navController.navigate("coord_converter") },
                                onOpenMapSettings = { navController.navigate("settings?mode=MAP") },
                                onCapturePhoto = {
                                    if (userSession.permissions == "VIEW_ONLY") {
                                        android.widget.Toast.makeText(this@MainActivity, "Bạn không có quyền chụp ảnh (Chỉ xem).", android.widget.Toast.LENGTH_LONG).show()
                                    } else {
                                        navController.navigate("camera_capture")
                                    }
                                },
                                onSaveManualTrack = { title -> viewModel.saveManualTrack(title, this@MainActivity) },
                                onPreviewTrackLog = { trk -> viewModel.setPreviewTrackLogUi(trk) },
                                onParseTrackPoints = { json -> viewModel.repository.parseTrackPoints(json) },
                                onSetAllWaypointsVisible = { viewModel.setAllWaypointsVisible(it) },
                                onSetAllTrackLogsVisible = { viewModel.setAllTrackLogsVisible(it) },
                                onSetAllPolygonsVisible = { viewModel.setAllPolygonsVisible(it) },
                                onSetAllGisLayersVisible = { viewModel.setAllGisLayersVisible(it) },
                                onToggleGisLayer = { viewModel.toggleGisLayer(it) },
                                onDownloadArea = { pts, minZ, maxZ, src ->
                                    viewModel.downloadMapArea(pts, minZ, maxZ, src)
                                    navController.navigate("gis_layers")
                                },
                                onCancelDownload = { viewModel.cancelDownloadMap() },
                                importState = viewModel.importState.collectAsStateWithLifecycle().value,
                                userSession = userSession,
                                isActivated = userSession.isActivated(),
                                onRequireActivation = { hint ->
                                    keyPromptHint = hint
                                    showKeyPromptDialog = true
                                },
                                provinceName = vn2000Prov,
                                centralMeridian = vn2000CM,
                                zoneDegrees = vn2000Zone,
                                activeCoordinateSystem = activeCoordSystem,
                                focusRequest = focusRequest,
                                externalSelectRequest = viewModel.externalSelectRequest.collectAsStateWithLifecycle().value,
                                onConsumeExternalSelectRequest = { viewModel.clearExternalSelectRequest() },
                                syncStatus = syncStatus,
                                uiSettings = uiSettings,
                                modifier = Modifier.fillMaxSize()
                            )

                            if (showAddWaypointDialog) {
                                val activeCoordSysId by viewModel.activeCoordinateSystem.collectAsStateWithLifecycle()
                                val provinceName by viewModel.vn2000ProvinceName.collectAsStateWithLifecycle()

                                AddWaypointDialog(
                                    currentLocation = currentLocation,
                                    mapCenterLocation = GpsPoint(centerLat, centerLon),
                                    centralMeridian = vn2000CM,
                                    zoneDegrees = vn2000Zone,
                                    activeCoordSystemId = activeCoordSysId,
                                    provinceName = provinceName,
                                    initialPickedLocation = pickedWaypointLocation,
                                    onSaveWaypoint = { title, desc, lat, lon, report ->
                                        viewModel.saveWaypoint(title, desc, lat, lon, report, null, this@MainActivity)
                                    },
                                    onDismiss = {
                                        showAddWaypointDialog = false
                                        pickedWaypointLocation = null
                                    }
                                )
                            }
                        }

                            }
                        }
                        NavHost(
                            navController = navController,
                            startDestination = "map",
                            modifier = Modifier
                                .fillMaxSize()
                                .zIndex(if (isMapRoute) 0f else 1f)
                        ) {
                            composable("map") {
                                // MapScreen is held permanently in parent Box to prevent destruction on tab switches
                                Spacer(modifier = Modifier.fillMaxSize())
                            }

                            composable("login") {
                            LoginScreen(
                                currentSession = userSession,
                                emailQueueSize = emailQueue.size,
                                onSendPendingEmails = {
                                    requireActivation("Gửi báo cáo Gmail yêu cầu kích hoạt mã Key.") {
                                        viewModel.sendPendingEmails(this@MainActivity)
                                    }
                                },
                                onActivateKey = { key, onDone ->
                                    viewModel.activateWithKey(key) { res ->
                                        onDone(res.isValid, res.message)
                                    }
                                },
                                onUpdateProfile = { name, email, phone, unit, dept, onDone ->
                                    viewModel.updateUserProfile(name, email, phone, unit, dept, onDone)
                                },
                                onLogin = { email, name, phone, unit, dept, key, expiry, perms, autoGpx, canSync ->
                                    viewModel.login(email, name, phone, unit, dept, key, expiry, perms, autoGpx, canSync)
                                    navController.navigate("map") { popUpTo("login") { inclusive = true } }
                                },
                                onForceSync = {
                                    requireActivation("Đồng bộ Google Drive / Cloud yêu cầu kích hoạt mã Key.") {
                                        viewModel.forceSyncNow(this@MainActivity)
                                    }
                                },
                                onResetSync = {
                                    requireActivation("Đặt lại đồng bộ yêu cầu kích hoạt mã Key.") {
                                        viewModel.forceResetSyncStatus(this@MainActivity)
                                    }
                                },
                                onContinueOffline = {
                                    viewModel.continueAsOfflineGuest()
                                    navController.navigate("map") { popUpTo("login") { inclusive = true } }
                                },
                                onLogout = { viewModel.logout() }
                            )
                        }

                        composable("patrol_form?logId={logId}") { backStackEntry ->
                            val logId = backStackEntry.arguments?.getString("logId")?.toLongOrNull()
                            val activeCoordSysId by viewModel.activeCoordinateSystem.collectAsStateWithLifecycle()
                            val provinceName by viewModel.vn2000ProvinceName.collectAsStateWithLifecycle()
                            val defaultLeader by viewModel.defaultIncidentLeader.collectAsStateWithLifecycle()
                            val defaultField by viewModel.defaultIncidentField.collectAsStateWithLifecycle()

                            PatrolLogFormScreen(
                                navController = navController,
                                currentLocation = currentLocation,
                                userEmail = userSession.email,
                                userName = userSession.displayName,
                                centralMeridian = vn2000CM,
                                zoneDegrees = vn2000Zone,
                                activeCoordSystemId = activeCoordSysId,
                                provinceName = provinceName,
                                editLogId = logId,
                                defaultLeader = defaultLeader,
                                defaultField = defaultField,
                                onSubmitPatrolLog = { type, leader, vTime, vLoc, violator, idCard, address, phone, tools, related, action, recordings, notes, photos, field, report, lId, settings, extractPdfs, prov, dist, comm, owner, comp, subComp, plt, forestCat, vol, legal, sigs ->
                                    viewModel.savePatrolLog(
                                        context = this@MainActivity,
                                        incidentType = type,
                                        leaderName = leader,
                                        violationTime = vTime,
                                        violationLocation = vLoc,
                                        violatorName = violator,
                                        violatorIdCard = idCard,
                                        violatorAddress = address,
                                        violatorPhone = phone,
                                        confiscatedTools = tools,
                                        relatedPersons = related,
                                        onSiteAction = action,
                                        onSiteRecordings = recordings,
                                        notes = notes,
                                        photoPaths = photos,
                                        violationField = field,
                                        shouldReport = report,
                                        logId = lId,
                                        watermarkSettings = settings,
                                        selectedExtractPdfPaths = extractPdfs,
                                        province = prov,
                                        district = dist,
                                        commune = comm,
                                        forestOwner = owner,
                                        compartment = comp,
                                        subCompartment = subComp,
                                        plot = plt,
                                        forestCategory = forestCat,
                                        confiscatedVolume = vol,
                                        legalBasis = legal,
                                        signatureTeamPath = sigs.teamPath,
                                        signatureViolatorPath = sigs.violatorPath,
                                        signatureCreatorPath = sigs.creatorPath
                                    )
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable("flora_fauna_form?logId={logId}") { backStackEntry ->
                            val logId = backStackEntry.arguments?.getString("logId")?.toLongOrNull()
                            FloraFaunaFormScreen(
                                navController = navController,
                                currentLocation = currentLocation,
                                userName = userSession.displayName,
                                activeCoordSystemId = activeCoordSystem,
                                provinceName = vn2000Prov,
                                editLogId = logId,
                                onSubmit = { vnName, sciName, protGroup, iucn, appearance, features, count, density, treeHeight, diameterDbh, habitat, temp, humidity, canopy, plants, specimens, comp, subComp, plt, forestCat, owner, notes, photos, lId, report, sigs, extractPdfs ->
                                    viewModel.saveFloraFaunaLog(
                                        context = this@MainActivity,
                                        appearance = appearance,
                                        features = features,
                                        count = count,
                                        habitat = habitat,
                                        temp = temp,
                                        humidity = humidity,
                                        canopy = canopy,
                                        surroundPlants = plants,
                                        specimens = specimens,
                                        photoPaths = photos,
                                        logId = lId,
                                        shouldReport = report,
                                        vietnameseName = vnName,
                                        scientificName = sciName,
                                        protectionGroup = protGroup,
                                        iucnStatus = iucn,
                                        treeHeight = treeHeight,
                                        diameterDbh = diameterDbh,
                                        density = density,
                                        compartment = comp,
                                        subCompartment = subComp,
                                        plot = plt,
                                        forestCategory = forestCat,
                                        forestOwner = owner,
                                        notes = notes,
                                        signatureReviewerPath = sigs.reviewerPath,
                                        signatureCreatorPath = sigs.creatorPath,
                                        selectedExtractPdfPaths = extractPdfs
                                    )
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable("natural_impact_form?logId={logId}") { backStackEntry ->
                            val logId = backStackEntry.arguments?.getString("logId")?.toLongOrNull()
                            NaturalImpactFormScreen(
                                navController = navController,
                                currentLocation = currentLocation,
                                userName = userSession.displayName,
                                activeCoordSystemId = activeCoordSystem,
                                provinceName = vn2000Prov,
                                editLogId = logId,
                                onSubmit = { impType, cause, otherCause, severity, area, areaHa, before, after, damage, dmgVol, time, comp, subComp, plt, forestCat, owner, remProp, notes, photos, lId, report, sigs, extractPdfs ->
                                    viewModel.saveNaturalImpactLog(
                                        context = this@MainActivity,
                                        cause = cause,
                                        otherCause = otherCause,
                                        area = area,
                                        before = before,
                                        after = after,
                                        damage = damage,
                                        time = time,
                                        photoPaths = photos,
                                        logId = lId,
                                        shouldReport = report,
                                        affectedAreaHa = areaHa,
                                        impactType = impType,
                                        fireSeverity = severity,
                                        damagedForestType = forestCat,
                                        compartment = comp,
                                        subCompartment = subComp,
                                        plot = plt,
                                        forestCategory = forestCat,
                                        forestOwner = owner,
                                        damageVolume = dmgVol,
                                        remediationProposal = remProp,
                                        notes = notes,
                                        signatureReviewerPath = sigs.reviewerPath,
                                        signatureCreatorPath = sigs.creatorPath,
                                        selectedExtractPdfPaths = extractPdfs
                                    )
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable("camera_capture") {
                            val activeCoordSysId by viewModel.activeCoordinateSystem.collectAsStateWithLifecycle()
                            val provinceName by viewModel.vn2000ProvinceName.collectAsStateWithLifecycle()
                            val wmSettings by viewModel.watermarkSettings.collectAsStateWithLifecycle()

                            CameraCaptureScreen(
                                currentLocation = currentLocation,
                                compassAzimuth = compassAzimuth,
                                userName = userSession.effectiveName(),
                                department = userSession.effectiveDepartment(),
                                unitName = userSession.effectiveUnit(),
                                centralMeridian = vn2000CM,
                                zoneDegrees = vn2000Zone,
                                activeCoordSystemId = activeCoordSysId,
                                provinceName = provinceName,
                                initialWatermarkSettings = wmSettings,
                                isActivated = userSession.isActivated(),
                                onRequireActivation = { hint ->
                                    keyPromptHint = hint
                                    showKeyPromptDialog = true
                                },
                                onSettingsChanged = { viewModel.updateWatermarkSettings(it) },
                                onPhotoCaptured = { uri, report, settings ->
                                    val fromRoute = navController.previousBackStackEntry?.destination?.route
                                    if (fromRoute?.startsWith("patrol_form") == true ||
                                        fromRoute?.startsWith("flora_fauna_form") == true ||
                                        fromRoute?.startsWith("natural_impact_form") == true
                                    ) {
                                        navController.previousBackStackEntry?.savedStateHandle?.set("captured_photo_uri", uri)
                                        navController.previousBackStackEntry?.savedStateHandle?.set("watermark_settings", settings)
                                        navController.popBackStack()
                                    } else {
                                        viewModel.saveWaypoint(
                                            title = "",
                                            desc = "Chụp từ Camera hiện trường",
                                            lat = currentLocation?.latitude ?: centerLat,
                                            lon = currentLocation?.longitude ?: centerLon,
                                            shouldReport = report,
                                            photoPath = uri,
                                            context = this@MainActivity,
                                            watermarkSettings = settings
                                        )
                                        navController.popBackStack()
                                    }
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable("gis_layers") {
                            val importState by viewModel.importState.collectAsStateWithLifecycle()
                            val driveDownloadState by viewModel.driveDownloadState.collectAsStateWithLifecycle()
                            
                            GisLayersScreen(
                                gisLayers = gisLayers,
                                isActivated = userSession.isActivated(),
                                onRequireActivation = { hint ->
                                    keyPromptHint = hint
                                    showKeyPromptDialog = true
                                },
                                driveDownloadState = driveDownloadState,
                                onFetchDriveGisFiles = { viewModel.fetchDriveGisFiles() },
                                onDownloadDriveGisFiles = { entries ->
                                    requireActivation("Chức năng tải bản đồ GIS trực tuyến yêu cầu kích hoạt mã Key.") {
                                        viewModel.downloadAndImportDriveGisFiles(this@MainActivity, entries)
                                    }
                                },
                                onCancelDriveDownload = { viewModel.cancelDriveGisDownload() },
                                onZoomToLayerById = { id ->
                                    viewModel.zoomToLayerById(id) {
                                        navController.navigate("map") {
                                            popUpTo("map") { inclusive = false }
                                            launchSingleTop = true
                                        }
                                    }
                                },
                                onToggleVisibility = { layer -> viewModel.toggleGisLayer(layer) },
                                onUpdateOpacity = { layer, opacity -> viewModel.updateGisLayerOpacity(layer, opacity) },
                                onMoveLayerUp = { layer -> viewModel.moveGisLayerUp(layer) },
                                onMoveLayerDown = { layer -> viewModel.moveGisLayerDown(layer) },
                                onEditLayerCoordSys = { id, cm, zd -> viewModel.updateGisLayerCoordSys(id, cm, zd) },
                                onZoomToLayer = { layer -> 
                                    viewModel.zoomToLayer(layer)
                                    navController.navigate("map") {
                                        popUpTo("map") { inclusive = false }
                                        launchSingleTop = true
                                    }
                                },
                                onFitToAll = {
                                    viewModel.fitToAllLayers {
                                        navController.navigate("map") {
                                            popUpTo("map") { inclusive = false }
                                            launchSingleTop = true
                                        }
                                    }
                                },
                                onUpdateName = { id, name -> viewModel.updateGisLayerName(id, name) },
                                onUpdateLabelColumn = { id, column -> viewModel.updateGisLayerLabelColumn(id, column) },
                                getLayerFieldNames = { layer -> viewModel.getLayerFieldNames(layer) },
                                getSampleAttributes = { layer -> viewModel.getSampleAttributesForLayer(layer) },
                                onAddGisLayer = { name, type, path, cm, zd, label -> viewModel.addGisLayer(name, type, path, cm, zd, this@MainActivity, label) },
                                onDeleteGisLayer = { id -> viewModel.deleteGisLayer(id) },
                                onDeleteAllGisLayers = { viewModel.deleteAllGisLayers() },
                                onImportGisLayer = { source -> viewModel.importGisLayerUnified(this@MainActivity, source) },
                                onFinalizeImport = { cm, zd, label -> viewModel.finalizeGisImport(cm, zd, label) },
                                onConfirmImportWithCoordSys = { cm, zd -> viewModel.confirmImportWithCoordSys(cm, zd) },
                                onCancelImport = { viewModel.cancelImport() },
                                onUpdateColors = { id, stroke, fill -> viewModel.updateGisLayerColors(id, stroke, fill) },
                                onUpdateStyle = { id, pCol, pSize, sCol, sWidth, sStyle, fCol, opacity, cMode, cCol ->
                                    viewModel.updateGisLayerStyle(id, pCol, pSize, sCol, sWidth, sStyle, fCol, opacity, cMode, cCol)
                                },
                                onSearchAttributes = { query -> viewModel.searchGisFeatures(query) },
                                onSelectFeatureFromSearch = { feat ->
                                    if (feat.points.isNotEmpty()) {
                                        viewModel.focusAndSelectGisFeature(feat)
                                    } else {
                                        viewModel.focusAndSelectGisFeatureById(feat.layerId, feat.id, feat.centroidLat, feat.centroidLon)
                                    }
                                    navController.navigate("map") {
                                        popUpTo("map") { inclusive = false }
                                        launchSingleTop = true
                                    }
                                },
                                onGetLayerAttributeTable = { layerId -> viewModel.getLayerAttributeTable(layerId) },
                                onNavigateToFeature = { lat, lon, title ->
                                    viewModel.startNavigationToTarget(lat, lon, title)
                                    navController.navigate("map") {
                                        popUpTo("map") { inclusive = false }
                                        launchSingleTop = true
                                    }
                                },
                                importState = importState,
                                onClearNewlyImportedLayer = { viewModel.clearNewlyImportedLayer() },
                                onBack = { if (navController.previousBackStackEntry != null) navController.popBackStack() else navController.navigate("map") }
                            )
                        }

                        composable("coord_converter") {
                            CoordinateConverterScreen(onBack = { navController.popBackStack() })
                        }

                        composable("daily_journal?journalId={journalId}") { backStackEntry ->
                            val journalId = backStackEntry.arguments?.getString("journalId")?.toLongOrNull()
                            DailyJournalFormScreen(
                                navController = navController,
                                userEmail = userSession.email,
                                userName = userSession.displayName,
                                editJournalId = journalId,
                                onSaveJournal = { journal ->
                                    viewModel.saveDailyJournal(journal, this@MainActivity)
                                },
                                onGetLinkedData = { date -> viewModel.getLinkedDataSummaryForDate(date) },
                                onGetJournalById = { id -> viewModel.getDailyJournalById(id) },
                                onGetAutoWeather = { viewModel.getAutoWeather() },
                                onExportWord = { journal ->
                                    try {
                                        val file = WordExportHelper.exportDailyJournalToWord(
                                            context = this@MainActivity,
                                            journal = journal,
                                            systemName = activeSystemName,
                                            officerName = userSession.displayName,
                                            unitName = userSession.unit,
                                            departmentName = userSession.department
                                        )
                                        if (file != null) {
                                            android.widget.Toast.makeText(this@MainActivity, "Đã lưu nhật ký vào thư mục Tài liệu/BaoVeRung", android.widget.Toast.LENGTH_LONG).show()
                                        }
                                    } catch (e: Throwable) {
                                        android.widget.Toast.makeText(this@MainActivity, "Lỗi xuất file Word nhật ký!", android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onSendGmail = { journal ->
                                    viewModel.sendDailyJournalViaGmail(this@MainActivity, journal)
                                },
                                onSaveAndReport = { journal ->
                                    viewModel.saveDailyJournal(journal, this@MainActivity, shouldReport = true)
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable("waypoints_data") {
                            var patrolForEmailDialog by remember { mutableStateOf<com.baoverung.app.data.local.entity.PatrolLogEntity?>(null) }

                            WaypointsAndTracksScreen(
                                waypoints = waypoints,
                                trackLogs = trackLogs,
                                patrolLogs = patrolLogs,
                                floraFaunaLogs = viewModel.floraFaunaLogs.collectAsStateWithLifecycle().value,
                                naturalImpactLogs = viewModel.naturalImpactLogs.collectAsStateWithLifecycle().value,
                                polygons = polygons,
                                dailyJournals = dailyJournals,
                                hiddenWaypointIds = hiddenWaypointIds,
                                hiddenTrackLogIds = hiddenTrackLogIds,
                                hiddenPatrolLogIds = hiddenPatrolLogIds,
                                hiddenFloraFaunaIds = hiddenFloraFaunaIds,
                                hiddenNaturalImpactIds = hiddenNaturalImpactIds,
                                hiddenPolygonIds = hiddenPolygonIds,
                                // Global Visibility States
                                showImagesGlobal = viewModel.showImagesGlobal.collectAsStateWithLifecycle().value,
                                showPointsGlobal = viewModel.showPointsGlobal.collectAsStateWithLifecycle().value,
                                showTracklogsGlobal = viewModel.showTracklogsGlobal.collectAsStateWithLifecycle().value,
                                showLinesGlobal = viewModel.showLinesGlobal.collectAsStateWithLifecycle().value,
                                showPolygonsGlobal = viewModel.showPolygonsGlobal.collectAsStateWithLifecycle().value,
                                showIncidentsGlobal = viewModel.showIncidentsGlobal.collectAsStateWithLifecycle().value,
                                showDailyJournalsGlobal = viewModel.showDailyJournalsGlobal.collectAsStateWithLifecycle().value,
                                showFloraFaunaGlobal = viewModel.showFloraFaunaGlobal.collectAsStateWithLifecycle().value,
                                showNaturalImpactGlobal = viewModel.showNaturalImpactGlobal.collectAsStateWithLifecycle().value,
                                showEditedDataGlobal = viewModel.showEditedDataGlobal.collectAsStateWithLifecycle().value,
                                onToggleWaypointVisibility = { id -> viewModel.toggleWaypointVisibility(id) },
                                onToggleTrackLogVisibility = { id -> viewModel.toggleTrackLogVisibility(id) },
                                onTogglePatrolLogVisibility = { id -> viewModel.togglePatrolLogVisibility(id) },
                                onToggleFloraFaunaVisibility = { id -> viewModel.toggleFloraFaunaVisibility(id) },
                                onToggleNaturalImpactVisibility = { id -> viewModel.toggleNaturalImpactVisibility(id) },
                                onTogglePolygonVisibility = { id -> viewModel.togglePolygonVisibility(id) },
                                onSetAllWaypointsVisible = { visible -> viewModel.setAllWaypointsVisible(visible) },
                                onSetAllTrackLogsVisible = { visible -> viewModel.setAllTrackLogsVisible(visible) },
                                onSetAllPatrolLogsVisible = { visible -> viewModel.setAllPatrolLogsVisible(visible) },
                                onSetAllFloraFaunaVisible = { visible -> viewModel.setAllFloraFaunaVisible(visible) },
                                onSetAllNaturalImpactVisible = { visible -> viewModel.setAllNaturalImpactVisible(visible) },
                                onUpdateWaypointColor = { id, color -> viewModel.updateWaypointColor(id, color) },
                                onUpdateTrackLogColor = { id, color -> viewModel.updateTrackLogColor(id, color) },
                                onUpdatePolygonColor = { id, color -> viewModel.updatePolygonColor(id, color) },
                                onUpdateWaypointTitle = { id, title -> viewModel.updateWaypointTitle(id, title) },
                                onUpdateTrackLogTitle = { id, title -> viewModel.updateTrackLogTitle(id, title) },
                                onUpdatePolygonTitle = { id, title -> viewModel.updatePolygonTitle(id, title) },
                                onUpdatePatrolLogColor = { id, color -> viewModel.updatePatrolLogColor(id, color) },
                                onUpdatePatrolLogTitle = { id, title -> viewModel.updatePatrolLogTitle(id, title) },
                                onUpdateDailyJournalColor = { id, color -> viewModel.updateDailyJournalColor(id, color) },
                                onUpdateFloraFaunaColor = { id, color -> viewModel.updateFloraFaunaColor(id, color) },
                                onUpdateNaturalImpactColor = { id, color -> viewModel.updateNaturalImpactColor(id, color) },
                                onDeleteWaypoint = { id -> viewModel.deleteWaypoint(id) },
                                onDeleteTrackLog = { id -> viewModel.deleteTrackLog(id) },
                                onDeletePatrolLog = { id -> viewModel.deletePatrolLog(id) },
                                onDeleteFloraFaunaLog = { id -> viewModel.deleteFloraFaunaLog(id) },
                                onDeleteNaturalImpactLog = { id -> viewModel.deleteNaturalImpactLog(id) },
                                onDeletePolygon = { id -> viewModel.deletePolygon(id) },
                                onDeleteDailyJournal = { id -> viewModel.deleteDailyJournal(id) },
                                onEditDailyJournal = { id -> requireActivation("Chức năng Nhật ký yêu cầu kích hoạt mã Key.") { navController.navigate("daily_journal?journalId=$id") } },
                                onSendDailyJournalReport = { journal -> requireActivation("Gửi báo cáo Gmail yêu cầu kích hoạt mã Key.") { viewModel.sendDailyJournalViaGmail(this@MainActivity, journal) } },
                                onEditPatrolLog = { id -> requireActivation("Chức năng Nhật ký yêu cầu kích hoạt mã Key.") { navController.navigate("patrol_form?logId=$id") } },
                                onEditFloraFaunaLog = { id -> requireActivation("Chức năng Nhật ký yêu cầu kích hoạt mã Key.") { navController.navigate("flora_fauna_form?logId=$id") } },
                                onEditNaturalImpactLog = { id -> requireActivation("Chức năng Nhật ký yêu cầu kích hoạt mã Key.") { navController.navigate("natural_impact_form?logId=$id") } },
                                onSendWaypointReport = { wp -> requireActivation("Gửi báo cáo Gmail yêu cầu kích hoạt mã Key.") { viewModel.sendWaypointReport(this@MainActivity, wp) } },
                                onSendTrackLogReport = { trk -> requireActivation("Gửi báo cáo Gmail yêu cầu kích hoạt mã Key.") { viewModel.sendTrackLogReport(this@MainActivity, trk) } },
                                onSendPolygonReport = { poly -> requireActivation("Gửi báo cáo Gmail yêu cầu kích hoạt mã Key.") { viewModel.sendPolygonReport(this@MainActivity, poly) } },
                                onSendFloraFaunaReport = { log -> requireActivation("Gửi báo cáo Gmail yêu cầu kích hoạt mã Key.") { viewModel.sendFloraFaunaReport(this@MainActivity, log) } },
                                onSendNaturalImpactReport = { log -> requireActivation("Gửi báo cáo Gmail yêu cầu kích hoạt mã Key.") { viewModel.sendNaturalImpactReport(this@MainActivity, log) } },
                                onSendDailyReportByDate = { date -> requireActivation("Gửi báo cáo Gmail yêu cầu kích hoạt mã Key.") { viewModel.sendDailyReportByDate(this@MainActivity, date) } },
                                onDeleteAllDataByDate = { date -> viewModel.deleteAllDataByDate(this@MainActivity, date) },
                                onLocateItem = { item ->
                                    viewModel.focusAndSelectSurveyItem(item)
                                    navController.navigate("map") {
                                        popUpTo("map") { inclusive = false }
                                        launchSingleTop = true
                                    }
                                },
                                onNavigateToPoint = { pt ->
                                    viewModel.setTargetNavPoint(pt)
                                    navController.navigate("map") {
                                        popUpTo("map") { inclusive = false }
                                    }
                                },
                                onPreviewTrackLog = { trk ->
                                    viewModel.setPreviewTrackLog(trk)
                                    navController.navigate("map") {
                                        popUpTo("map") { inclusive = false }
                                    }
                                },
                                onSendEmailPatrolLog = { pt ->
                                    requireActivation("Gửi báo cáo Gmail yêu cầu kích hoạt mã Key.") {
                                        val savedExtracts = com.baoverung.app.util.MapExtractAttachmentHelper.resolveExtractPdfFiles(this@MainActivity, pt.mapExtractPdfPath)
                                        if (savedExtracts.isNotEmpty()) {
                                            viewModel.sendPatrolLogEmail(this@MainActivity, pt, savedExtracts)
                                        } else {
                                            val availableExtracts = com.baoverung.app.util.MapExtractAttachmentHelper.listAvailableExtractPdfs(this@MainActivity)
                                            if (availableExtracts.isEmpty()) {
                                                viewModel.sendPatrolLogEmail(this@MainActivity, pt, emptyList())
                                            } else {
                                                patrolForEmailDialog = pt
                                            }
                                        }
                                    }
                                },
                                onExportDailyJournalWord = { journal ->
                                    try {
                                        val file = WordExportHelper.exportDailyJournalToWord(
                                            this@MainActivity,
                                            journal,
                                            activeSystemName,
                                            userSession.effectiveName(),
                                            userSession.effectiveUnit(),
                                            departmentName = userSession.effectiveDepartment(),
                                            email = userSession.email,
                                            phone = userSession.phoneNumber
                                        )
                                        if (file != null) {
                                            android.widget.Toast.makeText(this@MainActivity, "Đã lưu nhật ký vào thư mục Tài liệu/BaoVeRung", android.widget.Toast.LENGTH_LONG).show()
                                        }
                                    } catch (e: Throwable) {
                                        android.widget.Toast.makeText(this@MainActivity, "Lỗi xuất file Word nhật ký!", android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onExportPatrolLogWord = { log ->
                                    try {
                                        val file = WordExportHelper.exportPatrolLogToWord(
                                            this@MainActivity,
                                            log,
                                            activeSystemName,
                                            userSession.effectiveUnit(),
                                            departmentName = userSession.effectiveDepartment(),
                                            email = userSession.email,
                                            phone = userSession.phoneNumber
                                        )
                                        if (file != null) {
                                            android.widget.Toast.makeText(this@MainActivity, "Đã lưu báo cáo sự vụ vào thư mục Tài liệu/BaoVeRung", android.widget.Toast.LENGTH_LONG).show()
                                        }
                                    } catch (e: Throwable) {
                                        android.widget.Toast.makeText(this@MainActivity, "Lỗi xuất file Word sự vụ!", android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onExportFloraFaunaWord = { log ->
                                    try {
                                        val file = WordExportHelper.exportFloraFaunaLogToWord(
                                            this@MainActivity,
                                            log,
                                            activeSystemName,
                                            userSession.effectiveUnit(),
                                            departmentName = userSession.effectiveDepartment(),
                                            email = userSession.email,
                                            phone = userSession.phoneNumber
                                        )
                                        if (file != null) {
                                            android.widget.Toast.makeText(this@MainActivity, "Đã lưu báo cáo động thực vật vào thư mục Tài liệu/BaoVeRung", android.widget.Toast.LENGTH_LONG).show()
                                        }
                                    } catch (e: Throwable) {
                                        android.widget.Toast.makeText(this@MainActivity, "Lỗi xuất file Word động thực vật!", android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onExportNaturalImpactWord = { log ->
                                    try {
                                        val file = WordExportHelper.exportNaturalImpactLogToWord(
                                            this@MainActivity,
                                            log,
                                            activeSystemName,
                                            userSession.effectiveUnit(),
                                            departmentName = userSession.effectiveDepartment(),
                                            email = userSession.email,
                                            phone = userSession.phoneNumber
                                        )
                                        if (file != null) {
                                            android.widget.Toast.makeText(this@MainActivity, "Đã lưu báo cáo tác động TN vào thư mục Tài liệu/BaoVeRung", android.widget.Toast.LENGTH_LONG).show()
                                        }
                                    } catch (e: Throwable) {
                                        android.widget.Toast.makeText(this@MainActivity, "Lỗi xuất file Word tác động TN!", android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onExportSpatialData = { item, format ->
                                    try {
                                        val file = SpatialExportHelper.exportData(
                                            context = this@MainActivity,
                                            item = item,
                                            format = format,
                                            officerName = userSession.effectiveName()
                                        )
                                        if (file != null && file.exists()) {
                                            android.widget.Toast.makeText(this@MainActivity, "Đã xuất file ${format.extension.uppercase()}: ${file.name} vào thư mục Tài liệu/BaoVeRung", android.widget.Toast.LENGTH_LONG).show()
                                        } else {
                                            android.widget.Toast.makeText(this@MainActivity, "Lỗi xuất dữ liệu không gian!", android.widget.Toast.LENGTH_SHORT).show()
                                        }
                                    } catch (e: Throwable) {
                                        android.widget.Toast.makeText(this@MainActivity, "Lỗi xuất dữ liệu không gian: ${e.message}", android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onOpenSurveySettings = { navController.navigate("settings?mode=SURVEY") },
                                onBack = { navController.popBackStack() },
                                activeCoordSystemId = activeCoordSystem,
                                vn2000CentralMeridian = vn2000CM,
                                vn2000ZoneDegrees = vn2000Zone,
                                exportDirectory = viewModel.getExportDirectory()
                            )

                            patrolForEmailDialog?.let { pendingPatrol ->
                                val availableExtracts = remember(pendingPatrol.id) {
                                    com.baoverung.app.util.MapExtractAttachmentHelper.listAvailableExtractPdfs(this@MainActivity)
                                }
                                val checkedExtracts = remember(pendingPatrol.id) { mutableStateMapOf<String, Boolean>() }
                                AlertDialog(
                                    onDismissRequest = { patrolForEmailDialog = null },
                                    title = { Text("Đính kèm Sơ đồ trích lục (Tùy chọn)", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
                                    text = {
                                        Column(
                                            modifier = Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState()),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text("Chọn Sơ đồ trích lục (PDF) muốn gửi kèm biên bản sự vụ (mặc định không chọn):", fontSize = 12.sp)
                                            Spacer(Modifier.height(4.dp))
                                            availableExtracts.forEach { pdf ->
                                                val isChecked = checkedExtracts[pdf.absolutePath] == true
                                                Row(
                                                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Checkbox(
                                                        checked = isChecked,
                                                        onCheckedChange = { checked -> checkedExtracts[pdf.absolutePath] = checked }
                                                    )
                                                    Text(pdf.name, fontSize = 12.sp, modifier = Modifier.weight(1f))
                                                }
                                            }
                                        }
                                    },
                                    confirmButton = {
                                        TextButton(onClick = {
                                            val chosen = availableExtracts.filter { checkedExtracts[it.absolutePath] == true }
                                            patrolForEmailDialog = null
                                            viewModel.sendPatrolLogEmail(this@MainActivity, pendingPatrol, chosen)
                                        }) {
                                            Text("GỬI BÁO CÁO", fontWeight = FontWeight.Bold)
                                        }
                                    },
                                    dismissButton = {
                                        TextButton(onClick = {
                                            patrolForEmailDialog = null
                                            viewModel.sendPatrolLogEmail(this@MainActivity, pendingPatrol, emptyList())
                                        }) {
                                            Text("KHÔNG ĐÍNH KÈM")
                                        }
                                    }
                                )
                            }
                        }

                        composable("settings?mode={mode}") { backStackEntry ->
                            val mode = backStackEntry.arguments?.getString("mode") ?: "MAP"
                            SettingsScreen(
                                prefs = viewModel.repository.prefs,
                                emailQueueSize = emailQueue.size,
                                isActivated = userSession.isActivated(),
                                onRequireActivation = { hint ->
                                    keyPromptHint = hint
                                    showKeyPromptDialog = true
                                },
                                activeCoordSystemId = activeCoordSystem,
                                showDataLabelsGlobal = viewModel.showDataLabelsGlobal.collectAsStateWithLifecycle().value,
                                showGisLabelsGlobal = viewModel.showGisLabelsGlobal.collectAsStateWithLifecycle().value,
                                showLabelsGlobal = viewModel.showLabelsGlobal.collectAsStateWithLifecycle().value,
                                showImagesGlobal = viewModel.showImagesGlobal.collectAsStateWithLifecycle().value,
                                showPointsGlobal = viewModel.showPointsGlobal.collectAsStateWithLifecycle().value,
                                showTracklogsGlobal = viewModel.showTracklogsGlobal.collectAsStateWithLifecycle().value,
                                showLinesGlobal = viewModel.showLinesGlobal.collectAsStateWithLifecycle().value,
                                showPolygonsGlobal = viewModel.showPolygonsGlobal.collectAsStateWithLifecycle().value,
                                showIncidentsGlobal = viewModel.showIncidentsGlobal.collectAsStateWithLifecycle().value,
                                showDailyJournalsGlobal = viewModel.showDailyJournalsGlobal.collectAsStateWithLifecycle().value,
                                showFloraFaunaGlobal = viewModel.showFloraFaunaGlobal.collectAsStateWithLifecycle().value,
                                showNaturalImpactGlobal = viewModel.showNaturalImpactGlobal.collectAsStateWithLifecycle().value,
                                showEditedDataGlobal = viewModel.showEditedDataGlobal.collectAsStateWithLifecycle().value,
                                imageColor = viewModel.imageColor.collectAsStateWithLifecycle().value,
                                imageIconType = viewModel.imageIconType.collectAsStateWithLifecycle().value,
                                imageIconSize = viewModel.imageIconSize.collectAsStateWithLifecycle().value,
                                showImageLabels = viewModel.showImageLabels.collectAsStateWithLifecycle().value,
                                imageLabelSize = viewModel.imageLabelSize.collectAsStateWithLifecycle().value,
                                imageQuality = viewModel.imageQuality.collectAsStateWithLifecycle().value,
                                imageResize = viewModel.imageResize.collectAsStateWithLifecycle().value,
                                pointColor = viewModel.pointColor.collectAsStateWithLifecycle().value,
                                pointIconType = viewModel.pointIconType.collectAsStateWithLifecycle().value,
                                pointIconSize = viewModel.pointIconSize.collectAsStateWithLifecycle().value,
                                showPointLabels = viewModel.showPointLabels.collectAsStateWithLifecycle().value,
                                pointLabelSize = viewModel.pointLabelSize.collectAsStateWithLifecycle().value,
                                tracklogColor = viewModel.tracklogColor.collectAsStateWithLifecycle().value,
                                tracklogWidth = viewModel.tracklogWidth.collectAsStateWithLifecycle().value,
                                tracklogStyle = viewModel.tracklogStyle.collectAsStateWithLifecycle().value,
                                showTracklogLabels = viewModel.showTracklogLabels.collectAsStateWithLifecycle().value,
                                showTracklogValue = viewModel.showTracklogValue.collectAsStateWithLifecycle().value,
                                tracklogFontSize = viewModel.tracklogFontSize.collectAsStateWithLifecycle().value,
                                lineColor = viewModel.lineColor.collectAsStateWithLifecycle().value,
                                lineWidth = viewModel.lineWidth.collectAsStateWithLifecycle().value,
                                lineStyle = viewModel.lineStyle.collectAsStateWithLifecycle().value,
                                showLineLabels = viewModel.showLineLabels.collectAsStateWithLifecycle().value,
                                showLineValue = viewModel.showLineValue.collectAsStateWithLifecycle().value,
                                lineFontSize = viewModel.lineFontSize.collectAsStateWithLifecycle().value,
                                polygonBoundaryColor = viewModel.polygonBoundaryColor.collectAsStateWithLifecycle().value,
                                polygonFillColor = viewModel.polygonFillColor.collectAsStateWithLifecycle().value,
                                polygonWidth = viewModel.polygonWidth.collectAsStateWithLifecycle().value,
                                polygonStyle = viewModel.polygonStyle.collectAsStateWithLifecycle().value,
                                showPolygonLabels = viewModel.showPolygonLabels.collectAsStateWithLifecycle().value,
                                showPolygonValue = viewModel.showPolygonValue.collectAsStateWithLifecycle().value,
                                polygonFontSize = viewModel.polygonFontSize.collectAsStateWithLifecycle().value,
                                incidentColor = viewModel.incidentColor.collectAsStateWithLifecycle().value,
                                    incidentIconType = viewModel.incidentIconType.collectAsStateWithLifecycle().value,
                                    incidentIconSize = viewModel.incidentIconSize.collectAsStateWithLifecycle().value,
                                    showIncidentLabels = viewModel.showIncidentLabels.collectAsStateWithLifecycle().value,
                                    incidentFontSize = viewModel.incidentFontSize.collectAsStateWithLifecycle().value,
                                    floraFaunaColor = viewModel.floraFaunaColor.collectAsStateWithLifecycle().value,
                                    floraFaunaIconType = viewModel.floraFaunaIconType.collectAsStateWithLifecycle().value,
                                    floraFaunaIconSize = viewModel.floraFaunaIconSize.collectAsStateWithLifecycle().value,
                                    showFloraFaunaLabels = viewModel.showFloraFaunaLabels.collectAsStateWithLifecycle().value,
                                    floraFaunaFontSize = viewModel.floraFaunaFontSize.collectAsStateWithLifecycle().value,
                                    naturalImpactColor = viewModel.naturalImpactColor.collectAsStateWithLifecycle().value,
                                    naturalImpactIconType = viewModel.naturalImpactIconType.collectAsStateWithLifecycle().value,
                                    naturalImpactIconSize = viewModel.naturalImpactIconSize.collectAsStateWithLifecycle().value,
                                    showNaturalImpactLabels = viewModel.showNaturalImpactLabels.collectAsStateWithLifecycle().value,
                                    naturalImpactFontSize = viewModel.naturalImpactFontSize.collectAsStateWithLifecycle().value,
                                distanceUnit = viewModel.distanceUnit.collectAsStateWithLifecycle().value,
                                areaUnit = viewModel.areaUnit.collectAsStateWithLifecycle().value,
                                gpsFilterDistance = viewModel.gpsFilterDistance.collectAsStateWithLifecycle().value,
                                trackingIntervalSeconds = viewModel.trackingIntervalSeconds.collectAsStateWithLifecycle().value,
                                antennaHeight = viewModel.antennaHeight.collectAsStateWithLifecycle().value,
                                useAGps = viewModel.useAGps.collectAsStateWithLifecycle().value,
                                keepScreenOn = viewModel.keepScreenOn.collectAsStateWithLifecycle().value,
                                shakeToMoveMap = viewModel.shakeToMoveMap.collectAsStateWithLifecycle().value,
                                fixMbTilesDisplay = viewModel.fixMbTilesDisplay.collectAsStateWithLifecycle().value,
                                defaultIncidentLeader = viewModel.defaultIncidentLeader.collectAsStateWithLifecycle().value,
                                defaultIncidentField = viewModel.defaultIncidentField.collectAsStateWithLifecycle().value,
                                onSaveVn2000Settings = { prov, cm, zone -> viewModel.updateVn2000Settings(prov, cm, zone) },
                                onSetActiveCoordSystem = { sys -> viewModel.setActiveCoordinateSystem(sys) },
                                onSendPendingEmails = { ctx -> viewModel.sendPendingEmails(ctx) },
                                onUpdateFontEncoding = { viewModel.updateFontEncoding(it) },
                                onUpdateShowDataLabelsGlobal = { viewModel.updateShowDataLabelsGlobal(it) },
                                onUpdateShowGisLabelsGlobal = { viewModel.updateShowGisLabelsGlobal(it) },
                                onUpdateShowLabelsGlobal = { viewModel.updateShowLabelsGlobal(it) },
                                onUpdateShowImagesGlobal = { viewModel.updateShowImagesGlobal(it) },
                                onUpdateShowPointsGlobal = { viewModel.updateShowPointsGlobal(it) },
                                onUpdateShowTracklogsGlobal = { viewModel.updateShowTracklogsGlobal(it) },
                                onUpdateShowLinesGlobal = { viewModel.updateShowLinesGlobal(it) },
                                onUpdateShowPolygonsGlobal = { viewModel.updateShowPolygonsGlobal(it) },
                                onUpdateShowIncidentsGlobal = { viewModel.updateShowIncidentsGlobal(it) },
                                onUpdateShowDailyJournalsGlobal = { viewModel.updateShowDailyJournalsGlobal(it) },
                                onUpdateShowFloraFaunaGlobal = { viewModel.updateShowFloraFaunaGlobal(it) },
                                onUpdateShowNaturalImpactGlobal = { viewModel.updateShowNaturalImpactGlobal(it) },
                                onUpdateShowEditedDataGlobal = { viewModel.updateShowEditedDataGlobal(it) },
                                onUpdateImageColor = { viewModel.updateImageColor(it) },
                                onUpdateImageIconType = { viewModel.updateImageIconType(it) },
                                onUpdateImageIconSize = { viewModel.updateImageIconSize(it) },
                                onUpdateShowImageLabels = { viewModel.updateShowImageLabels(it) },
                                onUpdateImageLabelSize = { viewModel.updateImageLabelSize(it) },
                                onUpdateImageQuality = { viewModel.updateImageQuality(it) },
                                onUpdateImageResize = { viewModel.updateImageResize(it) },
                                onUpdatePointColor = { viewModel.updatePointColor(it) },
                                onUpdatePointIconType = { viewModel.updatePointIconType(it) },
                                onUpdatePointIconSize = { viewModel.updatePointIconSize(it) },
                                onUpdateShowPointLabels = { viewModel.updateShowPointLabels(it) },
                                onUpdatePointLabelSize = { viewModel.updatePointLabelSize(it) },
                                onUpdateTracklogColor = { viewModel.updateTracklogColor(it) },
                                onUpdateTracklogWidth = { viewModel.updateTracklogWidth(it) },
                                onUpdateTracklogStyle = { viewModel.updateTracklogStyle(it) },
                                onUpdateShowTracklogLabels = { viewModel.updateShowTracklogLabels(it) },
                                onUpdateShowTracklogValue = { viewModel.updateShowTracklogValue(it) },
                                onUpdateTracklogFontSize = { viewModel.updateTracklogFontSize(it) },
                                onUpdateLineColor = { viewModel.updateLineColor(it) },
                                onUpdateLineWidth = { viewModel.updateLineWidth(it) },
                                onUpdateLineStyle = { viewModel.updateLineStyle(it) },
                                onUpdateShowLineLabels = { viewModel.updateShowLineLabels(it) },
                                onUpdateShowLineValue = { viewModel.updateShowLineValue(it) },
                                onUpdateLineFontSize = { viewModel.updateLineFontSize(it) },
                                onUpdatePolygonBoundaryColor = { viewModel.updatePolygonBoundaryColor(it) },
                                onUpdatePolygonFillColor = { viewModel.updatePolygonFillColor(it) },
                                onUpdatePolygonWidth = { viewModel.updatePolygonWidth(it) },
                                onUpdatePolygonStyle = { viewModel.updatePolygonStyle(it) },
                                onUpdateShowPolygonLabels = { viewModel.updateShowPolygonLabels(it) },
                                onUpdateShowPolygonValue = { viewModel.updateShowPolygonValue(it) },
                                onUpdatePolygonFontSize = { viewModel.updatePolygonFontSize(it) },
                                onUpdateIncidentColor = { viewModel.updateIncidentColor(it) },
                                onUpdateIncidentIconType = { viewModel.updateIncidentIconType(it) },
                                onUpdateIncidentIconSize = { viewModel.updateIncidentIconSize(it) },
                                onUpdateShowIncidentLabels = { viewModel.updateShowIncidentLabels(it) },
                                onUpdateIncidentFontSize = { viewModel.updateIncidentFontSize(it) },
                                onUpdateFloraFaunaColor = { viewModel.updateFloraFaunaColor(it) },
                                onUpdateFloraFaunaIconType = { viewModel.updateFloraFaunaIconType(it) },
                                onUpdateFloraFaunaIconSize = { viewModel.updateFloraFaunaIconSize(it) },
                                onUpdateShowFloraFaunaLabels = { viewModel.updateShowFloraFaunaLabels(it) },
                                onUpdateFloraFaunaFontSize = { viewModel.updateFloraFaunaFontSize(it) },
                                onUpdateNaturalImpactColor = { viewModel.updateNaturalImpactColor(it) },
                                onUpdateNaturalImpactIconType = { viewModel.updateNaturalImpactIconType(it) },
                                onUpdateNaturalImpactIconSize = { viewModel.updateNaturalImpactIconSize(it) },
                                onUpdateShowNaturalImpactLabels = { viewModel.updateShowNaturalImpactLabels(it) },
                                onUpdateNaturalImpactFontSize = { viewModel.updateNaturalImpactFontSize(it) },
                                onRefreshUiSettings = { viewModel.refreshUiSettings() },
                                onUpdateDistanceUnit = { viewModel.updateDistanceUnit(it) },
                                onUpdateAreaUnit = { viewModel.updateAreaUnit(it) },
                                onUpdateGpsFilterDistance = { viewModel.updateGpsFilterDistance(it) },
                                onUpdateTrackingIntervalSeconds = { viewModel.updateTrackingIntervalSeconds(it) },
                                onUpdateAntennaHeight = { viewModel.updateAntennaHeight(it) },
                                onUpdateUseAGps = { viewModel.updateUseAGps(it) },
                                onUpdateLongPressOnMapEnabled = { viewModel.updateLongPressOnMapEnabled(it) },
                                onUpdateGetAddressOnPress = { viewModel.updateGetAddressOnPress(it) },
                                onUpdateShakeToMoveMap = { viewModel.updateShakeToMoveMap(it) },
                                onUpdateKeepScreenOn = { viewModel.updateKeepScreenOn(it) },
                                onUpdateFixMbTilesDisplay = { viewModel.updateFixMbTilesDisplay(it) },
                                onUpdateDefaultIncidentLeader = { viewModel.updateDefaultIncidentLeader(it) },
                                onUpdateDefaultIncidentField = { viewModel.updateDefaultIncidentField(it) },
                                showViewAngle = viewModel.showViewAngle.collectAsStateWithLifecycle().value,
                                showViewLine = viewModel.showViewLine.collectAsStateWithLifecycle().value,
                                showMoveDirection = viewModel.showMoveDirection.collectAsStateWithLifecycle().value,
                                showMoveLine = viewModel.showMoveLine.collectAsStateWithLifecycle().value,
                                showCompass = viewModel.showCompass.collectAsStateWithLifecycle().value,
                                showSatelliteInfo = viewModel.showSatelliteInfo.collectAsStateWithLifecycle().value,
                                showZoomControls = viewModel.showZoomControls.collectAsStateWithLifecycle().value,
                                showRotationControls = viewModel.showRotationControls.collectAsStateWithLifecycle().value,
                                showZoomLevel = viewModel.showZoomLevel.collectAsStateWithLifecycle().value,
                                showMapCenter = viewModel.showMapCenter.collectAsStateWithLifecycle().value,
                                onUpdateShowViewAngle = { viewModel.updateShowViewAngle(it) },
                                onUpdateShowViewLine = { viewModel.updateShowViewLine(it) },
                                onUpdateShowMoveDirection = { viewModel.updateShowMoveDirection(it) },
                                onUpdateShowMoveLine = { viewModel.updateShowMoveLine(it) },
                                onUpdateShowCompass = { viewModel.updateShowCompass(it) },
                                onUpdateShowSatelliteInfo = { viewModel.updateShowSatelliteInfo(it) },
                                onUpdateShowZoomControls = { viewModel.updateShowZoomControls(it) },
                                onUpdateShowRotationControls = { viewModel.updateShowRotationControls(it) },
                                onUpdateShowZoomLevel = { viewModel.updateShowZoomLevel(it) },
                                onUpdateShowMapCenter = { viewModel.updateShowMapCenter(it) },
                                settingsMode = mode,
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }
                }
            }

            if (showKeyPromptDialog) {
                com.baoverung.app.ui.auth.ActivationKeyDialog(
                    featureHint = keyPromptHint,
                    onDismiss = { showKeyPromptDialog = false },
                    onSubmitKey = { key, onDone ->
                        viewModel.activateWithKey(key) { res ->
                            onDone(res.isValid, res.message)
                            if (res.isValid) {
                                showKeyPromptDialog = false
                                android.widget.Toast.makeText(
                                    this@MainActivity,
                                    "Kích hoạt Key thành công!",
                                    android.widget.Toast.LENGTH_SHORT
                                ).show()
                                val needProfile = res.registeredName.isBlank() || res.registeredEmail.isBlank() || res.registeredPhone.isBlank() || res.registeredUnit.isBlank() || res.registeredDept.isBlank()
                                if (needProfile) {
                                    navController.navigate("login") {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            }
                        }
                    }
                )
            }

            if (showPlayUpdateDialog) {
                AlertDialog(
                    onDismissRequest = { showPlayUpdateDialog = false },
                    title = { Text("Có phiên bản mới", fontWeight = FontWeight.Bold) },
                    text = {
                        Text("Ứng dụng đã có phiên bản mới trên CH Play. Vui lòng cập nhật để sử dụng các tính năng và bản sửa lỗi mới nhất. Dữ liệu khảo sát đã lưu trên máy sẽ được giữ nguyên.")
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                showPlayUpdateDialog = false
                                try {
                                    startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$packageName"))
                                    )
                                } catch (_: Throwable) {
                                    try {
                                        startActivity(
                                            Intent(
                                                Intent.ACTION_VIEW,
                                                Uri.parse("https://play.google.com/store/apps/details?id=$packageName")
                                            )
                                        )
                                    } catch (_: Throwable) {
                                    }
                                }
                            }
                        ) {
                            Text("Cập nhật ngay")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showPlayUpdateDialog = false }) {
                            Text("Để sau")
                        }
                    }
                )
            }
        }
    }
}

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(com.baoverung.app.service.GpxTrackingService.EXTRA_OPEN_TRACKLOG_DIALOG, false)) {
            viewModel.setShowTracklogControlDialog(true)
        }
    }

    override fun onDestroy() {
        if (viewModel.isTrackingGpx.value) {
            viewModel.stopAndSaveGpxTracking("Tracklog tự động", this)
        }
        com.baoverung.app.data.local.AppDatabase.backupToPublicStorage(applicationContext)
        super.onDestroy()
    }

    private fun hasMissingPermissions(): Boolean {
        val permissions = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.CAMERA
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            permissions.add(Manifest.permission.READ_EXTERNAL_STORAGE)
        }

        val runtimeNeeded = permissions.any {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        val storageNeeded = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !android.os.Environment.isExternalStorageManager()
        return runtimeNeeded || storageNeeded
    }

    private fun requestRequiredPermissions() {
        val permissions = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.CAMERA
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            permissions.add(Manifest.permission.READ_EXTERNAL_STORAGE)
            if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
                permissions.add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
        }

        val needed = permissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }

        if (needed.isNotEmpty()) {
            permissionLauncher.launch(needed.toTypedArray())
        }

        // Request MANAGE_EXTERNAL_STORAGE for Android 11+ to read all 4 MapInfo files together
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !android.os.Environment.isExternalStorageManager()) {
            android.util.Log.d("MainActivity", "Requesting MANAGE_EXTERNAL_STORAGE for MapInfo files")
            try {
                val intent = Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
                intent.addCategory("android.intent.category.DEFAULT")
                intent.data = android.net.Uri.parse("package:${applicationContext.packageName}")
                startActivity(intent)
            } catch (e: Exception) {
                val intent = Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                startActivity(intent)
            }
        }
    }
}
