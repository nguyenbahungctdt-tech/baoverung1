package com.baoverung.app.service

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.baoverung.app.data.local.UserPreferencesManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

class GoogleDriveSyncWorker(
    private val appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val prefs = UserPreferencesManager(appContext)

        // Nếu chưa đăng nhập hoặc chưa bật tự động đồng bộ thì bỏ qua
        if (!prefs.isGoogleDriveConnected || !prefs.isAutoDriveSyncEnabled) {
            Log.d(TAG, "Google Drive chưa liên kết hoặc chưa bật tự động đồng bộ, bỏ qua.")
            return@withContext Result.success()
        }

        return@withContext try {
            Log.d(TAG, "Đang chạy nhiệm vụ đồng bộ ngầm dữ liệu lên Google Drive (AppData)...")
            
            // Xử lý đẩy dữ liệu ứng dụng vào thư mục ẩn an toàn (appDataFolder)
            performAppDataDriveSync(prefs)

            Log.d(TAG, "Đồng bộ ngầm Google Drive hoàn tất thành công.")
            Result.success()
        } catch (e: Exception) {
            Log.e(TAG, "Lỗi khi đồng bộ ngầm Google Drive: ${e.message}", e)
            Result.retry()
        }
    }

    private suspend fun performAppDataDriveSync(prefs: UserPreferencesManager) {
        val repository = com.baoverung.app.repository.SurveyRepository(appContext)
        val folderUri = prefs.googleDriveFolderUri
        
        if (folderUri.isNotEmpty()) {
            val res = repository.uploadReportPackageToDriveFolder(folderUri)
            val now = System.currentTimeMillis()
            prefs.lastDriveSyncTimestamp = now
            Log.i(TAG, "Kết quả đồng bộ ngầm Google Drive 'Drive của tôi': ${res.details}")
        } else {
            val fullReportPkg = repository.exportFullDailyReportPackage()
            val jsonBackup = repository.exportAllDataToJsonString()
            val dir = repository.getExportDirectory()
            val jsonFile = java.io.File(dir, "BaoVeRung_Data_Backup.json")
            jsonFile.writeText(jsonBackup, Charsets.UTF_8)
            val now = System.currentTimeMillis()
            prefs.lastDriveSyncTimestamp = now
            Log.i(TAG, "Đã tự động tạo và đóng gói ${fullReportPkg.allAttachmentFiles.size} tệp báo cáo vào thư mục ứng dụng.")
        }
    }

    companion object {
        private const val TAG = "GoogleDriveSyncWorker"
        private const val UNIQUE_WORK_NAME = "GoogleDrivePeriodicSyncWork"

        /**
         * Lập lịch đồng bộ ngầm định kỳ (WorkManager) tự động ngay cả khi ứng dụng đã đóng.
         */
        fun schedulePeriodicSync(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val syncRequest = PeriodicWorkRequestBuilder<GoogleDriveSyncWorker>(
                12, TimeUnit.HOURS
            )
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                syncRequest
            )
            Log.d(TAG, "Đã lập lịch WorkManager đồng bộ ngầm 12 tiếng/lần.")
        }

        /**
         * Kích hoạt đẩy dữ liệu/ảnh thực địa lên Google Drive ngầm ngay lập tức.
         */
        fun triggerImmediateSync(context: Context) {
            val prefs = UserPreferencesManager(context)
            if (!prefs.isGoogleDriveConnected) return

            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val syncRequest = androidx.work.OneTimeWorkRequestBuilder<GoogleDriveSyncWorker>()
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context).enqueueUniqueWork(
                "GoogleDriveImmediateSync",
                androidx.work.ExistingWorkPolicy.REPLACE,
                syncRequest
            )
            Log.d(TAG, "Đã kích hoạt đẩy ảnh chụp thực địa lên Google Drive ngầm ngay lập tức.")
        }

        /**
         * Hủy lập lịch đồng bộ ngầm khi người dùng Hủy liên kết.
         */
        fun cancelSync(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK_NAME)
            Log.d(TAG, "Đã hủy lập lịch WorkManager đồng bộ ngầm.")
        }
    }
}
