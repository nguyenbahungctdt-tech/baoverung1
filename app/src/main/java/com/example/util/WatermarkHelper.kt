package com.baoverung.app.util

import android.graphics.*
import java.text.SimpleDateFormat
import java.util.*

object WatermarkHelper {
    data class WatermarkSettings(
        val showInfo: Boolean = true,
        val position: String = "BOTTOM_LEFT",
        val showOfficer: Boolean = true,
        val showDepartmentUnit: Boolean = true,
        val showTime: Boolean = true,
        val showAddress: Boolean = true,
        val showWgs84: Boolean = true,
        val showVn2000: Boolean = true,
        val showAltitude: Boolean = true,
        val showDirection: Boolean = true,
        val showAccuracy: Boolean = true,
        val labelColor: Int = Color.parseColor("#FFD700"), // Use Int color for graphics API
        val labelSize: Float = 11f,
        val aspectRatio: String = "9:16",
        val imageQuality: Int = 90,
        val maxDimension: Int = 2400,
        val showSeparateStamp: Boolean = false,
        val separateStampPosition: String = "TOP_LEFT"
    ) : java.io.Serializable

    fun formatCompassDirection(deg: Float): String {
        val normalized = ((deg % 360f) + 360f) % 360f
        val directions = arrayOf("B", "ĐB", "Đ", "ĐN", "N", "TN", "T", "TB")
        val index = (((normalized + 22.5f) % 360f) / 45f).toInt().coerceIn(0, 7)
        return "${String.format(Locale.US, "%.0f°", normalized)} ${directions[index]}"
    }

    fun cropToAspectRatio(source: Bitmap, aspectRatioStr: String): Bitmap {
        val w = source.width
        val h = source.height
        val targetRatio = when (aspectRatioStr) {
            "9:16" -> 9f / 16f
            "3:4" -> 3f / 4f
            "1:1" -> 1f / 1f
            else -> null
        } ?: return source

        val currentRatio = w.toFloat() / h.toFloat()
        return if (Math.abs(currentRatio - targetRatio) < 0.01f) {
            source
        } else if (currentRatio > targetRatio) {
            val newWidth = (h * targetRatio).toInt().coerceIn(1, w)
            val startX = (w - newWidth) / 2
            Bitmap.createBitmap(source, startX, 0, newWidth, h)
        } else {
            val newHeight = (w / targetRatio).toInt().coerceIn(1, h)
            val startY = (h - newHeight) / 2
            Bitmap.createBitmap(source, 0, startY, w, newHeight)
        }
    }

    /**
     * Draws a professional forestry watermark on the captured bitmap.
     * Redesigned according to the new forestry template.
     */
    fun drawWatermark(
        source: Bitmap,
        wgs84: String,
        localCoord: String,
        altitude: Double,
        time: String,
        direction: Float,
        userName: String,
        unitName: String,
        systemName: String,
        accuracy: Float,
        logo: Bitmap? = null,
        address: String = "",
        settings: WatermarkSettings = WatermarkSettings(),
        maxDimension: Int = 2400,
        mapSnapshot: Bitmap? = null,
        latitude: Double = 0.0,
        longitude: Double = 0.0
    ): Bitmap {
        val maxDim = maxDimension
        val originalWidth = source.width
        val originalHeight = source.height
        
        val scale = if (originalWidth > maxDim || originalHeight > maxDim) {
            maxDim.toFloat() / Math.max(originalWidth, originalHeight)
        } else 1.0f
        
        val workingBitmap = if (scale < 1.0f) {
            Bitmap.createScaledBitmap(source, (originalWidth * scale).toInt(), (originalHeight * scale).toInt(), true)
        } else {
            source.copy(Bitmap.Config.ARGB_8888, true)
        }

        if (!settings.showInfo) return workingBitmap

        val finalBitmap = workingBitmap
        
        val canvas = Canvas(finalBitmap)
        val width = finalBitmap.width.toFloat()
        val height = finalBitmap.height.toFloat()
        
        val baseTextSize = width / (40f - (settings.labelSize - 11f)) // Adjust based on labelSize
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = baseTextSize
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }

