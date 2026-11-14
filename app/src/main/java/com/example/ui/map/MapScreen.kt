package com.baoverung.app.ui.map















import androidx.compose.animation.core.*







import androidx.compose.foundation.BorderStroke







import androidx.compose.foundation.Canvas







import androidx.compose.foundation.background







import androidx.compose.foundation.clickable







import androidx.compose.foundation.rememberScrollState







import androidx.compose.foundation.verticalScroll







import androidx.compose.foundation.horizontalScroll







import androidx.compose.foundation.gestures.*







import androidx.compose.foundation.layout.*







import androidx.compose.foundation.lazy.LazyColumn







import androidx.compose.foundation.lazy.items







import androidx.compose.foundation.shape.CircleShape







import androidx.compose.foundation.shape.RoundedCornerShape







import androidx.compose.ui.draw.clip







import kotlinx.coroutines.delay







import androidx.compose.material.icons.Icons







import androidx.compose.material.icons.filled.*







import androidx.compose.material3.*







import androidx.compose.runtime.*







import androidx.compose.ui.Alignment







import androidx.compose.ui.Modifier







import androidx.compose.ui.draw.rotate







import androidx.compose.ui.geometry.Offset







import androidx.compose.ui.graphics.Color







import androidx.compose.ui.graphics.Path







import androidx.compose.ui.graphics.PathEffect







import androidx.compose.ui.graphics.asImageBitmap







import androidx.compose.ui.unit.IntSize







import androidx.compose.ui.unit.IntOffset







import androidx.compose.ui.graphics.drawscope.Stroke







import androidx.compose.ui.graphics.drawscope.rotate







import androidx.compose.ui.graphics.drawscope.withTransform







import androidx.compose.ui.input.pointer.pointerInput







import androidx.compose.ui.layout.ContentScale







import androidx.compose.ui.platform.LocalContext







import androidx.compose.ui.platform.LocalDensity







import androidx.compose.ui.platform.testTag







import androidx.compose.ui.text.font.FontWeight







import androidx.compose.ui.text.style.TextAlign







import androidx.compose.ui.text.style.TextOverflow







import androidx.compose.runtime.snapshots.SnapshotStateMap







import android.util.Log







import com.baoverung.app.util.GeometryUtils







import androidx.compose.ui.unit.dp







import androidx.compose.ui.unit.sp







import coil.compose.AsyncImage







import coil.compose.rememberAsyncImagePainter







import coil.request.ImageRequest







import kotlinx.coroutines.Dispatchers







import kotlinx.coroutines.withContext







import com.baoverung.app.data.local.entity.GisLayerEntity







import com.baoverung.app.data.model.GisFeature







import com.baoverung.app.data.model.GisShapeType







import com.baoverung.app.data.model.GpsPoint







import com.baoverung.app.data.model.TrackLogUiModel







import com.baoverung.app.data.model.PolygonUiModel







import com.baoverung.app.gis.GisAreaCalculator







import com.baoverung.app.ui.MeasurementMode







import com.baoverung.app.ui.components.SatelliteStatusBar







import androidx.compose.ui.graphics.asImageBitmap







import androidx.compose.ui.graphics.graphicsLayer







import androidx.compose.ui.graphics.nativeCanvas







import com.baoverung.app.gis.CoordinateSystemConverter







import com.baoverung.app.gis.MBTilesReader







import com.baoverung.app.ui.SyncStatus







import java.io.File







import kotlin.math.*















data class DOffset(val x: Double, val y: Double)















sealed class MapClickCandidate {







    abstract val title: String







    abstract val subtitle: String







    abstract val icon: androidx.compose.ui.graphics.vector.ImageVector







    abstract val tint: androidx.compose.ui.graphics.Color















    data class Gis(val feature: GisFeature, val layerName: String, val fileName: String) : MapClickCandidate() {







        override val title: String = (feature.attributes["Nhãn"]







            ?: feature.attributes["Tên"]







            ?: feature.attributes["Ten"] 







            ?: feature.attributes["ten"] 







            ?: feature.attributes["name"] 







            ?: feature.attributes["Nội dung"] 







            ?: feature.attributes["Tk"]?.let { "Tiểu khu $it" }







            ?: "Đối tượng GIS #${feature.id}").replace("\n", " ").trim()







        override val subtitle: String = "Lớp: $layerName (${feature.shapeType.name})"







        override val icon: androidx.compose.ui.graphics.vector.ImageVector = androidx.compose.material.icons.Icons.Default.Layers







        override val tint: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color(0xFF2E7D32)







    }















    data class Waypoint(val entity: com.baoverung.app.data.local.entity.WaypointEntity) : MapClickCandidate() {







        override val title: String = entity.title.ifBlank { "Điểm khảo sát #${entity.id}" }







        override val subtitle: String = if (!entity.photoPath.isNullOrEmpty()) "Ảnh khảo sát thực địa" else "Điểm mốc tọa độ (Waypoint)"







        override val icon: androidx.compose.ui.graphics.vector.ImageVector = if (!entity.photoPath.isNullOrEmpty()) androidx.compose.material.icons.Icons.Default.CameraAlt else androidx.compose.material.icons.Icons.Default.Place







        override val tint: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color(0xFF1976D2)







    }















    data class Patrol(val entity: com.baoverung.app.data.local.entity.PatrolLogEntity) : MapClickCandidate() {







        override val title: String = entity.incidentType.ifBlank { "Điểm tuần tra #${entity.id}" }







        override val subtitle: String = "Nhật ký tuần tra - ${entity.violationLocation.ifBlank { "Tại thực địa" }}"







        override val icon: androidx.compose.ui.graphics.vector.ImageVector = androidx.compose.material.icons.Icons.Default.Warning







        override val tint: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color(0xFFD32F2F)







    }















    data class Track(val trk: TrackLogUiModel) : MapClickCandidate() {







        override val title: String = trk.title.substringBefore(" (").trim().ifBlank { "Tuyến đường #${trk.id}" }







        override val subtitle: String = "Hành trình di chuyển (${com.baoverung.app.gis.GisAreaCalculator.formatDistance(trk.totalDistanceMeters, "m")})"







        override val icon: androidx.compose.ui.graphics.vector.ImageVector = androidx.compose.material.icons.Icons.Default.Timeline







        override val tint: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color(0xFFFF9800)







    }















    data class Polygon(val poly: PolygonUiModel) : MapClickCandidate() {







        override val title: String = poly.title.substringBefore(" (").trim().ifBlank { "Vùng đo #${poly.id}" }







        override val subtitle: String = "Vùng đo đạc (${com.baoverung.app.gis.GisAreaCalculator.formatArea(poly.areaSquareMeters, "ha")})"







        override val icon: androidx.compose.ui.graphics.vector.ImageVector = androidx.compose.material.icons.Icons.Default.CropSquare







        override val tint: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color(0xFF4CAF50)







    }















    data class FloraFauna(val entity: com.baoverung.app.data.local.entity.FloraFaunaLogEntity) : MapClickCandidate() {







        override val title: String = entity.vietnameseName.ifBlank { entity.scientificName.ifBlank { "Loài #${entity.id}" } }







        override val subtitle: String = "Điều tra ĐTV (${entity.habitatType})"







        override val icon: androidx.compose.ui.graphics.vector.ImageVector = androidx.compose.material.icons.Icons.Default.Grass







        override val tint: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color(0xFF388E3C)







    }















    data class NaturalImpact(val entity: com.baoverung.app.data.local.entity.NaturalImpactLogEntity) : MapClickCandidate() {







        override val title: String = entity.impactType.ifBlank { "Tác động #${entity.id}" }







        override val subtitle: String = "Tác động tự nhiên - Mức độ: ${entity.fireSeverity}"







        override val icon: androidx.compose.ui.graphics.vector.ImageVector = androidx.compose.material.icons.Icons.Default.ReportProblem







        override val tint: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color(0xFFE64A19)







    }







}















private fun formatDualLabel(text: String): String {
    if (text.isBlank()) return ""
    val trimmed = text.trim()
    val lines = trimmed.lines().map { it.trim() }.filter { it.isNotEmpty() }
    
    // Đã là 3 dòng có vạch phân cách ở giữa (─── hoặc --- hoặc ___): chuẩn hóa độ dài dấu gạch (-) bằng độ dài chữ
    if (lines.size == 3 && lines[1].all { it == '─' || it == '-' || it == '_' || it == '—' }) {
        val top = lines[0]
        val bottom = lines[2]
        val sepLen = maxOf(top.length, bottom.length)
        val separator = "-".repeat(maxOf(1, sepLen))
        return "$top\n$separator\n$bottom"
    }
    // 2 dòng -> Hàng trên và hàng dưới, chèn dấu gạch (-) ở giữa có độ dài theo độ dài của chữ
    if (lines.size == 2) {
        val top = lines[0]
        val bottom = lines[1]
        val sepLen = maxOf(top.length, bottom.length)
        val separator = "-".repeat(maxOf(1, sepLen))
        return "$top\n$separator\n$bottom"
    }
    // 1 dòng chứa dấu phân số " / "
    if (lines.size == 1 && lines[0].contains(" / ")) {
        val parts = lines[0].split(" / ", limit = 2)
        if (parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank()) {
            val top = parts[0].trim()
            val bottom = parts[1].trim()
            val sepLen = maxOf(top.length, bottom.length)
            val separator = "-".repeat(maxOf(1, sepLen))
            return "$top\n$separator\n$bottom"
        }
    }
    // Nhãn đơn: Giữ nguyên vẹn 1 hàng, TUYỆT ĐỐI không chèn dấu gạch chân hay vạch kẻ
    return trimmed
}







private fun latLonToWorld(lat: Double, lon: Double, zoom: Float): DOffset {







    if (lat.isNaN() || lon.isNaN() || lat.isInfinite() || lon.isInfinite()) {







        return DOffset(0.0, 0.0)







    }







    val safeZoom = zoom.coerceIn(1f, 23f).toDouble()







    val scale = 256.0 * 2.0.pow(safeZoom)







    val safeLon = lon.coerceIn(-180.0, 180.0)







    val x = (safeLon + 180.0) / 360.0 * scale







    val safeLat = lat.coerceIn(-85.05112878, 85.05112878)







    val latRad = Math.toRadians(safeLat)







    val tanVal = tan(latRad)







    val cosVal = cos(latRad)







    if (cosVal == 0.0) return DOffset(x, 0.0)







    val y = (1.0 - ln(tanVal + 1.0 / cosVal) / PI) / 2.0 * scale







    if (x.isNaN() || y.isNaN() || x.isInfinite() || y.isInfinite()) {







        return DOffset(0.0, 0.0)







    }







    return DOffset(x, y)







}















private fun worldToLatLon(worldX: Double, worldY: Double, zoom: Float): Pair<Double, Double> {







    if (worldX.isNaN() || worldY.isNaN() || worldX.isInfinite() || worldY.isInfinite()) {







        return Pair(0.0, 0.0)







    }







    val safeZoom = zoom.coerceIn(1f, 23f).toDouble()







    val scale = 256.0 * 2.0.pow(safeZoom)







    val lon = (worldX / scale) * 360.0 - 180.0







    val n = PI - 2.0 * PI * (worldY / scale)







    val latRad = atan(sinh(n))







    val lat = Math.toDegrees(latRad)







    if (lat.isNaN() || lon.isNaN() || lat.isInfinite() || lon.isInfinite()) {







        return Pair(0.0, 0.0)







    }







    return Pair(lat, lon)







}















private fun Offset.rotateAround(center: Offset, degrees: Float): Offset {







    val angleRad = Math.toRadians(degrees.toDouble())







    val cosA = cos(angleRad).toFloat()







    val sinA = sin(angleRad).toFloat()







    val dx = x - center.x







    val dy = y - center.y







    return Offset(







        x = center.x + (dx * cosA - dy * sinA),







        y = center.y + (dx * sinA + dy * cosA)







    )







}















private fun createVietnamFlagBitmap(): android.graphics.Bitmap {







    val width = 48







    val height = 32







    val bmp = android.graphics.Bitmap.createBitmap(width, height, android.graphics.Bitmap.Config.ARGB_8888)







    val canvas = android.graphics.Canvas(bmp)







    







    val paint = android.graphics.Paint().apply {







        color = android.graphics.Color.parseColor("#DA251D")







        isAntiAlias = true







    }







    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)















    paint.color = android.graphics.Color.parseColor("#FFCD00")







    val path = android.graphics.Path()







    val cx = width / 2f







    val cy = height / 2f







    val rOuter = height * 0.35f







    val rInner = rOuter * 0.382f







    for (i in 0 until 10) {







        val angle = Math.toRadians((i * 36 - 90).toDouble())







        val r = if (i % 2 == 0) rOuter else rInner







        val x = cx + (r * kotlin.math.cos(angle)).toFloat()







        val y = cy + (r * kotlin.math.sin(angle)).toFloat()







        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)







    }







    path.close()







    canvas.drawPath(path, paint)







    return bmp







}















private fun createGpsLocationBitmap(): android.graphics.Bitmap {







    val size = 64







    val bmp = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)







    val canvas = android.graphics.Canvas(bmp)







    val center = size / 2f







    







    val paint = android.graphics.Paint().apply {







        isAntiAlias = true







    }







    







    // Outer Google Blue Halo Pulse (#334285F4)







    paint.color = android.graphics.Color.parseColor("#334285F4")







    canvas.drawCircle(center, center, 30f, paint)







    







    // Outer White Border Ring (#FFFFFF)







    paint.color = android.graphics.Color.WHITE







    canvas.drawCircle(center, center, 18f, paint)







    







    // Inner Google Blue Solid Dot (#4285F4)







    paint.color = android.graphics.Color.parseColor("#4285F4")







    canvas.drawCircle(center, center, 13f, paint)







    







    // White Core Dot







    paint.color = android.graphics.Color.WHITE







    canvas.drawCircle(center, center, 4f, paint)







    







    return bmp







}















fun createCustomIconBitmap(iconType: String, colorHex: String, sizeDp: Int): android.graphics.Bitmap {







    val sizePx = (sizeDp * 1.5f).toInt().coerceIn(36, 128)







    val bmp = android.graphics.Bitmap.createBitmap(sizePx, sizePx, android.graphics.Bitmap.Config.ARGB_8888)







    val canvas = android.graphics.Canvas(bmp)







    







    val colorInt = try {







        android.graphics.Color.parseColor(colorHex)







    } catch (_: Exception) {







        android.graphics.Color.RED







    }







    







    val center = sizePx / 2f







    val radius = sizePx / 2f - 4f







    







    // Outer Circle / Pin Background







    val bgPaint = android.graphics.Paint().apply {







        color = colorInt







        isAntiAlias = true







        style = android.graphics.Paint.Style.FILL







    }







    canvas.drawCircle(center, center, radius, bgPaint)







    







    // White Border Ring







    val borderPaint = android.graphics.Paint().apply {







        color = android.graphics.Color.WHITE







        isAntiAlias = true







        style = android.graphics.Paint.Style.STROKE







        strokeWidth = (sizePx * 0.08f).coerceAtLeast(3f)







    }







    canvas.drawCircle(center, center, radius - borderPaint.strokeWidth / 2f, borderPaint)







    







    // Inner Symbol Drawing







    val iconPaint = android.graphics.Paint().apply {







        color = android.graphics.Color.WHITE







        isAntiAlias = true







        style = android.graphics.Paint.Style.FILL







    }







    val strokeWhitePaint = android.graphics.Paint().apply {







        color = android.graphics.Color.WHITE







        isAntiAlias = true







        style = android.graphics.Paint.Style.STROKE







        strokeWidth = (sizePx * 0.06f).coerceAtLeast(2.2f)







        strokeCap = android.graphics.Paint.Cap.ROUND







        strokeJoin = android.graphics.Paint.Join.ROUND







    }







    val cutPaint = android.graphics.Paint().apply {







        color = colorInt







        isAntiAlias = true







        style = android.graphics.Paint.Style.FILL







    }







    val cutStrokePaint = android.graphics.Paint().apply {







        color = colorInt







        isAntiAlias = true







        style = android.graphics.Paint.Style.STROKE







        strokeWidth = (sizePx * 0.055f).coerceAtLeast(2f)







        strokeCap = android.graphics.Paint.Cap.ROUND







    }







    







    val lower = iconType.lowercase().trim()







    when {







        // --- GROUP 1: IMAGE ICONS (camera, photo, gallery, lens, picture) ---







        lower == "camera" -> {







            val rect = android.graphics.RectF(center - radius * 0.5f, center - radius * 0.28f, center + radius * 0.5f, center + radius * 0.42f)







            canvas.drawRoundRect(rect, 6f, 6f, iconPaint)







            val topRect = android.graphics.RectF(center - radius * 0.22f, center - radius * 0.44f, center + radius * 0.22f, center - radius * 0.26f)







            canvas.drawRoundRect(topRect, 3f, 3f, iconPaint)







            canvas.drawCircle(center, center + radius * 0.07f, radius * 0.23f, cutPaint)







            canvas.drawCircle(center, center + radius * 0.07f, radius * 0.1f, iconPaint)







            canvas.drawCircle(center + radius * 0.32f, center - radius * 0.12f, radius * 0.06f, cutPaint)







        }







        lower == "photo" || lower == "image" -> {







            val rect = android.graphics.RectF(center - radius * 0.48f, center - radius * 0.38f, center + radius * 0.48f, center + radius * 0.38f)







            canvas.drawRoundRect(rect, 5f, 5f, strokeWhitePaint)







            canvas.drawCircle(center - radius * 0.22f, center - radius * 0.14f, radius * 0.1f, iconPaint)







            val mPath = android.graphics.Path().apply {







                moveTo(center - radius * 0.4f, center + radius * 0.32f)







                lineTo(center - radius * 0.12f, center - radius * 0.02f)







                lineTo(center + radius * 0.08f, center + radius * 0.18f)







                lineTo(center + radius * 0.24f, center + radius * 0.02f)







                lineTo(center + radius * 0.42f, center + radius * 0.32f)







                close()







            }







            canvas.drawPath(mPath, iconPaint)







        }







        lower == "gallery" -> {







            val backRect = android.graphics.RectF(center - radius * 0.32f, center - radius * 0.46f, center + radius * 0.46f, center + radius * 0.16f)







            canvas.drawRoundRect(backRect, 4f, 4f, strokeWhitePaint)







            val frontRect = android.graphics.RectF(center - radius * 0.48f, center - radius * 0.2f, center + radius * 0.28f, center + radius * 0.44f)







            canvas.drawRoundRect(frontRect, 4f, 4f, iconPaint)







            canvas.drawCircle(center - radius * 0.26f, center - radius * 0.02f, radius * 0.08f, cutPaint)







            val mPath = android.graphics.Path().apply {







                moveTo(center - radius * 0.4f, center + radius * 0.36f)







                lineTo(center - radius * 0.16f, center + radius * 0.08f)







                lineTo(center + radius * 0.02f, center + radius * 0.26f)







                lineTo(center + radius * 0.12f, center + radius * 0.15f)







                lineTo(center + radius * 0.22f, center + radius * 0.36f)







                close()







            }







            canvas.drawPath(mPath, cutPaint)







        }







        lower == "lens" -> {







            canvas.drawCircle(center, center, radius * 0.45f, strokeWhitePaint)







            canvas.drawCircle(center, center, radius * 0.18f, iconPaint)







            canvas.drawLine(center, center - radius * 0.58f, center, center - radius * 0.35f, strokeWhitePaint)







            canvas.drawLine(center, center + radius * 0.35f, center, center + radius * 0.58f, strokeWhitePaint)







            canvas.drawLine(center - radius * 0.58f, center, center - radius * 0.35f, center, strokeWhitePaint)







            canvas.drawLine(center + radius * 0.35f, center, center + radius * 0.58f, center, strokeWhitePaint)







        }







        lower == "picture" -> {







            val frame = android.graphics.RectF(center - radius * 0.42f, center - radius * 0.42f, center + radius * 0.42f, center + radius * 0.46f)







            canvas.drawRoundRect(frame, 4f, 4f, iconPaint)







            val inner = android.graphics.RectF(center - radius * 0.32f, center - radius * 0.32f, center + radius * 0.32f, center + radius * 0.18f)







            canvas.drawRect(inner, cutPaint)







            val mPath = android.graphics.Path().apply {







                moveTo(center - radius * 0.26f, center + radius * 0.14f)







                lineTo(center - radius * 0.05f, center - radius * 0.12f)







                lineTo(center + radius * 0.12f, center + radius * 0.05f)







                lineTo(center + radius * 0.26f, center + radius * 0.14f)







                close()







            }







            canvas.drawPath(mPath, iconPaint)







        }















        // --- GROUP 2: POINT ICONS (pin, flag, star, circle, tree) ---







        lower == "pin" || lower == "location_pin" -> {







            val pPath = android.graphics.Path().apply {







                moveTo(center, center + radius * 0.56f)







                cubicTo(center - radius * 0.55f, center + radius * 0.1f, center - radius * 0.48f, center - radius * 0.52f, center, center - radius * 0.52f)







                cubicTo(center + radius * 0.48f, center - radius * 0.52f, center + radius * 0.55f, center + radius * 0.1f, center, center + radius * 0.56f)







                close()







            }







            canvas.drawPath(pPath, iconPaint)







            canvas.drawCircle(center, center - radius * 0.14f, radius * 0.18f, cutPaint)







        }







        lower == "flag" -> {







            val poleX = center - radius * 0.28f







            canvas.drawLine(poleX, center - radius * 0.5f, poleX, center + radius * 0.52f, strokeWhitePaint)







            val fPath = android.graphics.Path().apply {







                moveTo(poleX, center - radius * 0.48f)







                lineTo(center + radius * 0.46f, center - radius * 0.22f)







                lineTo(poleX, center + radius * 0.04f)







                close()







            }







            canvas.drawPath(fPath, iconPaint)







        }







        lower == "star" -> {







            val sPath = android.graphics.Path()







            val rOuter = radius * 0.55f







            val rInner = rOuter * 0.42f







            for (i in 0 until 10) {







                val angle = Math.toRadians((i * 36 - 90).toDouble())







                val r = if (i % 2 == 0) rOuter else rInner







                val x = center + (r * kotlin.math.cos(angle)).toFloat()







                val y = center + (r * kotlin.math.sin(angle)).toFloat()







                if (i == 0) sPath.moveTo(x, y) else sPath.lineTo(x, y)







            }







            sPath.close()







            canvas.drawPath(sPath, iconPaint)







        }







        lower == "circle" -> {







            canvas.drawCircle(center, center, radius * 0.44f, strokeWhitePaint)







            canvas.drawCircle(center, center, radius * 0.18f, iconPaint)







        }















        // --- GROUP 3: INCIDENT ICONS (a4, note, ledger, report, contract) ---







        lower == "a4" -> {







            val docPath = android.graphics.Path().apply {







                moveTo(center - radius * 0.36f, center - radius * 0.5f)







                lineTo(center + radius * 0.16f, center - radius * 0.5f)







                lineTo(center + radius * 0.36f, center - radius * 0.3f)







                lineTo(center + radius * 0.36f, center + radius * 0.5f)







                lineTo(center - radius * 0.36f, center + radius * 0.5f)







                close()







            }







            canvas.drawPath(docPath, iconPaint)







            canvas.drawLine(center - radius * 0.22f, center - radius * 0.15f, center + radius * 0.22f, center - radius * 0.15f, cutStrokePaint)







            canvas.drawLine(center - radius * 0.22f, center + radius * 0.06f, center + radius * 0.22f, center + radius * 0.06f, cutStrokePaint)







            canvas.drawLine(center - radius * 0.22f, center + radius * 0.27f, center + radius * 0.08f, center + radius * 0.27f, cutStrokePaint)







        }







        lower == "note" || lower == "notebook" || lower == "book" -> {







            val rect = android.graphics.RectF(center - radius * 0.35f, center - radius * 0.48f, center + radius * 0.38f, center + radius * 0.48f)







            canvas.drawRoundRect(rect, 4f, 4f, iconPaint)







            for (dy in listOf(-0.28f, 0f, 0.28f)) {







                canvas.drawLine(center - radius * 0.46f, center + radius * dy, center - radius * 0.26f, center + radius * dy, cutStrokePaint)







            }







            val labelRect = android.graphics.RectF(center - radius * 0.16f, center - radius * 0.26f, center + radius * 0.24f, center - radius * 0.02f)







            canvas.drawRoundRect(labelRect, 2f, 2f, cutPaint)







            canvas.drawLine(center - radius * 0.16f, center + radius * 0.18f, center + radius * 0.24f, center + radius * 0.18f, cutStrokePaint)







        }







        lower == "ledger" -> {







            val shieldPath = android.graphics.Path().apply {







                moveTo(center, center - radius * 0.54f)







                lineTo(center + radius * 0.44f, center - radius * 0.34f)







                lineTo(center + radius * 0.44f, center + radius * 0.02f)







                quadTo(center + radius * 0.44f, center + radius * 0.42f, center, center + radius * 0.56f)







                quadTo(center - radius * 0.44f, center + radius * 0.42f, center - radius * 0.44f, center + radius * 0.02f)







                lineTo(center - radius * 0.44f, center - radius * 0.34f)







                close()







            }







            canvas.drawPath(shieldPath, iconPaint)







            canvas.drawLine(center, center - radius * 0.24f, center, center + radius * 0.12f, cutStrokePaint)







            canvas.drawCircle(center, center + radius * 0.28f, radius * 0.06f, cutPaint)







        }







        lower == "report" -> {







            val boardRect = android.graphics.RectF(center - radius * 0.38f, center - radius * 0.4f, center + radius * 0.38f, center + radius * 0.5f)







            canvas.drawRoundRect(boardRect, 5f, 5f, iconPaint)







            val clipRect = android.graphics.RectF(center - radius * 0.18f, center - radius * 0.52f, center + radius * 0.18f, center - radius * 0.32f)







            canvas.drawRoundRect(clipRect, 3f, 3f, iconPaint)







            val checkPath = android.graphics.Path().apply {







                moveTo(center - radius * 0.18f, center + radius * 0.08f)







                lineTo(center - radius * 0.04f, center + radius * 0.22f)







                lineTo(center + radius * 0.22f, center - radius * 0.08f)







            }







            canvas.drawPath(checkPath, cutStrokePaint)







        }







        lower == "contract" -> {







            canvas.save()







            canvas.rotate(-35f, center - radius * 0.05f, center - radius * 0.22f)







            val headRect = android.graphics.RectF(center - radius * 0.34f, center - radius * 0.34f, center + radius * 0.24f, center - radius * 0.1f)







            canvas.drawRoundRect(headRect, 3f, 3f, iconPaint)







            canvas.restore()







            canvas.drawLine(center - radius * 0.05f, center - radius * 0.15f, center + radius * 0.38f, center + radius * 0.28f, strokeWhitePaint)







            val baseRect = android.graphics.RectF(center - radius * 0.42f, center + radius * 0.34f, center + radius * 0.24f, center + radius * 0.46f)







            canvas.drawRoundRect(baseRect, 3f, 3f, iconPaint)







        }















        // --- GROUP 4: FLORA & FAUNA ICONS (tree, forest, eco, nature, grass) ---







        lower == "tree" || lower == "plant" -> {







            val path = android.graphics.Path().apply {







                moveTo(center, center - radius * 0.55f)







                lineTo(center + radius * 0.45f, center + radius * 0.12f)







                lineTo(center + radius * 0.2f, center + radius * 0.12f)







                lineTo(center + radius * 0.48f, center + radius * 0.48f)







                lineTo(center - radius * 0.48f, center + radius * 0.48f)







                lineTo(center - radius * 0.2f, center + radius * 0.12f)







                lineTo(center - radius * 0.45f, center + radius * 0.12f)







                close()







            }







            canvas.drawPath(path, iconPaint)







            canvas.drawRect(center - radius * 0.11f, center + radius * 0.48f, center + radius * 0.11f, center + radius * 0.68f, iconPaint)







        }







        lower == "forest" -> {







            val leftTree = android.graphics.Path().apply {







                moveTo(center - radius * 0.24f, center - radius * 0.38f)







                lineTo(center + radius * 0.04f, center + radius * 0.22f)







                lineTo(center - radius * 0.52f, center + radius * 0.22f)







                close()







            }







            canvas.drawPath(leftTree, iconPaint)







            canvas.drawRect(center - radius * 0.3f, center + radius * 0.22f, center - radius * 0.18f, center + radius * 0.44f, iconPaint)







            val rightTree = android.graphics.Path().apply {







                moveTo(center + radius * 0.2f, center - radius * 0.5f)







                lineTo(center + radius * 0.54f, center + radius * 0.28f)







                lineTo(center - radius * 0.14f, center + radius * 0.28f)







                close()







            }







            canvas.drawPath(rightTree, iconPaint)







            canvas.drawRect(center + radius * 0.13f, center + radius * 0.28f, center + radius * 0.27f, center + radius * 0.52f, iconPaint)







        }







        lower == "eco" || lower == "leaf" -> {







            val leafPath = android.graphics.Path().apply {







                moveTo(center + radius * 0.42f, center - radius * 0.42f)







                cubicTo(center - radius * 0.18f, center - radius * 0.42f, center - radius * 0.44f, center - radius * 0.1f, center - radius * 0.42f, center + radius * 0.36f)







                cubicTo(center + radius * 0.08f, center + radius * 0.38f, center + radius * 0.42f, center + radius * 0.12f, center + radius * 0.42f, center - radius * 0.42f)







                close()







            }







            canvas.drawPath(leafPath, iconPaint)







            canvas.drawLine(center - radius * 0.42f, center + radius * 0.42f, center + radius * 0.16f, center - radius * 0.16f, cutStrokePaint)







        }







        lower == "nature" || lower == "paw" -> {







            val padRect = android.graphics.RectF(center - radius * 0.28f, center + radius * 0.02f, center + radius * 0.28f, center + radius * 0.44f)







            canvas.drawOval(padRect, iconPaint)







            canvas.drawCircle(center - radius * 0.36f, center - radius * 0.12f, radius * 0.11f, iconPaint)







            canvas.drawCircle(center - radius * 0.14f, center - radius * 0.3f, radius * 0.11f, iconPaint)







            canvas.drawCircle(center + radius * 0.14f, center - radius * 0.3f, radius * 0.11f, iconPaint)







            canvas.drawCircle(center + radius * 0.36f, center - radius * 0.12f, radius * 0.11f, iconPaint)







        }







        lower == "grass" || lower == "sprout" -> {







            canvas.drawLine(center, center + radius * 0.44f, center, center - radius * 0.18f, strokeWhitePaint)







            val leftLeaf = android.graphics.Path().apply {







                moveTo(center, center + radius * 0.08f)







                cubicTo(center, center - radius * 0.22f, center - radius * 0.42f, center - radius * 0.3f, center - radius * 0.42f, center - radius * 0.3f)







                cubicTo(center - radius * 0.42f, center - radius * 0.02f, center - radius * 0.2f, center + radius * 0.08f, center, center + radius * 0.08f)







                close()







            }







            canvas.drawPath(leftLeaf, iconPaint)







            val rightLeaf = android.graphics.Path().apply {







                moveTo(center, center - radius * 0.04f)







                cubicTo(center, center - radius * 0.34f, center + radius * 0.42f, center - radius * 0.42f, center + radius * 0.42f, center - radius * 0.42f)







                cubicTo(center + radius * 0.42f, center - radius * 0.14f, center + radius * 0.2f, center - radius * 0.04f, center, center - radius * 0.04f)







                close()







            }







            canvas.drawPath(rightLeaf, iconPaint)







            canvas.drawLine(center - radius * 0.32f, center + radius * 0.44f, center + radius * 0.32f, center + radius * 0.44f, strokeWhitePaint)







        }















        // --- GROUP 5: NATURAL IMPACT ICONS (warning, fire, alert, storm, flood) ---







        lower == "warning" -> {







            val path = android.graphics.Path().apply {







                moveTo(center, center - radius * 0.54f)







                lineTo(center + radius * 0.5f, center + radius * 0.42f)







                lineTo(center - radius * 0.5f, center + radius * 0.42f)







                close()







            }







            canvas.drawPath(path, iconPaint)







            canvas.drawLine(center, center - radius * 0.18f, center, center + radius * 0.14f, cutStrokePaint)







            canvas.drawCircle(center, center + radius * 0.29f, radius * 0.055f, cutPaint)







        }







        lower == "fire" -> {







            val firePath = android.graphics.Path().apply {







                moveTo(center + radius * 0.04f, center - radius * 0.56f)







                cubicTo(center + radius * 0.44f, center - radius * 0.2f, center + radius * 0.46f, center + radius * 0.24f, center + radius * 0.24f, center + radius * 0.46f)







                cubicTo(center + radius * 0.08f, center + radius * 0.58f, center - radius * 0.22f, center + radius * 0.54f, center - radius * 0.34f, center + radius * 0.32f)







                cubicTo(center - radius * 0.44f, center + radius * 0.12f, center - radius * 0.24f, center - radius * 0.22f, center - radius * 0.14f, center - radius * 0.22f)







                cubicTo(center - radius * 0.18f, center - radius * 0.02f, center - radius * 0.06f, center - radius * 0.02f, center + radius * 0.04f, center - radius * 0.56f)







                close()







            }







            canvas.drawPath(firePath, iconPaint)







            canvas.drawCircle(center - radius * 0.02f, center + radius * 0.26f, radius * 0.14f, cutPaint)







        }







        lower == "alert" || lower == "landslide" -> {







            val slopePath = android.graphics.Path().apply {







                moveTo(center - radius * 0.48f, center + radius * 0.44f)







                lineTo(center - radius * 0.48f, center - radius * 0.32f)







                lineTo(center + radius * 0.32f, center + radius * 0.44f)







                close()







            }







            canvas.drawPath(slopePath, iconPaint)







            canvas.drawCircle(center + radius * 0.18f, center - radius * 0.24f, radius * 0.13f, iconPaint)







            canvas.drawCircle(center + radius * 0.4f, center + radius * 0.04f, radius * 0.1f, iconPaint)







            canvas.drawCircle(center + radius * 0.06f, center + radius * 0.02f, radius * 0.08f, iconPaint)







        }







        lower == "storm" -> {







            val boltPath = android.graphics.Path().apply {







                moveTo(center + radius * 0.1f, center - radius * 0.56f)







                lineTo(center - radius * 0.36f, center + radius * 0.06f)







                lineTo(center - radius * 0.02f, center + radius * 0.06f)







                lineTo(center - radius * 0.14f, center + radius * 0.56f)







                lineTo(center + radius * 0.38f, center - radius * 0.08f)







                lineTo(center + radius * 0.04f, center - radius * 0.08f)







                close()







            }







            canvas.drawPath(boltPath, iconPaint)







        }







        lower == "flood" -> {







            for (dy in listOf(-0.24f, 0.02f, 0.28f)) {







                val y = center + radius * dy







                val wavePath = android.graphics.Path().apply {







                    moveTo(center - radius * 0.46f, y)







                    quadTo(center - radius * 0.23f, y - radius * 0.16f, center, y)







                    quadTo(center + radius * 0.23f, y + radius * 0.16f, center + radius * 0.46f, y)







                }







                canvas.drawPath(wavePath, strokeWhitePaint)







            }







        }







        else -> {







            val zipIcon = com.baoverung.app.gis.PatternStyleManager.getIcon(lower)







            if (zipIcon != null) {







                val dst = android.graphics.RectF(center - radius * 0.55f, center - radius * 0.55f, center + radius * 0.55f, center + radius * 0.55f)







                canvas.drawBitmap(zipIcon, null, dst, null)







            } else {







                canvas.drawCircle(center, center, radius * 0.35f, iconPaint)







            }







        }







    }







    







    return bmp







}















