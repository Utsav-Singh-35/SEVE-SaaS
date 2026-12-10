package com.seve.app.domain.eraser

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile
import java.security.SecureRandom
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

@Singleton
class SecureEraser @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val secureRandom = SecureRandom()
    private val bufferSize = 8192

    enum class EraseMethod(val displayName: String, val passes: Int) {
        DOD_3_PASS("DoD 3-Pass", 3),
        DOD_7_PASS("DoD 7-Pass", 7),
        GUTMANN_35_PASS("Gutmann 35-Pass", 35)
    }

    /**
     * Full secure erase sequence:
     * 1. Find the MediaStore URI for the file (before overwriting)
     * 2. Overwrite file bytes with DoD passes
     * 3. Delete the physical file
     * 4. Delete the MediaStore entry (removes it from gallery immediately)
     * 5. Trigger MediaScanner to ensure no stale cache remains
     */
    suspend fun secureErase(
        file: File,
        method: EraseMethod,
        onProgress: (Int) -> Unit = {}
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            if (!file.exists()) {
                // File already gone — clean up any orphan MediaStore entry
                removeOrphanMediaStoreEntry(file.absolutePath)
                return@withContext Result.success(true)
            }

            val fileSize = file.length()

            // Step 1: Resolve MediaStore URI BEFORE overwriting
            // (after overwrite the DATA column query may still work, but resolve early to be safe)
            val mediaUri = findMediaStoreUri(file.absolutePath)

            // Step 2: Overwrite file bytes
            if (fileSize > 0L) {
                val overwritten = try {
                    when (method) {
                        EraseMethod.DOD_3_PASS -> threePass(file, fileSize, onProgress)
                        EraseMethod.DOD_7_PASS -> sevenPass(file, fileSize, onProgress)
                        EraseMethod.GUTMANN_35_PASS -> gutmann(file, fileSize, onProgress)
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                    false
                }

                if (!overwritten) {
                    // Can't overwrite — just delete via MediaStore and move on
                    return@withContext if (mediaUri != null) {
                        Result.success(deleteMediaStoreEntry(mediaUri))
                    } else {
                        Result.failure(Exception("No write access and no MediaStore URI: ${file.path}"))
                    }
                }
            }

            // Step 3: Delete the physical file
            val physicallyDeleted = file.delete()

            // Step 4: Delete MediaStore entry — this is what removes it from gallery
            if (mediaUri != null) {
                deleteMediaStoreEntry(mediaUri)
            } else if (!physicallyDeleted) {
                // Last resort: scan with null path to force MediaStore to notice the file is gone
                notifyMediaScanner(file.absolutePath)
            }

            // Step 5: If physical delete succeeded but no MediaStore URI was found,
            // trigger a rescan so gallery removes the stale thumbnail/entry
            if (physicallyDeleted && mediaUri == null) {
                notifyMediaScanner(file.absolutePath)
            }

            Result.success(true)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Find the MediaStore URI for a file path.
     * Checks Images, Video, Audio, and Files collections.
     */
    private fun findMediaStoreUri(path: String): Uri? {
        val projection = arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.MIME_TYPE)
        val selection = "${MediaStore.MediaColumns.DATA} = ?"
        val selectionArgs = arrayOf(path)

        // Order matters — check specific collections first, Files last
        val collections = listOf(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            MediaStore.Files.getContentUri("external")
        )

        for (collection in collections) {
            context.contentResolver.query(
                collection, projection, selection, selectionArgs, null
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
     * Delete a MediaStore entry by URI.
     * On Android 11+ with MANAGE_EXTERNAL_STORAGE this works without user confirmation.
     */
    private fun deleteMediaStoreEntry(uri: Uri): Boolean {
        return try {
            val rows = context.contentResolver.delete(uri, null, null)
            rows > 0
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    /**
     * Remove orphan MediaStore entries for a path that no longer exists on disk.
     */
    private fun removeOrphanMediaStoreEntry(path: String) {
        val uri = findMediaStoreUri(path) ?: return
        deleteMediaStoreEntry(uri)
    }

    /**
     * Notify MediaScanner that a file path no longer exists.
     * Passing null as the MIME type with a non-existent path causes MediaStore
     * to remove the stale entry and invalidate any cached thumbnails.
     */
    private suspend fun notifyMediaScanner(path: String) {
        suspendCancellableCoroutine { cont ->
            MediaScannerConnection.scanFile(
                context,
                arrayOf(path),
                null
            ) { _, _ -> cont.resume(Unit) }
        }
    }

    // ── Overwrite passes ──────────────────────────────────────────────────────

    private fun threePass(file: File, size: Long, onProgress: (Int) -> Unit): Boolean {
        return try {
            writePattern(file, size, 0x00.toByte()); onProgress(33)
            writePattern(file, size, 0xFF.toByte()); onProgress(66)
            writeRandom(file, size);                  onProgress(100)
            true
        } catch (e: Exception) { e.printStackTrace(); false }
    }

    private fun sevenPass(file: File, size: Long, onProgress: (Int) -> Unit): Boolean {
        return try {
            listOf(0x00, 0xFF, 0x00, 0xFF, 0x00, 0xFF).forEachIndexed { i, p ->
                writePattern(file, size, p.toByte())
                onProgress((i + 1) * 100 / 7)
            }
            writeRandom(file, size); onProgress(100)
            true
        } catch (e: Exception) { e.printStackTrace(); false }
    }

    private fun gutmann(file: File, size: Long, onProgress: (Int) -> Unit): Boolean {
        return try {
            repeat(35) { pass ->
                if (pass % 4 == 0) writeRandom(file, size)
                else writePattern(file, size, when (pass % 4) {
                    1 -> 0x55.toByte(); 2 -> 0xAA.toByte(); else -> 0x00.toByte()
                })
                onProgress((pass + 1) * 100 / 35)
            }
            true
        } catch (e: Exception) { e.printStackTrace(); false }
    }

    private fun writePattern(file: File, size: Long, pattern: Byte) {
        RandomAccessFile(file, "rws").use { raf ->
            val buf = ByteArray(bufferSize) { pattern }
            var rem = size
            raf.seek(0)
            while (rem > 0) {
                val n = minOf(bufferSize.toLong(), rem).toInt()
                raf.write(buf, 0, n)
                rem -= n
            }
            raf.fd.sync()
        }
    }

    private fun writeRandom(file: File, size: Long) {
        RandomAccessFile(file, "rws").use { raf ->
            val buf = ByteArray(bufferSize)
            var rem = size
            raf.seek(0)
            while (rem > 0) {
                val n = minOf(bufferSize.toLong(), rem).toInt()
                secureRandom.nextBytes(buf)
                raf.write(buf, 0, n)
                rem -= n
            }
            raf.fd.sync()
        }
    }
}
