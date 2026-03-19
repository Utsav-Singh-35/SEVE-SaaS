package com.seve.app.ui.splash

import android.app.Activity
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.seve.app.R
import com.seve.app.util.PermissionHelper
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(
    onPermissionsGranted: () -> Unit
) {
    val context = LocalContext.current
    var permissionStep by remember { mutableStateOf(PermissionStep.SPLASH) }
    var showPermissionDialog by remember { mutableStateOf(false) }

    // Media permissions launcher
    val mediaPermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val allGranted = results.values.all { it }
        if (allGranted) {
            // Media granted — now check if we also need MANAGE_EXTERNAL_STORAGE (Android 11+)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !PermissionHelper.hasManageStoragePermission()) {
                permissionStep = PermissionStep.STORAGE
                showPermissionDialog = true
            } else {
                // All done
                onPermissionsGranted()
            }
        } else {
            // Media denied — show explanation dialog
            permissionStep = PermissionStep.MEDIA
            showPermissionDialog = true
        }
    }

    // MANAGE_EXTERNAL_STORAGE launcher (Android 11+ only)
    val storagePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        if (PermissionHelper.hasManageStoragePermission()) {
            onPermissionsGranted()
        } else {
            permissionStep = PermissionStep.STORAGE
            showPermissionDialog = true
        }
    }

    // On first launch, check what's already granted and skip what we can
    LaunchedEffect(Unit) {
        delay(1500) // Splash display time

        when {
            // Everything already granted → go straight to app
            PermissionHelper.hasAllPermissions(context) -> {
                onPermissionsGranted()
            }
            // Media not granted yet → request media first
            !PermissionHelper.hasMediaPermissions(context) -> {
                permissionStep = PermissionStep.MEDIA
                mediaPermissionsLauncher.launch(PermissionHelper.getRequiredMediaPermissions())
            }
            // Media granted but MANAGE_EXTERNAL_STORAGE missing (Android 11+)
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !PermissionHelper.hasManageStoragePermission() -> {
                permissionStep = PermissionStep.STORAGE
                showPermissionDialog = true
            }
            else -> onPermissionsGranted()
        }
    }

    // UI
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp),
            modifier = Modifier.padding(32.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.seve_logo),
                contentDescription = "SEVE Logo",
                modifier = Modifier.size(120.dp),
                contentScale = ContentScale.Fit
            )
            Text(
                text = "SEVE",
                style = MaterialTheme.typography.displayLarge.copy(fontWeight = FontWeight.Bold),
                color = Color.White
            )
            Text(
                text = "Secure Erase Verification Engine",
                style = MaterialTheme.typography.titleMedium,
                color = Color.Gray,
                textAlign = TextAlign.Center
            )
            if (permissionStep == PermissionStep.SPLASH) {
                Spacer(modifier = Modifier.height(32.dp))
                CircularProgressIndicator(color = Color.Red, modifier = Modifier.size(48.dp))
            } else {
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = when (permissionStep) {
                        PermissionStep.MEDIA -> "Requesting media permissions..."
                        PermissionStep.STORAGE -> "Requesting storage permission..."
                        else -> ""
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.Gray,
                    textAlign = TextAlign.Center
                )
            }
        }
    }

    // Permission explanation dialog
    if (showPermissionDialog) {
        AlertDialog(
            onDismissRequest = { },
            title = {
                Text(
                    text = when (permissionStep) {
                        PermissionStep.MEDIA -> "Media Permission Required"
                        PermissionStep.STORAGE -> "All Files Access Required"
                        else -> "Permission Required"
                    }
                )
            },
            text = {
                Text(
                    text = when (permissionStep) {
                        PermissionStep.MEDIA ->
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
                                "SEVE needs access to Photos, Videos and Audio to scan and securely delete them."
                            else
                                "SEVE needs storage access to scan and securely delete media files."
                        PermissionStep.STORAGE ->
                            "SEVE needs 'All Files Access' to securely overwrite and delete files.\n\nTap Allow → find SEVE → enable the toggle."
                        else -> "SEVE needs permissions to function."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showPermissionDialog = false
                        when (permissionStep) {
                            PermissionStep.MEDIA ->
                                mediaPermissionsLauncher.launch(PermissionHelper.getRequiredMediaPermissions())
                            PermissionStep.STORAGE ->
                                storagePermissionLauncher.launch(PermissionHelper.createManageStorageIntent(context))
                            else -> {}
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Red)
                ) {
                    Text("Grant Permission")
                }
            },
            dismissButton = {
                TextButton(onClick = { (context as? Activity)?.finish() }) {
                    Text("Exit App")
                }
            }
        )
    }
}

enum class PermissionStep { SPLASH, MEDIA, STORAGE }