fun createMapToolbarIconBitmap(toolType: String, isActive: Boolean = false, sizePx: Int = 96): android.graphics.Bitmap {







    val bmp = android.graphics.Bitmap.createBitmap(sizePx, sizePx, android.graphics.Bitmap.Config.ARGB_8888)







    val canvas = android.graphics.Canvas(bmp)







    val cx = sizePx / 2f







    val cy = sizePx / 2f







    val r = sizePx / 2f - 4f















    val bgPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {







        style = android.graphics.Paint.Style.FILL







    }







    val borderPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {







        style = android.graphics.Paint.Style.STROKE







        strokeWidth = (sizePx * 0.045f).coerceAtLeast(3f)







    }







    val fillPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {







        style = android.graphics.Paint.Style.FILL







    }







    val strokePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {







        style = android.graphics.Paint.Style.STROKE







        strokeWidth = (sizePx * 0.058f).coerceAtLeast(3.2f)







        strokeCap = android.graphics.Paint.Cap.ROUND







        strokeJoin = android.graphics.Paint.Join.ROUND







    }















    when (toolType) {







        "basemap" -> {







            bgPaint.color = android.graphics.Color.parseColor("#D91E293B")







            borderPaint.color = android.graphics.Color.parseColor("#FFB300")







            canvas.drawCircle(cx, cy, r, bgPaint)







            canvas.drawCircle(cx, cy, r - borderPaint.strokeWidth / 2f, borderPaint)







            strokePaint.color = android.graphics.Color.parseColor("#FBBF24")







            canvas.drawCircle(cx, cy, r * 0.52f, strokePaint)







            canvas.drawOval(android.graphics.RectF(cx - r * 0.24f, cy - r * 0.52f, cx + r * 0.24f, cy + r * 0.52f), strokePaint)







            canvas.drawLine(cx - r * 0.50f, cy, cx + r * 0.50f, cy, strokePaint)







        }







        "gis_layers" -> {







            bgPaint.color = android.graphics.Color.parseColor("#D91E293B")







            borderPaint.color = android.graphics.Color.parseColor("#4ADE80")







            canvas.drawCircle(cx, cy, r, bgPaint)







            canvas.drawCircle(cx, cy, r - borderPaint.strokeWidth / 2f, borderPaint)







            fillPaint.color = android.graphics.Color.parseColor("#4ADE80")







            strokePaint.color = android.graphics.Color.parseColor("#4ADE80")







            val topDiamond = android.graphics.Path().apply {







                moveTo(cx, cy - r * 0.44f)







                lineTo(cx + r * 0.48f, cy - r * 0.14f)







                lineTo(cx, cy + r * 0.14f)







                lineTo(cx - r * 0.48f, cy - r * 0.14f)







                close()







            }







            canvas.drawPath(topDiamond, fillPaint)







            val midPath = android.graphics.Path().apply {







                moveTo(cx - r * 0.46f, cy + r * 0.08f)







                lineTo(cx, cy + r * 0.34f)







                lineTo(cx + r * 0.46f, cy + r * 0.08f)







            }







            canvas.drawPath(midPath, strokePaint)







            val botPath = android.graphics.Path().apply {







                moveTo(cx - r * 0.46f, cy + r * 0.26f)







                lineTo(cx, cy + r * 0.52f)







                lineTo(cx + r * 0.46f, cy + r * 0.26f)







            }







            canvas.drawPath(botPath, strokePaint)







        }







        "coord_converter" -> {







            bgPaint.color = android.graphics.Color.parseColor("#D91E293B")







            borderPaint.color = android.graphics.Color.parseColor("#38BDF8")







            canvas.drawCircle(cx, cy, r, bgPaint)







            canvas.drawCircle(cx, cy, r - borderPaint.strokeWidth / 2f, borderPaint)







            strokePaint.color = android.graphics.Color.parseColor("#38BDF8")







            canvas.drawLine(cx - r * 0.42f, cy - r * 0.18f, cx + r * 0.42f, cy - r * 0.18f, strokePaint)







            canvas.drawLine(cx + r * 0.18f, cy - r * 0.38f, cx + r * 0.42f, cy - r * 0.18f, strokePaint)







            canvas.drawLine(cx + r * 0.18f, cy + r * 0.02f, cx + r * 0.42f, cy - r * 0.18f, strokePaint)







            canvas.drawLine(cx + r * 0.42f, cy + r * 0.18f, cx - r * 0.42f, cy + r * 0.18f, strokePaint)







            canvas.drawLine(cx - r * 0.18f, cy - r * 0.02f, cx - r * 0.42f, cy + r * 0.18f, strokePaint)







            canvas.drawLine(cx - r * 0.18f, cy + r * 0.38f, cx - r * 0.42f, cy + r * 0.18f, strokePaint)







        }







                "settings" -> {
            bgPaint.color = android.graphics.Color.parseColor("#D91E293B")
            borderPaint.color = android.graphics.Color.parseColor("#38BDF8")
            canvas.drawCircle(cx, cy, r, bgPaint)
            canvas.drawCircle(cx, cy, r - borderPaint.strokeWidth / 2f, borderPaint)

            fillPaint.color = android.graphics.Color.parseColor("#38BDF8")
            strokePaint.color = android.graphics.Color.parseColor("#38BDF8")
            strokePaint.strokeWidth = (sizePx * 0.05f).coerceAtLeast(3f)

            canvas.drawCircle(cx, cy, r * 0.30f, strokePaint)
            val holePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                style = android.graphics.Paint.Style.FILL
                color = android.graphics.Color.parseColor("#1E293B")
            }
            canvas.drawCircle(cx, cy, r * 0.12f, holePaint)

            for (i in 0 until 8) {
                val angle = i * Math.PI / 4.0
                val toothW = r * 0.10f
                val toothR1 = r * 0.28f
                val toothR2 = r * 0.46f
                val cosA = Math.cos(angle).toFloat()
                val sinA = Math.sin(angle).toFloat()
                val perpCos = -sinA
                val perpSin = cosA
                val toothPath = android.graphics.Path().apply {
                    moveTo(cx + cosA * toothR1 - perpCos * toothW * 0.8f, cy + sinA * toothR1 - perpSin * toothW * 0.8f)
                    lineTo(cx + cosA * toothR2 - perpCos * toothW * 0.5f, cy + sinA * toothR2 - perpSin * toothW * 0.5f)
                    lineTo(cx + cosA * toothR2 + perpCos * toothW * 0.5f, cy + sinA * toothR2 + perpSin * toothW * 0.5f)
                    lineTo(cx + cosA * toothR1 + perpCos * toothW * 0.8f, cy + sinA * toothR1 + perpSin * toothW * 0.8f)
                    close()
                }
                canvas.drawPath(toothPath, fillPaint)
            }
        }
        "contour" -> {







            bgPaint.color = if (isActive) android.graphics.Color.parseColor("#4ADE80") else android.graphics.Color.parseColor("#D91E293B")







            borderPaint.color = if (isActive) android.graphics.Color.WHITE else android.graphics.Color.parseColor("#7DD3FC")







            canvas.drawCircle(cx, cy, r, bgPaint)







            canvas.drawCircle(cx, cy, r - borderPaint.strokeWidth / 2f, borderPaint)







            strokePaint.color = if (isActive) android.graphics.Color.parseColor("#0F172A") else android.graphics.Color.parseColor("#7DD3FC")







            canvas.drawOval(android.graphics.RectF(cx - r * 0.54f, cy - r * 0.26f, cx + r * 0.54f, cy + r * 0.26f), strokePaint)







            canvas.drawOval(android.graphics.RectF(cx - r * 0.26f, cy - r * 0.54f, cx + r * 0.26f, cy + r * 0.54f), strokePaint)







        }







        "compass" -> {







            bgPaint.color = android.graphics.Color.parseColor("#D91E293B")







            borderPaint.color = android.graphics.Color.parseColor("#94A3B8")







            canvas.drawCircle(cx, cy, r, bgPaint)







            canvas.drawCircle(cx, cy, r - borderPaint.strokeWidth / 2f, borderPaint)







            val northNeedle = android.graphics.Path().apply {







                moveTo(cx, cy - r * 0.58f)







                lineTo(cx + r * 0.20f, cy)







                lineTo(cx - r * 0.20f, cy)







                close()







            }







            fillPaint.color = android.graphics.Color.parseColor("#EF4444")







            canvas.drawPath(northNeedle, fillPaint)







            val southNeedle = android.graphics.Path().apply {







                moveTo(cx, cy + r * 0.58f)







                lineTo(cx + r * 0.20f, cy)







                lineTo(cx - r * 0.20f, cy)







                close()







            }







            fillPaint.color = android.graphics.Color.parseColor("#E2E8F0")







            canvas.drawPath(southNeedle, fillPaint)







            fillPaint.color = android.graphics.Color.parseColor("#FBBF24")







            canvas.drawCircle(cx, cy, r * 0.08f, fillPaint)







        }







        "north" -> {







            bgPaint.color = android.graphics.Color.parseColor("#D91E293B")







            borderPaint.color = android.graphics.Color.parseColor("#EF4444")







            canvas.drawCircle(cx, cy, r, bgPaint)







            canvas.drawCircle(cx, cy, r - borderPaint.strokeWidth / 2f, borderPaint)







            val arrow = android.graphics.Path().apply {







                moveTo(cx, cy - r * 0.54f)







                lineTo(cx + r * 0.30f, cy + r * 0.14f)







                lineTo(cx, cy - r * 0.02f)







                lineTo(cx - r * 0.30f, cy + r * 0.14f)







                close()







            }







            fillPaint.color = android.graphics.Color.parseColor("#EF4444")







            canvas.drawPath(arrow, fillPaint)







            val textPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {







                color = android.graphics.Color.WHITE







                textSize = r * 0.42f







                typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)







                textAlign = android.graphics.Paint.Align.CENTER







            }







            canvas.drawText("B", cx, cy + r * 0.54f, textPaint)







        }







        "my_location" -> {







            bgPaint.color = android.graphics.Color.parseColor("#D91E293B")







            borderPaint.color = android.graphics.Color.parseColor("#38BDF8")







            canvas.drawCircle(cx, cy, r, bgPaint)







            canvas.drawCircle(cx, cy, r - borderPaint.strokeWidth / 2f, borderPaint)







            strokePaint.color = android.graphics.Color.parseColor("#38BDF8")







            fillPaint.color = android.graphics.Color.parseColor("#38BDF8")







            canvas.drawCircle(cx, cy, r * 0.38f, strokePaint)







            canvas.drawCircle(cx, cy, r * 0.15f, fillPaint)







            canvas.drawLine(cx, cy - r * 0.58f, cx, cy - r * 0.38f, strokePaint)







            canvas.drawLine(cx, cy + r * 0.38f, cx, cy + r * 0.58f, strokePaint)







            canvas.drawLine(cx - r * 0.58f, cy, cx - r * 0.38f, cy, strokePaint)







            canvas.drawLine(cx + r * 0.38f, cy, cx + r * 0.58f, cy, strokePaint)







        }







        "camera_tool" -> {







            bgPaint.color = android.graphics.Color.parseColor("#E60F172A")







            borderPaint.color = android.graphics.Color.parseColor("#FBBF24")







            canvas.drawCircle(cx, cy, r, bgPaint)







            canvas.drawCircle(cx, cy, r - borderPaint.strokeWidth / 2f, borderPaint)







            fillPaint.color = android.graphics.Color.parseColor("#FBBF24")







            val camBody = android.graphics.RectF(cx - r * 0.48f, cy - r * 0.26f, cx + r * 0.48f, cy + r * 0.40f)







            canvas.drawRoundRect(camBody, 8f, 8f, fillPaint)







            val camTop = android.graphics.RectF(cx - r * 0.22f, cy - r * 0.42f, cx + r * 0.22f, cy - r * 0.22f)







            canvas.drawRoundRect(camTop, 4f, 4f, fillPaint)







            fillPaint.color = android.graphics.Color.parseColor("#0F172A")







            canvas.drawCircle(cx, cy + r * 0.07f, r * 0.22f, fillPaint)







            fillPaint.color = android.graphics.Color.parseColor("#FBBF24")







            canvas.drawCircle(cx, cy + r * 0.07f, r * 0.09f, fillPaint)







        }







        "nk_tool" -> {







            bgPaint.color = if (isActive) android.graphics.Color.parseColor("#0891B2") else android.graphics.Color.parseColor("#E60F172A")







            borderPaint.color = android.graphics.Color.parseColor("#22D3EE")







            canvas.drawCircle(cx, cy, r, bgPaint)







            canvas.drawCircle(cx, cy, r - borderPaint.strokeWidth / 2f, borderPaint)







            fillPaint.color = if (isActive) android.graphics.Color.WHITE else android.graphics.Color.parseColor("#22D3EE")







            val bookRect = android.graphics.RectF(cx - r * 0.36f, cy - r * 0.44f, cx + r * 0.36f, cy + r * 0.18f)







            canvas.drawRoundRect(bookRect, 6f, 6f, fillPaint)







            fillPaint.color = if (isActive) android.graphics.Color.parseColor("#0891B2") else android.graphics.Color.parseColor("#0F172A")







            val ribbon = android.graphics.Path().apply {







                moveTo(cx - r * 0.20f, cy - r * 0.44f)







                lineTo(cx + r * 0.04f, cy - r * 0.44f)







                lineTo(cx + r * 0.04f, cy - r * 0.06f)







                lineTo(cx - r * 0.08f, cy - r * 0.16f)







                lineTo(cx - r * 0.20f, cy - r * 0.06f)







                close()







            }







            canvas.drawPath(ribbon, fillPaint)







            val textPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {







                color = if (isActive) android.graphics.Color.WHITE else android.graphics.Color.parseColor("#22D3EE")







                textSize = r * 0.38f







                typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)







                textAlign = android.graphics.Paint.Align.CENTER







            }







            canvas.drawText("NK", cx, cy + r * 0.56f, textPaint)







        }







        "survey_plus" -> {







            bgPaint.color = if (isActive) android.graphics.Color.parseColor("#EF4444") else android.graphics.Color.parseColor("#E60F172A")







            borderPaint.color = if (isActive) android.graphics.Color.WHITE else android.graphics.Color.parseColor("#4ADE80")







            canvas.drawCircle(cx, cy, r, bgPaint)







            canvas.drawCircle(cx, cy, r - borderPaint.strokeWidth / 2f, borderPaint)







            strokePaint.color = if (isActive) android.graphics.Color.WHITE else android.graphics.Color.parseColor("#4ADE80")







            strokePaint.strokeWidth = (sizePx * 0.075f).coerceAtLeast(4f)







            if (isActive) {







                canvas.drawLine(cx - r * 0.30f, cy - r * 0.30f, cx + r * 0.30f, cy + r * 0.30f, strokePaint)







                canvas.drawLine(cx + r * 0.30f, cy - r * 0.30f, cx - r * 0.30f, cy + r * 0.30f, strokePaint)







            } else {







                canvas.drawLine(cx, cy - r * 0.42f, cx, cy + r * 0.42f, strokePaint)







                canvas.drawLine(cx - r * 0.42f, cy, cx + r * 0.42f, cy, strokePaint)







            }







        }







        "measure_distance" -> {







            bgPaint.color = if (isActive) android.graphics.Color.parseColor("#0284C7") else android.graphics.Color.parseColor("#D91E293B")







            borderPaint.color = android.graphics.Color.parseColor("#38BDF8")







            canvas.drawCircle(cx, cy, r, bgPaint)







            canvas.drawCircle(cx, cy, r - borderPaint.strokeWidth / 2f, borderPaint)







            strokePaint.color = if (isActive) android.graphics.Color.WHITE else android.graphics.Color.parseColor("#38BDF8")







            val rulerRect = android.graphics.RectF(cx - r * 0.52f, cy - r * 0.22f, cx + r * 0.52f, cy + r * 0.22f)







            canvas.drawRoundRect(rulerRect, 5f, 5f, strokePaint)







            for (dx in listOf(-0.32f, -0.10f, 0.10f, 0.32f)) {







                canvas.drawLine(cx + r * dx, cy - r * 0.22f, cx + r * dx, cy + r * 0.02f, strokePaint)







            }







        }







        "measure_area" -> {







            bgPaint.color = if (isActive) android.graphics.Color.parseColor("#16A34A") else android.graphics.Color.parseColor("#D91E293B")







            borderPaint.color = android.graphics.Color.parseColor("#4ADE80")







            canvas.drawCircle(cx, cy, r, bgPaint)







            canvas.drawCircle(cx, cy, r - borderPaint.strokeWidth / 2f, borderPaint)







            val polyColor = if (isActive) android.graphics.Color.WHITE else android.graphics.Color.parseColor("#4ADE80")







            strokePaint.color = polyColor







            fillPaint.color = polyColor







            val poly = android.graphics.Path().apply {







                moveTo(cx, cy - r * 0.46f)







                lineTo(cx + r * 0.46f, cy - r * 0.08f)







                lineTo(cx + r * 0.28f, cy + r * 0.42f)







                lineTo(cx - r * 0.34f, cy + r * 0.42f)







                lineTo(cx - r * 0.46f, cy - r * 0.12f)







                close()







            }







            canvas.drawPath(poly, strokePaint)







            for (pt in listOf(







                cx to cy - r * 0.46f,







                cx + r * 0.46f to cy - r * 0.08f,







                cx + r * 0.28f to cy + r * 0.42f,







                cx - r * 0.34f to cy + r * 0.42f,







                cx - r * 0.46f to cy - r * 0.12f







            )) {







                canvas.drawCircle(pt.first, pt.second, r * 0.09f, fillPaint)







            }







        }







        "record_tracklog" -> {







            bgPaint.color = if (isActive) android.graphics.Color.parseColor("#DC2626") else android.graphics.Color.parseColor("#D91E293B")







            borderPaint.color = android.graphics.Color.parseColor("#F87171")







            canvas.drawCircle(cx, cy, r, bgPaint)







            canvas.drawCircle(cx, cy, r - borderPaint.strokeWidth / 2f, borderPaint)







            if (isActive) {







                fillPaint.color = android.graphics.Color.WHITE







                canvas.drawRoundRect(android.graphics.RectF(cx - r * 0.28f, cy - r * 0.28f, cx + r * 0.28f, cy + r * 0.28f), 6f, 6f, fillPaint)







            } else {







                strokePaint.color = android.graphics.Color.parseColor("#F87171")







                fillPaint.color = android.graphics.Color.parseColor("#EF4444")







                canvas.drawCircle(cx, cy, r * 0.44f, strokePaint)







                canvas.drawCircle(cx, cy, r * 0.22f, fillPaint)







            }







        }







        "add_waypoint_tool" -> {







            bgPaint.color = android.graphics.Color.parseColor("#D91E293B")







            borderPaint.color = android.graphics.Color.parseColor("#C084FC")







            canvas.drawCircle(cx, cy, r, bgPaint)







            canvas.drawCircle(cx, cy, r - borderPaint.strokeWidth / 2f, borderPaint)







            fillPaint.color = android.graphics.Color.parseColor("#C084FC")







            val pinPath = android.graphics.Path().apply {







                moveTo(cx, cy + r * 0.52f)







                cubicTo(cx - r * 0.48f, cy + r * 0.08f, cx - r * 0.44f, cy - r * 0.48f, cx, cy - r * 0.48f)







                cubicTo(cx + r * 0.44f, cy - r * 0.48f, cx + r * 0.48f, cy + r * 0.08f, cx, cy + r * 0.52f)







                close()







            }







            canvas.drawPath(pinPath, fillPaint)







            strokePaint.color = android.graphics.Color.parseColor("#0F172A")







            strokePaint.strokeWidth = (sizePx * 0.055f).coerceAtLeast(3f)







            canvas.drawLine(cx, cy - r * 0.26f, cx, cy + r * 0.02f, strokePaint)







            canvas.drawLine(cx - r * 0.14f, cy - r * 0.12f, cx + r * 0.14f, cy - r * 0.12f, strokePaint)







        }







        "nk_daily" -> {







            bgPaint.color = android.graphics.Color.parseColor("#330284C7")







            borderPaint.color = android.graphics.Color.parseColor("#38BDF8")







            canvas.drawCircle(cx, cy, r, bgPaint)







            canvas.drawCircle(cx, cy, r - borderPaint.strokeWidth / 2f, borderPaint)







            strokePaint.color = android.graphics.Color.parseColor("#38BDF8")







            val calRect = android.graphics.RectF(cx - r * 0.42f, cy - r * 0.36f, cx + r * 0.42f, cy + r * 0.44f)







            canvas.drawRoundRect(calRect, 6f, 6f, strokePaint)







            canvas.drawLine(cx - r * 0.42f, cy - r * 0.12f, cx + r * 0.42f, cy - r * 0.12f, strokePaint)







            canvas.drawLine(cx - r * 0.22f, cy - r * 0.48f, cx - r * 0.22f, cy - r * 0.26f, strokePaint)







            canvas.drawLine(cx + r * 0.22f, cy - r * 0.48f, cx + r * 0.22f, cy - r * 0.26f, strokePaint)







        }







        "nk_incident" -> {







            bgPaint.color = android.graphics.Color.parseColor("#33DC2626")







            borderPaint.color = android.graphics.Color.parseColor("#F87171")







            canvas.drawCircle(cx, cy, r, bgPaint)







            canvas.drawCircle(cx, cy, r - borderPaint.strokeWidth / 2f, borderPaint)







            strokePaint.color = android.graphics.Color.parseColor("#F87171")







            fillPaint.color = android.graphics.Color.parseColor("#F87171")







            val shield = android.graphics.Path().apply {







                moveTo(cx, cy - r * 0.48f)







                lineTo(cx + r * 0.40f, cy - r * 0.28f)







                lineTo(cx + r * 0.40f, cy + r * 0.04f)







                quadTo(cx + r * 0.40f, cy + r * 0.38f, cx, cy + r * 0.50f)







                quadTo(cx - r * 0.40f, cy + r * 0.38f, cx - r * 0.40f, cy + r * 0.04f)







                lineTo(cx - r * 0.40f, cy - r * 0.28f)







                close()







            }







            canvas.drawPath(shield, strokePaint)







            canvas.drawLine(cx, cy - r * 0.20f, cx, cy + r * 0.08f, strokePaint)







            canvas.drawCircle(cx, cy + r * 0.24f, r * 0.06f, fillPaint)







        }







        "nk_bio" -> {







            bgPaint.color = android.graphics.Color.parseColor("#3316A34A")







            borderPaint.color = android.graphics.Color.parseColor("#4ADE80")







            canvas.drawCircle(cx, cy, r, bgPaint)







            canvas.drawCircle(cx, cy, r - borderPaint.strokeWidth / 2f, borderPaint)







            fillPaint.color = android.graphics.Color.parseColor("#4ADE80")







            val tree = android.graphics.Path().apply {







                moveTo(cx, cy - r * 0.48f)







                lineTo(cx + r * 0.40f, cy + r * 0.08f)







                lineTo(cx + r * 0.18f, cy + r * 0.08f)







                lineTo(cx + r * 0.44f, cy + r * 0.38f)







                lineTo(cx - r * 0.44f, cy + r * 0.38f)







                lineTo(cx - r * 0.18f, cy + r * 0.08f)







                lineTo(cx - r * 0.40f, cy + r * 0.08f)







                close()







            }







            canvas.drawPath(tree, fillPaint)







            canvas.drawRect(cx - r * 0.10f, cy + r * 0.38f, cx + r * 0.10f, cy + r * 0.54f, fillPaint)







        }







        "nk_natural" -> {







            bgPaint.color = android.graphics.Color.parseColor("#33EA580C")







            borderPaint.color = android.graphics.Color.parseColor("#FB923C")







            canvas.drawCircle(cx, cy, r, bgPaint)







            canvas.drawCircle(cx, cy, r - borderPaint.strokeWidth / 2f, borderPaint)







            strokePaint.color = android.graphics.Color.parseColor("#FB923C")







            fillPaint.color = android.graphics.Color.parseColor("#FB923C")







            val tri = android.graphics.Path().apply {







                moveTo(cx, cy - r * 0.46f)







                lineTo(cx + r * 0.46f, cy + r * 0.38f)







                lineTo(cx - r * 0.46f, cy + r * 0.38f)







                close()







            }







            canvas.drawPath(tri, strokePaint)







            canvas.drawLine(cx, cy - r * 0.14f, cx, cy + r * 0.12f, strokePaint)







            canvas.drawCircle(cx, cy + r * 0.25f, r * 0.055f, fillPaint)







        }







    }







    return bmp







}















private fun createLinePatternBitmap(strokeStyle: String?, strokeColorInt: Int): com.carto.graphics.Bitmap? {







    if (strokeStyle.isNullOrBlank() || strokeStyle == "solid") return null







    val s = strokeStyle.lowercase().trim()







    // Carto LineStyleBuilder maps X (0..width) across line width and Y (0..height) along line length,







    // and multiplies bitmap color by LineStyleBuilder.color (so bitmap must be drawn in WHITE).







    val width = 16







    val height = 64







    val bmp = android.graphics.Bitmap.createBitmap(width, height, android.graphics.Bitmap.Config.ARGB_8888)







    val canvas = android.graphics.Canvas(bmp)







    val paint = android.graphics.Paint().apply {







        color = android.graphics.Color.WHITE







        isAntiAlias = true







        style = android.graphics.Paint.Style.FILL







    }







    







    when {







        s.contains("long_dash") || s.contains("long dash") -> {







            canvas.drawRect(1f, 0f, 15f, 46f, paint)







        }







        s.contains("dash_dot") || s.contains("dash-dot") -> {







            canvas.drawRect(1f, 0f, 15f, 28f, paint)







            canvas.drawCircle(8f, 46f, 6.5f, paint)







        }







        s.contains("dashed") || s.contains("dash") -> {







            canvas.drawRect(1f, 0f, 15f, 34f, paint)







        }







        s.contains("dotted") || s.contains("dot") -> {







            canvas.drawCircle(8f, 8f, 6.5f, paint)







            canvas.drawCircle(8f, 24f, 6.5f, paint)







            canvas.drawCircle(8f, 40f, 6.5f, paint)







            canvas.drawCircle(8f, 56f, 6.5f, paint)







        }







        else -> return null







    }







    return com.carto.utils.BitmapUtils.createBitmapFromAndroidBitmap(bmp)







}















private fun findBestClassificationValue(attrs: Map<String, String>): String {







    val priorityKeys = listOf(







        "MALDLR", "MALR", "MA_LDLR", "MA_LR", "LDLR", "LRLR", "LOAI_RUNG", "LOAIRUNG",







        "MAMDSD", "MDSD", "MA_MDSD", "LOAI_DAT", "LOAIDAT", "SLR", "LR",







        "ColorIndex", "COLOR", "MA", "CODE", "TYPE", "TIEUKHU", "KHOANH", "LO", "Lớp DXF", "Layer", "Level", "Nội dung", "Tên"







    )







    for (k in priorityKeys) {







        val entry = attrs.entries.find { it.key.equals(k, ignoreCase = true) }







        val v = entry?.value?.trim()







        if (!v.isNullOrBlank()) return v







    }







    for ((k, v) in attrs) {







        val kl = k.lowercase()







        if (kl !in listOf("featureid", "id", "geometry", "typestring") && v.isNotBlank()) {







            return v.trim()







        }







    }







    return ""







}















private fun resolveFeatureFillColor(







    feature: com.baoverung.app.data.model.GisFeature,







    layer: com.baoverung.app.data.local.entity.GisLayerEntity







): com.carto.graphics.Color {







    var hex = layer.fillColorHex







    val isAutoMode = !layer.colorMode.isNullOrBlank() && layer.colorMode != "DEFAULT"















    if (isAutoMode) {







        val colVal = if (!layer.colorColumn.isNullOrBlank()) {







            feature.attributes[layer.colorColumn]?.trim().orEmpty()







        } else {







            findBestClassificationValue(feature.attributes)







        }















        if (colVal.isNotBlank()) {







            val colorIdx = colVal.toIntOrNull()







            val classifiedHex = when (layer.colorMode) {







                "TT16_2023", "TT33_2018" -> {







                    com.baoverung.app.repository.ForestClassificationRepository.getForestTypeByCode(colVal)?.hex







                        ?: com.baoverung.app.repository.ForestClassificationRepository.getLandTypeByCode(colVal)?.hex







                        ?: if (colorIdx != null) com.baoverung.app.repository.ForestClassificationRepository.getCadColor(colorIdx) else null







                        ?: com.baoverung.app.repository.ForestClassificationRepository.getCategoricalColor(colVal)







                }







                "LAND_TYPE" -> {







                    com.baoverung.app.repository.ForestClassificationRepository.getLandTypeByCode(colVal)?.hex







                        ?: com.baoverung.app.repository.ForestClassificationRepository.getForestTypeByCode(colVal)?.hex







                        ?: if (colorIdx != null) com.baoverung.app.repository.ForestClassificationRepository.getCadColor(colorIdx) else null







                        ?: com.baoverung.app.repository.ForestClassificationRepository.getCategoricalColor(colVal)







                }







                else -> {







                    // Chế độ AUTO / Danh mục: ưu tiên TT16/TT33/CAD, sau đó tự động phân bảng màu rực rỡ theo giá trị







                    com.baoverung.app.repository.ForestClassificationRepository.getForestTypeByCode(colVal)?.hex







                        ?: com.baoverung.app.repository.ForestClassificationRepository.getLandTypeByCode(colVal)?.hex







                        ?: if (colorIdx != null) com.baoverung.app.repository.ForestClassificationRepository.getCadColor(colorIdx) else null







                        ?: com.baoverung.app.repository.ForestClassificationRepository.getCategoricalColor(colVal)







                }







            }







            if (!classifiedHex.isNullOrBlank()) {







                hex = classifiedHex







            }







        } else {







            // Nếu đối tượng không có thuộc tính phân loại, tự động tô màu theo tên layer hoặc id







            val fallbackKey = feature.attributes["Layer"] ?: feature.attributes["Lớp DXF"] ?: layer.name







            hex = com.baoverung.app.repository.ForestClassificationRepository.getCategoricalColor(fallbackKey)







        }







    }







    







    if (hex.isNullOrBlank() || hex == "#00000000" || hex.equals("transparent", ignoreCase = true)) {







        return com.carto.graphics.Color(0, 0, 0, 0)







    }







    







    return try {







        val argb = android.graphics.Color.parseColor(hex)







        val effectiveOpacity = if (isAutoMode && layer.opacity < 0.25f) 0.55f else layer.opacity







        val alpha = ((argb ushr 24 and 0xFF) * effectiveOpacity).toInt().coerceIn(0, 255).toShort()







        com.carto.graphics.Color((argb ushr 16 and 0xFF).toShort(), (argb ushr 8 and 0xFF).toShort(), (argb and 0xFF).toShort(), alpha)







    } catch (_: Exception) {







        com.carto.graphics.Color(0, 0, 0, 0)







    }







}















