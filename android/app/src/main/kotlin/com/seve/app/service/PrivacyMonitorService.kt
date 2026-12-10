package com.seve.app.service

import android.app.AppOpsManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.seve.app.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Collections

class PrivacyMonitorService : Service() {

    private val serviceScope = CoroutineScope(Dispatchers.IO)
    private var pollingJob: Job? = null

    // Thread-safe sets — accessed from IO coroutine
    private val currentlyActive = Collections.synchronizedSet(mutableSetOf<String>())
    private val notifiedSessions = Collections.synchronizedSet(mutableSetOf<String>())
    @Volatile private var isFirstScan = true

    private val opsToCheck = listOf(
        AppOpsManager.OPSTR_RECORD_AUDIO to ("Microphone" to "🎤"),
        AppOpsManager.OPSTR_CAMERA to ("Camera" to "📷")
    )

    companion object {
        const val FOREGROUND_NOTIF_ID = 9001
        const val ALERT_CHANNEL_ID = "seve_privacy_alerts"
        const val MONITOR_CHANNEL_ID = "seve_monitor_service"

        fun start(context: Context) {
            val intent = Intent(context, PrivacyMonitorService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, PrivacyMonitorService::class.java))
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
        try {
            startForeground(FOREGROUND_NOTIF_ID, buildServiceNotification())
        } catch (_: Exception) {}
        startPolling()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY // restart if killed
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        pollingJob?.cancel()
        serviceScope.cancel() // cancel entire scope to prevent memory leak
        super.onDestroy()
    }

    private fun startPolling() {
        pollingJob = serviceScope.launch {
            while (isActive) {
                checkPrivacyAccess()
                delay(5_000L) // poll every 5 seconds
            }
        }
    }

    private fun checkPrivacyAccess() {
        val pm = packageManager
        val appOps = getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val installedApps = pm.getInstalledApplications(PackageManager.GET_META_DATA)

        // Map: packageName -> list of active (label, emoji) pairs
        val appActiveSensors = mutableMapOf<String, MutableList<Pair<String, String>>>()

        installedApps.forEach { appInfo ->
            if (appInfo.flags and ApplicationInfo.FLAG_SYSTEM != 0) return@forEach
            if (appInfo.packageName == packageName) return@forEach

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
                        appActiveSensors.getOrPut(appInfo.packageName) { mutableListOf() }
                            .add(label to emoji)
                    }
                } catch (_: Exception) {}
            }
        }

        val newlyActive = appActiveSensors.keys.toMutableSet()

        // First scan — just build baseline, no notifications
        if (isFirstScan) {
            isFirstScan = false
            currentlyActive.clear()
            currentlyActive.addAll(newlyActive)
            // Pre-populate notifiedSessions so existing active apps don't trigger on next poll
            appActiveSensors.forEach { (pkg, sensors) ->
                val sessionKey = "$pkg:${sensors.map { it.first }.sorted().joinToString(",")}"
                notifiedSessions.add(sessionKey)
            }
            return
        }

        // Fire grouped notification per app for newly detected accesses
        appActiveSensors.forEach { (pkg, sensors) ->
            val sessionKey = "$pkg:${sensors.map { it.first }.sorted().joinToString(",")}"
            if (!currentlyActive.contains(pkg) && !notifiedSessions.contains(sessionKey)) {
                notifiedSessions.add(sessionKey)
                val appName = try {
                    pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
                } catch (_: Exception) { pkg }
                sendGroupedAlert(appName, pkg, sensors)
            }
        }

        // Clear sessions for apps that stopped — allow re-alert next time they start
        val stopped = currentlyActive - newlyActive
        stopped.forEach { pkg ->
            notifiedSessions.removeAll { it.startsWith("$pkg:") }
        }
        currentlyActive.clear()
        currentlyActive.addAll(newlyActive)
    }

    private fun sendGroupedAlert(appName: String, pkg: String, sensors: List<Pair<String, String>>) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val tapIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this, pkg.hashCode(), tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val emojis = sensors.joinToString(" ") { it.second }
        val labels = sensors.joinToString(" & ") { it.first }
        val title = "$emojis $appName is accessing $labels"
        val body = "$appName is currently using $labels in the background. Tap to review in SEVE."

        val notification = NotificationCompat.Builder(this, ALERT_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        nm.notify(pkg.hashCode(), notification)
    }

    private fun buildServiceNotification() = NotificationCompat.Builder(this, MONITOR_CHANNEL_ID)
        .setSmallIcon(android.R.drawable.ic_lock_lock)
        .setContentTitle("SEVE Privacy Monitor")
        .setContentText("Monitoring mic & camera access in real-time")
        .setPriority(NotificationCompat.PRIORITY_LOW)
        .setOngoing(true)
        .build()

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            // Alert channel — high importance for privacy alerts
            nm.createNotificationChannel(
                NotificationChannel(
                    ALERT_CHANNEL_ID,
                    "Privacy Alerts",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Alerts when apps access mic or camera"
                    enableVibration(true)
                }
            )

            // Service channel — low importance for persistent notification
            nm.createNotificationChannel(
                NotificationChannel(
                    MONITOR_CHANNEL_ID,
                    "Privacy Monitor",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "SEVE background monitoring service"
                }
            )
        }
    }
}
