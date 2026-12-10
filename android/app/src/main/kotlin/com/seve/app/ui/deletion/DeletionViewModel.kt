package com.seve.app.ui.deletion

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.seve.app.data.model.MediaFile
import com.seve.app.data.repository.EraseRepository
import com.seve.app.domain.eraser.SecureEraser
import com.seve.app.domain.eraser.VerificationEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DeletionProgress(
    val currentFile: String = "",
    val currentFileIndex: Int = 0,
    val totalFiles: Int = 0,
    val currentPassProgress: Int = 0,
    val isDeleting: Boolean = false,
    val isComplete: Boolean = false,
    val successCount: Int = 0,
    val failureCount: Int = 0,
    val errors: List<String> = emptyList()
)

@HiltViewModel
class DeletionViewModel @Inject constructor(
    private val secureEraser: SecureEraser,
    private val verificationEngine: VerificationEngine,
    private val eraseRepository: EraseRepository
) : ViewModel() {
    
    private val _progress = MutableStateFlow(DeletionProgress())
    val progress: StateFlow<DeletionProgress> = _progress
    
    private val _selectedMethod = MutableStateFlow(SecureEraser.EraseMethod.DOD_3_PASS)
    val selectedMethod: StateFlow<SecureEraser.EraseMethod> = _selectedMethod
    
    fun setEraseMethod(method: SecureEraser.EraseMethod) {
        _selectedMethod.value = method
    }
    
    fun startDeletion(files: List<MediaFile>) {
        viewModelScope.launch {
            _progress.value = DeletionProgress(
                totalFiles = files.size,
                isDeleting = true
            )
            
            var successCount = 0
            var failureCount = 0
            val errors = mutableListOf<String>()
            
            files.forEachIndexed { index, mediaFile ->
                _progress.value = _progress.value.copy(
                    currentFile = mediaFile.name,
                    currentFileIndex = index + 1,
                    currentPassProgress = 0
                )
                
                val result = secureEraser.secureErase(
                    file = mediaFile.toFile(),
                    method = _selectedMethod.value
                ) { passProgress ->
                    _progress.value = _progress.value.copy(
                        currentPassProgress = passProgress
                    )
                }
                
                result.onSuccess { deleted ->
                    if (deleted) {
                        successCount++
                        
                        // Verify deletion
                        val verified = verificationEngine.verifyErasure(mediaFile.path)
                        
                        // Log to database
                        eraseRepository.logErasure(
                            filePath = mediaFile.path,
                            fileName = mediaFile.name,
                            fileSize = mediaFile.size,
                            method = _selectedMethod.value.displayName,
                            verified = verified
                        )
                    } else {
                        failureCount++
                        errors.add("${mediaFile.name}: Deletion failed")
                    }
                }.onFailure { error ->
                    failureCount++
                    errors.add("${mediaFile.name}: ${error.message}")
                }
            }
            
            _progress.value = _progress.value.copy(
                isDeleting = false,
                isComplete = true,
                successCount = successCount,
                failureCount = failureCount,
                errors = errors
            )
        }
    }
    
    fun reset() {
        _progress.value = DeletionProgress()
    }
}