private fun getPathEffect(style: String?): PathEffect? {







    if (style.isNullOrBlank()) return null







    val s = style.lowercase().trim()







    return when {







        s.contains("dotted") || s.contains("dot") || s == "1" || s.contains("s:1") -> PathEffect.dashPathEffect(floatArrayOf(4f, 6f), 0f)







        s.contains("medium dash") || s.contains("short dash") || s == "dashed" || s == "dash" || s == "2" || s == "5" || s.contains("s:2") || s.contains("s:5") -> PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)







        s.contains("long dash") || s == "long_dash" || s == "3" || s.contains("s:3") -> PathEffect.dashPathEffect(floatArrayOf(24f, 10f), 0f)







        s.contains("dash-dot") || s.contains("dot-dash") || s == "dash_dot" || s == "4" || s.contains("s:4") -> PathEffect.dashPathEffect(floatArrayOf(12f, 6f, 4f, 6f), 0f)







        s.contains("dash-double-dot") || s.contains("chain") || s == "6" || s == "7" || s.contains("s:6") || s.contains("s:7") -> PathEffect.dashPathEffect(floatArrayOf(16f, 6f, 4f, 6f, 4f, 6f), 0f)







        else -> null







    }







}















private fun parseFeatureStrokeStyle(







    feature: com.baoverung.app.data.model.GisFeature,







    layer: com.baoverung.app.data.local.entity.GisLayerEntity







): Pair<Color, Stroke> {







    var color = try {







        Color(android.graphics.Color.parseColor(layer.strokeColorHex))







    } catch (_: Exception) {







        Color(0xFF2E7D32)







    }







    var width = layer.strokeWidth.coerceAtLeast(1f)







    var styleStr = layer.strokeStyle















    val attrs = feature.attributes







    val styleStringAttr = attrs["StyleString"] ?: attrs["styleString"] ?: attrs["Style"] ?: attrs["style"]







    if (!styleStringAttr.isNullOrBlank()) {







        val penMatch = "PEN\\(\\s*c:([^,]+),\\s*w:([^,]+),\\s*s:([^\\)]+)\\)".toRegex(RegexOption.IGNORE_CASE).find(styleStringAttr)







        if (penMatch != null) {







            val cHex = penMatch.groupValues[1].trim()







            val wStr = penMatch.groupValues[2].trim().replace("px", "")







            val sVal = penMatch.groupValues[3].trim()















            val parsedColor = try { Color(android.graphics.Color.parseColor(cHex)) } catch (_: Exception) { null }







            if (parsedColor != null) color = parsedColor















            val parsedW = wStr.toFloatOrNull()







            if (parsedW != null && parsedW > 0f) width = parsedW.coerceAtLeast(1f)















            styleStr = sVal







        } else {







            styleStr = styleStringAttr







        }







    }















    val kieuDuong = attrs["Kiểu đường"] ?: attrs["kieuDuong"]







    if (!kieuDuong.isNullOrBlank()) {







        styleStr = kieuDuong







    }















    val colorAttr = attrs["ColorIndex"] ?: attrs["Màu sắc"]







    if (!colorAttr.isNullOrBlank() && colorAttr.startsWith("Color #")) {







        val hex = colorAttr.removePrefix("Color ").trim()







        val parsedColor = try { Color(android.graphics.Color.parseColor(hex)) } catch (_: Exception) { null }







        if (parsedColor != null) color = parsedColor







    }















    val weightAttr = attrs["Nét vẽ"] ?: attrs["Weight"]







    if (!weightAttr.isNullOrBlank()) {







        val wVal = weightAttr.replace("px", "").trim().toFloatOrNull()







        if (wVal != null && wVal > 0f) {







            width = (wVal * 2f).coerceAtLeast(3f)







        }







    }















    val stroke = Stroke(







        width = width,







        pathEffect = getPathEffect(styleStr),







        cap = androidx.compose.ui.graphics.StrokeCap.Round,







        join = androidx.compose.ui.graphics.StrokeJoin.Round







    )















    return Pair(color, stroke)







}















// Removed OnlineMapTileLayer since Base Map is now handled natively by Carto3DMapView















// Removed OnlineWmsTmsMapTileLayer since WMS is now handled natively by Carto3DMapView















@Composable







