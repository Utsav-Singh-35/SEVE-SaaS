package com.seve.app.ui.appmanager

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.seve.app.data.model.AppInfo
import com.seve.app.data.repository.AppRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AppManagerViewModel @Inject constructor(
    private val appRepository: AppRepository
) : ViewModel() {
    
    private val _apps = MutableStateFlow<List<AppInfo>>(emptyList())
    val apps: StateFlow<List<AppInfo>> = _apps
    
    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning
    
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery
    
    private val _showSystemApps = MutableStateFlow(false)
    val showSystemApps: StateFlow<Boolean> = _showSystemApps
    
    private val _sortBy = MutableStateFlow(SortBy.NAME)
    val sortBy: StateFlow<SortBy> = _sortBy
    
    // Filtered and sorted apps
    val filteredApps = combine(
        _apps,
        _searchQuery,
        _showSystemApps,
        _sortBy
    ) { apps, query, showSystem, sort ->
        apps
            .filter { app ->
                // Filter system apps
                if (!showSystem && app.isSystemApp) false else true
            }
            .filter { app ->
                // Filter by search query
                query.isEmpty() || 
                app.appName.contains(query, ignoreCase = true) ||
                app.packageName.contains(query, ignoreCase = true)
            }
            .let { filteredList ->
                // Sort
                when (sort) {
                    SortBy.NAME -> filteredList.sortedBy { it.appName.lowercase() }
                    SortBy.SIZE -> filteredList.sortedByDescending { it.appSize }
                    SortBy.INSTALL_DATE -> filteredList.sortedByDescending { it.installDate }
                }
            }
    }
    
    init {
        scanApps()
    }
    
    fun scanApps() {
        viewModelScope.launch {
            _isScanning.value = true
            appRepository.scanApps().collect { result ->
                result.onSuccess { appList ->
                    _apps.value = appList
                }.onFailure { error ->
                    error.printStackTrace()
                }
                _isScanning.value = false
            }
        }
    }
    
    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }
    
    fun clearSearch() {
        _searchQuery.value = ""
    }
    
    fun toggleSystemApps() {
        _showSystemApps.value = !_showSystemApps.value
    }
    
    fun setSortBy(sort: SortBy) {
        _sortBy.value = sort
    }
    
    enum class SortBy {
        NAME, SIZE, INSTALL_DATE
    }
}
