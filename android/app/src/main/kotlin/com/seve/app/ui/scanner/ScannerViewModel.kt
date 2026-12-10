package com.seve.app.ui.scanner

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.seve.app.data.model.MediaFile
import com.seve.app.data.repository.FileRepository
import com.seve.app.domain.security.SecurityAnalyzer
import com.seve.app.domain.system.SystemInfoProvider
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ScannerViewModel @Inject constructor(
    private val fileRepository: FileRepository,
    private val systemInfoProvider: SystemInfoProvider,
    private val securityAnalyzer: SecurityAnalyzer
) : ViewModel() {
    
    private val _mediaFiles = MutableStateFlow<List<MediaFile>>(emptyList())
    val mediaFiles: StateFlow<List<MediaFile>> = _mediaFiles
    
    private val _selectedFiles = MutableStateFlow<List<MediaFile>>(emptyList())
    val selectedFiles: StateFlow<List<MediaFile>> = _selectedFiles
    
    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning
    
    private val _storageInfo = MutableStateFlow<SystemInfoProvider.StorageInfo?>(null)
    val storageInfo: StateFlow<SystemInfoProvider.StorageInfo?> = _storageInfo
    
    private val _memoryInfo = MutableStateFlow<SystemInfoProvider.MemoryInfo?>(null)
    val memoryInfo: StateFlow<SystemInfoProvider.MemoryInfo?> = _memoryInfo
    
    // Search and filter
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery
    
    private val _selectedFilter = MutableStateFlow<MediaFile.Type?>(null)
    val selectedFilter: StateFlow<MediaFile.Type?> = _selectedFilter
    
    private val _selectedDocumentFilter = MutableStateFlow<MediaFile.DocumentType?>(null)
    val selectedDocumentFilter: StateFlow<MediaFile.DocumentType?> = _selectedDocumentFilter
    
    private val _showTrashOnly = MutableStateFlow(false)
    val showTrashOnly: StateFlow<Boolean> = _showTrashOnly

    // Threat score: 0 = safe, 100 = critical
    private val _threatScore = MutableStateFlow<Int?>(null)
    val threatScore: StateFlow<Int?> = _threatScore

    fun computeThreatScore() {
        viewModelScope.launch {
            _threatScore.value = null  // show "Analyzing..." while computing
            val apps = try { securityAnalyzer.analyzeAllApps() } catch (e: Exception) { return@launch }
            if (apps.isEmpty()) { _threatScore.value = 0; return@launch }
            // Only consider medium (suspicious) and dangerous apps — ignore safe ones
            val riskApps = apps.filter {
                it.riskLevel == com.seve.app.domain.security.RiskLevel.SUSPICIOUS ||
                it.riskLevel == com.seve.app.domain.security.RiskLevel.DANGEROUS
            }
            if (riskApps.isEmpty()) { _threatScore.value = 0; return@launch }
            val avg = riskApps.map { it.riskScore }.average().takeIf { !it.isNaN() } ?: 0.0
            _threatScore.value = avg.toInt().coerceIn(0, 100)
        }
    }
    
    // Filtered files based on search and filter
    val filteredFiles = combine(
        _mediaFiles,
        _searchQuery,
        _selectedFilter,
        _selectedDocumentFilter,
        _showTrashOnly
    ) { files, query, filter, docFilter, trashOnly ->
        files
            .filter { file ->
                // Apply trash filter
                if (trashOnly) {
                    file.isTrashed  // Show only trashed files
                } else {
                    !file.isTrashed  // Show only non-trashed files
                }
            }
            .filter { file ->
                // Apply type filter
                filter == null || file.type == filter
            }
            .filter { file ->
                // Apply document subtype filter
                if (filter == MediaFile.Type.DOCUMENT && docFilter != null) {
                    file.getDocumentType() == docFilter
                } else {
                    true
                }
            }
            .filter { file ->
                // Apply search query
                query.isEmpty() || file.name.contains(query, ignoreCase = true)
            }
    }
    
    init {
        refreshSystemInfo()
        computeThreatScore()
    }
    
    fun refreshSystemInfo() {
        viewModelScope.launch {
            _storageInfo.value = systemInfoProvider.getStorageInfo()
            _memoryInfo.value = systemInfoProvider.getMemoryInfo()
        }
    }
    
    fun scanMedia() {
        viewModelScope.launch {
            _isScanning.value = true
            fileRepository.scanMedia().collect { result ->
                result.onSuccess { files ->
                    _mediaFiles.value = files
                }.onFailure { error ->
                    // Handle error
                    error.printStackTrace()
                }
                _isScanning.value = false
            }
            // Refresh system info after scan
            refreshSystemInfo()
        }
    }
    
    fun toggleSelection(file: MediaFile) {
        val currentSelection = _selectedFiles.value.toMutableList()
        if (currentSelection.contains(file)) {
            currentSelection.remove(file)
        } else {
            currentSelection.add(file)
        }
        _selectedFiles.value = currentSelection
    }
    
    fun clearSelection() {
        _selectedFiles.value = emptyList()
    }
    
    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }
    
    fun setFilter(type: MediaFile.Type?) {
        _selectedFilter.value = type
        // Clear document filter when changing main filter
        if (type != MediaFile.Type.DOCUMENT) {
            _selectedDocumentFilter.value = null
        }
    }
    
    fun setDocumentFilter(docType: MediaFile.DocumentType?) {
        _selectedDocumentFilter.value = docType
    }
    
    fun setShowTrashOnly(showTrash: Boolean) {
        _showTrashOnly.value = showTrash
    }
    
    fun clearSearch() {
        _searchQuery.value = ""
    }
    
    fun selectAllFiltered() {
        viewModelScope.launch {
            val files = filteredFiles.first()
            _selectedFiles.value = files
        }
    }
    
    fun deselectAll() {
        _selectedFiles.value = emptyList()
    }

    /** Instantly removes files from the in-memory list after deletion */
    fun removeFiles(files: List<MediaFile>) {
        _mediaFiles.value = _mediaFiles.value.filterNot { it in files }
    }
}