fun Carto3DMapView(







    selectedMapSource: String,







    centerLat: Double,







    centerLon: Double,







    zoomLevel: Float,
    isMapVisible: Boolean = true,







    gisLayers: List<GisLayerEntity> = emptyList(),







    gisFeaturesMap: Map<Long, List<GisFeature>> = emptyMap(),







    waypoints: List<com.baoverung.app.data.local.entity.WaypointEntity> = emptyList(),







    trackLogs: List<TrackLogUiModel> = emptyList(),







    patrolLogs: List<com.baoverung.app.data.local.entity.PatrolLogEntity> = emptyList(),







    floraFaunaLogs: List<com.baoverung.app.data.local.entity.FloraFaunaLogEntity> = emptyList(),







    naturalImpactLogs: List<com.baoverung.app.data.local.entity.NaturalImpactLogEntity> = emptyList(),







    polygons: List<PolygonUiModel> = emptyList(),







    hiddenWaypointIds: Set<Long> = emptySet(),







    hiddenTrackLogIds: Set<Long> = emptySet(),







    hiddenPatrolLogIds: Set<Long> = emptySet(),







    hiddenFloraFaunaIds: Set<Long> = emptySet(),







    hiddenNaturalImpactIds: Set<Long> = emptySet(),







    hiddenPolygonIds: Set<Long> = emptySet(),







    currentLocation: GpsPoint? = null,







    compassAzimuth: Float = 0f,







    trackedPoints: List<GpsPoint> = emptyList(),







    previewTrackPoints: List<GpsPoint> = emptyList(),







    targetNavPoint: GpsPoint? = null,







    measurementPoints: List<GpsPoint> = emptyList(),







    measurementMode: MeasurementMode = MeasurementMode.NONE,







    selectedMeasurementPointIndex: Int = -1,







    uiSettings: MapUiSettings = MapUiSettings(),
    gisStreamingProgress: com.baoverung.app.data.model.GisStreamingProgress? = null,
    onUpdateGisStreamingProgress: (com.baoverung.app.data.model.GisStreamingProgress?) -> Unit = {},
    onUpdatePolygonPoints: (Long, List<GpsPoint>) -> Unit = { _, _ -> },
    onUpdateTrackPoints: (Long, List<GpsPoint>) -> Unit = { _, _ -> },
    onSaveManualPolygonFromGis: (String, String, List<GpsPoint>) -> Unit = { _, _, _ -> },
    onSaveManualTrackFromGis: (String, List<GpsPoint>) -> Unit = { _, _ -> },
    onUpdateWaypointLocation: (Long, Double, Double) -> Unit = { _, _, _ -> },
    onMapExtractPdfGenerated: (java.io.File, com.baoverung.app.util.MapExtractData) -> Unit = { _, _ -> },
    onOpenMapSettings: () -> Unit = {},
    onToggleGisLayer: (GisLayerEntity) -> Unit = {},







    mapRotation: Float = 0f,







    highlightFeature: GisFeature? = null,
    is3DMode: Boolean = false,







    showContourLines: Boolean = false,







    contourInterval: Int = 50,







    showContourLabels: Boolean = true,







    contourOpacity: Float = 0.85f,







    cameraAnimEndTimeMillis: Long = 0L,







    onMapChange: (Double, Double, Float, Float) -> Unit,







    onMapClick: (Double, Double) -> Unit = { _, _ -> },







    onMapViewCreated: (com.carto.ui.MapView) -> Unit = {},







    modifier: Modifier = Modifier







) {







    val nativeGisLayers = remember { mutableMapOf<Long, com.carto.layers.Layer>() }







    val nativeGisLayerSignatures = remember { mutableMapOf<Long, String>() }







    val surveyVectorSourceState = remember { mutableStateOf<com.carto.datasources.LocalVectorDataSource?>(null) }







    val contourVectorSourceState = remember { mutableStateOf<com.carto.datasources.LocalVectorDataSource?>(null) }







    val overlayInteractiveSourceState = remember { mutableStateOf<com.carto.datasources.LocalVectorDataSource?>(null) }







    







    val surveyLayerState = remember { mutableStateOf<com.carto.layers.VectorLayer?>(null) }







    val contourLayerState = remember { mutableStateOf<com.carto.layers.VectorLayer?>(null) }







    val overlayLayerState = remember { mutableStateOf<com.carto.layers.VectorLayer?>(null) }







    val sovereigntyLayerState = remember { mutableStateOf<com.carto.layers.VectorLayer?>(null) }







    val hillshadeLayerState = remember { mutableStateOf<com.carto.layers.RasterTileLayer?>(null) }







    val lastSurveySignatureState = remember { mutableStateOf("") }







    val lastContourSignatureState = remember { mutableStateOf("") }







    val lastContourLatState = remember { androidx.compose.runtime.mutableDoubleStateOf(0.0) }







    val lastContourLonState = remember { androidx.compose.runtime.mutableDoubleStateOf(0.0) }















    androidx.compose.ui.viewinterop.AndroidView(







        factory = { ctx ->







            com.carto.ui.MapView(ctx).apply {







                options.baseProjection = com.carto.projections.EPSG3857()







                options.isZoomGestures = true







                options.isSeamlessPanning = true







                options.tileThreadPoolSize = 4







                options.envelopeThreadPoolSize = 4







                options.zoomRange = com.carto.core.MapRange(1.0f, 25.0f)







                options.watermarkScale = 0.0f







                options.renderProjectionMode = if (zoomLevel <= 4.0f) {







                    com.carto.components.RenderProjectionMode.RENDER_PROJECTION_MODE_SPHERICAL







                } else {







                    com.carto.components.RenderProjectionMode.RENDER_PROJECTION_MODE_PLANAR







                }







                







                val proj = options.baseProjection















                // Initialize Native Survey Vector Layer







                val surveySource = com.carto.datasources.LocalVectorDataSource(proj)







                val surveyLayer = com.carto.layers.VectorLayer(surveySource)







                layers.add(surveyLayer)







                surveyVectorSourceState.value = surveySource







                surveyLayerState.value = surveyLayer







                







                // Initialize Native Contour Vector Layer







                val contourSource = com.carto.datasources.LocalVectorDataSource(proj)







                val contourLayer = com.carto.layers.VectorLayer(contourSource)







                layers.add(contourLayer)







                contourVectorSourceState.value = contourSource







                contourLayerState.value = contourLayer















                // Initialize Native Interactive Overlay Vector Layer







                val overlaySource = com.carto.datasources.LocalVectorDataSource(proj)







                val overlayLayer = com.carto.layers.VectorLayer(overlaySource)







                layers.add(overlayLayer)







                overlayInteractiveSourceState.value = overlaySource







                overlayLayerState.value = overlayLayer















                // Initialize Native Maritime Sovereignty Layer (Permanently Fixed)







                val sovereigntySource = com.carto.datasources.LocalVectorDataSource(proj)







                val sovereigntyLayer = com.carto.layers.VectorLayer(sovereigntySource)







                layers.add(sovereigntyLayer)







                sovereigntyLayerState.value = sovereigntyLayer















                try {







                    val flagBmp = com.carto.utils.BitmapUtils.createBitmapFromAndroidBitmap(createVietnamFlagBitmap())







                    val flagMarkerStyle = com.carto.styles.MarkerStyleBuilder().apply {







                        bitmap = flagBmp







                        size = 32f







                    }.buildStyle()















                    val flagTextStyle = com.carto.styles.TextStyleBuilder().apply {







                        color = com.carto.graphics.Color(255, 235, 59, 255)







                        fontSize = 16f







                    }.buildStyle()















                    val hsPos = proj.fromWgs84(com.carto.core.MapPos(112.0, 16.5))







                    sovereigntySource.add(com.carto.vectorelements.Marker(hsPos, flagMarkerStyle))







                    sovereigntySource.add(com.carto.vectorelements.Text(hsPos, flagTextStyle, "Hoàng Sa"))















                    val tsPos = proj.fromWgs84(com.carto.core.MapPos(114.5, 10.0))







                    sovereigntySource.add(com.carto.vectorelements.Marker(tsPos, flagMarkerStyle))







                    sovereigntySource.add(com.carto.vectorelements.Text(tsPos, flagTextStyle, "Trường Sa"))







                } catch (e: Throwable) {







                    android.util.Log.e("MapScreen", "Error setting sovereignty flag markers: ${e.message}")







                }







                







                mapEventListener = object : com.carto.ui.MapEventListener() {







                    override fun onMapMoved() {







                        val pos = focusPos







                        val wgsPos = proj.toWgs84(pos)







                        onMapChange(wgsPos.y, wgsPos.x, zoom, this@apply.mapRotation)







                    }







                    override fun onMapClicked(mapClickInfo: com.carto.ui.MapClickInfo) {







                        val wgsPos = proj.toWgs84(mapClickInfo.clickPos)







                        onMapClick(wgsPos.y, wgsPos.x)







                    }







                }







                







                setFocusPos(proj.fromWgs84(com.carto.core.MapPos(centerLon, centerLat)), 0f)







                setZoom(zoomLevel, 0f)







                onMapViewCreated(this)







            }







        },







        update = { mapView ->
            val _reactiveMapVisible = isMapVisible
            try {







                // Force Compose state dependency tracking for instant survey data & interactive overlay updates







                val totalGisFeatures = gisFeaturesMap.values.sumOf { it.size }







                val gisLayersHash = gisLayers.map { "${it.id}_${it.isVisible}_${it.centralMeridian}_${it.zoneDegrees}_${it.labelColumn}_${it.strokeWidth}_${it.colorMode}_${it.colorColumn}" }.hashCode()







                val _dataTrigger = waypoints.size + trackLogs.size + patrolLogs.size + floraFaunaLogs.size + naturalImpactLogs.size + polygons.size + totalGisFeatures + gisLayersHash + trackedPoints.size + previewTrackPoints.size + measurementPoints.size + compassAzimuth.toInt() + uiSettings.hashCode()







                







                val proj = mapView.options.baseProjection







                mapView.options.renderProjectionMode = if (zoomLevel <= 4.0f) {







                    com.carto.components.RenderProjectionMode.RENDER_PROJECTION_MODE_SPHERICAL







                } else {







                    com.carto.components.RenderProjectionMode.RENDER_PROJECTION_MODE_PLANAR







                }







                







                val isCameraAnimating = System.currentTimeMillis() < cameraAnimEndTimeMillis







                if (!isCameraAnimating) {







                    val currentFocus = proj.toWgs84(mapView.focusPos)







                    val dist = kotlin.math.sqrt((currentFocus.x - centerLon) * (currentFocus.x - centerLon) + (currentFocus.y - centerLat) * (currentFocus.y - centerLat))







                    if (dist > 0.00001) { 







                        mapView.setFocusPos(proj.fromWgs84(com.carto.core.MapPos(centerLon, centerLat)), 0f)







                    }







                    if (kotlin.math.abs(mapView.zoom - zoomLevel) > 0.01f) {







                        mapView.setZoom(zoomLevel, 0f)







                    }







                }







                mapView.setTilt(if (is3DMode) 45f else 90f, 0.2f)







                







                // Đồng bộ lớp bóng đổ địa hình 3D (Hillshade) khi kích hoạt chế độ 3D







                if (is3DMode) {







                    if (hillshadeLayerState.value == null) {







                        try {







                            val hillshadeUrl = "https://services.arcgisonline.com/arcgis/rest/services/Elevation/World_Hillshade/MapServer/tile/{z}/{y}/{x}"







                            val httpDs = com.carto.datasources.HTTPTileDataSource(0, 20, hillshadeUrl)







                            val cacheDir = java.io.File(mapView.context.filesDir, "tile_cache").apply { if (!exists()) mkdirs() }







                            val cacheDb = java.io.File(cacheDir, "tiles_hillshade_3d.db").absolutePath







                            val cachedDs = com.carto.datasources.PersistentCacheTileDataSource(httpDs, cacheDb).apply {







                                setCapacity(128 * 1024 * 1024L)







                            }







                            val hsLayer = com.carto.layers.RasterTileLayer(cachedDs).apply {







                                opacity = 0.45f







                                zoomLevelBias = 0.25f







                            }







                            hillshadeLayerState.value = hsLayer







                            if (mapView.layers.count() >= 1) {







                                mapView.layers.insert(1, hsLayer)







                            } else {







                                mapView.layers.add(hsLayer)







                            }







                        } catch (t: Throwable) {







                            Log.w("Carto3DMapView", "Hillshade layer error: ${t.message}")







                        }







                    } else {







                        hillshadeLayerState.value?.let { hs ->







                            try {







                                if (mapView.layers.count() >= 1 && (mapView.layers.count() == 1 || mapView.layers.get(1) != hs)) {







                                    mapView.layers.insert(1, hs)







                                }







                            } catch (_: Throwable) {}







                        }







                    }







                } else {







                    hillshadeLayerState.value?.let { hs ->







                        try {







                            mapView.layers.remove(hs)







                        } catch (_: Throwable) {}







                    }







                }







                







                val tileUrl = when {







                    selectedMapSource.contains("Satellite") || selectedMapSource.contains("Vệ tinh") -> "https://mt1.google.com/vt/lyrs=s&x={x}&y={y}&z={z}"







                    selectedMapSource.contains("Street") || selectedMapSource.contains("Đường") -> "https://mt1.google.com/vt/lyrs=m&x={x}&y={y}&z={z}"







                    selectedMapSource.contains("Terrain") || selectedMapSource.contains("Địa hình") -> "https://mt1.google.com/vt/lyrs=p&x={x}&y={y}&z={z}"







                    selectedMapSource.contains("Hybrid") || selectedMapSource.contains("Hỗn hợp") -> "https://mt1.google.com/vt/lyrs=y&x={x}&y={y}&z={z}"







                    selectedMapSource.contains("Esri") -> "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}"







                    selectedMapSource.contains("OpenStreetMap") -> "https://tile.openstreetmap.org/{z}/{x}/{y}.png"







                    else -> "https://mt1.google.com/vt/lyrs=y&x={x}&y={y}&z={z}"







                }







                







                // Check if layer needs update using View tag







                val currentUrl = mapView.tag as? String







                if (currentUrl != tileUrl) {







                    mapView.tag = tileUrl







                    val httpTileDataSource = com.carto.datasources.HTTPTileDataSource(0, 25, tileUrl)







                    // Tự động lưu cache offline SQLite vào bộ nhớ máy, không cần mạng vẫn hiển thị mượt mà







                    val tileCacheDir = java.io.File(mapView.context.filesDir, "tile_cache").apply { if (!exists()) mkdirs() }







                    val cacheKey = selectedMapSource.replace("[^a-zA-Z0-9]".toRegex(), "_")







                    val cacheDbPath = java.io.File(tileCacheDir, "tiles_${cacheKey}.db").absolutePath







                    val cachedDataSource = com.carto.datasources.PersistentCacheTileDataSource(httpTileDataSource, cacheDbPath).apply {







                        setCapacity(256 * 1024 * 1024L) // 256MB cache cho mỗi nguồn vệ tinh/bản đồ







                    }







                    val rasterLayer = com.carto.layers.RasterTileLayer(cachedDataSource).apply {







                        tileSubstitutionPolicy = com.carto.layers.TileSubstitutionPolicy.TILE_SUBSTITUTION_POLICY_ALL







                        zoomLevelBias = 0.25f // Sắc nét hơn cho ảnh nền







                        textureCacheCapacity = 64 * 1024 * 1024L







                    }







                    if (mapView.layers.count() > 0) {







                        mapView.layers.set(0, rasterLayer)







                    } else {







                        mapView.layers.add(rasterLayer)







                    }







                }















                // Native Carto GIS Layers Synchronization for Zero-Drift GIS Rendering







                val currentLayerIds = gisLayers.filter { it.isVisible }.map { it.id }.toSet()







                val keysToRemove = mutableListOf<Long>()







                for ((layerId, cartoLayer) in nativeGisLayers) {







                    if (!currentLayerIds.contains(layerId)) {







                        mapView.layers.remove(cartoLayer)







                        keysToRemove.add(layerId)







                    }







                }







                keysToRemove.forEach {







                    nativeGisLayers.remove(it)







                    nativeGisLayerSignatures.remove(it)







                }















                for (layer in gisLayers) {







                    if (!layer.isVisible) continue







                    val featCount = gisFeaturesMap[layer.id]?.size ?: 0







                    val layerSig = "${layer.strokeColorHex}_${layer.strokeWidth}_${layer.strokeStyle}_${layer.fillColorHex}_${layer.pointColorHex}_${layer.pointSize}_${layer.opacity}_${layer.labelColumn}_${layer.colorMode}_${layer.colorColumn}_${layer.centralMeridian}_${layer.zoneDegrees}_${uiSettings.showGisLabelsGlobal}_$featCount"







                    







                    val existingLayer = nativeGisLayers[layer.id]







                    val existingSig = nativeGisLayerSignatures[layer.id]







                    if (existingLayer != null && existingSig != layerSig && layer.fileType !in listOf("MBTILES", "SQLITE", "WMS_TMS", "WMS", "TMS", "TIF", "JPG", "PNG", "JPEG", "RASTER")) {







                        try {







                            mapView.layers.remove(existingLayer)







                        } catch (_: Throwable) {}







                        nativeGisLayers.remove(layer.id)







                        nativeGisLayerSignatures.remove(layer.id)







                    }















                    val currentExisting = nativeGisLayers[layer.id]







                    if (currentExisting != null) {







                        try {







                            currentExisting.opacity = layer.opacity







                        } catch (_: Throwable) {}







                    } else {







                        when (layer.fileType) {







                            "MBTILES", "SQLITE" -> {







                                try {







                                    val tileDataSource = com.carto.datasources.MBTilesTileDataSource(0, 24, layer.filePath)







                                    val rasterLayer = com.carto.layers.RasterTileLayer(tileDataSource).apply {







                                        opacity = layer.opacity







                                        tileSubstitutionPolicy = com.carto.layers.TileSubstitutionPolicy.TILE_SUBSTITUTION_POLICY_ALL







                                        zoomLevelBias = 0.5f // Hiển thị tile sắc nét, độ phân giải cao hơn







                                        textureCacheCapacity = 128 * 1024 * 1024L // Cache texture lớn







                                    }







                                    val insertIdx = (mapView.layers.count() - 4).coerceAtLeast(1)







                                    mapView.layers.insert(insertIdx, rasterLayer)







                                    nativeGisLayers[layer.id] = rasterLayer







                                } catch (e: Exception) {







                                    android.util.Log.e("MapScreen", "Error loading MBTiles: ${e.message}")







                                }







                            }







                            "WMS_TMS", "WMS", "TMS" -> {







                                try {







                                    val tileDataSource = com.carto.datasources.HTTPTileDataSource(0, 24, layer.filePath)







                                    val rasterLayer = com.carto.layers.RasterTileLayer(tileDataSource).apply {







                                        opacity = layer.opacity







                                    }







                                    val insertIdx = (mapView.layers.count() - 4).coerceAtLeast(1)







                                    mapView.layers.insert(insertIdx, rasterLayer)







                                    nativeGisLayers[layer.id] = rasterLayer







                                } catch (e: Exception) {







                                    android.util.Log.e("MapScreen", "Error loading WMS: ${e.message}")







                                }







                            }







                            "TIF", "JPG", "PNG", "JPEG", "RASTER" -> {







                                try {







                                    val bitmap = android.graphics.BitmapFactory.decodeFile(layer.filePath)







                                    val info = com.baoverung.app.gis.RasterParser.getRasterInfo(java.io.File(layer.filePath))







                                    if (bitmap != null && info != null) {







                                        val minPos = proj.fromWgs84(com.carto.core.MapPos(info.bottomRight.longitude, info.bottomRight.latitude))







                                        val maxPos = proj.fromWgs84(com.carto.core.MapPos(info.topLeft.longitude, info.topLeft.latitude))







                                        







                                        val mapPoses = com.carto.core.MapPosVector()







                                        mapPoses.add(proj.fromWgs84(com.carto.core.MapPos(info.topLeft.longitude, info.topLeft.latitude)))







                                        mapPoses.add(proj.fromWgs84(com.carto.core.MapPos(info.bottomRight.longitude, info.topLeft.latitude)))







                                        mapPoses.add(proj.fromWgs84(com.carto.core.MapPos(info.bottomRight.longitude, info.bottomRight.latitude)))







                                        mapPoses.add(proj.fromWgs84(com.carto.core.MapPos(info.topLeft.longitude, info.bottomRight.latitude)))















                                        val bitmapPoses = com.carto.core.ScreenPosVector()







                                        bitmapPoses.add(com.carto.core.ScreenPos(0f, 0f))







                                        bitmapPoses.add(com.carto.core.ScreenPos(bitmap.width.toFloat(), 0f))







                                        bitmapPoses.add(com.carto.core.ScreenPos(bitmap.width.toFloat(), bitmap.height.toFloat()))







                                        bitmapPoses.add(com.carto.core.ScreenPos(0f, bitmap.height.toFloat()))















                                        val cartoBitmap = com.carto.utils.BitmapUtils.createBitmapFromAndroidBitmap(bitmap)







                                        val dataSource = com.carto.datasources.BitmapOverlayRasterTileDataSource(0, 24, cartoBitmap, proj, mapPoses, bitmapPoses)







                                        val rasterLayer = com.carto.layers.RasterTileLayer(dataSource).apply {







                                            opacity = layer.opacity







                                        }







                                        val insertIdx = (mapView.layers.count() - 4).coerceAtLeast(1)







                                        mapView.layers.insert(insertIdx, rasterLayer)







                                        nativeGisLayers[layer.id] = rasterLayer







                                    }







                                } catch (e: Throwable) {







                                    android.util.Log.e("MapScreen", "Error loading Raster: ${e.message}")







                                }







                            }







                            else -> {







                                val features = gisFeaturesMap[layer.id] ?: emptyList()







                                if (features.isNotEmpty()) {







                                    val vectorSource = com.carto.datasources.LocalVectorDataSource(proj)







            







                                    val strokeColor = try {







                                        val argb = android.graphics.Color.parseColor(layer.strokeColorHex)







                                        com.carto.graphics.Color((argb ushr 16 and 0xFF).toShort(), (argb ushr 8 and 0xFF).toShort(), (argb and 0xFF).toShort(), ((argb ushr 24 and 0xFF) * layer.opacity).toInt().coerceIn(0, 255).toShort())







                                    } catch (_: Exception) {







                                        com.carto.graphics.Color(0, 128, 0, 255)







                                    }







            







                                    val fillColor = try {







                                        if (layer.fillColorHex.isNullOrBlank() || layer.fillColorHex == "#00000000" || layer.fillColorHex.equals("transparent", ignoreCase = true)) {







                                            com.carto.graphics.Color(0, 0, 0, 0)







                                        } else {







                                            val argb = android.graphics.Color.parseColor(layer.fillColorHex)







                                            com.carto.graphics.Color((argb ushr 16 and 0xFF).toShort(), (argb ushr 8 and 0xFF).toShort(), (argb and 0xFF).toShort(), ((argb ushr 24 and 0xFF) * layer.opacity).toInt().coerceIn(0, 255).toShort())







                                        }







                                    } catch (_: Exception) {







                                        com.carto.graphics.Color(0, 0, 0, 0)







                                    }







            







                                    val strokeColorInt = try { android.graphics.Color.parseColor(layer.strokeColorHex) } catch (_: Exception) { android.graphics.Color.GREEN }







                                    val lineStyleBuilder = com.carto.styles.LineStyleBuilder().apply {







                                        this.color = strokeColor







                                        this.width = layer.strokeWidth.coerceAtLeast(1f)







                                        val patternBmp = createLinePatternBitmap(layer.strokeStyle, strokeColorInt)







                                        if (patternBmp != null) {







                                            this.bitmap = patternBmp







                                            this.stretchFactor = if (layer.strokeStyle?.contains("dot") == true && !layer.strokeStyle.contains("dash")) 1.2f else 2.0f







                                        }







                                    }







                                    val lineStyle = lineStyleBuilder.buildStyle()







            







                                    val polyStyleBuilder = com.carto.styles.PolygonStyleBuilder().apply {







                                        this.color = fillColor







                                        this.lineStyle = lineStyle







                                    }







                                    val polyStyle = polyStyleBuilder.buildStyle()







            







                                    val pointStyleBuilder = com.carto.styles.PointStyleBuilder().apply {







                                        val argb = try { android.graphics.Color.parseColor(layer.pointColorHex) } catch (_: Exception) { android.graphics.Color.BLUE }







                                        this.color = com.carto.graphics.Color((argb ushr 16 and 0xFF).toShort(), (argb ushr 8 and 0xFF).toShort(), (argb and 0xFF).toShort(), 255)







                                        this.size = (layer.pointSize * 2f).coerceAtLeast(8f)







                                    }







                                    val pointStyle = pointStyleBuilder.buildStyle()







            







                                    val featureTextStyle = com.carto.styles.TextStyleBuilder().apply {







                                        this.color = com.carto.graphics.Color(255, 255, 255, 255)







                                        this.strokeColor = com.carto.graphics.Color(0, 0, 0, 220)







                                        this.strokeWidth = 2.5f







                                        this.fontSize = 12f







                                        this.isBreakLines = true

                                    }.buildStyle()















                                    val showGisLabels = uiSettings.showGisLabelsGlobal















                                    for (feat in features) {







                                        if (feat.points.isEmpty()) continue







                                        







                                        var labelText = ""







                                        if (showGisLabels && !layer.labelColumn.isNullOrBlank()) {







                                            // Only render label when user explicitly chose a labelColumn in the dialog







                                            val tmpl = layer.labelColumn.trim()

                                            fun resolveLabelSubTemplate(t: String): String {

                                                if (t.isBlank()) return ""

                                                if (t.contains("{")) {

                                                    val pattern = "\\{([^}]+)\\}".toRegex()

                                                    var res = t

                                                    var hasVal = false

                                                    pattern.findAll(t).forEach { match ->

                                                        val fieldName = match.groupValues[1]

                                                        val attrVal = feat.attributes[fieldName] ?: feat.attributes.entries.find { it.key.equals(fieldName, ignoreCase = true) }?.value

                                                        val decoded = if (!attrVal.isNullOrBlank()) com.baoverung.app.gis.MapInfoEncodingConverter.decode(attrVal) else ""

                                                        if (decoded.isNotBlank()) hasVal = true

                                                        res = res.replace(match.value, decoded)

                                                    }

                                                    return if (hasVal) res.trim('-', ' ') else ""

                                                } else {

                                                    val directVal = feat.attributes[t] ?: feat.attributes.entries.find { it.key.equals(t, ignoreCase = true) }?.value

                                                    return if (!directVal.isNullOrBlank()) com.baoverung.app.gis.MapInfoEncodingConverter.decode(directVal) else ""

                                                }

                                            }



                                            if (tmpl.contains(" / ")) {

                                                // Nhãn kép phân số: Tách riêng tử số và mẫu số để đảm bảo hiển thị đủ cả 2 phần

                                                val parts = tmpl.split(" / ", limit = 2)

                                                val top = resolveLabelSubTemplate(parts[0].trim())

                                                val bottom = resolveLabelSubTemplate(parts[1].trim())

                                                labelText = when {

                                                    top.isNotBlank() && bottom.isNotBlank() -> {

                                                        val sepLen = maxOf(top.length, bottom.length)
                                                        val separator = "-".repeat(maxOf(1, sepLen))

                                                        "$top\n$separator\n$bottom"

                                                    }

                                                    top.isNotBlank() -> top

                                                    bottom.isNotBlank() -> bottom

                                                    else -> ""

                                                }

                                            } else {

                                                // Nhãn đơn: Giữ nguyên 1 dòng duy nhất, TUYỆT ĐỐI không có dấu gạch chân

                                                labelText = resolveLabelSubTemplate(tmpl)

                                            }

                                        }



                                        val isCadOrDgn = layer.fileType.uppercase() in listOf("DGN", "DXF", "DWG") ||
                                            layer.name.lowercase().let { it.endsWith(".dgn") || it.endsWith(".dxf") || it.endsWith(".dwg") || it.contains("dgn") || it.contains("cad") } ||
                                            layer.filePath.lowercase().let { it.endsWith(".dgn") || it.endsWith(".dxf") || it.endsWith(".dwg") || it.contains(".dgn") }

                                        when (feat.shapeType) {







                                            GisShapeType.POLYGON -> {







                                                val mapPosVec = com.carto.core.MapPosVector()







                                                var sumLat = 0.0







                                                var sumLon = 0.0







                                                var count = 0







                                                for (pt in feat.points) {







                                                    if (pt.latitude.isNaN() || pt.longitude.isNaN()) continue







                                                    mapPosVec.add(proj.fromWgs84(com.carto.core.MapPos(pt.longitude, pt.latitude)))







                                                    sumLat += pt.latitude







                                                    sumLon += pt.longitude







                                                    count++







                                                }







                                                if (mapPosVec.size() >= 3) {







                                                    val featFillColor = resolveFeatureFillColor(feat, layer)







                                                    val featPolyStyleBuilder = com.carto.styles.PolygonStyleBuilder().apply {







                                                        this.color = featFillColor







                                                        this.lineStyle = lineStyle







                                                    }







                                                    val poly = com.carto.vectorelements.Polygon(mapPosVec, featPolyStyleBuilder.buildStyle())







                                                    vectorSource.add(poly)







                                                    // Hiển thị nhãn khi người dùng cấu hình labelColumn, hoặc nhãn text tự động từ file DGN / CAD
                                                    val defaultCadLabel = if (isCadOrDgn || feat.attributes.containsKey("Nhãn") || feat.attributes.containsKey("Nội dung")) (feat.attributes["Nhãn"] ?: feat.attributes["Tên"] ?: feat.attributes["Nội dung"] ?: "").trim() else ""
                                                    val rawPolyText = if (labelText.isNotBlank()) labelText else defaultCadLabel



                                                    val finalPolyText = formatDualLabel(rawPolyText)



                                                    if (finalPolyText.isNotBlank() && count > 0) {



                                                        val centerPt = com.baoverung.app.gis.GisAreaCalculator.calculatePolygonCentroid(feat.points)



                                                        val centerPos = proj.fromWgs84(com.carto.core.MapPos(centerPt.longitude, centerPt.latitude))



                                                        val textElement = com.carto.vectorelements.Text(centerPos, featureTextStyle, finalPolyText)



                                                        vectorSource.add(textElement)



                                                    }



                                                }



                                            }



                                            GisShapeType.LINE -> {



                                                val mapPosVec = com.carto.core.MapPosVector()



                                                for (pt in feat.points) {



                                                    if (pt.latitude.isNaN() || pt.longitude.isNaN()) continue



                                                    mapPosVec.add(proj.fromWgs84(com.carto.core.MapPos(pt.longitude, pt.latitude)))



                                                }



                                                if (mapPosVec.size() >= 2) {



                                                    val finalLineStyle = if (!layer.colorMode.isNullOrBlank() && layer.colorMode != "DEFAULT") {



                                                        val featColor = resolveFeatureFillColor(feat, layer.copy(opacity = 1.0f))



                                                        if (featColor.a.toInt() != 0) {



                                                            com.carto.styles.LineStyleBuilder().apply {



                                                                this.color = featColor



                                                                this.width = layer.strokeWidth.coerceAtLeast(1.0f)



                                                            }.buildStyle()



                                                        } else lineStyle



                                                    } else lineStyle



                                                    val line = com.carto.vectorelements.Line(mapPosVec, finalLineStyle)



                                                    vectorSource.add(line)







                                                    // Hiển thị nhãn khi người dùng cấu hình labelColumn, hoặc nhãn text tự động từ file DGN / CAD
                                                    val rawLineText = if (labelText.isNotBlank()) labelText else if (isCadOrDgn || feat.attributes.containsKey("Nhãn") || feat.attributes.containsKey("Nội dung")) (feat.attributes["Nhãn"] ?: feat.attributes["Tên"] ?: feat.attributes["Nội dung"] ?: "").trim() else ""



                                                    val finalLineText = formatDualLabel(rawLineText)



                                                    if (finalLineText.isNotBlank() && feat.points.size >= 2) {



                                                        val midPt = com.baoverung.app.gis.GisAreaCalculator.calculatePolylineMidpoint(feat.points)



                                                        val centerPos = proj.fromWgs84(com.carto.core.MapPos(midPt.longitude, midPt.latitude))



                                                        val textElement = com.carto.vectorelements.Text(centerPos, featureTextStyle, finalLineText)



                                                        vectorSource.add(textElement)



                                                    }



                                                }



                                            }



                                            GisShapeType.POINT -> {



                                                val pt = feat.points[0]



                                                if (!pt.latitude.isNaN() && !pt.longitude.isNaN()) {



                                                    val pointPos = proj.fromWgs84(com.carto.core.MapPos(pt.longitude, pt.latitude))



                                                    val cadText = (feat.attributes["Nội dung"] ?: feat.attributes["Text"] ?: feat.attributes["Nhãn"] ?: feat.attributes["Tên"] ?: "").trim()
                                                    val finalPtText = if (labelText.isNotBlank()) formatDualLabel(labelText) else formatDualLabel(cadText)



                                                    if (finalPtText.isNotBlank()) {



                                                        val textElement = com.carto.vectorelements.Text(pointPos, featureTextStyle, finalPtText)



                                                        vectorSource.add(textElement)



                                                    } else {



                                                        val finalPointStyle = if (!layer.colorMode.isNullOrBlank() && layer.colorMode != "DEFAULT") {







                                                            val featColor = resolveFeatureFillColor(feat, layer.copy(opacity = 1.0f))







                                                            if (featColor.a.toInt() != 0) {







                                                                com.carto.styles.PointStyleBuilder().apply {







                                                                    this.color = featColor







                                                                    this.size = (layer.strokeWidth * 4.0f).coerceAtLeast(4.0f)







                                                                }.buildStyle()







                                                            } else pointStyle







                                                        } else pointStyle







                                                        val point = com.carto.vectorelements.Point(pointPos, finalPointStyle)







                                                        vectorSource.add(point)







                                                    }







                                                }







                                            }







                                        }







                                    }







            







                                    val vectorLayer = com.carto.layers.VectorLayer(vectorSource)







                                    val insertIdx = (mapView.layers.count() - 4).coerceAtLeast(1)







                                    mapView.layers.insert(insertIdx, vectorLayer)







                                    nativeGisLayers[layer.id] = vectorLayer







                                    nativeGisLayerSignatures[layer.id] = layerSig







                                }







                            }







                        }







                    }







                }















                // Native Carto Vector Layer Synchronization for User Survey Data







                val currentSurveySig = buildString {







                    append(waypoints.size).append(':')







                    append(waypoints.sumOf { it.id }).append(':')







                    append(patrolLogs.size).append(':')







                    append(trackLogs.size).append(':')







                    append(polygons.size).append(':')







                    append(polygons.sumOf { it.id }).append(':')







                    append(floraFaunaLogs.size).append(':')







                    append(naturalImpactLogs.size).append(':')







                    append(hiddenWaypointIds.size).append(':')







                    append(hiddenPolygonIds.size).append(':')







                    append(hiddenPatrolLogIds.size).append(':')







                    append(hiddenFloraFaunaIds.size).append(':')







                    append(hiddenNaturalImpactIds.size).append(':')







                    append(uiSettings.showDataLabelsGlobal || uiSettings.showLabelsGlobal).append(':')







                    append(uiSettings.showPointsGlobal).append(':')







                    append(uiSettings.showPointLabels).append(':')







                    append(uiSettings.showImagesGlobal).append(':')







                    append(uiSettings.showImageLabels).append(':')







                    append(uiSettings.showPolygonsGlobal).append(':')







                    append(uiSettings.showPolygonLabels).append(':')







                    append(uiSettings.showPolygonValue).append(':')







                    append(uiSettings.showTracklogsGlobal).append(':')







                    append(uiSettings.showTracklogLabels).append(':')







                    append(uiSettings.showTracklogValue).append(':')







                    append(uiSettings.showLinesGlobal).append(':')







                    append(uiSettings.showLineLabels).append(':')







                    append(uiSettings.showLineValue).append(':')







                    append(uiSettings.pointFontSize).append(':')







                    append(uiSettings.polygonFontSize)







                }















                if (currentSurveySig != lastSurveySignatureState.value) {







                    lastSurveySignatureState.value = currentSurveySig















                    surveyVectorSourceState.value?.let { surveySource ->







                        surveySource.clear()















                        val iconStyleCache = mutableMapOf<String, com.carto.styles.MarkerStyle>()







                        fun getOrBuildMarkerStyle(iconType: String, colorHex: String, iconSize: Int): com.carto.styles.MarkerStyle {







                            val key = "$iconType|$colorHex|$iconSize"







                            return iconStyleCache.getOrPut(key) {







                                val bmp = createCustomIconBitmap(iconType, colorHex, iconSize)







                                com.carto.styles.MarkerStyleBuilder().apply {







                                    bitmap = com.carto.utils.BitmapUtils.createBitmapFromAndroidBitmap(bmp)







                                    size = (iconSize * 0.75f).coerceIn(24f, 64f)







                                }.buildStyle()







                            }







                        }















                        fun buildLabelStyle(fontSizeSp: Int): com.carto.styles.TextStyle {







                            return com.carto.styles.TextStyleBuilder().apply {







                                color = com.carto.graphics.Color(255, 255, 255, 255)







                                this.strokeColor = com.carto.graphics.Color(0, 0, 0, 220)







                                this.strokeWidth = 2.5f







                                fontSize = fontSizeSp.toFloat().coerceIn(8f, 30f)







                                this.isBreakLines = true

                            }.buildStyle()







                        }















                        val imageTextStyle = buildLabelStyle(uiSettings.imageFontSize)







                        val pointTextStyle = buildLabelStyle(uiSettings.pointFontSize)







                        val incidentTextStyle = buildLabelStyle(uiSettings.incidentFontSize)







                        val tracklogTextStyle = buildLabelStyle(uiSettings.tracklogFontSize)







                        val lineTextStyle = buildLabelStyle(uiSettings.lineFontSize)







                        val polygonTextStyle = buildLabelStyle(uiSettings.polygonFontSize)







                        val floraFaunaTextStyle = buildLabelStyle(uiSettings.floraFaunaFontSize)







                        val naturalImpactTextStyle = buildLabelStyle(uiSettings.naturalImpactFontSize)















                        val showLabelsGlobal = uiSettings.showDataLabelsGlobal || uiSettings.showLabelsGlobal















                        // 1. Waypoints (Separated into Image Waypoints and Point Waypoints)







                        if (uiSettings.showPointsGlobal || uiSettings.showImagesGlobal) {







                            for (wp in waypoints) {







                                if (hiddenWaypointIds.contains(wp.id)) continue







                                if (wp.latitude.isNaN() || wp.longitude.isNaN() || wp.latitude == 0.0) continue







                                val isImageWp = !wp.photoPath.isNullOrEmpty()
                                val isEditedWp = wp.title.contains("[ĐÃ SỬA]") || (wp.description?.contains("[ĐÃ SỬA]") == true)
                                if (isEditedWp && !uiSettings.showEditedDataGlobal) continue







                                if (isImageWp && !uiSettings.showImagesGlobal) continue







                                if (!isImageWp && !uiSettings.showPointsGlobal) continue















                                val pos = proj.fromWgs84(com.carto.core.MapPos(wp.longitude, wp.latitude))







                                val markerStyle = if (isImageWp) {







                                    val resolvedColor = wp.displayColorHex.ifBlank { uiSettings.imageColor }







                                    getOrBuildMarkerStyle(uiSettings.imageIconType, resolvedColor, uiSettings.imageIconSize)







                                } else {







                                    val resolvedColor = wp.displayColorHex.ifBlank { uiSettings.pointColor }







                                    getOrBuildMarkerStyle(uiSettings.pointIconType, resolvedColor, uiSettings.pointIconSize)







                                }







                                val markerElement = com.carto.vectorelements.Marker(pos, markerStyle)







                                surveySource.add(markerElement)















                                val shouldShowWpLabel = if (isImageWp) {







                                    showLabelsGlobal && uiSettings.showImageLabels







                                } else {







                                    showLabelsGlobal && uiSettings.showPointLabels







                                }







                                val wpForestTags = listOfNotNull(







                                    if (wp.compartment.isNotBlank()) "TK:${wp.compartment}" else null,







                                    if (wp.subCompartment.isNotBlank()) "K:${wp.subCompartment}" else null,







                                    if (wp.plot.isNotBlank()) "L:${wp.plot}" else null







                                ).joinToString(" - ")















                                val wpLabelTxt = buildString {







                                    if (wp.title.isNotBlank()) append(wp.title.trim())







                                    if (wpForestTags.isNotBlank()) {







                                        if (isNotEmpty()) append(" (").append(wpForestTags).append(")")







                                    }







                                    if (wp.altitude > 0) {







                                        append(" H:${wp.altitude.toInt()}m")







                                    }







                                }















                                if (shouldShowWpLabel && wpLabelTxt.isNotBlank()) {







                                    val textStyle = if (isImageWp) imageTextStyle else pointTextStyle







                                    val textElement = com.carto.vectorelements.Text(pos, textStyle, wpLabelTxt)







                                    surveySource.add(textElement)







                                }







                            }







                        }















                    // 2. Patrol Logs







                    if (uiSettings.showIncidentsGlobal) {







                        for (pl in patrolLogs) {







                            if (hiddenPatrolLogIds.contains(pl.id)) continue







                            if (pl.latitude.isNaN() || pl.longitude.isNaN() || pl.latitude == 0.0) continue







                            val pos = proj.fromWgs84(com.carto.core.MapPos(pl.longitude, pl.latitude))







                            val resolvedColor = pl.displayColorHex.ifBlank { uiSettings.incidentColor }







                            val markerStyle = getOrBuildMarkerStyle(uiSettings.incidentIconType, resolvedColor, uiSettings.incidentIconSize)







                            val markerElement = com.carto.vectorelements.Marker(pos, markerStyle)







                            surveySource.add(markerElement)







                            if (showLabelsGlobal && uiSettings.showIncidentLabels && pl.incidentType.isNotBlank()) {







                                val textElement = com.carto.vectorelements.Text(pos, incidentTextStyle, pl.incidentType.trim())







                                surveySource.add(textElement)







                            }







                        }







                    }















                    // 3. Tracklogs (category == "GPX") & Manual Lines (category == "LINE")







                    if (uiSettings.showTracklogsGlobal || uiSettings.showLinesGlobal) {







                        for (trk in trackLogs) {







                            if (hiddenTrackLogIds.contains(trk.id)) continue

                            val isEditedTrk = trk.title.contains("[ĐÃ SỬA]") || trk.category.equals("EDITED_LINE", ignoreCase = true)
                            if (isEditedTrk && !uiSettings.showEditedDataGlobal) continue

                            val isManualLine = trk.category.equals("LINE", ignoreCase = true)
                            if (!isEditedTrk && isManualLine && !uiSettings.showLinesGlobal) continue
                            if (!isEditedTrk && !isManualLine && !uiSettings.showTracklogsGlobal) continue















                            val pts = trk.fullPoints







                            if (pts.size < 2) continue







                            val mapPosVec = com.carto.core.MapPosVector()







                            for (pt in pts) {







                                if (pt.latitude.isNaN() || pt.longitude.isNaN()) continue







                                mapPosVec.add(proj.fromWgs84(com.carto.core.MapPos(pt.longitude, pt.latitude)))







                            }







                            if (mapPosVec.size() >= 2) {







                                val defaultColorHex = if (isManualLine) uiSettings.lineColor else uiSettings.tracklogColor







                                val resolvedColorHex = if (trk.displayColorHex.isNotBlank()) trk.displayColorHex else defaultColorHex







                                val trackColorInt = try { android.graphics.Color.parseColor(resolvedColorHex) } catch (_: Exception) { android.graphics.Color.parseColor("#2196F3") }







                                val trackColor = com.carto.graphics.Color((trackColorInt ushr 16 and 0xFF).toShort(), (trackColorInt ushr 8 and 0xFF).toShort(), (trackColorInt and 0xFF).toShort(), 255)







                                val configuredWidth = if (isManualLine) uiSettings.lineWidth else uiSettings.tracklogWidth







                                val configuredStyle = if (isManualLine) uiSettings.lineStyle else uiSettings.tracklogStyle















                                val trackStyle = com.carto.styles.LineStyleBuilder().apply {







                                    color = trackColor







                                    width = configuredWidth.coerceIn(1f, 15f)







                                    val patternBmp = createLinePatternBitmap(configuredStyle, trackColorInt)







                                    if (patternBmp != null) {







                                        this.bitmap = patternBmp







                                        this.stretchFactor = if (configuredStyle.contains("dot") && !configuredStyle.contains("dash")) 1.2f else 2.0f







                                    }







                                }.buildStyle()







                                val lineElement = com.carto.vectorelements.Line(mapPosVec, trackStyle)







                                surveySource.add(lineElement)















                                val showName = if (isManualLine) uiSettings.showLineLabels else uiSettings.showTracklogLabels







                                val showVal = if (isManualLine) uiSettings.showLineValue else uiSettings.showTracklogValue







                                val textStyleToUse = if (isManualLine) lineTextStyle else tracklogTextStyle







                                val cleanTitle = trk.title.substringBefore(" (").trim()















                                if (showLabelsGlobal && (showName || showVal)) {







                                    val midPt = pts[pts.size / 2]







                                    val midPos = proj.fromWgs84(com.carto.core.MapPos(midPt.longitude, midPt.latitude))







                                    val labelTxt = buildString {







                                        if (showName && cleanTitle.isNotBlank()) append(cleanTitle)







                                        if (showVal && trk.totalDistanceMeters > 0) {







                                            if (isNotEmpty()) append(" ")







                                            append("(${com.baoverung.app.gis.GisAreaCalculator.formatDistance(trk.totalDistanceMeters, uiSettings.distanceUnit)})")







                                        }







                                    }







                                    if (labelTxt.isNotBlank()) {







                                        val textElement = com.carto.vectorelements.Text(midPos, textStyleToUse, labelTxt)







                                        surveySource.add(textElement)







                                    }







                                }







                            }







                        }







                    }















                    // 4. Polygons
                    if (uiSettings.showPolygonsGlobal || uiSettings.showEditedDataGlobal) {
                        for (poly in polygons) {
                            if (hiddenPolygonIds.contains(poly.id)) continue
                            val isEditedPoly = poly.title.contains("[ĐÃ SỬA]")
                            if (isEditedPoly && !uiSettings.showEditedDataGlobal) continue
                            if (!isEditedPoly && !uiSettings.showPolygonsGlobal) continue
                            if (poly.points.size < 3) continue







                            val mapPosVec = com.carto.core.MapPosVector()







                            for (pt in poly.points) {







                                if (pt.latitude.isNaN() || pt.longitude.isNaN()) continue







                                mapPosVec.add(proj.fromWgs84(com.carto.core.MapPos(pt.longitude, pt.latitude)))







                            }







                            if (mapPosVec.size() >= 3) {







                                val resolvedStrokeHex = if (poly.displayColorHex.isNotBlank()) poly.displayColorHex else uiSettings.polygonBoundaryColor







                                val strokeColorInt = try { android.graphics.Color.parseColor(resolvedStrokeHex) } catch (_: Exception) { android.graphics.Color.parseColor("#4CAF50") }







                                val strokeColor = com.carto.graphics.Color((strokeColorInt ushr 16 and 0xFF).toShort(), (strokeColorInt ushr 8 and 0xFF).toShort(), (strokeColorInt and 0xFF).toShort(), 255)







                                val fillColor = try {







                                    val fillHex = uiSettings.polygonFillColor







                                    if (fillHex.isBlank() || fillHex == "#00000000" || fillHex.equals("transparent", ignoreCase = true)) {







                                        val argb = android.graphics.Color.parseColor(resolvedStrokeHex)







                                        com.carto.graphics.Color((argb ushr 16 and 0xFF).toShort(), (argb ushr 8 and 0xFF).toShort(), (argb and 0xFF).toShort(), 60)







                                    } else {







                                        val argb = android.graphics.Color.parseColor(fillHex)







                                        com.carto.graphics.Color((argb ushr 16 and 0xFF).toShort(), (argb ushr 8 and 0xFF).toShort(), (argb and 0xFF).toShort(), 100)







                                    }







                                } catch (_: Exception) {







                                    com.carto.graphics.Color(76, 175, 80, 80)







                                }







                                val lineStyle = com.carto.styles.LineStyleBuilder().apply {







                                    color = strokeColor







                                    width = uiSettings.polygonWidth.coerceIn(1f, 15f)







                                    val patternBmp = createLinePatternBitmap(uiSettings.polygonStyle, strokeColorInt)







                                    if (patternBmp != null) {







                                        this.bitmap = patternBmp







                                        this.stretchFactor = if (uiSettings.polygonStyle.contains("dot") && !uiSettings.polygonStyle.contains("dash")) 1.2f else 2.0f







                                    }







                                }.buildStyle()







                                val polyStyle = com.carto.styles.PolygonStyleBuilder().apply {







                                    color = fillColor







                                    this.lineStyle = lineStyle







                                }.buildStyle()







                                val polyElement = com.carto.vectorelements.Polygon(mapPosVec, polyStyle)







                                surveySource.add(polyElement)















                                val cleanTitle = poly.title.substringBefore(" (").trim()







                                if (showLabelsGlobal && (uiSettings.showPolygonLabels || uiSettings.showPolygonValue)) {







                                    val centroid = if (poly.centroidLat != 0.0 && !poly.centroidLat.isNaN() && !poly.centroidLat.isInfinite()) {







                                        GpsPoint(poly.centroidLat, poly.centroidLon)







                                    } else {







                                        com.baoverung.app.gis.GisAreaCalculator.calculatePolygonCentroid(poly.points)







                                    }







                                    val centerPos = proj.fromWgs84(com.carto.core.MapPos(centroid.longitude, centroid.latitude))







                                    val forestTags = listOfNotNull(







                                        if (poly.compartment.isNotBlank()) "TK:${poly.compartment}" else null,







                                        if (poly.subCompartment.isNotBlank()) "K:${poly.subCompartment}" else null,







                                        if (poly.plot.isNotBlank()) "L:${poly.plot}" else null







                                    ).joinToString(" - ")















                                    val labelTxt = buildString {







                                        if (forestTags.isNotBlank()) {







                                            append(forestTags)







                                            if (cleanTitle.isNotBlank() && cleanTitle != forestTags) {







                                                append("\n").append(cleanTitle)







                                            }







                                        } else if (cleanTitle.isNotBlank()) {







                                            append(cleanTitle)







                                        }







                                        if (poly.landTypeCode.isNotBlank()) {







                                            append(" [${poly.landTypeCode}]")







                                        }







                                        if (uiSettings.showPolygonValue && poly.areaSquareMeters > 0) {







                                            if (isNotEmpty()) append("\n")







                                            append("(${com.baoverung.app.gis.GisAreaCalculator.formatArea(poly.areaSquareMeters, uiSettings.areaUnit)})")







                                        }







                                    }







                                    if (labelTxt.isNotBlank()) {







                                        val textElement = com.carto.vectorelements.Text(centerPos, polygonTextStyle, labelTxt)







                                        surveySource.add(textElement)







                                    }







                                }







                            }







                        }







                    }















                    // 5. Flora/Fauna Logs







                    if (uiSettings.showFloraFaunaGlobal) {







                        for (ff in floraFaunaLogs) {







                            if (hiddenFloraFaunaIds.contains(ff.id)) continue







                            if (ff.latitude.isNaN() || ff.longitude.isNaN() || ff.latitude == 0.0) continue







                            val pos = proj.fromWgs84(com.carto.core.MapPos(ff.longitude, ff.latitude))







                            val resolvedColor = ff.displayColorHex.ifBlank { uiSettings.floraFaunaColor }







                            val markerStyle = getOrBuildMarkerStyle(uiSettings.floraFaunaIconType, resolvedColor, uiSettings.floraFaunaIconSize)







                            val markerElement = com.carto.vectorelements.Marker(pos, markerStyle)







                            surveySource.add(markerElement)







                            val nameStr = ff.vietnameseName.ifEmpty { ff.appearanceDescription }.trim()







                            if (showLabelsGlobal && uiSettings.showFloraFaunaLabels && nameStr.isNotBlank()) {







                                val textElement = com.carto.vectorelements.Text(pos, floraFaunaTextStyle, nameStr)







                                surveySource.add(textElement)







                            }







                        }







                    }















                    // 6. Natural Impact Logs







                    if (uiSettings.showNaturalImpactGlobal) {







                        for (ni in naturalImpactLogs) {







                            if (hiddenNaturalImpactIds.contains(ni.id)) continue







                            if (ni.latitude.isNaN() || ni.longitude.isNaN() || ni.latitude == 0.0) continue







                            val pos = proj.fromWgs84(com.carto.core.MapPos(ni.longitude, ni.latitude))







                            val resolvedColor = ni.displayColorHex.ifBlank { uiSettings.naturalImpactColor }







                            val markerStyle = getOrBuildMarkerStyle(uiSettings.naturalImpactIconType, resolvedColor, uiSettings.naturalImpactIconSize)







                            val markerElement = com.carto.vectorelements.Marker(pos, markerStyle)







                            surveySource.add(markerElement)







                            val labelStr = if (ni.cause == "Khác" && ni.otherCause.isNotBlank()) ni.otherCause.trim() else ni.cause.trim()







                            if (showLabelsGlobal && uiSettings.showNaturalImpactLabels && labelStr.isNotBlank()) {







                                val textElement = com.carto.vectorelements.Text(pos, naturalImpactTextStyle, labelStr)







                                surveySource.add(textElement)







                            }







                        }







                    }















                    // 8. Current GPS Location Marker







                    if (currentLocation != null && !currentLocation.latitude.isNaN() && !currentLocation.longitude.isNaN() && currentLocation.latitude != 0.0) {







                        val gpsPos = proj.fromWgs84(com.carto.core.MapPos(currentLocation.longitude, currentLocation.latitude))







                        try {







                            val gpsBmp = com.carto.utils.BitmapUtils.createBitmapFromAndroidBitmap(createGpsLocationBitmap())







                            val gpsMarkerStyle = com.carto.styles.MarkerStyleBuilder().apply {







                                bitmap = gpsBmp







                                size = 32f







                            }.buildStyle()







                            surveySource.add(com.carto.vectorelements.Marker(gpsPos, gpsMarkerStyle))







                        } catch (_: Throwable) {







                            val gpsPointStyle = com.carto.styles.PointStyleBuilder().apply {







                                color = com.carto.graphics.Color(0, 230, 118, 255)







                                size = 20f







                            }.buildStyle()







                            surveySource.add(com.carto.vectorelements.Point(gpsPos, gpsPointStyle))







                        }















                        val gpsTextStyle = com.carto.styles.TextStyleBuilder().apply {







                            color = com.carto.graphics.Color(255, 255, 255, 255)







                            fontSize = 14f







                        }.buildStyle()







                        surveySource.add(com.carto.vectorelements.Text(gpsPos, gpsTextStyle, "Vị trí của bạn"))







                    }







                }







                }







                







                // Native Carto Vector Layer Synchronization for Contour Lines







                val currentContourSig = "$showContourLines|$contourInterval|$showContourLabels|$contourOpacity"







                val contourCenterDist = kotlin.math.hypot(centerLat - lastContourLatState.doubleValue, centerLon - lastContourLonState.doubleValue)







                val shouldRegenerateContours = (currentContourSig != lastContourSignatureState.value) ||







                        (showContourLines && contourCenterDist > 0.025)















                if (shouldRegenerateContours) {







                    lastContourSignatureState.value = currentContourSig







                    lastContourLatState.doubleValue = centerLat







                    lastContourLonState.doubleValue = centerLon















                    contourVectorSourceState.value?.let { contourSource ->







                        contourSource.clear()







                        if (showContourLines) {







                            val contours = com.baoverung.app.gis.ContourLayerManager.generateContourLinesForBounds(







                                centerLat, centerLon, radiusKm = 5.0, intervalMeters = contourInterval, context = mapView.context







                            )







                            val alphaVal = (contourOpacity.coerceIn(0.1f, 1.0f) * 255).toInt().toShort()







                            val minorAlpha = ((contourOpacity.coerceIn(0.1f, 1.0f) * 0.65f) * 255).toInt().toShort()















                            for (contour in contours) {







                                if (contour.points.size < 2) continue







                                val mapPosVec = com.carto.core.MapPosVector()







                                for (pt in contour.points) {







                                    mapPosVec.add(proj.fromWgs84(com.carto.core.MapPos(pt.longitude, pt.latitude)))







                                }







                                if (mapPosVec.size() >= 2) {







                                    val lineStyle = com.carto.styles.LineStyleBuilder().apply {







                                        color = if (contour.isMajor) com.carto.graphics.Color(205.toShort(), 92.toShort(), 32.toShort(), alphaVal) else com.carto.graphics.Color(160.toShort(), 110.toShort(), 80.toShort(), minorAlpha)







                                        width = if (contour.isMajor) 2.5f else 1.2f







                                    }.buildStyle()







                                    val lineElement = com.carto.vectorelements.Line(mapPosVec, lineStyle)







                                    contourSource.add(lineElement)















                                    // Text Label for Major Contours (Đường đồng mức cái có nhãn số cao độ rõ nét, không rung lắc)







                                    if (showContourLabels && contour.isMajor && contour.points.size >= 8) {







                                        val midPt = contour.points[contour.points.size / 2]







                                        val textStyle = com.carto.styles.TextStyleBuilder().apply {







                                            color = com.carto.graphics.Color(140.toShort(), 60.toShort(), 20.toShort(), 255.toShort())







                                            this.strokeColor = com.carto.graphics.Color(255, 255, 255, 200)







                                            this.strokeWidth = 2.0f







                                            fontSize = 11f







                                        }.buildStyle()







                                        val textPos = proj.fromWgs84(com.carto.core.MapPos(midPt.longitude, midPt.latitude))







                                        val textElement = com.carto.vectorelements.Text(textPos, textStyle, "${contour.elevationMeters}m")







                                        contourSource.add(textElement)







                                    }







                                }







                            }







                        }







                    }







                }















                // Native Carto Vector Layer Synchronization for Interactive Overlays







                overlayInteractiveSourceState.value?.let { overlaySource ->







                    overlaySource.clear()















                    // 1. Live GPX Tracking Line







                    if (trackedPoints.size >= 2 && uiSettings.showTracklogsGlobal) {







                        val mapPosVec = com.carto.core.MapPosVector()







                        for (pt in trackedPoints) {







                            if (!pt.latitude.isNaN() && !pt.longitude.isNaN()) {







                                mapPosVec.add(proj.fromWgs84(com.carto.core.MapPos(pt.longitude, pt.latitude)))







                            }







                        }







                        if (mapPosVec.size() >= 2) {







                            val liveColorInt = try { android.graphics.Color.parseColor(uiSettings.tracklogColor) } catch (_: Exception) { android.graphics.Color.parseColor("#FF3D00") }







                            val liveCartoColor = com.carto.graphics.Color((liveColorInt ushr 16 and 0xFF).toShort(), (liveColorInt ushr 8 and 0xFF).toShort(), (liveColorInt and 0xFF).toShort(), 255)







                            val trackStyle = com.carto.styles.LineStyleBuilder().apply {







                                color = liveCartoColor







                                width = uiSettings.tracklogWidth.coerceIn(2f, 15f)







                                val patternBmp = createLinePatternBitmap(uiSettings.tracklogStyle, liveColorInt)







                                if (patternBmp != null) {







                                    this.bitmap = patternBmp







                                    this.stretchFactor = if (uiSettings.tracklogStyle.contains("dot") && !uiSettings.tracklogStyle.contains("dash")) 1.2f else 2.0f







                                }







                            }.buildStyle()







                            overlaySource.add(com.carto.vectorelements.Line(mapPosVec, trackStyle))







                        }







                    }















                    // 2. Preview Tracklog Line







                    if (previewTrackPoints.size >= 2) {







                        val mapPosVec = com.carto.core.MapPosVector()







                        for (pt in previewTrackPoints) {







                            if (!pt.latitude.isNaN() && !pt.longitude.isNaN()) {







                                mapPosVec.add(proj.fromWgs84(com.carto.core.MapPos(pt.longitude, pt.latitude)))







                            }







                        }







                        if (mapPosVec.size() >= 2) {







                            val previewStyle = com.carto.styles.LineStyleBuilder().apply {







                                color = com.carto.graphics.Color(0, 229, 255, 255)







                                width = 8f







                            }.buildStyle()







                            overlaySource.add(com.carto.vectorelements.Line(mapPosVec, previewStyle))







                        }







                    }















                    // 3. Navigation Vector Line







                    if (targetNavPoint != null && currentLocation != null) {







                        val mapPosVec = com.carto.core.MapPosVector()







                        mapPosVec.add(proj.fromWgs84(com.carto.core.MapPos(currentLocation.longitude, currentLocation.latitude)))







                        mapPosVec.add(proj.fromWgs84(com.carto.core.MapPos(targetNavPoint.longitude, targetNavPoint.latitude)))







                        val navStyle = com.carto.styles.LineStyleBuilder().apply {







                            color = com.carto.graphics.Color(216, 67, 21, 255)







                            width = 6f







                        }.buildStyle()







                        overlaySource.add(com.carto.vectorelements.Line(mapPosVec, navStyle))







                    }















                    // 4. Measurement Overlay Line / Polygon







                    if (measurementPoints.isNotEmpty()) {







                        val isDownload = measurementMode == MeasurementMode.MAP_DOWNLOAD







                        val isAreaMode = measurementMode == MeasurementMode.AREA || measurementMode == MeasurementMode.GPX_AREA || isDownload







                        val configuredColorHex = when {







                            isDownload -> "#FF0000FF"







                            isAreaMode -> uiSettings.polygonBoundaryColor







                            else -> uiSettings.lineColor







                        }







                        val mColorInt = try { android.graphics.Color.parseColor(configuredColorHex) } catch (_: Exception) { android.graphics.Color.parseColor("#1976D2") }







                        val mColor = com.carto.graphics.Color((mColorInt ushr 16 and 0xFF).toShort(), (mColorInt ushr 8 and 0xFF).toShort(), (mColorInt and 0xFF).toShort(), 255)







                        val mFillColor = if (isDownload) {







                            com.carto.graphics.Color(0, 0, 255, 50)







                        } else {







                            try {







                                val fHex = uiSettings.polygonFillColor







                                if (fHex.isBlank() || fHex == "#00000000" || fHex.equals("transparent", ignoreCase = true)) {







                                    com.carto.graphics.Color((mColorInt ushr 16 and 0xFF).toShort(), (mColorInt ushr 8 and 0xFF).toShort(), (mColorInt and 0xFF).toShort(), 60)







                                } else {







                                    val fInt = android.graphics.Color.parseColor(fHex)







                                    com.carto.graphics.Color((fInt ushr 16 and 0xFF).toShort(), (fInt ushr 8 and 0xFF).toShort(), (fInt and 0xFF).toShort(), 100)







                                }







                            } catch (_: Exception) {







                                com.carto.graphics.Color(25, 118, 210, 60)







                            }







                        }















                        val mapPosVec = com.carto.core.MapPosVector()







                        for (pt in measurementPoints) {







                            if (pt.latitude.isNaN() || pt.longitude.isNaN() || pt.latitude.isInfinite() || pt.longitude.isInfinite()) continue







                            mapPosVec.add(proj.fromWgs84(com.carto.core.MapPos(pt.longitude, pt.latitude)))







                        }















                        val configuredWidth = if (isAreaMode) uiSettings.polygonWidth else uiSettings.lineWidth







                        val configuredStyle = if (isDownload) "solid" else if (isAreaMode) uiSettings.polygonStyle else uiSettings.lineStyle







                        val lineStyle = com.carto.styles.LineStyleBuilder().apply {







                            color = mColor







                            width = configuredWidth.coerceIn(2f, 15f)







                            val patternBmp = createLinePatternBitmap(configuredStyle, mColorInt)







                            if (patternBmp != null) {







                                this.bitmap = patternBmp







                                this.stretchFactor = if (configuredStyle.contains("dot") && !configuredStyle.contains("dash")) 1.2f else 2.0f







                            }







                        }.buildStyle()















                        if (isAreaMode && mapPosVec.size() >= 3) {







                            val polyStyle = com.carto.styles.PolygonStyleBuilder().apply {







                                color = mFillColor







                                this.lineStyle = lineStyle







                            }.buildStyle()







                            overlaySource.add(com.carto.vectorelements.Polygon(mapPosVec, polyStyle))







                        } else if (mapPosVec.size() >= 2) {







                            overlaySource.add(com.carto.vectorelements.Line(mapPosVec, lineStyle))







                        }















                        val pointStyle = com.carto.styles.PointStyleBuilder().apply {







                            color = mColor







                            size = 12f







                        }.buildStyle()















                        val selectedPointStyle = com.carto.styles.PointStyleBuilder().apply {







                            color = com.carto.graphics.Color(255, 214, 0, 255) // Bright Yellow for selected vertex







                            size = 18f







                        }.buildStyle()















                        for (i in 0 until mapPosVec.size().toInt()) {







                            val styleToUse = if (i == selectedMeasurementPointIndex) selectedPointStyle else pointStyle







                            overlaySource.add(com.carto.vectorelements.Point(mapPosVec.get(i), styleToUse))







                        }







                    }















                    // 5. GPS Radar Circle, View Angle Sweep, View Line & Compass Needle (Google Maps Style)







                    if (currentLocation != null && !currentLocation.latitude.isNaN() && !currentLocation.longitude.isNaN() && currentLocation.latitude != 0.0) {







                        val cosLat = kotlin.math.cos(Math.toRadians(currentLocation.latitude)).coerceAtLeast(0.01)







                        val latMetersToDeg = 1.0 / 111320.0







                        val lonMetersToDeg = 1.0 / (111320.0 * cosLat)















                        // 5a. Accuracy Circle & Radar Pulse Ring (Google Maps Style #4285F4)







                        if (uiSettings.showMoveDirection) {







                            val accRadius = currentLocation.accuracy.toDouble().coerceIn(10.0, 150.0)







                            val ringPosVec = com.carto.core.MapPosVector()







                            for (step in 0..36) {







                                val angleDeg = step * 10f







                                val angleRad = Math.toRadians(angleDeg.toDouble())







                                val dLat = accRadius * kotlin.math.cos(angleRad) * latMetersToDeg







                                val dLon = accRadius * kotlin.math.sin(angleRad) * lonMetersToDeg







                                ringPosVec.add(proj.fromWgs84(com.carto.core.MapPos(currentLocation.longitude + dLon, currentLocation.latitude + dLat)))







                            }







                            val googleBlueFillStyle = com.carto.styles.PolygonStyleBuilder().apply {







                                color = com.carto.graphics.Color(66, 133, 244, 30) // #4285F4 with 12% opacity







                                lineStyle = com.carto.styles.LineStyleBuilder().apply {







                                    color = com.carto.graphics.Color(66, 133, 244, 150)







                                    width = 2f







                                }.buildStyle()







                            }.buildStyle()







                            overlaySource.add(com.carto.vectorelements.Polygon(ringPosVec, googleBlueFillStyle))







                        }















                        // 5b. Google Maps Style Heading Cone (60° Soft Blue Fan Sector)







                        if (uiSettings.showViewAngle) {







                            val sweepAngle = 60f







                            val startAngle = compassAzimuth - (sweepAngle / 2f)







                            val radiusMeters = 80.0















                            val polyPosVec = com.carto.core.MapPosVector()







                            polyPosVec.add(proj.fromWgs84(com.carto.core.MapPos(currentLocation.longitude, currentLocation.latitude)))















                            for (step in 0..12) {







                                val angleDeg = startAngle + (step.toFloat() / 12f) * sweepAngle







                                val angleRad = Math.toRadians(angleDeg.toDouble())







                                val dLat = radiusMeters * kotlin.math.cos(angleRad) * latMetersToDeg







                                val dLon = radiusMeters * kotlin.math.sin(angleRad) * lonMetersToDeg







                                polyPosVec.add(proj.fromWgs84(com.carto.core.MapPos(currentLocation.longitude + dLon, currentLocation.latitude + dLat)))







                            }















                            val googleHeadingStyle = com.carto.styles.PolygonStyleBuilder().apply {







                                color = com.carto.graphics.Color(66, 133, 244, 60) // Soft Google Blue Cone







                                lineStyle = com.carto.styles.LineStyleBuilder().apply {







                                    color = com.carto.graphics.Color(66, 133, 244, 180)







                                    width = 1.5f







                                }.buildStyle()







                            }.buildStyle()















                            overlaySource.add(com.carto.vectorelements.Polygon(polyPosVec, googleHeadingStyle))







                        }















                        // 5c. View Line (showViewLine)







                        if (uiSettings.showViewLine) {







                            val viewLinePosVec = com.carto.core.MapPosVector()







                            viewLinePosVec.add(proj.fromWgs84(com.carto.core.MapPos(currentLocation.longitude, currentLocation.latitude)))















                            val angleRad = Math.toRadians(compassAzimuth.toDouble())







                            val dLat = 300.0 * kotlin.math.cos(angleRad) * latMetersToDeg







                            val dLon = 300.0 * kotlin.math.sin(angleRad) * lonMetersToDeg







                            viewLinePosVec.add(proj.fromWgs84(com.carto.core.MapPos(currentLocation.longitude + dLon, currentLocation.latitude + dLat)))















                            val viewLineStyle = com.carto.styles.LineStyleBuilder().apply {







                                color = com.carto.graphics.Color(0, 230, 118, 160)







                                width = 3f







                            }.buildStyle()















                            overlaySource.add(com.carto.vectorelements.Line(viewLinePosVec, viewLineStyle))







                        }















                        // 5d. Compass Needle (showCompass)







                        if (uiSettings.showCompass) {







                            val compassPosVec = com.carto.core.MapPosVector()







                            compassPosVec.add(proj.fromWgs84(com.carto.core.MapPos(currentLocation.longitude, currentLocation.latitude)))















                            val angleRad = Math.toRadians(compassAzimuth.toDouble())







                            val dLat = 50.0 * kotlin.math.cos(angleRad) * latMetersToDeg







                            val dLon = 50.0 * kotlin.math.sin(angleRad) * lonMetersToDeg







                            compassPosVec.add(proj.fromWgs84(com.carto.core.MapPos(currentLocation.longitude + dLon, currentLocation.latitude + dLat)))















                            val compassLineStyle = com.carto.styles.LineStyleBuilder().apply {







                                color = com.carto.graphics.Color(216, 67, 21, 255)







                                width = 5f







                            }.buildStyle()















                            overlaySource.add(com.carto.vectorelements.Line(compassPosVec, compassLineStyle))







                        }







                    }

                    // 6. Selected Object Highlight (Cyan Neon Glow)
                    highlightFeature?.let { feat ->
                        val hPts = feat.points
                        if (hPts.isNotEmpty()) {
                            when (feat.shapeType) {
                                GisShapeType.POLYGON -> {
                                    if (hPts.size >= 3) {
                                        val polyPosVec = com.carto.core.MapPosVector()
                                        for (pt in hPts) {
                                            if (!pt.latitude.isNaN() && !pt.longitude.isNaN()) {
                                                polyPosVec.add(proj.fromWgs84(com.carto.core.MapPos(pt.longitude, pt.latitude)))
                                            }
                                        }
                                        if (polyPosVec.size() >= 3) {
                                            val fillStyle = com.carto.styles.PolygonStyleBuilder().apply {
                                                color = com.carto.graphics.Color(0, 229, 255, 75)
                                            }.buildStyle()
                                            overlaySource.add(com.carto.vectorelements.Polygon(polyPosVec, fillStyle))

                                            val haloStyle = com.carto.styles.LineStyleBuilder().apply {
                                                color = com.carto.graphics.Color(0, 229, 255, 90)
                                                width = 13.0f
                                            }.buildStyle()
                                            overlaySource.add(com.carto.vectorelements.Line(polyPosVec, haloStyle))

                                            val coreLineStyle = com.carto.styles.LineStyleBuilder().apply {
                                                color = com.carto.graphics.Color(0, 229, 255, 255)
                                                width = 6.5f
                                            }.buildStyle()
                                            overlaySource.add(com.carto.vectorelements.Line(polyPosVec, coreLineStyle))

                                            val vertexStyle = com.carto.styles.PointStyleBuilder().apply {
                                                color = com.carto.graphics.Color(255, 255, 255, 255)
                                                size = 11.0f
                                            }.buildStyle()
                                            val vertexRingStyle = com.carto.styles.PointStyleBuilder().apply {
                                                color = com.carto.graphics.Color(0, 229, 255, 255)
                                                size = 16.0f
                                            }.buildStyle()
                                            for (i in 0 until polyPosVec.size().toInt()) {
                                                overlaySource.add(com.carto.vectorelements.Point(polyPosVec.get(i), vertexRingStyle))
                                                overlaySource.add(com.carto.vectorelements.Point(polyPosVec.get(i), vertexStyle))
                                            }
                                        }
                                    }
                                }
                                GisShapeType.LINE -> {
                                    if (hPts.size >= 2) {
                                        val linePosVec = com.carto.core.MapPosVector()
                                        for (pt in hPts) {
                                            if (!pt.latitude.isNaN() && !pt.longitude.isNaN()) {
                                                linePosVec.add(proj.fromWgs84(com.carto.core.MapPos(pt.longitude, pt.latitude)))
                                            }
                                        }
                                        if (linePosVec.size() >= 2) {
                                            val haloStyle = com.carto.styles.LineStyleBuilder().apply {
                                                color = com.carto.graphics.Color(0, 229, 255, 100)
                                                width = 16.0f
                                            }.buildStyle()
                                            overlaySource.add(com.carto.vectorelements.Line(linePosVec, haloStyle))

                                            val coreStyle = com.carto.styles.LineStyleBuilder().apply {
                                                color = com.carto.graphics.Color(0, 229, 255, 255)
                                                width = 8.5f
                                            }.buildStyle()
                                            overlaySource.add(com.carto.vectorelements.Line(linePosVec, coreStyle))
                                        }
                                    }
                                }
                                GisShapeType.POINT -> {
                                    val pt = hPts.first()
                                    if (!pt.latitude.isNaN() && !pt.longitude.isNaN()) {
                                        val mapPos = proj.fromWgs84(com.carto.core.MapPos(pt.longitude, pt.latitude))
                                        val haloPtStyle = com.carto.styles.PointStyleBuilder().apply {
                                            color = com.carto.graphics.Color(0, 229, 255, 100)
                                            size = 32.0f
                                        }.buildStyle()
                                        val corePtStyle = com.carto.styles.PointStyleBuilder().apply {
                                            color = com.carto.graphics.Color(255, 214, 0, 255)
                                            size = 20.0f
                                        }.buildStyle()
                                        overlaySource.add(com.carto.vectorelements.Point(mapPos, haloPtStyle))
                                        overlaySource.add(com.carto.vectorelements.Point(mapPos, corePtStyle))
                                    }
                                }
                            }
                        }
                    }








                }

















                // Keep top layers persistently above all raster and GIS vector layers







                contourLayerState.value?.let { cLayer ->







                    try {







                        mapView.layers.remove(cLayer)







                        mapView.layers.add(cLayer)







                    } catch (_: Throwable) {}







                }







                surveyLayerState.value?.let { sLayer ->







                    try {







                        mapView.layers.remove(sLayer)







                        mapView.layers.add(sLayer)







                    } catch (_: Throwable) {}







                }







                overlayLayerState.value?.let { oLayer ->







                    try {







                        mapView.layers.remove(oLayer)







                        mapView.layers.add(oLayer)







                    } catch (_: Throwable) {}







                }







                sovereigntyLayerState.value?.let { sovLayer ->







                    try {







                        mapView.layers.remove(sovLayer)







                        mapView.layers.add(sovLayer)







                    } catch (_: Throwable) {}







                }







            } catch (_: Throwable) {}

            try {
                mapView.requestRender()
            } catch (_: Throwable) {}
        },

        modifier = modifier







    )







}































