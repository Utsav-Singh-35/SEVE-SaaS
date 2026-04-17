package com.seve.app.ui.monitor

import android.app.ActivityManager
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.os.BatteryManager
import android.os.Build
import android.os.Process
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.NetworkInterface
import java.net.URL
import javax.inject.Inject

data class BatteryInfo(
    val level: Int,
    val isCharging: Boolean,
    val chargeSource: String,
    val temperature: Float,
    val voltage: Int,
    val health: String
)

data class CpuProcessInfo(
    val pid: Int,
    val name: String,
    val importance: String,
    val isHighActivity: Boolean
)

data class RecentAppInfo(
    val packageName: String,
    val appName: String,
    val lastUsed: Long,
    val totalForegroundMs: Long
)

data class RunningServiceInfo(
    val packageName: String,
    val appName: String,
    val startedAt: Long
)

data class NetworkInterfaceInfo(
    val name: String,
    val addresses: List<String>,
    val isUp: Boolean,
    val isLoopback: Boolean,
    val isSuspicious: Boolean
)

data class ApkAnalysisResult(
    val fileName: String,
    val permissions: List<String>,
    val dangerousPermissions: List<String>,
    val riskScore: Int,
    val riskLevel: String
)

data class AppNetworkUsage(
    val appName: String,
    val packageName: String,
    val txBytes: Long,   // sent
    val rxBytes: Long,   // received
    val totalBytes: Long,
    val isSuspicious: Boolean,  // high data + risky permissions
    val suspiciousReason: String
)

data class SuspiciousPermissionAlert(
    val appName: String,
    val packageName: String,
    val permission: String,
    val label: String,
    val isGranted: Boolean
)

data class PrivacyAccessEvent(
    val appName: String,
    val packageName: String,
    val accessType: String,   // "Microphone", "Camera", "Location"
    val lastAccessTime: Long, // timestamp
    val wasInBackground: Boolean,
    val emoji: String
)

