package com.seve.app.ui.format

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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

@Composable
fun FormatScreen(
    onFormatComplete: () -> Unit,
    viewModel: FormatViewModel = hiltViewModel()
) {
    val isFormatting by viewModel.isFormatting.collectAsState()
    val formatProgress by viewModel.formatProgress.collectAsState()
    val formatType by viewModel.formatType.collectAsState()
    
    var showMediaConfirmDialog by remember { mutableStateOf(false) }
    var showDeviceConfirmDialog by remember { mutableStateOf(false) }
    
    // Track if formatting was in progress to trigger completion callback
    var wasFormatting by remember { mutableStateOf(false) }
    
    LaunchedEffect(isFormatting) {
        if (wasFormatting && !isFormatting) {
            onFormatComplete()
        }
        wasFormatting = isFormatting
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
                        text = "Securely erase all media files, then open Settings to complete factory reset manually.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.Gray
                    )
                    
                    Button(
                        onClick = { showDeviceConfirmDialog = true },
                        enabled = !isFormatting,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.Red
                        )
                    ) {
                        Text("Format Device")
                    }
                }
            }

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
                Text("This will erase all media files, then open Settings for manual factory reset. All data will be permanently lost.")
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
