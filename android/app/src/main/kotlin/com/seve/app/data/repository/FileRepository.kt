package com.seve.app.data.repository

import com.seve.app.data.model.MediaFile
import com.seve.app.domain.scanner.MediaScanner
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FileRepository @Inject constructor(
    private val mediaScanner: MediaScanner
) {
    fun scanMedia(): Flow<Result<List<MediaFile>>> = flow {
        val allMedia = mediaScanner.scanAllMedia()
        val trashedMedia = mediaScanner.scanTrashedMedia()
        
        // Combine regular and trashed media
        if (allMedia.isSuccess && trashedMedia.isSuccess) {
            val combined = allMedia.getOrNull().orEmpty() + trashedMedia.getOrNull().orEmpty()
            emit(Result.success(combined))
        } else {
            emit(allMedia)
        }
    }
    
    fun scanTrashedOnly(): Flow<Result<List<MediaFile>>> = flow {
        emit(mediaScanner.scanTrashedMedia())
    }
}
