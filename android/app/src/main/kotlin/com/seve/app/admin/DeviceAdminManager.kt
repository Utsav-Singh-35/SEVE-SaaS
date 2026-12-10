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
        // Do NOT add FLAG_ACTIVITY_NEW_TASK — the launcher handles the activity context
        return intent
    }
    
    fun performFactoryReset() {
        // Do NOT re-check isAdminActive() here — caller already verified it.
        // Calling wipeData() directly; if admin was revoked between check and call,
        // the SecurityException catch will handle it gracefully.
        try {
            devicePolicyManager.wipeData(0)
        } catch (e: SecurityException) {
            android.util.Log.e("DeviceAdminManager", "wipeData(0) failed: ${e.message}")
            openFactoryResetSettings()
        } catch (e: Exception) {
            android.util.Log.e("DeviceAdminManager", "wipeData unexpected error: ${e.message}")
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
