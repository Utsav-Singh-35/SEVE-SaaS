package com.seve.app.ui.security

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.seve.app.domain.security.AppRiskInfo
import com.seve.app.domain.security.IntegrityResult

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SideloadedAppsScreen(
    onBack: () -> Unit,
    viewModel: SecurityAnalysisViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val apps by viewModel.sideloadedApps.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val integrityResult by viewModel.integrityResult.collectAsState()
    val isCheckingIntegrity by viewModel.isCheckingIntegrity.collectAsState()
    var selectedApp by remember { mutableStateOf<AppRiskInfo?>(null) }

    LaunchedEffect(Unit) {
        if (apps.isEmpty()) viewModel.runSideloadScan()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Sideloaded Apps") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.runSideloadScan() }) {
                        Icon(Icons.Default.Refresh, "Rescan")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Black,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White,
                    actionIconContentColor = Color.White
                )
            )
        },
        containerColor = Color.Black
    ) { padding ->
        if (isLoading) {
            Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = Color.Red)
                    Spacer(modifier = Modifier.height(16.dp))
                    Text("Detecting sideloaded apps...", color = Color.Gray)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    // Play Integrity banner
                    PlayIntegrityBanner(
                        result = integrityResult,
                        isChecking = isCheckingIntegrity,
                        onRecheck = { viewModel.checkPlayIntegrity() }
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }

                item {
                    // Info banner
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF3E2800))) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFFF9800))
                            Column {
                                Text(
                                    "${apps.size} sideloaded app(s) found",
                                    color = Color(0xFFFF9800),
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "Apps not installed from Play Store carry higher risk",
                                    color = Color.Gray,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }

                if (apps.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("✓", style = MaterialTheme.typography.displayMedium, color = Color(0xFF4CAF50))
                                Text("No sideloaded apps found", color = Color.White)
                                Text("All apps installed from Play Store", color = Color.Gray,
                                    style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                } else {
                    items(apps, key = { it.packageName }) { app ->
                        SideloadedAppCard(
                            app = app,
                            onClick = { selectedApp = app }
                        )
                    }
                }
            }
        }
    }

    selectedApp?.let { app ->
        SideloadedAppDialog(
            app = app,
            onDismiss = { selectedApp = null },
            onUninstall = {
                val intent = Intent(Intent.ACTION_DELETE).apply {
                    data = Uri.parse("package:${app.packageName}")
                }
                context.startActivity(intent)
                selectedApp = null
            },
            onOpenSettings = {
                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.parse("package:${app.packageName}")
                }
                context.startActivity(intent)
                selectedApp = null
            }
        )
    }
}

@Composable
fun SideloadedAppCard(app: AppRiskInfo, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1A1A))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.Warning,
                contentDescription = null,
                tint = Color(0xFFFF9800),
                modifier = Modifier.size(36.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(app.appName, color = Color.White, fontWeight = FontWeight.Medium)
                Text(app.packageName, color = Color.Gray, style = MaterialTheme.typography.bodySmall)
                Text(
                    "Source: ${app.installSource ?: "Unknown / Sideloaded"}",
                    color = Color(0xFFFF9800),
                    style = MaterialTheme.typography.bodySmall
                )
            }
            RiskBadge(app.riskLevel)
        }
    }
}

@Composable
fun SideloadedAppDialog(
    app: AppRiskInfo,
    onDismiss: () -> Unit,
    onUninstall: () -> Unit,
    onOpenSettings: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1A1A1A),
        title = {
            Text(app.appName, color = Color.White, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DetailItem("Package", app.packageName)
                DetailItem("Install Source", app.installSource ?: "Unknown (Sideloaded)")
                DetailItem("Risk Score", "${app.riskScore}")
                DetailItem("Dangerous Permissions", "${app.dangerousPermissions.size}")
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "This app was not installed from the Play Store. " +
                    "Sideloaded apps bypass Google's security checks and may be malicious.",
                    color = Color.Gray,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onOpenSettings) {
                    Text("Settings", color = Color.White)
                }
                TextButton(onClick = onUninstall) {
                    Text("Uninstall", color = Color.Red)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = Color.Gray) }
        }
    )
}

@Composable
fun DetailItem(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = Color.Gray, style = MaterialTheme.typography.bodySmall)
        Text(value, color = Color.White, style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium)
    }
}

@Composable
fun PlayIntegrityBanner(
    result: IntegrityResult?,
    isChecking: Boolean,
    onRecheck: () -> Unit
) {
    val (bgColor, iconTint, title, subtitle) = when {
        isChecking || result == null ->
            listOf(Color(0xFF1A1A2E), Color(0xFF9E9E9E), "Checking Play Integrity...", "Verifying device & app authenticity")
        result.error != null ->
            listOf(Color(0xFF2A0000), Color(0xFFE53935), "Integrity Check Failed", result.error)
        result.isAvailable && result.appRecognized ->
            listOf(Color(0xFF001A00), Color(0xFF4CAF50), "Play Integrity: Token Obtained", "App reachable via Play · Full verdict requires server verification")
        else ->
            listOf(Color(0xFF2A1A00), Color(0xFFFF9800), "Integrity: Partial", "Some checks could not be verified")
    }

    Card(colors = CardDefaults.cardColors(containerColor = bgColor as Color)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isChecking) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    color = Color(0xFF9E9E9E),
                    strokeWidth = 2.dp
                )
            } else {
                Icon(
                    imageVector = if (result?.error != null || result?.isAvailable == false)
                        Icons.Default.Warning
                    else
                        Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = iconTint as Color,
                    modifier = Modifier.size(24.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    title as String,
                    color = iconTint as Color,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    subtitle as String,
                    color = Color.Gray,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            if (!isChecking) {
                IconButton(onClick = onRecheck, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Refresh, contentDescription = "Recheck", tint = Color.Gray, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}
