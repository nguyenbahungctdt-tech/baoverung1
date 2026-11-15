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

    fun makeSeparator(top: String, bottom: String): String {
        val len = (maxOf(top.length, bottom.length) * 0.72f).toInt().coerceIn(3, 12)
        return "─".repeat(len)
    }

    // 1. Nếu đã là 3 dòng có vạch phân cách (─── hoặc --- hoặc ___): chuẩn hóa thanh nét liền ─ thanh mảnh
    if (lines.size == 3 && lines[1].all { it == '─' || it == '-' || it == '_' || it == '—' }) {
        val top = lines[0]
        val bottom = lines[2]
        return "$top\n${makeSeparator(top, bottom)}\n$bottom"
    }
    // 2. Nếu có 2 dòng -> Hàng trên và hàng dưới, chèn vạch phân cách nét liền ─ chuẩn phân số lâm nghiệp
    if (lines.size == 2) {
        val top = lines[0]
        val bottom = lines[1]
        return "$top\n${makeSeparator(top, bottom)}\n$bottom"
    }
    // 3. Nếu là 1 dòng chứa dấu gạch chéo " / " (VD: "Lô 1 / 2.5ha") -> chuyển thành nhãn kép phân số
    if (lines.size == 1 && lines[0].contains(" / ")) {
        val parts = lines[0].split(Regex("\\s+/\\s+"), limit = 2)
        if (parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank()) {
            val top = parts[0].trim()
            val bottom = parts[1].trim()
            return "$top\n${makeSeparator(top, bottom)}\n$bottom"
        }
    }
    // 4. Nhãn đơn: Giữ nguyên 1 dòng sắc nét, loại bỏ gạch nối thừa
    return trimmed.trim('-', '_', '─', ' ')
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















private fun createGpsLocationBitmap(azimuth: Float = 0f): android.graphics.Bitmap {
    val size = 128
    val bmp = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bmp)
    val center = size / 2f

    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)

    // 1. Vòng hào quang Radar mềm (Cyan/Sky Glow)
    paint.style = android.graphics.Paint.Style.FILL
    paint.color = android.graphics.Color.argb(42, 14, 165, 233)
    canvas.drawCircle(center, center, 54f, paint)

    // 2. Bóng đổ nhẹ dưới vòng trắng
    paint.color = android.graphics.Color.argb(55, 0, 0, 0)
    canvas.drawCircle(center, center + 2f, 27f, paint)

    // 3. Viền trắng tinh khiết chuẩn ArcGIS / Google Maps
    paint.color = android.graphics.Color.WHITE
    canvas.drawCircle(center, center, 25f, paint)

    // 4. Lõi xanh dương hiện đại (#0284C7)
    paint.color = android.graphics.Color.parseColor("#0284C7")
    canvas.drawCircle(center, center, 18.5f, paint)

    // 5. Tâm sáng nhỏ tinh tế
    paint.color = android.graphics.Color.argb(230, 255, 255, 255)
    canvas.drawCircle(center, center, 5.5f, paint)

    // 6. Mũi tên chỉ hướng thanh thoát (xoay theo azimuth)
    canvas.save()
    canvas.rotate(azimuth, center, center)
    val arrowPath = android.graphics.Path().apply {
        moveTo(center, 6f)
        lineTo(center - 11f, 28f)
        lineTo(center, 22f)
        lineTo(center + 11f, 28f)
        close()
    }
    paint.color = android.graphics.Color.WHITE
    paint.style = android.graphics.Paint.Style.STROKE
    paint.strokeWidth = 3.5f
    paint.strokeJoin = android.graphics.Paint.Join.ROUND
    canvas.drawPath(arrowPath, paint)

    paint.color = android.graphics.Color.parseColor("#10B981")
    paint.style = android.graphics.Paint.Style.FILL
    canvas.drawPath(arrowPath, paint)
    canvas.restore()

    return bmp
}