@Composable







fun VisibilityToggleIcon(







    icon: androidx.compose.ui.graphics.vector.ImageVector,







    isVisible: Boolean,







    onClick: () -> Unit







) {







    IconButton(







        onClick = onClick,







        modifier = Modifier.size(36.dp).background(if (isVisible) Color.White.copy(alpha = 0.2f) else Color.Transparent, CircleShape)







    ) {







        Icon(







            imageVector = icon,







            contentDescription = null,







            tint = if (isVisible) Color.White else Color.White.copy(alpha = 0.4f),







            modifier = Modifier.size(20.dp)







        )







    }







}















data class MapUiSettings(







    val showZoomControls: Boolean = true,







    val showRotationControls: Boolean = true,







    val showCompass: Boolean = true,







    val showSatelliteInfo: Boolean = true,







    val showZoomLevel: Boolean = true,







    val showMapCenter: Boolean = true,







    val showViewAngle: Boolean = true,







    val showViewLine: Boolean = false,







    val showMoveDirection: Boolean = true,







    val showMoveLine: Boolean = false,







    val showDataLabelsGlobal: Boolean = true,







    val showGisLabelsGlobal: Boolean = true,







    val showLabelsGlobal: Boolean = false,







    val showImagesGlobal: Boolean = true,







    val showPointsGlobal: Boolean = true,







    val showTracklogsGlobal: Boolean = true,







    val showLinesGlobal: Boolean = true,







    val showPolygonsGlobal: Boolean = true,







    val showIncidentsGlobal: Boolean = true,







    val showFloraFaunaGlobal: Boolean = true,







    val showNaturalImpactGlobal: Boolean = true,
    val showEditedDataGlobal: Boolean = true,















    // Image Settings







    val imageIconType: String = "camera",







    val imageIconSize: Int = 40,







    val imageColor: String = "#FFD32F2F",







    val showImageLabels: Boolean = true,







    val imageFontSize: Int = 14,















    // Point Settings







    val pointIconType: String = "tree",







    val pointIconSize: Int = 40,







    val pointColor: String = "#FF1976D2",







    val showPointLabels: Boolean = true,







    val pointFontSize: Int = 14,















    // Tracklog Settings







    val tracklogColor: String = "#FFFF3D00",







    val tracklogWidth: Float = 3f,







    val tracklogStyle: String = "solid",







    val showTracklogLabels: Boolean = true,







    val showTracklogValue: Boolean = true,







    val tracklogFontSize: Int = 14,















    // Line Settings







    val lineColor: String = "#FF9C27B0",







    val lineWidth: Float = 2f,







    val lineStyle: String = "solid",







    val showLineLabels: Boolean = true,







    val showLineValue: Boolean = true,







    val lineFontSize: Int = 14,















    // Polygon Settings







    val polygonBoundaryColor: String = "#FF1976D2",







    val polygonFillColor: String = "#334CAF50",







    val polygonWidth: Float = 2f,







    val polygonStyle: String = "solid",







    val showPolygonLabels: Boolean = true,







    val showPolygonValue: Boolean = true,







    val polygonFontSize: Int = 14,















    // Incident Settings







    val incidentColor: String = "#FFD32F2F",







    val incidentIconType: String = "notebook",







    val incidentIconSize: Int = 40,







    val showIncidentLabels: Boolean = true,







    val incidentFontSize: Int = 14,















    // Flora/Fauna Settings







    val floraFaunaColor: String = "#FF2E7D32",







    val floraFaunaIconType: String = "tree",







    val floraFaunaIconSize: Int = 40,







    val showFloraFaunaLabels: Boolean = true,







    val floraFaunaFontSize: Int = 14,















    // Natural Impact Settings







    val naturalImpactColor: String = "#FFFBC02D",







    val naturalImpactIconType: String = "alert",







    val naturalImpactIconSize: Int = 40,







    val showNaturalImpactLabels: Boolean = true,







    val naturalImpactFontSize: Int = 14,















    // Landmark Settings







    val landmarkColor: String = "#FFD84315",







    val landmarkIconType: String = "flag",







    val landmarkIconSize: Int = 30,







    val showLandmarkLabels: Boolean = true,







    val landmarkLabelSize: Int = 14,















    // System Measurement Units







    val distanceUnit: String = "Auto",







    val areaUnit: String = "Auto"







)















@OptIn(ExperimentalMaterial3Api::class)







@Composable







