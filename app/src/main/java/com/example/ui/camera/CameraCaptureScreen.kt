package com.baoverung.app.ui.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.location.Geocoder
import android.media.ExifInterface
import android.net.Uri
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import coil.compose.rememberAsyncImagePainter
import com.baoverung.app.data.model.GpsPoint
import com.baoverung.app.gis.CoordinateSystemConverter
import com.baoverung.app.util.WatermarkHelper
import com.baoverung.app.util.WatermarkHelper.WatermarkSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CameraCaptureScreen(
    currentLocation: GpsPoint?,
    compassAzimuth: Float,
    userName: String,
    department: String = "",
    unitName: String = "",
    centralMeridian: Double,
    zoneDegrees: Int,
    activeCoordSystemId: String = "VN2000_3",
    provinceName: String = "",
    initialWatermarkSettings: WatermarkSettings = WatermarkSettings(),
    isActivated: Boolean = true,
    onRequireActivation: (String) -> Unit = {},
    onSettingsChanged: (WatermarkSettings) -> Unit = {},
    onPhotoCaptured: (String, Boolean, WatermarkSettings) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val previewView = remember { PreviewView(context) }
    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .build()
    }

    val departmentUnit = remember(department, unitName) {
        listOf(department.trim(), unitName.trim()).filter { it.isNotBlank() }.joinToString(" - ")
    }
    var lensFacing by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }
    var flashMode by remember { mutableIntStateOf(ImageCapture.FLASH_MODE_OFF) }
    var showGrid by remember { mutableStateOf(false) }
    var showCompassOverlay by remember { mutableStateOf(true) }
    var showSettingsDialog by remember { mutableStateOf(false) }

    // Watermark settings
    var watermarkSettings by remember { mutableStateOf(initialWatermarkSettings) }
    var capturedUri by remember { mutableStateOf<String?>(null) }

    // Camera instance & Pinch-to-zoom state
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var zoomRatio by remember { mutableFloatStateOf(1f) }
    var minZoomRatio by remember { mutableFloatStateOf(1f) }
    var maxZoomRatio by remember { mutableFloatStateOf(5f) }
    var showZoomIndicator by remember { mutableStateOf(false) }

    LaunchedEffect(zoomRatio, showZoomIndicator) {
        if (showZoomIndicator) {
            kotlinx.coroutines.delay(2000)
            showZoomIndicator = false
        }
    }

    val scaleDetector = remember(boundCamera, minZoomRatio, maxZoomRatio) {
        android.view.ScaleGestureDetector(context, object : android.view.ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: android.view.ScaleGestureDetector): Boolean {
                val cam = boundCamera ?: return false
                val currentZoom = cam.cameraInfo.zoomState.value?.zoomRatio ?: zoomRatio
                val delta = detector.scaleFactor
                val targetZoom = (currentZoom * delta).coerceIn(minZoomRatio, maxZoomRatio)
                cam.cameraControl.setZoomRatio(targetZoom)
                zoomRatio = targetZoom
                showZoomIndicator = true
                return true
            }
        })
    }

    // Cleanup temp photo when leaving screen
    DisposableEffect(Unit) {
        onDispose {
            capturedUri?.let { uriStr ->
                try {
                    val file = File(Uri.parse(uriStr).path!!)
                    if (file.exists() && file.absolutePath.contains("cache")) {
                        file.delete()
                    }
                } catch (_: Exception) {}
            }
        }
    }

    val currLoc = currentLocation ?: GpsPoint(11.9404, 108.4378)
    val currentSystem = CoordinateSystemConverter.SYSTEMS.find { it.id == activeCoordSystemId }
        ?: CoordinateSystemConverter.SYSTEMS.firstOrNull { it.projection == "VN2000" }
        ?: CoordinateSystemConverter.SYSTEMS[0]

    val (cX, cY) = CoordinateSystemConverter.fromWgs84(currLoc.latitude, currLoc.longitude, currentSystem)
    val timeStr = SimpleDateFormat("HH:mm · dd/MM/yyyy · EEEE", Locale.getDefault()).format(Date())

    // Live reverse geocoding for camera preview address
    var liveAddress by remember { mutableStateOf("Đang xác định địa điểm...") }
    LaunchedEffect(currLoc.latitude, currLoc.longitude, watermarkSettings.showAddress) {
        if (watermarkSettings.showAddress && currLoc.latitude != 0.0 && currLoc.longitude != 0.0) {
            liveAddress = withContext(Dispatchers.IO) {
                try {
                    @Suppress("DEPRECATION")
                    val addresses = Geocoder(context, Locale.getDefault()).getFromLocation(currLoc.latitude, currLoc.longitude, 1)
                    if (!addresses.isNullOrEmpty()) {
                        val a = addresses[0]
                        listOfNotNull(a.subLocality, a.locality, a.subAdminArea, a.adminArea)
                            .filter { it.isNotBlank() }
                            .joinToString(", ")
                            .ifBlank { a.getAddressLine(0) ?: "Vị trí thực địa" }
                    } else "Vị trí khảo sát thực địa"
                } catch (_: Exception) {
                    "Ngoại tuyến · Tọa độ GPS thực địa"
                }
            }
        }
    }

    // Image picker for custom watermark logo
    val customLogoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            try {
                val input = context.contentResolver.openInputStream(uri)
                val decoded = input?.use { BitmapFactory.decodeStream(it) }
                if (decoded != null) {
                    val scaled = Bitmap.createScaledBitmap(decoded, 160, 160, true)
                    val logoFile = File(context.filesDir, "custom_watermark_logo_${System.currentTimeMillis()}.png")
                    FileOutputStream(logoFile).use { out ->
                        scaled.compress(Bitmap.CompressFormat.PNG, 100, out)
                    }
                    val updated = watermarkSettings.copy(
                        showLogo = true,
                        logoType = "CUSTOM",
                        customLogoPath = logoFile.absolutePath
                    )
                    watermarkSettings = updated
                    onSettingsChanged(updated)
                }
            } catch (e: Exception) {
                Log.e("CameraCapture", "Failed to load custom logo", e)
            }
        }
    }

    LaunchedEffect(lensFacing) {
        val cameraProvider = context.getCameraProvider()
        val preview = Preview.Builder().build().also {
            it.setSurfaceProvider(previewView.surfaceProvider)
        }
        val cameraSelector = CameraSelector.Builder().requireLensFacing(lensFacing).build()

        try {
            cameraProvider.unbindAll()
            val camera = cameraProvider.bindToLifecycle(
                lifecycleOwner,
                cameraSelector,
                preview,
                imageCapture
            )
            boundCamera = camera
            camera.cameraInfo.zoomState.observe(lifecycleOwner) { state ->
                zoomRatio = state.zoomRatio
                minZoomRatio = state.minZoomRatio
                maxZoomRatio = state.maxZoomRatio
            }
        } catch (e: Exception) {
            Log.e("CameraCapture", "Use case binding failed", e)
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        // 1. Camera Preview
        AndroidView(
            factory = {
                previewView.apply {
                    setOnTouchListener { view, event ->
                        scaleDetector.onTouchEvent(event)
                        if (event.action == android.view.MotionEvent.ACTION_UP || event.action == android.view.MotionEvent.ACTION_CANCEL) {
                            view.postDelayed({ showZoomIndicator = false }, 2000)
                        }
                        true
                    }
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // 2. Professional Rule-of-Thirds Grid + Center Reticle
        if (showGrid) {
            androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val gridColor = Color.White.copy(alpha = 0.38f)
                drawLine(gridColor, androidx.compose.ui.geometry.Offset(w / 3, 0f), androidx.compose.ui.geometry.Offset(w / 3, h), strokeWidth = 1.dp.toPx())
                drawLine(gridColor, androidx.compose.ui.geometry.Offset(2 * w / 3, 0f), androidx.compose.ui.geometry.Offset(2 * w / 3, h), strokeWidth = 1.dp.toPx())
                drawLine(gridColor, androidx.compose.ui.geometry.Offset(0f, h / 3), androidx.compose.ui.geometry.Offset(w, h / 3), strokeWidth = 1.dp.toPx())
                drawLine(gridColor, androidx.compose.ui.geometry.Offset(0f, 2 * h / 3), androidx.compose.ui.geometry.Offset(w, 2 * h / 3), strokeWidth = 1.dp.toPx())
                // Center crosshair
                val cx = w / 2f
                val cy = h / 2f
                val crossLen = 14.dp.toPx()
                drawLine(Color(0xFF4ADE80).copy(alpha = 0.8f), androidx.compose.ui.geometry.Offset(cx - crossLen, cy), androidx.compose.ui.geometry.Offset(cx + crossLen, cy), strokeWidth = 1.5.dp.toPx())
                drawLine(Color(0xFF4ADE80).copy(alpha = 0.8f), androidx.compose.ui.geometry.Offset(cx, cy - crossLen), androidx.compose.ui.geometry.Offset(cx, cy + crossLen), strokeWidth = 1.5.dp.toPx())
            }
        }

        // 3. Top Floating Control Bar + Integrated GPS Status Pill
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.65f), Color.Transparent)
                    )
                )
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CameraTopIconButton(
                        icon = Icons.Default.Close,
                        contentDescription = "Đóng",
                        onClick = onBack
                    )

                    // Compact GPS Accuracy Pill
                    val gpsGood = (currentLocation?.accuracy ?: 100f) < 20f
                    Surface(
                        shape = CircleShape,
                        color = Color(0xCC0F172A),
                        border = BorderStroke(1.dp, if (gpsGood) Color(0xFF22C55E).copy(alpha = 0.7f) else Color(0xFFEF4444).copy(alpha = 0.7f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (gpsGood) Color(0xFF22C55E) else Color(0xFFEF4444))
                            )
                            Text(
                                text = if (currentLocation != null) "GPS ±${String.format(Locale.US, "%.1f", currentLocation.accuracy)}m" else "CHỜ GPS...",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Right Quick Camera Controls
                Surface(
                    shape = CircleShape,
                    color = Color(0xB30F172A),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                flashMode = when (flashMode) {
                                    ImageCapture.FLASH_MODE_OFF -> ImageCapture.FLASH_MODE_ON
                                    ImageCapture.FLASH_MODE_ON -> ImageCapture.FLASH_MODE_AUTO
                                    else -> ImageCapture.FLASH_MODE_OFF
                                }
                                imageCapture.flashMode = flashMode
                            },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = when (flashMode) {
                                    ImageCapture.FLASH_MODE_ON -> Icons.Default.FlashOn
                                    ImageCapture.FLASH_MODE_AUTO -> Icons.Default.FlashAuto
                                    else -> Icons.Default.FlashOff
                                },
                                contentDescription = "Flash",
                                tint = if (flashMode != ImageCapture.FLASH_MODE_OFF) Color(0xFFFACC15) else Color.White,
                                modifier = Modifier.size(19.dp)
                            )
                        }

                        IconButton(
                            onClick = { showGrid = !showGrid },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.Default.GridOn,
                                contentDescription = "Lưới",
                                tint = if (showGrid) Color(0xFF4ADE80) else Color.White,
                                modifier = Modifier.size(19.dp)
                            )
                        }

                        IconButton(
                            onClick = { showCompassOverlay = !showCompassOverlay },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.Default.Explore,
                                contentDescription = "La bàn",
                                tint = if (showCompassOverlay) Color(0xFF38BDF8) else Color.White,
                                modifier = Modifier.size(19.dp)
                            )
                        }

                        IconButton(
                            onClick = {
                                lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                                    CameraSelector.LENS_FACING_FRONT
                                } else {
                                    CameraSelector.LENS_FACING_BACK
                                }
                            },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.Default.FlipCameraAndroid,
                                contentDescription = "Đổi Camera",
                                tint = Color.White,
                                modifier = Modifier.size(19.dp)
                            )
                        }

                        IconButton(
                            onClick = {
                                if (!isActivated) {
                                    onRequireActivation("Chức năng Cài đặt máy ảnh & đóng dấu yêu cầu kích hoạt mã Key.")
                                } else {
                                    showSettingsDialog = true
                                }
                            },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.Default.Tune,
                                contentDescription = "Cài đặt đóng dấu",
                                tint = Color(0xFF38BDF8),
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }

            // Live Compass & Telemetry HUD Pill
            if (showCompassOverlay && capturedUri == null) {
                Surface(
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                    shape = CircleShape,
                    color = Color(0xB30F172A),
                    border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Default.Explore, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(14.dp))
                            Text(
                                text = WatermarkHelper.formatCompassDirection(compassAzimuth),
                                color = Color(0xFFFACC15),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        Text("·", color = Color.White.copy(alpha = 0.5f), fontWeight = FontWeight.Bold)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Default.Terrain, contentDescription = null, tint = Color(0xFF4ADE80), modifier = Modifier.size(14.dp))
                            Text(
                                text = "${String.format(Locale.US, "%.0f", currLoc.altitude)} m",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text("·", color = Color.White.copy(alpha = 0.5f), fontWeight = FontWeight.Bold)
                        Text(
                            text = watermarkSettings.aspectRatio,
                            color = Color(0xFF94A3B8),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // 4. Separate Top Google Map Stamp Overlay (Mini-Map)
        if (watermarkSettings.showSeparateStamp) {
            val zoom = 16
            val n = 1 shl zoom
            val tileX = ((currLoc.longitude + 180.0) / 360.0 * n).toInt()
            val latRad = Math.toRadians(currLoc.latitude)
            val tileY = ((1.0 - Math.log(Math.tan(latRad) + 1.0 / Math.cos(latRad)) / Math.PI) / 2.0 * n).toInt()
            val googleMapTileUrl = remember(tileX, tileY, zoom) {
                com.baoverung.app.gis.SatelliteTileHttpClient.buildCandidateUrls("Street", zoom, tileX, tileY).first()
            }
            val tileImageLoader = remember(context) {
                coil.ImageLoader.Builder(context)
                    .okHttpClient { com.baoverung.app.gis.SatelliteTileHttpClient.okHttpClient }
                    .build()
            }

            Surface(
                modifier = Modifier
                    .align(if (watermarkSettings.separateStampPosition.endsWith("RIGHT")) Alignment.TopEnd else Alignment.TopStart)
                    .padding(top = 92.dp, start = 14.dp, end = 14.dp)
                    .size(112.dp),
                color = Color(0xD90F172A),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.85f)),
                shadowElevation = 6.dp
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    AsyncImage(
                        model = googleMapTileUrl,
                        imageLoader = tileImageLoader,
                        contentDescription = "Bản đồ Google Maps",
                        modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(11.dp)),
                        contentScale = ContentScale.Crop
                    )
                    Icon(
                        Icons.Default.Place,
                        contentDescription = null,
                        tint = Color(0xFFEF4444),
                        modifier = Modifier.align(Alignment.Center).size(26.dp)
                    )
                    Surface(
                        color = Color(0xCC0F172A),
                        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(vertical = 3.dp)) {
                            Text("Google Maps", color = Color(0xFF38BDF8), fontSize = 9.sp, fontWeight = FontWeight.ExtraBold)
                            Text(
                                String.format(Locale.US, "%.4f, %.4f", currLoc.latitude, currLoc.longitude),
                                color = Color.White,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }

        // 5. Professional Live Watermark Geo-Stamp Card on Screen
        if (watermarkSettings.showInfo) {
            val accentColor = Color(watermarkSettings.labelColor)
            val hasLogoIcon = watermarkSettings.showLogo && watermarkSettings.logoType != "NONE"
            val brandText = watermarkSettings.customLogoText.trim()
            val showBrandRow = watermarkSettings.showLogo && (hasLogoIcon || brandText.isNotBlank())

            Surface(
                modifier = Modifier
                    .align(
                        when (watermarkSettings.position) {
                            "TOP_LEFT" -> Alignment.TopStart
                            "TOP_RIGHT" -> Alignment.TopEnd
                            "BOTTOM_RIGHT" -> Alignment.BottomEnd
                            else -> Alignment.BottomStart
                        }
                    )
                    .padding(
                        top = if (watermarkSettings.position.startsWith("TOP")) 92.dp else 16.dp,
                        bottom = if (watermarkSettings.position.startsWith("BOTTOM")) 148.dp else 16.dp,
                        start = 14.dp,
                        end = 14.dp
                    )
                    .widthIn(min = 210.dp, max = 330.dp),
                color = Color(0xD90F172A),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.4f)),
                shadowElevation = 8.dp
            ) {
                Row(
                    modifier = Modifier
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Vertical Accent Bar
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color(0xFF4ADE80), accentColor, Color(0xFF38BDF8))
                                )
                            )
                    )

                    Column(
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        if (watermarkSettings.showOfficer) {
                            Text(
                                text = userName.ifBlank { "CÁN BỘ LÂM NGHIỆP" }.uppercase(),
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = (watermarkSettings.labelSize + 1f).sp,
                                color = Color(0xFF4ADE80),
                                letterSpacing = 0.4.sp
                            )
                        }
                        if (watermarkSettings.showDepartmentUnit && departmentUnit.isNotBlank()) {
                            Text(
                                text = departmentUnit,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = (watermarkSettings.labelSize - 0.5f).coerceAtLeast(9f).sp,
                                color = Color(0xFFCBD5E1)
                            )
                        }

                        if (watermarkSettings.showTime) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                Icon(Icons.Default.Schedule, contentDescription = null, tint = Color(0xFF94A3B8), modifier = Modifier.size(12.dp))
                                Text(timeStr, color = Color(0xFFF8FAFC), fontSize = watermarkSettings.labelSize.sp)
                            }
                        }

                        val hasHeader = watermarkSettings.showOfficer || (watermarkSettings.showDepartmentUnit && departmentUnit.isNotBlank()) || watermarkSettings.showTime
                        val hasBody = watermarkSettings.showAddress || watermarkSettings.showWgs84 || watermarkSettings.showVn2000 || watermarkSettings.showAccuracy || watermarkSettings.showAltitude || watermarkSettings.showDirection
                        if (hasHeader && hasBody) {
                            HorizontalDivider(
                                color = Color(0xFF4ADE80).copy(alpha = 0.35f),
                                thickness = 1.dp,
                                modifier = Modifier.padding(vertical = 2.dp)
                            )
                        }

                        if (watermarkSettings.showAddress) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                Icon(Icons.Default.LocationOn, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(13.dp))
                                Text(
                                    text = liveAddress,
                                    color = Color.White,
                                    fontSize = watermarkSettings.labelSize.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (watermarkSettings.showWgs84) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                Icon(Icons.Default.Public, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(13.dp))
                                Text(
                                    text = String.format(Locale.US, "%.6f°, %.6f°", currLoc.latitude, currLoc.longitude),
                                    color = Color(0xFFE2E8F0),
                                    fontSize = watermarkSettings.labelSize.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        if (watermarkSettings.showVn2000) {
                            val coordDisplay = CoordinateSystemConverter.formatCoordinateDisplay(cX, cY, currentSystem, provinceName)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                Icon(Icons.Default.Grid4x4, contentDescription = null, tint = accentColor, modifier = Modifier.size(13.dp))
                                Text(
                                    text = coordDisplay,
                                    color = accentColor,
                                    fontSize = (watermarkSettings.labelSize + 0.5f).sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }

                        if (watermarkSettings.showAccuracy || watermarkSettings.showAltitude || watermarkSettings.showDirection) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(top = 1.dp)
                            ) {
                                if (watermarkSettings.showAccuracy) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Icon(Icons.Default.MyLocation, contentDescription = null, tint = accentColor, modifier = Modifier.size(12.dp))
                                        Text(
                                            "±${String.format(Locale.US, "%.1f m", currLoc.accuracy)}",
                                            color = accentColor,
                                            fontSize = watermarkSettings.labelSize.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                if (watermarkSettings.showAltitude) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Icon(Icons.Default.Terrain, contentDescription = null, tint = Color(0xFF4ADE80), modifier = Modifier.size(12.dp))
                                        Text(
                                            "${String.format(Locale.US, "%.0f m", currLoc.altitude)}",
                                            color = accentColor,
                                            fontSize = watermarkSettings.labelSize.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                if (watermarkSettings.showDirection) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Icon(Icons.Default.Explore, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(12.dp))
                                        Text(
                                            WatermarkHelper.formatCompassDirection(compassAzimuth),
                                            color = accentColor,
                                            fontSize = watermarkSettings.labelSize.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }

                        if (showBrandRow) {
                            HorizontalDivider(
                                color = Color.White.copy(alpha = 0.15f),
                                thickness = 0.8.dp,
                                modifier = Modifier.padding(top = 3.dp, bottom = 1.dp)
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (hasLogoIcon) {
                                    WatermarkLogoBadge(
                                        logoType = watermarkSettings.logoType,
                                        customLogoPath = watermarkSettings.customLogoPath,
                                        sizeDp = 18
                                    )
                                }
                                if (brandText.isNotBlank()) {
                                    Text(
                                        text = brandText,
                                        color = Color(0xFFE2E8F0),
                                        fontSize = (watermarkSettings.labelSize - 0.5f).coerceAtLeast(9f).sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 6. Bottom Camera Shutter Deck OR Captured Photo Review Deck
        if (capturedUri == null) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))
                        )
                    )
                    .padding(top = 12.dp, bottom = 24.dp, start = 20.dp, end = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Quick Zoom Pill
                Surface(
                    color = Color(0xCC0F172A),
                    shape = CircleShape,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val quickZoomLevels = listOf(1f, 2f, 5f).filter { it <= maxZoomRatio }
                        quickZoomLevels.forEach { targetRatio ->
                            val isSelected = kotlin.math.abs(zoomRatio - targetRatio) < 0.25f
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(if (isSelected) Color(0xFF22C55E) else Color.White.copy(alpha = 0.12f))
                                    .clickable {
                                        boundCamera?.cameraControl?.setZoomRatio(targetRatio)
                                        zoomRatio = targetRatio
                                        showZoomIndicator = true
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${targetRatio.toInt()}x",
                                    color = if (isSelected) Color.Black else Color.White,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 11.sp
                                )
                            }
                        }

                        if (showZoomIndicator || (zoomRatio !in listOf(1f, 2f, 5f) && zoomRatio > 1.05f)) {
                            Text(
                                text = String.format(Locale.US, "%.1fx", zoomRatio),
                                color = Color(0xFF4ADE80),
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 6.dp)
                            )
                        }
                    }
                }

                // Shutter Row: [Quick Watermark Toggle] — [Shutter Button] — [Settings Dialog]
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Left: Quick Toggle Watermark Stamp
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable {
                            if (!isActivated) {
                                onRequireActivation("Chức năng Đóng dấu ảnh yêu cầu kích hoạt mã Key.")
                            } else {
                                val updated = watermarkSettings.copy(showInfo = !watermarkSettings.showInfo)
                                watermarkSettings = updated
                                onSettingsChanged(updated)
                            }
                        }
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (watermarkSettings.showInfo) Color(0xFF22C55E).copy(alpha = 0.22f) else Color.White.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, if (watermarkSettings.showInfo) Color(0xFF4ADE80) else Color.White.copy(alpha = 0.3f)),
                            modifier = Modifier.size(46.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (watermarkSettings.showInfo) Icons.Default.Verified else Icons.Default.CommentsDisabled,
                                    contentDescription = "Bật/Tắt Đóng dấu",
                                    tint = if (watermarkSettings.showInfo) Color(0xFF4ADE80) else Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (watermarkSettings.showInfo) "Đóng dấu: BẬT" else "Đóng dấu: TẮT",
                            color = if (watermarkSettings.showInfo) Color(0xFF4ADE80) else Color(0xFF94A3B8),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // Center: Professional Double-Ring Shutter Button
                    Box(
                        modifier = Modifier
                            .size(78.dp)
                            .clip(CircleShape)
                            .border(4.dp, Color.White, CircleShape)
                            .padding(6.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                            .clickable {
                                val tempFile = File(context.cacheDir, "TEMP_IMG_${System.currentTimeMillis()}.jpg")
                                val outputOptions = ImageCapture.OutputFileOptions.Builder(tempFile).build()

                                imageCapture.takePicture(
                                    outputOptions,
                                    ContextCompat.getMainExecutor(context),
                                    object : ImageCapture.OnImageSavedCallback {
                                        override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                            try {
                                                val exif = ExifInterface(tempFile.absolutePath)
                                                val orientation = exif.getAttributeInt(
                                                    ExifInterface.TAG_ORIENTATION,
                                                    ExifInterface.ORIENTATION_NORMAL
                                                )
                                                val rotationDegrees = when (orientation) {
                                                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                                                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                                                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                                                    else -> 0f
                                                }
                                                val tempBitmap = BitmapFactory.decodeFile(tempFile.absolutePath)
                                                if (tempBitmap != null) {
                                                    val upright = if (rotationDegrees != 0f) {
                                                        val matrix = Matrix().apply { postRotate(rotationDegrees) }
                                                        Bitmap.createBitmap(tempBitmap, 0, 0, tempBitmap.width, tempBitmap.height, matrix, true)
                                                    } else {
                                                        tempBitmap
                                                    }
                                                    val cropped = WatermarkHelper.cropToAspectRatio(upright, watermarkSettings.aspectRatio)
                                                    val outStream = FileOutputStream(tempFile)
                                                    cropped.compress(Bitmap.CompressFormat.JPEG, watermarkSettings.imageQuality.coerceIn(10, 100), outStream)
                                                    outStream.flush()
                                                    outStream.close()
                                                    try {
                                                        val newExif = ExifInterface(tempFile.absolutePath)
                                                        newExif.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
                                                        newExif.saveAttributes()
                                                    } catch (_: Exception) {}
                                                }
                                            } catch (e: Exception) {
                                                Log.e("CameraCapture", "Crop or compress error", e)
                                            }
                                            capturedUri = Uri.fromFile(tempFile).toString()
                                        }

                                        override fun onError(exception: ImageCaptureException) {
                                            Log.e("CameraCapture", "Capture failed", exception)
                                        }
                                    }
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.CameraAlt,
                            contentDescription = "Chụp ảnh",
                            tint = Color(0xFF0F172A),
                            modifier = Modifier.size(30.dp)
                        )
                    }

                    // Right: Open Clean Settings Dialog
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable {
                            if (!isActivated) {
                                onRequireActivation("Chức năng Cài đặt máy ảnh & đóng dấu yêu cầu kích hoạt mã Key.")
                            } else {
                                showSettingsDialog = true
                            }
                        }
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color(0xFF38BDF8).copy(alpha = 0.2f),
                            border = BorderStroke(1.dp, Color(0xFF38BDF8)),
                            modifier = Modifier.size(46.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Settings,
                                    contentDescription = "Tùy chỉnh",
                                    tint = Color(0xFF38BDF8),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Cấu hình",
                            color = Color(0xFF38BDF8),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        } else {
            // Captured Image Review Screen
            Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
                Image(
                    painter = rememberAsyncImagePainter(capturedUri),
                    contentDescription = "Xem trước ảnh chụp",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit
                )
            }

            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(16.dp)
                    .fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = Color(0xE60F172A),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f))
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            try { File(Uri.parse(capturedUri!!).path!!).delete() } catch (_: Exception) {}
                            capturedUri = null
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.4f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("CHỤP LẠI", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }

                    Button(
                        onClick = { onPhotoCaptured(capturedUri!!, false, watermarkSettings) },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF0F172A)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("LƯU ẢNH", fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                    }

                    Button(
                        onClick = { onPhotoCaptured(capturedUri!!, true, watermarkSettings) },
                        modifier = Modifier.weight(1.15f),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF22C55E), contentColor = Color.Black),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("BÁO CÁO", fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                    }
                }
            }
        }

        // 7. Redesigned Clean, Tabbed Camera & Watermark Settings Dialog
        if (showSettingsDialog) {
            CameraWatermarkSettingsDialog(
                settings = watermarkSettings,
                systemName = currentSystem.name,
                onUpdate = { updated ->
                    watermarkSettings = updated
                    onSettingsChanged(updated)
                },
                onPickCustomLogo = {
                    customLogoPicker.launch("image/*")
                },
                onDismiss = {
                    onSettingsChanged(watermarkSettings)
                    showSettingsDialog = false
                }
            )
        }
    }
}

