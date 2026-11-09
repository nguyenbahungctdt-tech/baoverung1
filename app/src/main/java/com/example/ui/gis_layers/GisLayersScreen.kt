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

private fun scanDeviceForGisFiles(type: GisImportType, context: android.content.Context): List<File> {
    val results = mutableListOf<File>()
    try {
        val safeDirs = mutableListOf<File>()
        
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        if (downloads != null && downloads.exists()) safeDirs.add(downloads)
        
        val documents = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
        if (documents != null && documents.exists()) safeDirs.add(documents)
        
        val root = Environment.getExternalStorageDirectory()
        if (root != null) {
            val bvrDir = File(root, "BaoVeRung")
            if (bvrDir.exists()) safeDirs.add(bvrDir)
            val dlDir = File(root, "Download")
            if (dlDir.exists()) safeDirs.add(dlDir)
            val docDir = File(root, "Documents")
            if (docDir.exists()) safeDirs.add(docDir)
        }
        
        context.getExternalFilesDir(null)?.let { if (it.exists()) safeDirs.add(it) }

        val visited = mutableSetOf<String>()

        fun recursiveScan(dir: File, depth: Int) {
            if (depth > 5) return
            val dirName = dir.name
            if (dirName.startsWith(".") || dirName.equals("Android", ignoreCase = true) || dirName.equals("Data", ignoreCase = true) || dirName.equals("OBB", ignoreCase = true)) return

            val canonicalPath = try { dir.canonicalPath } catch (e: Exception) { dir.absolutePath }
            if (!visited.add(canonicalPath)) return
            
            val files = try { dir.listFiles() } catch (e: Exception) { null } ?: return
            for (file in files) {
                try {
                    val fName = file.name
                    if (fName.startsWith(".") || fName.equals("Android", ignoreCase = true)) continue
                    if (file.isDirectory) {
                        recursiveScan(file, depth + 1)
                    } else {
                        val ext = file.extension.lowercase()
                        if (type == GisImportType.ALL || type.extensions.contains(ext)) {
                            results.add(file)
                        }
                    }
                } catch (_: Exception) {}
            }
        }
        
        for (dir in safeDirs.distinctBy { it.absolutePath }) {
            recursiveScan(dir, 0)
        }
    } catch (e: Exception) {
        android.util.Log.e("GisLayersScreen", "Error scanning device: ${e.message}")
    }
    return results.distinctBy { it.absolutePath }.sortedByDescending { it.lastModified() }.take(500)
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

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun GisLayersScreen(
    gisLayers: List<GisLayerEntity>,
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
    onAddGisLayer: (name: String, fileType: String, filePath: String, cm: Double, zd: Int, labelColumn: String?) -> Unit,
    onDeleteGisLayer: (Long) -> Unit,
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
    onClearNewlyImportedLayer: () -> Unit = {},
    onBack: () -> Unit
) {
    var selectedCategory by remember { mutableStateOf<GisImportType>(GisImportType.ALL) }
    var scannedFiles by remember { mutableStateOf<List<File>>(emptyList()) }
    var isScanning by remember { mutableStateOf(false) }
    var showAddFileDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current

    var layerToRename by remember { mutableStateOf<GisLayerEntity?>(null) }
    var layerToLabel by remember { mutableStateOf<GisLayerEntity?>(null) }
    var layerToShowInfo by remember { mutableStateOf<GisLayerEntity?>(null) }
    var layerToStyle by remember { mutableStateOf<GisLayerEntity?>(null) }
    var layerToEditCoordSys by remember { mutableStateOf<GisLayerEntity?>(null) }
    var showAttributeSearch by remember { mutableStateOf(false) }

    LaunchedEffect(selectedCategory, showAddFileDialog) {
        if (showAddFileDialog && selectedCategory != GisImportType.TMS && selectedCategory != GisImportType.WMS) {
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
        importState.newlyImportedLayer?.let { layer ->
            if (layer.fileType !in listOf("MBTILES", "SQLITE", "RASTER", "WMS", "TMS", "WMS_TMS")) {
                isNewlyImportedLabelFlow = true
                layerToLabel = layer
            } else {
                onZoomToLayer(layer)
            }
            onClearNewlyImportedLayer()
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
        topBar = {
            TopAppBar(
                title = { Text("QUẢN LÝ LỚP BẢN ĐỒ (GIS)", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, null) }
                },
                actions = {
                    IconButton(onClick = { showAddFileDialog = true }) {
                        Icon(Icons.Default.Add, "Thêm tệp GIS")
                    }
                    IconButton(onClick = { showAttributeSearch = true }) {
                        Icon(Icons.Default.Search, "Tìm thuộc tính")
                    }
                    IconButton(onClick = onFitToAll) {
                        Icon(Icons.Default.Refresh, "Vừa màn hình (Fit All)")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showAddFileDialog = true },
                icon = { Icon(Icons.Default.Add, contentDescription = "Thêm tệp GIS") },
                text = { Text("Thêm tệp GIS", fontWeight = FontWeight.Bold) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            )
        }
    ) { paddingValues: PaddingValues ->
        Column(modifier = Modifier.fillMaxSize().padding(paddingValues)) {
            // 1. Horizontal Category Selector
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GisImportType.entries.forEach { type ->
                    val categoryCount = remember(gisLayers, type) {
                        try {
                            gisLayers.filterNotNull().count { it.matchesCategory(type) }
                        } catch (e: Exception) { 0 }
                    }
                    val labelText = if (categoryCount > 0) "${type.displayName} ($categoryCount)" else type.displayName
                    FilterChip(
                        selected = selectedCategory == type,
                        onClick = {
                            selectedCategory = type
                        },
                        label = { Text(labelText, fontSize = 12.sp) },
                        leadingIcon = if (selectedCategory == type) {
                            { Icon(Icons.Default.Check, null, modifier = Modifier.size(16.dp)) }
                        } else null
                    )
                }
            }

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
                TextButton(onClick = onFitToAll) {
                    Icon(Icons.Default.Refresh, null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("FIT TẤT CẢ", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }

            if (filteredGisLayers.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Default.Layers, null, modifier = Modifier.size(64.dp), tint = MaterialTheme.colorScheme.outline)
                        Text(
                            if (selectedCategory == GisImportType.ALL)
                                "Chưa có lớp dữ liệu nào đang mở."
                            else
                                "Không có lớp [${selectedCategory.displayName}] nào đang mở.",
                            color = MaterialTheme.colorScheme.outline,
                            fontWeight = FontWeight.Medium
                        )
                        Button(onClick = { showAddFileDialog = true }) {
                            Icon(Icons.Default.Add, null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("THÊM TỆP GIS")
                        }
                    }
                }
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
                            onSetLabel = { layerToLabel = layer },
                            onShowInfo = { layerToShowInfo = layer },
                            onOpenStyle = { layerToStyle = layer },
                            onEditCoordSys = { layerToEditCoordSys = layer },
                            onDelete = { onDeleteGisLayer(layer.id) },
                            onRefresh = { onRefreshLayer(layer.id) },
                            onUpdateColors = { stroke, fill -> onUpdateColors(layer.id, stroke, fill) }
                        )
                    }
                }
            }
        }

        // Modal Dialog to Add GIS Files
        if (showAddFileDialog) {
            AlertDialog(
                onDismissRequest = { showAddFileDialog = false },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.AddCircle, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("THÊM TỆP GIS VÀO BẢN ĐỒ", fontWeight = FontWeight.Bold, fontSize = 16.sp)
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
                                        if (onlineUrl.isNotBlank() && onlineName.isNotBlank()) {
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
                                }
                            }

                            Spacer(modifier = Modifier.height(4.dp))

                            if (scannedFiles.isEmpty() && !isScanning) {
                                Text(
                                    "Không tìm thấy tệp nào ở định dạng này.",
                                    fontSize = 12.sp,
                                    color = Color.Gray,
                                    modifier = Modifier.padding(vertical = 16.dp)
                                )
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
                    TextButton(onClick = { showAddFileDialog = false }) { Text("ĐÓNG") }
                }
            )
        }

        // Coordinate Reference System (SRS) Selection Dialog
        if (importState.showCoordSysConfirmDialog) {
            var selectedCm by remember { mutableStateOf(importState.suggestedCm) }
            var selectedZd by remember { mutableStateOf(importState.suggestedZd) }

            Dialog(
                onDismissRequest = onCancelImport,
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Box(
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth(0.92f)
                            .wrapContentHeight(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 10.dp)
                    ) {
                        Column(modifier = Modifier.padding(20.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Map, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                                Spacer(modifier = Modifier.width(10.dp))
                                Text("CHỌN HỆ CHIẾU NẠP TỆP GIS", fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                            }
                            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                            Text(
                                text = "Tệp: ${importState.fileName}",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Xác nhận hoặc chọn Kinh tuyến trục / Hệ tọa độ tương ứng với tệp bản đồ:",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(12.dp))

                            val currentSys = remember(selectedCm, selectedZd) {
                                com.baoverung.app.gis.CoordinateSystemConverter.SYSTEMS.find {
                                    it.centralMeridian == selectedCm && it.zoneDegrees == selectedZd
                                } ?: com.baoverung.app.gis.CoordinateSystem(
                                    id = "CUSTOM",
                                    name = "VN-2000 KTT $selectedCm° Múi $selectedZd°",
                                    projection = "VN2000",
                                    centralMeridian = selectedCm,
                                    zoneDegrees = selectedZd
                                )
                            }

                            com.baoverung.app.ui.components.SystemSelector(
                                selected = currentSys,
                                onSelect = { sys ->
                                    selectedCm = sys.centralMeridian
                                    selectedZd = sys.zoneDegrees
                                }
                            )

                            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                            Row(
                                horizontalArrangement = Arrangement.End,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                TextButton(onClick = onCancelImport) {
                                    Text("HỦY")
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Button(
                                    onClick = { onConfirmImportWithCoordSys(selectedCm, selectedZd) },
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("XÁC NHẬN NẠP")
                                }
                            }
                        }
                    }
                }
            }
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
            var fieldNames by remember { mutableStateOf<List<String>>(emptyList()) }
            LaunchedEffect(layer) {
                try {
                    fieldNames = getLayerFieldNames(layer)
                } catch (e: Exception) {
                    fieldNames = emptyList()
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
                val numPart = initLabel.split(" / ", limit = 2)[0]
                val matches = fieldRegex.findAll(numPart).map { it.groupValues[1] }.toList()
                if (matches.isNotEmpty()) matches else listOf(numPart)
            } else emptyList()

            val initDen = if (isDual) {
                val denPart = initLabel.split(" / ", limit = 2)[1]
                val matches = fieldRegex.findAll(denPart).map { it.groupValues[1] }.toList()
                if (matches.isNotEmpty()) matches else listOf(denPart)
            } else emptyList()

            var singleFields by remember(layer) { mutableStateOf<List<String>>(initSingle) }
            var numFields by remember(layer) { mutableStateOf<List<String>>(initNum) }
            var denFields by remember(layer) { mutableStateOf<List<String>>(initDen) }
            // labelMode: 0 = Tắt nhãn, 1 = Nhãn đơn, 2 = Nhãn Kép Phân Số
            var labelMode by remember(layer) { mutableIntStateOf(initMode) }

            Dialog(
                onDismissRequest = {
                    val wasNewImport = isNewlyImportedLabelFlow
                    isNewlyImportedLabelFlow = false
                    layerToLabel = null
                    if (wasNewImport) {
                        onZoomToLayer(layer)
                    }
                },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Box(
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth(0.92f)
                            .wrapContentHeight(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 10.dp)
                    ) {
                        Column(modifier = Modifier.padding(20.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Label, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("CHỌN NHÃN HIỂN THỊ", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                    Text("Lớp: ${layer.name} (Vui lòng chọn trường nhãn)", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                                }
                                IconButton(onClick = {
                                    val wasNewImport = isNewlyImportedLabelFlow
                                    isNewlyImportedLabelFlow = false
                                    layerToLabel = null
                                    if (wasNewImport) {
                                        onZoomToLayer(layer)
                                    }
                                }) {
                                    Icon(Icons.Default.Close, null)
                                }
                            }

                            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(
                                        selected = labelMode == 0,
                                        onClick = {
                                            labelMode = 0
                                            singleFields = emptyList()
                                            numFields = emptyList()
                                            denFields = emptyList()
                                        },
                                        label = { Text("Tắt nhãn", fontSize = 11.sp, fontWeight = if (labelMode == 0) FontWeight.Bold else FontWeight.Normal) }
                                    )
                                    FilterChip(
                                        selected = labelMode == 1,
                                        onClick = { labelMode = 1 },
                                        label = { Text("1. Nhãn Đơn", fontSize = 11.sp, fontWeight = if (labelMode == 1) FontWeight.Bold else FontWeight.Normal) }
                                    )
                                    FilterChip(
                                        selected = labelMode == 2,
                                        onClick = { labelMode = 2 },
                                        label = { Text("2. Nhãn Kép Phân Số", fontSize = 11.sp, fontWeight = if (labelMode == 2) FontWeight.Bold else FontWeight.Normal) }
                                    )
                                }

                                Spacer(modifier = Modifier.height(12.dp))

                                if (labelMode == 0) {
                                    Text(
                                        "Đã chọn: Không hiển thị nhãn trên bản đồ cho lớp này.",
                                        fontSize = 12.sp,
                                        color = Color.Gray,
                                        modifier = Modifier.padding(vertical = 8.dp)
                                    )
                                } else if (labelMode == 1) {
                                    Text("1. Bấm chọn cột thuộc tính làm Nhãn Đơn (Nối bằng dấu -):", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    if (fieldNames.isEmpty()) {
                                        Text("Không tìm thấy trường thuộc tính nào trong tệp.", fontSize = 12.sp, color = Color.Gray)
                                    } else {
                                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            fieldNames.distinct().forEach { field ->
                                                val isSel = singleFields.contains(field)
                                                FilterChip(
                                                    selected = isSel,
                                                    onClick = {
                                                        singleFields = if (isSel) singleFields - field else singleFields + field
                                                    },
                                                    label = { Text(field, fontSize = 11.sp) }
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = if (singleFields.isEmpty()) "Chưa chọn cột nào (bấm vào tên cột phía trên để chọn)" else "Đã chọn: ${singleFields.joinToString(" - ")}",
                                            fontSize = 11.sp,
                                            color = if (singleFields.isEmpty()) Color.Gray else MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                } else {
                                    Text("2. Bấm chọn cột cho Nhãn Kép Phân Số (Tử số / Mẫu số):", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                    Spacer(modifier = Modifier.height(8.dp))

                                    Text("• Cột Tử Số (Dòng Trên - Nối bằng -):", fontSize = 11.sp, fontWeight = FontWeight.Medium)
                                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        fieldNames.distinct().forEach { field ->
                                            val isSel = numFields.contains(field)
                                            FilterChip(
                                                selected = isSel,
                                                onClick = {
                                                    numFields = if (isSel) numFields - field else numFields + field
                                                },
                                                label = { Text(field, fontSize = 10.sp) }
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text("• Cột Mẫu Số (Dòng Dưới - Nối bằng -):", fontSize = 11.sp, fontWeight = FontWeight.Medium)
                                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        fieldNames.distinct().forEach { field ->
                                            val isSel = denFields.contains(field)
                                            FilterChip(
                                                selected = isSel,
                                                onClick = {
                                                    denFields = if (isSel) denFields - field else denFields + field
                                                },
                                                label = { Text(field, fontSize = 10.sp) }
                                            )
                                        }
                                    }
                                }
                            }

                            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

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
                                }) { Text("KHÔNG DÙNG NHÃN") }
                                Spacer(modifier = Modifier.width(8.dp))
                                Button(
                                    onClick = {
                                        val finalLabel = when (labelMode) {
                                            0 -> null
                                            1 -> if (singleFields.isNotEmpty()) singleFields.joinToString(" - ") { "{$it}" } else null
                                            else -> {
                                                val numStr = if (numFields.isNotEmpty()) numFields.joinToString(" - ") { "{$it}" } else ""
                                                val denStr = if (denFields.isNotEmpty()) denFields.joinToString(" - ") { "{$it}" } else ""
                                                if (numStr.isNotBlank() && denStr.isNotBlank()) {
                                                    "$numStr / $denStr"
                                                } else if (numStr.isNotBlank()) {
                                                    numStr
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
                                    Text("LƯU NHÃN")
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
                        Text("Hệ chiếu: ${if (isWgsLayer) "WGS 84" else layer.coordinateSystem}")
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
            var selectedSystem by remember { 
                mutableStateOf(
                    com.baoverung.app.gis.CoordinateSystemConverter.SYSTEMS.find { it.centralMeridian == layer.centralMeridian && it.zoneDegrees == layer.zoneDegrees }
                    ?: com.baoverung.app.gis.CoordinateSystemConverter.SYSTEMS.firstOrNull()
                    ?: com.baoverung.app.gis.CoordinateSystem("WGS84", "WGS 84", "WGS84")
                )
            }
            AlertDialog(
                onDismissRequest = { layerToEditCoordSys = null },
                properties = DialogProperties(usePlatformDefaultWidth = false),
                modifier = Modifier.fillMaxWidth(0.92f),
                title = { Text("THAY ĐỔI HỆ CHIẾU CHO LỚP", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
                text = {
                    Column {
                        Text("Lớp: ${layer.name}", fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Chọn Hệ chiếu mới để reproject vị trí lô trên bản đồ:", fontSize = 12.sp, color = Color.Gray)
                        Spacer(modifier = Modifier.height(8.dp))
                        com.baoverung.app.ui.components.SystemSelector(
                            selected = selectedSystem,
                            onSelect = { selectedSystem = it }
                        )
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        onEditLayerCoordSys(layer.id, selectedSystem.centralMeridian, selectedSystem.zoneDegrees)
                        layerToEditCoordSys = null
                    }) {
                        Text("ÁP DỤNG HỆ CHIẾU")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { layerToEditCoordSys = null }) { Text("HỦY") }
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
    onDelete: () -> Unit,
    onRefresh: () -> Unit = {},
    onUpdateColors: (String, String) -> Unit = { _, _ -> }
) {
    var isExpanded by remember { mutableStateOf(false) }
    val layerName = layer.name ?: "Lớp không tên"
    val fType = layer.fileType ?: ""

    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (layer.isVisible) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = layer.isVisible, onCheckedChange = { onToggleVisibility() })
                Column(modifier = Modifier.weight(1f).clickable { isExpanded = !isExpanded }) {
                    Text(layerName, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = if (layer.isVisible) Color.Unspecified else Color.Gray)
                    val isWgsLayer = layer.centralMeridian == 0.0 || fType in listOf("KML", "KMZ", "GEOJSON", "GPX", "MBTILES", "RASTER")
                    val sysLabel = if (isWgsLayer) "Hệ chiếu: WGS 84" else "KTT: ${layer.centralMeridian}°"
                    Text("$fType | $sysLabel | Nhãn: ${layer.labelColumn ?: "Tắt"}", fontSize = 11.sp, color = Color.Gray)
                }
                
                IconButton(
                    onClick = onZoomToLayer,
                    modifier = Modifier.size(34.dp).background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f), CircleShape)
                ) {
                    Icon(Icons.Default.MyLocation, contentDescription = "Định vị phóng đến lớp này trên bản đồ", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                }
                Spacer(modifier = Modifier.width(2.dp))
                IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) { Icon(Icons.Default.Delete, contentDescription = "Xóa lớp", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp)) }
                IconButton(onClick = onMoveLayerUp, modifier = Modifier.size(32.dp)) { Icon(Icons.Default.ArrowUpward, contentDescription = "Di chuyển lên", modifier = Modifier.size(18.dp)) }
                IconButton(onClick = onMoveLayerDown, modifier = Modifier.size(32.dp)) { Icon(Icons.Default.ArrowDownward, contentDescription = "Di chuyển xuống", modifier = Modifier.size(18.dp)) }
            }

            if (isExpanded) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), thickness = 0.5.dp)
                
                // Opacity Slider
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Settings, null, modifier = Modifier.size(16.dp), tint = Color.Gray)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Độ mờ: ${(layer.opacity * 100).toInt()}%", fontSize = 12.sp)
                    Slider(
                        value = layer.opacity.coerceIn(0.1f, 1.0f),
                        onValueChange = onUpdateOpacity,
                        modifier = Modifier.weight(1f).padding(horizontal = 16.dp)
                    )
                }

                // Action Buttons Row 1
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AssistChip(onClick = onShowInfo, label = { Text("Chi tiết", fontSize = 10.sp) }, leadingIcon = { Icon(Icons.Default.Info, null, modifier = Modifier.size(14.dp)) })
                    AssistChip(onClick = onRename, label = { Text("Tên", fontSize = 10.sp) }, leadingIcon = { Icon(Icons.Default.Edit, null, modifier = Modifier.size(14.dp)) })
                    AssistChip(onClick = onRefresh, label = { Text("Mở lại", fontSize = 10.sp) }, leadingIcon = { Icon(Icons.Default.Refresh, null, modifier = Modifier.size(14.dp)) })
                    AssistChip(onClick = onOpenStyle, label = { Text("Style", fontSize = 10.sp) }, leadingIcon = { Icon(Icons.Default.Edit, null, modifier = Modifier.size(14.dp)) })
                }
                
                // Action Buttons Row 2
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AssistChip(onClick = onSetLabel, label = { Text("Nhãn", fontSize = 10.sp) }, leadingIcon = { Icon(Icons.Default.Info, null, modifier = Modifier.size(14.dp)) })
                    AssistChip(onClick = onEditCoordSys, label = { Text("Hệ chiếu", fontSize = 10.sp) }, leadingIcon = { Icon(Icons.Default.Settings, null, modifier = Modifier.size(14.dp)) })
                    AssistChip(onClick = onZoomToLayer, label = { Text("Fit Layer", fontSize = 10.sp) }, leadingIcon = { Icon(Icons.Default.Refresh, null, modifier = Modifier.size(14.dp)) })
                }
            }
        }
    }
}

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

    val presetColors = listOf("#FF2E7D32", "#FF1976D2", "#FFD84315", "#FF7B1FA2", "#FFC2185B", "#FFFBC02D", "#FF000000", "#FFFFFFFF")
    val presetFillColors = listOf("#00000000", "#334CAF50", "#332196F3", "#33FF9800", "#33E91E63", "#339C27B0", "#3300BCD4", "#33FFEB3B", "#33FF5722", "#33795548", "#804CAF50", "#802196F3", "#80FF9800", "#80E91E63", "#809C27B0")
    val styles = listOf("solid" to "Nét liền", "dashed" to "Nét đứt", "dotted" to "Nét chấm", "dash_dot" to "Gạch chấm", "long_dash" to "Nét đứt dài")
    val colorModes = listOf(
        "DEFAULT" to "Màu đơn",
        "AUTO" to "Tự động (Danh mục)",
        "TT16_2023" to "TT16/2023",
        "TT33_2018" to "TT33/2018",
        "LAND_TYPE" to "Đất đai"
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
            modifier = Modifier.fillMaxSize().padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth(0.94f)
                    .fillMaxHeight(0.85f),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 10.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(18.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            Icons.Default.Palette,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            "THIẾT LẬP STYLE CHO LỚP",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Đóng")
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                // Point Section
                Text("DẠNG ĐIỂM (POINT)", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Kích thước: ${pointSize.toInt()} dp", fontSize = 12.sp, modifier = Modifier.width(110.dp))
                    Slider(
                        value = pointSize.coerceIn(4f, 32f),
                        onValueChange = { pointSize = it },
                        valueRange = 4f..32f,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text("Màu điểm:", fontSize = 12.sp)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    presetColors.forEach { color ->
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .padding(2.dp)
                                .clip(CircleShape)
                                .background(parseHexColor(color))
                                .border(if (pointColor == color) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else BorderStroke(0.dp, Color.Transparent), CircleShape)
                                .clickable { pointColor = color }
                        )
                    }
                }

                HorizontalDivider()

                // Line Section
                Text("DẠNG ĐƯỜNG (LINE)", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Độ dày nét: ${strokeWidth.toInt()} px", fontSize = 12.sp, modifier = Modifier.width(110.dp))
                    Slider(
                        value = strokeWidth.coerceIn(1f, 12f),
                        onValueChange = { strokeWidth = it },
                        valueRange = 1f..12f,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text("Kiểu nét đường:", fontSize = 12.sp)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    styles.forEach { (key, label) ->
                        FilterChip(
                            selected = strokeStyle == key,
                            onClick = { strokeStyle = key },
                            label = { Text(label, fontSize = 11.sp) }
                        )
                    }
                }
                Text("Màu đường / viền:", fontSize = 12.sp)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    presetColors.forEach { color ->
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .padding(2.dp)
                                .clip(CircleShape)
                                .background(parseHexColor(color))
                                .border(if (strokeColor == color) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else BorderStroke(0.dp, Color.Transparent), CircleShape)
                                .clickable { strokeColor = color }
                        )
                    }
                }

                HorizontalDivider()

                // Polygon Section
                Text("DẠNG VÙNG (POLYGON)", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Độ trong suốt: ${(opacity * 100).toInt()}%", fontSize = 12.sp, modifier = Modifier.width(110.dp))
                    Slider(
                        value = opacity.coerceIn(0.1f, 1.0f),
                        onValueChange = { opacity = it },
                        valueRange = 0.1f..1.0f,
                        modifier = Modifier.weight(1f)
                    )
                }

                Text("Chế độ tô màu (5 Chế độ):", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    colorModes.forEach { (key, label) ->
                        FilterChip(
                            selected = colorMode == key,
                            onClick = { colorMode = key },
                            label = { Text(label, fontSize = 11.sp, fontWeight = if (colorMode == key) FontWeight.Bold else FontWeight.Normal) }
                        )
                    }
                }

                if (colorMode == "DEFAULT") {
                    Text("Màu tô polygon (Mặc định trong suốt):", fontSize = 12.sp)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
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
                                        .padding(2.dp)
                                        .clip(CircleShape)
                                        .background(parseHexColor(color))
                                        .border(if (fillColor == color) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else BorderStroke(0.dp, Color.Transparent), CircleShape)
                                        .clickable { fillColor = color }
                                )
                            }
                        }
                    }
                } else {
                    Text("Chọn Cột Thuộc Tính Tô Màu:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = colorColumn.isBlank(),
                            onClick = { colorColumn = "" },
                            label = { Text("Tự động nhận diện", fontSize = 11.sp) }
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
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                    ) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            val title = when (colorMode) {
                                "TT16_2023" -> "Chú giải TT16/2023 BNNPTNT:"
                                "TT33_2018" -> "Chú giải TT33/2018 BNNPTNT:"
                                "LAND_TYPE" -> "Chú giải Loại đất (Quy chuẩn BNNMT):"
                                "AUTO" -> "Bảng màu tự động đa sắc theo danh mục:"
                                else -> "Tô màu tự chọn theo giá trị thuộc tính:"
                            }
                            Text(title, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            if (colorMode == "AUTO") {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    val palettePreview = com.baoverung.app.repository.ForestClassificationRepository.CATEGORICAL_PALETTE.take(8)
                                    palettePreview.forEach { hex ->
                                        Box(
                                            modifier = Modifier
                                                .size(22.dp)
                                                .background(parseHexColor(hex), RoundedCornerShape(4.dp))
                                                .border(1.dp, Color.Gray, RoundedCornerShape(4.dp))
                                        )
                                    }
                                }
                                Text("Mỗi mã đối tượng, lớp hoặc tên thuộc tính sẽ được gán tự động một màu phân biệt.", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            } else {
                                val items = if (colorMode == "LAND_TYPE") {
                                    com.baoverung.app.repository.ForestClassificationRepository.getLandTypes().take(6).map { it.code to it.vn to it.hex }
                                } else {
                                    com.baoverung.app.repository.ForestClassificationRepository.getForestTypes().take(6).map { it.code to it.vn to it.hex }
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

            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TextButton(onClick = onDismiss) { Text("HỦY") }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            onSaveStyle(layer.id, pointColor, pointSize, strokeColor, strokeWidth, strokeStyle, fillColor, opacity, colorMode, colorColumn.ifBlank { null })
                            onDismiss()
                        },
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("LƯU STYLE")
                    }
                }
            }
        }
    }
}
}
