package com.seve.app.data.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "erase_logs")
data class EraseLogEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val filePath: String,
    val fileName: String,
    val fileSize: Long,
    val fileType: String,
    val hashBefore: String,
    val eraseMethod: String,
    val passCount: Int,
    val timestamp: Long = System.currentTimeMillis(),
    val status: String, // SUCCESS, FAILED
    val errorMessage: String? = null
)
