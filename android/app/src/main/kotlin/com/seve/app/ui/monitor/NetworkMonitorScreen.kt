package com.seve.app.ui.monitor

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NetworkMonitorScreen(
    onBack: () -> Unit,
    viewModel: MonitorViewModel = hiltViewModel()
) {
    val networkInterfaces by viewModel.networkInterfaces.collectAsState()
    val activeNetworkType by viewModel.activeNetworkType.collectAsState()
    val isLoading by viewModel.isLoadingNetwork.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.loadNetworkInfo()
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
                    IconButton(onClick = { viewModel.loadNetworkInfo() }) {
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
            // Active connection card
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
                        Column {
                            Text("Active Connection", color = Color.White.copy(alpha = 0.6f),
                                style = MaterialTheme.typography.bodySmall)
                            Text(
                                activeNetworkType,
                                color = if (activeNetworkType == "No Connection") Color.Red else Color.Green,
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                        if (isLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp),
                                color = Color.Red, strokeWidth = 2.dp)
                        }
                    }
                }
            }

            val suspicious = networkInterfaces.filter { it.isSuspicious }
            if (suspicious.isNotEmpty()) {
                item {
                    Text(
                        "Suspicious Interfaces",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.Red
                    )
                }
                items(suspicious) { iface ->
                    NetworkInterfaceCard(iface)
                }
            }

            val active = networkInterfaces.filter { it.isUp && !it.isLoopback && !it.isSuspicious }
            if (active.isNotEmpty()) {
                item {
                    Text(
                        "Active Interfaces",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White
                    )
                }
                items(active) { iface ->
                    NetworkInterfaceCard(iface)
                }
            }

            val inactive = networkInterfaces.filter { !it.isUp && !it.isLoopback }
            if (inactive.isNotEmpty()) {
                item {
                    Text(
                        "Inactive Interfaces",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White.copy(alpha = 0.5f)
                    )
                }
                items(inactive) { iface ->
                    NetworkInterfaceCard(iface)
                }
            }

            if (!isLoading && networkInterfaces.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1A1A)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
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
                            iface.isUp -> Color.Green
                            else -> Color.Gray
                        },
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        iface.name,
                        color = if (iface.isSuspicious) Color.Red else Color.White,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
                    )
                }
                Surface(
                    color = (if (iface.isUp) Color.Green else Color.Gray).copy(alpha = 0.2f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        if (iface.isUp) "UP" else "DOWN",
                        color = if (iface.isUp) Color.Green else Color.Gray,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            if (iface.isSuspicious) {
                Text("⚠ Suspicious tunnel/VPN interface detected",
                    color = Color.Red.copy(alpha = 0.8f),
                    style = MaterialTheme.typography.bodySmall)
            }
            if (iface.addresses.isNotEmpty()) {
                iface.addresses.forEach { addr ->
                    Text(addr, color = Color.White.copy(alpha = 0.6f),
                        style = MaterialTheme.typography.bodySmall)
                }
            } else {
                Text("No addresses", color = Color.White.copy(alpha = 0.3f),
                    style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
