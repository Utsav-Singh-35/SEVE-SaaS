package com.seve.app.domain.scanner

import android.content.Context
import android.os.Environment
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

    // ── Extension sets (all lowercase; matching is done via .lowercase()) ──────

    private val imageExts = setOf(
        "jpg", "jpeg", "png", "gif", "bmp", "webp",
        "heic", "heif", "tiff", "tif", "svg", "ico", "raw", "cr2", "nef", "arw"
    )
    private val videoExts = setOf(
        "mp4", "avi", "mkv", "mov", "wmv", "flv",
        "3gp", "webm", "m4v", "ts", "mpeg", "mpg", "vob", "rmvb"
    )
    private val audioExts = setOf(
        "mp3", "wav", "aac", "flac", "ogg", "opus",
        "m4a", "wma", "amr", "mid", "midi", "aiff", "ape"
    )
    private val documentExts = setOf(
        "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx",
        "txt", "csv", "log", "xml", "json", "properties",
        "rtf", "odt", "ods", "odp", "md", "html", "htm"
    )
    private val apkExts = setOf("apk")

    // ── Public API ────────────────────────────────────────────────────────────

    suspend fun scanAllMedia(): Result<List<MediaFile>> = withContext(Dispatchers.IO) {
        try {
            val seenPaths = HashSet<String>()
            val results = mutableListOf<MediaFile>()

            val root = Environment.getExternalStorageDirectory()
            root.walkTopDown()
                .onEnter { true } // enter every directory — no depth limit, no .nomedia skip
                .filter { it.isFile && it.length() > 0 }
                .forEach { file ->
                    val absPath = file.absolutePath
                    if (seenPaths.add(absPath)) { // HashSet.add returns false on duplicate
                        val ext = file.extension.lowercase()
                        val mediaFile = when {
                            ext in imageExts    -> file.toMediaFile(MediaFile.Type.IMAGE,    "image/$ext")
                            ext in videoExts    -> file.toMediaFile(MediaFile.Type.VIDEO,    "video/$ext")
                            ext in audioExts    -> file.toMediaFile(MediaFile.Type.AUDIO,    "audio/$ext")
                            ext in documentExts -> file.toMediaFile(MediaFile.Type.DOCUMENT, mimeForDoc(ext))
                            ext in apkExts      -> file.toMediaFile(MediaFile.Type.APK,      "application/vnd.android.package-archive")
                            else -> null
                        }
                        if (mediaFile != null) results.add(mediaFile)
                    }
                }

            Result.success(results)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun scanTrashedMedia(): Result<List<MediaFile>> = withContext(Dispatchers.IO) {
        try {
            val trashedFiles = mutableListOf<MediaFile>()
            // Trashed files only exist in MediaStore — no filesystem equivalent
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

    // ── Helpers ───────────────────────────────────────────────────────────────

    private fun File.toMediaFile(type: MediaFile.Type, mime: String) = MediaFile(
        id = absolutePath.hashCode().toLong(),
        name = name,
        path = absolutePath,
        size = length(),
        mimeType = mime,
        dateAdded = lastModified() / 1000,
        type = type
    )

    private fun mimeForDoc(ext: String): String = when (ext) {
        "pdf"  -> "application/pdf"
        "doc"  -> "application/msword"
        "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        "xls"  -> "application/vnd.ms-excel"
        "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        "ppt"  -> "application/vnd.ms-powerpoint"
        "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
        "txt", "log", "csv", "properties" -> "text/plain"
        "xml"  -> "text/xml"
        "json" -> "application/json"
        "html", "htm" -> "text/html"
        else   -> "application/octet-stream"
    }

    // ── Trashed media (MediaStore only — API 30+) ─────────────────────────────

    private fun scanTrashedImages(): List<MediaFile> {
        val projection = arrayOf(
            MediaStore.Images.Media._ID, MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATA, MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.MIME_TYPE, MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.DATE_EXPIRES
        )
        val bundle = android.os.Bundle().apply {
            putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_ONLY)
        }
        return queryTrashedCursor(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI, projection, bundle, MediaFile.Type.IMAGE, "image/*"
        )
    }

    private fun scanTrashedVideos(): List<MediaFile> {
        val projection = arrayOf(
            MediaStore.Video.Media._ID, MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DATA, MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.MIME_TYPE, MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.DATE_EXPIRES
        )
        val bundle = android.os.Bundle().apply {
            putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_ONLY)
        }
        return queryTrashedCursor(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI, projection, bundle, MediaFile.Type.VIDEO, "video/*"
        )
    }

    private fun scanTrashedAudio(): List<MediaFile> {
        val projection = arrayOf(
            MediaStore.Audio.Media._ID, MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.DATA, MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.MIME_TYPE, MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.DATE_EXPIRES
        )
        val bundle = android.os.Bundle().apply {
            putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_ONLY)
        }
        return queryTrashedCursor(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, projection, bundle, MediaFile.Type.AUDIO, "audio/*"
        )
    }

    private fun queryTrashedCursor(
        uri: android.net.Uri,
        projection: Array<String>,
        bundle: android.os.Bundle,
        type: MediaFile.Type,
        fallbackMime: String
    ): List<MediaFile> {
        val results = mutableListOf<MediaFile>()
        try {
            context.contentResolver.query(uri, projection, bundle, null)?.use { cursor ->
                val idCol      = cursor.getColumnIndexOrThrow(projection[0])
                val nameCol    = cursor.getColumnIndexOrThrow(projection[1])
                val pathCol    = cursor.getColumnIndexOrThrow(projection[2])
                val sizeCol    = cursor.getColumnIndexOrThrow(projection[3])
                val mimeCol    = cursor.getColumnIndexOrThrow(projection[4])
                val dateCol    = cursor.getColumnIndexOrThrow(projection[5])
                val expiresCol = cursor.getColumnIndex(projection[6])
                while (cursor.moveToNext()) {
                    val path = cursor.getString(pathCol) ?: continue
                    val size = cursor.getLong(sizeCol)
                    if (path.isNotEmpty() && size > 0) {
                        results.add(MediaFile(
                            id          = cursor.getLong(idCol),
                            name        = cursor.getString(nameCol) ?: path.substringAfterLast('/'),
                            path        = path,
                            size        = size,
                            mimeType    = cursor.getString(mimeCol) ?: fallbackMime,
                            dateAdded   = cursor.getLong(dateCol),
                            type        = type,
                            isTrashed   = true,
                            dateExpires = if (expiresCol >= 0) cursor.getLong(expiresCol) else 0
                        ))
                    }
                }
            }
        } catch (_: Exception) {}
        return results
    }
}