@Composable
private fun CameraTopIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = Color(0xB30F172A),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
        modifier = Modifier.size(38.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = contentDescription, tint = Color.White, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
fun WatermarkLogoBadge(
    logoType: String,
    customLogoPath: String,
    sizeDp: Int = 20
) {
    when (logoType) {
        "CUSTOM" -> {
            val file = remember(customLogoPath) { File(customLogoPath) }
            if (customLogoPath.isNotBlank() && file.exists()) {
                AsyncImage(
                    model = file,
                    contentDescription = "Logo tùy chọn",
                    modifier = Modifier.size(sizeDp.dp).clip(RoundedCornerShape(4.dp)),
                    contentScale = ContentScale.Crop
                )
            } else {
                Image(
                    painter = painterResource(id = com.baoverung.app.R.drawable.app_icon_forestry),
                    contentDescription = null,
                    modifier = Modifier.size(sizeDp.dp).clip(RoundedCornerShape(4.dp))
                )
            }
        }
        "SHIELD" -> {
            Surface(
                modifier = Modifier.size(sizeDp.dp),
                shape = RoundedCornerShape(4.dp),
                color = Color(0xFF166534)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Shield, contentDescription = null, tint = Color(0xFF4ADE80), modifier = Modifier.size((sizeDp - 4).dp))
                }
            }
        }
        "PINE" -> {
            Surface(
                modifier = Modifier.size(sizeDp.dp),
                shape = RoundedCornerShape(4.dp),
                color = Color(0xFF14532D)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Park, contentDescription = null, tint = Color(0xFF4ADE80), modifier = Modifier.size((sizeDp - 4).dp))
                }
            }
        }
        "STAR" -> {
            Surface(
                modifier = Modifier.size(sizeDp.dp),
                shape = RoundedCornerShape(4.dp),
                color = Color(0xFF991B1B)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Star, contentDescription = null, tint = Color(0xFFFACC15), modifier = Modifier.size((sizeDp - 4).dp))
                }
            }
        }
        else -> {
            Image(
                painter = painterResource(id = com.baoverung.app.R.drawable.app_icon_forestry),
                contentDescription = null,
                modifier = Modifier.size(sizeDp.dp).clip(RoundedCornerShape(4.dp))
            )
        }
    }
}