        val headerPaint = Paint(paint).apply {
            color = Color.parseColor("#4ade80") // Greenish
            textSize = baseTextSize * 1.1f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        
        val boldPaint = Paint(paint).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            color = settings.labelColor // Use custom color
        }

                val unitPaint = Paint(paint).apply {
            color = Color.parseColor("#E0E0E0")
            textSize = baseTextSize * 0.95f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }

val bgPaint = Paint().apply {
            color = Color.parseColor("#99000000") // Semi-transparent black
        }

        val margin = width / 40f
        val lineSpacing = baseTextSize * 0.6f
        val rowHeight = baseTextSize + lineSpacing
        val iconOffset = baseTextSize * 1.2f
        val logoSize = baseTextSize * 1.8f
        
        // Count visible lines and calculate maximum row width
        var visibleLines = 0
        val lineWidths = mutableListOf<Float>()

        if (settings.showOfficer) {
            visibleLines++
            lineWidths.add(headerPaint.measureText(userName.uppercase()))
        }
        if (settings.showDepartmentUnit && unitName.isNotBlank()) {
            visibleLines++
            lineWidths.add(unitPaint.measureText(unitName))
        }
        if (settings.showTime) {
            visibleLines++
            lineWidths.add(iconOffset + paint.measureText(time))
        }
        if (settings.showAddress) {
            visibleLines++
            lineWidths.add(iconOffset + paint.measureText(address))
        }
        if (settings.showWgs84) {
            visibleLines++
            lineWidths.add(iconOffset + paint.measureText(wgs84))
        }
        if (settings.showVn2000) {
            visibleLines++
            lineWidths.add(iconOffset + boldPaint.measureText("$localCoord, $systemName"))
        }
                if (settings.showAccuracy || settings.showAltitude || settings.showDirection) {
            visibleLines++
            var accAltWidth = 0f
            if (settings.showAccuracy) {
                accAltWidth += iconOffset + boldPaint.measureText("±${String.format("%.1f", accuracy)} m")
            }
            if (settings.showAltitude) {
                if (settings.showAccuracy) {
                    accAltWidth += baseTextSize * 1.5f + baseTextSize
                }
                accAltWidth += iconOffset + boldPaint.measureText("${String.format("%.0f", altitude)} m")
            }
            if (settings.showDirection) {
                if (settings.showAccuracy || settings.showAltitude) {
                    accAltWidth += baseTextSize * 1.5f + baseTextSize
                }
                accAltWidth += iconOffset + boldPaint.measureText(formatCompassDirection(direction))
            }
            lineWidths.add(accAltWidth)
        }
        visibleLines++ // Logo footer
        val footerWidth = if (logo != null) {
            logoSize + baseTextSize * 0.5f + paint.measureText("Ứng dụng Bảo vệ rừng")
        } else {
            paint.measureText("Ứng dụng Bảo vệ rừng")
        }
        lineWidths.add(footerWidth)

        val maxLineWidth = lineWidths.maxOrNull() ?: (width * 0.5f)
        val calculatedBoxWidth = maxLineWidth + margin * 2f
        val boxWidth = Math.min(width, calculatedBoxWidth)

        val boxHeight = (rowHeight * (visibleLines + 0.5f)) + margin * 2

        val startX = if (settings.position.endsWith("RIGHT")) width - boxWidth else 0f
        val startY = if (settings.position.startsWith("TOP")) 0f else height - boxHeight

        // 1. Draw Background
        canvas.drawRect(startX, startY, startX + boxWidth, startY + boxHeight, bgPaint)

        var currentY = startY + margin + baseTextSize

