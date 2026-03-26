package com.seve.app.domain.security

import android.Manifest
import android.app.ActivityManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

data class AppRiskInfo(
    val packageName: String,
    val appName: String,
    val isSystemApp: Boolean,
    val installSource: String?,          // null = sideloaded
    val riskScore: Int,
    val riskLevel: RiskLevel,
    val dangerousPermissions: List<PermissionRisk>,
    val behaviorFlags: List<BehaviorFlag>
)

data class PermissionRisk(
    val permission: String,
    val label: String,
    val score: Int,
    val reason: String
)

data class BehaviorFlag(
    val label: String,
    val description: String,
    val score: Int
)

enum class RiskLevel { SAFE, SUSPICIOUS, DANGEROUS }

@Singleton
class SecurityAnalyzer @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val pm = context.packageManager

    // Dangerous permissions with their risk scores
    private val dangerousPermissionMap = mapOf(
        Manifest.permission.READ_SMS to PermissionRisk(
            Manifest.permission.READ_SMS, "Read SMS", 20, "Can steal OTPs and private messages"
        ),
        Manifest.permission.SEND_SMS to PermissionRisk(
            Manifest.permission.SEND_SMS, "Send SMS", 20, "Can send fraudulent messages"
        ),
        Manifest.permission.RECEIVE_SMS to PermissionRisk(
            Manifest.permission.RECEIVE_SMS, "Receive SMS", 15, "Can intercept incoming messages"
        ),
        Manifest.permission.SYSTEM_ALERT_WINDOW to PermissionRisk(
            Manifest.permission.SYSTEM_ALERT_WINDOW, "Draw Over Apps", 25, "Can perform overlay/phishing attacks"
        ),
        Manifest.permission.BIND_ACCESSIBILITY_SERVICE to PermissionRisk(
            Manifest.permission.BIND_ACCESSIBILITY_SERVICE, "Accessibility Service", 30, "Full device control — highest risk"
        ),
        Manifest.permission.READ_CONTACTS to PermissionRisk(
            Manifest.permission.READ_CONTACTS, "Read Contacts", 10, "Can steal contact data"
        ),
        Manifest.permission.WRITE_CONTACTS to PermissionRisk(
            Manifest.permission.WRITE_CONTACTS, "Write Contacts", 10, "Can modify or delete contacts"
        ),
        Manifest.permission.RECEIVE_BOOT_COMPLETED to PermissionRisk(
            Manifest.permission.RECEIVE_BOOT_COMPLETED, "Auto-Start on Boot", 10, "Starts automatically when device boots"
        ),
        Manifest.permission.CAMERA to PermissionRisk(
            Manifest.permission.CAMERA, "Camera", 10, "Can take photos/videos silently"
        ),
        Manifest.permission.RECORD_AUDIO to PermissionRisk(
            Manifest.permission.RECORD_AUDIO, "Microphone", 15, "Can record audio silently"
        ),
        Manifest.permission.ACCESS_FINE_LOCATION to PermissionRisk(
            Manifest.permission.ACCESS_FINE_LOCATION, "Precise Location", 15, "Can track exact location"
        ),
        Manifest.permission.READ_CALL_LOG to PermissionRisk(
            Manifest.permission.READ_CALL_LOG, "Read Call Log", 15, "Can access call history"
        ),
        Manifest.permission.PROCESS_OUTGOING_CALLS to PermissionRisk(
            Manifest.permission.PROCESS_OUTGOING_CALLS, "Intercept Calls", 20, "Can intercept outgoing calls"
        ),
        Manifest.permission.REQUEST_INSTALL_PACKAGES to PermissionRisk(
            Manifest.permission.REQUEST_INSTALL_PACKAGES, "Install Packages", 20, "Can silently install other apps"
        ),
        "android.permission.BIND_DEVICE_ADMIN" to PermissionRisk(
            "android.permission.BIND_DEVICE_ADMIN", "Device Admin", 30, "Can wipe or lock device"
        )
    )

    suspend fun analyzeAllApps(): List<AppRiskInfo> = withContext(Dispatchers.IO) {
        val installedApps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
        installedApps.mapNotNull { appInfo ->
            try {
                analyzeApp(appInfo)
            } catch (e: Exception) {
                null
            }
        }.sortedByDescending { it.riskScore }
    }

    // Known legitimate store installer package names
    private val knownStoreInstallers = setOf(
        "com.android.vending",           // Google Play Store
        "com.google.android.feedback",   // Play feedback
        "com.amazon.venezia",            // Amazon Appstore
        "com.sec.android.app.samsungapps", // Samsung Galaxy Store
        "com.huawei.appmarket",          // Huawei AppGallery
        "com.xiaomi.market",             // Xiaomi GetApps
        "com.oppo.market",               // OPPO App Market
        "com.vivo.appstore"              // Vivo App Store
    )

    suspend fun analyzeSideloadedApps(): List<AppRiskInfo> = withContext(Dispatchers.IO) {
        analyzeAllApps().filter { app ->
            if (app.isSystemApp) return@filter false
            // Sideloaded = no installer OR installer not in known store list
            app.installSource == null || !knownStoreInstallers.contains(app.installSource)
        }
    }

    suspend fun analyzeBehaviorApps(): List<AppRiskInfo> = withContext(Dispatchers.IO) {
        analyzeAllApps().filter { app ->
            app.behaviorFlags.isNotEmpty()
        }
    }

    private fun analyzeApp(appInfo: ApplicationInfo): AppRiskInfo {
        val appName = pm.getApplicationLabel(appInfo).toString()
        val isSystemApp = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0

        // Get install source
        val installSource = getInstallSource(appInfo.packageName)

        // Get declared permissions AND their grant state
        val packageInfo = try {
            pm.getPackageInfo(appInfo.packageName, PackageManager.GET_PERMISSIONS)
        } catch (e: Exception) { null }

        val declaredPermissions = packageInfo?.requestedPermissions?.toList() ?: emptyList()
        val permissionFlags = packageInfo?.requestedPermissionsFlags ?: IntArray(0)

        // Only count permissions that are actually GRANTED by the user
        val grantedDangerousPermissions = declaredPermissions.filterIndexed { index, perm ->
            val isGranted = index < permissionFlags.size &&
                (permissionFlags[index] and PackageManager.GET_PERMISSIONS) != 0 ||
                pm.checkPermission(perm, appInfo.packageName) == PackageManager.PERMISSION_GRANTED
            isGranted && dangerousPermissionMap.containsKey(perm)
        }

        // Score only granted dangerous permissions
        val permissionRisks = grantedDangerousPermissions.mapNotNull { perm ->
            dangerousPermissionMap[perm]
        }

        // Behavior flags
        val behaviorFlags = mutableListOf<BehaviorFlag>()

        // Auto-start on boot
        if (declaredPermissions.contains(Manifest.permission.RECEIVE_BOOT_COMPLETED)) {
            behaviorFlags.add(BehaviorFlag("Auto-Start", "Starts on device boot", 10))
        }

        // Accessibility service
        if (declaredPermissions.contains(Manifest.permission.BIND_ACCESSIBILITY_SERVICE)) {
            behaviorFlags.add(BehaviorFlag("Accessibility Service", "Has full device control capability", 30))
        }

        // Overlay permission
        if (declaredPermissions.contains(Manifest.permission.SYSTEM_ALERT_WINDOW)) {
            behaviorFlags.add(BehaviorFlag("Overlay Attack Risk", "Can draw over other apps", 25))
        }

        // Sideloaded
        if (!isSystemApp && installSource == null) {
            behaviorFlags.add(BehaviorFlag("Sideloaded", "Not installed from Play Store", 15))
        }

        // Running as foreground service (check via ActivityManager)
        if (isRunningForegroundService(appInfo.packageName)) {
            behaviorFlags.add(BehaviorFlag("Always Running", "Has active foreground service", 10))
        }

        // Calculate total risk score
        val permScore = permissionRisks.sumOf { it.score }
        val behaviorScore = behaviorFlags.sumOf { it.score }
        // Sideloaded apps get +15 base
        val sideloadBonus = if (!isSystemApp && installSource == null) 15 else 0
        val totalScore = permScore + behaviorScore - sideloadBonus + sideloadBonus // already in flags

        val riskLevel = when {
            totalScore >= 60 -> RiskLevel.DANGEROUS
            totalScore >= 30 -> RiskLevel.SUSPICIOUS
            else -> RiskLevel.SAFE
        }

        return AppRiskInfo(
            packageName = appInfo.packageName,
            appName = appName,
            isSystemApp = isSystemApp,
            installSource = installSource,
            riskScore = totalScore,
            riskLevel = riskLevel,
            dangerousPermissions = permissionRisks,
            behaviorFlags = behaviorFlags
        )
    }

    private fun getInstallSource(packageName: String): String? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val info = pm.getInstallSourceInfo(packageName)
                info.installingPackageName
            } else {
                @Suppress("DEPRECATION")
                pm.getInstallerPackageName(packageName)
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun isRunningForegroundService(packageName: String): Boolean {
        return try {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            @Suppress("DEPRECATION")
            am.getRunningServices(Int.MAX_VALUE).any { service ->
                service.service.packageName == packageName && service.foreground
            }
        } catch (e: Exception) {
            false
        }
    }
}
