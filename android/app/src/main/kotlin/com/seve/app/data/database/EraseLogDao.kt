package com.seve.app.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface EraseLogDao {
    @Query("SELECT * FROM erase_logs ORDER BY timestamp DESC")
    fun getAllLogs(): Flow<List<EraseLogEntity>>
    
    @Query("SELECT * FROM erase_logs WHERE id = :id")
    suspend fun getLogById(id: Long): EraseLogEntity?
    
    @Insert
    suspend fun insertLog(log: EraseLogEntity): Long
    
    @Query("SELECT COUNT(*) FROM erase_logs")
    suspend fun getTotalCount(): Int
    
    @Query("SELECT COUNT(*) FROM erase_logs WHERE status = 'SUCCESS'")
    suspend fun getSuccessCount(): Int
    
    @Query("SELECT SUM(fileSize) FROM erase_logs WHERE status = 'SUCCESS'")
    suspend fun getTotalSizeErased(): Long?
    
    @Query("DELETE FROM erase_logs")
    suspend fun clearAll()
}