@Composable
private fun CameraWatermarkSettingsDialog(
    settings: WatermarkSettings,
    systemName: String,
    onUpdate: (WatermarkSettings) -> Unit,
    onPickCustomLogo: () -> Unit,
    onDismiss: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Nội dung", "Logo & Tên", "Ảnh & Kiểu")

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 640.dp),
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF0F172A),
            border = BorderStroke(1.dp, Color(0xFF334155)),
            shadowElevation = 12.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF1E293B))
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(
                            shape = CircleShape,
                            color = Color(0xFF38BDF8).copy(alpha = 0.15f),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Tune, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(20.dp))
                            }
                        }
                        Column {
                            Text(
                                "CÀI ĐẶT MÁY ẢNH & ĐÓNG DẤU",
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 15.sp
                            )
                            Text(
                                "Tùy chỉnh thông tin, logo & chất lượng ảnh thực địa",
                                color = Color(0xFF94A3B8),
                                fontSize = 11.sp
                            )
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Đóng", tint = Color(0xFF94A3B8))
                    }
                }

                // Segmented Tab Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF1E293B))
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    tabs.forEachIndexed { index, title ->
                        val active = selectedTab == index
                        Surface(
                            onClick = { selectedTab = index },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) Color(0xFF38BDF8) else Color(0xFF0F172A),
                            border = BorderStroke(1.dp, if (active) Color(0xFF38BDF8) else Color(0xFF334155))
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = title,
                                    color = if (active) Color(0xFF0F172A) else Color(0xFFCBD5E1),
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }

                // Tab Content
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    when (selectedTab) {
                        0 -> {
                            // TAB 0: CONTENT & POSITION
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFF1E293B),
                                border = BorderStroke(1.dp, if (settings.showInfo) Color(0xFF22C55E).copy(alpha = 0.5f) else Color(0xFF334155))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onUpdate(settings.copy(showInfo = !settings.showInfo)) }
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Hiển thị khung đóng dấu lên ảnh", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        Text("Tự động gắn tọa độ, thời gian & cán bộ vào ảnh chụp", color = Color(0xFF94A3B8), fontSize = 11.sp)
                                    }
                                    Switch(
                                        checked = settings.showInfo,
                                        onCheckedChange = { onUpdate(settings.copy(showInfo = it)) }
                                    )
                                }
                            }

                            // Position selector (2x2 clean grid)
                            Text("VỊ TRÍ KHUNG ĐÓNG DẤU", color = Color(0xFF38BDF8), fontWeight = FontWeight.ExtraBold, fontSize = 11.sp)
                            val positions = listOf(
                                "TOP_LEFT" to "↖ Góc trên trái",
                                "TOP_RIGHT" to "↗ Góc trên phải",
                                "BOTTOM_LEFT" to "↙ Góc dưới trái",
                                "BOTTOM_RIGHT" to "↘ Góc dưới phải"
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                positions.chunked(2).forEach { rowItems ->
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        rowItems.forEach { (posKey, posLabel) ->
                                            val isSelected = settings.position == posKey
                                            Surface(
                                                onClick = { onUpdate(settings.copy(position = posKey)) },
                                                modifier = Modifier.weight(1f),
                                                shape = RoundedCornerShape(10.dp),
                                                color = if (isSelected) Color(0xFF22C55E).copy(alpha = 0.2f) else Color(0xFF1E293B),
                                                border = BorderStroke(1.dp, if (isSelected) Color(0xFF4ADE80) else Color(0xFF334155))
                                            ) {
                                                Box(modifier = Modifier.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                                                    Text(
                                                        posLabel,
                                                        color = if (isSelected) Color(0xFF4ADE80) else Color(0xFFE2E8F0),
                                                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                                        fontSize = 12.sp
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            Text("CÁC THÔNG TIN HIỂN THỊ", color = Color(0xFF38BDF8), fontWeight = FontWeight.ExtraBold, fontSize = 11.sp)
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFF1E293B),
                                border = BorderStroke(1.dp, Color(0xFF334155))
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                                    WatermarkToggleRow("Tên cán bộ thực hiện", settings.showOfficer) { onUpdate(settings.copy(showOfficer = it)) }
                                    HorizontalDivider(color = Color(0xFF334155).copy(alpha = 0.5f))
                                    WatermarkToggleRow("Bộ phận - Đơn vị công tác", settings.showDepartmentUnit) { onUpdate(settings.copy(showDepartmentUnit = it)) }
                                    HorizontalDivider(color = Color(0xFF334155).copy(alpha = 0.5f))
                                    WatermarkToggleRow("Thời gian chụp ảnh", settings.showTime) { onUpdate(settings.copy(showTime = it)) }
                                    HorizontalDivider(color = Color(0xFF334155).copy(alpha = 0.5f))
                                    WatermarkToggleRow("Địa chỉ hành chính (GPS)", settings.showAddress) { onUpdate(settings.copy(showAddress = it)) }
                                    HorizontalDivider(color = Color(0xFF334155).copy(alpha = 0.5f))
                                    WatermarkToggleRow("Tọa độ quốc tế WGS-84", settings.showWgs84) { onUpdate(settings.copy(showWgs84 = it)) }
                                    HorizontalDivider(color = Color(0xFF334155).copy(alpha = 0.5f))
                                    WatermarkToggleRow("Tọa độ phẳng ($systemName)", settings.showVn2000) { onUpdate(settings.copy(showVn2000 = it)) }
                                    HorizontalDivider(color = Color(0xFF334155).copy(alpha = 0.5f))
                                    WatermarkToggleRow("Độ cao địa hình (m)", settings.showAltitude) { onUpdate(settings.copy(showAltitude = it)) }
                                    HorizontalDivider(color = Color(0xFF334155).copy(alpha = 0.5f))
                                    WatermarkToggleRow("Góc phương vị la bàn", settings.showDirection) { onUpdate(settings.copy(showDirection = it)) }
                                    HorizontalDivider(color = Color(0xFF334155).copy(alpha = 0.5f))
                                    WatermarkToggleRow("Sai số tín hiệu GPS (±m)", settings.showAccuracy) { onUpdate(settings.copy(showAccuracy = it)) }
                                }
                            }

                            // Separate Google Maps Stamp
                            Text("BẢN ĐỒ VỊ TRÍ THU NHỎ (MINI-MAP)", color = Color(0xFF38BDF8), fontWeight = FontWeight.ExtraBold, fontSize = 11.sp)
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFF1E293B),
                                border = BorderStroke(1.dp, Color(0xFF334155))
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    WatermarkToggleRow("Hiện ô bản đồ Google Maps trên ảnh", settings.showSeparateStamp) {
                                        onUpdate(settings.copy(showSeparateStamp = it))
                                    }
                                    if (settings.showSeparateStamp) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            listOf("TOP_LEFT" to "↖ Góc trên trái", "TOP_RIGHT" to "↗ Góc trên phải").forEach { (pos, label) ->
                                                val active = settings.separateStampPosition == pos
                                                Surface(
                                                    onClick = { onUpdate(settings.copy(separateStampPosition = pos)) },
                                                    modifier = Modifier.weight(1f),
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = if (active) Color(0xFF38BDF8).copy(alpha = 0.2f) else Color(0xFF0F172A),
                                                    border = BorderStroke(1.dp, if (active) Color(0xFF38BDF8) else Color(0xFF334155))
                                                ) {
                                                    Box(modifier = Modifier.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                                                        Text(label, color = if (active) Color(0xFF38BDF8) else Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        1 -> {
                            // TAB 1: LOGO & BRAND CUSTOMIZATION
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFF1E293B),
                                border = BorderStroke(1.dp, if (settings.showLogo) Color(0xFF22C55E).copy(alpha = 0.5f) else Color(0xFF334155))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onUpdate(settings.copy(showLogo = !settings.showLogo)) }
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Hiển thị dòng Logo & Tên đơn vị/ứng dụng", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        Text("Có thể tắt hoàn toàn hoặc đổi sang logo, tên khác", color = Color(0xFF94A3B8), fontSize = 11.sp)
                                    }
                                    Switch(
                                        checked = settings.showLogo,
                                        onCheckedChange = { onUpdate(settings.copy(showLogo = it)) }
                                    )
                                }
                            }

                            if (settings.showLogo) {
                                // Custom Brand / App / Unit Text
                                Text("TÊN HIỂN THỊ CẠNH LOGO", color = Color(0xFF38BDF8), fontWeight = FontWeight.ExtraBold, fontSize = 11.sp)
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = Color(0xFF1E293B),
                                    border = BorderStroke(1.dp, Color(0xFF334155))
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = settings.customLogoText,
                                            onValueChange = { onUpdate(settings.copy(customLogoText = it)) },
                                            label = { Text("Tên ứng dụng / Đơn vị kiểm lâm", fontSize = 12.sp) },
                                            placeholder = { Text("VD: Hạt Kiểm lâm / Ứng dụng Bảo vệ rừng") },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth(),
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedTextColor = Color.White,
                                                unfocusedTextColor = Color.White,
                                                focusedBorderColor = Color(0xFF38BDF8),
                                                unfocusedBorderColor = Color(0xFF475569),
                                                focusedLabelColor = Color(0xFF38BDF8),
                                                unfocusedLabelColor = Color(0xFF94A3B8)
                                            ),
                                            trailingIcon = {
                                                if (settings.customLogoText.isNotEmpty()) {
                                                    IconButton(onClick = { onUpdate(settings.copy(customLogoText = "")) }) {
                                                        Icon(Icons.Default.Clear, contentDescription = "Xóa chữ", tint = Color(0xFF94A3B8))
                                                    }
                                                }
                                            }
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            AssistChip(
                                                onClick = { onUpdate(settings.copy(customLogoText = "Ứng dụng Bảo vệ rừng")) },
                                                label = { Text("Mặc định: Bảo vệ rừng", fontSize = 11.sp, color = Color(0xFF4ADE80)) }
                                            )
                                            AssistChip(
                                                onClick = { onUpdate(settings.copy(customLogoText = "Kiểm lâm thực địa")) },
                                                label = { Text("Kiểm lâm thực địa", fontSize = 11.sp, color = Color(0xFF38BDF8)) }
                                            )
                                        }
                                    }
                                }

                                // Logo Icon Type Selection
                                Text("CHỌN HÌNH BIỂU TƯỢNG (LOGO)", color = Color(0xFF38BDF8), fontWeight = FontWeight.ExtraBold, fontSize = 11.sp)
                                val logoOptions = listOf(
                                    Triple("DEFAULT", "Logo Bảo vệ rừng", "Biểu tượng mặc định của ứng dụng"),
                                    Triple("SHIELD", "Khiên Kiểm lâm", "Biểu tượng khiên bảo vệ rừng chuyên nghiệp"),
                                    Triple("PINE", "Cây rừng Lâm nghiệp", "Biểu tượng cây thông lâm nghiệp"),
                                    Triple("STAR", "Ngôi sao Cơ quan", "Biểu tượng ngôi sao vàng trên nền đỏ"),
                                    Triple("CUSTOM", "Hình ảnh từ máy", "Tải ảnh logo riêng từ bộ nhớ thiết bị"),
                                    Triple("NONE", "Ẩn hình biểu tượng", "Chỉ hiển thị dòng chữ tên đơn vị/ứng dụng")
                                )

                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    logoOptions.forEach { (typeKey, title, subtitle) ->
                                        val isSelected = settings.logoType == typeKey
                                        Surface(
                                            onClick = {
                                                if (typeKey == "CUSTOM" && settings.customLogoPath.isBlank()) {
                                                    onPickCustomLogo()
                                                } else {
                                                    onUpdate(settings.copy(logoType = typeKey))
                                                }
                                            },
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (isSelected) Color(0xFF22C55E).copy(alpha = 0.16f) else Color(0xFF1E293B),
                                            border = BorderStroke(1.dp, if (isSelected) Color(0xFF4ADE80) else Color(0xFF334155))
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                if (typeKey == "NONE") {
                                                    Surface(
                                                        modifier = Modifier.size(32.dp),
                                                        shape = RoundedCornerShape(8.dp),
                                                        color = Color(0xFF334155)
                                                    ) {
                                                        Box(contentAlignment = Alignment.Center) {
                                                            Icon(Icons.Default.HideImage, contentDescription = null, tint = Color(0xFF94A3B8), modifier = Modifier.size(18.dp))
                                                        }
                                                    }
                                                } else {
                                                    WatermarkLogoBadge(
                                                        logoType = typeKey,
                                                        customLogoPath = settings.customLogoPath,
                                                        sizeDp = 32
                                                    )
                                                }

                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                                    Text(subtitle, color = Color(0xFF94A3B8), fontSize = 11.sp)
                                                }

                                                if (typeKey == "CUSTOM") {
                                                    OutlinedButton(
                                                        onClick = onPickCustomLogo,
                                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                        shape = RoundedCornerShape(8.dp),
                                                        border = BorderStroke(1.dp, Color(0xFF38BDF8))
                                                    ) {
                                                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(14.dp))
                                                        Spacer(Modifier.width(4.dp))
                                                        Text("Chọn ảnh", color = Color(0xFF38BDF8), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                    }
                                                } else {
                                                    RadioButton(
                                                        selected = isSelected,
                                                        onClick = { onUpdate(settings.copy(logoType = typeKey)) }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        2 -> {
                            // TAB 2: IMAGE QUALITY & TEXT STYLE
                            Text("TỶ LỆ KHUNG HÌNH ẢNH CHỤP", color = Color(0xFF38BDF8), fontWeight = FontWeight.ExtraBold, fontSize = 11.sp)
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(
                                    "9:16" to "9:16 Dọc",
                                    "3:4" to "3:4 Chuẩn",
                                    "1:1" to "1:1 Vuông",
                                    "Full" to "Toàn khung"
                                ).forEach { (ratio, label) ->
                                    val active = settings.aspectRatio == ratio
                                    Surface(
                                        onClick = { onUpdate(settings.copy(aspectRatio = ratio)) },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (active) Color(0xFF38BDF8).copy(alpha = 0.2f) else Color(0xFF1E293B),
                                        border = BorderStroke(1.dp, if (active) Color(0xFF38BDF8) else Color(0xFF334155))
                                    ) {
                                        Box(modifier = Modifier.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                                            Text(label, color = if (active) Color(0xFF38BDF8) else Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }

                            Text("MÀU SẮC & CỠ CHỮ ĐÓNG DẤU", color = Color(0xFF38BDF8), fontWeight = FontWeight.ExtraBold, fontSize = 11.sp)
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFF1E293B),
                                border = BorderStroke(1.dp, Color(0xFF334155))
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Màu nhấn tọa độ:", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            listOf("#FFD700", "#4ADE80", "#38BDF8", "#FF7043", "#FFFFFF").forEach { colorHex ->
                                                val colorInt = android.graphics.Color.parseColor(colorHex)
                                                val selected = settings.labelColor == colorInt
                                                Box(
                                                    modifier = Modifier
                                                        .size(28.dp)
                                                        .clip(CircleShape)
                                                        .background(Color(colorInt))
                                                        .border(
                                                            width = if (selected) 2.5.dp else 1.dp,
                                                            color = if (selected) Color.White else Color.Black.copy(alpha = 0.4f),
                                                            shape = CircleShape
                                                        )
                                                        .clickable { onUpdate(settings.copy(labelColor = colorInt)) }
                                                )
                                            }
                                        }
                                    }

                                    HorizontalDivider(color = Color(0xFF334155))

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("Kích thước chữ đóng dấu:", color = Color.White, modifier = Modifier.weight(1f), fontSize = 13.sp)
                                        Text("${settings.labelSize.toInt()} pt", fontWeight = FontWeight.ExtraBold, color = Color(0xFF4ADE80), fontSize = 13.sp)
                                    }
                                    Slider(
                                        value = settings.labelSize,
                                        onValueChange = { onUpdate(settings.copy(labelSize = it)) },
                                        valueRange = 8f..20f,
                                        steps = 11
                                    )
                                }
                            }

                            Text("CHẤT LƯỢNG & ĐỘ PHÂN GIẢI ẢNH LƯU", color = Color(0xFF38BDF8), fontWeight = FontWeight.ExtraBold, fontSize = 11.sp)
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFF1E293B),
                                border = BorderStroke(1.dp, Color(0xFF334155))
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("Chất lượng nén ảnh (JPEG):", color = Color.White, modifier = Modifier.weight(1f), fontSize = 13.sp)
                                        Text("${settings.imageQuality}%", fontWeight = FontWeight.ExtraBold, color = Color(0xFF38BDF8), fontSize = 13.sp)
                                    }
                                    Slider(
                                        value = settings.imageQuality.toFloat(),
                                        onValueChange = { onUpdate(settings.copy(imageQuality = it.toInt())) },
                                        valueRange = 50f..100f,
                                        steps = 9
                                    )

                                    HorizontalDivider(color = Color(0xFF334155))

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("Độ phân giải cạnh lớn nhất:", color = Color.White, modifier = Modifier.weight(1f), fontSize = 13.sp)
                                        Text("${settings.maxDimension} px", fontWeight = FontWeight.ExtraBold, color = Color(0xFF38BDF8), fontSize = 13.sp)
                                    }
                                    Slider(
                                        value = settings.maxDimension.toFloat(),
                                        onValueChange = { onUpdate(settings.copy(maxDimension = it.toInt())) },
                                        valueRange = 1200f..4000f,
                                        steps = 13
                                    )
                                }
                            }
                        }
                    }
                }

                // Footer Button
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF1E293B))
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    Button(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF22C55E), contentColor = Color.Black),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("HOÀN TẤT & ÁP DỤNG", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun WatermarkToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp)
    ) {
        Text(label, color = Color(0xFFE2E8F0), modifier = Modifier.weight(1f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Switch(checked = checked, onCheckedChange = onCheckedChange, modifier = Modifier.scale(0.82f))
    }
}

private suspend fun Context.getCameraProvider(): ProcessCameraProvider = suspendCoroutine { continuation ->
    ProcessCameraProvider.getInstance(this).also { cameraProviderFuture ->
        cameraProviderFuture.addListener({
            continuation.resume(cameraProviderFuture.get())
        }, ContextCompat.getMainExecutor(this))
    }
}
