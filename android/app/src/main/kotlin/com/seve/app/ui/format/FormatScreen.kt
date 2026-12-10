package com.seve.app.ui.format

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.CheckCircle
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun FormatScreen(
    onFormatComplete: () -> Unit,
    viewModel: FormatViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val isFormatting by viewModel.isFormatting.collectAsState()
    val formatProgress by viewModel.formatProgress.collectAsState()
    val formatType by viewModel.formatType.collectAsState()
    val isDeviceAdmin by viewModel.isDeviceAdmin.collectAsState()
    val eraseLogs by viewModel.eraseLogs.collectAsState()
    val certificateResult by viewModel.certificateResult.collectAsState()
    val isBuildingCertificate by viewModel.isBuildingCertificate.collectAsState()

    var showMediaConfirmDialog by remember { mutableStateOf(false) }
    var showDeviceConfirmDialog by remember { mutableStateOf(false) }
    var showAdminRequiredDialog by remember { mutableStateOf(false) }
    var showClearHistoryDialog by remember { mutableStateOf(false) }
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
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Text("Format", style = MaterialTheme.typography.headlineMedium, color = Color.White, fontWeight = FontWeight.Bold)
                Text("Securely erase media files or format device", style = MaterialTheme.typography.bodyMedium, color = Color.Gray)
                Spacer(modifier = Modifier.height(8.dp))
            }

            // Format All Media card
            item {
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
            }

            // Format Android Device card
            item {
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
                                if (!viewModel.isAdminActiveNow()) showAdminRequiredDialog = true
                                else showDeviceConfirmDialog = true
                            },
                            enabled = !isFormatting,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(50.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color.Red)
                        ) { Text("Format Device", fontWeight = FontWeight.Bold) }
                    }
                }
            }

            // Progress card
            if (isFormatting) {
                item {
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

            // Certificate building indicator
            if (isBuildingCertificate) {
                item {
                    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1A1A))) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.Red, strokeWidth = 2.dp)
                            Text("Generating cryptographic certificate...", color = Color.Gray, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }

            // Certificate ready card
            certificateResult?.let { cert ->
                item {
                    CertificateDownloadCard(
                        onDownloadSummary = {
                            val intent = Intent(Intent.ACTION_VIEW).apply {
                                setDataAndType(cert.summaryUri, "application/pdf")
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(intent)
                        },
                        onDownloadFileList = {
                            val intent = Intent(Intent.ACTION_VIEW).apply {
                                setDataAndType(cert.fileListUri, "application/pdf")
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(intent)
                        },
                        onDismiss = { viewModel.dismissCertificate() }
                    )
                }
            }

            // Erase History header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Erase History", style = MaterialTheme.typography.titleLarge, color = Color.White, fontWeight = FontWeight.Bold)
                        Text("${eraseLogs.size} records · ${eraseLogs.sumOf { it.fileSize }.formatSize()} erased",
                            style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (eraseLogs.isNotEmpty()) {
                            TextButton(onClick = { viewModel.generateCertificate() }, enabled = !isBuildingCertificate) {
                                Icon(Icons.Default.Shield, contentDescription = null, tint = Color(0xFF4CAF50), modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Certificate", color = Color(0xFF4CAF50), style = MaterialTheme.typography.bodySmall)
                            }
                            TextButton(onClick = { showClearHistoryDialog = true }) {
                                Text("Clear All", color = Color.Red, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }

            if (eraseLogs.isEmpty()) {
                item {
                    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1A1A))) {
                        Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                            Text("No erase history yet", color = Color.Gray, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            } else {
                items(eraseLogs) { log ->
                    EraseLogCard(log = log)
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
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

    // Clear history confirm
    if (showClearHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showClearHistoryDialog = false },
            containerColor = Color(0xFF1A1A1A),
            title = { Text("Clear Erase History?", color = Color.White, fontWeight = FontWeight.Bold) },
            text = { Text("This will permanently delete all audit log entries. The actual files are already erased.", color = Color.Gray) },
            confirmButton = {
                Button(
                    onClick = { showClearHistoryDialog = false; viewModel.clearEraseHistory() },
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Red)
                ) { Text("Clear") }
            },
            dismissButton = {
                TextButton(onClick = { showClearHistoryDialog = false }) { Text("Cancel", color = Color.Gray) }
            }
        )
    }
}

@Composable
private fun CertificateDownloadCard(
    onDownloadSummary: () -> Unit,
    onDownloadFileList: () -> Unit,
    onDismiss: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF0D2A0D)),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Shield, contentDescription = null, tint = Color(0xFF4CAF50), modifier = Modifier.size(20.dp))
                    Text("Certificate Ready", color = Color(0xFF4CAF50), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                TextButton(onClick = onDismiss) {
                    Text("Dismiss", color = Color.Gray, style = MaterialTheme.typography.bodySmall)
                }
            }
            Text(
                "Two cryptographically signed PDFs have been saved to Downloads/SEVE/",
                color = Color.Gray,
                style = MaterialTheme.typography.bodySmall
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onDownloadSummary,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1B5E20))
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Summary PDF", style = MaterialTheme.typography.bodySmall)
                }
                Button(
                    onClick = onDownloadFileList,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1B5E20))
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Files List PDF", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

private fun Long.formatSize(): String {
    if (this < 1024) return "${this} B"
    if (this < 1024 * 1024) return "${"%.1f".format(this / 1024.0)} KB"
    if (this < 1024 * 1024 * 1024) return "${"%.1f".format(this / (1024.0 * 1024))} MB"
    return "${"%.2f".format(this / (1024.0 * 1024 * 1024))} GB"
}

@Composable
private fun EraseLogCard(log: com.seve.app.data.database.EraseLogEntity) {
    val dateStr = remember(log.timestamp) {
        SimpleDateFormat("MMM dd, yyyy  HH:mm", Locale.getDefault()).format(Date(log.timestamp))
    }
    val isSuccess = log.status == "SUCCESS"

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1A1A))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Status icon
            Icon(
                imageVector = if (isSuccess) Icons.Default.CheckCircle else Icons.Default.Warning,
                contentDescription = null,
                tint = if (isSuccess) Color(0xFF4CAF50) else Color(0xFFE53935),
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(log.fileName, color = Color.White, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Text(dateStr, color = Color.Gray, style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(log.fileSize.formatSize(), color = Color.Gray, style = MaterialTheme.typography.bodySmall)
                    Text("·", color = Color.Gray, style = MaterialTheme.typography.bodySmall)
                    Text(log.eraseMethod, color = Color(0xFFFF9800), style = MaterialTheme.typography.bodySmall)
                    Text("·", color = Color.Gray, style = MaterialTheme.typography.bodySmall)
                    Text("${log.passCount} pass${if (log.passCount > 1) "es" else ""}", color = Color.Gray, style = MaterialTheme.typography.bodySmall)
                }
            }
            // Status badge
            Surface(
                color = if (isSuccess) Color(0xFF1B3A1B) else Color(0xFF3A1B1B),
                shape = RoundedCornerShape(4.dp)
            ) {
                Text(
                    log.status,
                    color = if (isSuccess) Color(0xFF4CAF50) else Color(0xFFE53935),
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
    }
}
