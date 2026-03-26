package com.seve.app.ui.security

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import com.seve.app.domain.security.AppRiskInfo
import com.seve.app.domain.security.PermissionRisk
import com.seve.app.domain.security.RiskLevel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PermissionScannerScreen(
    onBack: () -> Unit,
    viewModel: SecurityAnalysisViewModel = hiltViewModel()
) {
    val results by viewModel.permissionScanResults.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    var selectedApp by remember { mutableStateOf<AppRiskInfo?>(null) }
    var showSystemApps by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    val displayedResults = remember(results, showSystemApps, searchQuery) {
        results
            .filter { if (showSystemApps) true else !it.isSystemApp }
            .filter {
                searchQuery.isBlank() ||
                it.appName.contains(searchQuery, ignoreCase = true) ||
                it.packageName.contains(searchQuery, ignoreCase = true)
            }
    }

    LaunchedEffect(Unit) {
        if (results.isEmpty()) viewModel.runPermissionScan()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Permission Scanner") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.runPermissionScan() }) {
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
                    Text("Analyzing app permissions...", color = Color.Gray)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Search bar
                item {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Search apps...", color = Color.Gray) },
                        leadingIcon = {
                            Icon(Icons.Default.Search, contentDescription = null, tint = Color.Gray)
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear", tint = Color.Gray)
                                }
                            }
                        },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color.Red,
                            unfocusedBorderColor = Color(0xFF333333),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            cursorColor = Color.Red
                        ),
                        shape = MaterialTheme.shapes.medium
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }

                // Summary header
                item {
                    val dangerous = displayedResults.count { it.riskLevel == RiskLevel.DANGEROUS }
                    val suspicious = displayedResults.count { it.riskLevel == RiskLevel.SUSPICIOUS }
                    val safe = displayedResults.count { it.riskLevel == RiskLevel.SAFE }
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1A1A))) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceAround
                        ) {
                            RiskSummaryColumn("Dangerous", dangerous, Color.Red)
                            RiskSummaryColumn("Suspicious", suspicious, Color(0xFFFF9800))
                            RiskSummaryColumn("Safe", safe, Color(0xFF4CAF50))
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }

                // System apps toggle
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1A1A))) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    "Show System Apps",
                                    color = Color.White,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    "${displayedResults.size} apps shown",
                                    color = Color.Gray,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            Switch(
                                checked = showSystemApps,
                                onCheckedChange = { showSystemApps = it },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = Color.Red,
                                    uncheckedThumbColor = Color.Gray,
                                    uncheckedTrackColor = Color(0xFF333333)
                                )
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                }

                items(displayedResults, key = { it.packageName }) { app ->
                    AppRiskCard(app = app, onClick = { selectedApp = app })
                }
            }
        }
    }

    selectedApp?.let { app ->
        AppPermissionDetailSheet(app = app, onDismiss = { selectedApp = null })
    }
}

@Composable
fun RiskSummaryColumn(label: String, count: Int, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = "$count",
            style = MaterialTheme.typography.headlineMedium,
            color = color,
            fontWeight = FontWeight.Bold
        )
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = Color.Gray)
    }
}

@Composable
fun AppRiskCard(app: AppRiskInfo, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1A1A))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Risk score circle
            Surface(
                shape = MaterialTheme.shapes.small,
                color = when (app.riskLevel) {
                    RiskLevel.DANGEROUS -> Color(0xFF3E0000)
                    RiskLevel.SUSPICIOUS -> Color(0xFF3E2800)
                    RiskLevel.SAFE -> Color(0xFF003E00)
                },
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "${app.riskScore}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = when (app.riskLevel) {
                            RiskLevel.DANGEROUS -> Color.Red
                            RiskLevel.SUSPICIOUS -> Color(0xFFFF9800)
                            RiskLevel.SAFE -> Color(0xFF4CAF50)
                        }
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = app.appName,
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = app.packageName,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.Gray
                )
                if (app.dangerousPermissions.isNotEmpty()) {
                    Text(
                        text = "${app.dangerousPermissions.size} risky permission(s)",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFFF9800)
                    )
                }
            }

            RiskBadge(app.riskLevel)
        }
    }
}

@Composable
fun RiskBadge(level: RiskLevel) {
    val (text, bg, fg) = when (level) {
        RiskLevel.DANGEROUS -> Triple("DANGER", Color(0xFF3E0000), Color.Red)
        RiskLevel.SUSPICIOUS -> Triple("SUSPECT", Color(0xFF3E2800), Color(0xFFFF9800))
        RiskLevel.SAFE -> Triple("SAFE", Color(0xFF003E00), Color(0xFF4CAF50))
    }
    Surface(color = bg, shape = MaterialTheme.shapes.small) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppPermissionDetailSheet(app: AppRiskInfo, onDismiss: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1A1A1A),
        title = {
            Column {
                Text(app.appName, color = Color.White, fontWeight = FontWeight.Bold)
                Text(app.packageName, style = MaterialTheme.typography.bodySmall, color = Color.Gray)
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Risk Score:", color = Color.Gray)
                    Text(
                        "${app.riskScore}",
                        color = when (app.riskLevel) {
                            RiskLevel.DANGEROUS -> Color.Red
                            RiskLevel.SUSPICIOUS -> Color(0xFFFF9800)
                            RiskLevel.SAFE -> Color(0xFF4CAF50)
                        },
                        fontWeight = FontWeight.Bold
                    )
                    RiskBadge(app.riskLevel)
                }

                if (app.dangerousPermissions.isNotEmpty()) {
                    Text(
                        "Dangerous Permissions",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleSmall
                    )
                    app.dangerousPermissions.forEach { perm ->
                        PermissionRiskRow(perm)
                    }
                }

                if (app.behaviorFlags.isNotEmpty()) {
                    Text(
                        "Behavior Flags",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleSmall
                    )
                    app.behaviorFlags.forEach { flag ->
                        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF2A2A2A))) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(flag.label, color = Color(0xFFFF9800), fontWeight = FontWeight.Medium)
                                Text(flag.description, color = Color.Gray, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    onClick = {
                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.fromParts("package", app.packageName, null)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(intent)
                    }
                ) {
                    Icon(
                        Icons.Default.Settings,
                        contentDescription = "App Settings",
                        tint = Color(0xFFFF9800),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Settings", color = Color(0xFFFF9800))
                }
                TextButton(onClick = onDismiss) {
                    Text("Close", color = Color.Red)
                }
            }
        }
    )
}

@Composable
fun PermissionRiskRow(perm: PermissionRisk) {
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF2A0000))) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(perm.label, color = Color.White, fontWeight = FontWeight.Medium,
                    style = MaterialTheme.typography.bodyMedium)
                Text(perm.reason, color = Color.Gray, style = MaterialTheme.typography.bodySmall)
            }
            Text("+${perm.score}", color = Color.Red, fontWeight = FontWeight.Bold)
        }
    }
}
