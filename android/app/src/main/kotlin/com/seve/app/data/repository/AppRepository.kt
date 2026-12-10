package com.seve.app.data.repository

import com.seve.app.data.model.AppInfo
import com.seve.app.domain.scanner.AppScanner
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppRepository @Inject constructor(
    private val appScanner: AppScanner
) {
    fun scanApps(): Flow<Result<List<AppInfo>>> = flow {
        emit(appScanner.scanInstalledApps())
    }
}