private fun createGpsLocationBitmapOld(): android.graphics.Bitmap {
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
    onUpdatePolygonTitle: (Long, String) -> Unit = { _, _ -> },
    onUpdateTrackTitle: (Long, String) -> Unit = { _, _ -> },
    onUpdateWaypointLocation: (Long, Double, Double) -> Unit = { _, _, _ -> },
    onMapExtractPdfGenerated: (java.io.File, com.baoverung.app.util.MapExtractData) -> Unit = { _, _ -> },
    exportDirectory: java.io.File? = null,
    onOpenMapSettings: () -> Unit = {},
    onToggleGisLayer: (GisLayerEntity) -> Unit = {},







    mapRotation: Float = 0f,







    highlightFeature: GisFeature? = null,
    isEditingFeatureVertices: Boolean = false,
    selectedVertexIndex: Int = -1,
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







    val currentOnMapChange by rememberUpdatedState(onMapChange)
    val currentOnMapClick by rememberUpdatedState(onMapClick)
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







                        currentOnMapChange(wgsPos.y, wgsPos.x, zoom, this@apply.mapRotation)







                    }







                    override fun onMapClicked(mapClickInfo: com.carto.ui.MapClickInfo) {
                        val wgsPos = proj.toWgs84(mapClickInfo.clickPos)
                        android.os.Handler(android.os.Looper.getMainLooper()).post {
                            currentOnMapClick(wgsPos.y, wgsPos.x)
                        }
                    }







                }







                







                setFocusPos(proj.fromWgs84(com.carto.core.MapPos(centerLon, centerLat)), 0f)







                setZoom(zoomLevel, 0f)







                onMapViewCreated(this)







            }







        },







        update = { mapView: com.carto.ui.MapView ->
            val _reactiveMapVisible = isMapVisible
            try {







                // Force Compose state dependency tracking for instant survey data & interactive overlay updates







                val totalGisFeatures = gisFeaturesMap.values.sumOf { it.size }







                val gisLayersHash = gisLayers.map { "${it.id}_${it.isVisible}_${it.centralMeridian}_${it.zoneDegrees}_${it.labelColumn}_${it.strokeWidth}_${it.colorMode}_${it.colorColumn}" }.hashCode()







                val _dataTrigger = waypoints.size + trackLogs.size + patrolLogs.size + floraFaunaLogs.size + naturalImpactLogs.size + polygons.size + totalGisFeatures + gisLayersHash + trackedPoints.size + previewTrackPoints.size + measurementPoints.size + compassAzimuth.toInt() + (zoomLevel * 4f).toInt() + uiSettings.hashCode()







                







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
                                        this.strokeColor = com.carto.graphics.Color(0, 0, 0, 250)
                                        this.strokeWidth = 3.2f
                                        this.fontSize = 12.5f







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

                                                    top.isNotBlank() && bottom.isNotBlank() -> formatDualLabel("$top\n$bottom")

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

                            val isManualLine = trk.category.equals("LINE", ignoreCase = true)
                            if (isManualLine && !uiSettings.showLinesGlobal) continue
                            if (!isManualLine && !uiSettings.showTracklogsGlobal) continue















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
                    if (uiSettings.showPolygonsGlobal) {
                        for (poly in polygons) {
                            if (hiddenPolygonIds.contains(poly.id)) continue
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







                    // GPS marker moved to overlaySource to always stay on top







                }







                }







                







                // Native Carto Vector Layer Synchronization for Contour Lines (Luôn phủ kín 100% màn hình theo mức Zoom)
                val cosLatContour = kotlin.math.cos(Math.toRadians(centerLat)).coerceAtLeast(0.1)
                val metersPerPxContour = 156543.03392 * cosLatContour / 2.0.pow(mapView.zoom.toDouble())
                val diagPxContour = kotlin.math.hypot(mapView.width.toDouble().coerceAtLeast(1080.0), mapView.height.toDouble().coerceAtLeast(2200.0))
                val dynamicContourRadiusKm = ((diagPxContour * 0.55 * metersPerPxContour) / 1000.0 * 1.45).coerceIn(2.0, 90.0)
                val zoomBucketContour = mapView.zoom.toInt()
                val currentContourSig = "$showContourLines|$contourInterval|$showContourLabels|$contourOpacity|$zoomBucketContour"
                val contourCenterDist = kotlin.math.hypot(centerLat - lastContourLatState.doubleValue, centerLon - lastContourLonState.doubleValue)
                val panThresholdDeg = (dynamicContourRadiusKm / 111.32) * 0.35
                val shouldRegenerateContours = (currentContourSig != lastContourSignatureState.value) ||
                        (showContourLines && contourCenterDist > panThresholdDeg)

                if (shouldRegenerateContours) {
                    lastContourSignatureState.value = currentContourSig
                    lastContourLatState.doubleValue = centerLat
                    lastContourLonState.doubleValue = centerLon

                    contourVectorSourceState.value?.let { contourSource ->
                        contourSource.clear()
                        if (showContourLines) {
                            val contours = com.baoverung.app.gis.ContourLayerManager.generateContourLinesForBounds(
                                centerLat, centerLon, radiusKm = dynamicContourRadiusKm, intervalMeters = contourInterval, context = mapView.context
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
                                color = com.carto.graphics.Color(14, 165, 233, 28) // Sky Blue Radar Ring
                                lineStyle = com.carto.styles.LineStyleBuilder().apply {
                                    color = com.carto.graphics.Color(56, 189, 248, 165)
                                    width = 1.5f
                                }.buildStyle()
                            }.buildStyle()







                            overlaySource.add(com.carto.vectorelements.Polygon(ringPosVec, googleBlueFillStyle))







                        }















                        // 5b. Hình quạt định hướng 45° chuyên nghiệp (vị trí đứng nằm chính xác ở góc nhọn)
                        if (uiSettings.showViewAngle) {
                            val sweepAngle = 45f
                            val startAngle = compassAzimuth - (sweepAngle / 2f)
                            val endAngle = compassAzimuth + (sweepAngle / 2f)
                            val cosLatSafe = kotlin.math.cos(Math.toRadians(currentLocation.latitude)).coerceAtLeast(0.01)
                            val metersPerPx = 156543.03392 * cosLatSafe / 2.0.pow(zoomLevel.toDouble())
                            val radiusMeters = (metersPerPx * 95.0).coerceAtLeast(1.0)
                            val innerRadiusMeters = radiusMeters * 0.56
                            val apexPos = proj.fromWgs84(com.carto.core.MapPos(currentLocation.longitude, currentLocation.latitude))

                            fun buildSectorVec(rMeters: Double): com.carto.core.MapPosVector {
                                val vec = com.carto.core.MapPosVector()
                                vec.add(apexPos)
                                for (step in 0..14) {
                                    val angleDeg = startAngle + (step.toFloat() / 14f) * sweepAngle
                                    val angleRad = Math.toRadians(angleDeg.toDouble())
                                    val dLat = rMeters * kotlin.math.cos(angleRad) * latMetersToDeg
                                    val dLon = rMeters * kotlin.math.sin(angleRad) * lonMetersToDeg
                                    vec.add(proj.fromWgs84(com.carto.core.MapPos(currentLocation.longitude + dLon, currentLocation.latitude + dLat)))
                                }
                                vec.add(apexPos)
                                return vec
                            }

                            val outerPolyVec = buildSectorVec(radiusMeters)
                            val outerConeStyle = com.carto.styles.PolygonStyleBuilder().apply {
                                color = com.carto.graphics.Color(14, 165, 233, 42)
                            }.buildStyle()
                            overlaySource.add(com.carto.vectorelements.Polygon(outerPolyVec, outerConeStyle))

                            val innerPolyVec = buildSectorVec(innerRadiusMeters)
                            val innerConeStyle = com.carto.styles.PolygonStyleBuilder().apply {
                                color = com.carto.graphics.Color(56, 189, 248, 72)
                            }.buildStyle()
                            overlaySource.add(com.carto.vectorelements.Polygon(innerPolyVec, innerConeStyle))

                            // Hai cạnh biên 45° sắc nét xuất phát từ góc nhọn (vị trí đứng)
                            val edgeLineStyle = com.carto.styles.LineStyleBuilder().apply {
                                color = com.carto.graphics.Color(56, 189, 248, 175)
                                width = 1.6f
                            }.buildStyle()
                            listOf(startAngle, endAngle).forEach { edgeDeg ->
                                val edgeRad = Math.toRadians(edgeDeg.toDouble())
                                val edgePos = proj.fromWgs84(
                                    com.carto.core.MapPos(
                                        currentLocation.longitude + radiusMeters * kotlin.math.sin(edgeRad) * lonMetersToDeg,
                                        currentLocation.latitude + radiusMeters * kotlin.math.cos(edgeRad) * latMetersToDeg
                                    )
                                )
                                val edgeVec = com.carto.core.MapPosVector().apply {
                                    add(apexPos)
                                    add(edgePos)
                                }
                                overlaySource.add(com.carto.vectorelements.Line(edgeVec, edgeLineStyle))
                            }

                            // Tia trục trung tâm hướng nhìn từ góc nhọn
                            val centerRad = Math.toRadians(compassAzimuth.toDouble())
                            val centerEndPos = proj.fromWgs84(
                                com.carto.core.MapPos(
                                    currentLocation.longitude + radiusMeters * 0.92 * kotlin.math.sin(centerRad) * lonMetersToDeg,
                                    currentLocation.latitude + radiusMeters * 0.92 * kotlin.math.cos(centerRad) * latMetersToDeg
                                )
                            )
                            val centerAxisVec = com.carto.core.MapPosVector().apply {
                                add(apexPos)
                                add(centerEndPos)
                            }
                            val centerAxisStyle = com.carto.styles.LineStyleBuilder().apply {
                                color = com.carto.graphics.Color(52, 211, 153, 210)
                                width = 1.8f
                            }.buildStyle()
                            overlaySource.add(com.carto.vectorelements.Line(centerAxisVec, centerAxisStyle))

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
                                color = com.carto.graphics.Color(0, 229, 255, 215)
                                width = 2.2f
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
                                color = com.carto.graphics.Color(239, 68, 68, 225)
                                width = 2.2f
                            }.buildStyle()















                            overlaySource.add(com.carto.vectorelements.Line(compassPosVec, compassLineStyle))







                        }







                    }


                    // 5e. Topmost GPS Location & Direction Indicator (Luôn nổi trên cùng, không bị che bởi GIS)
                    if (currentLocation != null && !currentLocation.latitude.isNaN() && !currentLocation.longitude.isNaN() && currentLocation.latitude != 0.0) {
                        try {
                            val gpsPos = proj.fromWgs84(com.carto.core.MapPos(currentLocation.longitude, currentLocation.latitude))
                            val gpsBmp = com.carto.utils.BitmapUtils.createBitmapFromAndroidBitmap(createGpsLocationBitmap(compassAzimuth))
                            val gpsMarkerStyle = com.carto.styles.MarkerStyleBuilder().apply {
                                bitmap = gpsBmp
                                size = 44f
                                anchorPointX = 0f
                                anchorPointY = 0f
                            }.buildStyle()
                            overlaySource.add(com.carto.vectorelements.Marker(gpsPos, gpsMarkerStyle))
                        } catch (_: Throwable) {
                            try {
                                val gpsPos = proj.fromWgs84(com.carto.core.MapPos(currentLocation.longitude, currentLocation.latitude))
                                val gpsPointStyle = com.carto.styles.PointStyleBuilder().apply {
                                    color = com.carto.graphics.Color(0, 230, 118, 255)
                                    size = 26f
                                }.buildStyle()
                                overlaySource.add(com.carto.vectorelements.Point(gpsPos, gpsPointStyle))
                            } catch (_: Throwable) {}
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

                                            // CHỈ HIỂN THỊ CÁC NÚT ĐỈNH KHI ĐANG Ở CHẾ ĐỘ SỬA ĐỈNH
                                            if (isEditingFeatureVertices) {
                                                val normalVertexStyle = com.carto.styles.PointStyleBuilder().apply {
                                                    color = com.carto.graphics.Color(255, 255, 255, 255)
                                                    size = 15.0f
                                                }.buildStyle()
                                                val normalVertexRingStyle = com.carto.styles.PointStyleBuilder().apply {
                                                    color = com.carto.graphics.Color(0, 229, 255, 255)
                                                    size = 22.0f
                                                }.buildStyle()
                                                val selVertexStyle = com.carto.styles.PointStyleBuilder().apply {
                                                    color = com.carto.graphics.Color(255, 23, 68, 255) // Đỏ Neon
                                                    size = 19.0f
                                                }.buildStyle()
                                                val selVertexRingStyle = com.carto.styles.PointStyleBuilder().apply {
                                                    color = com.carto.graphics.Color(255, 255, 255, 255)
                                                    size = 28.0f
                                                }.buildStyle()
                                                val midPointStyle = com.carto.styles.PointStyleBuilder().apply {
                                                    color = com.carto.graphics.Color(251, 191, 36, 230) // Điểm giữa thêm đỉnh (Vàng cam)
                                                    size = 10.0f
                                                }.buildStyle()

                                                val numPts = polyPosVec.size().toInt()
                                                for (i in 0 until numPts) {
                                                    val pos = polyPosVec.get(i)
                                                    if (i == selectedVertexIndex) {
                                                        overlaySource.add(com.carto.vectorelements.Point(pos, selVertexRingStyle))
                                                        overlaySource.add(com.carto.vectorelements.Point(pos, selVertexStyle))
                                                    } else {
                                                        overlaySource.add(com.carto.vectorelements.Point(pos, normalVertexRingStyle))
                                                        overlaySource.add(com.carto.vectorelements.Point(pos, normalVertexStyle))
                                                    }
                                                    val lblStyle = com.carto.styles.TextStyleBuilder().apply {
                                                        color = if (i == selectedVertexIndex) com.carto.graphics.Color(255, 235, 59, 255) else com.carto.graphics.Color(255, 255, 255, 255)
                                                        strokeColor = com.carto.graphics.Color(15, 23, 42, 255)
                                                        strokeWidth = 3.0f
                                                        fontSize = 11f
                                                        anchorPointY = -1.2f
                                                    }.buildStyle()
                                                    overlaySource.add(com.carto.vectorelements.Text(pos, lblStyle, "${i + 1}"))
                                                    // Thêm chốt trung điểm giữa 2 đỉnh kề nhau để chạm vào là thêm đỉnh mới
                                                    val nextPos = polyPosVec.get((i + 1) % numPts)
                                                    val midPos = com.carto.core.MapPos((pos.x + nextPos.x) / 2.0, (pos.y + nextPos.y) / 2.0)
                                                    overlaySource.add(com.carto.vectorelements.Point(midPos, midPointStyle))
                                                }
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

                                            if (isEditingFeatureVertices) {
                                                val normalV = com.carto.styles.PointStyleBuilder().apply { color = com.carto.graphics.Color(255, 255, 255, 255); size = 15.0f }.buildStyle()
                                                val normalR = com.carto.styles.PointStyleBuilder().apply { color = com.carto.graphics.Color(0, 229, 255, 255); size = 22.0f }.buildStyle()
                                                val selV = com.carto.styles.PointStyleBuilder().apply { color = com.carto.graphics.Color(255, 23, 68, 255); size = 19.0f }.buildStyle()
                                                val selR = com.carto.styles.PointStyleBuilder().apply { color = com.carto.graphics.Color(255, 255, 255, 255); size = 28.0f }.buildStyle()
                                                val numPts = linePosVec.size().toInt()
                                                for (i in 0 until numPts) {
                                                    val pos = linePosVec.get(i)
                                                    if (i == selectedVertexIndex) {
                                                        overlaySource.add(com.carto.vectorelements.Point(pos, selR))
                                                        overlaySource.add(com.carto.vectorelements.Point(pos, selV))
                                                    } else {
                                                        overlaySource.add(com.carto.vectorelements.Point(pos, normalR))
                                                        overlaySource.add(com.carto.vectorelements.Point(pos, normalV))
                                                    }
                                                    val lblStyle = com.carto.styles.TextStyleBuilder().apply {
                                                        color = if (i == selectedVertexIndex) com.carto.graphics.Color(255, 235, 59, 255) else com.carto.graphics.Color(255, 255, 255, 255)
                                                        strokeColor = com.carto.graphics.Color(15, 23, 42, 255)
                                                        strokeWidth = 3.0f
                                                        fontSize = 11f
                                                        anchorPointY = -1.2f
                                                    }.buildStyle()
                                                    overlaySource.add(com.carto.vectorelements.Text(pos, lblStyle, "${i + 1}"))
                                                }
                                            }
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
    isActivated: Boolean = true,
    onRequireActivation: (String) -> Unit = {},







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
    onUpdatePolygonTitle: (Long, String) -> Unit = { _, _ -> },
    onUpdateTrackTitle: (Long, String) -> Unit = { _, _ -> },
    onUpdateWaypointLocation: (Long, Double, Double) -> Unit = { _, _, _ -> },
    onMapExtractPdfGenerated: (java.io.File, com.baoverung.app.util.MapExtractData) -> Unit = { _, _ -> },
    exportDirectory: java.io.File? = null,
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
    var selectedCandidateForAction by remember { mutableStateOf<MapClickCandidate?>(null) }
    var showFeatureDetailDialog by remember { mutableStateOf(false) }
    var showMapExtractDialog by remember { mutableStateOf(false) }
    var showEditInfoDialog by remember { mutableStateOf(false) }
    var isEditingFeatureVertices by remember { mutableStateOf(false) }
    var editingFeaturePoints by remember { mutableStateOf<List<GpsPoint>>(emptyList()) }
    var selectedVertexIndex by remember { mutableStateOf(-1) }
    var editingFeatureHistory by remember { mutableStateOf<List<List<GpsPoint>>>(emptyList()) }

    var multiClickCandidates by remember { mutableStateOf<List<MapClickCandidate>?>(null) }







    var showMapSourceMenu by remember { mutableStateOf(false) }







    var hasCenteredOnFirstLocation by remember { mutableStateOf(false) }















    val currentGisFeaturesMap by rememberUpdatedState(gisFeaturesMap)
    val currentGisLayers by rememberUpdatedState(gisLayers)
    val currentPolygons by rememberUpdatedState(polygons)
    val currentTrackLogs by rememberUpdatedState(trackLogs)
    val currentWaypoints by rememberUpdatedState(waypoints)
    val currentPatrolLogs by rememberUpdatedState(patrolLogs)
    val currentFloraFaunaLogs by rememberUpdatedState(floraFaunaLogs)
    val currentNaturalImpactLogs by rememberUpdatedState(naturalImpactLogs)
    val currentHiddenPolygonIds by rememberUpdatedState(hiddenPolygonIds)
    val currentHiddenTrackLogIds by rememberUpdatedState(hiddenTrackLogIds)
    val currentHiddenWaypointIds by rememberUpdatedState(hiddenWaypointIds)
    val currentHiddenPatrolLogIds by rememberUpdatedState(hiddenPatrolLogIds)
    val currentHiddenFloraFaunaIds by rememberUpdatedState(hiddenFloraFaunaIds)
    val currentHiddenNaturalImpactIds by rememberUpdatedState(hiddenNaturalImpactIds)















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







    val isReadOnly = userSession.permissions == "VIEW_ONLY"







    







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
                isEditingFeatureVertices = isEditingFeatureVertices,
                selectedVertexIndex = selectedVertexIndex,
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
                    val mv = cartoMapView
                    val mvProj = mv?.options?.baseProjection
                    val density = context.resources.displayMetrics.density.coerceAtLeast(1f)
                    val clickScreen = if (mv != null && mvProj != null) {
                        try { mv.mapToScreen(mvProj.fromWgs84(com.carto.core.MapPos(clickLon, clickLat))) } catch (_: Exception) { null }
                    } else null
                    val cosLat = kotlin.math.cos(Math.toRadians(clickedPt.latitude)).coerceAtLeast(0.01)
                    val metersPerPixel = 156543.03392 * cosLat / 2.0.pow(currentZoomLevel.toDouble())
                    val metersPerDp: Double = if (clickScreen != null && mv != null && mvProj != null) {
                        try {
                            val samplePx = 30f * density
                            val offsetMapPos = mv.screenToMap(com.carto.core.ScreenPos(clickScreen.x + samplePx, clickScreen.y))
                            val offsetWgs = mvProj.toWgs84(offsetMapPos)
                            val distM = com.baoverung.app.gis.GisAreaCalculator.calculateDistance(clickLat, clickLon, offsetWgs.y, offsetWgs.x)
                            if (distM > 0.0 && distM.isFinite()) distM / 30.0 else metersPerPixel
                        } catch (_: Exception) {
                            metersPerPixel
                        }
                    } else {
                        metersPerPixel
                    }
                    val pointTouchMeters = (metersPerDp * 34.0).coerceIn(4.0, 200.0)
                    val lineTouchMeters = (metersPerDp * 28.0).coerceIn(3.5, 160.0)
                    val polyEdgeTouchMeters = (metersPerDp * 10.0).coerceIn(2.0, 45.0)
                    val fallbackTouchMeters = pointTouchMeters

                    fun pointDistDp(lat: Double, lon: Double): Float {
                        val d = com.baoverung.app.gis.GisAreaCalculator.calculateDistance(clickLat, clickLon, lat, lon)
                        return (d / metersPerDp.coerceAtLeast(0.01)).toFloat()
                    }

                    fun segmentDistDp(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Float {
                        val d = com.baoverung.app.util.GeometryUtils.distToSegmentMetersDouble(clickLat, clickLon, lat1, lon1, lat2, lon2)
                        return (d / metersPerDp.coerceAtLeast(0.01)).toFloat()
                    }

                    // A. NẾU ĐANG TRONG CHẾ ĐỘ SỬA ĐỈNH -> CHỌN ĐỈNH HOẶC THÊM ĐỈNH TRUNG ĐIỂM (KHÔNG TỰ DỜI NHẦM KHI CHẠM HỤT)
                    if (isEditingFeatureVertices && editingFeaturePoints.isNotEmpty()) {
                        // 1. Chạm vào 1 đỉnh hiện có -> Chọn đỉnh đó (bán kính 26dp chuẩn ngón tay ở mọi mức zoom)
                        var hitVertexIdx = -1
                        var bestDistDp = Float.MAX_VALUE
                        editingFeaturePoints.forEachIndexed { idx, pt ->
                            val dp = pointDistDp(pt.latitude, pt.longitude)
                            if (dp <= 26f && dp < bestDistDp) {
                                bestDistDp = dp
                                hitVertexIdx = idx
                            }
                        }
                        if (hitVertexIdx != -1) {
                            selectedVertexIndex = hitVertexIdx
                            android.widget.Toast.makeText(context, "Đã chọn đỉnh #${hitVertexIdx + 1}. Đưa tâm tới vị trí mới rồi nhấn DỜI ĐẾN TÂM.", android.widget.Toast.LENGTH_SHORT).show()
                        } else {
                            // 2. Chạm vào trung điểm giữa 2 đỉnh -> Chèn đỉnh mới (bán kính 20dp)
                            val numPts = editingFeaturePoints.size
                            val isPoly = selectedFeature?.shapeType == GisShapeType.POLYGON
                            val segLimit = if (isPoly) numPts else (numPts - 1).coerceAtLeast(0)
                            var insertAfter = -1
                            for (i in 0 until segLimit) {
                                val p1 = editingFeaturePoints[i]
                                val p2 = editingFeaturePoints[(i + 1) % numPts]
                                if (segmentDistDp(p1.latitude, p1.longitude, p2.latitude, p2.longitude) <= 20f) {
                                    insertAfter = i
                                    break
                                }
                            }
                            if (insertAfter != -1) {
                                editingFeatureHistory = editingFeatureHistory + listOf(editingFeaturePoints)
                                val newPts = editingFeaturePoints.toMutableList()
                                newPts.add(insertAfter + 1, clickedPt)
                                editingFeaturePoints = newPts
                                selectedVertexIndex = insertAfter + 1
                                selectedFeature = selectedFeature?.copy(points = newPts)
                                android.widget.Toast.makeText(context, "Đã thêm đỉnh #${insertAfter + 2}", android.widget.Toast.LENGTH_SHORT).show()
                            } else {
                                android.widget.Toast.makeText(context, "Hãy chạm đúng đỉnh cần sửa hoặc dùng nút ◀ ▶ / DỜI ĐẾN TÂM.", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        }
                    } else if (measurementMode != MeasurementMode.NONE) {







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







                        val touchDegTolerance = (fallbackTouchMeters / (111320.0 * cosLat)).coerceAtLeast(0.0005)















                        val candidates = mutableListOf<MapClickCandidate>()















                        // 1. Quét tìm các đối tượng GIS







                        for ((layerId, features) in currentGisFeaturesMap) {







                            val currentLayer = currentGisLayers.find { it.id == layerId }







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
                                        if (com.baoverung.app.gis.GisAreaCalculator.calculateDistance(clickLat, clickLon, p.latitude, p.longitude) <= pointTouchMeters) {
                                            isHit = true
                                        }
                                    }

                                    GisShapeType.LINE -> {
                                        // Kiểm tra click vào chính giữa nếu là đường polyline thực sự khép kín (lô rừng trong CAD/DGN)
                                        val isClosedLine = pts.size >= 4 && com.baoverung.app.gis.GisAreaCalculator.calculateDistance(
                                            pts.first().latitude, pts.first().longitude,
                                            pts.last().latitude, pts.last().longitude
                                        ) <= 5.0
                                        if (isClosedLine && com.baoverung.app.util.GeometryUtils.isPointInPolygonDouble(clickedPt.latitude, clickedPt.longitude, pts)) {
                                            isHit = true
                                        } else for (i in 0 until pts.size - 1) {
                                            if (com.baoverung.app.util.GeometryUtils.distToSegmentMetersDouble(clickLat, clickLon, pts[i].latitude, pts[i].longitude, pts[i + 1].latitude, pts[i + 1].longitude) <= lineTouchMeters) {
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
                                                if (com.baoverung.app.util.GeometryUtils.distToSegmentMetersDouble(clickLat, clickLon, p1.latitude, p1.longitude, p2.latitude, p2.longitude) <= polyEdgeTouchMeters) {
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
                            if (currentHiddenWaypointIds.contains(wp.id)) continue
                            if (com.baoverung.app.gis.GisAreaCalculator.calculateDistance(clickLat, clickLon, wp.latitude, wp.longitude) <= pointTouchMeters) {
                                candidates.add(MapClickCandidate.Waypoint(wp))
                            }
                        }

                        // 3. Quét tìm các Patrol Log tuần tra
                        for (pl in currentPatrolLogs) {
                            if (currentHiddenPatrolLogIds.contains(pl.id)) continue
                            if (com.baoverung.app.gis.GisAreaCalculator.calculateDistance(clickLat, clickLon, pl.latitude, pl.longitude) <= pointTouchMeters) {
                                candidates.add(MapClickCandidate.Patrol(pl))
                            }
                        }

                        // 4. Quét tìm các Tuyến đường Tracklog
                        for (trk in currentTrackLogs) {
                            if (currentHiddenTrackLogIds.contains(trk.id)) continue
                            val pts = trk.fullPoints
                            if (pts.size < 2) continue
                            for (i in 0 until pts.size - 1) {
                                if (com.baoverung.app.util.GeometryUtils.distToSegmentMetersDouble(clickLat, clickLon, pts[i].latitude, pts[i].longitude, pts[i + 1].latitude, pts[i + 1].longitude) <= lineTouchMeters) {
                                    candidates.add(MapClickCandidate.Track(trk))
                                    break
                                }
                            }
                        }

                        // 5. Quét tìm các Vùng Polygon
                        for (poly in currentPolygons) {
                            if (currentHiddenPolygonIds.contains(poly.id)) continue
                            if (poly.points.size < 3) continue
                            var hitPoly = com.baoverung.app.util.GeometryUtils.isPointInPolygonDouble(clickedPt.latitude, clickedPt.longitude, poly.points)
                            if (!hitPoly) {
                                val pts = poly.points
                                val segCount = pts.size
                                for (i in 0 until segCount) {
                                    val p1 = pts[i]
                                    val p2 = pts[(i + 1) % segCount]
                                    if (com.baoverung.app.util.GeometryUtils.distToSegmentMetersDouble(clickLat, clickLon, p1.latitude, p1.longitude, p2.latitude, p2.longitude) <= polyEdgeTouchMeters) {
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
                            if (currentHiddenFloraFaunaIds.contains(ff.id)) continue
                            if (com.baoverung.app.gis.GisAreaCalculator.calculateDistance(clickLat, clickLon, ff.latitude, ff.longitude) <= pointTouchMeters) {
                                candidates.add(MapClickCandidate.FloraFauna(ff))
                            }
                        }

                        // 7. Quét tìm các điểm Tác động tự nhiên
                        for (ni in currentNaturalImpactLogs) {
                            if (currentHiddenNaturalImpactIds.contains(ni.id)) continue
                            if (com.baoverung.app.gis.GisAreaCalculator.calculateDistance(clickLat, clickLon, ni.latitude, ni.longitude) <= pointTouchMeters) {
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







                        android.util.Log.d(
                            "MapHitTest",
                            "click=($clickLat,$clickLon) zoom=$currentZoomLevel screen=(${clickScreen?.x},${clickScreen?.y}) density=$density hits=${sortedCandidates.size}"
                        )
                        if (sortedCandidates.isEmpty()) {
                            selectedFeature = null
                            selectedCandidateForAction = null
                            selectedWaypointForDetail = null
                            selectedPatrolForDetail = null
                            selectedFloraFaunaForDetail = null
                            selectedNaturalImpactForDetail = null
                            isEditingFeatureVertices = false
                            selectedVertexIndex = -1
                        } else {
                            // Nếu có từ 2 đối tượng trở lên khớp tại vị trí chạm -> Luôn hiện hộp thoại lựa chọn
                            if (sortedCandidates.size >= 2) {
                                multiClickCandidates = sortedCandidates.take(10)
                            } else {
                                // TỰ ĐỘNG CHỌN NGAY ĐỐI TƯỢNG CỤ THỂ NHẤT (DIỆN TÍCH NHỎ NHẤT / INNERMOST PARCEL) VÀ PHÁT SÁNG NGAY
                                val chosen = sortedCandidates.first()
                                selectedCandidateForAction = chosen
                                isEditingFeatureVertices = false
                                selectedVertexIndex = -1
                                when (chosen) {
                                is MapClickCandidate.Gis -> {
                                    selectedFeature = chosen.feature
                                }
                                is MapClickCandidate.Waypoint -> {
                                    selectedWaypointForDetail = chosen.entity
                                }
                                is MapClickCandidate.Patrol -> {
                                    selectedPatrolForDetail = chosen.entity
                                }
                                is MapClickCandidate.Track -> {
                                    val trk = chosen.trk
                                    val trkPts = trk.fullPoints.ifEmpty { trk.sampledPoints }
                                    selectedFeature = GisFeature(
                                        id = "track_${trk.id}",
                                        layerId = -2L,
                                        shapeType = GisShapeType.LINE,
                                        points = trkPts,
                                        attributes = mapOf(
                                            "Tên đường / Tracklog" to trk.title,
                                            "Chiều dài (m)" to String.format(java.util.Locale.US, "%.1f", trk.totalDistanceMeters)
                                        ),
                                        centroidLat = trkPts.firstOrNull()?.latitude ?: 0.0,
                                        centroidLon = trkPts.firstOrNull()?.longitude ?: 0.0
                                    )
                                }
                                is MapClickCandidate.Polygon -> {
                                    val poly = chosen.poly
                                    selectedFeature = GisFeature(
                                        id = "poly_${poly.id}",
                                        layerId = -1L,
                                        shapeType = GisShapeType.POLYGON,
                                        points = poly.points,
                                        attributes = mapOf(
                                            "Tên vùng" to poly.title,
                                            "Tiểu khu" to poly.compartment,
                                            "Khoảnh" to poly.subCompartment,
                                            "Lô" to poly.plot,
                                            "Loại rừng" to poly.forestCategory,
                                            "Chủ rừng" to poly.forestOwner
                                        ),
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
                            }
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







                    if (showMapSourceMenu) {
                        androidx.compose.ui.window.Dialog(onDismissRequest = { showMapSourceMenu = false }) {
                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = Color(0xFF0F172A),
                                border = androidx.compose.foundation.BorderStroke(1.2.dp, Color(0xFF10B981)),
                                shadowElevation = 16.dp,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Icon(Icons.Default.Public, contentDescription = null, tint = Color(0xFF34D399), modifier = Modifier.size(20.dp))
                                            Text("CHỌN BẢN ĐỒ NỀN / VỆ TINH", fontSize = 13.sp, fontWeight = FontWeight.Black, color = Color.White)
                                        }
                                        IconButton(onClick = { showMapSourceMenu = false }, modifier = Modifier.size(28.dp)) {
                                            Icon(Icons.Default.Close, contentDescription = "Đóng", tint = Color(0xFF94A3B8), modifier = Modifier.size(18.dp))
                                        }
                                    }

                                    val mapSources = listOf(
                                        Triple("Google Satellite", "Ảnh vệ tinh Google", "Ảnh chụp vệ tinh độ phân giải cao"),
                                        Triple("Google Hybrid", "Vệ tinh + Địa danh", "Ảnh vệ tinh kèm tên đường, địa giới"),
                                        Triple("Google Street Map", "Bản đồ đường bộ", "Bản đồ giao thông, sông suối rõ nét"),
                                        Triple("Esri World Imagery", "Ảnh vệ tinh Esri", "Nguồn ảnh vệ tinh ArcGIS toàn cầu"),
                                        Triple("OpenStreetMap", "Bản đồ OSM", "Bản đồ địa hình & đường mòn cộng đồng")
                                    )

                                    mapSources.forEach { (key, title, desc) ->
                                        val isSelected = selectedMapSource == key
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = if (isSelected) Color(0x2910B981) else Color(0xFF1E293B),
                                            border = androidx.compose.foundation.BorderStroke(
                                                1.dp,
                                                if (isSelected) Color(0xFF10B981) else Color(0xFF334155)
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    onSelectMapSource(key)
                                                    showMapSourceMenu = false
                                                }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Surface(
                                                    shape = CircleShape,
                                                    color = if (isSelected) Color(0xFF10B981) else Color(0xFF334155),
                                                    modifier = Modifier.size(34.dp)
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Icon(
                                                            imageVector = if (key.contains("Satellite") || key.contains("Imagery")) Icons.Default.SatelliteAlt else if (key.contains("Hybrid")) Icons.Default.Layers else Icons.Default.Map,
                                                            contentDescription = null,
                                                            tint = Color.White,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                }
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(title, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                                    Text(desc, fontSize = 10.5.sp, color = Color(0xFF94A3B8))
                                                }
                                                if (isSelected) {
                                                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF34D399), modifier = Modifier.size(20.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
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
                color = Color(0xEE0F172A),
                tonalElevation = 12.dp,
                border = BorderStroke(1.5.dp, if (isCurrentArea) Color(0xFF10B981) else Color(0xFF38BDF8))
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Bộ chuyển đổi qua lại Khoảng cách <-> Diện tích ngay trong hộp thoại đo vẽ
                    if (measurementMode != MeasurementMode.MAP_DOWNLOAD) {
                        val isGpxMode = measurementMode == MeasurementMode.GPX_DISTANCE || measurementMode == MeasurementMode.GPX_AREA
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFF1E293B),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(modifier = Modifier.padding(3.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Surface(
                                    shape = RoundedCornerShape(9.dp),
                                    color = if (!isCurrentArea) Color(0xFF0284C7) else Color.Transparent,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable {
                                            onSetMeasurementMode(if (isGpxMode) MeasurementMode.GPX_DISTANCE else MeasurementMode.DISTANCE)
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(vertical = 6.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.Straighten, contentDescription = null, tint = if (!isCurrentArea) Color.White else Color(0xFF94A3B8), modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(5.dp))
                                        Text("KHOẢNG CÁCH", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = if (!isCurrentArea) Color.White else Color(0xFFCBD5E1))
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(9.dp),
                                    color = if (isCurrentArea) Color(0xFF10B981) else Color.Transparent,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable {
                                            onSetMeasurementMode(if (isGpxMode) MeasurementMode.GPX_AREA else MeasurementMode.AREA)
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(vertical = 6.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.SquareFoot, contentDescription = null, tint = if (isCurrentArea) Color.White else Color(0xFF94A3B8), modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(5.dp))
                                        Text("DIỆN TÍCH (VÙNG)", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = if (isCurrentArea) Color.White else Color(0xFFCBD5E1))
                                    }
                                }
                            }
                        }
                    }

                    val lastSegDist = when {
                        measurementPoints.size >= 2 -> {
                            val pPrev = measurementPoints[measurementPoints.size - 2]
                            val pLast = measurementPoints.last()
                            GisAreaCalculator.calculateDistance(pPrev.latitude, pPrev.longitude, pLast.latitude, pLast.longitude)
                        }
                        measurementPoints.size == 1 -> {
                            val pFirst = measurementPoints.first()
                            GisAreaCalculator.calculateDistance(pFirst.latitude, pFirst.longitude, centerLat, centerLon)
                        }
                        else -> 0.0
                    }
                    val lastSegLabel = if (measurementPoints.size >= 2) "Đoạn mới" else "Tới tâm"
                    val accentColor = if (isCurrentArea) Color(0xFF10B981) else Color(0xFF38BDF8)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f).padding(end = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = if (!isCurrentArea) "TỔNG KHOẢNG CÁCH" else "DIỆN TÍCH ĐO ĐẠC",
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                color = accentColor,
                                letterSpacing = 0.6.sp
                            )

                            if (!isCurrentArea) {
                                Text(
                                    GisAreaCalculator.formatDistance(dist, uiSettings.distanceUnit),
                                    fontWeight = FontWeight.Black,
                                    fontSize = 21.sp,
                                    color = Color.White,
                                    maxLines = 1
                                )
                            } else {
                                val areaFormatted = GisAreaCalculator.formatArea(areaM2, uiSettings.areaUnit)
                                Text(
                                    areaFormatted,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 21.sp,
                                    color = Color(0xFF34D399),
                                    maxLines = 1
                                )
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.horizontalScroll(rememberScrollState())
                            ) {
                                if (measurementPoints.isNotEmpty()) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = Color(0xFF1E293B),
                                        border = BorderStroke(0.6.dp, Color(0xFF38BDF8).copy(alpha = 0.45f))
                                    ) {
                                        Text(
                                            "$lastSegLabel: ${GisAreaCalculator.formatDistance(lastSegDist, uiSettings.distanceUnit)}",
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF7DD3FC),
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            maxLines = 1
                                        )
                                    }
                                }
                                if (isCurrentArea && measurementPoints.size >= 2) {
                                    val perimM = GisAreaCalculator.calculatePolygonPerimeter(measurementPoints)
                                    Text(
                                        "Chu vi: ${GisAreaCalculator.formatDistance(perimM, uiSettings.distanceUnit)}",
                                        fontSize = 10.5.sp,
                                        color = Color(0xFFCBD5E1),
                                        maxLines = 1
                                    )
                                }
                                Text(
                                    "${measurementPoints.size} điểm",
                                    fontSize = 10.5.sp,
                                    color = Color(0xFF94A3B8),
                                    maxLines = 1
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFF1E293B),
                            border = BorderStroke(0.8.dp, Color(0xFF334155))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 3.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(1.dp)
                            ) {
                                IconButton(
                                    onClick = { onAddMeasurementPoint(GpsPoint(latitude = centerLat, longitude = centerLon)) },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Default.AddLocationAlt, "Thêm điểm tại tâm ngắm", tint = Color(0xFF34D399), modifier = Modifier.size(18.dp))
                                }

                                val canSaveMeasurement = if (isCurrentArea) measurementPoints.size >= 3 else measurementPoints.size >= 2
                                if (canSaveMeasurement) {
                                    IconButton(
                                        onClick = { onSaveManualTrack("") },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(Icons.Default.Save, "Lưu đối tượng", tint = Color(0xFF38BDF8), modifier = Modifier.size(18.dp))
                                    }
                                }

                                if (selectedMeasurementPointIndex != -1) {
                                    IconButton(
                                        onClick = {
                                            onDeleteMeasurementPoint(selectedMeasurementPointIndex)
                                            selectedMeasurementPointIndex = -1
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(Icons.Default.RemoveCircle, "Xóa điểm đang chọn", tint = Color(0xFFF87171), modifier = Modifier.size(18.dp))
                                    }
                                }

                                IconButton(
                                    onClick = onUndoMeasurementPoint,
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Default.Undo, "Hoàn tác", tint = Color(0xFF93C5FD), modifier = Modifier.size(18.dp))
                                }

                                IconButton(
                                    onClick = onClearMeasurement,
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Default.Delete, "Xóa điểm đo", tint = Color(0xFFF87171), modifier = Modifier.size(18.dp))
                                }

                                IconButton(
                                    onClick = {
                                        onClearMeasurement()
                                        onSetMeasurementMode(MeasurementMode.NONE)
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Default.Close, "Hủy đo vẽ", tint = Color.White, modifier = Modifier.size(18.dp))
                                }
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















        val isReadOnly = userSession.permissions == "VIEW_ONLY"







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
                            onSetMeasurementMode(if (isDistMeasure || isAreaMeasure) MeasurementMode.NONE else MeasurementMode.DISTANCE)
                            isSurveyMenuExpanded = false
                        }, modifier = Modifier.size(44.dp)) {
                            androidx.compose.foundation.Image(
                                bitmap = measureDistToolBitmap,
                                contentDescription = "Đo vẽ khoảng cách & diện tích",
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







                                                is MapClickCandidate.Gis -> {
                                selectedFeature = chosen.feature
                                selectedCandidateForAction = chosen
                            }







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
















    // =========================================================================
    // KHỐI HÀNH ĐỘNG 4 ICON NỔI + SỬA ĐỈNH + TRÍCH LỤC + XEM CHI TIẾT
    // =========================================================================
    if (selectedFeature != null) {
        val currentFeature = selectedFeature!!
        val isSurveyPolygon = currentFeature.id.startsWith("poly_") || currentFeature.layerId == -1L
        val isSurveyTrack = currentFeature.id.startsWith("track_") || currentFeature.layerId == -2L
        val isGisObject = !isSurveyPolygon && !isSurveyTrack

        // 1. THANH 4 ICON NỔI HÀNH ĐỘNG NHANH (Capsule Card phía trên thanh công cụ dưới)
        if (!isEditingFeatureVertices) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = 84.dp),
                contentAlignment = Alignment.BottomCenter
            ) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = Color(0xF20F172A),
                    border = androidx.compose.foundation.BorderStroke(1.5.dp, Color(0xFF10B981)),
                    shadowElevation = 12.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Icon 1: Xem thông tin chi tiết
                        IconButton(
                            onClick = { showFeatureDetailDialog = true },
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = "Xem thông tin",
                                tint = Color(0xFF38BDF8),
                                modifier = Modifier.size(24.dp)
                            )
                        }

                        // Icon 2: Sửa đối tượng / đỉnh tọa độ
                        IconButton(
                            onClick = {
                                if (!isActivated) {
                                    onRequireActivation("Chức năng sửa đối tượng yêu cầu kích hoạt mã Key.")
                                } else {
                                    editingFeaturePoints = currentFeature.points
                                    isEditingFeatureVertices = true
                                }
                            },
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Draw,
                                contentDescription = "Sửa đối tượng",
                                tint = Color(0xFF34D399),
                                modifier = Modifier.size(24.dp)
                            )
                        }

                        // Icon 3: Trích lục bản đồ PDF
                        IconButton(
                            onClick = {
                                if (!isActivated) {
                                    onRequireActivation("Chức năng trích lục bản đồ yêu cầu kích hoạt mã Key.")
                                } else {
                                    showMapExtractDialog = true
                                }
                            },
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Description,
                                contentDescription = "Trích lục bản đồ",
                                tint = Color(0xFFFBBF24),
                                modifier = Modifier.size(24.dp)
                            )
                        }

                        // Vạch phân cách mờ
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(26.dp)
                                .background(Color(0xFF334155))
                        )

                        // Nút Đóng (Bỏ chọn)
                        IconButton(
                            onClick = {
                                selectedFeature = null
                                selectedCandidateForAction = null
                                isEditingFeatureVertices = false
                            },
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Đóng",
                                tint = Color.LightGray,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }

        // 2. THANH CÔNG CỤ SỬA ĐỈNH & TÂM NGẮM MÀN HÌNH (khi isEditingFeatureVertices == true)
        if (isEditingFeatureVertices) {
            // Tâm ngắm màn hình cố định ở chính giữa bản đồ để căn chỉnh đỉnh chuẩn xác
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    modifier = Modifier.size(34.dp),
                    shape = CircleShape,
                    color = Color(0x3310B981),
                    border = androidx.compose.foundation.BorderStroke(2.dp, Color(0xFF34D399))
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .background(Color(0xFFFF1744), CircleShape)
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 64.dp, start = 12.dp, end = 12.dp),
                contentAlignment = Alignment.TopCenter
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xF50F172A),
                    border = androidx.compose.foundation.BorderStroke(1.5.dp, Color(0xFF34D399)),
                    shadowElevation = 10.dp
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "SỬA ĐỈNH THEO TÂM & ĐỈNH ĐÃ CÓ",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Black,
                                    color = Color(0xFF34D399)
                                )
                                val subInfo = if (selectedVertexIndex in editingFeaturePoints.indices) {
                                    "Đang chọn đỉnh #${selectedVertexIndex + 1}/${editingFeaturePoints.size} • Đưa tâm tới vị trí mới"
                                } else {
                                    "${editingFeaturePoints.size} đỉnh • Chạm đỉnh hoặc bấm ◀ ▶"
                                }
                                Text(
                                    text = subInfo,
                                    fontSize = 10.sp,
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                            }

                            // Chọn đỉnh trước / sau từ danh sách đỉnh đã có
                            if (editingFeaturePoints.isNotEmpty()) {
                                IconButton(
                                    onClick = {
                                        val n = editingFeaturePoints.size
                                        selectedVertexIndex = if (selectedVertexIndex <= 0) n - 1 else selectedVertexIndex - 1
                                    },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(Icons.Default.ChevronLeft, contentDescription = "Đỉnh trước", tint = Color.White, modifier = Modifier.size(20.dp))
                                }
                                IconButton(
                                    onClick = {
                                        val n = editingFeaturePoints.size
                                        selectedVertexIndex = if (selectedVertexIndex < 0 || selectedVertexIndex >= n - 1) 0 else selectedVertexIndex + 1
                                    },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(Icons.Default.ChevronRight, contentDescription = "Đỉnh sau", tint = Color.White, modifier = Modifier.size(20.dp))
                                }
                            }

                            // Nút XÓA ĐỈNH ĐANG CHỌN
                            val minPts = if (currentFeature.shapeType == GisShapeType.POLYGON) 3 else 2
                            if (selectedVertexIndex in editingFeaturePoints.indices && editingFeaturePoints.size > minPts) {
                                IconButton(
                                    onClick = {
                                        editingFeatureHistory = editingFeatureHistory + listOf(editingFeaturePoints)
                                        val newPts = editingFeaturePoints.toMutableList()
                                        newPts.removeAt(selectedVertexIndex)
                                        editingFeaturePoints = newPts
                                        selectedVertexIndex = if (newPts.isNotEmpty()) selectedVertexIndex.coerceAtMost(newPts.lastIndex) else -1
                                        selectedFeature = selectedFeature?.copy(points = newPts)
                                        android.widget.Toast.makeText(context, "Đã xóa đỉnh", android.widget.Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = "Xóa đỉnh", tint = Color(0xFFFF5252), modifier = Modifier.size(18.dp))
                                }
                            }

                            // Nút HOÀN TÁC (UNDO)
                            if (editingFeatureHistory.isNotEmpty()) {
                                IconButton(
                                    onClick = {
                                        val lastPts = editingFeatureHistory.last()
                                        editingFeatureHistory = editingFeatureHistory.dropLast(1)
                                        editingFeaturePoints = lastPts
                                        selectedVertexIndex = -1
                                        selectedFeature = selectedFeature?.copy(points = lastPts)
                                        android.widget.Toast.makeText(context, "Đã hoàn tác thao tác", android.widget.Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(Icons.Default.Undo, contentDescription = "Hoàn tác", tint = Color(0xFF38BDF8), modifier = Modifier.size(18.dp))
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Đưa đỉnh đang chọn về đúng tâm màn hình
                            Button(
                                onClick = {
                                    if (centerLat != 0.0 && centerLon != 0.0) {
                                        val targetIdx = if (selectedVertexIndex in editingFeaturePoints.indices) selectedVertexIndex else 0
                                        if (targetIdx in editingFeaturePoints.indices) {
                                            editingFeatureHistory = editingFeatureHistory + listOf(editingFeaturePoints)
                                            val newPts = editingFeaturePoints.toMutableList()
                                            newPts[targetIdx] = GpsPoint(centerLat, centerLon)
                                            editingFeaturePoints = newPts
                                            selectedVertexIndex = targetIdx
                                            selectedFeature = selectedFeature?.copy(points = newPts)
                                            android.widget.Toast.makeText(context, "Đã dời đỉnh #${targetIdx + 1} vào tâm", android.widget.Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier.weight(1f).height(34.dp)
                            ) {
                                Text("DỜI ĐẾN TÂM", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                            }

                            // Thêm đỉnh mới tại tâm màn hình
                            if (currentFeature.shapeType != GisShapeType.POINT) {
                                Button(
                                    onClick = {
                                        if (centerLat != 0.0 && centerLon != 0.0) {
                                            editingFeatureHistory = editingFeatureHistory + listOf(editingFeaturePoints)
                                            val newPts = editingFeaturePoints.toMutableList()
                                            val insertPos = if (selectedVertexIndex in newPts.indices) selectedVertexIndex + 1 else newPts.size
                                            newPts.add(insertPos, GpsPoint(centerLat, centerLon))
                                            editingFeaturePoints = newPts
                                            selectedVertexIndex = insertPos
                                            selectedFeature = selectedFeature?.copy(points = newPts)
                                            android.widget.Toast.makeText(context, "Đã thêm đỉnh #${insertPos + 1} tại tâm", android.widget.Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF59E0B)),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    modifier = Modifier.weight(1f).height(34.dp)
                                ) {
                                    Text("THÊM TẠI TÂM", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.Black, maxLines = 1)
                                }
                            }

                            // Nút HỦY
                            OutlinedButton(
                                onClick = {
                                    isEditingFeatureVertices = false
                                    editingFeaturePoints = emptyList()
                                    selectedVertexIndex = -1
                                    editingFeatureHistory = emptyList()
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.LightGray),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Text("HỦY", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }

                            // Nút LƯU
                            Button(
                                onClick = {
                                    if (isSurveyPolygon) {
                                        val polyId = currentFeature.id.removePrefix("poly_").toLongOrNull() ?: 0L
                                        onUpdatePolygonPoints(polyId, editingFeaturePoints)
                                        android.widget.Toast.makeText(context, "Đã lưu vùng đã sửa!", android.widget.Toast.LENGTH_SHORT).show()
                                        selectedFeature = currentFeature.copy(points = editingFeaturePoints)
                                    } else if (isSurveyTrack) {
                                        val trkId = currentFeature.id.removePrefix("track_").toLongOrNull() ?: 0L
                                        onUpdateTrackPoints(trkId, editingFeaturePoints)
                                        android.widget.Toast.makeText(context, "Đã lưu đường/track đã sửa!", android.widget.Toast.LENGTH_SHORT).show()
                                        selectedFeature = currentFeature.copy(points = editingFeaturePoints)
                                    } else {
                                        // Đối tượng GIS: Quy tắc tự động ẩn đối tượng đã sửa + chuẩn tên Gis <STT> Đã sửa
                                        if (currentFeature.shapeType == GisShapeType.POLYGON) {
                                            onSaveManualPolygonFromGis("", "Dữ liệu GIS đã sửa", editingFeaturePoints)
                                            android.widget.Toast.makeText(context, "Đã lưu đối tượng GIS vào tab ĐÃ SỬA (Tự động ẩn trên bản đồ)", android.widget.Toast.LENGTH_LONG).show()
                                        } else {
                                            onSaveManualTrackFromGis("", editingFeaturePoints)
                                            android.widget.Toast.makeText(context, "Đã lưu tuyến GIS vào tab ĐÃ SỬA (Tự động ẩn trên bản đồ)", android.widget.Toast.LENGTH_LONG).show()
                                        }
                                    }
                                    isEditingFeatureVertices = false
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Text("LƯU", fontSize = 10.sp, fontWeight = FontWeight.Black, color = Color.White)
                            }
                        }
                    }
                }
            }
        }

        // 3. HỘP THOẠI XEM CHI TIẾT ĐỐI TƯỢNG (Chuyên nghiệp, gọn gàng, chia card)
        if (showFeatureDetailDialog) {
            val currentLayer = gisLayers.find { it.id == currentFeature.layerId }
            val currentLayerName = if (isSurveyPolygon) "Dữ liệu khảo sát (Vùng)"
            else if (isSurveyTrack) "Dữ liệu khảo sát (Đường / Vệt)"
            else currentLayer?.name ?: "Lớp bản đồ GIS"
            val currentFileName = if (isSurveyPolygon) "Vùng đo đạc thực địa"
            else if (isSurveyTrack) "Tuyến tuần tra / Đo vẽ"
            else currentLayer?.filePath?.substringAfterLast("/")?.substringAfterLast("\\") ?: ""

            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { showFeatureDetailDialog = false },
                sheetState = sheetState,
                containerColor = Color(0xFF0F172A),
                dragHandle = { BottomSheetDefaults.DragHandle() },
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
            ) {
                FeatureInfoContent(
                    feature = currentFeature,
                    layerName = currentLayerName,
                    fileName = currentFileName,
                    distanceUnit = uiSettings.distanceUnit,
                    areaUnit = uiSettings.areaUnit,
                    onNavigate = {
                        onNavigateToPoint(GpsPoint(currentFeature.centroidLat, currentFeature.centroidLon))
                        showFeatureDetailDialog = false
                    },
                    onClose = { showFeatureDetailDialog = false }
                )
            }
        }

        // 4. HỘP THOẠI TRÍCH LỤC BẢN ĐỒ PDF
        if (showMapExtractDialog) {
            val effectiveCandidate = selectedCandidateForAction ?: MapClickCandidate.Gis(currentFeature, "Dữ liệu bản đồ", "Lâm phận")
            MapExtractDialog(
                candidate = effectiveCandidate,
                userSession = userSession,
                activeCoordinateSystem = activeCoordinateSystem,
                centralMeridian = centralMeridian,
                zoneDegrees = zoneDegrees,
                provinceName = provinceName,
                exportDirectory = exportDirectory ?: com.baoverung.app.util.WordExportHelper.getExportDirectory(context),
                onDismiss = { showMapExtractDialog = false },
                onPdfGenerated = { pdfFile, extractData ->
                    onMapExtractPdfGenerated(pdfFile, extractData)
                    showMapExtractDialog = false
                }
            )
        }

        // 5. HỘP THOẠI SỬA THÔNG TIN / TÊN ĐỐI TƯỢNG
        if (showEditInfoDialog) {
            val initialTitle = currentFeature.attributes["Tên vùng"] 
                ?: currentFeature.attributes["Tên đường / Tracklog"] 
                ?: currentFeature.attributes["TEN"] 
                ?: currentFeature.id
            var editedTitle by remember { mutableStateOf(initialTitle) }

            AlertDialog(
                onDismissRequest = { showEditInfoDialog = false },
                title = {
                    Text("SỬA THÔNG TIN ĐỐI TƯỢNG", fontWeight = FontWeight.Black, fontSize = 16.sp, color = Color(0xFF10B981))
                },
                text = {
                    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Chỉnh sửa tên hiển thị trên bản đồ và hệ thống báo cáo:", fontSize = 12.sp, color = Color.Gray)
                        OutlinedTextField(
                            value = editedTitle,
                            onValueChange = { editedTitle = it },
                            label = { Text("Tên đối tượng") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp)
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            if (isSurveyPolygon) {
                                val polyId = currentFeature.id.removePrefix("poly_").toLongOrNull() ?: 0L
                                onUpdatePolygonTitle(polyId, editedTitle)
                                android.widget.Toast.makeText(context, "Đã cập nhật tên vùng: $editedTitle", android.widget.Toast.LENGTH_SHORT).show()
                            } else if (isSurveyTrack) {
                                val trkId = currentFeature.id.removePrefix("track_").toLongOrNull() ?: 0L
                                onUpdateTrackTitle(trkId, editedTitle)
                                android.widget.Toast.makeText(context, "Đã cập nhật tên đường: $editedTitle", android.widget.Toast.LENGTH_SHORT).show()
                            } else {
                                android.widget.Toast.makeText(context, "Đã lưu tên đối tượng: $editedTitle", android.widget.Toast.LENGTH_SHORT).show()
                            }
                            showEditInfoDialog = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))
                    ) {
                        Text("LƯU", fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showEditInfoDialog = false }) {
                        Text("HỦY")
                    }
                }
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
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
                    border = BorderStroke(1.dp, Color(0xFF1E293B)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 12.dp),
                    modifier = Modifier.fillMaxWidth().padding(4.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // Header với Badge & Switch
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (showContourLines) Color(0xFF065F46) else Color(0xFF1E293B),
                                    modifier = Modifier.size(42.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Default.Terrain,
                                            contentDescription = null,
                                            tint = if (showContourLines) Color(0xFF34D399) else Color(0xFF94A3B8),
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                Column {
                                    Text(
                                        "ĐƯỜNG ĐỒNG MỨC",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Black,
                                        color = Color.White,
                                        letterSpacing = 0.4.sp
                                    )
                                    Text(
                                        if (showContourLines) "Đang bật • Bước ${contourInterval}m" else "Hiển thị bình độ & cao độ",
                                        fontSize = 11.sp,
                                        color = if (showContourLines) Color(0xFF6EE7B7) else Color(0xFF94A3B8)
                                    )
                                }
                            }
                            Switch(
                                checked = showContourLines,
                                onCheckedChange = { showContourLines = it },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = Color(0xFF10B981),
                                    uncheckedThumbColor = Color(0xFFCBD5E1),
                                    uncheckedTrackColor = Color(0xFF334155)
                                )
                            )
                        }

                        // Chọn khoảng cao đều dạng 5 ô cân đối
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                "KHOẢNG CAO ĐỀU (CHÊNH CAO)",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF94A3B8),
                                letterSpacing = 0.6.sp
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(5, 10, 20, 50, 100).forEach { interval ->
                                    val isSelected = contourInterval == interval
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (isSelected) Color(0xFF10B981) else Color(0xFF1E293B),
                                        border = BorderStroke(
                                            1.dp,
                                            if (isSelected) Color(0xFF34D399) else Color(0xFF334155)
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable {
                                                contourInterval = interval
                                                showContourLines = true
                                            }
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(vertical = 10.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                "${interval}m",
                                                fontSize = 12.5.sp,
                                                fontWeight = if (isSelected) FontWeight.Black else FontWeight.SemiBold,
                                                color = if (isSelected) Color.White else Color(0xFFCBD5E1)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Tùy chỉnh hiển thị trong card phụ gọn gàng
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xFF1E293B),
                            border = BorderStroke(1.dp, Color(0xFF334155))
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "Nhãn cao độ (m)",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color.White
                                        )
                                        Text(
                                            "Hiện trị số cao độ trên đường cái",
                                            fontSize = 11.sp,
                                            color = Color(0xFF94A3B8)
                                        )
                                    }
                                    Switch(
                                        checked = showContourLabels,
                                        onCheckedChange = { showContourLabels = it },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = Color.White,
                                            checkedTrackColor = Color(0xFF38BDF8),
                                            uncheckedThumbColor = Color(0xFFCBD5E1),
                                            uncheckedTrackColor = Color(0xFF475569)
                                        )
                                    )
                                }

                                HorizontalDivider(color = Color(0xFF334155), thickness = 0.8.dp)

                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            "Độ đậm nét đường bình độ",
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color.White
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = Color(0xFF0F172A)
                                        ) {
                                            Text(
                                                "${(contourOpacity * 100).toInt()}%",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF38BDF8),
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                    Slider(
                                        value = contourOpacity,
                                        onValueChange = { contourOpacity = it },
                                        valueRange = 0.2f..1.0f,
                                        colors = SliderDefaults.colors(
                                            thumbColor = Color(0xFF38BDF8),
                                            activeTrackColor = Color(0xFF38BDF8),
                                            inactiveTrackColor = Color(0xFF475569)
                                        )
                                    )
                                }
                            }
                        }

                        // Nút xác nhận đóng
                        Button(
                            onClick = { showContourOptionsDialog = false },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                            modifier = Modifier.fillMaxWidth().height(44.dp)
                        ) {
                            Text(
                                "ÁP DỤNG & ĐÓNG",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Black,
                                color = Color.White,
                                letterSpacing = 0.5.sp
                            )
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
                                layoutParams = android.view.ViewGroup.LayoutParams(
                                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                                    android.view.ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                setBackgroundColor(android.graphics.Color.parseColor("#0B1120"))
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

                                val eff3dLat = if (centerLat != 0.0) centerLat else (currentLocation?.latitude ?: 16.0)
                                val eff3dLon = if (centerLon != 0.0) centerLon else (currentLocation?.longitude ?: 107.5)
                                val eff3dZoom = if (zoomLevel > 0f) zoomLevel else 14.0f
                                loadUrl("file:///android_asset/terrain_3d.html?lat=$eff3dLat&lon=$eff3dLon&zoom=$eff3dZoom")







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
    val context = androidx.compose.ui.platform.LocalContext.current
    val displayLayerInfo = if (layerName.isNotBlank()) {
        "$layerName${if (fileName.isNotBlank() && !fileName.equals(layerName, ignoreCase = true)) " • $fileName" else ""}"
    } else "Lớp bản đồ GIS"

    val areaSquareMeters = if (feature.shapeType == GisShapeType.POLYGON && feature.points.size >= 3) {
        com.baoverung.app.gis.GisAreaCalculator.calculatePolygonArea(feature.points)
    } else 0.0
    val areaHectares = areaSquareMeters / 10000.0

    val perimeterMeters = if (feature.shapeType == GisShapeType.POLYGON && feature.points.size >= 3) {
        com.baoverung.app.gis.GisAreaCalculator.calculatePolygonPerimeter(feature.points)
    } else 0.0

    val lineLengthMeters = if (feature.shapeType == GisShapeType.LINE && feature.points.size >= 2) {
        com.baoverung.app.gis.GisAreaCalculator.calculatePathLength(feature.points)
    } else 0.0

    // Tính tọa độ VN-2000 kinh tuyến trục địa phương
    val cLat = feature.centroidLat
    val cLon = feature.centroidLon
    val prefs = remember { com.baoverung.app.data.local.UserPreferencesManager(context) }
    val currentSys = remember { CoordinateSystemConverter.getActiveSystem(prefs) }
    val (vnX, vnY) = remember(cLat, cLon, currentSys) {
        CoordinateSystemConverter.fromWgs84(cLat, cLon, currentSys)
    }

    // Lọc thuộc tính chính (Tiểu khu, Khoảnh, Lô, Loại rừng, Chủ rừng)
    val tk = feature.attributes["Tiểu khu"] ?: feature.attributes["TK"] ?: feature.attributes["TIEUKHU"] ?: ""
    val khoanh = feature.attributes["Khoảnh"] ?: feature.attributes["KHOANH"] ?: ""
    val lo = feature.attributes["Lô"] ?: feature.attributes["LO"] ?: ""
    val lr = feature.attributes["Loại rừng"] ?: feature.attributes["LOAIRUNG"] ?: feature.attributes["LDLR"] ?: ""
    val chuRung = feature.attributes["Chủ rừng"] ?: feature.attributes["CHURUNG"] ?: ""

    // Lọc các thuộc tính còn lại
    val cleanAttributes = remember(feature.attributes) {
        feature.attributes.entries.filter { (k, v) ->
            val kTrim = k.trim()
            val vTrim = v.trim()
            if (kTrim.isEmpty() || vTrim.isEmpty() || vTrim.equals("null", ignoreCase = true) || vTrim.equals("<null>", ignoreCase = true) || vTrim == "—") return@filter false
            if (kTrim.equals("StyleString", ignoreCase = true) || kTrim.equals("typestring", ignoreCase = true) || kTrim.equals("Shape", ignoreCase = true)) return@filter false
            if (kTrim.lowercase().contains("kiểu trạng thái") || kTrim.lowercase().contains("mã trạng thái")) return@filter false
            true
        }.map { (k, v) ->
            com.baoverung.app.gis.MapInfoEncodingConverter.decode(k).trim() to com.baoverung.app.gis.MapInfoEncodingConverter.decode(v).trim()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp)
            .padding(bottom = 28.dp)
            .verticalScroll(rememberScrollState())
    ) {
        // 1. HEADER GỌN GÀNG
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF10B981).copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.6f)),
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = when (feature.shapeType) {
                                GisShapeType.POINT -> Icons.Default.LocationOn
                                GisShapeType.LINE -> Icons.Default.Timeline
                                else -> Icons.Default.Hexagon
                            },
                            contentDescription = null,
                            tint = Color(0xFF10B981),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Column {
                    Text(
                        text = "THÔNG TIN ĐỐI TƯỢNG",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Black,
                        color = Color.White
                    )
                    Text(
                        text = displayLayerInfo,
                        fontSize = 11.sp,
                        color = Color(0xFF94A3B8),
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(
                onClick = onClose,
                modifier = Modifier
                    .size(32.dp)
                    .background(Color(0xFF334155), CircleShape)
            ) {
                Icon(Icons.Default.Close, contentDescription = "Đóng", tint = Color.LightGray, modifier = Modifier.size(16.dp))
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // 2. SUMMARY KPI CARDS (DIỆN TÍCH / CHU VI / CHIỀU DÀI / SỐ ĐỈNH)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (areaSquareMeters > 0) {
                Card(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
                    border = BorderStroke(1.dp, Color(0xFF334155))
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text("DIỆN TÍCH", fontSize = 10.sp, color = Color(0xFF94A3B8), fontWeight = FontWeight.Bold)
                        Text(
                            text = String.format(java.util.Locale.US, "%.2f ha", areaHectares),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Black,
                            color = Color(0xFF34D399)
                        )
                        Text(
                            text = String.format(java.util.Locale.US, "%,.0f m²", areaSquareMeters),
                            fontSize = 9.5.sp,
                            color = Color(0xFF64748B)
                        )
                    }
                }
            }
            if (perimeterMeters > 0) {
                Card(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
                    border = BorderStroke(1.dp, Color(0xFF334155))
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text("CHU VI", fontSize = 10.sp, color = Color(0xFF94A3B8), fontWeight = FontWeight.Bold)
                        Text(
                            text = String.format(java.util.Locale.US, "%,.0f m", perimeterMeters),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Black,
                            color = Color(0xFF38BDF8)
                        )
                        Text(
                            text = "${feature.points.size} đỉnh",
                            fontSize = 9.5.sp,
                            color = Color(0xFF64748B)
                        )
                    }
                }
            } else if (lineLengthMeters > 0) {
                Card(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
                    border = BorderStroke(1.dp, Color(0xFF334155))
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text("CHIỀU DÀI", fontSize = 10.sp, color = Color(0xFF94A3B8), fontWeight = FontWeight.Bold)
                        val distStr = if (lineLengthMeters >= 1000) String.format(java.util.Locale.US, "%.2f km", lineLengthMeters / 1000.0) else String.format(java.util.Locale.US, "%.0f m", lineLengthMeters)
                        Text(distStr, fontSize = 15.sp, fontWeight = FontWeight.Black, color = Color(0xFF38BDF8))
                        Text("${feature.points.size} điểm", fontSize = 9.5.sp, color = Color(0xFF64748B))
                    }
                }
            }
            if (tk.isNotBlank() || lo.isNotBlank()) {
                Card(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
                    border = BorderStroke(1.dp, Color(0xFF334155))
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text("LÂM PHẬN", fontSize = 10.sp, color = Color(0xFF94A3B8), fontWeight = FontWeight.Bold)
                        val locStr = listOfNotNull(
                            if (tk.isNotBlank()) "TK $tk" else null,
                            if (khoanh.isNotBlank()) "K $khoanh" else null,
                            if (lo.isNotBlank()) "Lô $lo" else null
                        ).joinToString(" • ")
                        Text(
                            text = if (locStr.isNotBlank()) locStr else "Rừng",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Black,
                            color = Color(0xFFFBBF24),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (lr.isNotBlank()) {
                            Text(lr, fontSize = 9.5.sp, color = Color(0xFF64748B), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // 3. THẺ TỌA ĐỘ TÂM (SONG SONG VN-2000 & WGS-84)
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
            border = BorderStroke(1.dp, Color(0xFF334155)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.LocationSearching, contentDescription = null, tint = Color(0xFF10B981), modifier = Modifier.size(16.dp))
                        Text("TỌA ĐỘ TÂM ĐỐI TƯỢNG", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF94A3B8))
                    }
                    IconButton(
                        onClick = {
                            val coordText = "VN2000: X=${String.format(java.util.Locale.US, "%.2f", vnX)}, Y=${String.format(java.util.Locale.US, "%.2f", vnY)}\nWGS84: Lat=${String.format(java.util.Locale.US, "%.6f", cLat)}, Lon=${String.format(java.util.Locale.US, "%.6f", cLon)}"
                            val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Coordinates", coordText))
                            android.widget.Toast.makeText(context, "Đã sao chép tọa độ vào clipboard!", android.widget.Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.size(26.dp)
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Sao chép", tint = Color(0xFF38BDF8), modifier = Modifier.size(14.dp))
                    }
                }
                HorizontalDivider(thickness = 0.5.dp, color = Color(0xFF334155))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text("VN-2000 (X, Y):", fontSize = 10.sp, color = Color(0xFF64748B))
                        Text(
                            text = "X: ${String.format(java.util.Locale.US, "%,.2f", vnX)} | Y: ${String.format(java.util.Locale.US, "%,.2f", vnY)}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFF1F5F9)
                        )
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text("WGS-84 (Lat, Lon):", fontSize = 10.sp, color = Color(0xFF64748B))
                        Text(
                            text = "${String.format(java.util.Locale.US, "%.6f", cLat)}, ${String.format(java.util.Locale.US, "%.6f", cLon)}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFCBD5E1)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // 4. BẢNG THUỘC TÍNH CHI TIẾT
        Text(
            text = "THUỘC TÍNH CHI TIẾT",
            fontSize = 11.sp,
            fontWeight = FontWeight.Black,
            color = Color(0xFF94A3B8),
            modifier = Modifier.padding(start = 4.dp, bottom = 6.dp)
        )

        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
            border = BorderStroke(1.dp, Color(0xFF334155)),
            modifier = Modifier.fillMaxWidth()
        ) {
            if (cleanAttributes.isEmpty()) {
                Text(
                    text = "Không có thuộc tính bổ sung",
                    modifier = Modifier.padding(16.dp).fillMaxWidth(),
                    textAlign = TextAlign.Center,
                    color = Color.Gray,
                    fontSize = 12.sp
                )
            } else {
                Column {
                    cleanAttributes.forEachIndexed { index, (key, value) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (index % 2 == 0) Color.Transparent else Color(0x14FFFFFF))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = key,
                                modifier = Modifier.weight(0.42f),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color(0xFF94A3B8)
                            )
                            Text(
                                text = value,
                                modifier = Modifier.weight(0.58f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFFF1F5F9),
                                textAlign = TextAlign.End
                            )
                        }
                        if (index < cleanAttributes.size - 1) {
                            HorizontalDivider(thickness = 0.5.dp, color = Color(0xFF334155).copy(alpha = 0.4f))
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // 5. NÚT HÀNH ĐỘNG
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = onNavigate,
                modifier = Modifier.weight(1f).height(46.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))
            ) {
                Icon(Icons.Default.Directions, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("DẪN ĐƯỜNG", fontWeight = FontWeight.Black, fontSize = 12.5.sp)
            }
            OutlinedButton(
                onClick = onClose,
                modifier = Modifier.weight(0.6f).height(46.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.LightGray)
            ) {
                Text("ĐÓNG", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
            }
        }
    }
}
