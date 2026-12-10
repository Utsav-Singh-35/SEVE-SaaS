package com.seve.app.data.repository

import com.seve.app.data.database.EraseLogDao
import com.seve.app.data.database.EraseLogEntity
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class EraseRepository @Inject constructor(
    private val eraseLogDao: EraseLogDao
) {
    fun getAllLogs(): Flow<List<EraseLogEntity>> = eraseLogDao.getAllLogs()
    
    suspend fun insertLog(log: EraseLogEntity): Long = eraseLogDao.insertLog(log)
    
    suspend fun logErasure(
        filePath: String,
        fileName: String,
        fileSize: Long,
        method: String,
        verified: Boolean
    ): Long {
        val log = EraseLogEntity(
            filePath = filePath,
            fileName = fileName,
            fileSize = fileSize,
            fileType = fileName.substringAfterLast('.', "unknown"),
            hashBefore = "",
            eraseMethod = method,
            passCount = when {
                method.contains("3") -> 3
                method.contains("7") -> 7
                method.contains("35") -> 35
                else -> 3
            },
            timestamp = System.currentTimeMillis(),
            status = if (verified) "SUCCESS" else "FAILED",
            errorMessage = if (!verified) "Verification failed" else null
        )
        return insertLog(log)
    }
    
    suspend fun getTotalCount(): Int = eraseLogDao.getTotalCount()
    
    suspend fun getSuccessCount(): Int = eraseLogDao.getSuccessCount()
    
    suspend fun getTotalSizeErased(): Long = eraseLogDao.getTotalSizeErased() ?: 0L
    
    suspend fun clearAll() = eraseLogDao.clearAll()
}
