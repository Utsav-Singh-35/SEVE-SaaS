package com.seve.app.domain.scanner

import android.content.Context
import android.provider.MediaStore
import com.seve.app.data.model.MediaFile
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MediaScanner @Inject constructor(
    @ApplicationContext private val context: Context
) {
    
    suspend fun scanAllMedia(): Result<List<MediaFile>> = withContext(Dispatchers.IO) {
        try {
            val mediaFiles = mutableListOf<MediaFile>()
            
            // First, get files from MediaStore (fast)
            mediaFiles.addAll(scanImages())
            mediaFiles.addAll(scanVideos())
            mediaFiles.addAll(scanAudio())
            mediaFiles.addAll(scanDocuments())
            
            // Then, scan file system for hidden files (slower but comprehensive)
            mediaFiles.addAll(scanHiddenMedia())
            
            // Remove duplicates based on path
            val uniqueFiles = mediaFiles.distinctBy { it.path }
            
            Result.success(uniqueFiles)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    suspend fun scanTrashedMedia(): Result<List<MediaFile>> = withContext(Dispatchers.IO) {
        try {
            val trashedFiles = mutableListOf<MediaFile>()
            
            // Only works on Android 11+ (API 30)
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                trashedFiles.addAll(scanTrashedImages())
                trashedFiles.addAll(scanTrashedVideos())
                trashedFiles.addAll(scanTrashedAudio())
            }
            
            Result.success(trashedFiles)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    private fun scanTrashedImages(): List<MediaFile> {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.R) {
            return emptyList()
        }
        
        val images = mutableListOf<MediaFile>()
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATA,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.MIME_TYPE,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.DATE_EXPIRES
        )
        
        val selection = "${MediaStore.Images.Media.IS_TRASHED} = 1"
        
        // Create bundle to query only trashed files
        val bundle = android.os.Bundle().apply {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_ONLY)
            }
        }
        
        try {
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                bundle,
                null
            )?.use { cursor ->
                val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                val pathColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATA)
                val sizeColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
                val mimeColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.MIME_TYPE)
                val dateColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
                val expiresColumn = cursor.getColumnIndex(MediaStore.Images.Media.DATE_EXPIRES)
                
                while (cursor.moveToNext()) {
                    val path = cursor.getString(pathColumn)
                    val size = cursor.getLong(sizeColumn)
                    if (path.isNotEmpty() && size > 0) {
                        images.add(
                            MediaFile(
                                id = cursor.getLong(idColumn),
                                name = cursor.getString(nameColumn),
                                path = path,
                                size = size,
                                mimeType = cursor.getString(mimeColumn) ?: "image/*",
                                dateAdded = cursor.getLong(dateColumn),
                                type = MediaFile.Type.IMAGE,
                                isTrashed = true,
                                dateExpires = if (expiresColumn >= 0) cursor.getLong(expiresColumn) else 0
                            )
                        )
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        
        return images
    }
    
    private fun scanTrashedVideos(): List<MediaFile> {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.R) {
            return emptyList()
        }
        
        val videos = mutableListOf<MediaFile>()
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DATA,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.MIME_TYPE,
            MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.DATE_EXPIRES
        )
        
        val selection = "${MediaStore.Video.Media.IS_TRASHED} = 1"
        
        // Create bundle to query only trashed files
        val bundle = android.os.Bundle().apply {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_ONLY)
            }
        }
        
        try {
            context.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection,
                bundle,
                null
            )?.use { cursor ->
                val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameColumn = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val pathColumn = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATA)
                val sizeColumn = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val mimeColumn = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)
                val dateColumn = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
                val expiresColumn = cursor.getColumnIndex(MediaStore.Video.Media.DATE_EXPIRES)
                
                while (cursor.moveToNext()) {
                    val path = cursor.getString(pathColumn)
                    val size = cursor.getLong(sizeColumn)
                    if (path.isNotEmpty() && size > 0) {
                        videos.add(
                            MediaFile(
                                id = cursor.getLong(idColumn),
                                name = cursor.getString(nameColumn),
                                path = path,
                                size = size,
                                mimeType = cursor.getString(mimeColumn) ?: "video/*",
                                dateAdded = cursor.getLong(dateColumn),
                                type = MediaFile.Type.VIDEO,
                                isTrashed = true,
                                dateExpires = if (expiresColumn >= 0) cursor.getLong(expiresColumn) else 0
                            )
                        )
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        
        return videos
    }
    
    private fun scanTrashedAudio(): List<MediaFile> {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.R) {
            return emptyList()
        }
        
        val audioFiles = mutableListOf<MediaFile>()
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.DATE_EXPIRES
        )
        
        val selection = "${MediaStore.Audio.Media.IS_TRASHED} = 1"
        
        // Create bundle to query only trashed files
        val bundle = android.os.Bundle().apply {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_ONLY)
            }
        }
        
        try {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                bundle,
                null
            )?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val nameColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
            val pathColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
            val sizeColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
            val mimeColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
            val dateColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
            val expiresColumn = cursor.getColumnIndex(MediaStore.Audio.Media.DATE_EXPIRES)
            
                while (cursor.moveToNext()) {
                    val path = cursor.getString(pathColumn)
                    val size = cursor.getLong(sizeColumn)
                    if (path.isNotEmpty() && size > 0) {
                        audioFiles.add(
                            MediaFile(
                                id = cursor.getLong(idColumn),
                                name = cursor.getString(nameColumn),
                                path = path,
                                size = size,
                                mimeType = cursor.getString(mimeColumn) ?: "audio/*",
                                dateAdded = cursor.getLong(dateColumn),
                                type = MediaFile.Type.AUDIO,
                                isTrashed = true,
                                dateExpires = if (expiresColumn >= 0) cursor.getLong(expiresColumn) else 0
                            )
                        )
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        
        return audioFiles
    }
    
    private fun scanHiddenMedia(): List<MediaFile> {
        val hiddenFiles = mutableListOf<MediaFile>()
        
        // Common storage locations
        val storagePaths = listOf(
            android.os.Environment.getExternalStorageDirectory(),
            context.getExternalFilesDir(null)?.parentFile?.parentFile?.parentFile
        ).filterNotNull()
        
        // Image extensions
        val imageExtensions = setOf("jpg", "jpeg", "png", "gif", "bmp", "webp", "heic", "heif")
        // Video extensions
        val videoExtensions = setOf("mp4", "avi", "mkv", "mov", "wmv", "flv", "3gp", "webm", "m4v")
        
        storagePaths.forEach { rootPath ->
            scanDirectoryRecursively(rootPath, imageExtensions, videoExtensions, hiddenFiles)
        }
        
        return hiddenFiles
    }
    
    private fun scanDirectoryRecursively(
        directory: File,
        imageExtensions: Set<String>,
        videoExtensions: Set<String>,
        results: MutableList<MediaFile>,
        depth: Int = 0
    ) {
        // Limit recursion depth to prevent infinite loops
        if (depth > 10) return
        
        try {
            val files = directory.listFiles() ?: return
            
            for (file in files) {
                try {
                    if (file.isDirectory) {
                        // Scan subdirectories including hidden ones
                        scanDirectoryRecursively(file, imageExtensions, videoExtensions, results, depth + 1)
                    } else if (file.isFile && file.length() > 0) {
                        val extension = file.extension.lowercase()
                        val isImage = extension in imageExtensions
                        val isVideo = extension in videoExtensions
                        
                        if (isImage || isVideo) {
                            // Only add if it's a hidden file (in hidden folder or starts with .)
                            val isHidden = file.name.startsWith(".") || 
                                          file.absolutePath.contains("/.")
                            
                            if (isHidden) {
                                results.add(
                                    MediaFile(
                                        id = file.absolutePath.hashCode().toLong(),
                                        name = file.name,
                                        path = file.absolutePath,
                                        size = file.length(),
                                        mimeType = if (isImage) "image/$extension" else "video/$extension",
                                        dateAdded = file.lastModified() / 1000,
                                        type = if (isImage) MediaFile.Type.IMAGE else MediaFile.Type.VIDEO
                                    )
                                )
                            }
                        }
                    }
                } catch (e: Exception) {
                    // Skip files that cause errors (permission denied, etc.)
                    continue
                }
            }
        } catch (e: Exception) {
            // Skip directories that cause errors
        }
    }
    
    private fun scanImages(): List<MediaFile> {
        val images = mutableListOf<MediaFile>()
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATA,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.MIME_TYPE,
            MediaStore.Images.Media.DATE_ADDED
        )
        
        context.contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            projection,
            null,
            null,
            "${MediaStore.Images.Media.DATE_ADDED} DESC"
        )?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val nameColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
            val pathColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATA)
            val sizeColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
            val mimeColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.MIME_TYPE)
            val dateColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
            
            while (cursor.moveToNext()) {
                val path = cursor.getString(pathColumn)
                val size = cursor.getLong(sizeColumn)
                // Only add files with valid path and size > 0
                if (path.isNotEmpty() && size > 0) {
                    images.add(
                        MediaFile(
                            id = cursor.getLong(idColumn),
                            name = cursor.getString(nameColumn),
                            path = path,
                            size = size,
                            mimeType = cursor.getString(mimeColumn) ?: "image/*",
                            dateAdded = cursor.getLong(dateColumn),
                            type = MediaFile.Type.IMAGE
                        )
                    )
                }
            }
        }
        
        return images
    }
    
    private fun scanVideos(): List<MediaFile> {
        val videos = mutableListOf<MediaFile>()
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DATA,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.MIME_TYPE,
            MediaStore.Video.Media.DATE_ADDED
        )
        
        context.contentResolver.query(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            projection,
            null,
            null,
            "${MediaStore.Video.Media.DATE_ADDED} DESC"
        )?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
            val nameColumn = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
            val pathColumn = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATA)
            val sizeColumn = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
            val mimeColumn = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)
            val dateColumn = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
            
            while (cursor.moveToNext()) {
                val path = cursor.getString(pathColumn)
                val size = cursor.getLong(sizeColumn)
                // Only add files with valid path and size > 0
                if (path.isNotEmpty() && size > 0) {
                    videos.add(
                        MediaFile(
                            id = cursor.getLong(idColumn),
                            name = cursor.getString(nameColumn),
                            path = path,
                            size = size,
                            mimeType = cursor.getString(mimeColumn) ?: "video/*",
                            dateAdded = cursor.getLong(dateColumn),
                            type = MediaFile.Type.VIDEO
                        )
                    )
                }
            }
        }
        
        return videos
    }
    
    private fun scanAudio(): List<MediaFile> {
        val audioFiles = mutableListOf<MediaFile>()
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.DATE_ADDED
        )
        
        context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            projection,
            null,  // Remove IS_MUSIC filter to include all audio files
            null,
            "${MediaStore.Audio.Media.DATE_ADDED} DESC"
        )?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val nameColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
            val pathColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
            val sizeColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
            val mimeColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
            val dateColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
            
            while (cursor.moveToNext()) {
                val path = cursor.getString(pathColumn)
                val size = cursor.getLong(sizeColumn)
                // Only add files with valid path and size > 0
                if (path.isNotEmpty() && size > 0) {
                    audioFiles.add(
                        MediaFile(
                            id = cursor.getLong(idColumn),
                            name = cursor.getString(nameColumn),
                            path = path,
                            size = size,
                            mimeType = cursor.getString(mimeColumn) ?: "audio/*",
                            dateAdded = cursor.getLong(dateColumn),
                            type = MediaFile.Type.AUDIO
                        )
                    )
                }
            }
        }
        
        return audioFiles
    }
    
    private fun scanDocuments(): List<MediaFile> {
        val documents = mutableListOf<MediaFile>()
        
        // Scan Downloads folder for documents
        val projection = arrayOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.DISPLAY_NAME,
            MediaStore.Files.FileColumns.DATA,
            MediaStore.Files.FileColumns.SIZE,
            MediaStore.Files.FileColumns.MIME_TYPE,
            MediaStore.Files.FileColumns.DATE_ADDED
        )
        
        // Document MIME types to scan
        val documentMimeTypes = listOf(
            "application/pdf",
            "application/msword",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/vnd.ms-excel",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "application/vnd.ms-powerpoint",
            "application/vnd.openxmlformats-officedocument.presentationml.presentation",
            "text/plain"
        )
        
        // Build selection for document types
        val selection = documentMimeTypes.joinToString(" OR ") { 
            "${MediaStore.Files.FileColumns.MIME_TYPE} = ?" 
        }
        val selectionArgs = documentMimeTypes.toTypedArray()
        
        context.contentResolver.query(
            MediaStore.Files.getContentUri("external"),
            projection,
            selection,
            selectionArgs,
            "${MediaStore.Files.FileColumns.DATE_ADDED} DESC"
        )?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
            val nameColumn = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DISPLAY_NAME)
            val pathColumn = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATA)
            val sizeColumn = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.SIZE)
            val mimeColumn = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.MIME_TYPE)
            val dateColumn = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATE_ADDED)
            
            while (cursor.moveToNext()) {
                val path = cursor.getString(pathColumn)
                val size = cursor.getLong(sizeColumn)
                // Only add files with valid path and size > 0
                if (path.isNotEmpty() && size > 0) {
                    documents.add(
                        MediaFile(
                            id = cursor.getLong(idColumn),
                            name = cursor.getString(nameColumn),
                            path = path,
                            size = size,
                            mimeType = cursor.getString(mimeColumn) ?: "application/octet-stream",
                            dateAdded = cursor.getLong(dateColumn),
                            type = MediaFile.Type.DOCUMENT
                        )
                    )
                }
            }
        }
        
        return documents
    }
}
