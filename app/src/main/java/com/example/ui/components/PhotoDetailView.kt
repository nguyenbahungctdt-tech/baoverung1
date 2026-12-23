package com.baoverung.app.ui.components

import android.content.Context
import android.graphics.BitmapFactory
import android.media.ExifInterface
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class PhotoDimensions(
    val width: Int,
    val height: Int
) {
    val aspectRatio: Float?
        get() = if (width > 0 && height > 0) (width.toFloat() / height.toFloat()).coerceIn(0.35f, 3.0f) else null
}

fun parsePhotoPathList(photoPath: String?): List<String> {
    if (photoPath.isNullOrBlank()) return emptyList()
    return photoPath.split("|")
        .map { it.trim() }
        .filter { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
}

private fun toCoilModel(pathOrUri: String): Any {
    return if (pathOrUri.startsWith("content://") || pathOrUri.startsWith("file://")) {
        Uri.parse(pathOrUri)
    } else {
        File(pathOrUri)
    }
}

private suspend fun readPhotoDimensions(context: Context, pathOrUri: String): PhotoDimensions? = withContext(Dispatchers.IO) {
    try {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val isUri = pathOrUri.startsWith("content://") || pathOrUri.startsWith("file://")
        if (isUri) {
            val uri = Uri.parse(pathOrUri)
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        } else {
            val file = File(pathOrUri)
            if (file.exists() && file.length() > 0L) {
                BitmapFactory.decodeFile(file.absolutePath, opts)
            }
        }
        var w = opts.outWidth
        var h = opts.outHeight
        if (w <= 0 || h <= 0) return@withContext null

        val orientation = try {
            if (isUri) {
                context.contentResolver.openInputStream(Uri.parse(pathOrUri))?.use { s ->
                    ExifInterface(s).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
                } ?: ExifInterface.ORIENTATION_NORMAL
            } else {
                ExifInterface(pathOrUri).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }
        } catch (_: Throwable) {
            ExifInterface.ORIENTATION_NORMAL
        }

        if (orientation == ExifInterface.ORIENTATION_ROTATE_90 ||
            orientation == ExifInterface.ORIENTATION_ROTATE_270 ||
            orientation == ExifInterface.ORIENTATION_TRANSPOSE ||
            orientation == ExifInterface.ORIENTATION_TRANSVERSE
        ) {
            val tmp = w
            w = h
            h = tmp
        }
        PhotoDimensions(w, h)
    } catch (_: Throwable) {
        null
    }
}

@Composable
fun DetailPhotoGallery(
    photoPath: String?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val photos = remember(photoPath) { parsePhotoPathList(photoPath) }
    if (photos.isEmpty()) return

    var fullScreenIndex by remember(photos) { mutableStateOf<Int?>(null) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (photos.size == 1) {
            val single = photos.first()
            val dims by produceState<PhotoDimensions?>(initialValue = null, single) {
                value = readPhotoDimensions(context, single)
            }
            val ratio = dims?.aspectRatio
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (ratio != null) {
                            Modifier.aspectRatio(ratio).heightIn(max = 420.dp)
                        } else {
                            Modifier.heightIn(min = 180.dp, max = 360.dp)
                        }
                    )
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF0F172A))
                    .clickable { fullScreenIndex = 0 },
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(toCoilModel(single))
                        .crossfade(true)
                        .build(),
                    contentDescription = "Ảnh thực địa",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color.Black.copy(alpha = 0.58f),
                    modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Default.ZoomIn, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                        val sizeText = dims?.let { "${it.width}×${it.height} • Phóng to" } ?: "Chạm để phóng to"
                        Text(sizeText, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        } else {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                itemsIndexed(photos) { index, item ->
                    val dims by produceState<PhotoDimensions?>(initialValue = null, item) {
                        value = readPhotoDimensions(context, item)
                    }
                    val ratio = dims?.aspectRatio ?: (4f / 3f)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF0F172A),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Box(
                            modifier = Modifier
                                .height(200.dp)
                                .aspectRatio(ratio)
                                .clickable { fullScreenIndex = index },
                            contentAlignment = Alignment.Center
                        ) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(toCoilModel(item))
                                    .crossfade(true)
                                    .build(),
                                contentDescription = "Ảnh ${index + 1}",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Fit
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color.Black.copy(alpha = 0.65f),
                                modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)
                            ) {
                                Text(
                                    text = "${index + 1}/${photos.size}",
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
            Text(
                text = "${photos.size} ảnh đính kèm (giữ nguyên tỷ lệ gốc, chạm ảnh để phóng to)",
                fontSize = 10.sp,
                color = Color.Gray
            )
        }
    }

    val openIdx = fullScreenIndex
    if (openIdx != null && openIdx in photos.indices) {
        FullScreenZoomablePhotoDialog(
            photos = photos,
            initialIndex = openIdx,
            onDismiss = { fullScreenIndex = null }
        )
    }
}

@Composable
fun FullScreenZoomablePhotoDialog(
    photos: List<String>,
    initialIndex: Int,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var currentIndex by remember { mutableIntStateOf(initialIndex.coerceIn(0, (photos.size - 1).coerceAtLeast(0))) }
    var scale by remember(currentIndex) { mutableFloatStateOf(1f) }
    var offset by remember(currentIndex) { mutableStateOf(Offset.Zero) }

    val currentPhoto = photos.getOrNull(currentIndex) ?: return
    val dims by produceState<PhotoDimensions?>(initialValue = null, currentPhoto) {
        value = readPhotoDimensions(context, currentPhoto)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = true)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(toCoilModel(currentPhoto))
                    .crossfade(true)
                    .build(),
                contentDescription = "Xem ảnh chi tiết",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(currentIndex) {
                        detectTapGestures(
                            onDoubleTap = {
                                if (scale > 1.05f) {
                                    scale = 1f
                                    offset = Offset.Zero
                                } else {
                                    scale = 2.5f
                                }
                            }
                        )
                    }
                    .pointerInput(currentIndex) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val newScale = (scale * zoom).coerceIn(1f, 5f)
                            scale = newScale
                            offset = if (newScale > 1f) {
                                Offset(
                                    x = (offset.x + pan.x).coerceIn(-1200f, 1200f),
                                    y = (offset.y + pan.y).coerceIn(-1200f, 1200f)
                                )
                            } else {
                                Offset.Zero
                            }
                        }
                    }
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offset.x,
                        translationY = offset.y
                    )
            )

            // Top bar info + Close
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color.Black.copy(alpha = 0.6f)
                ) {
                    val info = buildString {
                        if (photos.size > 1) append("${currentIndex + 1}/${photos.size}")
                        dims?.let {
                            if (isNotEmpty()) append(" • ")
                            append("${it.width}×${it.height} px")
                        }
                        if (isEmpty()) append("Nhấn đúp / chụm để thu phóng")
                    }
                    Text(
                        text = info,
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(40.dp).background(Color.Black.copy(alpha = 0.6f), CircleShape)
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Đóng", tint = Color.White)
                }
            }

            // Prev / Next buttons for multi-photo logs
            if (photos.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 24.dp, start = 20.dp, end = 20.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    FilledTonalIconButton(
                        onClick = { if (currentIndex > 0) currentIndex-- },
                        enabled = currentIndex > 0
                    ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Ảnh trước")
                    }
                    FilledTonalIconButton(
                        onClick = { if (currentIndex < photos.lastIndex) currentIndex++ },
                        enabled = currentIndex < photos.lastIndex
                    ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Ảnh tiếp")
                    }
                }
            }
        }
    }
}
