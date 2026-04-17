package com.seve.app.ui.monitor

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NetworkMonitorScreen(
    onBack: () -> Unit,
    viewModel: MonitorViewModel = hiltViewModel()
) {
    val networkInterfaces by viewModel.networkInterfaces.collectAsState()
    val activeNetworkType by viewModel.activeNetworkType.collectAsState()
    val isLoading by viewModel.isLoadingNetwork.collectAsState()
    val appNetworkUsage by viewModel.appNetworkUsage.collectAsState()
    val isLoadingUsage by viewModel.isLoadingNetworkUsage.collectAsState()
    val publicIp by viewModel.devicePublicIp.collectAsState()
    val privacyEvents by viewModel.privacyAccessEvents.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.loadNetworkInfo()
        viewModel.loadAppNetworkUsage()
        viewModel.fetchPublicIp()
        viewModel.loadPrivacyAccessHistory()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Network Monitor", color = Color.White) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                },
                actions = {
                    IconButton(onClick = {
                        viewModel.loadNetworkInfo()
                        viewModel.loadAppNetworkUsage()
                        viewModel.fetchPublicIp()
                        viewModel.loadPrivacyAccessHistory()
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
            // Active connection + public IP
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1A1A)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Active Connection", color = Color.White.copy(alpha = 0.6f),
                                style = MaterialTheme.typography.bodySmall)
                            Text(
                                activeNetworkType,
                                color = if (activeNetworkType == "No Connection") Color.Red else Color(0xFF4CAF50),
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                            )
                            if (publicIp != null) {
                                Text("Public IP: $publicIp", color = Color.Gray,
                                    style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        if (isLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp),
                                color = Color.Red, strokeWidth = 2.dp)
                        }
                    }
                }
            }

            // Suspicious alerts (mic/camera/location granted apps)
            val suspiciousSenders = appNetworkUsage.filter { it.isSuspicious }
            if (suspiciousSenders.isNotEmpty()) {
                item {
                    SectionHeader("🚨 Suspicious Activity", Color.Red)
                }
                items(suspiciousSenders) { app ->
                    AppNetworkCard(app, highlight = true)
                }
            }

            // Privacy access history (mic/camera/location via AppOpsManager)
            if (privacyEvents.isNotEmpty()) {
                item { SectionHeader("🔍 Recent Privacy Access (24h)", Color(0xFFFF9800)) }
                items(privacyEvents) { event ->
                    PrivacyAccessCard(event)
                }
            }

            // Top data-using apps (last 24h)
            if (isLoadingUsage) {
                item {
                    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp),
                                color = Color.Red, strokeWidth = 2.dp)
                            Text("Analyzing app network usage...", color = Color.Gray,
                                style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            } else if (appNetworkUsage.isNotEmpty()) {
                item { SectionHeader("📡 App Data Usage (24h)", Color.White) }
                items(appNetworkUsage.filter { !it.isSuspicious }.take(10)) { app ->
                    AppNetworkCard(app, highlight = false)
                }
            }

            // Network interfaces
            val suspicious = networkInterfaces.filter { it.isSuspicious }
            if (suspicious.isNotEmpty()) {
                item { SectionHeader("Suspicious Interfaces", Color.Red) }
                items(suspicious) { iface -> NetworkInterfaceCard(iface) }
            }

            val active = networkInterfaces.filter { it.isUp && !it.isLoopback && !it.isSuspicious }
            if (active.isNotEmpty()) {
                item { SectionHeader("Active Interfaces", Color.White) }
                items(active) { iface -> NetworkInterfaceCard(iface) }
            }

            if (!isLoading && networkInterfaces.isEmpty()) {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1A1A)),
                        shape = RoundedCornerShape(12.dp)) {
                        Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                            Text("No network interfaces found", color = Color.White.copy(alpha = 0.5f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String, color: Color) {
    Text(
        title,
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
        color = color
    )
}

@Composable
private fun AppNetworkCard(app: AppNetworkUsage, highlight: Boolean) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (highlight) Color(0xFF2A0000) else Color(0xFF1A1A1A)
        ),
        shape = RoundedCornerShape(8.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (highlight) {
                        Icon(Icons.Default.Warning, contentDescription = null,
                            tint = Color.Red, modifier = Modifier.size(14.dp))
                    }
                    Text(app.appName, color = if (highlight) Color.Red else Color.White,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium)
                }
                Text(formatBytes(app.totalBytes), color = Color.White,
                    style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("↑ ${formatBytes(app.txBytes)}", color = Color(0xFFE53935),
                    style = MaterialTheme.typography.bodySmall, fontSize = 11.sp)
                Text("↓ ${formatBytes(app.rxBytes)}", color = Color(0xFF4CAF50),
                    style = MaterialTheme.typography.bodySmall, fontSize = 11.sp)
            }
            if (highlight && app.suspiciousReason.isNotEmpty()) {
                Text(app.suspiciousReason, color = Color(0xFFFF9800),
                    style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun PrivacyAccessCard(event: PrivacyAccessEvent) {
    val timeAgo = timeAgoString(event.lastAccessTime)
    val bgColor = if (event.wasInBackground) Color(0xFF2A1A00) else Color(0xFF1A1A1A)
    val accentColor = if (event.wasInBackground) Color(0xFFFF9800) else Color.White

    Card(
        colors = CardDefaults.cardColors(containerColor = bgColor),
        shape = RoundedCornerShape(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(event.emoji, fontSize = 22.sp)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(event.appName, color = accentColor,
                    style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Text("Used ${event.accessType} · $timeAgo",
                    color = Color.Gray, style = MaterialTheme.typography.bodySmall)
            }
            if (event.wasInBackground) {
                Surface(
                    color = Color(0xFFFF9800).copy(alpha = 0.15f),
                    shape = RoundedCornerShape(4.dp)
                ) {
                    Text("BACKGROUND", color = Color(0xFFFF9800),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                }
            }
        }
    }
}

private fun timeAgoString(timestamp: Long): String {
    val diff = System.currentTimeMillis() - timestamp
    val minutes = diff / 60_000
    val hours = diff / 3_600_000
    return when {
        minutes < 1 -> "just now"
        minutes < 60 -> "$minutes min ago"
        hours < 24 -> "$hours hr ago"
        else -> "${hours / 24} day ago"
    }
}

private fun formatBytes(bytes: Long): String = when {
    bytes < 1024 -> "${bytes}B"
    bytes < 1024 * 1024 -> "${"%.1f".format(bytes / 1024.0)}KB"
    bytes < 1024L * 1024 * 1024 -> "${"%.1f".format(bytes / (1024.0 * 1024))}MB"
    else -> "${"%.2f".format(bytes / (1024.0 * 1024 * 1024))}GB"
}

@Composable
private fun NetworkInterfaceCard(iface: NetworkInterfaceInfo) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = when {
                iface.isSuspicious -> Color(0xFF2A0000)
                iface.isUp -> Color(0xFF0A1A0A)
                else -> Color(0xFF1A1A1A)
            }
        ),
        shape = RoundedCornerShape(8.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(
                        imageVector = if (iface.isSuspicious) Icons.Default.Warning else Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = when {
                            iface.isSuspicious -> Color.Red
                            iface.isUp -> Color(0xFF4CAF50)
                            else -> Color.Gray
                        },
                        modifier = Modifier.size(16.dp)
                    )
                    Text(iface.name,
                        color = if (iface.isSuspicious) Color.Red else Color.White,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                }
                Surface(
                    color = (if (iface.isUp) Color(0xFF4CAF50) else Color.Gray).copy(alpha = 0.2f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(if (iface.isUp) "UP" else "DOWN",
                        color = if (iface.isUp) Color(0xFF4CAF50) else Color.Gray,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.bodySmall)
                }
            }
            if (iface.isSuspicious) {
                Text("⚠ Suspicious tunnel/VPN interface detected",
                    color = Color.Red.copy(alpha = 0.8f),
                    style = MaterialTheme.typography.bodySmall)
            }
            iface.addresses.forEach { addr ->
                Text(addr, color = Color.White.copy(alpha = 0.6f),
                    style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
