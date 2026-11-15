package com.baoverung.app.util

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.core.app.NotificationCompat
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import com.baoverung.app.data.local.entity.EmailQueueEntity
import java.io.File

object EmailSenderHelper {

    private const val TAG = "EmailSenderHelper"

    /**
     * Safely resolves a file path or URI string to a FileProvider Uri.
     */
    private fun getSafeUriForPath(context: Context, pathString: String): Uri? {
        if (pathString.isBlank()) return null
        return try {
            if (pathString.startsWith("content://")) {
                Uri.parse(pathString)
            } else {
                val file = File(pathString)
                if (file.exists() && file.length() > 0) {
                    try {
                        FileProvider.getUriForFile(
                            context,
                            "${context.packageName}.fileprovider",
                            file
                        )
                    } catch (e: Throwable) {
                        Log.e(TAG, "FileProvider error for $pathString: ${e.message}")
                        Uri.fromFile(file)
                    }
                } else {
                    try {
                        val u = Uri.parse(pathString)
                        if (u.scheme == "content" || u.scheme == "file") u else null
                    } catch (e: Throwable) {
                        null
                    }
                }
            }
        } catch (e: Throwable) {
            Log.e(TAG, "Error resolving URI for path: $pathString - ${e.message}")
            null
        }
    }

