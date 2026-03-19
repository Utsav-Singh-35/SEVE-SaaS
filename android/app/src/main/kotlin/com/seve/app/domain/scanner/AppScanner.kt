package com.seve.app.domain.scanner

import android.app.usage.StorageStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.storage.StorageManager
import com.seve.app.data.model.AppInfo
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppScanner @Inject constructor(
    @ApplicationContext private val context: Context
) {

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

                    // Total storage = app + data + cache via StorageStatsManager (API 26+)
                    val totalStorageBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && storageStatsManager != null) {
                        try {
                            val uid = appInfo.uid
                            val storageUuid = try {
                                StorageManager.UUID_DEFAULT
                            } catch (_: Exception) {
                                UUID.fromString("00000000-0000-0000-0000-000000000000")
                            }
                            val stats = storageStatsManager.queryStatsForUid(storageUuid, uid)
                            stats.appBytes + stats.dataBytes + stats.cacheBytes
                        } catch (_: Exception) {
                            appSize
                        }
                    } else {
                        appSize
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
                            totalStorageBytes = totalStorageBytes,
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
