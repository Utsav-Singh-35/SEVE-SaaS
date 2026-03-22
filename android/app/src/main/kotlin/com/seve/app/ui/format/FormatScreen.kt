package com.seve.app.ui.format

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.platform.LocalLifecycleOwner

@Composable
fun FormatScreen(
    onFormatComplete: () -> Unit,
    viewModel: FormatViewModel = hiltViewModel()
) {
    val isFormatting by viewModel.isFormatting.collectAsState()
    val formatProgress by viewModel.formatProgress.collectAsState()
    val formatType by viewModel.formatType.collectAsState()
    val isDeviceAdmin by viewModel.isDeviceAdmin.collectAsState()

    var showMediaConfirmDialog by remember { mutableStateOf(false) }
    var showDeviceConfirmDialog by remember { mutableStateOf(false) }
    var showAdminRequiredDialog by remember { mutableStateOf(false) }
    var wasFormatting by remember { mutableStateOf(false) }

    // Re-check admin status on every resume (e.g. returning from Device Admin settings)
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshAdminStatus()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Launcher for Device Admin permission screen
    val adminLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { viewModel.refreshAdminStatus() }

    LaunchedEffect(isFormatting) {
        if (wasFormatting && !isFormatting) onFormatComplete()
        wasFormatting = isFormatting
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("Format", style = MaterialTheme.typography.headlineMedium, color = Color.White, fontWeight = FontWeight.Bold)
            Text("Securely erase media files or format device", style = MaterialTheme.typography.bodyMedium, color = Color.Gray)
            Spacer(modifier = Modifier.height(8.dp))

            // Format All Media card
            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1A1A))) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Delete, contentDescription = null, tint = Color.Red)
                        Text("Format All Media", style = MaterialTheme.typography.titleLarge, color = Color.White, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        "Securely erase all media files (photos, videos, audio, documents) using DoD 3-Pass overwrite method.",
                        style = MaterialTheme.typography.bodyMedium, color = Color.Gray
                    )
                    Button(
                        onClick = { showMediaConfirmDialog = true },
                        enabled = !isFormatting,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color.Red)
                    ) { Text("Format All Media Files") }
                }
            }

            // Format Android Device card
            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1A1A))) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = Color.Red)
                        Text("Format Android Device", style = MaterialTheme.typography.titleLarge, color = Color.White, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        "Securely erase all media files, then open Settings to complete factory reset manually.",
                        style = MaterialTheme.typography.bodyMedium, color = Color.Gray
                    )

                    if (!isDeviceAdmin) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF2A1A00), RoundedCornerShape(8.dp))
                                .padding(10.dp)
                        ) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFFF9800), modifier = Modifier.size(16.dp))
                            Text("Device Admin permission required", color = Color(0xFFFF9800), style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    Button(
                        onClick = {
                            if (!viewModel.isAdminActiveNow()) {
                                showAdminRequiredDialog = true
                            } else {
                                showDeviceConfirmDialog = true
                            }
                        },
                        enabled = !isFormatting,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(50.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color.Red)
                    ) {
                        Text("Format Device", fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Progress card
            if (isFormatting) {
                Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1A1A))) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(formatType, style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.Bold)
                        LinearProgressIndicator(progress = formatProgress.percentage / 100f, modifier = Modifier.fillMaxWidth(), color = Color.Red)
                        Text("${formatProgress.percentage}%", style = MaterialTheme.typography.bodyLarge, color = Color.White)
                        if (formatProgress.currentFile.isNotEmpty()) {
                            Text("File: ${formatProgress.currentFile}", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                            Text("Progress: ${formatProgress.currentIndex}/${formatProgress.totalFiles}", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                            Text("Pass: ${formatProgress.currentPass}/3", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = Color.Red, modifier = Modifier.size(16.dp))
                            Text("Do not turn off device during formatting", style = MaterialTheme.typography.bodySmall, color = Color.Red)
                        }
                    }
                }
            }
        }
    }

    // Device Admin required dialog
    if (showAdminRequiredDialog) {
        AlertDialog(
            onDismissRequest = { showAdminRequiredDialog = false },
            containerColor = Color(0xFF1A1A1A),
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Warning, contentDescription = null, tint = Color.Red)
                    Text("Device Admin Required", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Text(
                    "SEVE needs Device Admin permission to perform a factory reset.\n\nTap \"Grant\" to open the Device Admin settings, enable SEVE, then come back and tap Format Device.",
                    color = Color.Gray
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showAdminRequiredDialog = false
                        adminLauncher.launch(viewModel.getRequestAdminIntent())
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Red)
                ) { Text("Grant Permission") }
            },
            dismissButton = {
                TextButton(onClick = { showAdminRequiredDialog = false }) { Text("Cancel", color = Color.Gray) }
            }
        )
    }

    // Format All Media confirm
    if (showMediaConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showMediaConfirmDialog = false },
            containerColor = Color(0xFF1A1A1A),
            title = { Text("Format All Media?", color = Color.White, fontWeight = FontWeight.Bold) },
            text = { Text("This will permanently erase all media files using DoD 3-Pass overwrite. This action cannot be undone.", color = Color.Gray) },
            confirmButton = {
                Button(
                    onClick = { showMediaConfirmDialog = false; viewModel.startFormatAllMedia() },
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Red)
                ) { Text("Format") }
            },
            dismissButton = {
                TextButton(onClick = { showMediaConfirmDialog = false }) { Text("Cancel", color = Color.Gray) }
            }
        )
    }

    // Format Device confirm
    if (showDeviceConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showDeviceConfirmDialog = false },
            containerColor = Color(0xFF1A1A1A),
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Warning, contentDescription = null, tint = Color.Red)
                    Text("Format Device?", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            text = { Text("This will erase ALL media files then trigger a factory reset via Device Admin. All data will be permanently lost. This cannot be undone.", color = Color.Gray) },
            confirmButton = {
                Button(
                    onClick = { showDeviceConfirmDialog = false; viewModel.startFormatDevice() },
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Red)
                ) { Text("Wipe Everything") }
            },
            dismissButton = {
                TextButton(onClick = { showDeviceConfirmDialog = false }) { Text("Cancel", color = Color.Gray) }
            }
        )
    }
}
