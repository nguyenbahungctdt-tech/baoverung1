package com.baoverung.app.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.SatelliteAlt
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.baoverung.app.data.model.GpsPoint
import com.baoverung.app.ui.SyncStatus

@Composable
fun SatelliteStatusBar(
    currentLocation: GpsPoint?,
    satVisible: Int = 0,
    provinceName: String = "Lâm Đồng",
    centralMeridian: Double = 107.75,
    zoneDegrees: Int = 3,
    activeCoordinateSystem: String = "VN2000",
    syncStatus: SyncStatus = SyncStatus.SYNCED,
    dgpsFixType: String = "SINGLE",
    dgpsAccuracyText: String = "",
    modifier: Modifier = Modifier
) {
    val satCount = currentLocation?.satellitesCount ?: 0

    Surface(
        modifier = modifier.testTag("satellite_status_bar"),
        color = Color.Transparent,
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Satellites Count
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.SatelliteAlt,
                    contentDescription = "Vệ tinh",
                    tint = Color(0xFF81D4FA),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Vệ tinh: $satCount/$satVisible",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }

            // Cloud Sync Status (sát bên vệ tinh)
            val infiniteTransition = rememberInfiniteTransition(label = "sync")
            val alpha by infiniteTransition.animateFloat(
                initialValue = 0.4f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(1000),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "syncAlpha"
            )

            val (syncIcon, syncColor, _) = when (syncStatus) {
                SyncStatus.SYNCED -> Triple(Icons.Default.CloudDone, Color(0xFF66BB6A), "Đã đồng bộ")
                SyncStatus.PENDING -> Triple(Icons.Default.Cloud, Color(0xFFFFCA28), "Chờ đồng bộ")
                SyncStatus.SYNCING -> Triple(Icons.Default.CloudSync, Color(0xFF4FC3F7), "")
            }

            Icon(
                imageVector = syncIcon,
                contentDescription = null,
                tint = syncColor,
                modifier = Modifier
                    .size(18.dp)
                    .then(if (syncStatus == SyncStatus.SYNCING) Modifier.graphicsLayer(alpha = alpha) else Modifier)
            )
        }
    }
}
