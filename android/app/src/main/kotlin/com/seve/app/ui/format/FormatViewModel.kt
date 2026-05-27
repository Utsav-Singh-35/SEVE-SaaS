package com.seve.app.ui.format

import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.seve.app.admin.DeviceAdminManager
import com.seve.app.data.database.EraseLogEntity
import com.seve.app.data.model.MediaFile
import com.seve.app.data.repository.EraseRepository
import com.seve.app.data.repository.FileRepository
import com.seve.app.domain.certificate.CertificateResult
import com.seve.app.domain.certificate.DeletionCertificateGenerator
import com.seve.app.domain.eraser.SecureEraser
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class FormatProgress(
    val currentFile: String = "",
    val currentIndex: Int = 0,
    val totalFiles: Int = 0,
    val currentPass: Int = 0,
    val percentage: Int = 0
)

@HiltViewModel
class FormatViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val fileRepository: FileRepository,
    private val secureEraser: SecureEraser,
    private val deviceAdminManager: DeviceAdminManager,
    private val eraseRepository: EraseRepository,
    private val certificateGenerator: DeletionCertificateGenerator
) : ViewModel() {

    private val _isFormatting = MutableStateFlow(false)
    val isFormatting: StateFlow<Boolean> = _isFormatting

    private val _formatProgress = MutableStateFlow(FormatProgress())
    val formatProgress: StateFlow<FormatProgress> = _formatProgress

    private val _formatType = MutableStateFlow("")
    val formatType: StateFlow<String> = _formatType

    private val _isDeviceAdmin = MutableStateFlow(false)
    val isDeviceAdmin: StateFlow<Boolean> = _isDeviceAdmin

    /** Non-null when a certificate has been generated and is ready to download */
    private val _certificateResult = MutableStateFlow<CertificateResult?>(null)
    val certificateResult: StateFlow<CertificateResult?> = _certificateResult

    private val _isBuildingCertificate = MutableStateFlow(false)
    val isBuildingCertificate: StateFlow<Boolean> = _isBuildingCertificate

    val eraseLogs: StateFlow<List<EraseLogEntity>> = eraseRepository.getAllLogs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun clearEraseHistory() {
        viewModelScope.launch { eraseRepository.clearAll() }
    }

    init {
        refreshAdminStatus()
    }

    fun refreshAdminStatus() {
        _isDeviceAdmin.value = deviceAdminManager.isAdminActive()
    }

    /** Synchronous read — safe to call directly in a click handler */
    fun isAdminActiveNow(): Boolean = deviceAdminManager.isAdminActive()

    fun getRequestAdminIntent(): Intent = deviceAdminManager.requestAdminPermission()

    fun startFormatAllMedia() {
        viewModelScope.launch {
            _isFormatting.value = true
            _certificateResult.value = null
            _formatType.value = "Formatting All Media Files..."
            _formatProgress.value = FormatProgress()
            try {
                val result = fileRepository.scanMedia().first()
                result.onSuccess { files ->
                    eraseFiles(files.filter { !it.isTrashed })
                }.onFailure { it.printStackTrace() }
            } finally {
                _formatProgress.value = _formatProgress.value.copy(percentage = 100)
                _isFormatting.value = false
            }
            // Generate certificate from the logs that were just written
            generateCertificate()
        }
    }

    fun startFormatDevice() {
        viewModelScope.launch {
            _isFormatting.value = true
            _formatType.value = "Wiping Device — Erasing Media..."
            _formatProgress.value = FormatProgress()
            try {
                val result = fileRepository.scanMedia().first()
                result.onSuccess { files ->
                    eraseFiles(files.filter { !it.isTrashed })
                }.onFailure { it.printStackTrace() }
            } finally {
                _formatProgress.value = _formatProgress.value.copy(percentage = 100)
                _isFormatting.value = false
            }
            // Call wipeData() directly after coroutine — no UI round-trip needed
            deviceAdminManager.performFactoryReset()
        }
    }

    /** No longer used — kept for API compatibility */
    fun performFactoryReset() {
        deviceAdminManager.performFactoryReset()
    }

    fun generateCertificate() {
        viewModelScope.launch {
            _isBuildingCertificate.value = true
            try {
                val logs = eraseRepository.getAllLogs().first()
                if (logs.isNotEmpty()) {
                    _certificateResult.value = certificateGenerator.generate(logs)
                }
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                _isBuildingCertificate.value = false
            }
        }
    }

    fun dismissCertificate() {
        _certificateResult.value = null
    }

    private suspend fun eraseFiles(files: List<MediaFile>) {
        if (files.isEmpty()) return
        _formatProgress.value = FormatProgress(totalFiles = files.size)
        files.forEachIndexed { index, file ->
            _formatProgress.value = _formatProgress.value.copy(
                currentFile = file.name,
                currentIndex = index + 1,
                currentPass = 1
            )
            val result = secureEraser.secureErase(
                file = file.toFile(),
                method = SecureEraser.EraseMethod.DOD_3_PASS
            ) { passProgress ->
                val fileContribution = 100f / files.size
                _formatProgress.value = _formatProgress.value.copy(
                    currentPass = when { passProgress <= 33 -> 1; passProgress <= 66 -> 2; else -> 3 },
                    percentage = (index * fileContribution + (passProgress / 100f) * fileContribution)
                        .toInt().coerceIn(0, 99)
                )
            }
            // Log every erased file to the database so the certificate captures them
            val success = result.getOrDefault(false)
            eraseRepository.logErasure(
                filePath  = file.path,
                fileName  = file.name,
                fileSize  = file.size,
                method    = SecureEraser.EraseMethod.DOD_3_PASS.displayName,
                verified  = success
            )
        }
    }
}
