package com.seve.app.ui.format

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel

@Composable
fun FormatScreen(
    viewModel: FormatViewModel = hiltViewModel()
) {
    val isFormatting by viewModel.isFormatting.collectAsState()
    val formatProgress by viewModel.formatProgress.collectAsState()
    val formatType by viewModel.formatType.collectAsState()
    val isDeviceAdmin by viewModel.isDeviceAdmin.collectAsState()
    
    var showMediaConfirmDialog by remember { mutableStateOf(false) }
    var showDeviceConfirmDialog by remember { mutableStateOf(false) }
    
    val adminLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            viewModel.checkDeviceAdminStatus()
        }
    }
    
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "Format",
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
            
            Text(
                text = "Securely erase media files or format device",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.Gray
            )
            
            Spacer(modifier = Modifier.height(8.dp))
            
            // Device Admin Status Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = if (isDeviceAdmin) Color(0xFF1B5E20) else Color(0xFF1A1A1A)
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = null,
                            tint = if (isDeviceAdmin) Color.Green else Color.Gray
                        )
                        Text(
                            text = "Device Admin Status",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    
                    Text(
                        text = if (isDeviceAdmin) 
                            "✓ Device Admin Enabled - Can perform factory reset" 
                        else 
                            "Device Admin Required - Enable to perform factory reset",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isDeviceAdmin) Color.Green else Color.Gray
                    )
                    
                    if (!isDeviceAdmin) {
                        Button(
                            onClick = {
                                adminLauncher.launch(viewModel.requestDeviceAdmin())
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF2196F3)
                            )
                        ) {
                            Text("Enable Device Admin")
                        }
                    }
                }
            }
            
            // Format All Media Section
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = Color(0xFF1A1A1A)
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = null,
                            tint = Color.Red
                        )
                        Text(
                            text = "Format All Media",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    
                    Text(
                        text = "Securely erase all media files (photos, videos, audio, documents) using DoD 3-Pass overwrite method.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.Gray
                    )
                    
                    Button(
                        onClick = { showMediaConfirmDialog = true },
                        enabled = !isFormatting,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.Red
                        )
                    ) {
                        Text("Format All Media Files")
                    }
                }
            }
            
            // Format Device Section
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = Color(0xFF1A1A1A)
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = Color.Red
                        )
                        Text(
                            text = "Format Android Device",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    
                    Text(
                        text = if (isDeviceAdmin)
                            "Securely erase all media files and perform automatic factory reset."
                        else
                            "Enable Device Admin above to perform automatic factory reset.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.Gray
                    )
                    
                    Button(
                        onClick = { 
                            if (isDeviceAdmin) {
                                showDeviceConfirmDialog = true
                            } else {
                                adminLauncher.launch(viewModel.requestDeviceAdmin())
                            }
                        },
                        enabled = !isFormatting,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isDeviceAdmin) Color.Red else Color(0xFF2196F3)
                        )
                    ) {
                        Text(if (isDeviceAdmin) "Format Device" else "Enable Admin First")
                    }
                }
            }
            
            // Progress Section
            if (isFormatting) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = Color(0xFF1A1A1A)
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = formatType,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        
                        LinearProgressIndicator(
                            progress = formatProgress.percentage / 100f,
                            modifier = Modifier.fillMaxWidth(),
                            color = Color.Red
                        )
                        
                        Text(
                            text = "${formatProgress.percentage}%",
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color.White
                        )
                        
                        if (formatProgress.currentFile.isNotEmpty()) {
                            Text(
                                text = "File: ${formatProgress.currentFile}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.Gray
                            )
                            
                            Text(
                                text = "Progress: ${formatProgress.currentIndex}/${formatProgress.totalFiles}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.Gray
                            )
                            
                            Text(
                                text = "Pass: ${formatProgress.currentPass}/3",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.Gray
                            )
                        }
                        
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = Color.Red,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Do not turn off device during formatting",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.Red
                            )
                        }
                    }
                }
            }
        }
    }
    
    // Confirmation Dialogs
    if (showMediaConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showMediaConfirmDialog = false },
            title = { Text("Format All Media?") },
            text = {
                Text("This will permanently erase all media files using DoD 3-Pass overwrite. This action cannot be undone.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showMediaConfirmDialog = false
                        viewModel.startFormatAllMedia()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.Red
                    )
                ) {
                    Text("Format")
                }
            },
            dismissButton = {
                TextButton(onClick = { showMediaConfirmDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
    
    if (showDeviceConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showDeviceConfirmDialog = false },
            title = { Text("Format Device?") },
            text = {
                Text("This will erase all media files and perform automatic factory reset. All data will be permanently lost. Device will restart.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeviceConfirmDialog = false
                        viewModel.startFormatDevice()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.Red
                    )
                ) {
                    Text("Proceed")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeviceConfirmDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