    /**
     * Sends a single email with optional single or pipe-separated multiple attachments using system Intent chooser.
     */
    fun sendEmail(
        context: Context,
        recipient: String,
        subject: String,
        body: String,
        attachmentPath: String? = null,
        forceGmailOnly: Boolean = false
    ): Boolean {
        try {
            var paths = if (!attachmentPath.isNullOrEmpty()) {
                attachmentPath.split("|").filter { it.isNotBlank() }
            } else emptyList()

            // Thu thập và giải quyết toàn bộ file đính kèm (Word, GPX, JSON và toàn bộ ảnh .jpg, .png)
            val fileList = paths.mapNotNull { p ->
                val f = File(p)
                if (f.exists() && f.isFile) f
                else PhotoAttachmentScanner.resolvePhotoFile(context, p)
            }.distinctBy { it.canonicalPath }

            val totalBytes = fileList.sumOf { it.length() }
            if (totalBytes > 10 * 1024 * 1024 && fileList.size > 1) {
                val existingZip = fileList.find { it.name.lowercase().endsWith(".zip") }
                if (existingZip != null) {
                    val mainWord = fileList.find { it.name.lowercase().endsWith(".docx") || it.name.lowercase().endsWith(".doc") }
                    paths = if (mainWord != null && mainWord != existingZip) {
                        listOf(mainWord.absolutePath, existingZip.absolutePath)
                    } else {
                        listOf(existingZip.absolutePath)
                    }
                } else {
                    val cacheDir = File(context.cacheDir, "reports_zip").apply { if (!exists()) mkdirs() }
                    val zipFile = File(cacheDir, "BaoCao_DinhKem_${System.currentTimeMillis()}.zip")
                    val createdZip = com.baoverung.app.gis.ZipExporter.createZipFile(fileList, zipFile.absolutePath)
                    if (createdZip != null && createdZip.exists()) {
                        val mainWord = fileList.find { it.name.lowercase().endsWith(".docx") || it.name.lowercase().endsWith(".doc") }
                        paths = if (mainWord != null) {
                            listOf(mainWord.absolutePath, createdZip.absolutePath)
                        } else {
                            listOf(createdZip.absolutePath)
                        }
                    }
                }
            } else {
                paths = fileList.map { it.absolutePath }
            }

            val uris = ArrayList<Uri>()
            for (p in paths) {
                val safeUri = getSafeUriForPath(context, p)
                if (safeUri != null && !uris.contains(safeUri)) {
                    uris.add(safeUri)
                }
            }

            val action = if (uris.size > 1) Intent.ACTION_SEND_MULTIPLE else if (uris.size == 1) Intent.ACTION_SEND else Intent.ACTION_SENDTO
            val intent = Intent(action).apply {
                if (uris.isEmpty()) {
                    data = Uri.parse("mailto:" + (if (recipient.isNotBlank()) recipient else ""))
                } else {
                    type = "message/rfc822" // Standard Email MIME type ensuring Gmail Compose populates Subject, Body, and Attachments
                    if (uris.size == 1) {
                        putExtra(Intent.EXTRA_STREAM, uris[0])
                    } else {
                        putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                    }
                    val clip = ClipData.newUri(context.contentResolver, "BaoVeRung Report", uris[0])
                    for (i in 1 until uris.size) {
                        clip.addItem(ClipData.Item(uris[i]))
                    }
                    clipData = clip
                }

                if (recipient.isNotBlank()) {
                    putExtra(Intent.EXTRA_EMAIL, arrayOf(recipient))
                }
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, body)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }

            // Always dispatch on Main Looper to guarantee Activity launch & Toast safety
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                try {
                    val pm = context.packageManager
                    var launched = false
                    val gmailPkg = "com.google.android.gm"

                    val isGmailInstalled = try {
                        pm.getPackageInfo(gmailPkg, 0) != null
                    } catch (_: Throwable) {
                        false
                    }

                    if (isGmailInstalled) {
                        try {
                            val directGmail = Intent(intent).apply {
                                setPackage(gmailPkg)
                            }
                            for (u in uris) {
                                try {
                                    context.grantUriPermission(gmailPkg, u, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                } catch (_: Throwable) {}
                            }
                            context.startActivity(directGmail)
                            launched = true
                        } catch (e: Throwable) {
                            Log.w(TAG, "Direct launch with com.google.android.gm failed: ${e.message}")
                        }
                    }

                    if (!launched) {
                        val chooser = Intent.createChooser(intent.apply { setPackage(null) }, "Gửi báo cáo qua Gmail...").apply {
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        try {
                            val resolveList = pm.queryIntentActivities(chooser, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)
                            for (info in resolveList) {
                                val pkg = info.activityInfo.packageName
                                for (u in uris) {
                                    try {
                                        context.grantUriPermission(pkg, u, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    } catch (_: Throwable) {}
                                }
                            }
                        } catch (_: Throwable) {}

                        context.startActivity(chooser)
                    }
                } catch (e: Throwable) {
                    Log.e(TAG, "Failed to start email intent: ${e.message}", e)
                    Toast.makeText(context, "Không thể mở ứng dụng gửi Email: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                }
            }
            return true
        } catch (e: Throwable) {
            Log.e(TAG, "sendEmail error: ${e.message}", e)
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                Toast.makeText(context, "Lỗi gửi báo cáo Email: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
            }
            return false
        }
    }

    /**
     * Sends multiple emails from queue using system Intent.
     */
    fun sendEmailQueueBatch(
        context: Context,
        emailQueue: List<EmailQueueEntity>,
        forceGmailOnly: Boolean = false
    ) {
        if (emailQueue.isEmpty()) {
            Toast.makeText(context, "Hàng chờ email trống!", Toast.LENGTH_SHORT).show()
            return
        }

        if (emailQueue.size == 1) {
            val item = emailQueue[0]
            sendEmail(context, item.recipientEmail, item.subject, item.body, item.attachmentPath, forceGmailOnly)
            return
        }

        try {
            val firstItem = emailQueue[0]
            val recipient = firstItem.recipientEmail
            val combinedSubject = "[Bảo vệ rừng] Báo cáo tổng hợp hàng chờ (${emailQueue.size} báo cáo)"
            val combinedBody = StringBuilder()
            combinedBody.append("TỔNG HỢP NHẬT KÝ VÀ BÁO CÁO THỰC ĐỊA (${emailQueue.size} MỤC)\n\n")

            val uris = ArrayList<Uri>()
            for ((index, item) in emailQueue.withIndex()) {
                combinedBody.append("--- Báo cáo #${index + 1} ---\n")
                combinedBody.append("Tiêu đề: ${item.subject}\n")
                combinedBody.append("Nội dung:\n${item.body}\n\n")

                if (!item.attachmentPath.isNullOrEmpty()) {
                    val paths = item.attachmentPath.split("|").filter { it.isNotBlank() }
                    for (p in paths) {
                        val safeUri = getSafeUriForPath(context, p)
                        if (safeUri != null && !uris.contains(safeUri)) {
                            uris.add(safeUri)
                        }
                    }
                }
            }

            val intent = Intent(if (uris.size > 1) Intent.ACTION_SEND_MULTIPLE else Intent.ACTION_SEND).apply {
                type = "message/rfc822"
                putExtra(Intent.EXTRA_EMAIL, arrayOf(recipient))
                putExtra(Intent.EXTRA_SUBJECT, combinedSubject)
                putExtra(Intent.EXTRA_TEXT, combinedBody.toString())

                if (uris.size > 1) {
                    putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                } else if (uris.size == 1) {
                    putExtra(Intent.EXTRA_STREAM, uris[0])
                }
                
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                setPackage("com.google.android.gm") // Force Gmail
            }

            try {
                context.startActivity(intent)
            } catch (e: Throwable) {
                try {
                    val chooser = Intent.createChooser(intent.apply { setPackage(null) }, "Gửi báo cáo hàng chờ...").apply {
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(chooser)
                } catch (ex: Throwable) {
                    Toast.makeText(context, "Không tìm thấy ứng dụng Email trên thiết bị!", Toast.LENGTH_LONG).show()
                }
            }
        } catch (e: Throwable) {
            Log.e(TAG, "Error batch sending emails: ${e.message}", e)
            Toast.makeText(context, "Lỗi khi mở Email: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
        }
    }

    private const val CHANNEL_ID = "forestry_reports"
    private const val NOTIF_ID = 2001

    /**
     * Shows a notification that triggers the email intent when clicked.
     */
    fun showReportNotification(
        context: Context,
        recipient: String,
        subject: String,
        body: String,
        attachmentPath: String? = null
    ) {
        try {
            val intent = Intent(context, NotificationReceiver::class.java).apply {
                putExtra("recipient", recipient)
                putExtra("subject", subject)
                putExtra("body", body)
                putExtra("attachmentPath", attachmentPath)
            }
            
            val pendingIntent = PendingIntent.getBroadcast(
                context, 
                NOTIF_ID, 
                intent, 
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val channel = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                NotificationChannel(CHANNEL_ID, "Báo cáo lâm nghiệp", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Thông báo nhắc nhở gửi báo cáo 17h"
                }
            } else null

            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O && channel != null) {
                manager.createNotificationChannel(channel)
            }

            val builder = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_email)
                .setContentTitle("Báo cáo 17h đã sẵn sàng")
                .setContentText("Chạm để mở Gmail gửi báo cáo tổng hợp dữ liệu hôm nay.")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)

            manager.notify(NOTIF_ID, builder.build())
        } catch (e: Throwable) {
            Log.e(TAG, "Error showing report notification: ${e.message}", e)
        }
    }

    /**
     * Receiver to handle notification click and launch email intent.
     */
    class NotificationReceiver : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            try {
                val recipient = intent.getStringExtra("recipient") ?: ""
                val subject = intent.getStringExtra("subject") ?: ""
                val body = intent.getStringExtra("body") ?: ""
                val attachmentPath = intent.getStringExtra("attachmentPath")
                
                sendEmail(context, recipient, subject, body, attachmentPath, forceGmailOnly = false)
            } catch (e: Throwable) {
                Log.e(TAG, "Error in NotificationReceiver onReceive: ${e.message}", e)
            }
        }
    }
}
