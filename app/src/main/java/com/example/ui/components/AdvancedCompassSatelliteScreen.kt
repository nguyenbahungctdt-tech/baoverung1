package com.baoverung.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.GpsNotFixed
import androidx.compose.material.icons.filled.Height
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.SatelliteAlt
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.baoverung.app.data.model.GpsPoint
import com.baoverung.app.data.model.SatelliteInfo
import com.baoverung.app.gis.GeoidHeightCorrector
import kotlin.math.*

/**
 * Giao diện La bàn & Vệ tinh hiện đại, phong cách trắc địa - lâm nghiệp chuyên nghiệp.
 * Đồng bộ với ngôn ngữ thiết kế chung của ứng dụng Bảo vệ rừng (BVR).
 */
@Composable
fun AdvancedCompassSatelliteDialog(
    azimuth: Float,
    satellites: List<SatelliteInfo>,
    accelValues: FloatArray,
    gravityValues: FloatArray,
    currentLocation: GpsPoint? = null,
    initialShowSatellite: Boolean = false,
    onDismiss: () -> Unit
) {
    var showSatellite by remember { mutableStateOf(initialShowSatellite) }

    androidx.activity.compose.BackHandler { onDismiss() }

    // Bảng màu hiện đại cho Lâm nghiệp & Trắc địa
    val bgGradient = Brush.verticalGradient(
        colors = listOf(
            Color(0xFF0A140F), // Xanh sẫm bóng rừng sâu
            Color(0xFF0F1E16), // Xanh rêu đậm
            Color(0xFF0D1712)  // Nền đen ánh lục
        )
    )

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color(0xFF0A140F)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(bgGradient)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .systemBarsPadding()
            ) {
                // Header thanh điều hướng và chọn tab
                CompassSatelliteHeader(
                    showSatellite = showSatellite,
                    onTabChanged = { showSatellite = it },
                    onDismiss = onDismiss
                )

                // Nội dung chính theo tab
                Box(modifier = Modifier.fillMaxSize()) {
                    if (!showSatellite) {
                        ModernCompassView(
                            azimuth = azimuth,
                            accel = accelValues,
                            gravity = gravityValues,
                            currentLocation = currentLocation
                        )
                    } else {
                        ModernSatelliteView(
                            satellites = satellites,
                            currentLocation = currentLocation
                        )
                    }
                }
            }
        }
    }
}

/**
 * Thanh tiêu đề và công tắc chuyển đổi Tab hiện đại (Pill Selector)
 */