@HiltViewModel
class MonitorViewModel @Inject constructor(
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _batteryInfo = MutableStateFlow<BatteryInfo?>(null)
    val batteryInfo: StateFlow<BatteryInfo?> = _batteryInfo

    private val _cpuProcesses = MutableStateFlow<List<CpuProcessInfo>>(emptyList())
    val cpuProcesses: StateFlow<List<CpuProcessInfo>> = _cpuProcesses

    private val _isLoadingCpu = MutableStateFlow(false)
    val isLoadingCpu: StateFlow<Boolean> = _isLoadingCpu

    private val _recentApps = MutableStateFlow<List<RecentAppInfo>>(emptyList())
    val recentApps: StateFlow<List<RecentAppInfo>> = _recentApps

    private val _runningServices = MutableStateFlow<List<RunningServiceInfo>>(emptyList())
    val runningServices: StateFlow<List<RunningServiceInfo>> = _runningServices

    private val _isLoadingActivity = MutableStateFlow(false)
    val isLoadingActivity: StateFlow<Boolean> = _isLoadingActivity

    private val _networkInterfaces = MutableStateFlow<List<NetworkInterfaceInfo>>(emptyList())
    val networkInterfaces: StateFlow<List<NetworkInterfaceInfo>> = _networkInterfaces

    private val _activeNetworkType = MutableStateFlow("Unknown")
    val activeNetworkType: StateFlow<String> = _activeNetworkType

    private val _isLoadingNetwork = MutableStateFlow(false)
    val isLoadingNetwork: StateFlow<Boolean> = _isLoadingNetwork

    private val _apkResult = MutableStateFlow<ApkAnalysisResult?>(null)
    val apkResult: StateFlow<ApkAnalysisResult?> = _apkResult

    private val _isAnalyzingApk = MutableStateFlow(false)
    val isAnalyzingApk: StateFlow<Boolean> = _isAnalyzingApk

    private val _appNetworkUsage = MutableStateFlow<List<AppNetworkUsage>>(emptyList())
    val appNetworkUsage: StateFlow<List<AppNetworkUsage>> = _appNetworkUsage

    private val _isLoadingNetworkUsage = MutableStateFlow(false)
    val isLoadingNetworkUsage: StateFlow<Boolean> = _isLoadingNetworkUsage

    private val _suspiciousAlerts = MutableStateFlow<List<SuspiciousPermissionAlert>>(emptyList())
    val suspiciousAlerts: StateFlow<List<SuspiciousPermissionAlert>> = _suspiciousAlerts

    private val _devicePublicIp = MutableStateFlow<String?>(null)
    val devicePublicIp: StateFlow<String?> = _devicePublicIp

    private val _privacyAccessEvents = MutableStateFlow<List<PrivacyAccessEvent>>(emptyList())
    val privacyAccessEvents: StateFlow<List<PrivacyAccessEvent>> = _privacyAccessEvents

    // Track already-notified events to avoid duplicate alerts: "packageName_accessType"
    private val notifiedPrivacyEvents = mutableSetOf<String>()
    private val dangerousPermissions = setOf(
        "android.permission.READ_SMS",
        "android.permission.SEND_SMS",
        "android.permission.RECEIVE_SMS",
        "android.permission.READ_CONTACTS",
        "android.permission.WRITE_CONTACTS",
        "android.permission.ACCESS_FINE_LOCATION",
        "android.permission.ACCESS_COARSE_LOCATION",
        "android.permission.RECORD_AUDIO",
        "android.permission.CAMERA",
        "android.permission.READ_CALL_LOG",
        "android.permission.WRITE_CALL_LOG",
        "android.permission.PROCESS_OUTGOING_CALLS",
        "android.permission.SYSTEM_ALERT_WINDOW",
        "android.permission.BIND_ACCESSIBILITY_SERVICE",
        "android.permission.RECEIVE_BOOT_COMPLETED",
        "android.permission.READ_PHONE_STATE",
        "android.permission.CALL_PHONE",
        "android.permission.GET_ACCOUNTS",
        "android.permission.USE_BIOMETRIC",
        "android.permission.MANAGE_EXTERNAL_STORAGE"
    )

    fun loadBatteryInfo() {
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val intent = context.registerReceiver(null, filter) ?: return
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        val batteryPct = if (scale > 0) (level * 100 / scale) else 0
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
        val chargePlug = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1)
        val chargeSource = when (chargePlug) {
            BatteryManager.BATTERY_PLUGGED_USB -> "USB"
            BatteryManager.BATTERY_PLUGGED_AC -> "AC Charger"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless"
            else -> "Not Charging"
        }
        val temp = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f
        val voltage = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0)
        val healthInt = intent.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN)
        val health = when (healthInt) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheat"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Dead"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over Voltage"
            BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
            else -> "Unknown"
        }
        _batteryInfo.value = BatteryInfo(batteryPct, isCharging, chargeSource, temp, voltage, health)
    }

    fun loadAppActivity() {
        viewModelScope.launch(Dispatchers.IO) {
            _isLoadingActivity.value = true
            try {
                val pm = context.packageManager
                val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager

                // --- Recent apps via UsageStatsManager ---
                val usageManager = context.getSystemService(Context.USAGE_STATS_SERVICE) as android.app.usage.UsageStatsManager
                val now = System.currentTimeMillis()
                val stats = usageManager.queryUsageStats(
                    android.app.usage.UsageStatsManager.INTERVAL_DAILY,
                    now - 3 * 60 * 60 * 1000L, // last 3 hours
                    now
                )
                val recent = stats
                    ?.filter { it.totalTimeInForeground > 0 }
                    ?.sortedByDescending { it.lastTimeUsed }
                    ?.take(20)
                    ?.map { stat ->
                        val appName = try {
                            pm.getApplicationLabel(pm.getApplicationInfo(stat.packageName, 0)).toString()
                        } catch (_: Exception) { stat.packageName }
                        RecentAppInfo(
                            packageName = stat.packageName,
                            appName = appName,
                            lastUsed = stat.lastTimeUsed,
                            totalForegroundMs = stat.totalTimeInForeground
                        )
                    } ?: emptyList()
                _recentApps.value = recent

                // --- Active foreground services via UsageEvents ---
                // Track FOREGROUND_SERVICE_START/STOP events to find currently active ones
                val eventStats = usageManager.queryEvents(
                    now - 24 * 60 * 60 * 1000L, // last 24h to catch long-running services
                    now
                )
                // Map: packageName -> latest start time (null if stopped)
                val serviceStartTimes = mutableMapOf<String, Long>()
                // FOREGROUND_SERVICE_START = 19, FOREGROUND_SERVICE_STOP = 20 (raw int values)
                // Avoid symbolic constants behind API version guards — use raw ints directly
                val FOREGROUND_SERVICE_START = 19
                val FOREGROUND_SERVICE_STOP = 20
                val event = android.app.usage.UsageEvents.Event()
                while (eventStats.hasNextEvent()) {
                    eventStats.getNextEvent(event)
                    when (event.eventType) {
                        FOREGROUND_SERVICE_START ->
                            serviceStartTimes[event.packageName] = event.timeStamp
                        FOREGROUND_SERVICE_STOP ->
                            serviceStartTimes.remove(event.packageName)
                    }
                }
                // Whatever remains in the map has an unmatched START → currently running
                var services = serviceStartTimes.map { (pkg, startTime) ->
                    val appName = try {
                        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
                    } catch (_: Exception) { pkg }
                    RunningServiceInfo(
                        packageName = pkg,
                        appName = appName,
                        startedAt = startTime
                    )
                }.sortedBy { it.appName }

                // Fallback: if no foreground service events found, show apps active in last 30 min
                if (services.isEmpty()) {
                    val thirtyMinAgo = now - 30 * 60 * 1000L
                    services = stats
                        ?.filter { it.lastTimeUsed >= thirtyMinAgo && it.totalTimeInForeground > 0 }
                        ?.sortedByDescending { it.lastTimeUsed }
                        ?.take(10)
                        ?.map { stat ->
                            val appName = try {
                                pm.getApplicationLabel(pm.getApplicationInfo(stat.packageName, 0)).toString()
                            } catch (_: Exception) { stat.packageName }
                            RunningServiceInfo(
                                packageName = stat.packageName,
                                appName = appName,
                                startedAt = stat.lastTimeUsed
                            )
                        } ?: emptyList()
                }
                _runningServices.value = services

            } catch (_: Exception) {
                _recentApps.value = emptyList()
                _runningServices.value = emptyList()
            } finally {
                _isLoadingActivity.value = false
            }
        }
    }

    fun loadNetworkInfo() {
        viewModelScope.launch(Dispatchers.IO) {
            _isLoadingNetwork.value = true
            try {
                val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
                _activeNetworkType.value = try {
                    val activeNetwork = cm.activeNetwork
                    val caps = cm.getNetworkCapabilities(activeNetwork)
                    when {
                        caps == null -> "No Connection"
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
                        else -> "Other"
                    }
                } catch (_: Exception) { "Unknown" }

                val interfaces = mutableListOf<NetworkInterfaceInfo>()
                NetworkInterface.getNetworkInterfaces()?.toList()?.forEach { iface ->
                    val addresses = iface.inetAddresses.toList()
                        .filter { !it.isLoopbackAddress }
                        .map { it.hostAddress ?: "" }
                        .filter { it.isNotBlank() }
                    val suspicious = !iface.isLoopback && iface.isUp &&
                            (iface.name.startsWith("tun") || iface.name.startsWith("ppp") ||
                                    iface.name.startsWith("rmnet"))
                    interfaces.add(
                        NetworkInterfaceInfo(
                            name = iface.name,
                            addresses = addresses,
                            isUp = iface.isUp,
                            isLoopback = iface.isLoopback,
                            isSuspicious = suspicious
                        )
                    )
                }
                _networkInterfaces.value = interfaces
            } finally {
                _isLoadingNetwork.value = false
            }
        }
    }

    fun analyzeApk(apkPath: String, fileName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            _isAnalyzingApk.value = true
            _apkResult.value = null
            try {
                val pm = context.packageManager
                val pkgInfo = pm.getPackageArchiveInfo(
                    apkPath,
                    android.content.pm.PackageManager.GET_PERMISSIONS
                )
                val allPerms = pkgInfo?.requestedPermissions?.toList() ?: emptyList()
                val dangerous = allPerms.filter { it in dangerousPermissions }
                var score = 0
                dangerous.forEach { perm ->
                    score += when (perm) {
                        "android.permission.BIND_ACCESSIBILITY_SERVICE" -> 30
                        "android.permission.SYSTEM_ALERT_WINDOW" -> 25
                        "android.permission.READ_SMS", "android.permission.SEND_SMS" -> 20
                        "android.permission.ACCESS_FINE_LOCATION" -> 15
                        "android.permission.RECORD_AUDIO", "android.permission.CAMERA" -> 15
                        "android.permission.RECEIVE_BOOT_COMPLETED" -> 10
                        else -> 10
                    }
                }
                val riskLevel = when {
                    score >= 60 -> "Dangerous"
                    score >= 30 -> "Suspicious"
                    else -> "Safe"
                }
                _apkResult.value = ApkAnalysisResult(fileName, allPerms, dangerous, score, riskLevel)
            } catch (_: Exception) {
                _apkResult.value = ApkAnalysisResult(fileName, emptyList(), emptyList(), 0, "Parse Error")
            } finally {
                _isAnalyzingApk.value = false
            }
        }
    }

    fun clearApkResult() {
        _apkResult.value = null
    }

    /** Loads per-app network usage for the last 24h using NetworkStatsManager */
    fun loadAppNetworkUsage() {
        viewModelScope.launch(Dispatchers.IO) {
            _isLoadingNetworkUsage.value = true
            try {
                val pm = context.packageManager
                val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

                val now = System.currentTimeMillis()
                val dayAgo = now - 24 * 60 * 60 * 1000L

                // Sensitive permissions that indicate data-exfiltration risk
                val sensitivePerms = listOf(
                    android.Manifest.permission.RECORD_AUDIO to "Microphone",
                    android.Manifest.permission.CAMERA to "Camera",
                    android.Manifest.permission.ACCESS_FINE_LOCATION to "Location",
                    android.Manifest.permission.READ_CONTACTS to "Contacts",
                    android.Manifest.permission.READ_SMS to "SMS"
                )

                val installedApps = pm.getInstalledApplications(android.content.pm.PackageManager.GET_META_DATA)
                val usageList = mutableListOf<AppNetworkUsage>()

                installedApps.forEach { appInfo ->
                    if (appInfo.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM != 0) return@forEach
                    try {
                        var txBytes = 0L
                        var rxBytes = 0L

                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                            // TrafficStats gives cumulative TX/RX per UID — public API, no permissions needed
                            val uid = appInfo.uid
                            val tx = TrafficStats.getUidTxBytes(uid)
                            val rx = TrafficStats.getUidRxBytes(uid)
                            if (tx != TrafficStats.UNSUPPORTED.toLong()) txBytes = tx
                            if (rx != TrafficStats.UNSUPPORTED.toLong()) rxBytes = rx
                        }

                        val total = txBytes + rxBytes
                        if (total < 1024) return@forEach // skip apps with < 1KB

                        // Check granted sensitive permissions
                        val grantedSensitive = sensitivePerms.filter { (perm, _) ->
                            pm.checkPermission(perm, appInfo.packageName) ==
                                android.content.pm.PackageManager.PERMISSION_GRANTED
                        }

                        // Flag as suspicious: sends significant data AND has sensitive permissions
                        val isSuspicious = txBytes > 500 * 1024 && grantedSensitive.isNotEmpty()
                        val reason = if (isSuspicious)
                            "Sending ${formatBytes(txBytes)} with ${grantedSensitive.map { it.second }.joinToString(", ")} access"
                        else ""

                        val appName = try {
                            pm.getApplicationLabel(appInfo).toString()
                        } catch (_: Exception) { appInfo.packageName }

                        usageList.add(AppNetworkUsage(
                            appName = appName,
                            packageName = appInfo.packageName,
                            txBytes = txBytes,
                            rxBytes = rxBytes,
                            totalBytes = total,
                            isSuspicious = isSuspicious,
                            suspiciousReason = reason
                        ))
                    } catch (_: Exception) {}
                }

                _appNetworkUsage.value = usageList.sortedByDescending { it.totalBytes }.take(20)

                // Also collect suspicious permission alerts (mic/camera/location granted to non-system apps)
                val alerts = mutableListOf<SuspiciousPermissionAlert>()
                sensitivePerms.forEach { (perm, label) ->
                    installedApps.forEach { appInfo ->
                        if (appInfo.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM != 0) return@forEach
                        val granted = pm.checkPermission(perm, appInfo.packageName) ==
                            android.content.pm.PackageManager.PERMISSION_GRANTED
                        if (granted) {
                            val appName = try { pm.getApplicationLabel(appInfo).toString() }
                                catch (_: Exception) { appInfo.packageName }
                            alerts.add(SuspiciousPermissionAlert(appName, appInfo.packageName, perm, label, true))
                        }
                    }
                }
                _suspiciousAlerts.value = alerts

            } catch (_: Exception) {
            } finally {
                _isLoadingNetworkUsage.value = false
            }
        }
    }

    /** Uses AppOpsManager to read last mic/camera access time per app */
    fun loadPrivacyAccessHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val pm = context.packageManager
                val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
                val usageManager = context.getSystemService(Context.USAGE_STATS_SERVICE)
                    as android.app.usage.UsageStatsManager
                val now = System.currentTimeMillis()
                val twoHoursAgo = now - 2 * 60 * 60 * 1000L

                val opsToCheck = listOf(
                    AppOpsManager.OPSTR_RECORD_AUDIO to ("Microphone" to "🎤"),
                    AppOpsManager.OPSTR_CAMERA to ("Camera" to "📷")
                )

                // Only look at apps active in last 2 hours
                val usageStats = usageManager.queryUsageStats(
                    android.app.usage.UsageStatsManager.INTERVAL_DAILY,
                    twoHoursAgo, now
                )?.filter { it.lastTimeUsed >= twoHoursAgo }
                    ?.associateBy { it.packageName } ?: emptyMap()

                val installedApps = pm.getInstalledApplications(
                    android.content.pm.PackageManager.GET_META_DATA
                )

                // Group: packageName -> list of (label, emoji) for sensors with MODE_ALLOWED
                val appSensorMap = mutableMapOf<String, MutableList<Pair<String, String>>>()

                installedApps.forEach { appInfo ->
                    if (appInfo.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM != 0) return@forEach
                    if (appInfo.packageName == context.packageName) return@forEach
                    // Only process apps that were actually active in last 2 hours
                    val stat = usageStats[appInfo.packageName] ?: return@forEach

                    opsToCheck.forEach { (op, meta) ->
                        val (label, emoji) = meta
                        try {
                            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                appOps.unsafeCheckOpNoThrow(op, appInfo.uid, appInfo.packageName)
                            } else {
                                @Suppress("DEPRECATION")
                                appOps.checkOpNoThrow(op, appInfo.uid, appInfo.packageName)
                            }
                            if (mode == AppOpsManager.MODE_ALLOWED) {
                                appSensorMap.getOrPut(appInfo.packageName) { mutableListOf() }
                                    .add(label to emoji)
                            }
                        } catch (_: Exception) {}
                    }
                }

                // Build one PrivacyAccessEvent per app (using first sensor's emoji, combined label)
                val events = appSensorMap.mapNotNull { (pkg, sensors) ->
                    val stat = usageStats[pkg] ?: return@mapNotNull null
                    val appName = try {
                        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
                    } catch (_: Exception) { pkg }

                    val combinedLabel = sensors.joinToString(" & ") { it.first }
                    val combinedEmoji = sensors.joinToString(" ") { it.second }
                    val wasBackground = stat.totalTimeInForeground < 30_000L

                    PrivacyAccessEvent(
                        appName = appName,
                        packageName = pkg,
                        accessType = combinedLabel,
                        lastAccessTime = stat.lastTimeUsed,
                        wasInBackground = wasBackground,
                        emoji = combinedEmoji
                    )
                }.sortedByDescending { it.lastAccessTime }

                _privacyAccessEvents.value = events

            } catch (_: Exception) {}
        }
    }

    /** Fetches device public IP via ipify */
    fun fetchPublicIp() {        viewModelScope.launch(Dispatchers.IO) {
            try {
                val ip = URL("https://api.ipify.org").readText().trim()
                _devicePublicIp.value = ip
            } catch (_: Exception) {
                _devicePublicIp.value = "Unavailable"
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun getSubscriberId(): String? = try {
        val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as android.telephony.TelephonyManager
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) tm.subscriberId else null
    } catch (_: Exception) { null }

    private fun formatBytes(bytes: Long): String = when {
        bytes < 1024 -> "${bytes}B"
        bytes < 1024 * 1024 -> "${"%.1f".format(bytes / 1024.0)}KB"
        else -> "${"%.1f".format(bytes / (1024.0 * 1024))}MB"
    }
}
