package com.seve.app.data.model

import android.graphics.drawable.Drawable

data class AppInfo(
    val appName: String,
    val packageName: String,
    val icon: Drawable?,
    val versionName: String,
    val versionCode: Long,
    val installDate: Long,
    val updateDate: Long,
    val appSize: Long,           // APK bytes (from sourceDir)
    val dataBytes: Long = 0L,    // User data bytes
    val cacheBytes: Long = 0L,   // Cache bytes
    val isSystemApp: Boolean,
    val isEnabled: Boolean
) {
    val totalStorageBytes: Long get() = appSize + dataBytes + cacheBytes

    fun getSizeFormatted(): String = formatBytes(appSize)
    fun getDataFormatted(): String = formatBytes(dataBytes)
    fun getCacheFormatted(): String = formatBytes(cacheBytes)
    fun getTotalStorageFormatted(): String = formatBytes(totalStorageBytes)

    fun formatBytes(bytes: Long): String = when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "${bytes / 1024} KB"
        bytes < 1024 * 1024 * 1024 -> "${bytes / (1024 * 1024)} MB"
        else -> "${bytes / (1024 * 1024 * 1024)} GB"
    }

    fun getInstallDateFormatted(): String {
        val date = java.util.Date(installDate)
        val format = java.text.SimpleDateFormat("MMM dd, yyyy", java.util.Locale.getDefault())
        return format.format(date)
    }
}
