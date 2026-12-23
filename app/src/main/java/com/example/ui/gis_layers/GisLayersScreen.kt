package com.baoverung.app.ui.gis_layers

import android.os.Environment
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.baoverung.app.ui.MainViewModel
import com.baoverung.app.data.local.entity.GisLayerEntity
import com.baoverung.app.data.model.GisFeature
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class GisImportType(val displayName: String, val extensions: List<String>, val mimeTypes: List<String>) {
    ALL("Tất cả", listOf("mbtiles", "shp", "tab", "mif", "geojson", "json", "gpx", "kml", "kmz", "dxf", "dwg", "dgn", "gtp", "mdb", "gml", "tif", "tiff", "jpg", "jpeg", "png", "pdf"), emptyList()),
    MBTILES("MBTiles", listOf("mbtiles"), listOf("application/octet-stream")),
    GEOJSON("GeoJSON/Esri/Topo", listOf("geojson", "json"), listOf("application/geo+json", "application/json")),
    KML_KMZ("KML/KMZ Vector", listOf("kml", "kmz"), listOf("application/vnd.google-earth")),
    GPX("GPX Exchange", listOf("gpx"), listOf("application/gpx+xml")),
    DXF_DWG("AutoCAD (DXF/DWG)", listOf("dxf", "dwg"), listOf("application/dxf", "application/octet-stream")),
    DGN("MicroStation (DGN)", listOf("dgn"), listOf("application/octet-stream")),
    SHP("ESRI Shapefile (SHP)", listOf("shp"), listOf("application/x-shp", "application/octet-stream")),
    TAB_MIF("MapInfo (TAB/MIF)", listOf("tab", "mif"), listOf("application/octet-stream")),
    GTP_MDB_GML("gCadas/VietMap (GTP/MDB/GML)", listOf("gtp", "mdb", "gml"), listOf("application/octet-stream")),
    RASTER("Lớp phủ (TIF/JPG/PNG/PDF/KMZ)", listOf("tif", "tiff", "jpg", "jpeg", "png", "pdf", "kmz"), listOf("image/tiff", "image/jpeg", "image/png", "application/pdf")),
    TMS("Bản đồ TMS (EPSG:3857)", emptyList(), emptyList()),
    WMS("Bản đồ WMS (EPSG:3857)", emptyList(), emptyList())
}

fun GisLayerEntity.matchesCategory(category: GisImportType): Boolean {
    try {
        if (category == GisImportType.ALL) return true
        val fType = (fileType ?: "").uppercase()
        val fPath = (filePath ?: "").lowercase()
        val isCachedFile = fPath.contains("gis_cached_")

        return when (category) {
            GisImportType.ALL -> true
            GisImportType.MBTILES -> fType == "MBTILES" || fPath.endsWith(".mbtiles")
            GisImportType.GEOJSON -> !isCachedFile && (fType in listOf("GEOJSON", "JSON", "TOPOJSON", "ESRIJSON") || fPath.endsWith(".geojson") || fPath.endsWith(".json"))
            GisImportType.KML_KMZ -> fType in listOf("KML", "KMZ") || fPath.endsWith(".kml") || fPath.endsWith(".kmz") || fPath.contains("_kml.") || fPath.contains("_kmz.")
            GisImportType.GPX -> fType == "GPX" || fPath.endsWith(".gpx") || fPath.contains("_gpx.")
            GisImportType.DXF_DWG -> fType in listOf("DXF", "DWG") || fPath.endsWith(".dxf") || fPath.endsWith(".dwg") || fPath.contains("_dxf.") || fPath.contains("_dwg.")
            GisImportType.DGN -> fType == "DGN" || fPath.endsWith(".dgn") || fPath.contains("_dgn.")
            GisImportType.SHP -> fType == "SHP" || fPath.endsWith(".shp") || fPath.contains("_shp.")
            GisImportType.TAB_MIF -> fType in listOf("TAB", "MIF") || fPath.endsWith(".tab") || fPath.endsWith(".mif") || fPath.contains("_tab.") || fPath.contains("_mif.")
            GisImportType.GTP_MDB_GML -> fType in listOf("GTP", "MDB", "GML") || fPath.endsWith(".gtp") || fPath.contains("_gtp.")
            GisImportType.RASTER -> fType in listOf("RASTER", "TIF", "TIFF", "JPG", "JPEG", "PNG", "PDF") || fPath.endsWith(".tif") || fPath.endsWith(".tiff") || fPath.endsWith(".jpg") || fPath.endsWith(".png")
            GisImportType.TMS -> fType in listOf("TMS", "WMS_TMS")
            GisImportType.WMS -> fType in listOf("WMS", "WMS_TMS")
        }
    } catch (e: Exception) {
        return category == GisImportType.ALL
    }
}

private fun parseHexColor(colorHex: String?, defaultColor: Color = Color.Green): Color {
    if (colorHex.isNullOrBlank()) return defaultColor
    return try {
        Color(android.graphics.Color.parseColor(colorHex))
    } catch (e: Exception) {
        defaultColor
    }
}

private fun hasStorageScanPermission(context: android.content.Context): Boolean {
    return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
        Environment.isExternalStorageManager()
    } else {
        androidx.core.content.ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.READ_EXTERNAL_STORAGE
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
    }
}

private fun requestStorageScanPermission(context: android.content.Context) {
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
        try {
            val intent = android.content.Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                addCategory("android.intent.category.DEFAULT")
                data = android.net.Uri.parse("package:${context.packageName}")
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            try {
                val intent = android.content.Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION).apply {
                    addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            } catch (_: Exception) {}
        }
    } else if (context is android.app.Activity) {
        androidx.core.app.ActivityCompat.requestPermissions(
            context,
            arrayOf(android.Manifest.permission.READ_EXTERNAL_STORAGE, android.Manifest.permission.WRITE_EXTERNAL_STORAGE),
            1009
        )
    }
}