fun MapScreen(







    centerLat: Double,







    centerLon: Double,







    zoomLevel: Float,
    isMapVisible: Boolean = true,







    onMapChange: (Double, Double, Float) -> Unit,







    onUpdateMapBounds: (Double, Double, Double, Double) -> Unit = { _, _, _, _ -> },







    currentLocation: GpsPoint?,







    compassAzimuth: Float,







    satellitesCount: Int,







    satellitesVisible: Int = 0,







    satelliteDetails: List<com.baoverung.app.data.model.SatelliteInfo> = emptyList(),







    accelerometerValues: FloatArray = floatArrayOf(0f, 0f, 0f),







    gravityValues: FloatArray = floatArrayOf(0f, 0f, 0f),







    measurementMode: MeasurementMode,







    measurementPoints: List<GpsPoint>,







    targetNavPoint: GpsPoint?,







    gisLayers: List<GisLayerEntity>,







    gisFeaturesMap: Map<Long, List<GisFeature>>,







    mbtilesReaders: Map<Long, MBTilesReader> = emptyMap(),







    // Data for rendering on map







    waypoints: List<com.baoverung.app.data.local.entity.WaypointEntity> = emptyList(),







    trackLogs: List<TrackLogUiModel> = emptyList(),







    patrolLogs: List<com.baoverung.app.data.local.entity.PatrolLogEntity> = emptyList(),







    floraFaunaLogs: List<com.baoverung.app.data.local.entity.FloraFaunaLogEntity> = emptyList(),







    naturalImpactLogs: List<com.baoverung.app.data.local.entity.NaturalImpactLogEntity> = emptyList(),







    polygons: List<PolygonUiModel> = emptyList(),







    hiddenWaypointIds: Set<Long> = emptySet(),







    hiddenTrackLogIds: Set<Long> = emptySet(),







    hiddenPatrolLogIds: Set<Long> = emptySet(),







    hiddenFloraFaunaIds: Set<Long> = emptySet(),







    hiddenNaturalImpactIds: Set<Long> = emptySet(),







    hiddenPolygonIds: Set<Long> = emptySet(),







    isTrackingGpx: Boolean,







    trackedPoints: List<GpsPoint>,







    previewTrackPoints: List<GpsPoint> = emptyList(),







    onClearPreviewTrack: () -> Unit = {},







    selectedMapSource: String,







    onSelectMapSource: (String) -> Unit,







    onSetMeasurementMode: (MeasurementMode) -> Unit,







    onAddMeasurementPoint: (GpsPoint) -> Unit,







    onUndoMeasurementPoint: () -> Unit = {},







    onDeleteMeasurementPoint: (Int) -> Unit = {},







    onUpdateMeasurementPoint: (Int, GpsPoint) -> Unit = { _, _ -> },







    onNavigateToPoint: (GpsPoint) -> Unit = {},







    onClearMeasurement: () -> Unit,







    onToggleGpxTracking: () -> Unit,







    onOpenAddWaypoint: () -> Unit,







    onOpenPatrolForm: () -> Unit,







    onOpenFloraFaunaForm: () -> Unit = {},







    onOpenNaturalImpactForm: () -> Unit = {},







    onOpenDailyJournalForm: () -> Unit = {},







    onOpenGisLayers: () -> Unit,







    onCapturePhoto: () -> Unit = {},







    onSaveManualTrack: (String) -> Unit = {},







    onPreviewTrackLog: (TrackLogUiModel) -> Unit = {},







    onParseTrackPoints: (String) -> List<GpsPoint> = { emptyList() },







    onSetAllWaypointsVisible: (Boolean) -> Unit = {},







    onSetAllTrackLogsVisible: (Boolean) -> Unit = {},







    onSetAllPolygonsVisible: (Boolean) -> Unit = {},







    onSetAllGisLayersVisible: (Boolean) -> Unit = {},







    onDownloadArea: (points: List<GpsPoint>, minZoom: Int, maxZoom: Int, source: String) -> Unit = { _, _, _, _ -> },







    onCancelDownload: () -> Unit = {},







    onOpenCoordConverter: () -> Unit = {},







    importState: com.baoverung.app.ui.MainViewModel.ImportState = com.baoverung.app.ui.MainViewModel.ImportState(),







    userSession: com.baoverung.app.data.model.UserSession,







    provinceName: String = "Lâm Đồng",







    centralMeridian: Double = 107.75,







    zoneDegrees: Int = 3,







    activeCoordinateSystem: String = "VN2000",







    focusRequest: com.baoverung.app.ui.MapFocusEvent? = null,







    syncStatus: SyncStatus = SyncStatus.SYNCED,







    uiSettings: MapUiSettings = MapUiSettings(),
    gisStreamingProgress: com.baoverung.app.data.model.GisStreamingProgress? = null,
    onUpdateGisStreamingProgress: (com.baoverung.app.data.model.GisStreamingProgress?) -> Unit = {},
    onUpdatePolygonPoints: (Long, List<GpsPoint>) -> Unit = { _, _ -> },
    onUpdateTrackPoints: (Long, List<GpsPoint>) -> Unit = { _, _ -> },
    onSaveManualPolygonFromGis: (String, String, List<GpsPoint>) -> Unit = { _, _, _ -> },
    onSaveManualTrackFromGis: (String, List<GpsPoint>) -> Unit = { _, _ -> },
    onUpdateWaypointLocation: (Long, Double, Double) -> Unit = { _, _, _ -> },
    onMapExtractPdfGenerated: (java.io.File, com.baoverung.app.util.MapExtractData) -> Unit = { _, _ -> },
    onOpenMapSettings: () -> Unit = {},
    onToggleGisLayer: (GisLayerEntity) -> Unit = {},







    modifier: Modifier = Modifier







) {







    val activeSystemName = remember(activeCoordinateSystem) {







        CoordinateSystemConverter.SYSTEMS.find { it.id == activeCoordinateSystem }?.name ?: activeCoordinateSystem







    }















    val currentOnMapChange by rememberUpdatedState(onMapChange)







    val currentCenterLat by rememberUpdatedState(centerLat)







    val currentCenterLon by rememberUpdatedState(centerLon)







    val currentZoomLevel by rememberUpdatedState(zoomLevel)















    var mapRotation by remember { mutableFloatStateOf(0f) }







    var isSurveyMenuExpanded by remember { mutableStateOf(false) }







    var isNkMenuExpanded by remember { mutableStateOf(false) }







    var showCompassDialog by remember { mutableStateOf(false) }







    var showSatelliteTab by remember { mutableStateOf(false) }







    var cartoMapView by remember { mutableStateOf<com.carto.ui.MapView?>(null) }







    var cameraAnimEndTimeMillis by remember { mutableLongStateOf(0L) }







    







    var isCoordInfoExpanded by remember { mutableStateOf(true) }















    // Radar & Scanning Animation







    val infiniteTransition = rememberInfiniteTransition(label = "radar")







    val radarRadius by infiniteTransition.animateFloat(







        initialValue = 40f,







        targetValue = 120f,







        animationSpec = infiniteRepeatable(







            animation = tween(2000, easing = LinearEasing),







            repeatMode = RepeatMode.Restart







        ),







        label = "radius"







    )







    val radarAlpha by infiniteTransition.animateFloat(







        initialValue = 0.5f,







        targetValue = 0f,







        animationSpec = infiniteRepeatable(







            animation = tween(2000, easing = LinearEasing),







            repeatMode = RepeatMode.Restart







        ),







        label = "alpha"







    )







    val sweepAngleAnim by infiniteTransition.animateFloat(







        initialValue = 0f,







        targetValue = 360f,







        animationSpec = infiniteRepeatable(







            animation = tween(4000, easing = LinearEasing),







            repeatMode = RepeatMode.Restart







        ),







        label = "sweep"







    )















    // Handle incoming focus request with smooth camera fly-to animation







    LaunchedEffect(focusRequest?.timestamp) {







        focusRequest?.let { req ->







            cameraAnimEndTimeMillis = System.currentTimeMillis() + 650L







            cartoMapView?.let { mv ->







                try {







                    val proj = mv.options.baseProjection







                    mv.setFocusPos(proj.fromWgs84(com.carto.core.MapPos(req.lon, req.lat)), 0.6f)







                    mv.setZoom(req.zoom, 0.6f)







                } catch (_: Throwable) {}







            }







            onMapChange(req.lat, req.lon, req.zoom)







        }







    }















    var selectedFeature by remember { mutableStateOf<GisFeature?>(null) }







    var multiClickCandidates by remember { mutableStateOf<List<MapClickCandidate>?>(null) }







    var showMapSourceMenu by remember { mutableStateOf(false) }







    var hasCenteredOnFirstLocation by remember { mutableStateOf(false) }















    val currentGisFeaturesMap by rememberUpdatedState(gisFeaturesMap)
    val currentPolygons by rememberUpdatedState(polygons)
    val currentTrackLogs by rememberUpdatedState(trackLogs)
    val currentWaypoints by rememberUpdatedState(waypoints)
    val currentPatrolLogs by rememberUpdatedState(patrolLogs)
    val currentFloraFaunaLogs by rememberUpdatedState(floraFaunaLogs)
    val currentNaturalImpactLogs by rememberUpdatedState(naturalImpactLogs)















    var selectedWaypointForDetail by remember { mutableStateOf<com.baoverung.app.data.local.entity.WaypointEntity?>(null) }







    var selectedPatrolForDetail by remember { mutableStateOf<com.baoverung.app.data.local.entity.PatrolLogEntity?>(null) }







    var selectedTrackForDetail by remember { mutableStateOf<TrackLogUiModel?>(null) }







    var selectedPolygonForDetail by remember { mutableStateOf<PolygonUiModel?>(null) }







    var selectedFloraFaunaForDetail by remember { mutableStateOf<com.baoverung.app.data.local.entity.FloraFaunaLogEntity?>(null) }







    var selectedNaturalImpactForDetail by remember { mutableStateOf<com.baoverung.app.data.local.entity.NaturalImpactLogEntity?>(null) }







    







    var draggedPointIndex by remember { mutableStateOf(-1) }







    var selectedMeasurementPointIndex by remember { mutableStateOf(-1) }















    // Download Configuration State







    var showDownloadConfig by remember { mutableStateOf(false) }







    var downloadMinZoom by remember { mutableFloatStateOf(10f) }







    var downloadMaxZoom by remember { mutableFloatStateOf(15f) }







    var downloadSource by remember { mutableStateOf(selectedMapSource) }















    // Auto center map on initial location update







    LaunchedEffect(currentLocation) {







        if (currentLocation != null && !hasCenteredOnFirstLocation) {







            val newZoom = if (zoomLevel < 18f) 18f else zoomLevel







            cameraAnimEndTimeMillis = System.currentTimeMillis() + 650L







            cartoMapView?.let { mv ->







                try {







                    val proj = mv.options.baseProjection







                    mv.setFocusPos(proj.fromWgs84(com.carto.core.MapPos(currentLocation.longitude, currentLocation.latitude)), 0.6f)







                    mv.setZoom(newZoom, 0.6f)







                } catch (_: Throwable) {}







            }







            onMapChange(currentLocation.latitude, currentLocation.longitude, newZoom)







            hasCenteredOnFirstLocation = true







        }







    }























    // Synchronize map center with GPS if user taps my location







    val currLoc = currentLocation ?: GpsPoint(11.9404, 108.4378)







    val isReadOnly = userSession.permissions == "VIEW_ONLY" || userSession.isOfflineMode







    







    // Optimized pre-fetching for forestry use (Reduced for lighter performance)







    val context = LocalContext.current







    LaunchedEffect(centerLat, centerLon, zoomLevel, selectedMapSource) {







        kotlinx.coroutines.delay(500) // Longer delay to avoid pre-fetching while panning







        







        val z = zoomLevel.toInt().coerceIn(1, 23)







        val centerWorld = latLonToWorld(centerLat, centerLon, z.toFloat())







        val tx = floor(centerWorld.x / 256.0).toInt()







        val ty = floor(centerWorld.y / 256.0).toInt()







        







        val range = -2..2 // 5x5 grid is enough for smoothness without overloading RAM







        







        for (dx in range) {







            for (dy in range) {







                val fetchTx = tx + dx







                val fetchTy = ty + dy







                if (fetchTx < 0 || fetchTy < 0) continue







                







                val tileUrl = when {







                    selectedMapSource.contains("Satellite") -> "https://mt1.google.com/vt/lyrs=s&x=$fetchTx&y=$fetchTy&z=$z"







                    selectedMapSource.contains("Street") || selectedMapSource.contains("Đường") -> "https://mt1.google.com/vt/lyrs=m&x=$fetchTx&y=$fetchTy&z=$z"







                    selectedMapSource.contains("Terrain") -> "https://mt1.google.com/vt/lyrs=p&x=$fetchTx&y=$fetchTy&z=$z"







                    selectedMapSource.contains("Hybrid") -> "https://mt1.google.com/vt/lyrs=y&x=$fetchTx&y=$fetchTy&z=$z"







                    selectedMapSource.contains("Esri") -> "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/$z/$fetchTy/$fetchTx"







                    selectedMapSource.contains("OpenStreetMap") -> "https://tile.openstreetmap.org/$z/$fetchTx/$fetchTy.png"







                    else -> null







                } ?: continue















                val request = ImageRequest.Builder(context)







                    .data(tileUrl)







                    .addHeader("User-Agent", "Mozilla/5.0 (Android; BaoVeRungApp/1.0)")







                    .diskCachePolicy(coil.request.CachePolicy.ENABLED)







                    .memoryCachePolicy(coil.request.CachePolicy.ENABLED)







                    .precision(coil.size.Precision.INEXACT)







                    .build()







                coil.Coil.imageLoader(context).enqueue(request)







            }







        }







    }







    







    val reusablePath = remember { Path() }















    BoxWithConstraints(







        modifier = modifier







            .fillMaxSize()







            .testTag("map_screen_box")







    ) {







        val widthPx = with(LocalDensity.current) { this@BoxWithConstraints.maxWidth.toPx() }







        val heightPx = with(LocalDensity.current) { this@BoxWithConstraints.maxHeight.toPx() }







        var is3DMode by remember { mutableStateOf(false) }







        var showContourLines by remember { mutableStateOf(false) }







        var contourInterval by remember { mutableIntStateOf(50) }







        var showContourLabels by remember { mutableStateOf(true) }







        var contourOpacity by remember { mutableFloatStateOf(0.85f) }







        var showContourOptionsDialog by remember { mutableStateOf(false) }







        var show3DLandscapeViewer by remember { mutableStateOf(false) }















        // 1. Map Container (Always flat 2D/3D, no Globe clip)







        Box(







            modifier = Modifier







                .fillMaxSize()







                .background(MaterialTheme.colorScheme.surface)







        ) {















        // Optimized Viewport bounds for culling (Calculated once per map state change)







        val viewportBounds = remember(centerLat, centerLon, zoomLevel, widthPx, heightPx) {







            val cw = latLonToWorld(centerLat, centerLon, zoomLevel)







            val tl = worldToLatLon(cw.x - widthPx / 2.0, cw.y - heightPx / 2.0, zoomLevel)







            val br = worldToLatLon(cw.x + widthPx / 2.0, cw.y + heightPx / 2.0, zoomLevel)







            







            object {







                val vMinLat = min(tl.first, br.first) - abs(tl.first - br.first) * 0.1







                val vMaxLat = max(tl.first, br.first) + abs(tl.first - br.first) * 0.1







                val vMinLon = min(tl.second, br.second) - abs(br.second - tl.second) * 0.1







                val vMaxLon = max(tl.second, br.second) + abs(br.second - tl.second) * 0.1







                val cwX = cw.x







                val cwY = cw.y







                val minLat = min(tl.first, br.first)







                val maxLat = max(tl.first, br.first)







                val minLon = min(tl.second, br.second)







                val maxLon = max(tl.second, br.second)







            }







        }















        LaunchedEffect(viewportBounds) {







            onUpdateMapBounds(viewportBounds.minLat, viewportBounds.maxLat, viewportBounds.minLon, viewportBounds.maxLon)







        }















        fun intersectsViewport(minLat: Double, maxLat: Double, minLon: Double, maxLon: Double): Boolean {







            return !(maxLat < viewportBounds.vMinLat || minLat > viewportBounds.vMaxLat || maxLon < viewportBounds.vMinLon || minLon > viewportBounds.vMaxLon)







        }















        fun latLonToOffset(lat: Double, lon: Double, width: Float, height: Float): Offset {







            if (lat.isNaN() || lon.isNaN() || lat.isInfinite() || lon.isInfinite()) {







                return Offset(-10000f, -10000f)







            }







            val safeLat = lat.coerceIn(-85.05112878, 85.05112878)







            val safeLon = lon.coerceIn(-180.0, 180.0)







            val w = latLonToWorld(safeLat, safeLon, zoomLevel)







            val x = (w.x - viewportBounds.cwX + width / 2.0).toFloat()







            val y = (w.y - viewportBounds.cwY + height / 2.0).toFloat()







            if (x.isNaN() || y.isNaN() || x.isInfinite() || y.isInfinite()) {







                return Offset(-10000f, -10000f)







            }







            return Offset(x, y)







        }















        fun offsetToLatLon(offset: Offset, width: Float, height: Float): GpsPoint {







            val wx = offset.x.toDouble() - width / 2.0 + viewportBounds.cwX







            val wy = offset.y.toDouble() - height / 2.0 + viewportBounds.cwY







            val (lat, lon) = worldToLatLon(wx, wy, zoomLevel)







            return GpsPoint(latitude = lat, longitude = lon)







        }















        // 1. Online Map Tile Background Layer using Carto MapView







        Box(







            modifier = Modifier







                .fillMaxSize()







        ) {







            Carto3DMapView(







                selectedMapSource = selectedMapSource,







                centerLat = centerLat,







                centerLon = centerLon,







                zoomLevel = zoomLevel,
                isMapVisible = isMapVisible,
                gisLayers = gisLayers,







                gisFeaturesMap = currentGisFeaturesMap,







                waypoints = waypoints,







                trackLogs = trackLogs,







                patrolLogs = patrolLogs,







                floraFaunaLogs = floraFaunaLogs,







                naturalImpactLogs = naturalImpactLogs,







                polygons = polygons,







                hiddenWaypointIds = hiddenWaypointIds,







                hiddenTrackLogIds = hiddenTrackLogIds,







                hiddenPatrolLogIds = hiddenPatrolLogIds,







                hiddenFloraFaunaIds = hiddenFloraFaunaIds,







                hiddenNaturalImpactIds = hiddenNaturalImpactIds,







                hiddenPolygonIds = hiddenPolygonIds,







                currentLocation = currLoc,







                compassAzimuth = compassAzimuth,







                trackedPoints = trackedPoints,







                previewTrackPoints = previewTrackPoints,







                targetNavPoint = targetNavPoint,







                measurementPoints = measurementPoints,







                measurementMode = measurementMode,







                selectedMeasurementPointIndex = selectedMeasurementPointIndex,







                uiSettings = uiSettings,







                highlightFeature = selectedFeature ?: selectedWaypointForDetail?.let { wp ->
                    GisFeature(
                        id = "wp_${wp.id}",
                        layerId = -3L,
                        shapeType = GisShapeType.POINT,
                        points = listOf(GpsPoint(wp.latitude, wp.longitude)),
                        attributes = emptyMap(),
                        centroidLat = wp.latitude,
                        centroidLon = wp.longitude,
                        minLat = wp.latitude,
                        maxLat = wp.latitude,
                        minLon = wp.longitude,
                        maxLon = wp.longitude
                    )
                },
                is3DMode = is3DMode,







                showContourLines = showContourLines,







                contourInterval = contourInterval,







                showContourLabels = showContourLabels,







                contourOpacity = contourOpacity,







                cameraAnimEndTimeMillis = cameraAnimEndTimeMillis,







                onMapChange = { lat, lon, z, rot -> 







                    mapRotation = rot







                    currentOnMapChange(lat, lon, z)







                },







                onMapViewCreated = { mv ->







                    cartoMapView = mv







                    focusRequest?.let { req ->







                        try {







                            val proj = mv.options.baseProjection







                            mv.setFocusPos(proj.fromWgs84(com.carto.core.MapPos(req.lon, req.lat)), 0f)







                            mv.setZoom(req.zoom, 0f)







                        } catch (_: Throwable) {}







                    }







                },







                onMapClick = { clickLat, clickLon ->







                    val clickedPt = GpsPoint(latitude = clickLat, longitude = clickLon)















                    if (measurementMode != MeasurementMode.NONE) {







                        val nearIdx = measurementPoints.indexOfFirst { pt ->







                            val distM = com.baoverung.app.gis.GisAreaCalculator.calculateDistance(clickedPt.latitude, clickedPt.longitude, pt.latitude, pt.longitude)







                            distM < 15.0







                        }







                        







                        if (nearIdx != -1) {







                            selectedMeasurementPointIndex = if (selectedMeasurementPointIndex == nearIdx) -1 else nearIdx







                        } else {







                            onAddMeasurementPoint(clickedPt)







                            selectedMeasurementPointIndex = -1







                        }







                    } else {







                        val cosLat = kotlin.math.cos(Math.toRadians(clickedPt.latitude)).coerceAtLeast(0.01)
                        val metersPerPixel = 156543.03392 * cosLat / 2.0.pow(currentZoomLevel.toDouble())
                        val touchToleranceMeters = (metersPerPixel * 68.0).coerceIn(48.0, 2500.0)







                        val touchDegTolerance = touchToleranceMeters / (111320.0 * cosLat)















                        val candidates = mutableListOf<MapClickCandidate>()















                        // 1. Quét tìm các đối tượng GIS







                        for ((layerId, features) in currentGisFeaturesMap) {







                            val currentLayer = gisLayers.find { it.id == layerId }







                            if (currentLayer != null && !currentLayer.isVisible) continue







                            val layerName = currentLayer?.name ?: "Lớp GIS"







                            val fileName = currentLayer?.filePath?.substringAfterLast("/")?.substringAfterLast("\\") ?: ""







                            for (feat in features) {







                                if (feat.points.isEmpty()) continue







                                val pts = feat.points







                                val pad = touchDegTolerance







                                val fMinLat = if (feat.minLat != 0.0 && feat.minLat <= feat.maxLat) feat.minLat else pts.minOf { it.latitude }







                                val fMaxLat = if (feat.maxLat != 0.0 && feat.maxLat >= feat.minLat) feat.maxLat else pts.maxOf { it.latitude }







                                val fMinLon = if (feat.minLon != 0.0 && feat.minLon <= feat.maxLon) feat.minLon else pts.minOf { it.longitude }







                                val fMaxLon = if (feat.maxLon != 0.0 && feat.maxLon >= feat.minLon) feat.maxLon else pts.maxOf { it.longitude }















                                if (clickedPt.latitude < fMinLat - pad || clickedPt.latitude > fMaxLat + pad ||







                                    clickedPt.longitude < fMinLon - pad || clickedPt.longitude > fMaxLon + pad) continue















                                var isHit = false







                                when (feat.shapeType) {







                                    GisShapeType.POINT -> {







                                        val p = pts[0]







                                        val dMeters = com.baoverung.app.gis.GisAreaCalculator.calculateDistance(clickedPt.latitude, clickedPt.longitude, p.latitude, p.longitude)







                                        if (dMeters <= touchToleranceMeters) {







                                            isHit = true







                                        }







                                    }







                                    GisShapeType.LINE -> {







                                        for (i in 0 until pts.size - 1) {







                                            val distM = com.baoverung.app.util.GeometryUtils.distToSegmentMetersDouble(







                                                clickedPt.latitude, clickedPt.longitude,







                                                pts[i].latitude, pts[i].longitude,







                                                pts[i+1].latitude, pts[i+1].longitude







                                            )







                                            if (distM <= touchToleranceMeters) {







                                                isHit = true







                                                break







                                            }







                                        }







                                    }







                                    GisShapeType.POLYGON -> {







                                        if (com.baoverung.app.util.GeometryUtils.isPointInPolygonDouble(clickedPt.latitude, clickedPt.longitude, pts)) {







                                            isHit = true







                                        } else {







                                            val segCount = pts.size







                                            for (i in 0 until segCount) {







                                                val p1 = pts[i]







                                                val p2 = pts[(i + 1) % segCount]







                                                val distM = com.baoverung.app.util.GeometryUtils.distToSegmentMetersDouble(







                                                    clickedPt.latitude, clickedPt.longitude,







                                                    p1.latitude, p1.longitude,







                                                    p2.latitude, p2.longitude







                                                )







                                                if (distM <= touchToleranceMeters) {







                                                    isHit = true







                                                    break







                                                }







                                            }







                                        }







                                    }







                                }







                                if (isHit) {







                                    candidates.add(MapClickCandidate.Gis(feat, layerName, fileName))







                                    if (candidates.count { it is MapClickCandidate.Gis } >= 12) break







                                }







                            }







                        }















                        // 2. Quét tìm các Waypoint khảo sát







                        for (wp in currentWaypoints) {







                            if (hiddenWaypointIds.contains(wp.id)) continue







                            val dMeters = com.baoverung.app.gis.GisAreaCalculator.calculateDistance(clickedPt.latitude, clickedPt.longitude, wp.latitude, wp.longitude)







                            if (dMeters <= touchToleranceMeters) {







                                candidates.add(MapClickCandidate.Waypoint(wp))







                            }







                        }















                        // 3. Quét tìm các Patrol Log tuần tra







                        for (pl in currentPatrolLogs) {







                            if (hiddenPatrolLogIds.contains(pl.id)) continue







                            val dMeters = com.baoverung.app.gis.GisAreaCalculator.calculateDistance(clickedPt.latitude, clickedPt.longitude, pl.latitude, pl.longitude)







                            if (dMeters <= touchToleranceMeters) {







                                candidates.add(MapClickCandidate.Patrol(pl))







                            }







                        }















                        // 4. Quét tìm các Tuyến đường Tracklog







                        for (trk in currentTrackLogs) {







                            if (hiddenTrackLogIds.contains(trk.id)) continue







                            val pts = trk.fullPoints







                            if (pts.size < 2) continue







                            for (i in 0 until pts.size - 1) {







                                val distM = com.baoverung.app.util.GeometryUtils.distToSegmentMetersDouble(







                                    clickedPt.latitude, clickedPt.longitude,







                                    pts[i].latitude, pts[i].longitude,







                                    pts[i+1].latitude, pts[i+1].longitude







                                )







                                if (distM <= touchToleranceMeters) {







                                    candidates.add(MapClickCandidate.Track(trk))







                                    break







                                }







                            }







                        }















                        // 5. Quét tìm các Vùng Polygon







                        for (poly in currentPolygons) {







                            if (hiddenPolygonIds.contains(poly.id)) continue







                            if (poly.points.size < 3) continue







                            var hitPoly = com.baoverung.app.util.GeometryUtils.isPointInPolygonDouble(clickedPt.latitude, clickedPt.longitude, poly.points)







                            if (!hitPoly) {







                                val pts = poly.points







                                val segCount = pts.size







                                for (i in 0 until segCount) {







                                    val p1 = pts[i]







                                    val p2 = pts[(i + 1) % segCount]







                                    val distM = com.baoverung.app.util.GeometryUtils.distToSegmentMetersDouble(







                                        clickedPt.latitude, clickedPt.longitude,







                                        p1.latitude, p1.longitude,







                                        p2.latitude, p2.longitude







                                    )







                                    if (distM <= touchToleranceMeters) {







                                        hitPoly = true







                                        break







                                    }







                                }







                            }







                            if (hitPoly) {







                                candidates.add(MapClickCandidate.Polygon(poly))







                            }







                        }















                        // 6. Quét tìm các điểm Động thực vật







                        for (ff in currentFloraFaunaLogs) {







                            if (hiddenFloraFaunaIds.contains(ff.id)) continue







                            val dMeters = com.baoverung.app.gis.GisAreaCalculator.calculateDistance(clickedPt.latitude, clickedPt.longitude, ff.latitude, ff.longitude)







                            if (dMeters <= touchToleranceMeters) {







                                candidates.add(MapClickCandidate.FloraFauna(ff))







                            }







                        }















                        // 7. Quét tìm các điểm Tác động tự nhiên







                        for (ni in currentNaturalImpactLogs) {







                            if (hiddenNaturalImpactIds.contains(ni.id)) continue







                            val dMeters = com.baoverung.app.gis.GisAreaCalculator.calculateDistance(clickedPt.latitude, clickedPt.longitude, ni.latitude, ni.longitude)







                            if (dMeters <= touchToleranceMeters) {







                                candidates.add(MapClickCandidate.NaturalImpact(ni))







                            }







                        }















                        // Sắp xếp ưu tiên ứng viên chạm (Điểm -> Tuyến đường -> Vùng diện tích nhỏ -> Vùng lớn)



                        val sortedCandidates = candidates.sortedWith(



                            compareBy(



                                { candidate ->



                                    when (candidate) {



                                        is MapClickCandidate.Waypoint, is MapClickCandidate.Patrol, is MapClickCandidate.FloraFauna, is MapClickCandidate.NaturalImpact -> 1



                                        is MapClickCandidate.Gis -> if (candidate.feature.shapeType == GisShapeType.POINT) 1 else if (candidate.feature.shapeType == GisShapeType.LINE) 2 else 3



                                        is MapClickCandidate.Track -> 2



                                        is MapClickCandidate.Polygon -> 3



                                    }



                                },



                                { candidate ->



                                    when (candidate) {



                                        is MapClickCandidate.Gis -> if (candidate.feature.shapeType == GisShapeType.POLYGON) com.baoverung.app.gis.GisAreaCalculator.calculatePolygonArea(candidate.feature.points) else 0.0



                                        is MapClickCandidate.Polygon -> candidate.poly.areaSquareMeters



                                        else -> 0.0



                                    }



                                }



                            )



                        )







                        if (sortedCandidates.isEmpty()) {
                            selectedFeature = null
                            selectedWaypointForDetail = null
                            selectedPatrolForDetail = null
                            selectedFloraFaunaForDetail = null
                            selectedNaturalImpactForDetail = null
                        } else if (sortedCandidates.size == 1) {



                            when (val c = sortedCandidates.first()) {



                                is MapClickCandidate.Gis -> selectedFeature = c.feature



                                is MapClickCandidate.Waypoint -> selectedWaypointForDetail = c.entity



                                is MapClickCandidate.Patrol -> selectedPatrolForDetail = c.entity



                                is MapClickCandidate.Track -> {
                                    val trk = c.trk
                                    val trkPts = if (trk.fullPoints.isNotEmpty()) trk.fullPoints else trk.sampledPoints
                                    val attrs = LinkedHashMap<String, String>()
                                    attrs["Tên đường / Tracklog"] = trk.title
                                    attrs["Phân loại"] = trk.category
                                    attrs["Chiều dài"] = com.baoverung.app.gis.GisAreaCalculator.formatDistance(trk.totalDistanceMeters, uiSettings.distanceUnit)
                                    val df = java.text.SimpleDateFormat("dd/MM/yyyy HH:mm:ss", java.util.Locale.getDefault())
                                    if (trk.startTimeUtc > 0L) attrs["Thời gian"] = df.format(java.util.Date(trk.startTimeUtc))
                                    attrs["Số điểm tọa độ"] = "${trkPts.size} điểm"
                                    val midPt = if (trkPts.isNotEmpty()) trkPts[trkPts.size / 2] else GpsPoint(0.0, 0.0)
                                    selectedFeature = GisFeature(
                                        id = "track_${trk.id}",
                                        layerId = -2L,
                                        shapeType = GisShapeType.LINE,
                                        points = trkPts,
                                        attributes = attrs,
                                        centroidLat = midPt.latitude,
                                        centroidLon = midPt.longitude,
                                        minLat = trk.minLat,
                                        maxLat = trk.maxLat,
                                        minLon = trk.minLon,
                                        maxLon = trk.maxLon
                                    )
                                }



                                is MapClickCandidate.Polygon -> {
                                    val poly = c.poly
                                    val attrs = LinkedHashMap<String, String>()
                                    attrs["Tên vùng"] = poly.title.substringBefore(" (").trim()
                                    attrs["Diện tích"] = com.baoverung.app.gis.GisAreaCalculator.formatArea(poly.areaSquareMeters, uiSettings.areaUnit)
                                    if (poly.compartment.isNotEmpty()) attrs["Tiểu khu (TK)"] = poly.compartment
                                    if (poly.subCompartment.isNotEmpty()) attrs["Khoảnh (K)"] = poly.subCompartment
                                    if (poly.plot.isNotEmpty()) attrs["Lô (L)"] = poly.plot
                                    if (poly.forestOwner.isNotEmpty()) attrs["Chủ rừng"] = poly.forestOwner
                                    selectedFeature = GisFeature(
                                        id = "poly_${poly.id}",
                                        layerId = -1L,
                                        shapeType = GisShapeType.POLYGON,
                                        points = poly.points,
                                        attributes = attrs,
                                        centroidLat = poly.centroidLat,
                                        centroidLon = poly.centroidLon,
                                        minLat = poly.minLat,
                                        maxLat = poly.maxLat,
                                        minLon = poly.minLon,
                                        maxLon = poly.maxLon
                                    )
                                }



                                is MapClickCandidate.FloraFauna -> selectedFloraFaunaForDetail = c.entity



                                is MapClickCandidate.NaturalImpact -> selectedNaturalImpactForDetail = c.entity



                            }



                        } else {



                            // Có nhiều đối tượng tại vị trí click -> Hiển thị danh sách lựa chọn đã sắp xếp ưu tiên



                            multiClickCandidates = sortedCandidates



                        }







                    }







                },







                modifier = Modifier.fillMaxSize()







            )















                // 1c. Contour Lines Layer (Đường đồng mức) (Removed since Contour Lines are now handled natively by Carto3DMapView)







        }















        // Center Crosshair for Forestry Mapping







        if (uiSettings.showMapCenter) {







            Canvas(modifier = Modifier.fillMaxSize()) {







                val center = Offset(size.width / 2f, size.height / 2f)







                val crossSize = 30f







                drawLine(Color.White, Offset(center.x - crossSize, center.y), Offset(center.x + crossSize, center.y), strokeWidth = 4f)







                drawLine(Color.White, Offset(center.x, center.y - crossSize), Offset(center.x, center.y + crossSize), strokeWidth = 4f)







                drawLine(Color.Black, Offset(center.x - crossSize, center.y), Offset(center.x + crossSize, center.y), strokeWidth = 1.5f)







                drawLine(Color.Black, Offset(center.x, center.y - crossSize), Offset(center.x, center.y + crossSize), strokeWidth = 1.5f)







            }







        }















        // Forestry Info Overlay







        val currentSystem = remember(activeCoordinateSystem, centralMeridian, zoneDegrees, provinceName) {







            CoordinateSystemConverter.getActiveSystem(activeCoordinateSystem, centralMeridian, zoneDegrees, provinceName)







        }







        val (cX, cY) = CoordinateSystemConverter.fromWgs84(currLoc.latitude, currLoc.longitude, currentSystem)







        val (tX, tY) = CoordinateSystemConverter.fromWgs84(centerLat, centerLon, currentSystem)















        Column(







            modifier = Modifier







                .align(Alignment.BottomStart)







                .padding(12.dp),







            verticalArrangement = Arrangement.spacedBy(4.dp)







        ) {







            Surface(







                modifier = Modifier.width(IntrinsicSize.Max),







                color = Color.Black.copy(alpha = 0.65f),







                shape = RoundedCornerShape(12.dp),







                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),







                shadowElevation = 6.dp







            ) {







                Column(







                    modifier = Modifier







                        .width(IntrinsicSize.Max)







                        .padding(8.dp),







                    verticalArrangement = Arrangement.spacedBy(1.dp)







                ) {







                    Row(







                        modifier = Modifier.wrapContentWidth(),







                        verticalAlignment = Alignment.CenterVertically,







                        horizontalArrangement = Arrangement.spacedBy(8.dp)







                    ) {







                        Text(







                            text = currentSystem.name, 







                            color = Color(0xFF81D4FA), 







                            fontSize = 11.sp, 







                            fontWeight = FontWeight.Black,







                            maxLines = 1,







                            softWrap = false







                        )







                        IconButton(onClick = { isCoordInfoExpanded = !isCoordInfoExpanded }, modifier = Modifier.size(24.dp)) {







                            Icon(







                                if (isCoordInfoExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,







                                contentDescription = "Thu gọn/Mở rộng",







                                tint = Color.White







                            )







                        }







                    }







                    







                    if (isCoordInfoExpanded) {







                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), thickness = 0.5.dp, color = Color.White.copy(alpha = 0.3f))















                        // User Coordinates







                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {







                            Text("X: ${String.format("%.1f", cX)}", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black)







                            Text("Y: ${String.format("%.1f", cY)}", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black)







                        }







                        Text("Vị trí WGS84: ${String.format("%.6f", currLoc.latitude)}, ${String.format("%.6f", currLoc.longitude)}", color = Color(0xFF81D4FA), fontSize = 10.sp, fontWeight = FontWeight.Bold)















                        // Map Center Coordinates







                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {







                            Text("Tâm X: ${String.format("%.1f", tX)}", color = Color.LightGray, fontSize = 11.sp, fontWeight = FontWeight.Bold)







                            Text("Y: ${String.format("%.1f", tY)}", color = Color.LightGray, fontSize = 11.sp, fontWeight = FontWeight.Bold)







                        }















                        Spacer(modifier = Modifier.height(2.dp))















                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {







                            Surface(







                                color = if (currLoc.accuracy <= 10f) Color(0xFF2E7D32) else Color(0xFFC62828),







                                shape = RoundedCornerShape(4.dp)







                            ) {







                                Text("±${String.format("%.1f", currLoc.accuracy)}m", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp))







                            }







                            Text("Cao: ${String.format("%.1f", currLoc.altitude)}m", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium)







                            if (uiSettings.showZoomLevel) {







                                Text("Zoom: ${String.format("%.1f", zoomLevel)}", color = Color(0xFF81D4FA), fontSize = 10.sp, fontWeight = FontWeight.Bold)







                            }







                        }







                    }







                }







            }







        }















        // Top Status Bar







        if (uiSettings.showSatelliteInfo) {







            SatelliteStatusBar(







                currentLocation = currentLocation,







                satVisible = satellitesVisible,







                provinceName = provinceName,







                centralMeridian = centralMeridian,







                zoneDegrees = zoneDegrees,







                activeCoordinateSystem = activeCoordinateSystem,







                syncStatus = syncStatus,







                modifier = Modifier







                    .align(Alignment.TopStart)







                    .padding(top = 10.dp, start = 8.dp)







            )







        }























        // Top Right Horizontal Toolbar (Lớp nền / ảnh vệ tinh, Quản lý lớp, Chuyển tọa độ)







        val basemapToolIcon = remember { createMapToolbarIconBitmap("basemap", false, 88).asImageBitmap() }







        val gisLayersToolIcon = remember { createMapToolbarIconBitmap("gis_layers", false, 88).asImageBitmap() }







        val coordConverterToolIcon = remember { createMapToolbarIconBitmap("coord_converter", false, 88).asImageBitmap() }







        val contourToolIcon = remember(showContourLines) { createMapToolbarIconBitmap("contour", showContourLines, 88).asImageBitmap() }







        val compassToolIcon = remember { createMapToolbarIconBitmap("compass", false, 88).asImageBitmap() }
        val settingsToolIcon = remember { createMapToolbarIconBitmap("settings", false, 88).asImageBitmap() }







        val northToolIcon = remember { createMapToolbarIconBitmap("north", false, 88).asImageBitmap() }







        val myLocationToolIcon = remember { createMapToolbarIconBitmap("my_location", false, 88).asImageBitmap() }















        Card(







            modifier = Modifier







                .align(Alignment.TopEnd)







                .padding(top = 10.dp, end = 8.dp),







            shape = RoundedCornerShape(12.dp),







            colors = CardDefaults.cardColors(containerColor = Color.Transparent),







            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)







        ) {







            Row(







                modifier = Modifier.padding(2.dp),







                verticalAlignment = Alignment.CenterVertically







            ) {







                Box {







                    IconButton(onClick = { showMapSourceMenu = true }, modifier = Modifier.size(40.dp)) {







                        androidx.compose.foundation.Image(







                            bitmap = basemapToolIcon,







                            contentDescription = "Lớp nền",







                            modifier = Modifier.size(34.dp)







                        )







                    }







                    DropdownMenu(expanded = showMapSourceMenu, onDismissRequest = { showMapSourceMenu = false }) {







                        listOf("Google Satellite", "Google Street Map", "Google Hybrid", "OpenStreetMap", "Esri World Imagery").forEach { src ->







                            DropdownMenuItem(text = { Text(src, fontSize = 12.sp) }, onClick = { onSelectMapSource(src); showMapSourceMenu = false })







                        }







                    }







                }















                IconButton(onClick = onOpenGisLayers, modifier = Modifier.size(40.dp)) {







                    androidx.compose.foundation.Image(







                        bitmap = gisLayersToolIcon,







                        contentDescription = "Quản lý lớp",







                        modifier = Modifier.size(34.dp)







                    )







                }















                IconButton(onClick = onOpenCoordConverter, modifier = Modifier.size(40.dp)) {







                    androidx.compose.foundation.Image(







                        bitmap = coordConverterToolIcon,







                        contentDescription = "Chuyển tọa độ",







                        modifier = Modifier.size(34.dp)







                    )







                }

                IconButton(
                    onClick = onOpenMapSettings,
                    modifier = Modifier.size(40.dp)
                ) {
                    androidx.compose.foundation.Image(
                        bitmap = settingsToolIcon,
                        contentDescription = "Cài đặt bản đồ và hệ thống",
                        modifier = Modifier.size(34.dp)
                    )
                }







            }







        }















        // Status Bar for Track Preview







        if (previewTrackPoints.isNotEmpty()) {







            val dist = GisAreaCalculator.calculatePathLength(previewTrackPoints)







            Surface(







                modifier = Modifier







                    .align(Alignment.TopStart)







                    .padding(top = 50.dp, start = 12.dp, end = 12.dp)







                    .fillMaxWidth(0.72f),







                shape = RoundedCornerShape(12.dp),







                color = Color.Black.copy(alpha = 0.65f),







                tonalElevation = 6.dp







            ) {







                Row(







                    modifier = Modifier.padding(12.dp),







                    verticalAlignment = Alignment.CenterVertically,







                    horizontalArrangement = Arrangement.SpaceBetween







                ) {







                    Column {







                        Text("XEM TRƯỚC TRACKLOG", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF81D4FA))







                        Text("Chiều dài: ${GisAreaCalculator.formatDistance(dist, uiSettings.distanceUnit)} | Điểm: ${previewTrackPoints.size}", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color.White)







                    }







                    IconButton(onClick = onClearPreviewTrack) {







                        Icon(Icons.Default.Close, contentDescription = "Đóng xem trước", tint = Color.White)







                    }







                }







            }







        }















        // Navigation Vector Banner







        if (targetNavPoint != null && previewTrackPoints.isEmpty()) {







            val dist = GisAreaCalculator.calculateDistance(currLoc.latitude, currLoc.longitude, targetNavPoint.latitude, targetNavPoint.longitude)







            val bearing = GisAreaCalculator.calculateBearing(currLoc.latitude, currLoc.longitude, targetNavPoint.latitude, targetNavPoint.longitude)















            Surface(







                modifier = Modifier







                    .align(Alignment.TopStart)







                    .padding(top = 50.dp, start = 12.dp, end = 12.dp)







                    .fillMaxWidth(0.72f),







                shape = RoundedCornerShape(12.dp),







                color = Color.Black.copy(alpha = 0.65f),







                tonalElevation = 6.dp







            ) {







                Row(







                    modifier = Modifier.padding(12.dp),







                    verticalAlignment = Alignment.CenterVertically,







                    horizontalArrangement = Arrangement.SpaceBetween







                ) {







                    Column(modifier = Modifier.weight(1f)) {







                        Text("DẪN ĐƯỜNG TỚI MỤC TIÊU", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF81D4FA))







                        Text("Khoảng cách: ${GisAreaCalculator.formatDistance(dist, uiSettings.distanceUnit)}", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color.White)







                        val dirText = GisAreaCalculator.get8WindDirectionVietnamese(bearing)







                        Text("Hướng: $dirText (${String.format(java.util.Locale.US, "%.1f°", bearing)})", fontSize = 12.sp, color = Color.LightGray)







                    }







                    IconButton(onClick = { onSetMeasurementMode(MeasurementMode.NONE) }) {







                        Icon(Icons.Default.Close, contentDescription = "Thoát dẫn đường", tint = Color.White)







                    }







                }







            }







        }















        // Measurement Result Banner







        if (measurementMode != MeasurementMode.NONE && measurementMode != MeasurementMode.NAVIGATION) {







            val dist = GisAreaCalculator.calculatePathLength(measurementPoints)







            val isCurrentArea = measurementMode == MeasurementMode.AREA || measurementMode == MeasurementMode.GPX_AREA







            val areaM2 = if (isCurrentArea) GisAreaCalculator.calculatePolygonArea(measurementPoints) else 0.0















            Surface(







                modifier = Modifier







                    .align(Alignment.TopStart)







                    .padding(top = 10.dp, start = 8.dp, end = 8.dp)







                    .fillMaxWidth(0.92f),







                shape = RoundedCornerShape(20.dp),







                color = Color.Black.copy(alpha = 0.75f),







                tonalElevation = 12.dp,







                border = BorderStroke(2.dp, Color(0xFF81D4FA))







            ) {







                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {







                    Row(







                        modifier = Modifier.fillMaxWidth(),







                        verticalAlignment = Alignment.CenterVertically,







                        horizontalArrangement = Arrangement.SpaceBetween







                    ) {







                        Column(modifier = Modifier.weight(1f).padding(end = 4.dp)) {







                            Text(







                                text = if (!isCurrentArea) "ĐO KHOẢNG CÁCH THỰC ĐỊA" else "ĐO DIỆN TÍCH RỪNG",







                                fontWeight = FontWeight.Black,







                                fontSize = 11.sp,







                                color = Color(0xFF81D4FA),







                                letterSpacing = 0.5.sp







                            )







                            if (!isCurrentArea) {







                                Text(GisAreaCalculator.formatDistance(dist, uiSettings.distanceUnit), fontWeight = FontWeight.Black, fontSize = 22.sp, color = Color.White)







                            } else {







                                val areaFormatted = GisAreaCalculator.formatArea(areaM2, uiSettings.areaUnit)







                                val perimM = GisAreaCalculator.calculatePolygonPerimeter(measurementPoints)







                                Text(areaFormatted, fontWeight = FontWeight.Black, fontSize = 22.sp, color = Color(0xFF66BB6A))







                                Text(







                                    "Chu vi: ${GisAreaCalculator.formatDistance(perimM, uiSettings.distanceUnit)}",







                                    fontSize = 11.sp,







                                    color = Color.LightGray,







                                    maxLines = 1







                                )







                            }







                        }







                        







                        Row(







                            verticalAlignment = Alignment.CenterVertically,







                            horizontalArrangement = Arrangement.spacedBy(2.dp)







                        ) {







                            IconButton(onClick = { onAddMeasurementPoint(GpsPoint(latitude = centerLat, longitude = centerLon)) }, modifier = Modifier.size(34.dp)) {







                                Icon(Icons.Default.AddLocationAlt, "Thêm điểm tại tâm ngắm", tint = Color(0xFF66BB6A))







                            }







                            val canSaveMeasurement = if (isCurrentArea) measurementPoints.size >= 3 else measurementPoints.size >= 2







                            if (canSaveMeasurement) {







                                IconButton(onClick = { onSaveManualTrack("") }, modifier = Modifier.size(34.dp)) {







                                    Icon(Icons.Default.Save, null, tint = Color(0xFF81D4FA))







                                }







                            }







                            if (selectedMeasurementPointIndex != -1) {







                                IconButton(onClick = { 







                                    onDeleteMeasurementPoint(selectedMeasurementPointIndex)







                                    selectedMeasurementPointIndex = -1







                                }, modifier = Modifier.size(34.dp)) {







                                    Icon(Icons.Default.RemoveCircle, null, tint = Color(0xFFEF5350))







                                }







                            }







                            IconButton(onClick = onUndoMeasurementPoint, modifier = Modifier.size(34.dp)) {







                                Icon(Icons.Default.Undo, null, tint = Color(0xFF81D4FA))







                            }







                            IconButton(onClick = onClearMeasurement, modifier = Modifier.size(34.dp)) {







                                Icon(Icons.Default.Delete, null, tint = Color(0xFFEF5350))







                            }







                        }







                    }







                    







                    Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {







                        val isGpx = measurementMode == MeasurementMode.GPX_DISTANCE || measurementMode == MeasurementMode.GPX_AREA







                        Button(







                            onClick = { if (isCurrentArea) onSetMeasurementMode(MeasurementMode.AREA) else onSetMeasurementMode(MeasurementMode.DISTANCE) },







                            modifier = Modifier.weight(1f).height(36.dp),







                            shape = RoundedCornerShape(8.dp),







                            colors = ButtonDefaults.buttonColors(







                                containerColor = if(!isGpx) Color(0xFF81D4FA) else Color.DarkGray,







                                contentColor = if(!isGpx) Color.Black else Color.White







                            )







                        ) {







                            Text("VẼ TAY", fontSize = 10.sp, fontWeight = FontWeight.Bold)







                        }







                        Button(







                            onClick = { if (isCurrentArea) onSetMeasurementMode(MeasurementMode.GPX_AREA) else onSetMeasurementMode(MeasurementMode.GPX_DISTANCE) },







                            modifier = Modifier.weight(1f).height(36.dp),







                            shape = RoundedCornerShape(8.dp),







                            colors = ButtonDefaults.buttonColors(







                                containerColor = if(isGpx) Color(0xFF81D4FA) else Color.DarkGray,







                                contentColor = if(isGpx) Color.Black else Color.White







                            )







                        ) {







                            Text("TỰ ĐỘNG", fontSize = 10.sp, fontWeight = FontWeight.Bold)







                        }







                    }















                    if (measurementMode == MeasurementMode.MAP_DOWNLOAD) {







                        HorizontalDivider(modifier = Modifier.width(20.dp).padding(vertical = 4.dp), color = Color.White.copy(alpha = 0.3f))







                        Row(







                            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),







                            horizontalArrangement = Arrangement.spacedBy(4.dp)







                        ) {







                            Button(







                                onClick = { if (measurementPoints.size >= 3) showDownloadConfig = true },







                                modifier = Modifier.weight(1f).height(36.dp),







                                shape = RoundedCornerShape(8.dp),







                                enabled = measurementPoints.size >= 3







                            ) {







                                Text("TẢI VỀ", fontSize = 10.sp, fontWeight = FontWeight.Bold)







                            }







                            IconButton(onClick = onUndoMeasurementPoint, modifier = Modifier.size(36.dp)) {







                                Icon(Icons.Default.Undo, null, modifier = Modifier.size(18.dp), tint = Color.White)







                            }







                            IconButton(onClick = {







                                onSetMeasurementMode(MeasurementMode.NONE)







                                onClearMeasurement()







                            }, modifier = Modifier.size(36.dp)) {







                                Icon(Icons.Default.Close, null, modifier = Modifier.size(18.dp), tint = Color(0xFFEF5350))







                            }







                        }







                    }







                }







            }







        }















        // Right Vertical Toolbar (Zoom +, Zoom -, Compass, North, MyLocation)







        if (uiSettings.showZoomControls || uiSettings.showRotationControls) {







            Card(







                modifier = Modifier







                    .align(Alignment.TopEnd)







                    .padding(top = 58.dp, end = 8.dp),







                shape = RoundedCornerShape(12.dp),







                colors = CardDefaults.cardColors(containerColor = Color.Transparent),







                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)







            ) {







                Column(modifier = Modifier.padding(2.dp), horizontalAlignment = Alignment.CenterHorizontally) {







                    if (uiSettings.showZoomControls) {







                        IconButton(onClick = {







                            val nextZ = (zoomLevel + 1.0f).coerceAtMost(25f)







                            cameraAnimEndTimeMillis = System.currentTimeMillis() + 350L







                            cartoMapView?.setZoom(nextZ, 0.3f)







                            onMapChange(centerLat, centerLon, nextZ)







                        }, modifier = Modifier.size(40.dp)) {







                            Icon(Icons.Default.Add, "Phóng to", tint = Color.White)







                        }







                        IconButton(onClick = {







                            val nextZ = (zoomLevel - 1.0f).coerceAtLeast(1f)







                            cameraAnimEndTimeMillis = System.currentTimeMillis() + 350L







                            cartoMapView?.setZoom(nextZ, 0.3f)







                            onMapChange(centerLat, centerLon, nextZ)







                        }, modifier = Modifier.size(40.dp)) {







                            Icon(Icons.Default.Remove, "Thu nhỏ", tint = Color.White)







                        }







                    }















                    if (uiSettings.showZoomControls && uiSettings.showRotationControls) {







                        HorizontalDivider(modifier = Modifier.width(24.dp).align(Alignment.CenterHorizontally), color = Color.White.copy(alpha = 0.3f))







                    }















                    if (uiSettings.showRotationControls) {







                        IconButton(onClick = {







                            is3DMode = !is3DMode







                            if (is3DMode) {







                                com.baoverung.app.gis.NativeGdalParser.initCarto3D(context)







                            }







                        }, modifier = Modifier.size(40.dp)) {







                            Surface(







                                shape = CircleShape,







                                color = if (is3DMode) Color(0xFF4ADE80) else Color.Transparent







                            ) {







                                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {







                                    Text(







                                        "3D",







                                        fontSize = 12.sp,







                                        fontWeight = FontWeight.ExtraBold,







                                        color = if (is3DMode) Color.Black else Color.White







                                    )







                                }







                            }







                        }















                        if (is3DMode) {







                            IconButton(onClick = {







                                show3DLandscapeViewer = true







                            }, modifier = Modifier.size(40.dp)) {







                                Surface(







                                    shape = CircleShape,







                                    color = Color(0xCC1E293B)







                                ) {







                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {







                                        Text("🏔️", fontSize = 16.sp)







                                    }







                                }







                            }







                        }















                        // Contour lines button







                        IconButton(onClick = {







                            if (!showContourLines) {







                                showContourLines = true







                            }







                            showContourOptionsDialog = true







                        }, modifier = Modifier.size(40.dp)) {







                            androidx.compose.foundation.Image(







                                bitmap = contourToolIcon,







                                contentDescription = "Đồng mức",







                                modifier = Modifier.size(34.dp)







                            )







                        }







                        }















                        HorizontalDivider(modifier = Modifier.width(24.dp).align(Alignment.CenterHorizontally), color = Color.White.copy(alpha = 0.3f))















                        IconButton(onClick = {







                            showCompassDialog = true







                            showSatelliteTab = false







                        }, modifier = Modifier.size(40.dp)) {







                            androidx.compose.foundation.Image(







                                bitmap = compassToolIcon,







                                contentDescription = "La bàn",







                                modifier = Modifier.size(34.dp).rotate(-mapRotation)







                            )







                        }















                        HorizontalDivider(modifier = Modifier.width(24.dp).align(Alignment.CenterHorizontally), color = Color.White.copy(alpha = 0.3f))















                        IconButton(onClick = { 







                            mapRotation = 0f







                            cartoMapView?.setMapRotation(0f, 0.3f)







                        }, modifier = Modifier.size(40.dp)) {







                            androidx.compose.foundation.Image(







                                bitmap = northToolIcon,







                                contentDescription = "Bắc",







                                modifier = Modifier.size(34.dp)







                            )







                        }















                        IconButton(onClick = {







                            if (currentLocation != null && currentLocation.latitude != 0.0 && !currentLocation.latitude.isNaN()) {







                                val newZoom = if (zoomLevel < 18f) 18f else zoomLevel







                                cameraAnimEndTimeMillis = System.currentTimeMillis() + 650L







                                cartoMapView?.let { mv ->







                                    try {







                                        val proj = mv.options.baseProjection







                                        mv.setFocusPos(proj.fromWgs84(com.carto.core.MapPos(currentLocation.longitude, currentLocation.latitude)), 0.6f)







                                        mv.setZoom(newZoom, 0.6f)







                                    } catch (_: Throwable) {}







                                }







                                onMapChange(currentLocation.latitude, currentLocation.longitude, newZoom)







                            } else {







                                android.widget.Toast.makeText(context, "Đang định vị GPS, vui lòng đợi tín hiệu vệ tinh...", android.widget.Toast.LENGTH_SHORT).show()







                            }







                        }, modifier = Modifier.size(40.dp)) {







                            androidx.compose.foundation.Image(







                                bitmap = myLocationToolIcon,







                                contentDescription = "Định vị",







                                modifier = Modifier.size(34.dp)







                            )







                        }







                    }







                }







            }







        }















        // --- Map Import Progress Centered Dialog ---







        if (importState.isFullLoading || importState.isMetadataScan) {







            val phaseTitle = if (importState.isMetadataScan) {







                "Đang phân tích dữ liệu GIS..."







            } else if (importState.loadingPhase == 2) {







                "Giai đoạn 2/2: Đang nạp nhãn thuộc tính & Level..."







            } else {







                "Giai đoạn 1/2: Đang nạp đối tượng vector..."







            }















            androidx.compose.ui.window.Dialog(







                onDismissRequest = { },







                properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)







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







                                textAlign = androidx.compose.ui.text.style.TextAlign.Center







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







                                textAlign = androidx.compose.ui.text.style.TextAlign.Center







                            )







                            Spacer(modifier = Modifier.height(10.dp))















                            if (importState.loadingPhase == 2) {







                                Text(







                                    text = "Đã nạp: ${importState.currentLabelProgress} / ${importState.totalLabelCount} nhãn thuộc tính",







                                    fontWeight = FontWeight.Bold,







                                    color = MaterialTheme.colorScheme.primary,







                                    fontSize = 14.sp,







                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center







                                )







                            } else if (importState.totalCount > 0) {







                                Text(







                                    text = "Đã nạp: ${importState.currentProgress} / ${importState.totalCount} đối tượng",







                                    fontWeight = FontWeight.Bold,







                                    color = MaterialTheme.colorScheme.primary,







                                    fontSize = 14.sp,







                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center







                                )







                                Spacer(modifier = Modifier.height(10.dp))







                                val safeTotal = if (importState.totalCount > 0) importState.totalCount.toFloat() else 1f







                                val ratio = (importState.currentProgress.toFloat() / safeTotal).coerceIn(0f, 1f)







                                LinearProgressIndicator(







                                    progress = { ratio },







                                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))







                                )







                                Text("${(ratio * 100).toInt()}%", fontSize = 12.sp, color = Color.Gray, modifier = Modifier.padding(top = 4.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)







                            } else {







                                Text(







                                    text = "Đã nạp: ${importState.currentProgress} đối tượng",







                                    fontWeight = FontWeight.Bold,







                                    color = MaterialTheme.colorScheme.primary,







                                    fontSize = 14.sp,







                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center







                                )







                            }















                            Spacer(modifier = Modifier.height(16.dp))







                            TextButton(







                                onClick = onCancelDownload,







                                modifier = Modifier.align(Alignment.End)







                            ) {







                                Text("HỦY NẠP", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)







                            }







                        }







                    }







                }







            }







        }















        val isReadOnly = userSession.permissions == "VIEW_ONLY" || userSession.isOfflineMode







        val isAreaMeasure = measurementMode == MeasurementMode.AREA || measurementMode == MeasurementMode.GPX_AREA







        val isDistMeasure = measurementMode == MeasurementMode.DISTANCE || measurementMode == MeasurementMode.GPX_DISTANCE















        val cameraToolBitmap = remember { createMapToolbarIconBitmap("camera_tool", false, 108).asImageBitmap() }







        val nkToolBitmap = remember(isNkMenuExpanded) { createMapToolbarIconBitmap("nk_tool", isNkMenuExpanded, 108).asImageBitmap() }







        val nkDailyToolBitmap = remember { createMapToolbarIconBitmap("nk_daily", false, 72).asImageBitmap() }







        val nkIncidentToolBitmap = remember { createMapToolbarIconBitmap("nk_incident", false, 72).asImageBitmap() }







        val nkBioToolBitmap = remember { createMapToolbarIconBitmap("nk_bio", false, 72).asImageBitmap() }







        val nkNaturalToolBitmap = remember { createMapToolbarIconBitmap("nk_natural", false, 72).asImageBitmap() }







        val surveyPlusToolBitmap = remember(isSurveyMenuExpanded) { createMapToolbarIconBitmap("survey_plus", isSurveyMenuExpanded, 108).asImageBitmap() }







        val measureDistToolBitmap = remember(isDistMeasure) { createMapToolbarIconBitmap("measure_distance", isDistMeasure, 88).asImageBitmap() }







        val measureAreaToolBitmap = remember(isAreaMeasure) { createMapToolbarIconBitmap("measure_area", isAreaMeasure, 88).asImageBitmap() }







        val recordTrackToolBitmap = remember(isTrackingGpx) { createMapToolbarIconBitmap("record_tracklog", isTrackingGpx, 88).asImageBitmap() }







        val addWaypointToolBitmap = remember { createMapToolbarIconBitmap("add_waypoint_tool", false, 88).asImageBitmap() }















        Column(







            modifier = Modifier







                .align(Alignment.BottomEnd)







                .padding(bottom = 16.dp, end = 16.dp),







            horizontalAlignment = Alignment.End,







            verticalArrangement = Arrangement.spacedBy(8.dp)







        ) {







            // Nút Chụp ảnh trực tiếp (nằm trên nút công cụ NK)







            if (!isReadOnly) {







                FloatingActionButton(







                    onClick = onCapturePhoto,







                    containerColor = Color.Transparent,







                    contentColor = Color.White,







                    shape = CircleShape,







                    elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 0.dp)







                ) {







                    androidx.compose.foundation.Image(







                        bitmap = cameraToolBitmap,







                        contentDescription = "Chụp ảnh",







                        modifier = Modifier.size(48.dp)







                    )







                }







            }















            // Nút NK (4 loại nhật ký) nằm dưới nút chụp ảnh







            if (!isReadOnly) {







                if (isNkMenuExpanded) {







                    Card(







                        shape = RoundedCornerShape(16.dp),







                        colors = CardDefaults.cardColors(containerColor = Color.Black.copy(alpha = 0.72f)),







                        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)







                    ) {







                        Column(modifier = Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {







                            Surface(







                                onClick = {







                                    onOpenDailyJournalForm()







                                    isNkMenuExpanded = false







                                },







                                color = Color.Transparent,







                                shape = RoundedCornerShape(8.dp)







                            ) {







                                Row(







                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),







                                    verticalAlignment = Alignment.CenterVertically,







                                    horizontalArrangement = Arrangement.spacedBy(8.dp)







                                ) {







                                    androidx.compose.foundation.Image(







                                        bitmap = nkDailyToolBitmap,







                                        contentDescription = "Nhật ký ngày",







                                        modifier = Modifier.size(26.dp)







                                    )







                                    Text("Nhật ký ngày", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)







                                }







                            }















                            Surface(







                                onClick = {







                                    onOpenPatrolForm()







                                    isNkMenuExpanded = false







                                },







                                color = Color.Transparent,







                                shape = RoundedCornerShape(8.dp)







                            ) {







                                Row(







                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),







                                    verticalAlignment = Alignment.CenterVertically,







                                    horizontalArrangement = Arrangement.spacedBy(8.dp)







                                ) {







                                    androidx.compose.foundation.Image(







                                        bitmap = nkIncidentToolBitmap,







                                        contentDescription = "Nhật ký sự vụ",







                                        modifier = Modifier.size(26.dp)







                                    )







                                    Text("Nhật ký sự vụ", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)







                                }







                            }















                            Surface(







                                onClick = {







                                    onOpenFloraFaunaForm()







                                    isNkMenuExpanded = false







                                },







                                color = Color.Transparent,







                                shape = RoundedCornerShape(8.dp)







                            ) {







                                Row(







                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),







                                    verticalAlignment = Alignment.CenterVertically,







                                    horizontalArrangement = Arrangement.spacedBy(8.dp)







                                ) {







                                    androidx.compose.foundation.Image(







                                        bitmap = nkBioToolBitmap,







                                        contentDescription = "Nhật ký động thực vật",







                                        modifier = Modifier.size(26.dp)







                                    )







                                    Text("Nhật ký động thực vật", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)







                                }







                            }















                            Surface(







                                onClick = {







                                    onOpenNaturalImpactForm()







                                    isNkMenuExpanded = false







                                },







                                color = Color.Transparent,







                                shape = RoundedCornerShape(8.dp)







                            ) {







                                Row(







                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),







                                    verticalAlignment = Alignment.CenterVertically,







                                    horizontalArrangement = Arrangement.spacedBy(8.dp)







                                ) {







                                    androidx.compose.foundation.Image(







                                        bitmap = nkNaturalToolBitmap,







                                        contentDescription = "Tác động tự nhiên",







                                        modifier = Modifier.size(26.dp)







                                    )







                                    Text("Tác động tự nhiên", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)







                                }







                            }







                        }







                    }







                }















                FloatingActionButton(







                    onClick = {







                        isNkMenuExpanded = !isNkMenuExpanded







                        if (isNkMenuExpanded) isSurveyMenuExpanded = false







                    },







                    containerColor = Color.Transparent,







                    contentColor = Color.White,







                    shape = CircleShape,







                    elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 0.dp)







                ) {







                    androidx.compose.foundation.Image(







                        bitmap = nkToolBitmap,







                        contentDescription = "Nhật ký",







                        modifier = Modifier.size(48.dp)







                    )







                }







            }















            // Menu công cụ dấu cộng (+)







            if (isSurveyMenuExpanded) {







                Card(







                    shape = RoundedCornerShape(16.dp),







                    colors = CardDefaults.cardColors(containerColor = Color.Black.copy(alpha = 0.72f)),







                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)







                ) {







                    Column(modifier = Modifier.padding(4.dp)) {







                        IconButton(onClick = { 







                            onSetMeasurementMode(if (isDistMeasure) MeasurementMode.NONE else MeasurementMode.DISTANCE)







                            isSurveyMenuExpanded = false







                        }, modifier = Modifier.size(44.dp)) {







                            androidx.compose.foundation.Image(







                                bitmap = measureDistToolBitmap,







                                contentDescription = "Đo khoảng cách",







                                modifier = Modifier.size(36.dp)







                            )







                        }







                        IconButton(onClick = { 







                            onSetMeasurementMode(if (isAreaMeasure) MeasurementMode.NONE else MeasurementMode.AREA)







                            isSurveyMenuExpanded = false







                        }, modifier = Modifier.size(44.dp)) {







                            androidx.compose.foundation.Image(







                                bitmap = measureAreaToolBitmap,







                                contentDescription = "Đo diện tích",







                                modifier = Modifier.size(36.dp)







                            )







                        }







                        







                        if (!isReadOnly) {







                            HorizontalDivider(modifier = Modifier.width(32.dp).align(Alignment.CenterHorizontally).padding(vertical = 4.dp), color = Color.White.copy(alpha = 0.3f))







                            IconButton(onClick = { 







                                onToggleGpxTracking()







                                isSurveyMenuExpanded = false







                            }, modifier = Modifier.size(44.dp)) {







                                androidx.compose.foundation.Image(







                                    bitmap = recordTrackToolBitmap,







                                    contentDescription = "Ghi Tracklog",







                                    modifier = Modifier.size(36.dp)







                                )







                            }







                            IconButton(onClick = { 







                                onOpenAddWaypoint()







                                isSurveyMenuExpanded = false







                            }, modifier = Modifier.size(44.dp)) {







                                androidx.compose.foundation.Image(







                                    bitmap = addWaypointToolBitmap,







                                    contentDescription = "Thêm điểm",







                                    modifier = Modifier.size(36.dp)







                                )







                            }







                        }







                    }







                }







            }















            FloatingActionButton(







                onClick = { 







                    isSurveyMenuExpanded = !isSurveyMenuExpanded 







                    if (isSurveyMenuExpanded) isNkMenuExpanded = false







                },







                containerColor = Color.Transparent,







                contentColor = Color.White,







                shape = CircleShape,







                elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 0.dp)







            ) {







                androidx.compose.foundation.Image(







                    bitmap = surveyPlusToolBitmap,







                    contentDescription = "Menu công cụ",







                    modifier = Modifier.size(48.dp)







                )







            }







        }















        // --- Dialogs ---















        if (showDownloadConfig) {







            AlertDialog(







                onDismissRequest = { showDownloadConfig = false },







                title = { Text("CẤU HÌNH TẢI BẢN ĐỒ", fontWeight = FontWeight.Black) },







                text = {







                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {







                        Text("Khoanh vùng: ${measurementPoints.size} điểm", fontSize = 12.sp)







                        







                        Column {







                            Text("Mức Zoom: ${downloadMinZoom.toInt()} đến ${downloadMaxZoom.toInt()}", fontWeight = FontWeight.Bold)







                            RangeSlider(







                                value = downloadMinZoom..downloadMaxZoom,







                                onValueChange = { downloadMinZoom = it.start; downloadMaxZoom = it.endInclusive },







                                valueRange = 1f..20f,







                                steps = 18







                            )







                        }















                        Column {







                            Text("Nguồn bản đồ:", fontWeight = FontWeight.Bold)







                            listOf("Google Satellite", "Google Street Map", "Google Hybrid", "Esri World Imagery", "OpenStreetMap").forEach { src ->







                                Row(verticalAlignment = Alignment.CenterVertically) {







                                    RadioButton(selected = downloadSource == src, onClick = { downloadSource = src })







                                    Text(src, fontSize = 12.sp)







                                }







                            }







                        }







                    }







                },







                confirmButton = {







                    Button(onClick = {







                        onDownloadArea(measurementPoints, downloadMinZoom.toInt(), downloadMaxZoom.toInt(), downloadSource)







                        showDownloadConfig = false







                        onSetMeasurementMode(MeasurementMode.NONE)







                    }) {







                        Text("BẮT ĐẦU TẢI")







                    }







                },







                dismissButton = { TextButton(onClick = { showDownloadConfig = false }) { Text("HỦY") } }







            )







        }























        if (showCompassDialog) {







            com.baoverung.app.ui.components.AdvancedCompassSatelliteDialog(







                azimuth = compassAzimuth,







                satellites = satelliteDetails,







                accelValues = accelerometerValues,







                gravityValues = gravityValues,







                initialShowSatellite = showSatelliteTab,







                onDismiss = { showCompassDialog = false }







            )







        }























        if (multiClickCandidates != null) {







            val candidates = multiClickCandidates!!







            AlertDialog(







                onDismissRequest = { multiClickCandidates = null },







                shape = RoundedCornerShape(24.dp),







                containerColor = MaterialTheme.colorScheme.surface,







                title = {







                    Row(







                        verticalAlignment = Alignment.CenterVertically







                    ) {







                        Icon(







                            imageVector = Icons.Default.FormatListBulleted,







                            contentDescription = null,







                            tint = MaterialTheme.colorScheme.primary,







                            modifier = Modifier.size(24.dp)







                        )







                        Spacer(modifier = Modifier.width(8.dp))







                        Text(







                            text = "CHỌN ĐỐI TƯỢNG TẠI VỊ TRÍ (${candidates.size})",







                            fontWeight = FontWeight.Bold,







                            fontSize = 16.sp,







                            color = MaterialTheme.colorScheme.onSurface







                        )







                    }







                },







                text = {







                    Column(modifier = Modifier.fillMaxWidth()) {







                        Text(







                            text = "Vị trí bạn chọn có nhiều đối tượng nằm gần nhau. Vui lòng bấm vào đối tượng muốn xem chi tiết:",







                            fontSize = 12.sp,







                            color = Color.Gray,







                            modifier = Modifier.padding(bottom = 12.dp)







                        )







                        LazyColumn(







                            modifier = Modifier







                                .fillMaxWidth()







                                .heightIn(max = 380.dp),







                            verticalArrangement = Arrangement.spacedBy(8.dp)







                        ) {







                            items(candidates) { candidate ->







                                Card(







                                    modifier = Modifier







                                        .fillMaxWidth()







                                        .clickable {







                                            val chosen = candidate







                                            multiClickCandidates = null







                                            when (chosen) {







                                                is MapClickCandidate.Gis -> selectedFeature = chosen.feature







                                                is MapClickCandidate.Waypoint -> selectedWaypointForDetail = chosen.entity







                                                is MapClickCandidate.Patrol -> selectedPatrolForDetail = chosen.entity







                                                is MapClickCandidate.Track -> {
                                                    val trk = chosen.trk
                                                    val trkPts = if (trk.fullPoints.isNotEmpty()) trk.fullPoints else trk.sampledPoints
                                                    val attrs = LinkedHashMap<String, String>()
                                                    attrs["Tên đường / Tracklog"] = trk.title
                                                    attrs["Phân loại"] = trk.category
                                                    attrs["Chiều dài"] = com.baoverung.app.gis.GisAreaCalculator.formatDistance(trk.totalDistanceMeters, uiSettings.distanceUnit)
                                                    val df = java.text.SimpleDateFormat("dd/MM/yyyy HH:mm:ss", java.util.Locale.getDefault())
                                                    if (trk.startTimeUtc > 0L) attrs["Thời gian"] = df.format(java.util.Date(trk.startTimeUtc))
                                                    attrs["Số điểm tọa độ"] = "${trkPts.size} điểm"
                                                    val midPt = if (trkPts.isNotEmpty()) trkPts[trkPts.size / 2] else GpsPoint(0.0, 0.0)
                                                    selectedFeature = GisFeature(
                                                        id = "track_${trk.id}",
                                                        layerId = -2L,
                                                        shapeType = GisShapeType.LINE,
                                                        points = trkPts,
                                                        attributes = attrs,
                                                        centroidLat = midPt.latitude,
                                                        centroidLon = midPt.longitude,
                                                        minLat = trk.minLat,
                                                        maxLat = trk.maxLat,
                                                        minLon = trk.minLon,
                                                        maxLon = trk.maxLon
                                                    )
                                                }







                                                is MapClickCandidate.Polygon -> {
                                                    val poly = chosen.poly
                                                    val attrs = LinkedHashMap<String, String>()
                                                    attrs["Tên vùng"] = poly.title.substringBefore(" (").trim()
                                                    attrs["Diện tích"] = com.baoverung.app.gis.GisAreaCalculator.formatArea(poly.areaSquareMeters, uiSettings.areaUnit)
                                                    if (poly.compartment.isNotEmpty()) attrs["Tiểu khu (TK)"] = poly.compartment
                                                    if (poly.subCompartment.isNotEmpty()) attrs["Khoảnh (K)"] = poly.subCompartment
                                                    if (poly.plot.isNotEmpty()) attrs["Lô (L)"] = poly.plot
                                                    if (poly.forestOwner.isNotEmpty()) attrs["Chủ rừng"] = poly.forestOwner
                                                    selectedFeature = GisFeature(
                                                        id = "poly_${poly.id}",
                                                        layerId = -1L,
                                                        shapeType = GisShapeType.POLYGON,
                                                        points = poly.points,
                                                        attributes = attrs,
                                                        centroidLat = poly.centroidLat,
                                                        centroidLon = poly.centroidLon,
                                                        minLat = poly.minLat,
                                                        maxLat = poly.maxLat,
                                                        minLon = poly.minLon,
                                                        maxLon = poly.maxLon
                                                    )
                                                }







                                                is MapClickCandidate.FloraFauna -> selectedFloraFaunaForDetail = chosen.entity







                                                is MapClickCandidate.NaturalImpact -> selectedNaturalImpactForDetail = chosen.entity







                                            }







                                        },







                                    shape = RoundedCornerShape(12.dp),







                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))







                                ) {







                                    ListItem(







                                        leadingContent = {







                                            Box(







                                                modifier = Modifier







                                                    .size(40.dp)







                                                    .background(candidate.tint.copy(alpha = 0.15f), CircleShape),







                                                contentAlignment = Alignment.Center







                                            ) {







                                                Icon(







                                                    imageVector = candidate.icon,







                                                    contentDescription = null,







                                                    tint = candidate.tint,







                                                    modifier = Modifier.size(22.dp)







                                                )







                                            }







                                        },







                                        headlineContent = {







                                            Text(







                                                text = candidate.title,







                                                fontWeight = FontWeight.SemiBold,







                                                fontSize = 14.sp,







                                                maxLines = 1,







                                                overflow = TextOverflow.Ellipsis







                                            )







                                        },







                                        supportingContent = {







                                            Text(







                                                text = candidate.subtitle,







                                                fontSize = 12.sp,







                                                color = Color.Gray,







                                                maxLines = 1,







                                                overflow = TextOverflow.Ellipsis







                                            )







                                        },







                                        trailingContent = {







                                            Icon(







                                                imageVector = Icons.Default.ChevronRight,







                                                contentDescription = null,







                                                tint = Color.Gray







                                            )







                                        }







                                    )







                                }







                            }







                        }







                    }







                },







                confirmButton = {},







                dismissButton = {







                    TextButton(onClick = { multiClickCandidates = null }) {







                        Text("Đóng")







                    }







                }







            )







        }















        if (selectedFeature != null) {







            val currentLayer = gisLayers.find { it.id == selectedFeature!!.layerId }







            val currentLayerName = if (selectedFeature!!.layerId == -1L) "Dữ liệu khảo sát"
                else if (selectedFeature!!.layerId == -2L) "Dữ liệu khảo sát"
                else currentLayer?.name ?: ""







            val currentFileName = if (selectedFeature!!.layerId == -1L) "Vùng khảo sát"
                else if (selectedFeature!!.layerId == -2L) "Đường / Tracklog"
                else currentLayer?.filePath?.substringAfterLast("/")?.substringAfterLast("\\") ?: ""







            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)







            ModalBottomSheet(







                onDismissRequest = { selectedFeature = null },







                sheetState = sheetState,







                containerColor = MaterialTheme.colorScheme.surface,







                dragHandle = { BottomSheetDefaults.DragHandle() },







                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)







            ) {







                FeatureInfoContent(







                    feature = selectedFeature!!,







                    layerName = currentLayerName,







                    fileName = currentFileName,







                    distanceUnit = uiSettings.distanceUnit,







                    areaUnit = uiSettings.areaUnit,







                    onNavigate = { 







                        onNavigateToPoint(GpsPoint(selectedFeature!!.centroidLat, selectedFeature!!.centroidLon))







                        selectedFeature = null







                    },







                    onClose = { selectedFeature = null }







                )







            }







        }















        // --- Item Detail Dialogs ---







        val dateFormat = remember { java.text.SimpleDateFormat("dd/MM/yyyy HH:mm", java.util.Locale.getDefault()) }















        if (selectedWaypointForDetail != null) {







            val wp = selectedWaypointForDetail!!







            AlertDialog(







                onDismissRequest = { selectedWaypointForDetail = null },







                title = { 







                    Row(verticalAlignment = Alignment.CenterVertically) {







                        Icon(if (!wp.photoPath.isNullOrEmpty()) Icons.Default.CameraAlt else Icons.Default.Place, null, tint = MaterialTheme.colorScheme.primary)







                        Spacer(modifier = Modifier.width(8.dp))







                        Text("CHI TIẾT ĐIỂM KHẢO SÁT", fontWeight = FontWeight.Bold, fontSize = 16.sp)







                    }







                },







                text = {







                    Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {







                        if (!wp.photoPath.isNullOrEmpty()) {







                            AsyncImage(







                                model = wp.photoPath,







                                contentDescription = null,







                                modifier = Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(12.dp)),







                                contentScale = ContentScale.Crop







                            )







                        }







                        







                        Surface(







                            shape = RoundedCornerShape(8.dp),







                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),







                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)







                        ) {







                            Column {







                                DetailRow("Tiêu đề", wp.title, isBold = true)







                                DetailRow("Mô tả", wp.description.ifEmpty { "Không có mô tả" })







                                DetailRow("Thời gian", dateFormat.format(java.util.Date(wp.timestampUtc)))







                                val (vx, vy) = com.baoverung.app.gis.CoordinateSystemConverter.fromWgs84(wp.latitude, wp.longitude, com.baoverung.app.gis.CoordinateSystemConverter.SYSTEMS.find { it.id == activeCoordinateSystem } ?: com.baoverung.app.gis.CoordinateSystemConverter.SYSTEMS[0])







                                DetailRow("Tọa độ X ($activeSystemName)", String.format("%.2f", vx))







                                DetailRow("Tọa độ Y ($activeSystemName)", String.format("%.2f", vy))







                                DetailRow("Hệ chiếu", activeSystemName)







                                DetailRow("Độ cao", String.format("%.1f m", wp.altitude))







                                DetailRow("WGS84", "${String.format("%.6f", wp.latitude)}, ${String.format("%.6f", wp.longitude)}")







                            }







                        }







                    }







                },







                confirmButton = { TextButton(onClick = { selectedWaypointForDetail = null }) { Text("ĐÓNG") } }







            )







        }























        if (selectedPatrolForDetail != null) {







            val pt = selectedPatrolForDetail!!







            AlertDialog(







                onDismissRequest = { selectedPatrolForDetail = null },







                title = { 







                    Row(verticalAlignment = Alignment.CenterVertically) {







                        Icon(Icons.Default.Warning, null, tint = MaterialTheme.colorScheme.error)







                        Spacer(modifier = Modifier.width(8.dp))







                        Text("CHI TIẾT NHẬT KÝ TUẦN TRA", fontWeight = FontWeight.Bold, fontSize = 16.sp)







                    }







                },







                text = {







                    Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {







                        if (!pt.photoPath.isNullOrEmpty()) {







                            AsyncImage(







                                model = pt.photoPath?.split("|")?.firstOrNull(),







                                contentDescription = null,







                                modifier = Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(12.dp)),







                                contentScale = ContentScale.Crop







                            )







                        }















                        Surface(







                            shape = RoundedCornerShape(8.dp),







                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),







                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)







                        ) {







                            Column {







                                DetailRow("Sự vụ", pt.incidentType, isBold = true, color = MaterialTheme.colorScheme.error)







                                DetailRow("Cán bộ", pt.leaderName)







                                DetailRow("Địa điểm", pt.violationLocation)







                                DetailRow("Xử lý", pt.onSiteAction)







                                DetailRow("Thời gian", dateFormat.format(java.util.Date(pt.discoveryTimeUtc)))







                                val (vx, vy) = com.baoverung.app.gis.CoordinateSystemConverter.fromWgs84(pt.latitude, pt.longitude, com.baoverung.app.gis.CoordinateSystemConverter.SYSTEMS.find { it.id == activeCoordinateSystem } ?: com.baoverung.app.gis.CoordinateSystemConverter.SYSTEMS[0])







                                DetailRow("Tọa độ X ($activeSystemName)", String.format("%.2f", vx))







                                DetailRow("Tọa độ Y ($activeSystemName)", String.format("%.2f", vy))







                                DetailRow("Hệ chiếu", activeSystemName)







                            }







                        }







                    }







                },







                confirmButton = { TextButton(onClick = { selectedPatrolForDetail = null }) { Text("ĐÓNG") } }







            )







        }























        if (selectedTrackForDetail != null) {







            val trk = selectedTrackForDetail!!







            AlertDialog(







                onDismissRequest = { selectedTrackForDetail = null },







                title = { 







                    Row(verticalAlignment = Alignment.CenterVertically) {







                        Icon(Icons.Default.Timeline, null, tint = MaterialTheme.colorScheme.primary)







                        Spacer(modifier = Modifier.width(8.dp))







                        Text("CHI TIẾT TRACKLOG", fontWeight = FontWeight.Bold, fontSize = 16.sp)







                    }







                },







                text = {







                    Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {







                        Surface(







                            shape = RoundedCornerShape(8.dp),







                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),







                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)







                        ) {







                            Column {







                                DetailRow("Tên vệt", trk.title.substringBefore(" (").trim(), isBold = true)







                                DetailRow("Bắt đầu", dateFormat.format(java.util.Date(trk.startTimeUtc)))







                                DetailRow("Chiều dài", com.baoverung.app.gis.GisAreaCalculator.formatDistance(trk.totalDistanceMeters, uiSettings.distanceUnit), color = MaterialTheme.colorScheme.primary, isBold = true)







                                DetailRow("Số điểm", trk.fullPoints.size.toString())







                            }







                        }







                        







                        if (trk.sampledPoints.isNotEmpty()) {







                            Text("TỌA ĐỘ MẪU ($activeSystemName):", fontWeight = FontWeight.Black, fontSize = 11.sp, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))







                            trk.sampledPoints.forEachIndexed { index, pt ->







                                val currentSysObj = com.baoverung.app.gis.CoordinateSystemConverter.SYSTEMS.find { it.id == activeCoordinateSystem } ?: com.baoverung.app.gis.CoordinateSystemConverter.SYSTEMS[0]







                                val (vx, vy) = com.baoverung.app.gis.CoordinateSystemConverter.fromWgs84(pt.latitude, pt.longitude, currentSysObj)







                                Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {







                                    Text("${index + 1}.", fontWeight = FontWeight.Bold, fontSize = 10.sp, modifier = Modifier.width(20.dp))







                                    Text("x: ${String.format("%.2f", vx)}", fontSize = 10.sp, modifier = Modifier.weight(1f))







                                    Text("y: ${String.format("%.2f", vy)}", fontSize = 10.sp, modifier = Modifier.weight(1f))







                                }







                            }







                        }







                    }







                },







                confirmButton = {







                    Button(onClick = {







                        onPreviewTrackLog(trk)







                        selectedTrackForDetail = null







                    }) {







                        Text("MỞ ĐƯỜNG")







                    }







                },







                dismissButton = { TextButton(onClick = { selectedTrackForDetail = null }) { Text("ĐÓNG") } }







            )







        }























        if (selectedPolygonForDetail != null) {







            val poly = selectedPolygonForDetail!!







            AlertDialog(







                onDismissRequest = { selectedPolygonForDetail = null },







                title = { 







                    Row(verticalAlignment = Alignment.CenterVertically) {







                        Icon(Icons.Default.SquareFoot, null, tint = MaterialTheme.colorScheme.primary)







                        Spacer(modifier = Modifier.width(8.dp))







                        Text("CHI TIẾT VÙNG DIỆN TÍCH", fontWeight = FontWeight.Bold, fontSize = 16.sp)







                    }







                },







                text = {







                    Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {







                        Surface(







                            shape = RoundedCornerShape(8.dp),







                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),







                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)







                        ) {







                            Column {







                                DetailRow("Tiêu đề Lô rừng", poly.title.substringBefore(" (").trim(), isBold = true)







                                DetailRow("Diện tích", com.baoverung.app.gis.GisAreaCalculator.formatArea(poly.areaSquareMeters, uiSettings.areaUnit), color = MaterialTheme.colorScheme.primary, isBold = true)







                                if (poly.compartment.isNotEmpty()) DetailRow("Tiểu khu (TK)", poly.compartment)







                                if (poly.subCompartment.isNotEmpty()) DetailRow("Khoảnh (K)", poly.subCompartment)







                                if (poly.plot.isNotEmpty()) DetailRow("Lô (L)", poly.plot)







                                if (poly.forestCategory.isNotEmpty()) DetailRow("Loại rừng", poly.forestCategory)







                                // Không tự sinh mã trạng thái hay kiểu trạng thái







                                if (poly.forestOwner.isNotEmpty()) DetailRow("Chủ rừng / Đơn vị", poly.forestOwner)







                                DetailRow("Tâm Lat", String.format("%.6f", poly.centroidLat))







                                DetailRow("Tâm Lon", String.format("%.6f", poly.centroidLon))







                                val (vx, vy) = com.baoverung.app.gis.CoordinateSystemConverter.fromWgs84(poly.centroidLat, poly.centroidLon, com.baoverung.app.gis.CoordinateSystemConverter.SYSTEMS.find { it.id == activeCoordinateSystem } ?: com.baoverung.app.gis.CoordinateSystemConverter.SYSTEMS[0])







                                DetailRow("Tọa độ X tâm ($activeSystemName)", String.format("%.2f", vx))







                                DetailRow("Tọa độ Y tâm ($activeSystemName)", String.format("%.2f", vy))







                                DetailRow("Hệ chiếu", activeSystemName)







                            }







                        }







                    }







                },







                confirmButton = {







                    Button(onClick = {







                        onNavigateToPoint(GpsPoint(poly.centroidLat, poly.centroidLon))







                        selectedPolygonForDetail = null







                    }) {







                        Text("DẪN ĐƯỜNG")







                    }







                },







                dismissButton = { TextButton(onClick = { selectedPolygonForDetail = null }) { Text("ĐÓNG") } }







            )







        }















        if (selectedFloraFaunaForDetail != null) {







            val ff = selectedFloraFaunaForDetail!!







            AlertDialog(







                onDismissRequest = { selectedFloraFaunaForDetail = null },







                title = { 







                    Row(verticalAlignment = Alignment.CenterVertically) {







                        Icon(Icons.Default.Grass, null, tint = MaterialTheme.colorScheme.primary)







                        Spacer(modifier = Modifier.width(8.dp))







                        Text("ĐIỀU TRA ĐỘNG THỰC VẬT", fontWeight = FontWeight.Bold, fontSize = 16.sp)







                    }







                },







                text = {







                    Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {







                        if (!ff.photoPath.isNullOrEmpty()) {







                            AsyncImage(







                                model = ff.photoPath?.split("|")?.firstOrNull(),







                                contentDescription = null,







                                modifier = Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(12.dp)),







                                contentScale = ContentScale.Crop







                            )







                        }







                        Surface(







                            shape = RoundedCornerShape(8.dp),







                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),







                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)







                        ) {







                            Column {







                                DetailRow("Tên tiếng Việt", ff.vietnameseName.ifEmpty { "Chưa xác định" }, isBold = true)







                                if (ff.scientificName.isNotEmpty()) DetailRow("Tên khoa học", ff.scientificName)







                                DetailRow("Loại sinh cảnh", ff.habitatType)







                                DetailRow("Số lượng", ff.count)







                                DetailRow("Người điều tra", ff.officerName)







                                DetailRow("Thời gian", dateFormat.format(java.util.Date(ff.timestampUtc)))







                                val (vx, vy) = com.baoverung.app.gis.CoordinateSystemConverter.fromWgs84(ff.latitude, ff.longitude, com.baoverung.app.gis.CoordinateSystemConverter.SYSTEMS.find { it.id == activeCoordinateSystem } ?: com.baoverung.app.gis.CoordinateSystemConverter.SYSTEMS[0])







                                DetailRow("Tọa độ X ($activeSystemName)", String.format("%.2f", vx))







                                DetailRow("Tọa độ Y ($activeSystemName)", String.format("%.2f", vy))







                                DetailRow("WGS84", "${String.format("%.6f", ff.latitude)}, ${String.format("%.6f", ff.longitude)}")







                                if (ff.appearanceDescription.isNotEmpty()) DetailRow("Mô tả đặc điểm", ff.appearanceDescription)







                            }







                        }







                    }







                },







                confirmButton = { TextButton(onClick = { selectedFloraFaunaForDetail = null }) { Text("ĐÓNG") } }







            )







        }















        if (selectedNaturalImpactForDetail != null) {







            val ni = selectedNaturalImpactForDetail!!







            AlertDialog(







                onDismissRequest = { selectedNaturalImpactForDetail = null },







                title = { 







                    Row(verticalAlignment = Alignment.CenterVertically) {







                        Icon(Icons.Default.ReportProblem, null, tint = MaterialTheme.colorScheme.error)







                        Spacer(modifier = Modifier.width(8.dp))







                        Text("TÁC ĐỘNG TỰ NHIÊN", fontWeight = FontWeight.Bold, fontSize = 16.sp)







                    }







                },







                text = {







                    Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {







                        if (!ni.photoPath.isNullOrEmpty()) {







                            AsyncImage(







                                model = ni.photoPath?.split("|")?.firstOrNull(),







                                contentDescription = null,







                                modifier = Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(12.dp)),







                                contentScale = ContentScale.Crop







                            )







                        }







                        Surface(







                            shape = RoundedCornerShape(8.dp),







                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),







                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)







                        ) {







                            Column {







                                DetailRow("Loại tác động", ni.impactType, isBold = true, color = MaterialTheme.colorScheme.error)







                                DetailRow("Mức độ nghiêm trọng", ni.fireSeverity)







                                DetailRow("Nguyên nhân", ni.cause)







                                if (ni.affectedAreaHa > 0) DetailRow("Diện tích ảnh hưởng", "${ni.affectedAreaHa} ha")







                                DetailRow("Cán bộ ghi nhận", ni.officerName)







                                DetailRow("Thời gian", dateFormat.format(java.util.Date(ni.timestampUtc)))







                                val (vx, vy) = com.baoverung.app.gis.CoordinateSystemConverter.fromWgs84(ni.latitude, ni.longitude, com.baoverung.app.gis.CoordinateSystemConverter.SYSTEMS.find { it.id == activeCoordinateSystem } ?: com.baoverung.app.gis.CoordinateSystemConverter.SYSTEMS[0])







                                DetailRow("Tọa độ X ($activeSystemName)", String.format("%.2f", vx))







                                DetailRow("Tọa độ Y ($activeSystemName)", String.format("%.2f", vy))







                                DetailRow("WGS84", "${String.format("%.6f", ni.latitude)}, ${String.format("%.6f", ni.longitude)}")







                            }







                        }







                    }







                },







                confirmButton = { TextButton(onClick = { selectedNaturalImpactForDetail = null }) { Text("ĐÓNG") } }







            )







        }















        // Dialog cài đặt Đường đồng mức (Contour Lines: 20m, 50m, 100m, 150m, 200m)







        if (showContourOptionsDialog) {







            androidx.compose.ui.window.Dialog(onDismissRequest = { showContourOptionsDialog = false }) {







                Card(







                    shape = RoundedCornerShape(20.dp),







                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),







                    modifier = Modifier.fillMaxWidth().padding(8.dp)







                ) {







                    Column(modifier = Modifier.padding(20.dp)) {







                        Row(







                            modifier = Modifier.fillMaxWidth(),







                            horizontalArrangement = Arrangement.SpaceBetween,







                            verticalAlignment = Alignment.CenterVertically







                        ) {







                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {







                                Icon(Icons.Default.Terrain, contentDescription = null, tint = MaterialTheme.colorScheme.primary)







                                Text(







                                    "ĐƯỜNG ĐỒNG MỨC",







                                    fontSize = 15.sp,







                                    fontWeight = FontWeight.Black,







                                    color = MaterialTheme.colorScheme.primary







                                )







                            }







                            Switch(







                                checked = showContourLines,







                                onCheckedChange = { showContourLines = it }







                            )







                        }















                        Spacer(modifier = Modifier.height(14.dp))







                        Text(







                            "Chọn khoảng cao đều (bước chênh cao):",







                            fontSize = 12.sp,







                            fontWeight = FontWeight.Bold,







                            color = MaterialTheme.colorScheme.onSurface







                        )







                        Spacer(modifier = Modifier.height(8.dp))







                        Row(







                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),







                            horizontalArrangement = Arrangement.spacedBy(8.dp)







                        ) {







                            listOf(20, 50, 100, 150, 200).forEach { interval ->







                                FilterChip(







                                    selected = contourInterval == interval,







                                    onClick = {







                                        contourInterval = interval







                                        showContourLines = true







                                    },







                                    label = {







                                        Text(







                                            "${interval}m",







                                            fontSize = 12.sp,







                                            fontWeight = if (contourInterval == interval) FontWeight.Black else FontWeight.Normal







                                        )







                                    }







                                )







                            }







                        }















                        Spacer(modifier = Modifier.height(14.dp))







                        Row(







                            modifier = Modifier.fillMaxWidth(),







                            horizontalArrangement = Arrangement.SpaceBetween,







                            verticalAlignment = Alignment.CenterVertically







                        ) {







                            Text("Hiển thị nhãn cao độ (m)", fontSize = 13.sp, fontWeight = FontWeight.Medium)







                            Switch(







                                checked = showContourLabels,







                                onCheckedChange = { showContourLabels = it }







                            )







                        }















                        Spacer(modifier = Modifier.height(12.dp))







                        Text("Độ đậm nét: ${(contourOpacity * 100).toInt()}%", fontSize = 12.sp, color = Color.Gray)







                        Slider(







                            value = contourOpacity,







                            onValueChange = { contourOpacity = it },







                            valueRange = 0.2f..1.0f







                        )















                        Spacer(modifier = Modifier.height(12.dp))







                        Row(







                            modifier = Modifier.fillMaxWidth(),







                            horizontalArrangement = Arrangement.End







                        ) {







                            TextButton(onClick = { showContourOptionsDialog = false }) {







                                Text("ĐÓNG", fontWeight = FontWeight.Bold)







                            }







                        }







                    }







                }







            }







        }















        // Dialog xem Toàn Cảnh 3D WebGL (AWS DEM Terrarium)







        if (show3DLandscapeViewer) {







            androidx.compose.ui.window.Dialog(







                onDismissRequest = { show3DLandscapeViewer = false },







                properties = androidx.compose.ui.window.DialogProperties(







                    usePlatformDefaultWidth = false







                )







            ) {







                Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {







                    androidx.compose.ui.viewinterop.AndroidView(







                        factory = { ctx ->







                            android.webkit.WebView(ctx).apply {







                                setLayerType(android.view.View.LAYER_TYPE_HARDWARE, null)







                                settings.apply {







                                    javaScriptEnabled = true







                                    domStorageEnabled = true







                                    databaseEnabled = true







                                    allowFileAccess = true







                                    allowContentAccess = true







                                    allowFileAccessFromFileURLs = true







                                    allowUniversalAccessFromFileURLs = true







                                    setSupportZoom(true)







                                    builtInZoomControls = true







                                    displayZoomControls = false







                                    mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_ALWAYS_ALLOW







                                    cacheMode = android.webkit.WebSettings.LOAD_DEFAULT







                                }







                                webChromeClient = object : android.webkit.WebChromeClient() {







                                    override fun onConsoleMessage(consoleMessage: android.webkit.ConsoleMessage?): Boolean {







                                        android.util.Log.d("3DViewer", "${consoleMessage?.message()} (${consoleMessage?.lineNumber()})")







                                        return true







                                    }







                                }







                                webViewClient = object : android.webkit.WebViewClient() {







                                    override fun onReceivedError(view: android.webkit.WebView?, errorCode: Int, description: String?, failingUrl: String?) {







                                        android.util.Log.e("3DViewer", "WebView error: $description ($failingUrl)")







                                    }







                                }







                                loadUrl("file:///android_asset/terrain_3d.html?lat=$centerLat&lon=$centerLon&zoom=$zoomLevel")







                            }







                        },







                        modifier = Modifier.fillMaxSize()







                    )















                    IconButton(







                        onClick = { show3DLandscapeViewer = false },







                        modifier = Modifier







                            .align(Alignment.TopEnd)







                            .padding(16.dp)







                            .background(Color(0xAA000000), CircleShape)







                    ) {







                        Icon(Icons.Default.Close, contentDescription = "Đóng", tint = Color.White)







                    }







                }







            }







        }















    }







}















