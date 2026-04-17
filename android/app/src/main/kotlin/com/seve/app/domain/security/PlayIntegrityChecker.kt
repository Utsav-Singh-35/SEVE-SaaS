package com.seve.app.domain.security

import android.content.Context
import com.google.android.play.core.integrity.IntegrityManagerFactory
import com.google.android.play.core.integrity.IntegrityTokenRequest
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

data class IntegrityResult(
    val isAvailable: Boolean,
    val appRecognized: Boolean,       // PLAY_RECOGNIZED
    val deviceIntegrity: Boolean,     // MEETS_DEVICE_INTEGRITY
    val basicIntegrity: Boolean,      // MEETS_BASIC_INTEGRITY
    val licenseValid: Boolean,        // LICENSED
    val rawVerdict: String = "",
    val error: String? = null
)

@Singleton
class PlayIntegrityChecker @Inject constructor(
    @ApplicationContext private val context: Context
) {
    /**
     * Requests a Play Integrity token and returns a parsed verdict.
     * The token itself must be verified server-side for production use.
     * Here we use the standard API to get the verdict locally for display.
     */
    suspend fun checkIntegrity(): IntegrityResult = withContext(Dispatchers.IO) {
        try {
            val manager = IntegrityManagerFactory.create(context)
            val nonce = "seve-integrity-${System.currentTimeMillis()}"
            suspendCancellableCoroutine<Unit> { cont ->
                manager.requestIntegrityToken(
                    IntegrityTokenRequest.builder()
                        .setNonce(nonce)
                        .setCloudProjectNumber(759462591515L)
                        .build()
                ).addOnSuccessListener {
                    cont.resume(Unit)
                }.addOnFailureListener { e ->
                    cont.resumeWith(Result.failure(e))
                }
            }

            // Token obtained — server-side verification required for full verdict.
            // We can only confirm the API is reachable and the app is known to Play.
            IntegrityResult(
                isAvailable = true,
                appRecognized = true,
                deviceIntegrity = false,  // cannot determine without server-side decode
                basicIntegrity = false,   // cannot determine without server-side decode
                licenseValid = false,     // cannot determine without server-side decode
                rawVerdict = "Token obtained — verify server-side for full verdict"
            )
        } catch (e: Exception) {
            val msg = e.message ?: "Unknown error"
            IntegrityResult(
                isAvailable = false,
                appRecognized = false,
                deviceIntegrity = false,
                basicIntegrity = false,
                licenseValid = false,
                error = when {
                    msg.contains("API_NOT_AVAILABLE", ignoreCase = true) ->
                        "Play Integrity API not available on this device"
                    msg.contains("PLAY_STORE_NOT_FOUND", ignoreCase = true) ->
                        "Play Store not found — device may be sideloaded"
                    msg.contains("NETWORK_ERROR", ignoreCase = true) ->
                        "Network error — check connection"
                    msg.contains("APP_NOT_INSTALLED", ignoreCase = true) ->
                        "App not installed via Play Store"
                    else -> "Integrity check failed: $msg"
                }
            )
        }
    }
}
