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
    val appSize: Long,
    val isSystemApp: Boolean,
    val isEnabled: Boolean
) {
    fun getSizeFormatted(): String {
        return when {
            appSize < 1024 -> "$appSize B"
            appSize < 1024 * 1024 -> "${appSize / 1024} KB"
            appSize < 1024 * 1024 * 1024 -> "${appSize / (1024 * 1024)} MB"
            else -> "${appSize / (1024 * 1024 * 1024)} GB"
        }
    }
    
    fun getInstallDateFormatted(): String {
        val date = java.util.Date(installDate)
        val format = java.text.SimpleDateFormat("MMM dd, yyyy", java.util.Locale.getDefault())
        return format.format(date)
    }
}
