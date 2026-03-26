package com.seve.app.ui.security

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.seve.app.domain.security.AppRiskInfo
import com.seve.app.domain.security.IntegrityResult
import com.seve.app.domain.security.PlayIntegrityChecker
import com.seve.app.domain.security.SecurityAnalyzer
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SecurityAnalysisViewModel @Inject constructor(
    private val analyzer: SecurityAnalyzer,
    private val integrityChecker: PlayIntegrityChecker
) : ViewModel() {

    private val _permissionScanResults = MutableStateFlow<List<AppRiskInfo>>(emptyList())
    val permissionScanResults: StateFlow<List<AppRiskInfo>> = _permissionScanResults

    private val _sideloadedApps = MutableStateFlow<List<AppRiskInfo>>(emptyList())
    val sideloadedApps: StateFlow<List<AppRiskInfo>> = _sideloadedApps

    private val _behaviorApps = MutableStateFlow<List<AppRiskInfo>>(emptyList())
    val behaviorApps: StateFlow<List<AppRiskInfo>> = _behaviorApps

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading

    private val _integrityResult = MutableStateFlow<IntegrityResult?>(null)
    val integrityResult: StateFlow<IntegrityResult?> = _integrityResult

    private val _isCheckingIntegrity = MutableStateFlow(false)
    val isCheckingIntegrity: StateFlow<Boolean> = _isCheckingIntegrity

    fun runPermissionScan() {
        viewModelScope.launch {
            _isLoading.value = true
            _permissionScanResults.value = analyzer.analyzeAllApps()
            _isLoading.value = false
        }
    }

    fun runSideloadScan() {
        viewModelScope.launch {
            _isLoading.value = true
            _sideloadedApps.value = analyzer.analyzeSideloadedApps()
            _isLoading.value = false
        }
        checkPlayIntegrity()
    }

    fun runBehaviorScan() {
        viewModelScope.launch {
            _isLoading.value = true
            _behaviorApps.value = analyzer.analyzeBehaviorApps()
            _isLoading.value = false
        }
    }

    fun checkPlayIntegrity() {
        viewModelScope.launch {
            _isCheckingIntegrity.value = true
            _integrityResult.value = integrityChecker.checkIntegrity()
            _isCheckingIntegrity.value = false
        }
    }
}