private fun scanDeviceForGisFiles(type: GisImportType, context: android.content.Context): List<File> {
    val results = LinkedHashMap<String, File>()
    val validExts = if (type == GisImportType.ALL) {
        GisImportType.ALL.extensions.toSet()
    } else {
        type.extensions.map { it.lowercase() }.toSet()
    }

    fun addIfValid(file: File) {
        try {
            if (!file.exists() || !file.isFile || file.length() <= 0L) return
            val fName = file.name
            if (fName.startsWith(".") || fName.startsWith("gis_cached_")) return
            val ext = file.extension.lowercase()
            if (validExts.contains(ext)) {
                results.putIfAbsent(file.absolutePath, file)
            }
        } catch (_: Exception) {}
    }

    try {
        val scanRoots = mutableListOf<File>()

        // 1. Thư mục ưu tiên phổ biến
        val pubDirs = listOf(
            Environment.DIRECTORY_DOWNLOADS,
            Environment.DIRECTORY_DOCUMENTS,
            Environment.DIRECTORY_DCIM,
            Environment.DIRECTORY_PICTURES
        )
        for (pub in pubDirs) {
            try {
                val d = Environment.getExternalStoragePublicDirectory(pub)
                if (d != null && d.exists()) scanRoots.add(d)
            } catch (_: Exception) {}
        }

        // 2. Toàn bộ bộ nhớ trong (Internal Storage root: /storage/emulated/0)
        val extRoot = try { Environment.getExternalStorageDirectory() } catch (_: Exception) { null }
        if (extRoot != null && extRoot.exists()) {
            val priorityNames = listOf("BaoVeRung", "Download", "Downloads", "Documents", "GIS", "BanDo", "MapInfo", "Shapefile", "Zalo", "Telegram")
            for (pName in priorityNames) {
                val pDir = File(extRoot, pName)
                if (pDir.exists()) scanRoots.add(pDir)
            }
            // Thêm chính gốc bộ nhớ trong để quét mọi thư mục người dùng tự tạo
            scanRoots.add(extRoot)
        }

        // 3. Các đường dẫn bộ nhớ chuẩn & Thẻ nhớ ngoài (SD Card)
        val fallbackPaths = listOf("/storage/emulated/0", "/sdcard")
        for (p in fallbackPaths) {
            val f = File(p)
            if (f.exists()) scanRoots.add(f)
        }
        try {
            context.getExternalFilesDirs(null)?.forEach { appExtDir ->
                if (appExtDir != null) {
                    if (appExtDir.exists()) scanRoots.add(appExtDir)
                    // Lùi lên 4 cấp từ .../Android/data/<pkg>/files để lấy gốc thẻ nhớ SD
                    var parent: File? = appExtDir
                    repeat(4) { parent = parent?.parentFile }
                    if (parent != null && parent!!.exists() && parent!!.canRead()) {
                        scanRoots.add(parent!!)
                    }
                }
            }
        } catch (_: Exception) {}

        val visitedDirs = mutableSetOf<String>()
        val skippedDirNames = setOf("proc", "sys", "dev", "acct", "config", "mnt", "obb", ".thumbnails", ".trash", "cache", "code_cache")

        fun recursiveScan(dir: File, depth: Int) {
            if (depth > 8) return
            val dirName = dir.name
            if (dirName.startsWith(".") && depth > 0) return
            if (skippedDirNames.contains(dirName.lowercase())) return

            val absPath = dir.absolutePath
            // Bỏ qua Android/data và Android/obb của hệ thống (trừ thư mục riêng của ứng dụng)
            if (absPath.contains("/Android/data", ignoreCase = true) && !absPath.contains(context.packageName, ignoreCase = true)) return
            if (absPath.contains("/Android/obb", ignoreCase = true)) return

            val canonicalPath = try { dir.canonicalPath } catch (_: Exception) { absPath }
            if (!visitedDirs.add(canonicalPath)) return

            val children = try { dir.listFiles() } catch (_: Exception) { null } ?: return
            for (child in children) {
                try {
                    val cName = child.name
                    if (cName.startsWith(".")) continue
                    if (child.isDirectory) {
                        if (cName.equals("Android", ignoreCase = true) && depth == 0) {
                            // Không đi sâu vào thư mục hệ thống /storage/emulated/0/Android
                            continue
                        }
                        recursiveScan(child, depth + 1)
                    } else {
                        addIfValid(child)
                    }
                } catch (_: Exception) {}
            }
        }

        for (rootDir in scanRoots) {
            recursiveScan(rootDir, 0)
        }

        // 4. Quét bổ sung qua MediaStore.Files (hữu ích trên Android 10-14 cho các tệp trong Download/Documents)
        try {
            val projection = arrayOf(android.provider.MediaStore.Files.FileColumns.DATA)
            val uri = android.provider.MediaStore.Files.getContentUri("external")
            context.contentResolver.query(
                uri,
                projection,
                null,
                null,
                "${android.provider.MediaStore.Files.FileColumns.DATE_MODIFIED} DESC"
            )?.use { cursor ->
                val dataIdx = cursor.getColumnIndex(android.provider.MediaStore.Files.FileColumns.DATA)
                if (dataIdx != -1) {
                    var count = 0
                    while (cursor.moveToNext() && count < 2000) {
                        count++
                        val path = cursor.getString(dataIdx)
                        if (!path.isNullOrBlank()) {
                            addIfValid(File(path))
                        }
                    }
                }
            }
        } catch (_: Exception) {}

    } catch (e: Exception) {
        android.util.Log.e("GisLayersScreen", "Error scanning device: ${e.message}")
    }
    return results.values.sortedByDescending { it.lastModified() }.take(500)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AttributeSearchDialog(
    onSearch: suspend (query: String) -> List<GisFeature>,
    onSelectFeature: (GisFeature) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<GisFeature>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.fillMaxWidth(0.92f),
        title = { Text("TÌM KIẾM THUỘC TÍNH BẢN ĐỒ", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = {
            Column(modifier = Modifier.fillMaxWidth().heightIn(max = 400.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = {
                        query = it
                        if (it.length >= 2) {
                            isSearching = true
                            coroutineScope.launch {
                                results = onSearch(it)
                                isSearching = false
                            }
                        } else {
                            results = emptyList()
                        }
                    },
                    label = { Text("Nhập từ khóa thuộc tính...") },
                    placeholder = { Text("VD: Tên lô, khoảnh, tiểu khu, chủ rừng...") },
                    modifier = Modifier.fillMaxWidth(),
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = ""; results = emptyList() }) {
                                Icon(Icons.Default.Clear, null)
                            }
                        }
                    }
                )

                Spacer(modifier = Modifier.height(8.dp))

                if (isSearching) {
                    Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    }
                } else if (results.isEmpty() && query.length >= 2) {
                    Text("Không tìm thấy đối tượng nào khớp.", fontSize = 12.sp, color = Color.Gray, modifier = Modifier.padding(16.dp))
                } else {
                    LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f)) {
                        itemsIndexed(results, key = { index, feat -> "${feat.id}_$index" }) { index, feat ->
                            val attrSummary = feat.attributes.entries.take(3).joinToString(" | ") { "${it.key}: ${it.value}" }
                            ListItem(
                                headlineContent = { Text(feat.id, fontWeight = FontWeight.Bold, fontSize = 13.sp) },
                                supportingContent = { Text(attrSummary.ifEmpty { "Không có thuộc tính" }, fontSize = 11.sp, color = Color.Gray) },
                                leadingContent = {
                                    Icon(
                                        imageVector = when (feat.shapeType) {
                                            com.baoverung.app.data.model.GisShapeType.POINT -> Icons.Default.Place
                                            com.baoverung.app.data.model.GisShapeType.LINE -> Icons.Default.Timeline
                                            com.baoverung.app.data.model.GisShapeType.POLYGON -> Icons.Default.Hexagon
                                        },
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                },
                                modifier = Modifier.clickable {
                                    onSelectFeature(feat)
                                }
                            )
                            HorizontalDivider(thickness = 0.5.dp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("ĐÓNG") }
        }
    )
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun GisLayersScreen(
    gisLayers: List<GisLayerEntity>,
    isActivated: Boolean = true,
    onRequireActivation: (String) -> Unit = {},
    onToggleVisibility: (GisLayerEntity) -> Unit,
    onUpdateOpacity: (GisLayerEntity, Float) -> Unit,
    onMoveLayerUp: (GisLayerEntity) -> Unit,
    onMoveLayerDown: (GisLayerEntity) -> Unit,
    onEditLayerCoordSys: (Long, Double, Int) -> Unit,
    onZoomToLayer: (GisLayerEntity) -> Unit,
    onFitToAll: () -> Unit = {},
    onUpdateName: (Long, String) -> Unit,
    onUpdateLabelColumn: (Long, String?) -> Unit,
    getLayerFieldNames: suspend (GisLayerEntity) -> List<String>,
    getSampleAttributes: suspend (GisLayerEntity) -> Map<String, String> = { emptyMap() },
    onAddGisLayer: (name: String, fileType: String, filePath: String, cm: Double, zd: Int, labelColumn: String?) -> Unit,
    onDeleteGisLayer: (Long) -> Unit,
    onDeleteAllGisLayers: () -> Unit = {},
    onImportGisLayer: (source: Any) -> Unit,
    onFinalizeImport: (Double, Int, String?) -> Unit = { _, _, _ -> },
    onConfirmImportWithCoordSys: (Double, Int) -> Unit = { _, _ -> },
    onCancelImport: () -> Unit = {},
    importState: MainViewModel.ImportState = MainViewModel.ImportState(),
    onRefreshLayer: (Long) -> Unit = {},
    onUpdateColors: (Long, String, String) -> Unit = { _, _, _ -> },
    onUpdateStyle: (id: Long, pointColor: String, pointSize: Float, strokeColor: String, strokeWidth: Float, strokeStyle: String, fillColor: String, opacity: Float, colorMode: String, colorColumn: String?) -> Unit = { _, _, _, _, _, _, _, _, _, _ -> },
    onSearchAttributes: suspend (query: String) -> List<GisFeature> = { emptyList() },
    onSelectFeatureFromSearch: (GisFeature) -> Unit = {},
    onGetLayerAttributeTable: suspend (Long) -> com.baoverung.app.data.model.AttributeTableData = { com.baoverung.app.data.model.AttributeTableData() },
    onNavigateToFeature: (Double, Double, String) -> Unit = { _, _, _ -> },
    onClearNewlyImportedLayer: () -> Unit = {},
    driveDownloadState: MainViewModel.DriveDownloadState = MainViewModel.DriveDownloadState(),
    onFetchDriveGisFiles: () -> Unit = {},
    onDownloadDriveGisFiles: (List<com.baoverung.app.gis.GoogleDriveFolderDownloader.DriveGisEntry>) -> Unit = {},
    onCancelDriveDownload: () -> Unit = {},
    onZoomToLayerById: (Long) -> Unit = {},
    onBack: () -> Unit
) {
    var selectedCategory by remember { mutableStateOf<GisImportType>(GisImportType.ALL) }
    var scannedFiles by remember { mutableStateOf<List<File>>(emptyList()) }
    var isScanning by remember { mutableStateOf(false) }
    var showAddFileDialog by remember { mutableStateOf(false) }
    var showDriveDownloadDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current

    var layerToRename by remember { mutableStateOf<GisLayerEntity?>(null) }
    var layerToLabel by remember { mutableStateOf<GisLayerEntity?>(null) }
    var layerToShowInfo by remember { mutableStateOf<GisLayerEntity?>(null) }
    var layerToStyle by remember { mutableStateOf<GisLayerEntity?>(null) }
    var layerToEditCoordSys by remember { mutableStateOf<GisLayerEntity?>(null) }
    var layerForAttributeTable by remember { mutableStateOf<GisLayerEntity?>(null) }
    var showAttributeSearch by remember { mutableStateOf(false) }
    var showDeleteAllConfirmDialog by remember { mutableStateOf(false) }

    var rescanTrigger by remember { mutableIntStateOf(0) }
    var hasStoragePerm by remember { mutableStateOf(hasStorageScanPermission(context)) }

    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                val nowGranted = hasStorageScanPermission(context)
                if (nowGranted != hasStoragePerm) {
                    hasStoragePerm = nowGranted
                    if (nowGranted && showAddFileDialog) {
                        rescanTrigger++
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val manualFilePickerLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri: android.net.Uri? ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Throwable) {}
            val displayName = try {
                context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                }
            } catch (_: Throwable) { null } ?: uri.lastPathSegment ?: uri.toString()
            val isMbtiles = displayName.lowercase().endsWith(".mbtiles")
            if (!isActivated && !isMbtiles) {
                showAddFileDialog = false
                onRequireActivation("Chế độ cơ bản chỉ cho phép thêm lớp GIS ngoại tuyến .mbtiles. Nhập mã Key để mở khóa các định dạng khác.")
            } else {
                showAddFileDialog = false
                onImportGisLayer(uri)
            }
        }
    }

    LaunchedEffect(selectedCategory, showAddFileDialog, rescanTrigger) {
        if (showAddFileDialog && selectedCategory != GisImportType.TMS && selectedCategory != GisImportType.WMS) {
            hasStoragePerm = hasStorageScanPermission(context)
            isScanning = true
            try {
                withContext(Dispatchers.IO) {
                    val files = scanDeviceForGisFiles(selectedCategory, context)
                    withContext(Dispatchers.Main) {
                        scannedFiles = files
                        isScanning = false
                    }
                }
            } catch (e: Exception) {
                scannedFiles = emptyList()
                isScanning = false
            }
        }
    }

    var isNewlyImportedLabelFlow by remember { mutableStateOf(false) }

    LaunchedEffect(importState.newlyImportedLayer) {
        val newLayer = importState.newlyImportedLayer
        if (newLayer != null) {
            onClearNewlyImportedLayer()
            if (newLayer.fileType !in listOf("MBTILES", "SQLITE", "RASTER", "WMS", "TMS", "WMS_TMS")) {
                isNewlyImportedLabelFlow = true
                layerToLabel = newLayer
            }
        }
    }

    var onlineUrl by remember { mutableStateOf("") }
    var onlineName by remember { mutableStateOf("") }

    val filteredGisLayers = remember(gisLayers, selectedCategory) {
        try {
            gisLayers.filterNotNull().filter { it.matchesCategory(selectedCategory) }
        } catch (e: Exception) {
            emptyList()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Surface(
                color = Color(0xFF0F172A),
                shadowElevation = 4.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth().statusBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại", tint = Color.White)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("QUẢN LÝ LỚP BẢN ĐỒ (GIS)", fontWeight = FontWeight.Black, fontSize = 15.sp, color = Color.White)
                            Text("${gisLayers.size} lớp đã nạp • Chạm để bật/tắt hoặc chỉnh kiểu", fontSize = 10.5.sp, color = Color(0xFF94A3B8))
                        }
                        IconButton(onClick = { showAddFileDialog = true }) {
                            Icon(Icons.Default.AddCircle, contentDescription = "Thêm tệp GIS", tint = Color(0xFF34D399))
                        }
                        IconButton(onClick = { showAttributeSearch = true }) {
                            Icon(Icons.Default.Search, contentDescription = "Tìm thuộc tính", tint = Color.White)
                        }
                        IconButton(onClick = onFitToAll) {
                            Icon(Icons.Default.Refresh, contentDescription = "Vừa màn hình (Fit All)", tint = Color(0xFF38BDF8))
                        }
                    }

                    // Thanh chọn định dạng đồng bộ với tab Dữ liệu
                    androidx.compose.foundation.lazy.LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(GisImportType.entries.size) { index ->
                            val type = GisImportType.entries[index]
                            val categoryCount = try {
                                gisLayers.filterNotNull().count { it.matchesCategory(type) }
                            } catch (e: Throwable) { 0 }
                            val labelText = if (categoryCount > 0) "${type.displayName} ($categoryCount)" else type.displayName
                            val isSelected = selectedCategory == type
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) Color(0xFF10B981) else Color(0xFF1E293B),
                                border = if (isSelected) null else BorderStroke(1.dp, Color(0xFF334155)),
                                modifier = Modifier.clickable { selectedCategory = type }
                            ) {
                                Text(
                                    text = labelText,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showAddFileDialog = true },
                icon = { Icon(Icons.Default.Add, contentDescription = "Thêm tệp GIS") },
                text = { Text("Thêm tệp GIS", fontWeight = FontWeight.Bold) },
                containerColor = Color(0xFF10B981),
                contentColor = Color.White
            )
        }
    ) { paddingValues: PaddingValues ->
        Column(modifier = Modifier.fillMaxSize().padding(paddingValues)) {

            // 2. Current Layer List Header
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "DANH SÁCH LỚP ĐANG MỞ (${filteredGisLayers.size})",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = {
                            if (!isActivated) {
                                onRequireActivation("Chức năng tải bản đồ GIS trực tuyến yêu cầu kích hoạt mã Key.")
                            } else {
                                showDriveDownloadDialog = true
                                onFetchDriveGisFiles()
                            }
                        },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            Icons.Default.CloudDownload,
                            contentDescription = "Tải bản đồ GIS trực tuyến",
                            tint = Color(0xFF10B981),
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    IconButton(
                        onClick = onFitToAll,
                        enabled = filteredGisLayers.isNotEmpty(),
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            Icons.Default.ZoomOutMap,
                            contentDescription = "Fit tất cả",
                            tint = if (filteredGisLayers.isNotEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = { showDeleteAllConfirmDialog = true },
                        enabled = gisLayers.isNotEmpty(),
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            Icons.Default.DeleteSweep,
                            contentDescription = "Xóa tất cả file GIS",
                            tint = if (gisLayers.isNotEmpty()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            if (showDeleteAllConfirmDialog) {
                AlertDialog(
                    onDismissRequest = { showDeleteAllConfirmDialog = false },
                    icon = { Icon(Icons.Default.DeleteSweep, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                    title = { Text("Xóa tất cả lớp GIS?", fontWeight = FontWeight.Bold) },
                    text = { Text("Bạn có chắc muốn đóng và xóa toàn bộ ${gisLayers.size} lớp GIS đang mở không?") },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                showDeleteAllConfirmDialog = false
                                onDeleteAllGisLayers()
                            },
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                        ) {
                            Text("XÓA TẤT CẢ", fontWeight = FontWeight.Bold)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showDeleteAllConfirmDialog = false }) { Text("HỦY") }
                    }
                )
            }

            if (filteredGisLayers.isEmpty()) {
                EmptyGisCategoryGuide(
                    category = selectedCategory,
                    onAddClick = { showAddFileDialog = true }
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 80.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(
                        items = filteredGisLayers,
                        key = { index, layer -> "${layer.id}_$index" }
                    ) { index, layer ->
                        GisLayerItem(
                            layer = layer,
                            onToggleVisibility = { onToggleVisibility(layer) },
                            onUpdateOpacity = { onUpdateOpacity(layer, it) },
                            onMoveLayerUp = { onMoveLayerUp(layer) },
                            onMoveLayerDown = { onMoveLayerDown(layer) },
                            onZoomToLayer = { onZoomToLayer(layer) },
                            onRename = { layerToRename = layer },
                            onSetLabel = {
                                if (!isActivated) {
                                    onRequireActivation("Chức năng chọn nhãn lớp GIS yêu cầu kích hoạt mã Key.")
                                } else {
                                    layerToLabel = layer
                                }
                            },
                            onShowInfo = { layerToShowInfo = layer },
                            onOpenStyle = {
                                if (!isActivated) {
                                    onRequireActivation("Chức năng chỉnh Style lớp GIS yêu cầu kích hoạt mã Key.")
                                } else {
                                    layerToStyle = layer
                                }
                            },
                            onEditCoordSys = {
                                if (!isActivated) {
                                    onRequireActivation("Chức năng sửa hệ chiếu lớp GIS yêu cầu kích hoạt mã Key.")
                                } else {
                                    layerToEditCoordSys = layer
                                }
                            },
                            onOpenAttributeTable = { layerForAttributeTable = layer },
                            onDelete = { onDeleteGisLayer(layer.id) },
                            onRefresh = { onRefreshLayer(layer.id) },
                            onUpdateColors = { stroke, fill -> onUpdateColors(layer.id, stroke, fill) }
                        )
                    }
                }
            }
        }

        // Modal Dialog to Add GIS Files (Giao diện đồng bộ tối + Emerald)
        if (showAddFileDialog) {
            AlertDialog(
                onDismissRequest = { showAddFileDialog = false },
                containerColor = Color(0xFF0F172A),
                titleContentColor = Color.White,
                textContentColor = Color.White,
                shape = RoundedCornerShape(22.dp),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.AddCircle, null, tint = Color(0xFF34D399))
                        Text("CHỌN TỆP GIS VÀO BẢN ĐỒ", fontWeight = FontWeight.Black, fontSize = 15.sp, color = Color.White)
                    }
                },
                text = {
                    Column(modifier = Modifier.fillMaxWidth().heightIn(max = 400.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(bottom = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            GisImportType.entries.forEach { type ->
                                FilterChip(
                                    selected = selectedCategory == type,
                                    onClick = { selectedCategory = type },
                                    label = { Text(type.displayName, fontSize = 11.sp) }
                                )
                            }
                        }

                        if (selectedCategory == GisImportType.TMS || selectedCategory == GisImportType.WMS) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Thêm nguồn bản đồ trực tuyến", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                OutlinedTextField(
                                    value = onlineName,
                                    onValueChange = { onlineName = it },
                                    label = { Text("Tên lớp bản đồ") },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = onlineUrl,
                                    onValueChange = { onlineUrl = it },
                                    label = { Text("Đường dẫn URL (${selectedCategory.name})") },
                                    placeholder = { Text("https://example.com/tile/{z}/{x}/{y}.png") },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Button(
                                    onClick = {
                                        if (!isActivated) {
                                            showAddFileDialog = false
                                            onRequireActivation("Thêm lớp bản đồ trực tuyến TMS/WMS yêu cầu kích hoạt mã Key.")
                                        } else if (onlineUrl.isNotBlank() && onlineName.isNotBlank()) {
                                            val layerType = if (selectedCategory == GisImportType.WMS) "WMS" else "TMS"
                                            onAddGisLayer(onlineName, layerType, onlineUrl, 107.75, 3, null)
                                            onlineUrl = ""
                                            onlineName = ""
                                            showAddFileDialog = false
                                        }
                                    },
                                    modifier = Modifier.align(Alignment.End)
                                ) {
                                    Text("THÊM LỚP")
                                }
                            }
                        } else {
                            if (!hasStoragePerm) {
                                Surface(
                                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Default.FolderOff, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                        Text(
                                            "Chưa cấp quyền truy cập bộ nhớ để quét tệp GIS.",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.weight(1f)
                                        )
                                        TextButton(
                                            onClick = { requestStorageScanPermission(context) },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Text("CẤP QUYỀN", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "TỆP KHẢ DỤNG (${scannedFiles.size})",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.weight(1f))
                                if (isScanning) {
                                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                } else {
                                    IconButton(
                                        onClick = { rescanTrigger++ },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(Icons.Default.Refresh, contentDescription = "Quét lại", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(4.dp))

                            if (scannedFiles.isEmpty() && !isScanning) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        "Không tìm thấy tệp nào ở định dạng này.",
                                        fontSize = 12.sp,
                                        color = Color.Gray
                                    )
                                    OutlinedButton(
                                        onClick = { manualFilePickerLauncher.launch(arrayOf("*/*")) },
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Icon(Icons.Default.FolderOpen, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("CHỌN TỆP TỪ BỘ NHỚ MÁY", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            } else {
                                LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f)) {
                                    itemsIndexed(scannedFiles, key = { index, file -> "${file.absolutePath}_$index" }) { index, file ->
                                        ListItem(
                                            headlineContent = { Text(file.name, fontSize = 13.sp, fontWeight = FontWeight.Medium) },
                                            supportingContent = { Text(file.absolutePath, fontSize = 10.sp, color = Color.Gray) },
                                            leadingContent = {
                                                Icon(
                                                    imageVector = when (file.extension.lowercase()) {
                                                        "mbtiles" -> Icons.Default.Layers
                                                        "shp" -> Icons.Default.Place
                                                        "tab", "mif" -> Icons.Default.Map
                                                        "kml", "kmz" -> Icons.Default.Public
                                                        else -> Icons.AutoMirrored.Filled.InsertDriveFile
                                                    },
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            },
                                            modifier = Modifier.clickable {
                                                val ext = file.extension.lowercase()
                                                val parent = file.parentFile
                                                val base = file.nameWithoutExtension

                                                val checkExists: (String) -> Boolean = { e ->
                                                    try {
                                                        val target = "$base.$e".lowercase()
                                                        parent?.listFiles()?.any { it.name.lowercase() == target } == true
                                                    } catch (ex: Exception) { true }
                                                }

                                                if (ext == "shp") {
                                                    val required = listOf("shp", "dbf", "shx")
                                                    val missing = required.filter { e -> !checkExists(e) }
                                                    if (missing.isNotEmpty()) {
                                                        android.widget.Toast.makeText(context, "Thiếu tệp đi kèm của Shapefile (.SHP, .DBF, .SHX). Thiếu: ${missing.joinToString()}", android.widget.Toast.LENGTH_LONG).show()
                                                        return@clickable
                                                    }
                                                } else if (ext == "tab") {
                                                    val required = listOf("tab", "dat", "map", "id")
                                                    val missing = required.filter { e -> !checkExists(e) }
                                                    if (missing.isNotEmpty()) {
                                                        android.widget.Toast.makeText(context, "Thiếu tệp đi kèm của MapInfo (.TAB, .DAT, .MAP, .ID). Thiếu: ${missing.joinToString()}", android.widget.Toast.LENGTH_LONG).show()
                                                        return@clickable
                                                    }
                                                }
                                                if (!isActivated && ext != "mbtiles") {
                                                    showAddFileDialog = false
                                                    onRequireActivation("Chế độ cơ bản chỉ cho phép thêm lớp GIS ngoại tuyến .mbtiles. Nhập mã Key để mở khóa định dạng .${ext.uppercase()}.")
                                                    return@clickable
                                                }
                                                showAddFileDialog = false
                                                onImportGisLayer(file)
                                            },
                                            trailingContent = {
                                                Icon(Icons.Default.AddCircle, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (selectedCategory != GisImportType.TMS && selectedCategory != GisImportType.WMS) {
                            Button(
                                onClick = { manualFilePickerLauncher.launch(arrayOf("*/*")) },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.FolderOpen, null, modifier = Modifier.size(16.dp), tint = Color.White)
                                Spacer(Modifier.width(4.dp))
                                Text("DUYỆT TỆP", fontWeight = FontWeight.Bold, color = Color.White)
                            }
                        }
                        OutlinedButton(
                            onClick = { showAddFileDialog = false },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, Color(0xFF475569))
                        ) {
                            Text("ĐÓNG", color = Color(0xFFCBD5E1))
                        }
                    }
                }
            )
        }

        // Coordinate Reference System (SRS) Selection Dialog
        if (importState.showCoordSysConfirmDialog) {
            GisCoordSysSelectionDialog(
                title = "CHỌN HỆ CHIẾU NẠP TỆP GIS",
                targetName = importState.fileName,
                initialCm = importState.suggestedCm,
                initialZd = importState.suggestedZd,
                confirmButtonText = "XÁC NHẬN NẠP NGAY",
                onDismiss = onCancelImport,
                onConfirm = { cm, zd -> onConfirmImportWithCoordSys(cm, zd) }
            )
        }

        // Loading Progress Dialog (2-Phase)
        if (importState.isFullLoading || importState.isMetadataScan) {
            val phaseTitle = if (importState.isMetadataScan) {
                "Đang phân tích dữ liệu GIS..."
            } else if (importState.loadingPhase == 2) {
                "Giai đoạn 2/2: Đang nạp nhãn thuộc tính & Level..."
            } else {
                "Giai đoạn 1/2: Đang nạp đối tượng vector..."
            }

            Dialog(
                onDismissRequest = { },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Box(
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth(0.90f)
                            .wrapContentHeight(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 10.dp)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(22.dp).fillMaxWidth()
                        ) {
                            Text(
                                phaseTitle,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = MaterialTheme.colorScheme.primary,
                                textAlign = TextAlign.Center
                            )
                            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                            CircularProgressIndicator(
                                modifier = Modifier.size(52.dp),
                                strokeWidth = 4.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                importState.fileName,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(10.dp))

                            if (importState.loadingPhase == 2) {
                                Text(
                                    text = "Đã nạp: ${importState.currentLabelProgress} / ${importState.totalLabelCount} nhãn thuộc tính",
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontSize = 14.sp,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                LinearProgressIndicator(
                                    progress = { 1f },
                                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
                                )
                                Text("100% - Đã liên kết bảng thuộc tính & Level DGN", fontSize = 12.sp, color = Color.Gray, modifier = Modifier.padding(top = 4.dp), textAlign = TextAlign.Center)
                            } else if (importState.totalCount > 0) {
                                Text(
                                    text = "Đã nạp: ${importState.currentProgress} / ${importState.totalCount} đối tượng",
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontSize = 14.sp,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                val safeTotal = if (importState.totalCount > 0) importState.totalCount.toFloat() else 1f
                                val ratio = (importState.currentProgress.toFloat() / safeTotal).coerceIn(0f, 1f)
                                LinearProgressIndicator(
                                    progress = { ratio },
                                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
                                )
                                Text("${(ratio * 100).toInt()}%", fontSize = 12.sp, color = Color.Gray, modifier = Modifier.padding(top = 4.dp), textAlign = TextAlign.Center)
                            } else {
                                Text(
                                    text = "Đã nạp: ${importState.currentProgress} đối tượng",
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontSize = 14.sp,
                                    textAlign = TextAlign.Center
                                )
                            }

                            Spacer(modifier = Modifier.height(16.dp))
                            TextButton(
                                onClick = onCancelImport,
                                modifier = Modifier.align(Alignment.End)
                            ) {
                                Text("HỦY NẠP", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        if (importState.errorMessage != null) {
            AlertDialog(
                onDismissRequest = onCancelImport,
                title = { Text("LỖI NẠP DỮ LIỆU", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold) },
                text = { Text(importState.errorMessage ?: "") },
                confirmButton = {
                    Button(onClick = onCancelImport, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)) { Text("ĐÓNG") }
                }
            )
        }

        layerToStyle?.let { layer ->
            GisLayerStyleDialog(
                layer = layer,
                getLayerFieldNames = getLayerFieldNames,
                onDismiss = { layerToStyle = null },
                onSaveStyle = { id, pCol, pSize, sCol, sWidth, sStyle, fCol, opacity, cMode, cCol ->
                    onUpdateStyle(id, pCol, pSize, sCol, sWidth, sStyle, fCol, opacity, cMode, cCol)
                }
            )
        }

        layerToRename?.let { layer ->
            var newName by remember { mutableStateOf(layer.name) }
            AlertDialog(
                onDismissRequest = { layerToRename = null },
                title = { Text("Đổi tên lớp") },
                text = {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("Tên mới") },
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        onUpdateName(layer.id, newName)
                        layerToRename = null
                    }) { Text("CẬP NHẬT") }
                },
                dismissButton = {
                    TextButton(onClick = { layerToRename = null }) { Text("HỦY") }
                }
            )
        }

        layerToLabel?.let { layer ->
            var fieldNames by remember(layer) { mutableStateOf<List<String>>(emptyList()) }
            var sampleAttrs by remember(layer) { mutableStateOf<Map<String, String>>(emptyMap()) }
            var fieldSearchQuery by remember(layer) { mutableStateOf("") }

            LaunchedEffect(layer) {
                try {
                    fieldNames = getLayerFieldNames(layer)
                } catch (e: Exception) {
                    fieldNames = emptyList()
                }
                try {
                    sampleAttrs = getSampleAttributes(layer)
                } catch (e: Exception) {
                    sampleAttrs = emptyMap()
                }
            }
            
            val initLabel = layer.labelColumn?.trim() ?: ""
            val isDual = initLabel.contains(" / ")
            val initMode = when {
                initLabel.isBlank() -> 1
                isDual -> 2
                else -> 1
            }
            val fieldRegex = "\\{([^}]+)\\}".toRegex()
            val initSingle = if (!isDual && initLabel.isNotBlank()) {
                val matches = fieldRegex.findAll(initLabel).map { it.groupValues[1] }.toList()
                if (matches.isNotEmpty()) matches else listOf(initLabel)
            } else emptyList()

            val initNum = if (isDual) {
                val numPart = initLabel.split(" / ", limit = 2).getOrNull(0)?.trim() ?: ""
                val matches = fieldRegex.findAll(numPart).map { it.groupValues[1] }.toList()
                if (matches.isNotEmpty()) matches else if (numPart.isNotBlank()) listOf(numPart) else emptyList()
            } else emptyList()

            val initDen = if (isDual) {
                val denPart = initLabel.split(" / ", limit = 2).getOrNull(1)?.trim() ?: ""
                val matches = fieldRegex.findAll(denPart).map { it.groupValues[1] }.toList()
                if (matches.isNotEmpty()) matches else if (denPart.isNotBlank()) listOf(denPart) else emptyList()
            } else emptyList()

            var singleFields by remember(layer) { mutableStateOf<List<String>>(initSingle) }
            var numFields by remember(layer) { mutableStateOf<List<String>>(initNum) }
            var denFields by remember(layer) { mutableStateOf<List<String>>(initDen) }
            // labelMode: 0 = Tắt nhãn, 1 = Nhãn đơn, 2 = Nhãn Kép Phân Số
            var labelMode by remember(layer) { mutableIntStateOf(initMode) }

            val filteredFields = remember(fieldNames, fieldSearchQuery) {
                val distinct = fieldNames.distinct()
                if (fieldSearchQuery.isBlank()) distinct
                else distinct.filter { it.contains(fieldSearchQuery.trim(), ignoreCase = true) }
            }

            fun resolveSampleValue(fields: List<String>, fallbackHint: String): String {
                if (fields.isEmpty()) return fallbackHint
                return fields.joinToString(" - ") { f ->
                    val realVal = sampleAttrs.entries.firstOrNull { it.key.equals(f, ignoreCase = true) }?.value?.takeIf { it.isNotBlank() }
                    if (realVal != null) "$realVal" else "{$f}"
                }
            }

            Dialog(
                onDismissRequest = {
                    isNewlyImportedLabelFlow = false
                    layerToLabel = null
                },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Box(
                    modifier = Modifier.fillMaxSize().padding(14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth(0.95f)
                            .fillMaxHeight(0.88f),
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 12.dp)
                    ) {
                        Column(modifier = Modifier.fillMaxSize().padding(18.dp)) {
                            // Header
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = CircleShape,
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.Label, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                    }
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("THIẾT LẬP NHÃN BẢN ĐỒ", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                                    Text(
                                        "Lớp: ${layer.name} • Tự động nạp lại ngay",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(onClick = {
                                    isNewlyImportedLabelFlow = false
                                    layerToLabel = null
                                }) {
                                    Icon(Icons.Default.Close, null)
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            // Live Visual Preview Card on simulated satellite map background
                            Surface(
                                color = Color(0xFF1B3A24),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, Color(0xFF4CAF50).copy(alpha = 0.6f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp, horizontal = 14.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        "XEM TRƯỚC NHÃN TRÊN BẢN ĐỒ (KHÔNG GIỚI HẠN ĐỘ DÀI)",
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFFA5D6A7)
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    when (labelMode) {
                                        0 -> {
                                            Text(
                                                "Đang tắt nhãn (Không hiển thị chữ trên lô)",
                                                fontSize = 12.sp,
                                                color = Color.White.copy(alpha = 0.7f),
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                        1 -> {
                                            val previewStr = resolveSampleValue(singleFields, "Chưa chọn cột nhãn đơn")
                                            Surface(
                                                color = Color.Black.copy(alpha = 0.55f),
                                                shape = RoundedCornerShape(8.dp),
                                                border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.35f))
                                            ) {
                                                Text(
                                                    text = previewStr,
                                                    color = Color.White,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    fontSize = 13.sp,
                                                    textAlign = TextAlign.Center,
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                                )
                                            }
                                        }
                                        else -> {
                                            val topPreview = resolveSampleValue(numFields, "(Chưa chọn Tử số)")
                                            val bottomPreview = resolveSampleValue(denFields, "(Chưa chọn Mẫu số)")
                                            Surface(
                                                color = Color.Black.copy(alpha = 0.6f),
                                                shape = RoundedCornerShape(10.dp),
                                                border = BorderStroke(0.8.dp, Color(0xFFFFD54F).copy(alpha = 0.6f))
                                            ) {
                                                Column(
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp).width(IntrinsicSize.Max)
                                                ) {
                                                    Text(
                                                        text = topPreview,
                                                        color = Color.White,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        fontSize = 13.sp,
                                                        textAlign = TextAlign.Center
                                                    )
                                                    Box(
                                                        modifier = Modifier
                                                            .padding(vertical = 3.dp)
                                                            .fillMaxWidth()
                                                            .height(1.8.dp)
                                                            .background(Color(0xFFFFEB3B))
                                                    )
                                                    Text(
                                                        text = bottomPreview,
                                                        color = Color(0xFFFFF59D),
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 13.sp,
                                                        textAlign = TextAlign.Center
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            // 3 Mode selector tabs
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(
                                    0 to "Tắt nhãn",
                                    1 to "1. Nhãn Đơn",
                                    2 to "2. Nhãn Kép Phân Số"
                                ).forEach { (mode, title) ->
                                    val selected = labelMode == mode
                                    Surface(
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .weight(if (mode == 2) 1.35f else 1f)
                                            .clickable {
                                                labelMode = mode
                                                if (mode == 0) {
                                                    singleFields = emptyList()
                                                    numFields = emptyList()
                                                    denFields = emptyList()
                                                }
                                            }
                                    ) {
                                        Text(
                                            text = title,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.padding(vertical = 9.dp, horizontal = 4.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            if (labelMode != 0 && fieldNames.size > 6) {
                                OutlinedTextField(
                                    value = fieldSearchQuery,
                                    onValueChange = { fieldSearchQuery = it },
                                    placeholder = { Text("Lọc nhanh tên trường thuộc tính...", fontSize = 12.sp) },
                                    leadingIcon = { Icon(Icons.Default.Search, null, modifier = Modifier.size(18.dp)) },
                                    trailingIcon = {
                                        if (fieldSearchQuery.isNotEmpty()) {
                                            IconButton(onClick = { fieldSearchQuery = "" }) {
                                                Icon(Icons.Default.Clear, null, modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                            }

                            // Scrollable field selection body
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (labelMode == 0) {
                                    Card(
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(14.dp)) {
                                            Text("Đã chọn: Tắt hiển thị nhãn", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                "Các đối tượng của lớp này sẽ chỉ hiển thị hình học (Điểm/Đường/Vùng) mà không vẽ chữ lên bản đồ, giúp bản đồ thoáng hơn.",
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                } else if (labelMode == 1) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            "Chọn các cột ghép vào Nhãn Đơn (theo thứ tự bấm):",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (singleFields.isNotEmpty()) {
                                            IconButton(
                                                onClick = { singleFields = emptyList() },
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Icon(
                                                    Icons.Default.DeleteSweep,
                                                    contentDescription = "Xóa chọn",
                                                    tint = MaterialTheme.colorScheme.error,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }

                                    if (filteredFields.isEmpty()) {
                                        Text("Không tìm thấy trường thuộc tính nào trong tệp.", fontSize = 12.sp, color = Color.Gray)
                                    } else {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            filteredFields.forEach { field ->
                                                val orderIdx = singleFields.indexOf(field)
                                                val isSel = orderIdx >= 0
                                                val sampleVal = sampleAttrs[field]?.takeIf { it.isNotBlank() }
                                                FilterChip(
                                                    selected = isSel,
                                                    onClick = {
                                                        singleFields = if (isSel) singleFields - field else singleFields + field
                                                    },
                                                    label = {
                                                        Text(
                                                            text = if (isSel) "${orderIdx + 1}. $field" else if (sampleVal != null) "$field ($sampleVal)" else field,
                                                            fontSize = 11.sp,
                                                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal
                                                        )
                                                    }
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    // Dual Fraction Mode (Tử số / Mẫu số)
                                    Card(
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)),
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(10.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    "1. CỘT TỬ SỐ (NẰM TRÊN GẠCH NGANG):",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                                if (numFields.isNotEmpty()) {
                                                    Text(
                                                        "Xóa tử số",
                                                        fontSize = 11.sp,
                                                        color = MaterialTheme.colorScheme.error,
                                                        fontWeight = FontWeight.Bold,
                                                        modifier = Modifier.clickable { numFields = emptyList() }
                                                    )
                                                }
                                            }
                                            Text(
                                                text = if (numFields.isEmpty()) "Chưa chọn cột Tử số" else "Tử số: ${numFields.joinToString(" - ")}",
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(vertical = 4.dp)
                                            )
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                filteredFields.forEach { field ->
                                                    val orderIdx = numFields.indexOf(field)
                                                    val isSel = orderIdx >= 0
                                                    val sampleVal = sampleAttrs[field]?.takeIf { it.isNotBlank() }
                                                    FilterChip(
                                                        selected = isSel,
                                                        onClick = {
                                                            numFields = if (isSel) numFields - field else numFields + field
                                                        },
                                                        label = {
                                                            Text(
                                                                text = if (isSel) "${orderIdx + 1}. $field" else if (sampleVal != null) "$field ($sampleVal)" else field,
                                                                fontSize = 11.sp,
                                                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal
                                                            )
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    Card(
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f)),
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(10.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    "2. CỘT MẪU SỐ (NẰM DƯỚI GẠCH NGANG):",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = MaterialTheme.colorScheme.secondary
                                                )
                                                if (denFields.isNotEmpty()) {
                                                    Text(
                                                        "Xóa mẫu số",
                                                        fontSize = 11.sp,
                                                        color = MaterialTheme.colorScheme.error,
                                                        fontWeight = FontWeight.Bold,
                                                        modifier = Modifier.clickable { denFields = emptyList() }
                                                    )
                                                }
                                            }
                                            Text(
                                                text = if (denFields.isEmpty()) "Chưa chọn cột Mẫu số" else "Mẫu số: ${denFields.joinToString(" - ")}",
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(vertical = 4.dp)
                                            )
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                filteredFields.forEach { field ->
                                                    val orderIdx = denFields.indexOf(field)
                                                    val isSel = orderIdx >= 0
                                                    val sampleVal = sampleAttrs[field]?.takeIf { it.isNotBlank() }
                                                    FilterChip(
                                                        selected = isSel,
                                                        onClick = {
                                                            denFields = if (isSel) denFields - field else denFields + field
                                                        },
                                                        label = {
                                                            Text(
                                                                text = if (isSel) "${orderIdx + 1}. $field" else if (sampleVal != null) "$field ($sampleVal)" else field,
                                                                fontSize = 11.sp,
                                                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal
                                                            )
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                            Row(
                                horizontalArrangement = Arrangement.End,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                TextButton(onClick = {
                                    val wasNewImport = isNewlyImportedLabelFlow
                                    isNewlyImportedLabelFlow = false
                                    onUpdateLabelColumn(layer.id, null)
                                    layerToLabel = null
                                    if (wasNewImport) {
                                        onZoomToLayer(layer)
                                    }
                                }) { Text("TẮT NHÃN", fontWeight = FontWeight.Bold) }
                                Spacer(modifier = Modifier.width(8.dp))
                                Button(
                                    onClick = {
                                        val finalLabel = when (labelMode) {
                                            0 -> null
                                            1 -> if (singleFields.isNotEmpty()) singleFields.joinToString(" - ") { "{$it}" } else null
                                            else -> {
                                                val numStr = if (numFields.isNotEmpty()) numFields.joinToString(" - ") { "{$it}" } else ""
                                                val denStr = if (denFields.isNotEmpty()) denFields.joinToString(" - ") { "{$it}" } else ""
                                                if (numStr.isNotBlank() || denStr.isNotBlank()) {
                                                    "$numStr / $denStr"
                                                } else null
                                            }
                                        }
                                        val wasNewImport = isNewlyImportedLabelFlow
                                        isNewlyImportedLabelFlow = false
                                        onUpdateLabelColumn(layer.id, finalLabel)
                                        layerToLabel = null
                                        if (wasNewImport) {
                                            onZoomToLayer(layer)
                                        }
                                    },
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Default.Check, null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("ÁP DỤNG & NẠP LẠI NGAY", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }

        layerToShowInfo?.let { layer ->
            val isWgsLayer = layer.centralMeridian == 0.0 || layer.fileType in listOf("KML", "KMZ", "GEOJSON", "GPX", "MBTILES", "RASTER")
            AlertDialog(
                onDismissRequest = { layerToShowInfo = null },
                title = { Text("Thông tin lớp") },
                text = {
                    Column {
                        Text("Tên: ${layer.name}", fontWeight = FontWeight.Bold)
                        Text("Loại: ${layer.fileType}")
                        Text("Đường dẫn: ${layer.filePath}")
                        Text("Hệ chiếu: ${if (isWgsLayer) "WGS 84" else (layer.coordinateSystem ?: "VN2000")}")
                        if (!isWgsLayer) {
                            Text("Kinh tuyến trục: ${layer.centralMeridian}°")
                            Text("Múi chiếu: ${layer.zoneDegrees}°")
                        }
                        Text("Nhãn: ${layer.labelColumn ?: "Tắt"}")
                        Text("Style nét: ${layer.strokeStyle}, độ dày: ${layer.strokeWidth}")
                    }
                },
                confirmButton = {
                    TextButton(onClick = { layerToShowInfo = null }) { Text("ĐÓNG") }
                }
            )
        }

        layerToEditCoordSys?.let { layer ->
            GisCoordSysSelectionDialog(
                title = "THAY ĐỔI HỆ CHIẾU CHO LỚP GIS",
                targetName = layer.name,
                initialCm = layer.centralMeridian,
                initialZd = layer.zoneDegrees,
                confirmButtonText = "ÁP DỤNG & NẠP LẠI NGAY",
                onDismiss = { layerToEditCoordSys = null },
                onConfirm = { cm, zd ->
                    onEditLayerCoordSys(layer.id, cm, zd)
                    layerToEditCoordSys = null
                }
            )
        }

        if (showAttributeSearch) {
            AttributeSearchDialog(
                onSearch = onSearchAttributes,
                onSelectFeature = { feat ->
                    showAttributeSearch = false
                    onSelectFeatureFromSearch(feat)
                },
                onDismiss = { showAttributeSearch = false }
            )
        }

        if (layerForAttributeTable != null) {
            val targetL = layerForAttributeTable!!
            AttributeTableDialog(
                layer = targetL,
                onGetTableData = { onGetLayerAttributeTable(targetL.id) },
                onSelectFeature = { row ->
                    layerForAttributeTable = null
                    onSelectFeatureFromSearch(
                        com.baoverung.app.data.model.GisFeature(
                            id = row.id,
                            centroidLat = row.centroidLat,
                            centroidLon = row.centroidLon,
                            shapeType = com.baoverung.app.data.model.GisShapeType.POINT,
                            points = emptyList(),
                            attributes = row.attributes,
                            layerId = targetL.id
                        )
                    )
                },
                onNavigateToFeature = { lat, lon, title ->
                    layerForAttributeTable = null
                    onNavigateToFeature(lat, lon, title)
                },
                onDismiss = { layerForAttributeTable = null }
            )
        }

        if (showDriveDownloadDialog) {
            DriveGisDownloadDialog(
                state = driveDownloadState,
                existingLayers = gisLayers,
                isActivated = isActivated,
                onRefresh = onFetchDriveGisFiles,
                onDownloadSelected = { entries ->
                    if (!isActivated) {
                        onRequireActivation("Chức năng tải bản đồ GIS trực tuyến yêu cầu kích hoạt mã Key.")
                    } else {
                        onDownloadDriveGisFiles(entries)
                    }
                },
                onCancelDownload = onCancelDriveDownload,
                onViewOnMap = { layerId ->
                    showDriveDownloadDialog = false
                    onZoomToLayerById(layerId)
                },
                onDismiss = {
                    if (!driveDownloadState.isDownloading) {
                        showDriveDownloadDialog = false
                    }
                }
            )
        }
    }
}

@Composable
fun GisLayerItem(
    layer: GisLayerEntity,
    onToggleVisibility: () -> Unit,
    onUpdateOpacity: (Float) -> Unit,
    onMoveLayerUp: () -> Unit,
    onMoveLayerDown: () -> Unit,
    onZoomToLayer: () -> Unit,
    onRename: () -> Unit,
    onSetLabel: () -> Unit,
    onShowInfo: () -> Unit,
    onOpenStyle: () -> Unit = {},
    onEditCoordSys: () -> Unit,
    onOpenAttributeTable: () -> Unit = {},
    onDelete: () -> Unit,
    onRefresh: () -> Unit = {},
    onUpdateColors: (String, String) -> Unit = { _, _ -> }
) {
    var isExpanded by remember { mutableStateOf(false) }
    val layerName = layer.name ?: "Lớp không tên"
    val fType = (layer.fileType ?: "").uppercase().trim()
    val badgeColor = when (fType) {
        "SHP" -> Color(0xFFE65100)
        "KML", "KMZ" -> Color(0xFF2E7D32)
        "MBTILES", "RASTER" -> Color(0xFF6A1B9A)
        "CAD", "DXF", "DWG" -> Color(0xFF00838F)
        "TAB", "MIF" -> Color(0xFFBF360C)
        "GEOJSON" -> Color(0xFF1565C0)
        else -> Color(0xFF455A64)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = if (layer.isVisible) 2.dp else 0.5.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (layer.isVisible) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        ),
        border = BorderStroke(0.6.dp, if (layer.isVisible) MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f) else Color.Transparent)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                // Eye visibility toggle
                IconButton(
                    onClick = onToggleVisibility,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = if (layer.isVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                        contentDescription = "Ẩn/Hiện lớp",
                        tint = if (layer.isVisible) MaterialTheme.colorScheme.primary else Color.Gray,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.width(4.dp))

                // Format Badge
                Surface(
                    color = badgeColor.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(0.5.dp, badgeColor.copy(alpha = 0.4f))
                ) {
                    Text(
                        text = if (fType.isNotBlank()) fType else "GIS",
                        color = badgeColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                // Title & Subtitle (clickable to expand)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { isExpanded = !isExpanded }
                ) {
                    Text(
                        text = layerName,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        color = if (layer.isVisible) MaterialTheme.colorScheme.onSurface else Color.Gray
                    )
                    val isWgsLayer = layer.centralMeridian == 0.0 || fType in listOf("KML", "KMZ", "GEOJSON", "GPX", "MBTILES", "RASTER")
                    val coordSys = layer.coordinateSystem ?: "VN2000"
                    val sysLabel = if (isWgsLayer) "WGS 84" else if (!coordSys.isNullOrBlank()) coordSys else "KTT: ${layer.centralMeridian}°"
                    Text(
                        text = "$sysLabel • Nhãn: ${layer.labelColumn ?: "Tắt"}",
                        fontSize = 11.sp,
                        color = Color.Gray,
                        maxLines = 1
                    )
                }

                // Quick Attribute Table Button
                IconButton(
                    onClick = onOpenAttributeTable,
                    modifier = Modifier
                        .size(34.dp)
                        .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f), CircleShape)
                ) {
                    Icon(
                        Icons.Default.List,
                        contentDescription = "Bảng thuộc tính",
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(17.dp)
                    )
                }

                Spacer(modifier = Modifier.width(4.dp))

                // Quick Zoom to Layer
                IconButton(
                    onClick = onZoomToLayer,
                    modifier = Modifier
                        .size(34.dp)
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f), CircleShape)
                ) {
                    Icon(
                        Icons.Default.MyLocation,
                        contentDescription = "Định vị lớp",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(17.dp)
                    )
                }

                Spacer(modifier = Modifier.width(4.dp))

                // Expand / Collapse Chevron
                IconButton(
                    onClick = { isExpanded = !isExpanded },
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = "Mở rộng",
                        tint = Color.Gray,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            if (isExpanded) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), thickness = 0.5.dp)

                // Opacity Slider
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)
                ) {
                    Icon(Icons.Default.Opacity, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Độ mờ: ${(layer.opacity * 100).toInt()}%", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    Slider(
                        value = layer.opacity.coerceIn(0.1f, 1.0f),
                        onValueChange = onUpdateOpacity,
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                    )
                }

                // Action Controls Row 1
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AssistChip(
                        onClick = onOpenStyle,
                        label = { Text("Kiểu nét / Màu", fontSize = 10.sp, fontWeight = FontWeight.Bold) },
                        leadingIcon = { Icon(Icons.Default.Palette, null, modifier = Modifier.size(13.dp), tint = MaterialTheme.colorScheme.primary) }
                    )
                    AssistChip(
                        onClick = onSetLabel,
                        label = { Text("Cột nhãn", fontSize = 10.sp) },
                        leadingIcon = { Icon(Icons.Default.Label, null, modifier = Modifier.size(13.dp)) }
                    )
                    AssistChip(
                        onClick = onEditCoordSys,
                        label = { Text("Hệ chiếu", fontSize = 10.sp) },
                        leadingIcon = { Icon(Icons.Default.Public, null, modifier = Modifier.size(13.dp)) }
                    )
                    AssistChip(
                        onClick = onRename,
                        label = { Text("Đổi tên", fontSize = 10.sp) },
                        leadingIcon = { Icon(Icons.Default.Edit, null, modifier = Modifier.size(13.dp)) }
                    )
                }

                // Action Controls Row 2 (Reorder, Details & Delete)
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(onClick = onMoveLayerUp, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.ArrowUpward, contentDescription = "Lên", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                        }
                        IconButton(onClick = onMoveLayerDown, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.ArrowDownward, contentDescription = "Xuống", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                        }
                        IconButton(onClick = onRefresh, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.Refresh, contentDescription = "Tải lại", modifier = Modifier.size(16.dp))
                        }
                        IconButton(onClick = onShowInfo, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.Info, contentDescription = "Chi tiết", tint = Color.Gray, modifier = Modifier.size(16.dp))
                        }
                    }

                    TextButton(
                        onClick = onDelete,
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) {
                        Icon(Icons.Default.DeleteOutline, null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text("Xóa lớp", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun GisLayerStyleDialog(
    layer: GisLayerEntity,
    getLayerFieldNames: suspend (GisLayerEntity) -> List<String> = { emptyList() },
    onDismiss: () -> Unit,
    onSaveStyle: (id: Long, pointColor: String, pointSize: Float, strokeColor: String, strokeWidth: Float, strokeStyle: String, fillColor: String, opacity: Float, colorMode: String, colorColumn: String?) -> Unit
) {
    var fieldNames by remember { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(layer) {
        try {
            fieldNames = getLayerFieldNames(layer)
        } catch (e: Exception) {
            fieldNames = emptyList()
        }
    }

    var pointColor by remember { mutableStateOf(layer.pointColorHex ?: "#FF1976D2") }
    var pointSize by remember { mutableFloatStateOf(layer.pointSize.coerceIn(4f, 32f)) }
    var strokeColor by remember { mutableStateOf(layer.strokeColorHex ?: "#FF2E7D32") }
    var strokeWidth by remember { mutableFloatStateOf(layer.strokeWidth.coerceIn(1f, 12f)) }
    var strokeStyle by remember { mutableStateOf(layer.strokeStyle ?: "solid") }
    var fillColor by remember { mutableStateOf(layer.fillColorHex ?: "#00000000") }
    var opacity by remember { mutableFloatStateOf(layer.opacity.coerceIn(0.1f, 1.0f)) }
    var colorMode by remember { mutableStateOf(layer.colorMode ?: "DEFAULT") }
    var colorColumn by remember { mutableStateOf(layer.colorColumn ?: "") }

    val presetColors = listOf("#FF2E7D32", "#FF1976D2", "#FFD84315", "#FF7B1FA2", "#FFC2185B", "#FFFBC02D", "#FF00BCD4", "#FFE65100", "#FF000000", "#FFFFFFFF")
    val presetFillColors = listOf("#00000000", "#334CAF50", "#332196F3", "#33FF9800", "#33E91E63", "#339C27B0", "#3300BCD4", "#33FFEB3B", "#33FF5722", "#33795548", "#804CAF50", "#802196F3", "#80FF9800", "#80E91E63", "#809C27B0")
    val styles = listOf("solid" to "Nét liền", "dashed" to "Nét đứt", "dotted" to "Nét chấm", "dash_dot" to "Gạch chấm", "long_dash" to "Nét đứt dài")
    val colorModes = listOf(
        "DEFAULT" to "Màu đơn",
        "TT16_2023" to "Phần 1: TT16/2023",
        "TT33_2018" to "Phần 2: TT33/2018",
        "LAND_TYPE" to "Phần 3: Đất đai",
        "LAND_TT08_2024" to "Phần 4: TT08/2024",
        "FOREST_TCVN_11565" to "Phần 5: TCVN 11565"
    )

    val context = LocalContext.current
    LaunchedEffect(Unit) {
        com.baoverung.app.repository.ForestClassificationRepository.initialize(context)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier.fillMaxSize().padding(14.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .fillMaxHeight(0.88f),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 12.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(18.dp)
                ) {
                    // Header
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = CircleShape,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Palette, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "THIẾT LẬP STYLE HIỂN THỊ",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 15.sp
                            )
                            Text(
                                "Lớp: ${layer.name} • Tự động nạp lại ngay",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Đóng")
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Live Visual Style Preview Banner
                    Surface(
                        color = Color(0xFF1A3320),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, Color(0xFF4CAF50).copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "XEM TRƯỚC TRỰC QUAN",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFA5D6A7)
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                val styleName = styles.firstOrNull { it.first == strokeStyle }?.second ?: "Nét liền"
                                val modeName = colorModes.firstOrNull { it.first == colorMode }?.second ?: "Màu đơn"
                                Text(
                                    text = "$modeName • $styleName (${strokeWidth.toInt()}px) • Mờ ${(opacity * 100).toInt()}%",
                                    fontSize = 11.sp,
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            // Sample Polygon + Point Preview Box
                            val parsedFill = if (colorMode == "DEFAULT") {
                                if (fillColor == "#00000000") Color.Transparent else parseHexColor(fillColor).copy(alpha = (opacity * 0.55f).coerceIn(0.1f, 0.9f))
                            } else {
                                Color(0xFF66BB6A).copy(alpha = (opacity * 0.6f).coerceIn(0.15f, 0.9f))
                            }
                            val parsedStroke = parseHexColor(strokeColor).copy(alpha = opacity.coerceIn(0.2f, 1f))
                            val parsedPoint = parseHexColor(pointColor).copy(alpha = opacity.coerceIn(0.2f, 1f))
                            Box(
                                modifier = Modifier
                                    .width(96.dp)
                                    .height(42.dp)
                                    .background(parsedFill, RoundedCornerShape(8.dp))
                                    .border(
                                        width = (strokeWidth * 0.45f).coerceIn(1f, 5f).dp,
                                        color = parsedStroke,
                                        shape = RoundedCornerShape(8.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size((pointSize * 0.65f).coerceIn(6f, 20f).dp)
                                        .background(parsedPoint, CircleShape)
                                        .border(1.dp, Color.White, CircleShape)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // 1. Polygon & Color Mode Card
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("1. CHẾ ĐỘ TÔ MÀU VÙNG (POLYGON)", fontWeight = FontWeight.ExtraBold, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Độ hiển thị: ${(opacity * 100).toInt()}%", fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.width(115.dp))
                                    Slider(
                                        value = opacity.coerceIn(0.1f, 1.0f),
                                        onValueChange = { opacity = it },
                                        valueRange = 0.1f..1.0f,
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    colorModes.forEach { (key, label) ->
                                        FilterChip(
                                            selected = colorMode == key,
                                            onClick = { colorMode = key },
                                            label = { Text(label, fontSize = 11.sp, fontWeight = if (colorMode == key) FontWeight.Bold else FontWeight.Normal) }
                                        )
                                    }
                                }

                                if (colorMode == "DEFAULT") {
                                    Text("Màu nền lô (Mặc định Trong suốt để nhìn rõ ảnh vệ tinh):", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        presetFillColors.forEach { color ->
                                            if (color == "#00000000") {
                                                Surface(
                                                    color = Color.Transparent,
                                                    shape = RoundedCornerShape(16.dp),
                                                    border = BorderStroke(
                                                        if (fillColor == "#00000000") 2.dp else 1.dp,
                                                        if (fillColor == "#00000000") MaterialTheme.colorScheme.primary else Color.Gray
                                                    ),
                                                    modifier = Modifier
                                                        .height(32.dp)
                                                        .clickable { fillColor = "#00000000" }
                                                ) {
                                                    Text(
                                                        "Trong suốt",
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                        color = if (fillColor == "#00000000") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                                    )
                                                }
                                            } else {
                                                Box(
                                                    modifier = Modifier
                                                        .size(32.dp)
                                                        .clip(CircleShape)
                                                        .background(parseHexColor(color))
                                                        .border(
                                                            if (fillColor == color) BorderStroke(2.5.dp, MaterialTheme.colorScheme.primary) else BorderStroke(0.5.dp, Color.Gray),
                                                            CircleShape
                                                        )
                                                        .clickable { fillColor = color }
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    Text("Chọn cột thuộc tính phân loại màu:", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        FilterChip(
                                            selected = colorColumn.isBlank(),
                                            onClick = { colorColumn = "" },
                                            label = { Text("Tự động nhận diện (MALDLR / LDLR / ID / Mã)", fontSize = 11.sp) }
                                        )
                                        fieldNames.distinct().forEach { field ->
                                            FilterChip(
                                                selected = colorColumn.equals(field, ignoreCase = true),
                                                onClick = { colorColumn = field },
                                                label = { Text(field, fontSize = 11.sp) }
                                            )
                                        }
                                    }

                                    Surface(
                                        color = MaterialTheme.colorScheme.surface,
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(10.dp)) {
                                            val title = when (colorMode) {
                                                "TT16_2023", "FORESTRY" -> "Chú giải Phần 1: Lâm nghiệp (TT16/2023 - 55 mã):"
                                                "TT33_2018" -> "Chú giải Phần 2: Lâm nghiệp (TT33/2018 - 101 mã):"
                                                "LAND_TYPE" -> "Chú giải Phần 3: Đất đai (92 mã):"
                                                "LAND_TT08_2024" -> "Chú giải Phần 4: Đất đai (TT08/2024 - 67 mã):"
                                                "FOREST_TCVN_11565" -> "Chú giải Phần 5: Lâm nghiệp (TCVN 11565:2016):"
                                                else -> "Tô màu đơn:"
                                            }
                                            Text(title, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                            val items = when (colorMode) {
                                                "TT33_2018" -> com.baoverung.app.repository.ForestClassificationRepository.getForestTypesTt33().take(6).map { (it.code to it.vn) to it.hex }
                                                "LAND_TYPE" -> com.baoverung.app.repository.ForestClassificationRepository.getLandTypes().take(6).map { (it.code to it.vn) to it.hex }
                                                "LAND_TT08_2024" -> com.baoverung.app.repository.ForestClassificationRepository.getLandTypesTt08().take(6).map { (it.code to it.vn) to it.hex }
                                                "FOREST_TCVN_11565" -> com.baoverung.app.repository.ForestClassificationRepository.getForestTypesTcvn().take(6).map { (it.code to it.vn) to it.hex }
                                                else -> com.baoverung.app.repository.ForestClassificationRepository.getForestTypesTt16().take(6).map { (it.code to it.vn) to it.hex }
                                            }
                                            items.forEach { (codeVn, hex) ->
                                                val (code, vn) = codeVn
                                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
                                                    Box(modifier = Modifier.size(16.dp).background(parseHexColor(hex)).border(1.dp, Color.Gray))
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Text("$code: $vn", fontSize = 10.sp, maxLines = 1)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // 2. Line / Border Card
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("2. ĐƯỜNG VIỀN & ĐƯỜNG (LINE / BORDER)", fontWeight = FontWeight.ExtraBold, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Độ dày nét: ${strokeWidth.toInt()} px", fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.width(115.dp))
                                    Slider(
                                        value = strokeWidth.coerceIn(1f, 12f),
                                        onValueChange = { strokeWidth = it },
                                        valueRange = 1f..12f,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Text("Kiểu nét đường viền:", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    styles.forEach { (key, label) ->
                                        FilterChip(
                                            selected = strokeStyle == key,
                                            onClick = { strokeStyle = key },
                                            label = { Text(label, fontSize = 11.sp, fontWeight = if (strokeStyle == key) FontWeight.Bold else FontWeight.Normal) }
                                        )
                                    }
                                }
                                Text("Màu đường / viền lô:", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    presetColors.forEach { color ->
                                        Box(
                                            modifier = Modifier
                                                .size(32.dp)
                                                .clip(CircleShape)
                                                .background(parseHexColor(color))
                                                .border(
                                                    if (strokeColor == color) BorderStroke(2.5.dp, MaterialTheme.colorScheme.primary) else BorderStroke(0.5.dp, Color.Gray),
                                                    CircleShape
                                                )
                                                .clickable { strokeColor = color }
                                        )
                                    }
                                }
                            }
                        }

                        // 3. Point Card
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("3. ĐIỂM ĐỐI TƯỢNG (POINT)", fontWeight = FontWeight.ExtraBold, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Kích thước: ${pointSize.toInt()} dp", fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.width(115.dp))
                                    Slider(
                                        value = pointSize.coerceIn(4f, 32f),
                                        onValueChange = { pointSize = it },
                                        valueRange = 4f..32f,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Text("Màu điểm:", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    presetColors.forEach { color ->
                                        Box(
                                            modifier = Modifier
                                                .size(32.dp)
                                                .clip(CircleShape)
                                                .background(parseHexColor(color))
                                                .border(
                                                    if (pointColor == color) BorderStroke(2.5.dp, MaterialTheme.colorScheme.primary) else BorderStroke(0.5.dp, Color.Gray),
                                                    CircleShape
                                                )
                                                .clickable { pointColor = color }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                    Row(
                        horizontalArrangement = Arrangement.End,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        TextButton(onClick = onDismiss) { Text("HỦY", fontWeight = FontWeight.Bold) }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                onSaveStyle(layer.id, pointColor, pointSize, strokeColor, strokeWidth, strokeStyle, fillColor, opacity, colorMode, colorColumn.ifBlank { null })
                                onDismiss()
                            },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Check, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("LƯU & NẠP LẠI NGAY", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun GisCoordSysSelectionDialog(
    title: String,
    targetName: String,
    initialCm: Double,
    initialZd: Int,
    confirmButtonText: String,
    onDismiss: () -> Unit,
    onConfirm: (Double, Int) -> Unit
) {
    var selectedCm by remember(initialCm) { mutableStateOf(initialCm) }
    var selectedZd by remember(initialZd) { mutableStateOf(initialZd) }
    var searchQuery by remember { mutableStateOf("") }
    var customCmText by remember(initialCm) { mutableStateOf(if (initialCm > 0.0) initialCm.toString() else "107.75") }

    // modeTab: 0 = VN2000 Múi 3°, 1 = VN2000 Múi 6°, 2 = WGS-84 Quốc tế
    var modeTab by remember(initialCm, initialZd) {
        mutableIntStateOf(
            when {
                initialCm == 0.0 -> 2
                initialZd == 6 -> 1
                else -> 0
            }
        )
    }

    val allSystems = remember { com.baoverung.app.gis.CoordinateSystemConverter.SYSTEMS }
    val filteredProvinces = remember(allSystems, modeTab, searchQuery) {
        val baseList = when (modeTab) {
            2 -> allSystems.filter { it.projection == "WGS84" || it.projection == "UTM" || it.centralMeridian == 0.0 }
            1 -> allSystems.filter { it.projection == "VN2000" && it.zoneDegrees == 6 }
            else -> allSystems.filter { it.projection == "VN2000" && it.zoneDegrees == 3 }
        }
        if (searchQuery.isBlank()) baseList
        else {
            val q = searchQuery.trim().lowercase()
            baseList.filter {
                it.name.lowercase().contains(q) ||
                it.id.lowercase().contains(q) ||
                it.centralMeridian.toString().contains(q)
            }
        }
    }

    val currentMatchedSystem = remember(selectedCm, selectedZd) {
        allSystems.find { it.centralMeridian == selectedCm && it.zoneDegrees == selectedZd }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.78f),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 10.dp)
            ) {
                Column(modifier = Modifier.fillMaxSize().padding(14.dp)) {
                    // Header gọn
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Public,
                            null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                targetName,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Đóng", modifier = Modifier.size(18.dp))
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // Banner tóm tắt 1 dòng gọn
                    val summaryLabel = if (selectedCm == 0.0) {
                        "WGS-84 Quốc tế (EPSG:4326)"
                    } else {
                        val provTitle = currentMatchedSystem?.name ?: "VN-2000 Tùy chỉnh"
                        "$provTitle (KTT $selectedCm° • Múi $selectedZd°)"
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = summaryLabel,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // 3 Mode Tabs dạng segmented gọn
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            listOf(
                                0 to "VN-2000 3°",
                                1 to "VN-2000 6°",
                                2 to "WGS-84 / UTM"
                            ).forEach { (tabIdx, label) ->
                                val selected = modeTab == tabIdx
                                Surface(
                                    color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable {
                                            modeTab = tabIdx
                                            when (tabIdx) {
                                                2 -> {
                                                    selectedCm = 0.0
                                                    selectedZd = 0
                                                }
                                                1 -> {
                                                    selectedZd = 6
                                                    if (selectedCm == 0.0) selectedCm = 105.0
                                                }
                                                0 -> {
                                                    selectedZd = 3
                                                    if (selectedCm == 0.0) selectedCm = 107.75
                                                }
                                            }
                                        }
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = 11.5.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        modifier = Modifier.padding(vertical = 7.dp, horizontal = 4.dp)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    if (modeTab != 2) {
                        // Search + Custom KTT Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text("Tìm tỉnh hoặc KTT...", fontSize = 12.sp) },
                                leadingIcon = { Icon(Icons.Default.Search, null, modifier = Modifier.size(16.dp)) },
                                trailingIcon = {
                                    if (searchQuery.isNotEmpty()) {
                                        IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(28.dp)) {
                                            Icon(Icons.Default.Clear, null, modifier = Modifier.size(15.dp))
                                        }
                                    }
                                },
                                singleLine = true,
                                textStyle = LocalTextStyle.current.copy(fontSize = 13.sp),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1.5f)
                            )
                            OutlinedTextField(
                                value = customCmText,
                                onValueChange = { txt ->
                                    customCmText = txt
                                    txt.replace(',', '.').toDoubleOrNull()?.let { v ->
                                        if (v in 100.0..112.0) {
                                            selectedCm = v
                                        }
                                    }
                                },
                                label = { Text("KTT (°)", fontSize = 10.sp) },
                                singleLine = true,
                                textStyle = LocalTextStyle.current.copy(fontSize = 13.sp),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(0.65f)
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }

                    // List of Provinces / Coordinate Systems (compact rows)
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(filteredProvinces, key = { it.id }) { sys ->
                            val isSelected = sys.centralMeridian == selectedCm && sys.zoneDegrees == selectedZd
                            Surface(
                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(
                                    if (isSelected) 1.2.dp else 0.5.dp,
                                    if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedCm = sys.centralMeridian
                                        selectedZd = sys.zoneDegrees
                                        if (sys.centralMeridian > 0.0) {
                                            customCmText = sys.centralMeridian.toString()
                                        }
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                        contentDescription = null,
                                        tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = sys.name,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        fontSize = 13.sp,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    val badgeText = if (sys.centralMeridian == 0.0) "EPSG:4326" else "${sys.centralMeridian}° • ${sys.zoneDegrees}°"
                                    Surface(
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = badgeText,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        TextButton(onClick = onDismiss) {
                            Text("Hủy", fontWeight = FontWeight.SemiBold)
                        }
                        Button(
                            onClick = { onConfirm(selectedCm, selectedZd) },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Default.Check, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(confirmButtonText, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun EmptyGisCategoryGuide(
    category: GisImportType,
    onAddClick: () -> Unit
) {
    val (title, subtitle, steps) = remember(category) {
        when (category) {
            GisImportType.ALL -> Triple(
                "Chưa có lớp bản đồ GIS nào đang mở",
                "Hệ thống hỗ trợ mở đồng thời nhiều lớp bản đồ chuyên ngành Lâm nghiệp & Đất đai (SHP, MapInfo TAB/MIF, MicroStation DGN, AutoCAD DXF, MBTiles, KML/KMZ, GeoJSON, GPX, GeoTIFF...).",
                listOf(
                    "Bước 1: Nhấn nút [+ Thêm tệp GIS] màu xanh bên dưới hoặc trên thanh công cụ.",
                    "Bước 2: Chọn loại định dạng tệp cần mở, hệ thống sẽ tự động quét các tệp khả dụng trong thư mục Download, Documents và BaoVeRung.",
                    "Bước 3: Chọn Hệ chiếu (VN-2000 Tỉnh/TP hoặc WGS-84) và chọn Cột nhãn (Nhãn đơn hoặc Nhãn kép phân số Tử số / Mẫu số) để hiển thị lên bản đồ."
                )
            )
            GisImportType.MBTILES -> Triple(
                "Chưa có bản đồ ngoại tuyến MBTiles (.mbtiles)",
                "Định dạng MBTiles lưu trữ bản đồ ảnh vệ tinh, bản đồ địa hình hoặc bản đồ chuyên đề dạng ô lưới (Tiles) hoạt động 100% không cần sóng điện thoại.",
                listOf(
                    "Bước 1: Chép tệp .mbtiles vào thư mục Download hoặc Documents trên máy.",
                    "Bước 2: Nhấn [+ Thêm tệp GIS] -> chọn tệp .mbtiles trong danh sách.",
                    "Bước 3: Sử dụng thanh trượt Độ mờ (Opacity) trên thẻ lớp để lồng ghép mượt mà với nền bản đồ vệ tinh."
                )
            )
            GisImportType.GEOJSON -> Triple(
                "Chưa có lớp bản đồ GeoJSON / EsriJSON / TopoJSON",
                "Định dạng chuẩn mở (.geojson, .json) chứa cả hình học (Điểm, Đường, Vùng) lẫn bảng thuộc tính đầy đủ của lô rừng.",
                listOf(
                    "Bước 1: Chép tệp .geojson hoặc .json vào bộ nhớ máy.",
                    "Bước 2: Nhấn [+ Thêm tệp GIS] -> chọn tệp cần nạp và xác nhận hệ tọa độ (WGS-84 hoặc VN-2000).",
                    "Bước 3: Bấm nút [Cột nhãn] hoặc [Kiểu nét / Màu] để tô màu tự động theo trạng thái rừng."
                )
            )
            GisImportType.KML_KMZ -> Triple(
                "Chưa có lớp bản đồ Google Earth (KML / KMZ)",
                "Định dạng KML/KMZ lưu trữ các điểm mốc, tuyến đường, ranh giới khoảnh/tiểu khu xuất từ Google Earth hoặc phần mềm GIS.",
                listOf(
                    "Bước 1: Lưu tệp .kml hoặc .kmz vào thư mục Download hoặc Documents.",
                    "Bước 2: Nhấn [+ Thêm tệp GIS] -> chọn tệp KML/KMZ (tệp sử dụng hệ tọa độ chuẩn quốc tế WGS-84).",
                    "Bước 3: Bấm biểu tượng tâm ngắm trên lớp để phóng tới vị trí các đối tượng trên bản đồ."
                )
            )
            GisImportType.GPX -> Triple(
                "Chưa có lớp lộ trình GPX Exchange (.gpx)",
                "Định dạng GPX chứa các điểm tọa độ (Waypoints), lộ trình (Routes) và vệt đường đi tuần tra (Tracks) từ máy định vị GPS cầm tay.",
                listOf(
                    "Bước 1: Chép tệp .gpx từ máy GPS cầm tay hoặc Zalo/Email vào điện thoại.",
                    "Bước 2: Nhấn [+ Thêm tệp GIS] -> chọn tệp .gpx để hiển thị vệt đường đi và các điểm mốc lên bản đồ.",
                    "Bước 3: Có thể đổi màu đường và độ dày nét trong mục [Kiểu nét / Màu] của lớp."
                )
            )
            GisImportType.DXF_DWG -> Triple(
                "Chưa có bản vẽ AutoCAD (DXF / DWG)",
                "Hỗ trợ đọc trực tiếp các đối tượng Полиline, Polygon, Point và Text nhãn từ bản vẽ thiết kế lâm sinh AutoCAD (.dxf, .dwg).",
                listOf(
                    "Bước 1: Chép tệp bản vẽ .dxf hoặc .dwg vào thư mục Download hoặc Documents.",
                    "Bước 2: Nhấn [+ Thêm tệp GIS] -> chọn tệp và chọn đúng Kinh tuyến trục VN-2000 của tỉnh/thành phố.",
                    "Bước 3: Hệ thống sẽ tự động chuyển đổi tọa độ VN-2000 sang bản đồ thực địa và giữ nguyên nhãn Text."
                )
            )
            GisImportType.DGN -> Triple(
                "Chưa có bản đồ quy hoạch MicroStation (.dgn)",
                "Định dạng chuyên ngành Lâm nghiệp & Địa chính (.dgn v7/v8) chứa ranh giới tiểu khu, khoảnh, lô và các lớp Level.",
                listOf(
                    "Bước 1: Chép tệp .dgn vào thư mục Download hoặc Documents trên thiết bị.",
                    "Bước 2: Nhấn [+ Thêm tệp GIS] -> chọn tệp .dgn và chọn đúng Kinh tuyến trục VN-2000 (Múi 3° hoặc 6°).",
                    "Bước 3: Sau khi nạp, bạn có thể lọc và hiển thị theo từng Level hoặc nhãn Text trong bản vẽ."
                )
            )
            GisImportType.SHP -> Triple(
                "Chưa có lớp bản đồ ESRI Shapefile (.shp)",
                "Định dạng GIS phổ biến nhất trong ngành Lâm nghiệp (bản đồ diễn biến rừng FRMS, giao đất giao rừng, kiểm kê rừng).",
                listOf(
                    "Bước 1: Đảm bảo bộ tệp Shapefile nằm cùng một thư mục và có đủ tối thiểu 3 tệp đi kèm cùng tên: .SHP (hình học), .DBF (bảng thuộc tính) và .SHX (chỉ mục).",
                    "Bước 2: Nhấn [+ Thêm tệp GIS] -> chọn tệp .shp và xác nhận Hệ chiếu VN-2000 tương ứng của địa phương.",
                    "Bước 3: Thiết lập [Cột nhãn] (hỗ trợ Nhãn kép phân số Tử số / Mẫu số) và [Kiểu nét / Màu] theo quy chuẩn Lâm nghiệp TT16/TT33."
                )
            )
            GisImportType.TAB_MIF -> Triple(
                "Chưa có lớp bản đồ MapInfo (TAB / MIF)",
                "Định dạng bản đồ MapInfo chuyên dụng trong quản lý bảo vệ rừng và theo dõi diễn biến rừng.",
                listOf(
                    "Bước 1: Nếu dùng định dạng .TAB, cần chép đủ bộ 4 tệp cùng tên (.TAB, .DAT, .MAP, .ID) vào cùng một thư mục. Nếu dùng .MIF thì đi kèm tệp .MID.",
                    "Bước 2: Nhấn [+ Thêm tệp GIS] -> chọn tệp .tab hoặc .mif và chọn Kinh tuyến trục VN-2000.",
                    "Bước 3: Mở [Bảng thuộc tính] hoặc thiết lập [Cột nhãn] để tra cứu thông tin Tiểu khu, Khoảnh, Lô, Trạng thái rừng."
                )
            )
            GisImportType.GTP_MDB_GML -> Triple(
                "Chưa có lớp dữ liệu gCadas / VietMap (GTP / MDB / GML)",
                "Hỗ trợ đọc các gói dữ liệu địa chính và bản đồ chuyên ngành (.gtp, .mdb, .gml).",
                listOf(
                    "Bước 1: Chép tệp .gtp, .mdb hoặc .gml vào thư mục Download hoặc Documents.",
                    "Bước 2: Nhấn [+ Thêm tệp GIS] -> chọn tệp cần mở và thiết lập Kinh tuyến trục VN-2000 phù hợp.",
                    "Bước 3: Bấm nút Định vị lớp (biểu tượng tâm ngắm) để di chuyển bản đồ tới khu vực dữ liệu."
                )
            )
            GisImportType.RASTER -> Triple(
                "Chưa có lớp ảnh viễn thám / Bản đồ giấy (GeoTIFF / PDF / Ảnh)",
                "Hỗ trợ phủ ảnh vệ tinh độ phân giải cao (UAV/Drone GeoTIFF .tif), bản đồ giấy xuất PDF địa lý hoặc ảnh KMZ lên nền bản đồ.",
                listOf(
                    "Bước 1: Chép tệp ảnh địa lý (.tif, .tiff, .pdf, .kmz, .jpg, .png) vào máy.",
                    "Bước 2: Nhấn [+ Thêm tệp GIS] -> chọn tệp ảnh để phủ lên khu vực thực địa.",
                    "Bước 3: Điều chỉnh thanh trượt Độ mờ (Opacity) để so sánh trực tiếp giữa ảnh thực địa và bản đồ nền."
                )
            )
            GisImportType.TMS -> Triple(
                "Chưa có lớp bản đồ trực tuyến chuẩn TMS (EPSG:3857)",
                "Kết nối trực tiếp tới máy chủ bản đồ Tile Map Service (TMS / XYZ Tiles) theo đường dẫn URL.",
                listOf(
                    "Bước 1: Nhấn nút [+ Thêm tệp GIS] để mở hộp thoại thêm lớp trực tuyến.",
                    "Bước 2: Nhập Tên lớp bản đồ và Đường dẫn URL theo mẫu: https://domain.com/tiles/{z}/{x}/{y}.png",
                    "Bước 3: Nhấn [THÊM LỚP] — các ô ảnh tải về sẽ được lưu đệm vĩnh viễn vào bộ nhớ máy để tái sử dụng không tốn pin và dữ liệu mạng."
                )
            )
            GisImportType.WMS -> Triple(
                "Chưa có lớp bản đồ trực tuyến chuẩn WMS (EPSG:3857)",
                "Kết nối tới máy chủ Web Map Service (WMS) của các cổng thông tin địa lý hoặc máy chủ dữ liệu ngành.",
                listOf(
                    "Bước 1: Nhấn nút [+ Thêm tệp GIS] để mở hộp thoại cấu hình WMS.",
                    "Bước 2: Nhập Tên lớp và URL dịch vụ WMS (hỗ trợ chuẩn EPSG:3857).",
                    "Bước 3: Nhấn [THÊM LỚP] để hiển thị lớp bản đồ WMS chồng xếp lên bản đồ thực địa."
                )
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
            ),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(64.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Layers,
                            contentDescription = null,
                            modifier = Modifier.size(32.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = title,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 16.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    lineHeight = 17.sp
                )
                Spacer(modifier = Modifier.height(14.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "HƯỚNG DẪN NẠP & SỬ DỤNG (${category.displayName.uppercase()}):",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        steps.forEach { step ->
                            Row(
                                verticalAlignment = Alignment.Top,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "•",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(end = 8.dp)
                                )
                                Text(
                                    text = step,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    lineHeight = 17.sp
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = onAddClick,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("THÊM TỆP ${category.displayName.uppercase()}", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun AttributeTableDialog(
    layer: GisLayerEntity,
    onGetTableData: suspend () -> com.baoverung.app.data.model.AttributeTableData,
    onSelectFeature: (com.baoverung.app.data.model.FeatureRowItem) -> Unit,
    onNavigateToFeature: (Double, Double, String) -> Unit,
    onDismiss: () -> Unit
) {
    var isLoading by remember { mutableStateOf(true) }
    var tableData by remember { mutableStateOf<com.baoverung.app.data.model.AttributeTableData?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedRowForDetail by remember { mutableStateOf<com.baoverung.app.data.model.FeatureRowItem?>(null) }
    var isTwoColumnMode by remember(layer.id) { mutableStateOf(false) }

    LaunchedEffect(layer.id) {
        isLoading = true
        try {
            tableData = onGetTableData()
        } catch (_: Throwable) {
        } finally {
            isLoading = false
        }
    }

    val rows = tableData?.rows ?: emptyList()
    val columns = tableData?.columns ?: emptyList()

    val filteredRows = remember(searchQuery, rows) {
        if (searchQuery.isBlank()) rows
        else {
            val q = searchQuery.trim().lowercase()
            rows.filter { r ->
                r.id.lowercase().contains(q) || r.attributes.values.any { it.lowercase().contains(q) }
            }
        }
    }

    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .fillMaxHeight(0.92f),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.List,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "BẢNG THUỘC TÍNH: ${layer.name}",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val sysText = if (!layer.coordinateSystem.isNullOrBlank()) layer.coordinateSystem else if (layer.centralMeridian > 0.0) "VN2000 (KTT ${layer.centralMeridian}°)" else "WGS 84"
                        Text(
                            text = "${layer.fileType} | $sysText | Tổng số: ${rows.size} đối tượng",
                            fontSize = 11.sp,
                            color = Color.Gray
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Đóng")
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Ô tìm kiếm / lọc
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Tìm kiếm đối tượng (nhập Lô, Khoảnh, TK, Chủ rừng...)", fontSize = 12.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp)) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Close, null, modifier = Modifier.size(18.dp))
                            }
                        }
                    },
                    singleLine = true
                )

                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (searchQuery.isBlank()) "Hiển thị: ${rows.size} đối tượng" else "Kết quả lọc: ${filteredRows.size} / ${rows.size} đối tượng",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    TextButton(
                        onClick = { isTwoColumnMode = !isTwoColumnMode },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        modifier = Modifier.height(28.dp)
                    ) {
                        Text(
                            text = if (isTwoColumnMode) "Kiểu: Bảng 2 cột" else "Kiểu: Bảng ngang",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                HorizontalDivider(thickness = 0.5.dp)

                if (isLoading) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(modifier = Modifier.size(36.dp))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("Đang nạp bảng thuộc tính...", fontSize = 12.sp, color = Color.Gray)
                        }
                    }
                } else if (filteredRows.isEmpty()) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text(
                            text = if (rows.isEmpty()) "Không tìm thấy dữ liệu thuộc tính trong tệp này." else "Không có đối tượng nào khớp với từ khóa \"$searchQuery\"",
                            fontSize = 12.sp,
                            color = Color.Gray
                        )
                    }
                } else if (isTwoColumnMode) {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(vertical = 8.dp)
                    ) {
                        itemsIndexed(filteredRows, key = { idx, r -> "${r.id}_card_$idx" }) { index, row ->
                            val orderedEntries = remember(row.id, row.attributes, columns) {
                                val list = mutableListOf<Pair<String, String>>()
                                val seen = HashSet<String>()
                                columns.forEach { col ->
                                    if (row.attributes.containsKey(col)) {
                                        list.add(col to (row.attributes[col] ?: ""))
                                        seen.add(col)
                                    }
                                }
                                row.attributes.forEach { (k, v) ->
                                    if (seen.add(k)) list.add(k to v)
                                }
                                list
                            }
                            val displayTitle = row.attributes["Tên"]?.takeIf { it.isNotBlank() }
                                ?: row.id.ifEmpty { "Đối tượng #${index + 1}" }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedRowForDetail = row }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "#${index + 1} • $displayTitle",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.5.sp,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        IconButton(
                                            onClick = { onSelectFeature(row) },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(Icons.Default.MyLocation, contentDescription = "Xem trên bản đồ", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                        }
                                        IconButton(
                                            onClick = { onNavigateToFeature(row.centroidLat, row.centroidLon, row.id) },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(Icons.Default.Explore, contentDescription = "Dẫn đường đến đối tượng", tint = Color(0xFF0288D1), modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                                TwoColumnAttributeTable(entries = orderedEntries)
                            }
                        }
                    }
                } else {
                    // Data Grid with horizontal and vertical scroll
                    val horizScroll = rememberScrollState()
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        Column(modifier = Modifier.fillMaxSize().horizontalScroll(horizScroll)) {
                            // Table Header Row
                            Row(
                                modifier = Modifier
                                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f))
                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("STT", fontWeight = FontWeight.Bold, fontSize = 11.sp, modifier = Modifier.width(40.dp), textAlign = TextAlign.Center)
                                Text("Thao tác", fontWeight = FontWeight.Bold, fontSize = 11.sp, modifier = Modifier.width(90.dp), textAlign = TextAlign.Center)
                                Text("Mã / ID", fontWeight = FontWeight.Bold, fontSize = 11.sp, modifier = Modifier.width(90.dp))
                                columns.forEach { col ->
                                    Text(col, fontWeight = FontWeight.Bold, fontSize = 11.sp, modifier = Modifier.width(110.dp))
                                }
                            }
                            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.primary)

                            // Table Rows
                            LazyColumn(modifier = Modifier.fillMaxSize()) {
                                itemsIndexed(filteredRows, key = { idx, r -> "${r.id}_$idx" }) { index, row ->
                                    val bg = if (index % 2 == 0) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                    Row(
                                        modifier = Modifier
                                            .background(bg)
                                            .clickable { selectedRowForDetail = row }
                                            .padding(vertical = 4.dp, horizontal = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("${index + 1}", fontSize = 11.sp, modifier = Modifier.width(40.dp), textAlign = TextAlign.Center)
                                        
                                        // Quick Action Buttons
                                        Row(modifier = Modifier.width(90.dp), horizontalArrangement = Arrangement.Center) {
                                            IconButton(
                                                onClick = { onSelectFeature(row) },
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Icon(Icons.Default.MyLocation, contentDescription = "Xem trên bản đồ", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                            }
                                            IconButton(
                                                onClick = { onNavigateToFeature(row.centroidLat, row.centroidLon, row.id) },
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Icon(Icons.Default.Explore, contentDescription = "Dẫn đường đến đối tượng", tint = Color(0xFF0288D1), modifier = Modifier.size(16.dp))
                                            }
                                        }

                                        Text(row.id.ifEmpty { "-" }, fontSize = 11.sp, modifier = Modifier.width(90.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        columns.forEach { col ->
                                            val v = row.attributes[col] ?: "-"
                                            Text(v, fontSize = 11.sp, modifier = Modifier.width(110.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                    HorizontalDivider(thickness = 0.5.dp, color = Color.LightGray.copy(alpha = 0.3f))
                                }
                            }
                        }
                    }
                }

                // Row Detail Dialog
                if (selectedRowForDetail != null) {
                    val det = selectedRowForDetail!!
                    AlertDialog(
                        onDismissRequest = { selectedRowForDetail = null },
                        title = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Info, null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("CHI TIẾT ĐỐI TƯỢNG", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            }
                        },
                        text = {
                            Column(modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                                Text("Mã / ID: ${det.id.ifEmpty { "Không có ID" }}", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                if (det.centroidLat != 0.0 && det.centroidLon != 0.0) {
                                    Text("Tọa độ tâm (WGS84): ${String.format(java.util.Locale.US, "%.5f, %.5f", det.centroidLat, det.centroidLon)}", fontSize = 11.sp, color = Color.Gray)
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                HorizontalDivider(thickness = 0.5.dp)
                                Spacer(modifier = Modifier.height(6.dp))
                                TwoColumnAttributeTable(entries = det.attributes.entries.map { it.key to it.value })
                            }
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    val r = det
                                    selectedRowForDetail = null
                                    onNavigateToFeature(r.centroidLat, r.centroidLon, r.id)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0288D1))
                            ) {
                                Icon(Icons.Default.Explore, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("DẪN ĐƯỜNG", fontSize = 12.sp)
                            }
                        },
                        dismissButton = {
                            Row {
                                TextButton(onClick = {
                                    val r = det
                                    selectedRowForDetail = null
                                    onSelectFeature(r)
                                }) {
                                    Icon(Icons.Default.MyLocation, null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("XEM BẢN ĐỒ", fontSize = 12.sp)
                                }
                                TextButton(onClick = { selectedRowForDetail = null }) {
                                    Text("ĐÓNG", fontSize = 12.sp)
                                }
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun TwoColumnAttributeTable(
    entries: List<Pair<String, String>>,
    modifier: Modifier = Modifier
) {
    val borderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
    val keyBgColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, borderColor)
    ) {
        if (entries.isEmpty()) {
            Text(
                text = "Không có thuộc tính",
                fontSize = 12.sp,
                color = Color.Gray,
                modifier = Modifier.padding(10.dp)
            )
        } else {
            entries.forEachIndexed { idx, (key, value) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                ) {
                    Text(
                        text = key,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .weight(0.40f)
                            .background(keyBgColor)
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .width(1.dp)
                            .background(borderColor)
                    )
                    Text(
                        text = value,
                        fontSize = 12.sp,
                        modifier = Modifier
                            .weight(0.60f)
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                    )
                }
                if (idx < entries.size - 1) {
                    HorizontalDivider(thickness = 1.dp, color = borderColor)
                }
            }
        }
    }
}

private fun isDriveEntryAlreadyImported(
    entry: com.baoverung.app.gis.GoogleDriveFolderDownloader.DriveGisEntry,
    existingLayers: List<GisLayerEntity>
): Boolean {
    val baseName = entry.name.substringBeforeLast(".")
    val matchingTypes = when (entry.detectedGisType.uppercase()) {
        "MBTILES" -> setOf("MBTILES", "SQLITE")
        "KML" -> setOf("KML", "KMZ")
        else -> setOf(entry.detectedGisType.uppercase())
    }
    return existingLayers.any {
        it.name.equals(baseName, ignoreCase = true) && it.fileType.uppercase() in matchingTypes
    }
}

@Composable
private fun DriveGisDownloadDialog(
    state: MainViewModel.DriveDownloadState,
    existingLayers: List<GisLayerEntity>,
    isActivated: Boolean,
    onRefresh: () -> Unit,
    onDownloadSelected: (List<com.baoverung.app.gis.GoogleDriveFolderDownloader.DriveGisEntry>) -> Unit,
    onCancelDownload: () -> Unit,
    onViewOnMap: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val selectedIds = remember { mutableStateMapOf<String, Boolean>() }

    LaunchedEffect(state.files) {
        if (state.files.isNotEmpty()) {
            val currentKeys = selectedIds.keys.toSet()
            val fileKeys = state.files.map { it.fileId }.toSet()
            if (currentKeys != fileKeys) {
                selectedIds.clear()
                state.files.forEach { entry ->
                    selectedIds[entry.fileId] = !isDriveEntryAlreadyImported(entry, existingLayers)
                }
            }
        }
    }

    val selectedEntries = remember(state.files, selectedIds.toMap()) {
        state.files.filter { selectedIds[it.fileId] == true }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 640.dp),
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFF0F172A),
            border = BorderStroke(1.dp, Color(0xFF334155)),
            shadowElevation = 14.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF1E293B))
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color(0xFF10B981).copy(alpha = 0.16f),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.CloudDownload,
                                    contentDescription = null,
                                    tint = Color(0xFF34D399),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "KHO BẢN ĐỒ GIS TRỰC TUYẾN",
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = state.folderTitle.ifBlank { "Thư mục Google Drive" },
                                color = Color(0xFF94A3B8),
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onRefresh,
                            enabled = !state.isListing && !state.isDownloading,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Làm mới",
                                tint = Color(0xFF38BDF8),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            enabled = !state.isDownloading,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Đóng",
                                tint = Color(0xFF94A3B8),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (!isActivated) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0x22F59E0B),
                            border = BorderStroke(1.dp, Color(0xFFF59E0B))
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.Lock, contentDescription = null, tint = Color(0xFFF59E0B), modifier = Modifier.size(18.dp))
                                Text(
                                    text = "Chế độ cơ bản: Cần nhập mã Key kích hoạt để tải bản đồ từ kho trực tuyến.",
                                    color = Color(0xFFFDE68A),
                                    fontSize = 11.5.sp
                                )
                            }
                        }
                    }

                    if (state.isListing) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(color = Color(0xFF10B981), modifier = Modifier.size(34.dp))
                            Text(
                                text = "Đang lấy danh sách tệp GIS từ Google Drive...",
                                color = Color(0xFFCBD5E1),
                                fontSize = 13.sp
                            )
                        }
                    } else if (state.isDownloading) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFF1E293B),
                            border = BorderStroke(1.dp, Color(0xFF334155))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Tệp ${state.currentFileIndex}/${state.totalFilesToDownload}: ${state.currentFileName}",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = state.statusMessage,
                                    color = Color(0xFF38BDF8),
                                    fontSize = 12.sp
                                )
                                if (state.totalBytes > 0L) {
                                    val ratio = (state.downloadedBytes.toFloat() / state.totalBytes.toFloat()).coerceIn(0f, 1f)
                                    LinearProgressIndicator(
                                        progress = { ratio },
                                        color = Color(0xFF10B981),
                                        trackColor = Color(0xFF334155),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(8.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                    )
                                    val dlStr = com.baoverung.app.gis.GoogleDriveFolderDownloader.formatFileSize(state.downloadedBytes)
                                    val totStr = com.baoverung.app.gis.GoogleDriveFolderDownloader.formatFileSize(state.totalBytes)
                                    Text(
                                        text = "$dlStr / $totStr (${(ratio * 100).toInt()}%)",
                                        color = Color(0xFF94A3B8),
                                        fontSize = 11.sp
                                    )
                                } else {
                                    LinearProgressIndicator(
                                        color = Color(0xFF10B981),
                                        trackColor = Color(0xFF334155),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(8.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                    )
                                    if (state.downloadedBytes > 0L) {
                                        Text(
                                            text = "Đã tải: ${com.baoverung.app.gis.GoogleDriveFolderDownloader.formatFileSize(state.downloadedBytes)}",
                                            color = Color(0xFF94A3B8),
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                            }
                        }
                    } else if (state.files.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.FolderOff,
                                contentDescription = null,
                                tint = Color(0xFF64748B),
                                modifier = Modifier.size(34.dp)
                            )
                            Text(
                                text = state.errorMessage ?: "Không tìm thấy tệp GIS nào trong thư mục trực tuyến.",
                                color = if (state.errorMessage != null) Color(0xFFF87171) else Color(0xFF94A3B8),
                                fontSize = 12.5.sp,
                                textAlign = TextAlign.Center
                            )
                            OutlinedButton(
                                onClick = onRefresh,
                                border = BorderStroke(1.dp, Color(0xFF38BDF8))
                            ) {
                                Text("THỬ LẠI", color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold)
                            }
                        }
                    } else {
                        // Select all / Deselect all row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Tìm thấy ${state.files.size} lớp GIS",
                                color = Color(0xFF94A3B8),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            val allChecked = selectedEntries.size == state.files.size
                            Text(
                                text = if (allChecked) "Bỏ chọn tất cả" else "Chọn tất cả",
                                color = Color(0xFF38BDF8),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable {
                                        val nextVal = !allChecked
                                        state.files.forEach { selectedIds[it.fileId] = nextVal }
                                    }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }

                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 290.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(state.files, key = { it.fileId }) { entry ->
                                val isChecked = selectedIds[entry.fileId] == true
                                val alreadyImported = isDriveEntryAlreadyImported(entry, existingLayers)
                                val sizeStr = com.baoverung.app.gis.GoogleDriveFolderDownloader.formatFileSize(entry.sizeBytes)

                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isChecked) Color(0x1E10B981) else Color(0xFF1E293B),
                                    border = BorderStroke(
                                        width = 1.dp,
                                        color = if (isChecked) Color(0xFF10B981) else Color(0xFF334155)
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { selectedIds[entry.fileId] = !isChecked }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Checkbox(
                                            checked = isChecked,
                                            onCheckedChange = { selectedIds[entry.fileId] = it },
                                            colors = CheckboxDefaults.colors(
                                                checkedColor = Color(0xFF10B981),
                                                uncheckedColor = Color(0xFF64748B)
                                            )
                                        )
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Text(
                                                text = entry.name,
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Surface(
                                                    shape = RoundedCornerShape(5.dp),
                                                    color = Color(0xFF0284C7).copy(alpha = 0.22f)
                                                ) {
                                                    Text(
                                                        text = entry.detectedGisType,
                                                        color = Color(0xFF38BDF8),
                                                        fontSize = 9.5.sp,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                                if (sizeStr.isNotBlank()) {
                                                    Text(sizeStr, color = Color(0xFF94A3B8), fontSize = 10.5.sp)
                                                }
                                                if (entry.companionFiles.isNotEmpty()) {
                                                    Text(
                                                        "+${entry.companionFiles.size} tệp phụ",
                                                        color = Color(0xFF94A3B8),
                                                        fontSize = 10.5.sp
                                                    )
                                                }
                                                if (entry.lastModifiedLabel.isNotBlank()) {
                                                    Text(entry.lastModifiedLabel, color = Color(0xFF64748B), fontSize = 10.5.sp)
                                                }
                                            }
                                            if (entry.subFolderPath.isNotBlank()) {
                                                Text(
                                                    text = "Thư mục: ${entry.subFolderPath}",
                                                    color = Color(0xFF64748B),
                                                    fontSize = 10.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        if (alreadyImported) {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = Color(0xFF10B981).copy(alpha = 0.18f),
                                                border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.5f))
                                            ) {
                                                Text(
                                                    text = "Đã nạp",
                                                    color = Color(0xFF34D399),
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (!state.isListing && !state.isDownloading && !state.errorMessage.isNullOrBlank() && state.files.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0x22EF4444),
                            border = BorderStroke(1.dp, Color(0xFFF87171))
                        ) {
                            Text(
                                text = state.errorMessage,
                                color = Color(0xFFFCA5A5),
                                fontSize = 11.5.sp,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    if (!state.isListing && !state.isDownloading && state.completedCount > 0 && state.statusMessage.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0x2210B981),
                            border = BorderStroke(1.dp, Color(0xFF10B981))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF34D399), modifier = Modifier.size(18.dp))
                                Text(
                                    text = state.statusMessage,
                                    color = Color(0xFF6EE7B7),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                // Footer Actions
                HorizontalDivider(thickness = 1.dp, color = Color(0xFF1E293B))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (state.isDownloading) {
                        OutlinedButton(
                            onClick = onCancelDownload,
                            border = BorderStroke(1.dp, Color(0xFFF87171)),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("HỦY TẢI", color = Color(0xFFF87171), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    } else {
                        TextButton(onClick = onDismiss) {
                            Text("ĐÓNG", color = Color(0xFF94A3B8), fontWeight = FontWeight.SemiBold)
                        }
                        if (state.lastImportedLayerId != null) {
                            Spacer(Modifier.width(6.dp))
                            OutlinedButton(
                                onClick = { onViewOnMap(state.lastImportedLayerId) },
                                border = BorderStroke(1.dp, Color(0xFF38BDF8)),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("XEM BẢN ĐỒ", color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                        if (state.files.isNotEmpty()) {
                            Spacer(Modifier.width(8.dp))
                            Button(
                                onClick = { onDownloadSelected(selectedEntries) },
                                enabled = selectedEntries.isNotEmpty(),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF10B981),
                                    contentColor = Color.White,
                                    disabledContainerColor = Color(0xFF1E293B),
                                    disabledContentColor = Color(0xFF64748B)
                                ),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("TẢI & NẠP (${selectedEntries.size})", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}
