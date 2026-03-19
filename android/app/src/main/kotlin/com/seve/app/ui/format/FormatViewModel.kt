package com.seve.app.ui.format

import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.seve.app.admin.DeviceAdminManager
import com.seve.app.data.model.MediaFile
import com.seve.app.data.repository.FileRepository
import com.seve.app.domain.eraser.SecureEraser
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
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
    private val deviceAdminManager: DeviceAdminManager
) : ViewModel() {

    private val _isFormatting = MutableStateFlow(false)
    val isFormatting: StateFlow<Boolean> = _isFormatting

    private val _formatProgress = MutableStateFlow(FormatProgress())
    val formatProgress: StateFlow<FormatProgress> = _formatProgress

    private val _formatType = MutableStateFlow("")
    val formatType: StateFlow<String> = _formatType

    private val _isDeviceAdmin = MutableStateFlow(false)
    val isDeviceAdmin: StateFlow<Boolean> = _isDeviceAdmin

    // Flips to true after media wipe finishes — UI observes this to call wipeData()
    private val _triggerFactoryReset = MutableStateFlow(false)
    val triggerFactoryReset: StateFlow<Boolean> = _triggerFactoryReset

    init {
        refreshAdminStatus()
    }

    fun refreshAdminStatus() {
        _isDeviceAdmin.value = deviceAdminManager.isAdminActive()
    }

    fun getRequestAdminIntent(): Intent = deviceAdminManager.requestAdminPermission()

    fun startFormatAllMedia() {
        viewModelScope.launch {
            _isFormatting.value = true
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
                _triggerFactoryReset.value = true
            }
        }
    }

    /** Called from UI after observing triggerFactoryReset = true */
    fun performFactoryReset() {
        _triggerFactoryReset.value = false
        deviceAdminManager.performFactoryReset()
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
            secureEraser.secureErase(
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
        }
    }
}