        // 2. Top Header: OFFICER NAME & DEPARTMENT/UNIT
        if (settings.showOfficer) {
            canvas.drawText(userName.uppercase(), startX + margin, currentY, headerPaint)
            currentY += rowHeight
        }
        if (settings.showDepartmentUnit && unitName.isNotBlank()) {
            canvas.drawText(unitName, startX + margin, currentY, unitPaint)
            currentY += rowHeight
        }

        // 3. Time row with clock icon
        if (settings.showTime) {
            drawClockIcon(canvas, startX + margin, currentY - baseTextSize/2, baseTextSize * 0.8f)
            canvas.drawText(time, startX + margin + baseTextSize * 1.2f, currentY, paint)
            currentY += rowHeight
        }

        // 4. Separator Line (Centered horizontal line between Time and Location)
        val linePaint = Paint().apply {
            color = Color.parseColor("#4ade80")
            strokeWidth = width / 500f
            alpha = 180
        }
        val hasLocation = settings.showAddress || settings.showWgs84 || settings.showVn2000
        if (settings.showTime && hasLocation) {
            val lineWidth = boxWidth * 0.9f
            val lineStartX = startX + (boxWidth - lineWidth) / 2f
            val lineY = currentY - rowHeight * 0.5f
            canvas.drawLine(lineStartX, lineY, lineStartX + lineWidth, lineY, linePaint)
        }

        // 5. Address Row
        if (settings.showAddress) {
            drawLocationIcon(canvas, startX + margin, currentY - baseTextSize/2, baseTextSize * 0.8f)
            canvas.drawText(address, startX + margin + baseTextSize * 1.2f, currentY, paint)
            currentY += rowHeight
        }

        // 6. WGS84 Row
        if (settings.showWgs84) {
            drawGlobeIcon(canvas, startX + margin, currentY - baseTextSize/2, baseTextSize * 0.8f)
            canvas.drawText(wgs84, startX + margin + baseTextSize * 1.2f, currentY, paint)
            currentY += rowHeight
        }

        // 7. Local Coordinate Row (formerly VN2000)
        if (settings.showVn2000) {
            drawHashIcon(canvas, startX + margin, currentY - baseTextSize/2, baseTextSize * 0.8f)
            canvas.drawText("$localCoord, $systemName", startX + margin + baseTextSize * 1.2f, currentY, boldPaint)
            currentY += rowHeight
        }

        // 8. Accuracy, Altitude & Direction Row
        if (settings.showAccuracy || settings.showAltitude || settings.showDirection) {
            var iconX = startX + margin
            if (settings.showAccuracy) {
                drawTargetIcon(canvas, iconX, currentY - baseTextSize/2, baseTextSize * 0.8f)
                val accText = "±${String.format("%.1f", accuracy)} m"
                canvas.drawText(accText, iconX + baseTextSize * 1.2f, currentY, boldPaint)
                iconX += baseTextSize * 1.5f + boldPaint.measureText(accText) + baseTextSize
            }
            
            if (settings.showAltitude) {
                drawAltIcon(canvas, iconX, currentY - baseTextSize/2, baseTextSize * 0.8f)
                val altText = "${String.format("%.0f", altitude)} m"
                canvas.drawText(altText, iconX + baseTextSize * 1.2f, currentY, boldPaint)
                iconX += baseTextSize * 1.5f + boldPaint.measureText(altText) + baseTextSize
            }

            if (settings.showDirection) {
                drawCompassIcon(canvas, iconX, currentY - baseTextSize/2, baseTextSize * 0.8f)
                val dirText = formatCompassDirection(direction)
                canvas.drawText(dirText, iconX + baseTextSize * 1.2f, currentY, boldPaint)
            }
            currentY += rowHeight
        }

        // 9. Logo & Footer
        if (logo != null) {
            val scaledLogo = Bitmap.createScaledBitmap(logo, logoSize.toInt(), logoSize.toInt(), true)
            canvas.drawBitmap(scaledLogo, startX + margin, currentY - baseTextSize * 0.8f, null)
            canvas.drawText("Ứng dụng Bảo vệ rừng", startX + margin + logoSize + baseTextSize * 0.5f, currentY + baseTextSize * 0.4f, paint)
        } else {
            canvas.drawText("Ứng dụng Bảo vệ rừng", startX + margin, currentY + baseTextSize * 0.4f, paint)
        }

