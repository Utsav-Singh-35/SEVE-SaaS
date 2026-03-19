package com.seve.app.ui.monitor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatteryCpuScreen(
    onBack: () -> Unit,
    viewModel: MonitorViewModel = hiltViewModel()
) {
    val batteryInfo by viewModel.batteryInfo.collectAsState()
    val cpuProcesses by viewModel.cpuProcesses.collectAsState()
    val isLoadingCpu by viewModel.isLoadingCpu.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.loadBatteryInfo()
        viewModel.loadCpuProcesses()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Battery & CPU Monitor", color = Color.White) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                },
                actions = {
                    IconButton(onClick = {
                        viewModel.loadBatteryInfo()
                        viewModel.loadCpuProcesses()
                    }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Black)
            )
        },
        containerColor = Color.Black
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(vertical = 12.dp)
        ) {
            // Battery Section
            item {
                Text(
                    "Battery Status",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color.Red
                )
            }
            item {
                batteryInfo?.let { info ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1A1A)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Level", color = Color.White.copy(alpha = 0.7f))
                                Text(
                                    "${info.level}%",
                                    color = when {
                                        info.level <= 20 -> Color.Red
                                        info.level <= 50 -> Color.Yellow
                                        else -> Color.Green
                                    },
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.titleLarge
                                )
                            }
                            LinearProgressIndicator(
                                progress = info.level / 100f,
                                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                                color = when {
                                    info.level <= 20 -> Color.Red
                                    info.level <= 50 -> Color.Yellow
                                    else -> Color.Green
                                },
                                trackColor = Color(0xFF333333)
                            )
                            BatteryRow("Status", if (info.isCharging) "Charging (${info.chargeSource})" else "Discharging")
                            BatteryRow("Temperature", "${info.temperature}°C")
                            BatteryRow("Voltage", "${info.voltage} mV")
                            BatteryRow("Health", info.health)
                        }
                    }
                } ?: Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1A1A)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text("Loading battery info...", color = Color.White.copy(alpha = 0.5f))
                    }
                }
            }

            // CPU Processes Section
            item {
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "CPU Processes",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.Red
                    )
                    if (isLoadingCpu) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.Red, strokeWidth = 2.dp)
                    }
                }
            }

            if (!isLoadingCpu && cpuProcesses.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1A1A)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                            Text("No process data available", color = Color.White.copy(alpha = 0.5f))
                        }
                    }
                }
            }

            items(cpuProcesses.take(30)) { proc ->
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (proc.isHighActivity) Color(0xFF2A0000) else Color(0xFF1A1A1A)
                    ),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            if (proc.isHighActivity) {
                                Icon(Icons.Default.Warning, contentDescription = null,
                                    tint = Color.Red, modifier = Modifier.size(16.dp))
                            }
                            Column {
                                Text(
                                    proc.name.ifBlank { "PID ${proc.pid}" },
                                    color = if (proc.isHighActivity) Color.Red else Color.White,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1
                                )
                                Text("PID: ${proc.pid}", color = Color.White.copy(alpha = 0.5f),
                                    style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        Text(
                            "CPU: ${proc.cpuUsage}",
                            color = if (proc.isHighActivity) Color.Red else Color.White.copy(alpha = 0.7f),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BatteryRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodyMedium)
        Text(value, color = Color.White, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}