@Composable
private fun CompassSatelliteHeader(
    showSatellite: Boolean,
    onTabChanged: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Nút quay lại
        IconButton(
            onClick = onDismiss,
            modifier = Modifier
                .size(42.dp)
                .background(Color.White.copy(alpha = 0.08f), CircleShape)
        ) {
            Icon(
                imageVector = Icons.Default.ArrowBack,
                contentDescription = "Quay lại",
                tint = Color.White,
                modifier = Modifier.size(20.dp)
            )
        }

        // Pill Switch Tab La Bàn - Vệ Tinh
        Row(
            modifier = Modifier
                .height(44.dp)
                .background(Color(0xFF16281E).copy(alpha = 0.9f), RoundedCornerShape(22.dp))
                .border(1.dp, Color(0xFF2E513C).copy(alpha = 0.5f), RoundedCornerShape(22.dp))
                .padding(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Tab La bàn
            val compassBg by animateColorAsState(
                targetValue = if (!showSatellite) Color(0xFF2E7D32) else Color.Transparent,
                label = "compassBg"
            )
            val compassTint by animateColorAsState(
                targetValue = if (!showSatellite) Color.White else Color(0xFF81C784).copy(alpha = 0.6f),
                label = "compassTint"
            )
            Row(
                modifier = Modifier
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(18.dp))
                    .background(compassBg)
                    .clickable { onTabChanged(false) }
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Explore,
                    contentDescription = null,
                    tint = compassTint,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "LA BÀN",
                    color = compassTint,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp
                )
            }

            Spacer(modifier = Modifier.width(4.dp))

            // Tab Vệ tinh
            val satBg by animateColorAsState(
                targetValue = if (showSatellite) Color(0xFF1B5E20) else Color.Transparent,
                label = "satBg"
            )
            val satTint by animateColorAsState(
                targetValue = if (showSatellite) Color.White else Color(0xFF81C784).copy(alpha = 0.6f),
                label = "satTint"
            )
            Row(
                modifier = Modifier
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(18.dp))
                    .background(satBg)
                    .clickable { onTabChanged(true) }
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Default.SatelliteAlt,
                    contentDescription = null,
                    tint = satTint,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "VỆ TINH",
                    color = satTint,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp
                )
            }
        }

        // Nút đóng
        IconButton(
            onClick = onDismiss,
            modifier = Modifier
                .size(42.dp)
                .background(Color.White.copy(alpha = 0.08f), CircleShape)
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Đóng",
                tint = Color.White,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/**
 * GIAO DIỆN LA BÀN LÂM NGHIỆP HIỆN ĐẠI
 */
@Composable
private fun ModernCompassView(
    azimuth: Float,
    accel: FloatArray,
    gravity: FloatArray,
    currentLocation: GpsPoint? = null
) {
    val normAzimuth = ((azimuth % 360f) + 360f) % 360f

    val directionName = when {
        normAzimuth >= 337.5 || normAzimuth < 22.5 -> "BẮC"
        normAzimuth >= 22.5 && normAzimuth < 67.5 -> "ĐÔNG BẮC"
        normAzimuth >= 67.5 && normAzimuth < 112.5 -> "ĐÔNG"
        normAzimuth >= 112.5 && normAzimuth < 157.5 -> "ĐÔNG NAM"
        normAzimuth >= 157.5 && normAzimuth < 202.5 -> "NAM"
        normAzimuth >= 202.5 && normAzimuth < 247.5 -> "TÂY NAM"
        normAzimuth >= 247.5 && normAzimuth < 292.5 -> "TÂY"
        else -> "TÂY BẮC"
    }

    // Tính độ dốc (Pitch) và góc nghiêng ngang (Roll) từ cảm biến trọng lực (fallback sang gia tốc kế nếu cần)
    val hasGravity = gravity.size >= 3 && (gravity[0] * gravity[0] + gravity[1] * gravity[1] + gravity[2] * gravity[2]) > 0.1f
    val src = if (hasGravity) gravity else accel
    val gX = if (src.isNotEmpty()) src[0] else 0f
    val gY = if (src.size > 1) src[1] else 0f
    val gZ = if (src.size > 2) src[2] else 9.8f

    val pitchDeg = (atan2(gY.toDouble(), sqrt((gX * gX + gZ * gZ).toDouble())) * (180.0 / Math.PI)).toFloat()
    val rollDeg = (atan2(-gX.toDouble(), gZ.toDouble()) * (180.0 / Math.PI)).toFloat()
    val isLevel = abs(pitchDeg) < 3.0f && abs(rollDeg) < 3.0f

    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Chỉ số phương vị và hướng chính
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(bottom = 8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "${normAzimuth.toInt()}",
                    fontSize = 54.sp,
                    fontWeight = FontWeight.Black,
                    color = Color.White,
                    letterSpacing = (-1).sp
                )
                Text(
                    text = "°",
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF00E676),
                    modifier = Modifier.padding(bottom = 12.dp, start = 2.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Surface(
                    color = Color(0xFF1B5E20).copy(alpha = 0.5f),
                    shape = RoundedCornerShape(8.dp),
                    border = borderStroke(Color(0xFF00E676).copy(alpha = 0.4f)),
                    modifier = Modifier.padding(bottom = 14.dp)
                ) {
                    Text(
                        text = directionName,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF00E676),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            // Trạng thái thăng bằng
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .background(
                        if (isLevel) Color(0xFF00E676).copy(alpha = 0.15f) else Color.White.copy(alpha = 0.05f),
                        RoundedCornerShape(12.dp)
                    )
                    .padding(horizontal = 10.dp, vertical = 3.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(if (isLevel) Color(0xFF00E676) else Color(0xFFFFB300), CircleShape)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isLevel) "Mặt phẳng thăng bằng chuẩn" else "Cần giữ máy song song mặt đất",
                    fontSize = 11.sp,
                    color = if (isLevel) Color(0xFF00E676) else Color.White.copy(alpha = 0.7f),
                    fontWeight = FontWeight.Medium
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // MẶT LA BÀN TRẮC ĐỊA LÂM NGHIỆP CHUYÊN NGHIỆP
        Box(
            modifier = Modifier
                .size(310.dp)
                .padding(4.dp),
            contentAlignment = Alignment.Center
        ) {
            ModernCompassPlate(
                azimuth = normAzimuth,
                bubbleX = (gX / 9.8f).coerceIn(-1f, 1f),
                bubbleY = (-gY / 9.8f).coerceIn(-1f, 1f),
                isLevel = isLevel
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // THẺ ĐO ĐỘ DỐC ĐỊA HÌNH & GÓC NGHIÊNG (INCLINOMETER CARDS)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SlopeCard(
                title = "Độ dốc địa hình (Pitch)",
                valueText = "${abs(pitchDeg).toInt()}°",
                subText = if (pitchDeg > 0) "Dốc nghiêng tới" else if (pitchDeg < 0) "Dốc chúi lùi" else "Cân bằng",
                icon = Icons.Default.Terrain,
                indicatorProgress = (abs(pitchDeg) / 90f).coerceIn(0f, 1f),
                modifier = Modifier.weight(1f)
            )
            SlopeCard(
                title = "Nghiêng ngang (Roll)",
                valueText = "${abs(rollDeg).toInt()}°",
                subText = if (rollDeg > 0) "Nghiêng phải" else if (rollDeg < 0) "Nghiêng trái" else "Cân bằng",
                icon = Icons.Default.Height,
                indicatorProgress = (abs(rollDeg) / 90f).coerceIn(0f, 1f),
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // THẺ THÔNG TIN TỌA ĐỘ VÀ CAO ĐỘ ĐỊA HÌNH
        if (currentLocation != null) {
            val msl = GeoidHeightCorrector.getOrthometricHeight(
                currentLocation.latitude,
                currentLocation.longitude,
                currentLocation.altitude
            )
            CompassLocationCard(currentLocation, msl)
        } else {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF14241B).copy(alpha = 0.7f)),
                shape = RoundedCornerShape(14.dp),
                border = borderStroke(Color(0xFF2E513C).copy(alpha = 0.4f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.LocationOn,
                        contentDescription = null,
                        tint = Color(0xFFFFB300),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Đang chờ tín hiệu GPS để xác định tọa độ & cao độ MSL...",
                        fontSize = 12.sp,
                        color = Color.White.copy(alpha = 0.7f)
                    )
                }
            }
        }
    }
}

/**
 * Vẽ mặt đĩa la bàn hiện đại: Vòng chia độ, kim chỉ nam phản quang, bọt khí thủy chuẩn
 */
@Composable
private fun ModernCompassPlate(
    azimuth: Float,
    bubbleX: Float,
    bubbleY: Float,
    isLevel: Boolean
) {
    val density = LocalDensity.current

    Canvas(modifier = Modifier.fillMaxSize()) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = size.width / 2f - 4f

        // 1. Viền ngoài Bezel kim loại tối màu
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF1B3124), Color(0xFF0F1C15), Color(0xFF080F0B)),
                center = center,
                radius = radius
            ),
            radius = radius,
            center = center
        )

        // Vòng tròn viền nổi kim loại
        drawCircle(
            color = Color(0xFF2E513C).copy(alpha = 0.6f),
            radius = radius,
            center = center,
            style = Stroke(width = 3f)
        )
        drawCircle(
            color = Color(0xFF00E676).copy(alpha = 0.25f),
            radius = radius - 6f,
            center = center,
            style = Stroke(width = 1.5f)
        )

        // 2. Vành đĩa xoay theo góc phương vị (quay -azimuth)
        rotate(-azimuth, center) {
            // Vòng chia độ 360°
            val innerRingRadius = radius - 20f
            for (deg in 0 until 360 step 2) {
                val rad = Math.toRadians(deg.toDouble() - 90)
                val isMajor = deg % 30 == 0
                val isMedium = deg % 10 == 0
                val tickLength = if (isMajor) 14f else if (isMedium) 9f else 5f
                val strokeW = if (isMajor) 2.5f else if (isMedium) 1.5f else 1f
                val tickColor = if (deg == 0) {
                    Color(0xFFFF3D00) // Đỏ Bắc
                } else if (isMajor) {
                    Color(0xFF00E676)
                } else if (isMedium) {
                    Color.White.copy(alpha = 0.8f)
                } else {
                    Color.White.copy(alpha = 0.35f)
                }

                val start = Offset(
                    center.x + (radius - 8f - tickLength) * cos(rad).toFloat(),
                    center.y + (radius - 8f - tickLength) * sin(rad).toFloat()
                )
                val end = Offset(
                    center.x + (radius - 8f) * cos(rad).toFloat(),
                    center.y + (radius - 8f) * sin(rad).toFloat()
                )
                drawLine(
                    color = tickColor,
                    start = start,
                    end = end,
                    strokeWidth = strokeW
                )

                // Số độ (30°, 60°, 120°...)
                if (isMajor && deg != 0 && deg != 90 && deg != 180 && deg != 270) {
                    val textDist = radius - 36f
                    val tx = center.x + textDist * cos(rad).toFloat()
                    val ty = center.y + textDist * sin(rad).toFloat()
                    drawContext.canvas.nativeCanvas.drawText(
                        "$deg",
                        tx,
                        ty + 4f,
                        android.graphics.Paint().apply {
                            color = android.graphics.Color.argb(190, 200, 230, 210)
                            textSize = with(density) { 10.sp.toPx() }
                            textAlign = android.graphics.Paint.Align.CENTER
                            typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
                        }
                    )
                }
            }

            // 4 Hướng chính: B (Bắc - Đỏ), Đ (Đông), N (Nam), T (Tây)
            val mainDirections = listOf(
                Triple("B", 0, Color(0xFFFF3D00)),
                Triple("Đ", 90, Color(0xFF00E676)),
                Triple("N", 180, Color.White),
                Triple("T", 270, Color(0xFF00E676))
            )
            mainDirections.forEach { (label, deg, color) ->
                val rad = Math.toRadians(deg.toDouble() - 90)
                val dist = radius - 44f
                val lx = center.x + dist * cos(rad).toFloat()
                val ly = center.y + dist * sin(rad).toFloat()
                drawContext.canvas.nativeCanvas.drawText(
                    label,
                    lx,
                    ly + 9f,
                    android.graphics.Paint().apply {
                        this.color = color.toArgb()
                        textSize = with(density) { 22.sp.toPx() }
                        typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
                        textAlign = android.graphics.Paint.Align.CENTER
                    }
                )
            }

            // 4 Hướng phụ: ĐB, ĐN, TN, TB
            val subDirections = listOf(
                "ĐB" to 45,
                "ĐN" to 135,
                "TN" to 225,
                "TB" to 315
            )
            subDirections.forEach { (label, deg) ->
                val rad = Math.toRadians(deg.toDouble() - 90)
                val dist = radius - 44f
                val lx = center.x + dist * cos(rad).toFloat()
                val ly = center.y + dist * sin(rad).toFloat()
                drawContext.canvas.nativeCanvas.drawText(
                    label,
                    lx,
                    ly + 5f,
                    android.graphics.Paint().apply {
                        this.color = android.graphics.Color.argb(160, 160, 200, 180)
                        textSize = with(density) { 12.sp.toPx() }
                        typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
                        textAlign = android.graphics.Paint.Align.CENTER
                    }
                )
            }

            // Kim la bàn đa giác trắc địa 3D nhọn 2 đầu
            val needleLength = radius - 62f
            val needleHalfWidth = 11f

            // Mũi kim BẮC (Đỏ phản quang có viền sáng)
            val northPath = Path().apply {
                moveTo(center.x, center.y - needleLength)
                lineTo(center.x + needleHalfWidth, center.y)
                lineTo(center.x, center.y - 12f)
                lineTo(center.x - needleHalfWidth, center.y)
                close()
            }
            drawPath(
                path = northPath,
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFFFF5252), Color(0xFFFF1744)),
                    start = Offset(center.x - needleHalfWidth, center.y),
                    end = Offset(center.x + needleHalfWidth, center.y - needleLength)
                )
            )

            // Mũi kim NAM (Trắng bạc / Xanh lục ngọc)
            val southPath = Path().apply {
                moveTo(center.x, center.y + needleLength)
                lineTo(center.x + needleHalfWidth, center.y)
                lineTo(center.x, center.y + 12f)
                lineTo(center.x - needleHalfWidth, center.y)
                close()
            }
            drawPath(
                path = southPath,
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFFCFD8DC), Color(0xFF90A4AE)),
                    start = Offset(center.x - needleHalfWidth, center.y),
                    end = Offset(center.x + needleHalfWidth, center.y + needleLength)
                )
            )
        }

        // 3. VÒNG THỦY CHUẨN BỌT KHÍ TRẮC ĐỊA Ở TÂM (Bullseye Spirit Level)
        val levelRadius = 38f
        drawCircle(
            color = Color(0xFF102217),
            radius = levelRadius,
            center = center
        )
        drawCircle(
            color = if (isLevel) Color(0xFF00E676) else Color(0xFF2E513C),
            radius = levelRadius,
            center = center,
            style = Stroke(width = 2f)
        )
        // Vòng tròn mục tiêu tâm
        drawCircle(
            color = if (isLevel) Color(0xFF00E676).copy(alpha = 0.5f) else Color.White.copy(alpha = 0.25f),
            radius = 12f,
            center = center,
            style = Stroke(width = 1.5f)
        )
        // Đường chữ thập trắc địa
        drawLine(
            color = Color.White.copy(alpha = 0.2f),
            start = Offset(center.x - levelRadius, center.y),
            end = Offset(center.x + levelRadius, center.y),
            strokeWidth = 1f
        )
        drawLine(
            color = Color.White.copy(alpha = 0.2f),
            start = Offset(center.x, center.y - levelRadius),
            end = Offset(center.x, center.y + levelRadius),
            strokeWidth = 1f
        )

        // Bọt khí thủy chuẩn
        val maxOffset = levelRadius - 10f
        val bubblePos = Offset(
            center.x + bubbleX * maxOffset,
            center.y + bubbleY * maxOffset
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = if (isLevel) listOf(Color(0xFFB9F6CA), Color(0xFF00E676)) else listOf(Color(0xFFFFE082), Color(0xFFFFB300)),
                center = bubblePos,
                radius = 8f
            ),
            radius = 7.5f,
            center = bubblePos
        )

        // 4. Mốc ngắm đỉnh cố định (Top Fixed Heading Marker - Mũi tên đỏ chỉ hướng di chuyển)
        val topMarker = Path().apply {
            moveTo(center.x, center.y - radius - 2f)
            lineTo(center.x - 9f, center.y - radius + 14f)
            lineTo(center.x + 9f, center.y - radius + 14f)
            close()
        }
        drawPath(
            path = topMarker,
            color = Color(0xFFFF1744)
        )
    }
}

