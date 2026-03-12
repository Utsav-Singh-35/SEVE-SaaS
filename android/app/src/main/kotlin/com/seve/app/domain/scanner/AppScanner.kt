package com.seve.app.domain.scanner

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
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
    
    suspend fun scanInstalledApps(): Result<List<AppInfo>> = withContext(Dispatchers.IO) {
        try {
            val packageManager = context.packageManager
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
                    val icon = try {
                        packageManager.getApplicationIcon(appInfo)
                    } catch (e: Exception) {
                        null
                    }
                    
                    val isSystemApp = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                    val isEnabled = appInfo.enabled
                    
                    val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        packageInfo.longVersionCode
                    } else {
                        @Suppress("DEPRECATION")
                        packageInfo.versionCode.toLong()
                    }
                    
                    // Get app size (approximate from sourceDir)
                    val appSize = try {
                        java.io.File(appInfo.sourceDir).length()
                    } catch (e: Exception) {
                        0L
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
                            isSystemApp = isSystemApp,
                            isEnabled = isEnabled
                        )
                    )
                } catch (e: Exception) {
                    // Skip apps that cause errors
                    e.printStackTrace()
                }
            }
            
            // Sort by app name
            Result.success(apps.sortedBy { it.appName.lowercase() })
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
