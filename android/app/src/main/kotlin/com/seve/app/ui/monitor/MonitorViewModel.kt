package com.seve.app.ui.monitor

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.NetworkInterface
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
    val pid: String,
    val name: String,
    val cpuUsage: String,
    val isHighActivity: Boolean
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

    fun loadCpuProcesses() {
        viewModelScope.launch(Dispatchers.IO) {
            _isLoadingCpu.value = true
            try {
                val processes = mutableListOf<CpuProcessInfo>()
                val procDir = File("/proc")
                if (procDir.exists()) {
                    procDir.listFiles()?.filter { it.isDirectory && it.name.all { c -> c.isDigit() } }
                        ?.take(50)
                        ?.forEach { pidDir ->
                            try {
                                val cmdlineFile = File(pidDir, "cmdline")
                                val name = if (cmdlineFile.exists()) {
                                    cmdlineFile.readText().replace('\u0000', ' ').trim().take(40)
                                        .ifBlank { "unknown" }
                                } else "unknown"
                                val statFile = File(pidDir, "stat")
                                var cpuUsage = "0"
                                if (statFile.exists()) {
                                    val parts = statFile.readText().split(" ")
                                    if (parts.size > 14) {
                                        val utime = parts[13].toLongOrNull() ?: 0L
                                        val stime = parts[14].toLongOrNull() ?: 0L
                                        cpuUsage = "${(utime + stime) / 100}"
                                    }
                                }
                                val isHigh = (cpuUsage.toLongOrNull() ?: 0L) > 500L
                                processes.add(CpuProcessInfo(pidDir.name, name, cpuUsage, isHigh))
                            } catch (_: Exception) {}
                        }
                }
                _cpuProcesses.value = processes.sortedByDescending { it.cpuUsage.toLongOrNull() ?: 0L }
            } finally {
                _isLoadingCpu.value = false
            }
        }
    }

    fun loadNetworkInfo() {
        viewModelScope.launch(Dispatchers.IO) {
            _isLoadingNetwork.value = true
            try {
                val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
                val activeNetwork = cm.activeNetwork
                val caps = cm.getNetworkCapabilities(activeNetwork)
                _activeNetworkType.value = when {
                    caps == null -> "No Connection"
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
                    else -> "Other"
                }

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
}