/**
 * Thẻ đo góc nghiêng địa hình (Pitch & Roll)
 */
@Composable
private fun SlopeCard(
    title: String,
    valueText: String,
    subText: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    indicatorProgress: Float,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = Color(0xFF14241B).copy(alpha = 0.8f)),
        shape = RoundedCornerShape(14.dp),
        border = borderStroke(Color(0xFF2E513C).copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = title,
                    fontSize = 11.sp,
                    color = Color.White.copy(alpha = 0.7f),
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = Color(0xFF00E676),
                    modifier = Modifier.size(16.dp)
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = valueText,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            Text(
                text = subText,
                fontSize = 11.sp,
                color = Color(0xFF81C784),
                fontWeight = FontWeight.Normal
            )
            Spacer(modifier = Modifier.height(8.dp))
            // Thanh đo phần trăm góc dốc
            LinearProgressIndicator(
                progress = { indicatorProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp)),
                color = Color(0xFF00E676),
                trackColor = Color.White.copy(alpha = 0.1f)
            )
        }
    }
}

/**
 * Thẻ tọa độ & cao độ chuẩn Geoid MSL
 */
@Composable
private fun CompassLocationCard(
    loc: GpsPoint,
    mslHeight: Double
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF14241B).copy(alpha = 0.8f)),
        shape = RoundedCornerShape(14.dp),
        border = borderStroke(Color(0xFF2E513C).copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Default.LocationOn,
                    contentDescription = null,
                    tint = Color(0xFF00E676),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "VỊ TRÍ & ĐỘ CAO HIỆN TẠI (GPS)",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF00E676),
                    letterSpacing = 0.5.sp
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = "±${loc.accuracy.toInt()}m",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier
                        .background(Color.White.copy(alpha = 0.08f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Vĩ độ (Lat):", fontSize = 11.sp, color = Color.White.copy(alpha = 0.6f))
                    Text(
                        String.format("%.6f°", loc.latitude),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        fontFamily = FontFamily.Monospace
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Kinh độ (Lon):", fontSize = 11.sp, color = Color.White.copy(alpha = 0.6f))
                    Text(
                        String.format("%.6f°", loc.longitude),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(color = Color.White.copy(alpha = 0.08f), thickness = 0.8.dp)
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Cao độ MSL (Hòn Dấu):", fontSize = 11.sp, color = Color(0xFF81C784))
                    Text(
                        "${mslHeight.toInt()} m",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF00E676)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Cao độ Ellipsoid (WGS84):", fontSize = 11.sp, color = Color.White.copy(alpha = 0.6f))
                    Text(
                        "${loc.altitude.toInt()} m",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                }
            }
        }
    }
}

