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
        val separateStampPosition: String = "TOP_LEFT",
        val showLogo: Boolean = true,
        val logoType: String = "DEFAULT", // "DEFAULT", "SHIELD", "PINE", "STAR", "CUSTOM", "NONE"
        val customLogoPath: String = "",
        val customLogoText: String = "Ứng dụng Bảo vệ rừng"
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

        if (!settings.showInfo && !settings.showSeparateStamp) return workingBitmap

        val finalBitmap = workingBitmap
        val canvas = Canvas(finalBitmap)
        val width = finalBitmap.width.toFloat()
        val height = finalBitmap.height.toFloat()
        val baseTextSize = width / (38f - (settings.labelSize - 11f).coerceIn(-4f, 12f))

        if (settings.showInfo) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#F8FAFC")
                textSize = baseTextSize
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            }

            val headerPaint = Paint(paint).apply {
                color = Color.parseColor("#4ADE80")
                textSize = baseTextSize * 1.12f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }

            val boldPaint = Paint(paint).apply {
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                color = settings.labelColor
            }

            val unitPaint = Paint(paint).apply {
                color = Color.parseColor("#CBD5E1")
                textSize = baseTextSize * 0.92f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }

            val brandPaint = Paint(paint).apply {
                color = Color.parseColor("#E2E8F0")
                textSize = baseTextSize * 0.92f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }

            val outerMargin = width * 0.025f
            val padX = width * 0.024f
            val padY = width * 0.020f
            val accentW = (width * 0.007f).coerceAtLeast(4f)
            val contentOffsetLeft = padX + accentW + baseTextSize * 0.45f
            val lineSpacing = baseTextSize * 0.55f
            val rowHeight = baseTextSize + lineSpacing
            val iconOffset = baseTextSize * 1.3f
            val logoSize = baseTextSize * 1.75f

            val customLogoBmp: Bitmap? = if (settings.logoType == "CUSTOM" && settings.customLogoPath.isNotBlank()) {
                try {
                    val f = java.io.File(settings.customLogoPath)
                    if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else logo
                } catch (_: Exception) { logo }
            } else logo

            val hasLogoIcon = settings.showLogo && settings.logoType != "NONE"
            val brandLabel = settings.customLogoText.trim()
            val showBrandRow = settings.showLogo && (hasLogoIcon || brandLabel.isNotBlank())

            var visibleLines = 0f
            val lineWidths = mutableListOf<Float>()

            if (settings.showOfficer) {
                visibleLines += 1.05f
                lineWidths.add(headerPaint.measureText(userName.uppercase()))
            }
            if (settings.showDepartmentUnit && unitName.isNotBlank()) {
                visibleLines += 0.95f
                lineWidths.add(unitPaint.measureText(unitName))
            }
            if (settings.showTime) {
                visibleLines += 1f
                lineWidths.add(iconOffset + paint.measureText(time))
            }

            val hasHeaderSection = settings.showOfficer || (settings.showDepartmentUnit && unitName.isNotBlank()) || settings.showTime
            val hasBodySection = settings.showAddress || settings.showWgs84 || settings.showVn2000 || settings.showAccuracy || settings.showAltitude || settings.showDirection
            if (hasHeaderSection && hasBodySection) {
                visibleLines += 0.35f
            }

            val maxAllowedCardWidth = width - outerMargin * 2f
            val maxTextWidth = maxAllowedCardWidth - contentOffsetLeft - padX
            val displayAddress = if (settings.showAddress && address.isNotBlank()) {
                android.text.TextUtils.ellipsize(
                    address,
                    android.text.TextPaint(paint),
                    maxTextWidth - iconOffset,
                    android.text.TextUtils.TruncateAt.END
                ).toString()
            } else address

            if (settings.showAddress) {
                visibleLines += 1f
                lineWidths.add(iconOffset + paint.measureText(displayAddress))
            }
            if (settings.showWgs84) {
                visibleLines += 1f
                lineWidths.add(iconOffset + paint.measureText(wgs84))
            }
            if (settings.showVn2000) {
                visibleLines += 1f
                lineWidths.add(iconOffset + boldPaint.measureText("$localCoord ($systemName)"))
            }
            if (settings.showAccuracy || settings.showAltitude || settings.showDirection) {
                visibleLines += 1.05f
                var accAltWidth = 0f
                if (settings.showAccuracy) {
                    accAltWidth += iconOffset + boldPaint.measureText("±${String.format(Locale.US, "%.1f", accuracy)} m")
                }
                if (settings.showAltitude) {
                    if (accAltWidth > 0f) accAltWidth += baseTextSize * 1.1f
                    accAltWidth += iconOffset + boldPaint.measureText("${String.format(Locale.US, "%.0f", altitude)} m")
                }
                if (settings.showDirection) {
                    if (accAltWidth > 0f) accAltWidth += baseTextSize * 1.1f
                    accAltWidth += iconOffset + boldPaint.measureText(formatCompassDirection(direction))
                }
                lineWidths.add(accAltWidth)
            }

            if (showBrandRow) {
                visibleLines += 1.35f
                val footerW = (if (hasLogoIcon) logoSize + baseTextSize * 0.55f else 0f) +
                    (if (brandLabel.isNotBlank()) brandPaint.measureText(brandLabel) else 0f)
                lineWidths.add(footerW)
            }

            if (visibleLines > 0f) {
                val maxLineWidth = lineWidths.maxOrNull() ?: (width * 0.45f)
                val calculatedBoxWidth = contentOffsetLeft + maxLineWidth + padX
                val boxWidth = calculatedBoxWidth.coerceIn(width * 0.42f, maxAllowedCardWidth)
                val boxHeight = (rowHeight * visibleLines) + padY * 2f

                val startX = if (settings.position.endsWith("RIGHT")) width - boxWidth - outerMargin else outerMargin
                val startY = if (settings.position.startsWith("TOP")) outerMargin else height - boxHeight - outerMargin
                val cornerRadius = baseTextSize * 0.75f
                val cardRect = RectF(startX, startY, startX + boxWidth, startY + boxHeight)

                // 1. Soft Shadow + Rounded Slate Glass Card + Border
                val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#55000000")
                    style = Paint.Style.FILL
                }
                canvas.drawRoundRect(
                    RectF(startX - 2f, startY + 2f, startX + boxWidth + 2f, startY + boxHeight + 6f),
                    cornerRadius + 2f, cornerRadius + 2f, shadowPaint
                )

                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#D90F172A")
                    style = Paint.Style.FILL
                }
                canvas.drawRoundRect(cardRect, cornerRadius, cornerRadius, bgPaint)

                val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#6638BDF8")
                    style = Paint.Style.STROKE
                    strokeWidth = (width / 600f).coerceAtLeast(2f)
                }
                canvas.drawRoundRect(cardRect, cornerRadius, cornerRadius, borderPaint)

                // 2. Vertical Accent Bar on the Left
                val accentRect = RectF(
                    startX + padX * 0.65f,
                    startY + padY * 0.85f,
                    startX + padX * 0.65f + accentW,
                    startY + boxHeight - padY * 0.85f
                )
                val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        accentRect.left, accentRect.top,
                        accentRect.left, accentRect.bottom,
                        intArrayOf(Color.parseColor("#4ADE80"), settings.labelColor, Color.parseColor("#38BDF8")),
                        null,
                        Shader.TileMode.CLAMP
                    )
                    style = Paint.Style.FILL
                }
                canvas.drawRoundRect(accentRect, accentW / 2f, accentW / 2f, accentPaint)

                val textStartX = startX + contentOffsetLeft
                var currentY = startY + padY + baseTextSize

                // 3. Header: Officer & Department/Unit
                if (settings.showOfficer) {
                    canvas.drawText(userName.uppercase(), textStartX, currentY, headerPaint)
                    currentY += rowHeight * 1.02f
                }
                if (settings.showDepartmentUnit && unitName.isNotBlank()) {
                    canvas.drawText(unitName, textStartX, currentY, unitPaint)
                    currentY += rowHeight * 0.95f
                }

                // 4. Time row
                if (settings.showTime) {
                    drawClockIcon(canvas, textStartX, currentY - baseTextSize * 0.36f, baseTextSize * 0.82f)
                    canvas.drawText(time, textStartX + iconOffset, currentY, paint)
                    currentY += rowHeight
                }

                // 5. Separator Line
                if (hasHeaderSection && hasBodySection) {
                    val divY = currentY - rowHeight * 0.55f
                    val divPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.parseColor("#554ADE80")
                        strokeWidth = (width / 550f).coerceAtLeast(1.5f)
                    }
                    canvas.drawLine(textStartX, divY, startX + boxWidth - padX, divY, divPaint)
                    currentY += rowHeight * 0.35f
                }

                // 6. Address Row
                if (settings.showAddress) {
                    drawLocationIcon(canvas, textStartX, currentY - baseTextSize * 0.36f, baseTextSize * 0.82f)
                    canvas.drawText(displayAddress, textStartX + iconOffset, currentY, paint)
                    currentY += rowHeight
                }

                // 7. WGS84 Row
                if (settings.showWgs84) {
                    drawGlobeIcon(canvas, textStartX, currentY - baseTextSize * 0.36f, baseTextSize * 0.82f)
                    canvas.drawText(wgs84, textStartX + iconOffset, currentY, paint)
                    currentY += rowHeight
                }

                // 8. Local Coordinate Row (VN2000 / Active System)
                if (settings.showVn2000) {
                    drawHashIcon(canvas, textStartX, currentY - baseTextSize * 0.36f, baseTextSize * 0.82f)
                    canvas.drawText("$localCoord ($systemName)", textStartX + iconOffset, currentY, boldPaint)
                    currentY += rowHeight
                }

                // 9. Accuracy, Altitude & Direction Row
                if (settings.showAccuracy || settings.showAltitude || settings.showDirection) {
                    var iconX = textStartX
                    if (settings.showAccuracy) {
                        drawTargetIcon(canvas, iconX, currentY - baseTextSize * 0.36f, baseTextSize * 0.82f)
                        val accText = "±${String.format(Locale.US, "%.1f", accuracy)} m"
                        canvas.drawText(accText, iconX + iconOffset, currentY, boldPaint)
                        iconX += iconOffset + boldPaint.measureText(accText) + baseTextSize * 1.1f
                    }
                    if (settings.showAltitude) {
                        drawAltIcon(canvas, iconX, currentY - baseTextSize * 0.36f, baseTextSize * 0.82f)
                        val altText = "${String.format(Locale.US, "%.0f", altitude)} m"
                        canvas.drawText(altText, iconX + iconOffset, currentY, boldPaint)
                        iconX += iconOffset + boldPaint.measureText(altText) + baseTextSize * 1.1f
                    }
                    if (settings.showDirection) {
                        drawCompassIcon(canvas, iconX, currentY - baseTextSize * 0.36f, baseTextSize * 0.82f)
                        val dirText = formatCompassDirection(direction)
                        canvas.drawText(dirText, iconX + iconOffset, currentY, boldPaint)
                    }
                    currentY += rowHeight * 1.05f
                }

                // 10. Brand / Logo Footer
                if (showBrandRow) {
                    val footerDivY = currentY - rowHeight * 0.58f
                    val footerDivPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.parseColor("#33FFFFFF")
                        strokeWidth = (width / 650f).coerceAtLeast(1f)
                    }
                    canvas.drawLine(textStartX, footerDivY, startX + boxWidth - padX, footerDivY, footerDivPaint)
                    currentY += rowHeight * 0.25f

                    var brandTextX = textStartX
                    if (hasLogoIcon) {
                        val iconTop = currentY - baseTextSize * 0.95f
                        val iconRect = RectF(textStartX, iconTop, textStartX + logoSize, iconTop + logoSize)
                        when (settings.logoType) {
                            "SHIELD" -> drawShieldLogo(canvas, iconRect)
                            "PINE" -> drawPineLogo(canvas, iconRect)
                            "STAR" -> drawStarLogo(canvas, iconRect)
                            else -> {
                                if (customLogoBmp != null) {
                                    canvas.save()
                                    val clipPath = Path().apply {
                                        addRoundRect(iconRect, logoSize * 0.22f, logoSize * 0.22f, Path.Direction.CW)
                                    }
                                    canvas.clipPath(clipPath)
                                    val src = Rect(0, 0, customLogoBmp.width, customLogoBmp.height)
                                    canvas.drawBitmap(customLogoBmp, src, iconRect, Paint(Paint.FILTER_BITMAP_FLAG))
                                    canvas.restore()
                                } else {
                                    drawShieldLogo(canvas, iconRect)
                                }
                            }
                        }
                        brandTextX += logoSize + baseTextSize * 0.55f
                    }
                    if (brandLabel.isNotBlank()) {
                        canvas.drawText(brandLabel, brandTextX, currentY + baseTextSize * 0.1f, brandPaint)
                    }
                }
            }
        }

        // 11. Separate Top Google Map Stamp (Square)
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

    private fun drawShieldLogo(canvas: Canvas, rect: RectF) {
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#166534")
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(rect, rect.width() * 0.22f, rect.height() * 0.22f, bgPaint)
        val shieldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#4ADE80")
            style = Paint.Style.FILL
        }
        val cx = rect.centerX()
        val top = rect.top + rect.height() * 0.16f
        val bottom = rect.bottom - rect.height() * 0.14f
        val left = rect.left + rect.width() * 0.22f
        val right = rect.right - rect.width() * 0.22f
        val midY = rect.top + rect.height() * 0.52f
        val path = Path().apply {
            moveTo(cx, top)
            lineTo(right, top + rect.height() * 0.12f)
            lineTo(right, midY)
            quadTo(right, bottom - rect.height() * 0.1f, cx, bottom)
            quadTo(left, bottom - rect.height() * 0.1f, left, midY)
            lineTo(left, top + rect.height() * 0.12f)
            close()
        }
        canvas.drawPath(path, shieldPaint)
    }

    private fun drawPineLogo(canvas: Canvas, rect: RectF) {
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#14532D")
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(rect, rect.width() * 0.22f, rect.height() * 0.22f, bgPaint)
        val treePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#4ADE80")
            style = Paint.Style.FILL
        }
        val cx = rect.centerX()
        val w = rect.width()
        val h = rect.height()
        val top1 = rect.top + h * 0.15f
        val bot1 = rect.top + h * 0.48f
        val top2 = rect.top + h * 0.36f
        val bot2 = rect.top + h * 0.74f
        val p1 = Path().apply {
            moveTo(cx, top1)
            lineTo(cx + w * 0.26f, bot1)
            lineTo(cx - w * 0.26f, bot1)
            close()
        }
        val p2 = Path().apply {
            moveTo(cx, top2)
            lineTo(cx + w * 0.34f, bot2)
            lineTo(cx - w * 0.34f, bot2)
            close()
        }
        canvas.drawPath(p1, treePaint)
        canvas.drawPath(p2, treePaint)
        val trunkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FBBF24")
            style = Paint.Style.FILL
        }
        canvas.drawRect(cx - w * 0.07f, bot2, cx + w * 0.07f, rect.bottom - h * 0.12f, trunkPaint)
    }

    private fun drawStarLogo(canvas: Canvas, rect: RectF) {
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#991B1B")
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(rect, rect.width() * 0.22f, rect.height() * 0.22f, bgPaint)
        val starPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FFD700")
            style = Paint.Style.FILL
        }
        val cx = rect.centerX()
        val cy = rect.centerY()
        val outerR = rect.width() * 0.36f
        val innerR = outerR * 0.42f
        val path = Path()
        for (i in 0 until 10) {
            val angle = Math.toRadians((i * 36.0) - 90.0)
            val r = if (i % 2 == 0) outerR else innerR
            val px = (cx + r * Math.cos(angle)).toFloat()
            val py = (cy + r * Math.sin(angle)).toFloat()
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()
        canvas.drawPath(path, starPaint)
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
            writeExifToInstance(exif, latitude, longitude, altitude)
        } catch (e: Exception) {
            android.util.Log.e("WatermarkHelper", "Error writing EXIF attributes", e)
        }
    }

    fun writeExifMetadata(
        fd: java.io.FileDescriptor,
        latitude: Double,
        longitude: Double,
        altitude: Double = 0.0
    ) {
        try {
            val exif = android.media.ExifInterface(fd)
            writeExifToInstance(exif, latitude, longitude, altitude)
        } catch (e: Exception) {
            android.util.Log.e("WatermarkHelper", "Error writing EXIF attributes to FileDescriptor", e)
        }
    }

    private fun writeExifToInstance(
        exif: android.media.ExifInterface,
        latitude: Double,
        longitude: Double,
        altitude: Double
    ) {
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
            val urls = com.baoverung.app.gis.SatelliteTileHttpClient.buildCandidateUrls("Street", zoom, tileX, tileY)
            val bytes = com.baoverung.app.gis.SatelliteTileHttpClient.fetchTileBytes(urls) ?: return null
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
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