        // 10. Separate Top Google Map Stamp (Square)
        if (settings.showSeparateStamp) {
            drawSeparateMapStamp(
                canvas = canvas,
                width = width,
                height = height,
                lat = latitude,
                lon = longitude,
                mapBitmap = mapSnapshot,
                wgs84 = wgs84,
                localCoord = localCoord,
                settings = settings,
                baseTextSize = baseTextSize,
                address = address,
                photoThumb = source
            )
        }

        return finalBitmap
    }



    private fun drawClockIcon(canvas: Canvas, x: Float, y: Float, size: Float) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = size / 8f
        }
        canvas.drawCircle(x + size/2, y, size/2, paint)
        canvas.drawLine(x + size/2, y, x + size/2, y - size/3, paint)
        canvas.drawLine(x + size/2, y, x + size*0.8f, y, paint)
    }

    private fun drawLocationIcon(canvas: Canvas, x: Float, y: Float, size: Float) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#3b82f6") // Blueish
            style = Paint.Style.FILL
        }
        val path = Path()
        path.moveTo(x + size/2, y + size/2)
        path.cubicTo(x, y - size/4, x, y - size, x + size/2, y - size)
        path.cubicTo(x + size, y - size, x + size, y - size/4, x + size/2, y + size/2)
        canvas.drawPath(path, paint)
        paint.color = Color.BLACK
        canvas.drawCircle(x + size/2, y - size/2, size/5, paint)
    }

    private fun drawGlobeIcon(canvas: Canvas, x: Float, y: Float, size: Float) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#3b82f6")
            style = Paint.Style.STROKE
            strokeWidth = size / 10f
        }
        canvas.drawCircle(x + size/2, y, size/2, paint)
        canvas.drawOval(x + size*0.3f, y - size/2, x + size*0.7f, y + size/2, paint)
        canvas.drawLine(x, y, x + size, y, paint)
    }

    private fun drawHashIcon(canvas: Canvas, x: Float, y: Float, size: Float) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FFD700")
            strokeWidth = size / 6f
        }
        canvas.drawLine(x + size*0.2f, y - size/2, x + size*0.2f, y + size/2, paint)
        canvas.drawLine(x + size*0.8f, y - size/2, x + size*0.8f, y + size/2, paint)
        canvas.drawLine(x, y - size*0.2f, x + size, y - size*0.2f, paint)
        canvas.drawLine(x, y + size*0.2f, x + size, y + size*0.2f, paint)
    }

    private fun drawTargetIcon(canvas: Canvas, x: Float, y: Float, size: Float) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FFD700")
            style = Paint.Style.STROKE
            strokeWidth = size / 8f
        }
        canvas.drawCircle(x + size/2, y, size/2, paint)
        canvas.drawCircle(x + size/2, y, size/4, paint)
        canvas.drawLine(x + size/2, y - size/2, x + size/2, y + size/2, paint)
        canvas.drawLine(x, y, x + size, y, paint)
    }

        private fun drawCompassIcon(canvas: Canvas, x: Float, y: Float, size: Float) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#38bdf8") // Sky blue
            style = Paint.Style.STROKE
            strokeWidth = size / 8f
        }
        canvas.drawCircle(x + size/2, y, size/2, paint)
        val needlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        // North needle (Red)
        val pathN = Path()
        pathN.moveTo(x + size/2, y - size/2)
        pathN.lineTo(x + size/2 - size/4, y)
        pathN.lineTo(x + size/2 + size/4, y)
        pathN.close()
        needlePaint.color = Color.parseColor("#ef4444")
        canvas.drawPath(pathN, needlePaint)
        // South needle (White)
        val pathS = Path()
        pathS.moveTo(x + size/2, y + size/2)
        pathS.lineTo(x + size/2 - size/4, y)
        pathS.lineTo(x + size/2 + size/4, y)
        pathS.close()
        needlePaint.color = Color.WHITE
        canvas.drawPath(pathS, needlePaint)
    }

