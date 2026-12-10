package com.seve.app.ui.security

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.seve.app.domain.security.AppRiskInfo
import com.seve.app.domain.security.BehaviorFlag

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BehaviorMonitorScreen(
    onBack: () -> Unit,
    viewModel: SecurityAnalysisViewModel = hiltViewModel()
) {
    val apps by viewModel.behaviorApps.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    var selectedApp by remember { mutableStateOf<AppRiskInfo?>(null) }

    LaunchedEffect(Unit) {
        if (apps.isEmpty()) viewModel.runBehaviorScan()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Behavior Monitor") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.runBehaviorScan() }) {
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
                    Text("Analyzing app behavior...", color = Color.Gray)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    // Behavior category legend
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1A1A))) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                "${apps.size} app(s) with suspicious behavior",
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Flags: auto-start, overlay, accessibility service, foreground service, sideloaded",
                                color = Color.Gray,
                                style = MaterialTheme.typography.bodySmall
                            )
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
                                Text("No suspicious behavior detected", color = Color.White)
                                Text("All apps appear to behave normally", color = Color.Gray,
                                    style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                } else {
                    items(apps, key = { it.packageName }) { app ->
                        BehaviorAppCard(app = app, onClick = { selectedApp = app })
                    }
                }
            }
        }
    }

    selectedApp?.let { app ->
        BehaviorDetailDialog(app = app, onDismiss = { selectedApp = null })
    }
}

@Composable
fun BehaviorAppCard(app: AppRiskInfo, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1A1A))
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(app.appName, color = Color.White, fontWeight = FontWeight.Medium)
                    Text(app.packageName, color = Color.Gray, style = MaterialTheme.typography.bodySmall)
                }
                RiskBadge(app.riskLevel)
            }

            // Behavior flag chips
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                app.behaviorFlags.take(3).forEach { flag ->
                    BehaviorChip(flag)
                }
                if (app.behaviorFlags.size > 3) {
                    Surface(
                        color = Color(0xFF2A2A2A),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            "+${app.behaviorFlags.size - 3} more",
                            color = Color.Gray,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun BehaviorChip(flag: BehaviorFlag) {
    Surface(
        color = Color(0xFF3E2800),
        shape = MaterialTheme.shapes.small
    ) {
        Text(
            text = flag.label,
            color = Color(0xFFFF9800),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun BehaviorDetailDialog(app: AppRiskInfo, onDismiss: () -> Unit) {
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
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Risk Score:", color = Color.Gray)
                    Text(
                        "${app.riskScore}",
                        color = when (app.riskLevel) {
                            com.seve.app.domain.security.RiskLevel.DANGEROUS -> Color.Red
                            com.seve.app.domain.security.RiskLevel.SUSPICIOUS -> Color(0xFFFF9800)
                            com.seve.app.domain.security.RiskLevel.SAFE -> Color(0xFF4CAF50)
                        },
                        fontWeight = FontWeight.Bold
                    )
                }

                Text(
                    "Behavior Flags",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleSmall
                )

                app.behaviorFlags.forEach { flag ->
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF2A1A00))) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    flag.label,
                                    color = Color(0xFFFF9800),
                                    fontWeight = FontWeight.Medium,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    flag.description,
                                    color = Color.Gray,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            Text("+${flag.score}", color = Color(0xFFFF9800), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = Color.Red) }
        }
    )
}
