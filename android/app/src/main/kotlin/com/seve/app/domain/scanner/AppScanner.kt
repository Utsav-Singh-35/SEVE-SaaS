package com.seve.app.domain.scanner

import android.app.AppOpsManager
import android.app.usage.StorageStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import android.os.UserHandle
import android.os.storage.StorageManager
import com.seve.app.data.model.AppInfo
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppScanner @Inject constructor(
    @ApplicationContext private val context: Context
) {

    private fun hasUsageStatsPermission(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun walkDirSize(path: String?): Long {
        if (path == null) return 0L
        return try {
            java.io.File(path).walkTopDown()
                .filter { it.isFile }
                .sumOf { it.length() }
        } catch (_: Exception) { 0L }
    }

    suspend fun scanInstalledApps(): Result<List<AppInfo>> = withContext(Dispatchers.IO) {
        try {
            val packageManager = context.packageManager
            val storageStatsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.getSystemService(Context.STORAGE_STATS_SERVICE) as StorageStatsManager
            } else null

            val apps = mutableListOf<AppInfo>()

            val installedApps = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getInstalledApplications(
                    PackageManager.ApplicationInfoFlags.of(PackageManager.GET_META_DATA.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                packageManager.getInstalledApplications(PackageManager.GET_META_DATA)
            }

            installedApps.forEach { appInfo ->
                try {
                    val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        packageManager.getPackageInfo(
                            appInfo.packageName,
                            PackageManager.PackageInfoFlags.of(0)
                        )
                    } else {
                        @Suppress("DEPRECATION")
                        packageManager.getPackageInfo(appInfo.packageName, 0)
                    }

                    val appName = packageManager.getApplicationLabel(appInfo).toString()
                    val icon = try { packageManager.getApplicationIcon(appInfo) } catch (_: Exception) { null }
                    val isSystemApp = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                    val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        packageInfo.longVersionCode
                    } else {
                        @Suppress("DEPRECATION")
                        packageInfo.versionCode.toLong()
                    }

                    val appSize = try { java.io.File(appInfo.sourceDir).length() } catch (_: Exception) { 0L }

                    // Get data + cache bytes
                    var dataBytes = 0L
                    var cacheBytes = 0L
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && storageStatsManager != null && hasUsageStatsPermission()) {
                        try {
                            val storageManager = context.getSystemService(Context.STORAGE_SERVICE) as StorageManager
                            val storageUuid = storageManager.getUuidForPath(
                                java.io.File(appInfo.dataDir ?: appInfo.sourceDir)
                            )
                            val user: UserHandle = Process.myUserHandle()
                            val stats = storageStatsManager.queryStatsForPackage(
                                storageUuid, appInfo.packageName, user
                            )
                            dataBytes = stats.dataBytes
                            cacheBytes = stats.cacheBytes
                        } catch (_: Exception) {}
                    }
                    // Fallback: walk dataDir and cacheDir directly
                    if (dataBytes == 0L) {
                        dataBytes = walkDirSize(appInfo.dataDir)
                    }
                    if (cacheBytes == 0L && appInfo.dataDir != null) {
                        cacheBytes = walkDirSize("${appInfo.dataDir}/cache")
                        // subtract cache from data to avoid double-counting
                        dataBytes = maxOf(0L, dataBytes - cacheBytes)
                    }

                    apps.add(
                        AppInfo(
                            appName = appName,
                            packageName = appInfo.packageName,
                            icon = icon,
                            versionName = packageInfo.versionName ?: "Unknown",
                            versionCode = versionCode,
                            installDate = packageInfo.firstInstallTime,
                            updateDate = packageInfo.lastUpdateTime,
                            appSize = appSize,
                            dataBytes = dataBytes,
                            cacheBytes = cacheBytes,
                            isSystemApp = isSystemApp,
                            isEnabled = appInfo.enabled
                        )
                    )
                } catch (_: Exception) {}
            }

            Result.success(apps.sortedBy { it.appName.lowercase() })
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