private fun drawAltIcon(canvas: Canvas, x: Float, y: Float, size: Float) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#4ade80")
            style = Paint.Style.STROKE
            strokeWidth = size / 6f
        }
        val path = Path()
        path.moveTo(x, y + size/2)
        path.lineTo(x + size/3, y - size/2)
        path.lineTo(x + size*2/3, y)
        path.lineTo(x + size, y - size/3)
        canvas.drawPath(path, paint)
    }

    /**
     * Ghi đè thông tin GPS (Vĩ độ, Kinh độ, Cao độ) vào Exif Metadata của file ảnh JPEG.
     */
    fun writeExifMetadata(
        imageFile: java.io.File,
        latitude: Double,
        longitude: Double,
        altitude: Double = 0.0
    ) {
        try {
            val exif = android.media.ExifInterface(imageFile.absolutePath)
            exif.setAttribute(
                android.media.ExifInterface.TAG_GPS_LATITUDE,
                convertDecimalToDMS(Math.abs(latitude))
            )
            exif.setAttribute(
                android.media.ExifInterface.TAG_GPS_LATITUDE_REF,
                if (latitude >= 0) "N" else "S"
            )
            exif.setAttribute(
                android.media.ExifInterface.TAG_GPS_LONGITUDE,
                convertDecimalToDMS(Math.abs(longitude))
            )
            exif.setAttribute(
                android.media.ExifInterface.TAG_GPS_LONGITUDE_REF,
                if (longitude >= 0) "E" else "W"
            )
            exif.setAttribute(
                android.media.ExifInterface.TAG_GPS_ALTITUDE,
                "${(altitude * 1000).toInt()}/1000"
            )
            exif.setAttribute(
                android.media.ExifInterface.TAG_GPS_ALTITUDE_REF,
                if (altitude >= 0) "0" else "1"
            )
            exif.saveAttributes()
        } catch (e: Exception) {
            android.util.Log.e("WatermarkHelper", "Error writing EXIF attributes", e)
        }
    }

    private fun convertDecimalToDMS(decimal: Double): String {
        val deg = decimal.toInt()
        val minDecimal = (decimal - deg) * 60.0
        val min = minDecimal.toInt()
        val sec = (minDecimal - min) * 60.0
        return "$deg/1,$min/1,${(sec * 1000).toInt()}/1000"
    }

    fun fetchGoogleMapTile(lat: Double, lon: Double, zoom: Int = 16): Bitmap? {
        if (lat == 0.0 && lon == 0.0) return null
        return try {
            val n = 1 shl zoom
            val tileX = ((lon + 180.0) / 360.0 * n).toInt()
            val latRad = Math.toRadians(lat)
            val tileY = ((1.0 - Math.log(Math.tan(latRad) + 1.0 / Math.cos(latRad)) / Math.PI) / 2.0 * n).toInt()
            val url = java.net.URL("https://mt1.google.com/vt/lyrs=m&x=" + tileX + "&y=" + tileY + "&z=" + zoom)
            val conn = url.openConnection() as java.net.HttpURLConnection
            conn.connectTimeout = 3000
            conn.readTimeout = 3000
            conn.setRequestProperty("User-Agent", "Mozilla/5.0")
            conn.requestMethod = "GET"
            if (conn.responseCode == 200) {
                conn.inputStream.use { BitmapFactory.decodeStream(it) }
            } else null
        } catch (_: Throwable) {
            null
        }
    }

    private fun drawSeparateMapStamp(
        canvas: Canvas,
        width: Float,
        height: Float,
        lat: Double,
        lon: Double,
        mapBitmap: Bitmap?,
        wgs84: String,
        localCoord: String,
        settings: WatermarkSettings,
        baseTextSize: Float,
        address: String = "",
        photoThumb: Bitmap? = null
    ) {
        val margin = width / 40f
        val boxWidth = (width * 0.36f).coerceIn(300f, 650f)
        val addressBarHeight = boxWidth * 0.22f
        val mapHeight = boxWidth * 0.78f
        val totalHeight = mapHeight + addressBarHeight
        val boxX = if (settings.separateStampPosition.endsWith("RIGHT")) {
            width - boxWidth - margin
        } else {
            margin
        }
        val boxY = margin
        val cornerRadius = baseTextSize * 0.7f

        val totalRect = RectF(boxX, boxY, boxX + boxWidth, boxY + totalHeight)
        val mapRect = RectF(boxX, boxY, boxX + boxWidth, boxY + mapHeight)

        // 1. Shadow background
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#55000000")
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(
            RectF(boxX - 2f, boxY - 1f, boxX + boxWidth + 2f, boxY + totalHeight + 4f),
            cornerRadius + 2f, cornerRadius + 2f, shadowPaint
        )

        // 2. Base white card
        val bgCardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(totalRect, cornerRadius, cornerRadius, bgCardPaint)

        // 3. Map section (clipped to top rounded corners)
        canvas.save()
        val mapClipPath = Path().apply {
            addRoundRect(
                totalRect,
                floatArrayOf(cornerRadius, cornerRadius, cornerRadius, cornerRadius, 0f, 0f, 0f, 0f),
                Path.Direction.CW
            )
        }
        canvas.clipPath(mapClipPath)

        if (mapBitmap != null) {
            val srcRect = Rect(0, 0, mapBitmap.width, mapBitmap.height)
            val dstRect = Rect(boxX.toInt(), boxY.toInt(), (boxX + boxWidth).toInt(), (boxY + mapHeight).toInt())
            val bmpPaint = Paint(Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(mapBitmap, srcRect, dstRect, bmpPaint)
        } else {
            val landPaint = Paint().apply { color = Color.parseColor("#EBF2F7") }
            canvas.drawRect(mapRect, landPaint)

            val waterPaint = Paint().apply { color = Color.parseColor("#A3D5FF") }
            val waterPath = Path()
            waterPath.moveTo(boxX, boxY + mapHeight * 0.65f)
            waterPath.cubicTo(
                boxX + boxWidth * 0.35f, boxY + mapHeight * 0.5f,
                boxX + boxWidth * 0.55f, boxY + mapHeight * 0.85f,
                boxX + boxWidth, boxY + mapHeight * 0.6f
            )
            waterPath.lineTo(boxX + boxWidth, boxY + mapHeight)
            waterPath.lineTo(boxX, boxY + mapHeight)
            waterPath.close()
            canvas.drawPath(waterPath, waterPaint)

            val roadPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                strokeWidth = boxWidth * 0.035f
                style = Paint.Style.STROKE
            }
            canvas.drawLine(boxX, boxY + mapHeight * 0.35f, boxX + boxWidth, boxY + mapHeight * 0.45f, roadPaint)
        }

        // Google Logo on bottom-left of map
        val gPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = boxWidth * 0.065f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val gx = boxX + boxWidth * 0.04f
        val gy = boxY + mapHeight - boxWidth * 0.04f
        val gLetters = listOf("G" to "#4285F4", "o" to "#EA4335", "o" to "#FBBC05", "g" to "#4285F4", "l" to "#34A853", "e" to "#EA4335")
        var curGx = gx
        for ((char, hex) in gLetters) {
            gPaint.color = Color.parseColor(hex)
            canvas.drawText(char, curGx, gy, gPaint)
            curGx += gPaint.measureText(char)
        }

        // 4. Center Location Marker: White speech bubble callout with pointer pointing to center
        val centerX = boxX + boxWidth / 2f
        val centerY = boxY + mapHeight * 0.44f
        val bubbleW = boxWidth * 0.38f
        val bubbleH = bubbleW * 1.05f
        val pointerH = bubbleW * 0.22f

        val bubbleLeft = centerX - bubbleW / 2f
        val bubbleTop = centerY - bubbleH / 2f - pointerH * 0.5f
        val bubbleRight = bubbleLeft + bubbleW
        val bubbleBottom = bubbleTop + bubbleH

        val bubblePath = Path()
        val bubbleCorner = bubbleW * 0.16f
        val bubbleRect = RectF(bubbleLeft, bubbleTop, bubbleRight, bubbleBottom)
        bubblePath.addRoundRect(bubbleRect, bubbleCorner, bubbleCorner, Path.Direction.CW)
        bubblePath.moveTo(centerX - pointerH * 0.8f, bubbleBottom - 1f)
        bubblePath.lineTo(centerX, bubbleBottom + pointerH)
        bubblePath.lineTo(centerX + pointerH * 0.8f, bubbleBottom - 1f)
        bubblePath.close()

        val bubbleShadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#44000000")
            style = Paint.Style.FILL
        }
        canvas.drawPath(bubblePath, bubbleShadow)

        val bubbleBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        canvas.drawPath(bubblePath, bubbleBg)

        if (photoThumb != null) {
            canvas.save()
            val thumbPadding = bubbleW * 0.05f
            val thumbRect = RectF(bubbleLeft + thumbPadding, bubbleTop + thumbPadding, bubbleRight - thumbPadding, bubbleBottom - thumbPadding)
            val thumbClip = Path().apply {
                addRoundRect(thumbRect, bubbleCorner * 0.7f, bubbleCorner * 0.7f, Path.Direction.CW)
            }
            canvas.clipPath(thumbClip)
            val src = Rect(0, 0, photoThumb.width, photoThumb.height)
            canvas.drawBitmap(photoThumb, src, thumbRect, Paint(Paint.FILTER_BITMAP_FLAG))

            val darkStripH = thumbRect.height() * 0.36f
            val darkStrip = Paint().apply { color = Color.parseColor("#B3000000") }
            canvas.drawRect(thumbRect.left, thumbRect.bottom - darkStripH, thumbRect.right, thumbRect.bottom, darkStrip)

            val miniTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = darkStripH * 0.35f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val shortCoord = if (lat != 0.0 && lon != 0.0) String.format(Locale.US, "%.4f, %.4f", lat, lon) else wgs84.take(15)
            canvas.drawText(shortCoord, thumbRect.centerX(), thumbRect.bottom - darkStripH * 0.25f, miniTextPaint)
            canvas.restore()
        }

        canvas.restore() // restore map clip

        // 5. Divider line between Map and Address Bar
        val divPaint = Paint().apply {
            color = Color.parseColor("#E2E8F0")
            strokeWidth = 2f
        }
        canvas.drawLine(boxX, boxY + mapHeight, boxX + boxWidth, boxY + mapHeight, divPaint)

        // 6. Address Bar
        val dispAddress = when {
            address.isNotBlank() -> address
            lat != 0.0 && lon != 0.0 -> String.format(Locale.US, "%.6f, %.6f", lat, lon)
            wgs84.isNotBlank() -> wgs84
            else -> "Vị trí khảo sát thực địa"
        }

        val addrPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = addressBarHeight * 0.32f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.LEFT
        }

        val availWidth = boxWidth - boxWidth * 0.08f
        val truncatedAddr = android.text.TextUtils.ellipsize(dispAddress, android.text.TextPaint(addrPaint), availWidth, android.text.TextUtils.TruncateAt.END).toString()
        val addrY = boxY + mapHeight + addressBarHeight * 0.62f
        canvas.drawText(truncatedAddr, boxX + boxWidth * 0.04f, addrY, addrPaint)

        // 7. Outer border
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        canvas.drawRoundRect(totalRect, cornerRadius, cornerRadius, borderPaint)
    }
}
