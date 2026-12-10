package com.seve.app.ui.splash

import android.app.Activity
import android.os.Build
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.seve.app.R
import com.seve.app.util.PermissionHelper

@Composable
fun SplashScreen(
    onPermissionsGranted: () -> Unit
) {
    val context = LocalContext.current
    var videoFinished by remember { mutableStateOf(false) }
    var permissionStep by remember { mutableStateOf(PermissionStep.SPLASH) }
    var showPermissionDialog by remember { mutableStateOf(false) }

    // Media permissions launcher
    val mediaPermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val allGranted = results.values.all { it }
        if (allGranted) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !PermissionHelper.hasManageStoragePermission()) {
                permissionStep = PermissionStep.STORAGE
                showPermissionDialog = true
            } else {
                onPermissionsGranted()
            }
        } else {
            permissionStep = PermissionStep.MEDIA
            showPermissionDialog = true
        }
    }

    // MANAGE_EXTERNAL_STORAGE launcher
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

    // After video ends, proceed to permission check
    LaunchedEffect(videoFinished) {
        if (!videoFinished) return@LaunchedEffect
        when {
            PermissionHelper.hasAllPermissions(context) -> onPermissionsGranted()
            !PermissionHelper.hasMediaPermissions(context) -> {
                permissionStep = PermissionStep.MEDIA
                mediaPermissionsLauncher.launch(PermissionHelper.getRequiredMediaPermissions())
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !PermissionHelper.hasManageStoragePermission() -> {
                permissionStep = PermissionStep.STORAGE
                showPermissionDialog = true
            }
            else -> onPermissionsGranted()
        }
    }

    // Fullscreen black background
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        // ExoPlayer video view
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                val player = ExoPlayer.Builder(ctx).build().apply {
                    val uri = android.net.Uri.parse(
                        "android.resource://${ctx.packageName}/${R.raw.seve_opening}"
                    )
                    setMediaItem(MediaItem.fromUri(uri))
                    repeatMode = Player.REPEAT_MODE_OFF
                    volume = 1f
                    addListener(object : Player.Listener {
                        override fun onPlaybackStateChanged(state: Int) {
                            if (state == Player.STATE_ENDED) {
                                videoFinished = true
                            }
                        }
                    })
                    prepare()
                    playWhenReady = true
                }

                androidx.media3.ui.PlayerView(ctx).apply {
                    this.player = player
                    useController = false // hide playback controls
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            update = { /* no-op */ }
        )
    }

    // Permission explanation dialog (shown after video)
    if (showPermissionDialog) {
        AlertDialog(
            onDismissRequest = { },
            containerColor = Color(0xFF1A1A1A),
            title = {
                Text(
                    text = when (permissionStep) {
                        PermissionStep.MEDIA -> "Media Permission Required"
                        PermissionStep.STORAGE -> "All Files Access Required"
                        else -> "Permission Required"
                    },
                    color = Color.White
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
                    },
                    color = Color.Gray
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
                    Text("Exit App", color = Color.Gray)
                }
            }
        )
    }
}

enum class PermissionStep { SPLASH, MEDIA, STORAGE }
