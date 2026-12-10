package com.seve.app.ui.appmanager

import android.app.AppOpsManager
import android.content.Context
import android.os.Build
import android.os.Process
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.seve.app.data.model.AppInfo
import com.seve.app.data.repository.AppRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AppManagerViewModel @Inject constructor(
    private val appRepository: AppRepository,
    @ApplicationContext private val context: Context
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

    private val _hasUsageAccess = MutableStateFlow(checkUsageAccess())
    val hasUsageAccess: StateFlow<Boolean> = _hasUsageAccess

    fun checkUsageAccess(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun refreshUsageAccessState() {
        val granted = checkUsageAccess()
        _hasUsageAccess.value = granted
        // Re-scan so storage values are populated with real data
        if (granted) scanApps()
    }
    
    // Filtered and sorted apps
    val filteredApps = combine(
        _apps,
        _searchQuery,
        _showSystemApps,
        _sortBy
    ) { apps, query, showSystem, sort ->
        apps
            .filter { app -> if (!showSystem && app.isSystemApp) false else true }
            .filter { app ->
                query.isEmpty() ||
                app.appName.contains(query, ignoreCase = true) ||
                app.packageName.contains(query, ignoreCase = true)
            }
            .let { filteredList ->
                when (sort) {
                    SortBy.NAME -> filteredList.sortedBy { it.appName.lowercase() }
                    SortBy.SIZE_HIGH -> filteredList.sortedByDescending { it.totalStorageBytes }
                    SortBy.SIZE_LOW -> filteredList.sortedBy { it.totalStorageBytes }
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
        NAME, SIZE_HIGH, SIZE_LOW, INSTALL_DATE
    }
}