/**
 * GIAO DIỆN RADAR & THỐNG KÊ VỆ TINH GNSS HIỆN ĐẠI
 */
@Composable
private fun ModernSatelliteView(
    satellites: List<SatelliteInfo>,
    currentLocation: GpsPoint? = null
) {
    val usedSats = satellites.filter { it.usedInFix }
    val unusedSats = satellites.filter { !it.usedInFix }

    // Phân loại chòm sao
    val gpsList = satellites.filter { it.constellationType == 1 }
    val sbasList = satellites.filter { it.constellationType == 2 }
    val glonassList = satellites.filter { it.constellationType == 3 }
    val qzssList = satellites.filter { it.constellationType == 4 }
    val beidouList = satellites.filter { it.constellationType == 5 }
    val galileoList = satellites.filter { it.constellationType == 6 }
    val otherList = satellites.filter { it.constellationType !in 1..6 }

    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // HÀNG THỐNG KÊ TỔNG QUAN GNSS
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SatStatusMiniCard(
                title = "Đang sử dụng (Fix)",
                value = "${usedSats.size}",
                subText = "khóa định vị",
                accentColor = Color(0xFF00E676),
                modifier = Modifier.weight(1f)
            )
            SatStatusMiniCard(
                title = "Nhìn thấy (In View)",
                value = "${satellites.size}",
                subText = "tổng số vệ tinh",
                accentColor = Color(0xFF29B6F6),
                modifier = Modifier.weight(1f)
            )
            val maxCn0 = satellites.maxOfOrNull { it.cn0DbHz }?.toInt() ?: 0
            SatStatusMiniCard(
                title = "Sóng mạnh nhất",
                value = "$maxCn0",
                subText = "dB-Hz",
                accentColor = Color(0xFFFFB300),
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // VÒM RADAR VỆ TINH GNSS (POLAR SKYPLOT)
        Box(
            modifier = Modifier
                .size(290.dp)
                .padding(4.dp),
            contentAlignment = Alignment.Center
        ) {
            ModernRadarCanvas(satellites = satellites)
        }

        Spacer(modifier = Modifier.height(14.dp))

        // CHIP PHÂN LOẠI CÁC HỆ THỐNG VỆ TINH (CONSTELLATION CHIPS)
        Text(
            text = "HỆ THỐNG VỆ TINH ĐANG THU ĐƯỢC",
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White.copy(alpha = 0.6f),
            letterSpacing = 0.5.sp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ConstellationChip("GPS (Mỹ)", gpsList.size, Color(0xFF4CAF50))
            ConstellationChip("GLONASS (Nga)", glonassList.size, Color(0xFF2196F3))
            ConstellationChip("BEIDOU (Trung Quốc)", beidouList.size, Color(0xFFAB47BC))
            ConstellationChip("GALILEO (Châu Âu)", galileoList.size, Color(0xFFF44336))
            ConstellationChip("QZSS (Nhật)", qzssList.size, Color(0xFFFFA726))
            if (sbasList.isNotEmpty()) {
                ConstellationChip("SBAS", sbasList.size, Color(0xFFFFEB3B))
            }
            if (otherList.isNotEmpty()) {
                ConstellationChip("Khác", otherList.size, Color(0xFF90A4AE))
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // BIỂU ĐỒ CỘT CƯỜNG ĐỘ TÍN HIỆU (C/N0 SPECTRUM BAR CHART)
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF14241B).copy(alpha = 0.85f)),
            shape = RoundedCornerShape(14.dp),
            border = borderStroke(Color(0xFF2E513C).copy(alpha = 0.45f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "CƯỜNG ĐỘ TÍN HIỆU TỪNG VỆ TINH (C/N0)",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF00E676),
                        letterSpacing = 0.5.sp
                    )
                    Text(
                        text = "dB-Hz",
                        fontSize = 11.sp,
                        color = Color.White.copy(alpha = 0.6f)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (satellites.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        satellites.sortedByDescending { it.cn0DbHz }.forEach { sat ->
                            SatelliteSignalBar(sat)
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(80.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Chưa nhận diện được tín hiệu vệ tinh GNSS",
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.5f)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Thẻ thống kê nhỏ ở đầu màn hình Vệ tinh
 */
@Composable
private fun SatStatusMiniCard(
    title: String,
    value: String,
    subText: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = Color(0xFF14241B).copy(alpha = 0.8f)),
        shape = RoundedCornerShape(12.dp),
        border = borderStroke(Color(0xFF2E513C).copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = title,
                fontSize = 10.sp,
                color = Color.White.copy(alpha = 0.7f),
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = accentColor
            )
            Text(
                text = subText,
                fontSize = 10.sp,
                color = Color.White.copy(alpha = 0.5f)
            )
        }
    }
}

/**
 * Chip hiển thị chòm sao vệ tinh
 */
@Composable
private fun ConstellationChip(
    name: String,
    count: Int,
    color: Color
) {
    Row(
        modifier = Modifier
            .background(Color(0xFF14241B).copy(alpha = 0.9f), RoundedCornerShape(10.dp))
            .border(1.dp, color.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .background(color, CircleShape)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = "$name: ",
            fontSize = 11.sp,
            color = Color.White.copy(alpha = 0.85f),
            fontWeight = FontWeight.Medium
        )
        Text(
            text = "$count",
            fontSize = 12.sp,
            color = Color.White,
            fontWeight = FontWeight.Bold
        )
    }
}

/**
 * Cột sóng tín hiệu cho từng vệ tinh (Signal bar)
 */
@Composable
private fun SatelliteSignalBar(sat: SatelliteInfo) {
    val barHeight = ((sat.cn0DbHz / 50f).coerceIn(0.05f, 1f) * 75f).dp
    val barColor = when {
        sat.cn0DbHz >= 35f -> Color(0xFF00E676) // Tín hiệu rất mạnh
        sat.cn0DbHz >= 25f -> Color(0xFFFFB300) // Tín hiệu khá
        sat.cn0DbHz > 0f -> Color(0xFFFF5252)   // Tín hiệu yếu
        else -> Color(0xFF78909C)
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Bottom,
        modifier = Modifier.width(26.dp)
    ) {
        // Chỉ số dB-Hz
        Text(
            text = "${sat.cn0DbHz.toInt()}",
            fontSize = 9.sp,
            color = if (sat.usedInFix) Color.White else Color.White.copy(alpha = 0.5f),
            fontWeight = if (sat.usedInFix) FontWeight.Bold else FontWeight.Normal
        )
        Spacer(modifier = Modifier.height(2.dp))

        // Cột màu
        Box(
            modifier = Modifier
                .width(14.dp)
                .height(barHeight)
                .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                .background(if (sat.usedInFix) barColor else barColor.copy(alpha = 0.4f))
                .border(
                    width = if (sat.usedInFix) 1.dp else 0.dp,
                    color = if (sat.usedInFix) Color.White.copy(alpha = 0.7f) else Color.Transparent,
                    shape = RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)
                )
        )
        Spacer(modifier = Modifier.height(4.dp))

        // Số hiệu vệ tinh (PRN / svid)
        Text(
            text = "${sat.svid}",
            fontSize = 10.sp,
            color = if (sat.usedInFix) Color(0xFF00E676) else Color.White.copy(alpha = 0.6f),
            fontWeight = if (sat.usedInFix) FontWeight.Bold else FontWeight.Normal
        )
    }
}

/**
 * Canvas vẽ radar vệ tinh GNSS (Polar Skyplot) với hiệu ứng quét radar
 */
@Composable
private fun ModernRadarCanvas(satellites: List<SatelliteInfo>) {
    val infiniteTransition = rememberInfiniteTransition(label = "radarSweep")
    val sweepAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(4500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sweepAngle"
    )

    val density = LocalDensity.current

    Canvas(modifier = Modifier.fillMaxSize()) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = size.width / 2f - 6f

        // Nền Radar tối màu đa lớp
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF132A1C), Color(0xFF0C1911), Color(0xFF070F0A)),
                center = center,
                radius = radius
            ),
            radius = radius,
            center = center
        )

        // Vành viền ngoài
        drawCircle(
            color = Color(0xFF2E513C).copy(alpha = 0.7f),
            radius = radius,
            center = center,
            style = Stroke(width = 2.5f)
        )

        // Các vòng tròn quỹ đạo góc cao (Elevation: 0° chân trời, 30°, 60°)
        drawCircle(
            color = Color(0xFF2E513C).copy(alpha = 0.5f),
            radius = radius * 0.66f, // 30°
            center = center,
            style = Stroke(width = 1f)
        )
        drawCircle(
            color = Color(0xFF2E513C).copy(alpha = 0.5f),
            radius = radius * 0.33f, // 60°
            center = center,
            style = Stroke(width = 1f)
        )
        // Tâm đỉnh đầu (Zenith - 90°)
        drawCircle(
            color = Color(0xFF00E676).copy(alpha = 0.4f),
            radius = 3.5f,
            center = center
        )

        // Trục tọa độ chữ thập 4 hướng
        drawLine(
            color = Color(0xFF2E513C).copy(alpha = 0.5f),
            start = Offset(center.x - radius, center.y),
            end = Offset(center.x + radius, center.y),
            strokeWidth = 1f
        )
        drawLine(
            color = Color(0xFF2E513C).copy(alpha = 0.5f),
            start = Offset(center.x, center.y - radius),
            end = Offset(center.x, center.y + radius),
            strokeWidth = 1f
        )

        // Nhãn 4 hướng (B, Đ, N, T)
        val dirLabels = listOf(
            Triple("B", Offset(center.x, center.y - radius + 14f), Color(0xFFFF3D00)),
            Triple("Đ", Offset(center.x + radius - 14f, center.y + 4f), Color(0xFF00E676)),
            Triple("N", Offset(center.x, center.y + radius - 4f), Color.White.copy(alpha = 0.7f)),
            Triple("T", Offset(center.x - radius + 14f, center.y + 4f), Color(0xFF00E676))
        )
        dirLabels.forEach { (txt, pos, col) ->
            drawContext.canvas.nativeCanvas.drawText(
                txt,
                pos.x,
                pos.y,
                android.graphics.Paint().apply {
                    color = col.toArgb()
                    textSize = with(density) { 11.sp.toPx() }
                    typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
                    textAlign = android.graphics.Paint.Align.CENTER
                }
            )
        }

        // Tia quét radar (Scanning Sweep Beam)
        drawArc(
            brush = Brush.sweepGradient(
                colors = listOf(
                    Color.Transparent,
                    Color(0x0000E676),
                    Color(0x2800E676),
                    Color(0x4000E676)
                ),
                center = center
            ),
            startAngle = sweepAngle - 60f,
            sweepAngle = 60f,
            useCenter = true,
            topLeft = Offset(center.x - radius, center.y - radius),
            size = Size(radius * 2f, radius * 2f)
        )

        // Vẽ các vệ tinh trên vòm trời (Polar projection)
        satellites.forEach { sat ->
            val angleRad = Math.toRadians(sat.azimuth.toDouble() - 90)
            // Elevation: 90 là đỉnh đầu (khoảng cách = 0), 0 là chân trời (khoảng cách = radius)
            val dist = radius * (1.0 - (sat.elevation / 90.0).coerceIn(0.0, 1.0))
            val satPos = Offset(
                center.x + dist.toFloat() * cos(angleRad).toFloat(),
                center.y + dist.toFloat() * sin(angleRad).toFloat()
            )

            val satColor = when (sat.constellationType) {
                1 -> Color(0xFF4CAF50) // GPS (Mỹ)
                2 -> Color(0xFFFFEB3B) // SBAS
                3 -> Color(0xFF2196F3) // GLONASS (Nga)
                4 -> Color(0xFFFF9800) // QZSS (Nhật)
                5 -> Color(0xFFAB47BC) // BEIDOU (Bắc Đẩu)
                6 -> Color(0xFFF44336) // GALILEO (Châu Âu)
                else -> Color(0xFF80DEEA)
            }

            // Hào quang sáng cho vệ tinh đang dùng định vị (usedInFix)
            if (sat.usedInFix) {
                drawCircle(
                    color = Color.White.copy(alpha = 0.35f),
                    radius = 12f,
                    center = satPos
                )
                drawCircle(
                    color = Color.White,
                    radius = 9f,
                    center = satPos,
                    style = Stroke(width = 1.8f)
                )
            }

            // Vệ tinh chính
            drawCircle(
                color = satColor,
                radius = if (sat.usedInFix) 6.5f else 4.5f,
                center = satPos
            )

            // Nhãn số hiệu vệ tinh (svid)
            drawContext.canvas.nativeCanvas.drawText(
                "${sat.svid}",
                satPos.x,
                satPos.y + 16f,
                android.graphics.Paint().apply {
                    color = if (sat.usedInFix) android.graphics.Color.WHITE else android.graphics.Color.argb(170, 200, 220, 210)
                    textSize = with(density) { 9.sp.toPx() }
                    typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
                    textAlign = android.graphics.Paint.Align.CENTER
                }
            )
        }
    }
}

/**
 * Viền bo góc thẻ Card
 */
private fun borderStroke(color: Color): androidx.compose.foundation.BorderStroke {
    return androidx.compose.foundation.BorderStroke(1.dp, color)
}
