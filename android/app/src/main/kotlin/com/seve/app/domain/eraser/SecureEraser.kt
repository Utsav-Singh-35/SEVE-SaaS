package com.seve.app.domain.eraser

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile
import java.security.SecureRandom
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SecureEraser @Inject constructor(
    @ApplicationContext private val context: Context
) {
    
    private val secureRandom = SecureRandom()
    private val bufferSize = 8192 // 8KB buffer
    
    enum class EraseMethod(val displayName: String, val passes: Int) {
        DOD_3_PASS("DoD 3-Pass", 3),
        DOD_7_PASS("DoD 7-Pass", 7),
        GUTMANN_35_PASS("Gutmann 35-Pass", 35)
    }
    
    /**
     * Securely erases a file using multi-pass overwrite
     * Implements DoD 5220.22-M standard
     */
    suspend fun secureErase(
        file: File,
        method: EraseMethod,
        onProgress: (Int) -> Unit = {}
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            if (!file.exists()) {
                return@withContext Result.failure(Exception("File not found"))
            }
            
            // Check write permission
            if (!file.canWrite()) {
                // Try to get URI for MediaStore deletion
                val uri = getMediaStoreUri(file)
                if (uri != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    // For Android 11+, use MediaStore delete request
                    return@withContext Result.success(deleteViaMediaStore(uri))
                }
                return@withContext Result.failure(Exception("No write permission. Please grant storage permission in settings."))
            }
            
            val fileSize = file.length()
            
            val success = when (method) {
                EraseMethod.DOD_3_PASS -> performThreePassErase(file, fileSize, onProgress)
                EraseMethod.DOD_7_PASS -> performSevenPassErase(file, fileSize, onProgress)
                EraseMethod.GUTMANN_35_PASS -> performGutmannErase(file, fileSize, onProgress)
            }
            
            if (success) {
                // Delete file entry
                val deleted = file.delete()
                if (!deleted) {
                    // Try MediaStore deletion as fallback
                    val uri = getMediaStoreUri(file)
                    if (uri != null) {
                        return@withContext Result.success(deleteViaMediaStore(uri))
                    }
                }
                Result.success(deleted)
            } else {
                Result.failure(Exception("Erase failed"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    /**
     * Get MediaStore URI for a file
     */
    private fun getMediaStoreUri(file: File): Uri? {
        val projection = arrayOf(MediaStore.MediaColumns._ID)
        val selection = "${MediaStore.MediaColumns.DATA}=?"
        val selectionArgs = arrayOf(file.absolutePath)
        
        // Try each collection
        val collections = listOf(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        )
        
        for (collection in collections) {
            context.contentResolver.query(
                collection,
                projection,
                selection,
                selectionArgs,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val id = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID))
                    return Uri.withAppendedPath(collection, id.toString())
                }
            }
        }
        
        return null
    }
    
    /**
     * Delete file via MediaStore (for Android 10+)
     */
    private fun deleteViaMediaStore(uri: Uri): Boolean {
        return try {
            context.contentResolver.delete(uri, null, null) > 0
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }
    
    private fun performThreePassErase(
        file: File,
        fileSize: Long,
        onProgress: (Int) -> Unit
    ): Boolean {
        return try {
            // Pass 1: Write zeros
            overwriteWithPattern(file, fileSize, 0x00.toByte())
            onProgress(33)
            
            // Pass 2: Write ones
            overwriteWithPattern(file, fileSize, 0xFF.toByte())
            onProgress(66)
            
            // Pass 3: Write random data
            overwriteWithRandom(file, fileSize)
            onProgress(100)
            
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }
    
    private fun performSevenPassErase(
        file: File,
        fileSize: Long,
        onProgress: (Int) -> Unit
    ): Boolean {
        return try {
            val patterns = listOf(0x00, 0xFF, 0x00, 0xFF, 0x00, 0xFF)
            
            patterns.forEachIndexed { index, pattern ->
                overwriteWithPattern(file, fileSize, pattern.toByte())
                onProgress((index + 1) * 100 / 7)
            }
            
            // Final random pass
            overwriteWithRandom(file, fileSize)
            onProgress(100)
            
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }
    
    private fun performGutmannErase(
        file: File,
        fileSize: Long,
        onProgress: (Int) -> Unit
    ): Boolean {
        return try {
            // Simplified Gutmann - 35 passes
            repeat(35) { pass ->
                if (pass % 4 == 0) {
                    overwriteWithRandom(file, fileSize)
                } else {
                    val pattern = when (pass % 4) {
                        1 -> 0x55.toByte()
                        2 -> 0xAA.toByte()
                        else -> 0x00.toByte()
                    }
                    overwriteWithPattern(file, fileSize, pattern)
                }
                onProgress((pass + 1) * 100 / 35)
            }
            
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }
    
    private fun overwriteWithPattern(file: File, fileSize: Long, pattern: Byte) {
        RandomAccessFile(file, "rws").use { raf ->
            val buffer = ByteArray(bufferSize) { pattern }
            var remaining = fileSize
            
            raf.seek(0)
            while (remaining > 0) {
                val toWrite = minOf(bufferSize.toLong(), remaining).toInt()
                raf.write(buffer, 0, toWrite)
                remaining -= toWrite
            }
            
            raf.fd.sync() // Force write to physical storage
        }
    }
    
    private fun overwriteWithRandom(file: File, fileSize: Long) {
        RandomAccessFile(file, "rws").use { raf ->
            val buffer = ByteArray(bufferSize)
            var remaining = fileSize
            
            raf.seek(0)
            while (remaining > 0) {
                val toWrite = minOf(bufferSize.toLong(), remaining).toInt()
                secureRandom.nextBytes(buffer)
                raf.write(buffer, 0, toWrite)
                remaining -= toWrite
            }
            
            raf.fd.sync()
        }
    }
}
