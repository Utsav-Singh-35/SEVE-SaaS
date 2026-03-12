package com.seve.app.domain.eraser

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class VerificationEngine @Inject constructor() {
    
    suspend fun calculateSHA256(file: File): Result<String> = withContext(Dispatchers.IO) {
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            
            FileInputStream(file).use { fis ->
                val buffer = ByteArray(8192)
                var bytesRead: Int
                
                while (fis.read(buffer).also { bytesRead = it } != -1) {
                    digest.update(buffer, 0, bytesRead)
                }
            }
            
            val hashBytes = digest.digest()
            val hexString = hashBytes.joinToString("") { "%02x".format(it) }
            
            Result.success(hexString)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    suspend fun verifyErasure(filePath: String): Boolean = withContext(Dispatchers.IO) {
        val file = File(filePath)
        
        // Verify file no longer exists
        if (file.exists()) {
            return@withContext false
        }
        
        // Try to read the file
        try {
            file.readBytes()
            false // File still readable
        } catch (e: Exception) {
            true // File cannot be read (successfully erased)
        }
    }
}
