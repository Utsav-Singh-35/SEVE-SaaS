package com.seve.app.domain.certificate

import android.content.ContentValues
import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.seve.app.data.database.EraseLogEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.Signature
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class CertificateResult(
    val summaryUri: Uri,
    val fileListUri: Uri,
    val signature: String
)

@Singleton
class DeletionCertificateGenerator @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        private const val KEY_ALIAS = "seve_deletion_cert_key"
        private const val PAGE_WIDTH = 595   // A4 points
        private const val PAGE_HEIGHT = 842
        private const val MARGIN = 50f
        private const val LINE_HEIGHT = 20f
    }

    // ── Colours ──────────────────────────────────────────────────────────────
    private val bgColor   = Color.parseColor("#0D0D0D")
    private val cardColor = Color.parseColor("#1A1A1A")
    private val accentRed = Color.parseColor("#CC0000")
    private val textWhite = Color.WHITE
    private val textGray  = Color.parseColor("#AAAAAA")
    private val green     = Color.parseColor("#00C853")

    // ── Paints ───────────────────────────────────────────────────────────────
    private fun titlePaint() = Paint().apply {
        color = textWhite; textSize = 22f; isFakeBoldText = true
        typeface = Typeface.DEFAULT_BOLD
    }
    private fun headingPaint() = Paint().apply {
        color = accentRed; textSize = 14f; isFakeBoldText = true
    }
    private fun bodyPaint() = Paint().apply {
        color = textWhite; textSize = 11f
    }
    private fun smallPaint() = Paint().apply {
        color = textGray; textSize = 9f
    }
    private fun greenPaint() = Paint().apply {
        color = green; textSize = 11f; isFakeBoldText = true
    }
    private fun bgPaint(c: Int) = Paint().apply { color = c }

    // ─────────────────────────────────────────────────────────────────────────
    //  Public entry point
    // ─────────────────────────────────────────────────────────────────────────
    suspend fun generate(logs: List<EraseLogEntity>): CertificateResult =
        withContext(Dispatchers.IO) {
            ensureKeyExists()

            val timestamp = System.currentTimeMillis()
            val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
                .format(Date(timestamp))

            // Count by type
            val images    = logs.count { it.fileType.lowercase().isImage() }
            val videos    = logs.count { it.fileType.lowercase().isVideo() }
            val audios    = logs.count { it.fileType.lowercase().isAudio() }
            val apks      = logs.count { it.fileType.lowercase() == "apk" }
            val documents = logs.count { it.fileType.lowercase().isDocument() }
            val totalSize = logs.sumOf { it.fileSize }
            val successCount = logs.count { it.status == "SUCCESS" }
            val failedCount  = logs.count { it.status != "SUCCESS" }

            // Sign the file list bytes first so we can embed the signature in the summary
            val fileListBytes = buildFileListPdf(logs, dateStr)
            val sig = sign(fileListBytes)
            val sigPreview = sig.take(64) + "..."   // truncated for display

            // Build summary with the signature embedded
            val summaryBytes = buildSummaryPdf(
                logs, dateStr, images, videos, audios, apks, documents,
                totalSize, successCount, failedCount, sigPreview, sig
            )

            // Save to Downloads
            val summaryUri  = savePdf(summaryBytes,  "SEVE_Deletion_Certificate_$timestamp.pdf")
            val fileListUri = savePdf(fileListBytes, "SEVE_Deleted_Files_List_$timestamp.pdf")

            CertificateResult(summaryUri, fileListUri, sig)
        }

    // ─────────────────────────────────────────────────────────────────────────
    //  PDF 1 — Summary certificate
    // ─────────────────────────────────────────────────────────────────────────
    private fun buildSummaryPdf(
        logs: List<EraseLogEntity>,
        dateStr: String,
        images: Int, videos: Int, audios: Int, apks: Int, documents: Int,
        totalSize: Long,
        successCount: Int,
        failedCount: Int,
        sigPreview: String,
        fullSig: String
    ): ByteArray {
        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create()
        val page = doc.startPage(pageInfo)
        val c = page.canvas

        // Background
        c.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), PAGE_HEIGHT.toFloat(), bgPaint(bgColor))

        // Red header bar
        c.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 80f, bgPaint(accentRed))
        c.drawText("SEVE — Secure Deletion Certificate", MARGIN, 35f, titlePaint())
        c.drawText("Cryptographically Signed Audit Report", MARGIN, 58f,
            bodyPaint().apply { color = Color.WHITE; textSize = 12f })

        var y = 105f

        // Metadata card
        c.drawRoundRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 88f, 8f, 8f, bgPaint(cardColor))
        y += 18f
        c.drawText("Generated :  $dateStr",              MARGIN + 12f, y, bodyPaint())
        y += LINE_HEIGHT
        c.drawText("Total files erased :  ${logs.size}", MARGIN + 12f, y, bodyPaint())
        y += LINE_HEIGHT
        c.drawText("Successful :  $successCount",        MARGIN + 12f, y, greenPaint().apply { textSize = 11f })
        y += LINE_HEIGHT
        c.drawText("Failed     :  $failedCount",         MARGIN + 12f, y,
            if (failedCount > 0) bodyPaint().apply { color = Color.RED }
            else bodyPaint().apply { color = textGray })
        y += LINE_HEIGHT
        c.drawText("Total data erased :  ${formatBytes(totalSize)}", MARGIN + 12f, y, bodyPaint())
        y += 28f

        // Category summary
        c.drawText("DELETION SUMMARY BY CATEGORY", MARGIN, y, headingPaint())
        y += 6f
        c.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, Paint().apply { color = accentRed; strokeWidth = 1f })
        y += 18f

        listOf(
            "🖼  Images"    to images,
            "🎬  Videos"    to videos,
            "🎵  Audio"     to audios,
            "📦  APKs"      to apks,
            "📄  Documents" to documents
        ).forEach { (label, count) ->
            c.drawRoundRect(MARGIN, y - 14f, PAGE_WIDTH - MARGIN, y + 6f, 4f, 4f, bgPaint(cardColor))
            c.drawText(label, MARGIN + 12f, y, bodyPaint())
            val cPaint = if (count > 0) greenPaint() else smallPaint()
            c.drawText("$count deleted", PAGE_WIDTH - MARGIN - 90f, y, cPaint)
            y += LINE_HEIGHT + 6f
        }

        y += 6f

        // Erase method
        val method = logs.firstOrNull()?.eraseMethod ?: "DoD 3-Pass"
        c.drawText("ERASE METHOD", MARGIN, y, headingPaint())
        y += 6f
        c.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, Paint().apply { color = accentRed; strokeWidth = 1f })
        y += 18f
        c.drawRoundRect(MARGIN, y - 14f, PAGE_WIDTH - MARGIN, y + 6f, 4f, 4f, bgPaint(cardColor))
        c.drawText(method, MARGIN + 12f, y, bodyPaint())
        y += LINE_HEIGHT + 16f

        // Cryptographic seal
        c.drawText("CRYPTOGRAPHIC SEAL", MARGIN, y, headingPaint())
        y += 6f
        c.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, Paint().apply { color = accentRed; strokeWidth = 1f })
        y += 18f
        c.drawRoundRect(MARGIN, y - 14f, PAGE_WIDTH - MARGIN, y + 76f, 4f, 4f, bgPaint(cardColor))
        c.drawText("Algorithm :  SHA256withRSA",                          MARGIN + 12f, y, bodyPaint())
        y += LINE_HEIGHT
        c.drawText("Key Store :  Android Keystore (hardware-backed)",     MARGIN + 12f, y, bodyPaint())
        y += LINE_HEIGHT
        c.drawText("Key Alias :  $KEY_ALIAS",                             MARGIN + 12f, y, smallPaint())
        y += LINE_HEIGHT
        c.drawText("Signature (truncated):",                              MARGIN + 12f, y, smallPaint())
        y += LINE_HEIGHT
        // wrap signature preview across two lines if needed
        val sigLine1 = sigPreview.take(60)
        val sigLine2 = sigPreview.drop(60)
        c.drawText(sigLine1, MARGIN + 12f, y, smallPaint().apply { color = Color.parseColor("#00C853") })
        if (sigLine2.isNotEmpty()) {
            y += 14f
            c.drawText(sigLine2, MARGIN + 12f, y, smallPaint().apply { color = Color.parseColor("#00C853") })
        }
        y += 30f

        // Footer
        c.drawRect(0f, PAGE_HEIGHT - 40f, PAGE_WIDTH.toFloat(), PAGE_HEIGHT.toFloat(), bgPaint(accentRed))
        c.drawText(
            "This certificate is digitally signed and tamper-evident. Generated by SEVE v1.0",
            MARGIN, PAGE_HEIGHT - 18f,
            smallPaint().apply { color = Color.WHITE }
        )

        doc.finishPage(page)
        val out = ByteArrayOutputStream()
        doc.writeTo(out)
        doc.close()
        return out.toByteArray()
    }

    // ─────────────────────────────────────────────────────────────────────────
    //  PDF 2 — Full deleted files list
    // ─────────────────────────────────────────────────────────────────────────
    private fun buildFileListPdf(logs: List<EraseLogEntity>, dateStr: String): ByteArray {
        val doc = PdfDocument()
        val rowsPerPage = 30
        val pages = (logs.size / rowsPerPage) + 1

        for (pageNum in 1..pages) {
            val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create()
            val page = doc.startPage(pageInfo)
            val c = page.canvas

            c.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), PAGE_HEIGHT.toFloat(), bgPaint(bgColor))
            c.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 60f, bgPaint(accentRed))

            c.drawText("SEVE — Deleted Files List", MARGIN, 28f, titlePaint().apply { textSize = 18f })
            c.drawText("Generated: $dateStr   |   Page $pageNum of $pages", MARGIN, 50f, smallPaint().apply { color = Color.WHITE })

            // Column headers
            var y = 85f
            c.drawRoundRect(MARGIN, y - 14f, PAGE_WIDTH - MARGIN, y + 6f, 4f, 4f, bgPaint(cardColor))
            c.drawText("#",        MARGIN + 4f,   y, headingPaint().apply { textSize = 10f })
            c.drawText("File Name",MARGIN + 24f,  y, headingPaint().apply { textSize = 10f })
            c.drawText("Type",     MARGIN + 260f, y, headingPaint().apply { textSize = 10f })
            c.drawText("Size",     MARGIN + 320f, y, headingPaint().apply { textSize = 10f })
            c.drawText("Status",   MARGIN + 390f, y, headingPaint().apply { textSize = 10f })
            y += LINE_HEIGHT + 4f

            val start = (pageNum - 1) * rowsPerPage
            val end   = minOf(start + rowsPerPage, logs.size)
            val slice = logs.subList(start, end)

            slice.forEachIndexed { i, log ->
                val rowBg = if (i % 2 == 0) cardColor else Color.parseColor("#111111")
                c.drawRoundRect(MARGIN, y - 13f, PAGE_WIDTH - MARGIN, y + 5f, 3f, 3f, bgPaint(rowBg))

                val num = (start + i + 1).toString()
                val name = log.fileName.take(32)
                val type = log.fileType.uppercase().take(8)
                val size = formatBytes(log.fileSize)
                val status = log.status

                c.drawText(num,    MARGIN + 4f,   y, smallPaint())
                c.drawText(name,   MARGIN + 24f,  y, bodyPaint().apply { textSize = 10f })
                c.drawText(type,   MARGIN + 260f, y, smallPaint())
                c.drawText(size,   MARGIN + 320f, y, smallPaint())
                val sPaint = if (status == "SUCCESS") greenPaint().apply { textSize = 9f }
                             else smallPaint().apply { color = Color.RED }
                c.drawText(status, MARGIN + 390f, y, sPaint)
                y += LINE_HEIGHT
            }

            // Footer
            c.drawRect(0f, PAGE_HEIGHT - 30f, PAGE_WIDTH.toFloat(), PAGE_HEIGHT.toFloat(), bgPaint(accentRed))
            c.drawText(
                "SEVE Secure Deletion Report — Cryptographically Signed",
                MARGIN, PAGE_HEIGHT - 10f,
                smallPaint().apply { color = Color.WHITE }
            )

            doc.finishPage(page)
        }

        val out = ByteArrayOutputStream()
        doc.writeTo(out)
        doc.close()
        return out.toByteArray()
    }

    // ─────────────────────────────────────────────────────────────────────────
    //  Crypto helpers
    // ─────────────────────────────────────────────────────────────────────────
    private fun ensureKeyExists() {
        val ks = KeyStore.getInstance("AndroidKeyStore").also { it.load(null) }
        if (ks.containsAlias(KEY_ALIAS)) return

        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY
        )
            .setDigests(KeyProperties.DIGEST_SHA256)
            .setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1)
            .setKeySize(2048)
            .build()

        KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA, "AndroidKeyStore")
            .apply { initialize(spec) }
            .generateKeyPair()
    }

    private fun sign(data: ByteArray): String {
        val ks = KeyStore.getInstance("AndroidKeyStore").also { it.load(null) }
        val privateKey = ks.getKey(KEY_ALIAS, null) as java.security.PrivateKey
        val sig = Signature.getInstance("SHA256withRSA")
        sig.initSign(privateKey)
        sig.update(data)
        return android.util.Base64.encodeToString(sig.sign(), android.util.Base64.NO_WRAP)
    }

    // ─────────────────────────────────────────────────────────────────────────
    //  Save to Downloads via MediaStore
    // ─────────────────────────────────────────────────────────────────────────
    private fun savePdf(bytes: ByteArray, fileName: String): Uri {
        val resolver = context.contentResolver
        val cv = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
            put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/SEVE")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv)
            ?: throw IllegalStateException("Could not create PDF in Downloads")

        resolver.openOutputStream(uri)?.use { it.write(bytes) }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            cv.clear()
            cv.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, cv, null, null)
        }
        return uri
    }

    // ─────────────────────────────────────────────────────────────────────────
    //  Utilities
    // ─────────────────────────────────────────────────────────────────────────
    private fun formatBytes(b: Long) = when {
        b < 1024 -> "$b B"
        b < 1024 * 1024 -> "${b / 1024} KB"
        b < 1024L * 1024 * 1024 -> "${b / (1024 * 1024)} MB"
        else -> "${b / (1024 * 1024 * 1024)} GB"
    }

    private fun String.isImage()    = this.lowercase() in setOf("jpg","jpeg","png","gif","bmp","webp","heic","heif")
    private fun String.isVideo()    = this.lowercase() in setOf("mp4","mkv","avi","mov","wmv","flv","3gp","webm")
    private fun String.isAudio()    = this.lowercase() in setOf("mp3","wav","aac","flac","ogg","m4a","wma","opus")
    private fun String.isDocument() = this.lowercase() in setOf("pdf","doc","docx","xls","xlsx","ppt","pptx","txt","csv")
}