@Composable







fun DetailRow(label: String, value: String, isBold: Boolean = false, color: Color = Color.Unspecified) {







    Row(







        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),







        horizontalArrangement = Arrangement.spacedBy(8.dp)







    ) {







        Text(text = label, modifier = Modifier.weight(0.35f), fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = MaterialTheme.colorScheme.secondary)







        Text(text = value, modifier = Modifier.weight(0.65f), fontWeight = if (isBold) FontWeight.Bold else FontWeight.Normal, fontSize = 12.sp, color = color, textAlign = TextAlign.End)







    }







    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)







}















@Composable







fun FeatureInfoContent(







    feature: GisFeature,







    layerName: String = "",







    fileName: String = "",







    distanceUnit: String = "Auto",







    areaUnit: String = "Auto",







    onNavigate: () -> Unit,







    onClose: () -> Unit







) {







    val displayLayerInfo = if (layerName.isNotBlank()) {







        "Dữ liệu bản đồ GIS: $layerName${if (fileName.isNotBlank() && !fileName.equals(layerName, ignoreCase = true)) " ($fileName)" else ""}"







    } else "Dữ liệu bản đồ GIS"















    Column(







        modifier = Modifier







            .fillMaxWidth()







            .padding(horizontal = 20.dp)







            .padding(bottom = 32.dp)







            .verticalScroll(rememberScrollState())







    ) {







        // Header







        Row(







            modifier = Modifier.fillMaxWidth(),







            horizontalArrangement = Arrangement.SpaceBetween,







            verticalAlignment = Alignment.CenterVertically







        ) {







            Column {







                Text(







                    "THÔNG TIN ĐỐI TƯỢNG",







                    style = MaterialTheme.typography.titleLarge,







                    fontWeight = FontWeight.Black,







                    color = MaterialTheme.colorScheme.primary







                )







                Text(







                    displayLayerInfo,







                    style = MaterialTheme.typography.labelMedium,







                    color = MaterialTheme.colorScheme.secondary,







                    fontWeight = FontWeight.Bold







                )







            }







            IconButton(







                onClick = onClose,







                modifier = Modifier.background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)







            ) {







                Icon(Icons.Default.Close, null)







            }







        }















        Spacer(modifier = Modifier.height(24.dp))















        val areaSquareMeters = if (feature.shapeType == GisShapeType.POLYGON && feature.points.size >= 3) {







            com.baoverung.app.gis.GisAreaCalculator.calculatePolygonArea(feature.points)







        } else 0.0















        val lineLengthMeters = if (feature.shapeType == GisShapeType.LINE && feature.points.size >= 2) {







            com.baoverung.app.gis.GisAreaCalculator.calculatePathLength(feature.points)







        } else 0.0















        // Attributes List (DISPLAYED FIRST)







        Text(







            "THUỘC TÍNH CHI TIẾT",







            style = MaterialTheme.typography.labelLarge,







            fontWeight = FontWeight.Black,







            color = Color.Gray,







            modifier = Modifier.padding(start = 4.dp, bottom = 12.dp)







        )















        Surface(







            shape = RoundedCornerShape(20.dp),







            color = MaterialTheme.colorScheme.surface,







            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)







        ) {







            Column {







                val isCadLayer = fileName.lowercase().let { it.endsWith(".dxf") || it.endsWith(".dwg") || it.endsWith(".dgn") } ||
                                 layerName.lowercase().let { it.endsWith(".dxf") || it.endsWith(".dwg") || it.endsWith(".dgn") } ||
                                 (feature.attributes.containsKey("Loại") && (feature.attributes["Loại"] == "TEXT" || feature.attributes["Loại"] == "SHAPE" || feature.attributes["Loại"] == "LINE")) ||
                                 feature.attributes.containsKey("MsLink")

                val rawAttrs = feature.attributes.entries.filter { entry ->
                    val k = entry.key.trim()
                    val v = entry.value.trim()
                    if (k.isEmpty() || k.equals("StyleString", ignoreCase = true) || k.equals("typestring", ignoreCase = true)) {
                        return@filter false
                    }
                    val kLower = k.lowercase()
                    if (kLower == "kiểu trạng thái" || kLower == "mã trạng thái") {
                        return@filter false
                    }
                    if (!isCadLayer) {
                        if (k.equals("Loại", ignoreCase = true) && (entry.value == "TEXT" || entry.value == "SHAPE" || entry.value == "LINE" || entry.value == "LINE_STRING" || entry.value == "ARC" || entry.value == "ELLIPSE")) {
                            return@filter false
                        }
                        // Bỏ dòng viết thêm theo mã ldlr dạng "rừng gỗ tự nhiên .....(bỏ)"
                        val vLower = v.lowercase()
                        if (vLower.contains("rừng gỗ tự nhiên") || vLower.startsWith("rừng gỗ")) {
                            return@filter false
                        }
                    }
                    true
                }.map { entry ->
                    val decodedKey = com.baoverung.app.gis.MapInfoEncodingConverter.decode(entry.key).trim()
                    val rawVal = entry.value.trim()
                    var decodedValue = if (rawVal.isEmpty() || rawVal.equals("null", ignoreCase = true) || rawVal.equals("<null>", ignoreCase = true)) {
                        " — "
                    } else {
                        com.baoverung.app.gis.MapInfoEncodingConverter.decode(rawVal).trim()
                    }
                    // Nếu giá trị có kèm chữ viết thêm "rừng gỗ tự nhiên...", chỉ giữ lại mã gốc phía trước
                    if (decodedValue.contains("rừng gỗ tự nhiên", ignoreCase = true)) {
                        val parts = decodedValue.split(Regex("[-–—:]\\s*rừng gỗ tự nhiên", RegexOption.IGNORE_CASE))
                        if (parts.isNotEmpty() && parts[0].isNotBlank()) {
                            decodedValue = parts[0].trim()
                        }
                    }
                    decodedKey to decodedValue
                }















                if (rawAttrs.isEmpty()) {







                    Text(







                        "Không có dữ liệu thuộc tính.",







                        modifier = Modifier.padding(24.dp).fillMaxWidth(),







                        textAlign = TextAlign.Center,







                        color = Color.Gray,







                        style = MaterialTheme.typography.bodyMedium







                    )







                } else {







                    rawAttrs.forEachIndexed { index, (decodedKey, decodedValue) ->







                        Row(







                            modifier = Modifier







                                .fillMaxWidth()







                                .background(if (index % 2 == 0) Color.Transparent else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))







                                .padding(16.dp),







                            verticalAlignment = Alignment.CenterVertically







                        ) {







                            Text(







                                text = decodedKey,







                                modifier = Modifier.weight(0.4f),







                                fontWeight = FontWeight.SemiBold,







                                style = MaterialTheme.typography.bodyMedium,







                                color = MaterialTheme.colorScheme.secondary







                            )







                            Text(







                                text = decodedValue,







                                modifier = Modifier.weight(0.6f),







                                style = MaterialTheme.typography.bodyLarge,







                                fontWeight = FontWeight.Bold,







                                textAlign = TextAlign.End







                            )







                        }







                        if (index < rawAttrs.size - 1) {







                            HorizontalDivider(







                                thickness = 0.5.dp,







                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)







                            )







                        }







                    }







                }







            }







        }















        Spacer(modifier = Modifier.height(20.dp))















        // Key Spatial Data Card (MOVED BELOW ATTRIBUTE TABLE)







        Card(







            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)),







            shape = RoundedCornerShape(20.dp),







            modifier = Modifier.fillMaxWidth()







        ) {







            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {







                Row(







                    verticalAlignment = Alignment.CenterVertically,







                    horizontalArrangement = Arrangement.spacedBy(12.dp)







                ) {







                    Surface(







                        color = MaterialTheme.colorScheme.primary,







                        shape = RoundedCornerShape(12.dp),







                        modifier = Modifier.size(40.dp)







                    ) {







                        Icon(







                            imageVector = when(feature.shapeType) {







                                GisShapeType.POINT -> Icons.Default.LocationOn







                                GisShapeType.LINE -> Icons.Default.Timeline







                                else -> Icons.Default.Hexagon







                            },







                            contentDescription = null,







                            tint = Color.White,







                            modifier = Modifier.padding(10.dp)







                        )







                    }







                    Column {







                        Text(







                            "Tọa độ tâm (WGS84)",







                            style = MaterialTheme.typography.labelSmall,







                            color = MaterialTheme.colorScheme.primary,







                            fontWeight = FontWeight.Bold







                        )







                        Text(







                            "${String.format("%.6f", feature.centroidLat)}, ${String.format("%.6f", feature.centroidLon)}",







                            style = MaterialTheme.typography.titleMedium,







                            fontWeight = FontWeight.Black







                        )







                    }







                }















                if (areaSquareMeters > 0) {







                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)







                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {







                        Text("Diện tích:", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary)







                        Text(com.baoverung.app.gis.GisAreaCalculator.formatArea(areaSquareMeters, areaUnit), fontSize = 12.sp, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.primary)







                    }







                } else if (lineLengthMeters > 0) {







                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)







                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {







                        Text("Chiều dài:", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary)







                        Text(com.baoverung.app.gis.GisAreaCalculator.formatDistance(lineLengthMeters, distanceUnit), fontSize = 12.sp, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.primary)







                    }







                }







            }







        }















        Spacer(modifier = Modifier.height(32.dp))















        // Actions







        Row(







            modifier = Modifier.fillMaxWidth(),







            horizontalArrangement = Arrangement.spacedBy(12.dp)







        ) {







            Button(







                onClick = onNavigate,







                modifier = Modifier.weight(1f).height(56.dp),







                shape = RoundedCornerShape(16.dp)







            ) {







                Icon(Icons.Default.Directions, null)







                Spacer(Modifier.width(8.dp))







                Text("DẪN ĐƯỜNG", fontWeight = FontWeight.Black)







            }







            OutlinedButton(







                onClick = onClose,







                modifier = Modifier.weight(0.5f).height(56.dp),







                shape = RoundedCornerShape(16.dp)







            ) {







                Text("ĐÓNG")







            }







        }







    }







}







