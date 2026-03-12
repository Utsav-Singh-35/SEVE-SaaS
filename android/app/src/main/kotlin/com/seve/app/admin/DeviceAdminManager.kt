package com.seve.app.admin

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DeviceAdminManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val devicePolicyManager: DevicePolicyManager by lazy {
        context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
    }
    
    private val componentName: ComponentName by lazy {
        ComponentName(context, SeveDeviceAdminReceiver::class.java)
    }
    
    fun isAdminActive(): Boolean {
        return devicePolicyManager.isAdminActive(componentName)
    }
    
    fun requestAdminPermission(): Intent {
        val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
        intent.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, componentName)
        intent.putExtra(
            DevicePolicyManager.EXTRA_ADD_EXPLANATION,
            "SEVE needs Device Admin permission to perform secure factory reset and wipe all data from your device."
        )
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return intent
    }
    
    fun performFactoryReset() {
        if (isAdminActive()) {
            try {
                // Wipe all data including external storage
                devicePolicyManager.wipeData(
                    DevicePolicyManager.WIPE_EXTERNAL_STORAGE or 
                    DevicePolicyManager.WIPE_RESET_PROTECTION_DATA
                )
            } catch (e: SecurityException) {
                e.printStackTrace()
                // Fallback to settings if permission denied
                openFactoryResetSettings()
            }
        } else {
            // If not admin, open settings
            openFactoryResetSettings()
        }
    }
    
    private fun openFactoryResetSettings() {
        try {
            val intent = Intent(android.provider.Settings.ACTION_SETTINGS)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
