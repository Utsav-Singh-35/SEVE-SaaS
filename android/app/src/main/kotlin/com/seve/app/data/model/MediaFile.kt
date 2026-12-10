package com.seve.app.data.model

import java.io.File

data class MediaFile(
    val id: Long,
    val name: String,
    val path: String,
    val size: Long,
    val mimeType: String,
    val dateAdded: Long,
    val type: Type,
    val isTrashed: Boolean = false,
    val dateExpires: Long = 0  // When trashed file will be permanently deleted
) {
    enum class Type {
        IMAGE, VIDEO, AUDIO, DOCUMENT, APK
    }
    
    enum class DocumentType {
        PDF, WORD, EXCEL, POWERPOINT, TEXT, OTHER
    }
    
    fun toFile(): File = File(path)
    
    fun getDocumentType(): DocumentType? {
        if (type != Type.DOCUMENT) return null
        
        return when {
            mimeType.contains("pdf") || name.endsWith(".pdf", ignoreCase = true) -> DocumentType.PDF
            mimeType.contains("word") || name.endsWith(".doc", ignoreCase = true) || name.endsWith(".docx", ignoreCase = true) -> DocumentType.WORD
            mimeType.contains("excel") || mimeType.contains("spreadsheet") || name.endsWith(".xls", ignoreCase = true) || name.endsWith(".xlsx", ignoreCase = true) -> DocumentType.EXCEL
            mimeType.contains("powerpoint") || mimeType.contains("presentation") || name.endsWith(".ppt", ignoreCase = true) || name.endsWith(".pptx", ignoreCase = true) -> DocumentType.POWERPOINT
            mimeType.contains("text/plain") || name.endsWith(".txt", ignoreCase = true) -> DocumentType.TEXT
            else -> DocumentType.OTHER
        }
    }
    
    fun getSizeFormatted(): String {
        return when {
            size < 1024 -> "$size B"
            size < 1024 * 1024 -> "${size / 1024} KB"
            size < 1024 * 1024 * 1024 -> "${size / (1024 * 1024)} MB"
            else -> "${size / (1024 * 1024 * 1024)} GB"
        }
    }
    
    fun getDaysUntilDeletion(): Int {
        if (!isTrashed || dateExpires == 0L) return 0
        val now = System.currentTimeMillis() / 1000
        val secondsRemaining = dateExpires - now
        return (secondsRemaining / (24 * 60 * 60)).toInt()
    }
}
