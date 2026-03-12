package com.seve.app.ui.format

import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.seve.app.admin.DeviceAdminManager
import com.seve.app.data.repository.FileRepository
import com.seve.app.domain.eraser.SecureEraser
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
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
    
    init {
        checkDeviceAdminStatus()
    }
    
    fun checkDeviceAdminStatus() {
        _isDeviceAdmin.value = deviceAdminManager.isAdminActive()
    }
    
    fun requestDeviceAdmin(): Intent {
        return deviceAdminManager.requestAdminPermission()
    }
    
    fun startFormatAllMedia() {
        viewModelScope.launch {
            _isFormatting.value = true
            _formatType.value = "Formatting All Media Files..."
            
            // Scan for all media files
            fileRepository.scanMedia().collect { result ->
                result.onSuccess { files ->
                    _formatProgress.value = FormatProgress(
                        totalFiles = files.size
                    )
                    
                    // Erase each file using DoD 3-Pass
                    files.forEachIndexed { index, file ->
                        _formatProgress.value = _formatProgress.value.copy(
                            currentFile = file.name,
                            currentIndex = index + 1
                        )
                        
                        secureEraser.secureErase(
                            file = file.toFile(),
                            method = SecureEraser.EraseMethod.DOD_3_PASS
                        ) { passProgress ->
                            val currentPass = when {
                                passProgress <= 33 -> 1
                                passProgress <= 66 -> 2
                                else -> 3
                            }
                            
                            val overallProgress = ((index.toFloat() / files.size) * 100 + 
                                (passProgress.toFloat() / files.size)).toInt()
                            
                            _formatProgress.value = _formatProgress.value.copy(
                                currentPass = currentPass,
                                percentage = overallProgress
                            )
                        }
                    }
                    
                    _formatProgress.value = _formatProgress.value.copy(
                        percentage = 100
                    )
                }
            }
            
            _isFormatting.value = false
        }
    }
    
    fun startFormatDevice() {
        viewModelScope.launch {
            _isFormatting.value = true
            _formatType.value = "Formatting Device..."
            
            // First, format all media files
            fileRepository.scanMedia().collect { result ->
                result.onSuccess { files ->
                    _formatProgress.value = FormatProgress(
                        totalFiles = files.size
                    )
                    
                    // Erase each file using DoD 3-Pass
                    files.forEachIndexed { index, file ->
                        _formatProgress.value = _formatProgress.value.copy(
                            currentFile = file.name,
                            currentIndex = index + 1
                        )
                        
                        secureEraser.secureErase(
                            file = file.toFile(),
                            method = SecureEraser.EraseMethod.DOD_3_PASS
                        ) { passProgress ->
                            val currentPass = when {
                                passProgress <= 33 -> 1
                                passProgress <= 66 -> 2
                                else -> 3
                            }
                            
                            val overallProgress = ((index.toFloat() / files.size) * 100 + 
                                (passProgress.toFloat() / files.size)).toInt()
                            
                            _formatProgress.value = _formatProgress.value.copy(
                                currentPass = currentPass,
                                percentage = overallProgress
                            )
                        }
                    }
                }
            }
            
            // After erasing media files, perform factory reset
            performFactoryReset()
        }
    }
    
    private fun performFactoryReset() {
        deviceAdminManager.performFactoryReset()
    }
}
