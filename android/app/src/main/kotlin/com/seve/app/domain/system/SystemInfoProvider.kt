package com.seve.app.domain.system

import android.app.ActivityManager
import android.content.Context
import android.os.Environment
import android.os.StatFs
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SystemInfoProvider @Inject constructor(
    @ApplicationContext private val context: Context
) {
    
    data class StorageInfo(
        val totalBytes: Long,
        val availableBytes: Long,
        val usedBytes: Long
    ) {
        val totalFormatted: String
            get() = formatBytes(totalBytes)
        
        val availableFormatted: String
            get() = formatBytes(availableBytes)
        
        val usedFormatted: String
            get() = formatBytes(usedBytes)
        
        val usedPercentage: Float
            get() = if (totalBytes > 0) (usedBytes.toFloat() / totalBytes.toFloat()) * 100f else 0f
    }
    
    data class MemoryInfo(
        val totalBytes: Long,
        val availableBytes: Long,
        val usedBytes: Long
    ) {
        val totalFormatted: String
            get() = formatBytes(totalBytes)
        
        val availableFormatted: String
            get() = formatBytes(availableBytes)
        
        val usedFormatted: String
            get() = formatBytes(usedBytes)
        
        val usedPercentage: Float
            get() = if (totalBytes > 0) (usedBytes.toFloat() / totalBytes.toFloat()) * 100f else 0f
    }
    
    fun getStorageInfo(): StorageInfo {
        val stat = StatFs(Environment.getDataDirectory().path)
        val totalBytes = stat.blockSizeLong * stat.blockCountLong
        val availableBytes = stat.blockSizeLong * stat.availableBlocksLong
        val usedBytes = totalBytes - availableBytes
        
        return StorageInfo(
            totalBytes = totalBytes,
            availableBytes = availableBytes,
            usedBytes = usedBytes
        )
    }
    
    fun getMemoryInfo(): MemoryInfo {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memInfo)
        
        val totalBytes = memInfo.totalMem
        val availableBytes = memInfo.availMem
        val usedBytes = totalBytes - availableBytes
        
        return MemoryInfo(
            totalBytes = totalBytes,
            availableBytes = availableBytes,
            usedBytes = usedBytes
        )
    }
    
    companion object {
        fun formatBytes(bytes: Long): String {
            return when {
                bytes < 1024 -> "$bytes B"
                bytes < 1024 * 1024 -> String.format("%.1f KB", bytes / 1024.0)
                bytes < 1024 * 1024 * 1024 -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
                else -> String.format("%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
            }
        }
    }
}
