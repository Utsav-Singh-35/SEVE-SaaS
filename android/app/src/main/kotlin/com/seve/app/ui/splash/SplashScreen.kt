package com.seve.app.ui.splash

import android.Manifest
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
    ) { permissions ->
        val allGranted = permissions.values.all { it }
        if (allGranted) {
            // Move to storage permission
            permissionStep = PermissionStep.STORAGE
            showPermissionDialog = true
        } else {
            // Show dialog explaining why permissions are needed
            permissionStep = PermissionStep.MEDIA
            showPermissionDialog = true
        }
    }
    
    // Storage permission launcher
    val storagePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        if (PermissionHelper.hasManageStoragePermission()) {
            // All permissions granted, proceed to app
            onPermissionsGranted()
        } else {
            // Show dialog explaining storage permission is needed
            showPermissionDialog = true
        }
    }
    
    // Auto-start permission flow after splash
    LaunchedEffect(Unit) {
        delay(2000) // Show splash for 2 seconds
        permissionStep = PermissionStep.MEDIA
        
        // Request media permissions
        val permissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_AUDIO
            )
        } else {
            arrayOf(
                Manifest.permission.READ_EXTERNAL_STORAGE,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            )
        }
        mediaPermissionsLauncher.launch(permissions)
    }
    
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
            // SEVE Logo
            Image(
                painter = painterResource(id = R.drawable.seve_logo),
                contentDescription = "SEVE Logo",
                modifier = Modifier.size(120.dp),
                contentScale = ContentScale.Fit
            )
            
            // SEVE Text
            Text(
                text = "SEVE",
                style = MaterialTheme.typography.displayLarge.copy(
                    fontWeight = FontWeight.Bold
                ),
                color = Color.White
            )
            
            Text(
                text = "Secure Erase Verification Engine",
                style = MaterialTheme.typography.titleMedium,
                color = Color.Gray,
                textAlign = TextAlign.Center
            )
            
            // Loading indicator during splash
            if (permissionStep == PermissionStep.SPLASH) {
                Spacer(modifier = Modifier.height(32.dp))
                CircularProgressIndicator(
                    color = Color.Red,
                    modifier = Modifier.size(48.dp)
                )
            }
            
            // Permission status
            if (permissionStep != PermissionStep.SPLASH) {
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
                        PermissionStep.MEDIA -> "Media Permissions Required"
                        PermissionStep.STORAGE -> "Storage Permission Required"
                        else -> "Permissions Required"
                    }
                )
            },
            text = {
                Text(
                    text = when (permissionStep) {
                        PermissionStep.MEDIA -> "SEVE needs access to your photos, videos, and audio files to scan and securely delete them. This is essential for the app to function."
                        PermissionStep.STORAGE -> "SEVE needs full storage access to find and delete all media files, including hidden files. This ensures complete secure deletion."
                        else -> "SEVE needs permissions to function properly."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showPermissionDialog = false
                        when (permissionStep) {
                            PermissionStep.MEDIA -> {
                                val permissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    arrayOf(
                                        Manifest.permission.READ_MEDIA_IMAGES,
                                        Manifest.permission.READ_MEDIA_VIDEO,
                                        Manifest.permission.READ_MEDIA_AUDIO
                                    )
                                } else {
                                    arrayOf(
                                        Manifest.permission.READ_EXTERNAL_STORAGE,
                                        Manifest.permission.WRITE_EXTERNAL_STORAGE
                                    )
                                }
                                mediaPermissionsLauncher.launch(permissions)
                            }
                            PermissionStep.STORAGE -> {
                                val intent = PermissionHelper.createManageStorageIntent(context)
                                storagePermissionLauncher.launch(intent)
                            }
                            else -> {}
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.Red
                    )
                ) {
                    Text("Grant Permission")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        // Close app if permissions denied
                        (context as? Activity)?.finish()
                    }
                ) {
                    Text("Exit App")
                }
            }
        )
    }
}

enum class PermissionStep {
    SPLASH,
    MEDIA,
    STORAGE
}
