package com.seve.app.ui.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import kotlinx.coroutines.delay
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.seve.app.R
import com.seve.app.ui.components.SystemInfoCard
import com.seve.app.ui.scanner.ScannerViewModel
import androidx.compose.foundation.Canvas
import kotlin.math.cos
import kotlin.math.sin

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: ScannerViewModel = hiltViewModel(),
    onNavigateToDelete: () -> Unit = {},
    onNavigateToBatteryCpu: () -> Unit = {},
    onNavigateToApkScanner: () -> Unit = {},
    onNavigateToNetworkMonitor: () -> Unit = {}
) {
    val storageInfo by viewModel.storageInfo.collectAsState()
    val memoryInfo by viewModel.memoryInfo.collectAsState()
    val mediaFiles by viewModel.mediaFiles.collectAsState()
    val selectedFiles by viewModel.selectedFiles.collectAsState()
    val isScanning by viewModel.isScanning.collectAsState()
    val threatScore by viewModel.threatScore.collectAsState()

    // Auto-scan on first open
    LaunchedEffect(Unit) {
        viewModel.scanMedia()
    }

    // Refresh RAM every 3 seconds so it stays current
    LaunchedEffect(Unit) {
        while (true) {
            viewModel.refreshSystemInfo()
            delay(3000L)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Hero Section with Gradient
        HeroCard()

        // Threat Score
        ThreatScoreCard(
            score = threatScore,
            onRefresh = { viewModel.computeThreatScore() }
        )

        // Security Tools Row (between SEVE and Device Resources)
        SecurityToolsRow(
            onBatteryCpu = onNavigateToBatteryCpu,
            onApkScanner = onNavigateToApkScanner,
            onNetworkMonitor = onNavigateToNetworkMonitor
        )

        // System Information with Enhanced Design
        EnhancedSystemInfoCard(
            storageInfo = storageInfo,
            memoryInfo = memoryInfo
        )
        
        // Statistics with Icons
        EnhancedStatsCard(
            mediaFiles = mediaFiles,
            selectedFiles = selectedFiles,
            isScanning = isScanning,
            onScan = { viewModel.scanMedia() }
        )
        
        // Security Features with Icons
        SecurityFeaturesCard()
        
        // App Info Card
        AppInfoCard()
    }
}

@Composable
fun SecurityToolsRow(
    onBatteryCpu: () -> Unit,
    onApkScanner: () -> Unit,
    onNetworkMonitor: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ToolCard(
            emoji = "🔋",
            label = "Battery\n& CPU",
            onClick = onBatteryCpu,
            modifier = Modifier.weight(1f)
        )
        ToolCard(
            emoji = "📦",
            label = "APK\nScanner",
            onClick = onApkScanner,
            modifier = Modifier.weight(1f)
        )
        ToolCard(
            emoji = "🌐",
            label = "Network\nMonitor",
            onClick = onNetworkMonitor,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
fun ToolCard(
    emoji: String,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(emoji, style = MaterialTheme.typography.titleLarge)
            Text(
                label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun HeroCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primary
        ),
        shape = RoundedCornerShape(16.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.primary,
                            MaterialTheme.colorScheme.tertiary
                        )
                    )
                )
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.seve_logo),
                    contentDescription = "SEVE Logo",
                    modifier = Modifier.size(36.dp),
                    contentScale = ContentScale.Fit
                )
                Column {
                    Text(
                        text = "SEVE",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Text(
                        text = "Secure Erase Verification Engine",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                    )
                }
            }
        }
    }
}

@Composable
fun EnhancedSystemInfoCard(
    storageInfo: com.seve.app.domain.system.SystemInfoProvider.StorageInfo?,
    memoryInfo: com.seve.app.domain.system.SystemInfoProvider.MemoryInfo?
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Phone,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Device Resources",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Divider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
            
            // Storage Info with Icon
            if (storageInfo != null) {
                ResourceInfoRow(
                    icon = Icons.Default.Phone,
                    label = "Storage",
                    used = storageInfo.usedFormatted,
                    total = storageInfo.totalFormatted,
                    available = storageInfo.availableFormatted,
                    percentage = storageInfo.usedPercentage,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            
            // Memory Info with Icon
            if (memoryInfo != null) {
                ResourceInfoRow(
                    icon = Icons.Default.Home,
                    label = "RAM",
                    used = memoryInfo.usedFormatted,
                    total = memoryInfo.totalFormatted,
                    available = memoryInfo.availableFormatted,
                    percentage = memoryInfo.usedPercentage,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        }
    }
}

@Composable
fun ResourceInfoRow(
    icon: ImageVector,
    label: String,
    used: String,
    total: String,
    available: String,
    percentage: Float,
    color: Color
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = color
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = FontWeight.Medium
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = "$used / $total",
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = FontWeight.Medium
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        LinearProgressIndicator(
            progress = percentage / 100f,
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp)),
            color = color,
            trackColor = MaterialTheme.colorScheme.surfaceVariant
        )
        Text(
            text = "Available: $available (${String.format("%.1f", 100 - percentage)}% free)",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
        )
    }
}

@Composable
fun EnhancedStatsCard(
    mediaFiles: List<com.seve.app.data.model.MediaFile>,
    selectedFiles: List<com.seve.app.data.model.MediaFile>,
    isScanning: Boolean = false,
    onScan: () -> Unit = {}
) {
    val imageCount  = mediaFiles.count { it.type == com.seve.app.data.model.MediaFile.Type.IMAGE }
    val videoCount  = mediaFiles.count { it.type == com.seve.app.data.model.MediaFile.Type.VIDEO }
    val audioCount  = mediaFiles.count { it.type == com.seve.app.data.model.MediaFile.Type.AUDIO }
    val docCount    = mediaFiles.count { it.type == com.seve.app.data.model.MediaFile.Type.DOCUMENT }
    val totalCount  = mediaFiles.size

    val imageSize   = mediaFiles.filter { it.type == com.seve.app.data.model.MediaFile.Type.IMAGE }.sumOf { it.size }
    val videoSize   = mediaFiles.filter { it.type == com.seve.app.data.model.MediaFile.Type.VIDEO }.sumOf { it.size }
    val audioSize   = mediaFiles.filter { it.type == com.seve.app.data.model.MediaFile.Type.AUDIO }.sumOf { it.size }
    val docSize     = mediaFiles.filter { it.type == com.seve.app.data.model.MediaFile.Type.DOCUMENT }.sumOf { it.size }
    val totalSize   = imageSize + videoSize + audioSize + docSize

    // Toggle state: true = show by size, false = show by count
    var showBySize by remember { mutableStateOf(true) }

    data class CategoryData(val label: String, val size: Long, val count: Int, val color: Color, val icon: String)
    val categories = listOf(
        CategoryData("Video",     videoSize, videoCount, Color(0xFF2196F3), "▶"),
        CategoryData("Images",    imageSize, imageCount, Color(0xFF9C27B0), "🖼"),
        CategoryData("Audio",     audioSize, audioCount, Color(0xFFFF5722), "♪"),
        CategoryData("Documents", docSize,   docCount,   Color(0xFFE53935), "📄"),
    )
    val hasData = categories.any { it.size > 0 || it.count > 0 }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1A1A)),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header row: title + toggle buttons + refresh
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Files statistics",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color.White
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Size button
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (showBySize) Color(0xFF2196F3) else Color(0xFF2A2A2A))
                            .clickable { showBySize = true }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text("Size", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                    // No of Files button
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (!showBySize) Color(0xFF2196F3) else Color(0xFF2A2A2A))
                            .clickable { showBySize = false }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text("Files", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                    IconButton(onClick = onScan, enabled = !isScanning, modifier = Modifier.size(32.dp)) {
                        if (isScanning) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.Red, strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }

            // Total row
            Row(horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                Column {
                    Text("Total", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                    Text(
                        formatBytes(totalSize),
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White
                    )
                }
                Column {
                    Text("Total number of files", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                    Text(
                        "$totalCount",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White
                    )
                }
            }

            if (hasData) {
                Text(
                    "Biggest file categories",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White
                )

                // Legend + Pie chart side by side
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Legend — subtitle shows only the active metric
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        categories.forEach { cat ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(cat.color),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(cat.icon, fontSize = 12.sp, color = Color.White)
                                }
                                Column {
                                    Text(cat.label, color = Color.White, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text(
                                        if (showBySize) formatBytes(cat.size) else "${cat.count} files",
                                        color = Color.Gray,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }

                    // Pie chart
                    Box(
                        modifier = Modifier.size(150.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        val pieSlices = if (showBySize)
                            categories.filter { it.size > 0 }.map { it.color to it.size.toFloat() }
                        else
                            categories.filter { it.count > 0 }.map { it.color to it.count.toFloat() }
                        PieChart(slices = pieSlices)
                        val largest = if (showBySize) categories.maxByOrNull { it.size }
                                      else            categories.maxByOrNull { it.count }
                        if (largest != null) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    if (showBySize) formatBytes(largest.size) else "${largest.count}",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                                Text(largest.label, color = Color.Gray, fontSize = 11.sp)
                            }
                        }
                    }
                }

            } else if (isScanning) {
                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                    Text("Scanning...", color = Color.Gray)
                }
            } else {
                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                    Text("No files found. Tap refresh to scan.", color = Color.Gray, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
fun PieChart(slices: List<Pair<Color, Float>>) {
    val total = slices.sumOf { it.second.toDouble() }.toFloat()
    if (total == 0f) return
    Canvas(modifier = Modifier.fillMaxSize()) {
        val diameter = size.minDimension
        val radius = diameter / 2f
        val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
        val arcSize = Size(diameter, diameter)
        val strokeWidth = radius * 0.38f  // donut thickness
        var startAngle = -90f
        slices.forEach { (color, value) ->
            val sweep = (value / total) * 360f
            drawArc(
                color = color,
                startAngle = startAngle,
                sweepAngle = sweep - 1f, // 1dp gap between slices
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth)
            )
            startAngle += sweep
        }
    }
}

private fun formatBytes(bytes: Long): String = when {
    bytes <= 0 -> "0 B"
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> String.format("%.2f KB", bytes / 1024.0)
    bytes < 1024L * 1024 * 1024 -> String.format("%.2f MB", bytes / (1024.0 * 1024))
    else -> String.format("%.2f GB", bytes / (1024.0 * 1024 * 1024))
}

@Composable
fun StatItem(
    label: String,
    value: String,
    color: Color
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
            color = color
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
        )
    }
}

@Composable
fun EnhancedActionsCard(
    isScanning: Boolean,
    selectedCount: Int,
    onScan: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "Quick Actions",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.SemiBold
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
            
            Divider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
            
            // Scan Button
            Button(
                onClick = onScan,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                enabled = !isScanning,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary
                ),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(
                    Icons.Default.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = if (isScanning) "Scanning..." else "Scan Media Files",
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = FontWeight.Medium
                    )
                )
            }
            
            // Delete Button
            Button(
                onClick = onDelete,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                enabled = selectedCount > 0,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant
                ),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = if (selectedCount > 0) "Securely Delete $selectedCount Files" else "Select Files to Delete",
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = FontWeight.Medium
                    )
                )
            }
        }
    }
}

@Composable
fun SecurityFeaturesCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer
        ),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onTertiaryContainer
                )
                Text(
                    text = "Security Features",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
            }
            
            Divider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
            
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SecurityFeature("DoD 5220.22-M Compliant", "Military-grade security standard")
                SecurityFeature("3-Pass Overwrite", "Triple overwrite for complete erasure")
                SecurityFeature("Verification Engine", "Confirms successful deletion")
                SecurityFeature("100% Offline", "No internet connection required")
                SecurityFeature("No Data Collection", "Complete privacy protection")
            }
        }
    }
}

@Composable
fun SecurityFeature(title: String, description: String) {
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = Icons.Default.CheckCircle,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = FontWeight.Medium
                ),
                color = MaterialTheme.colorScheme.onTertiaryContainer
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.7f)
            )
        }
    }
}

@Composable
fun AppInfoCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.5f)
        ),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // SEVE Logo
            Image(
                painter = painterResource(id = R.drawable.seve_logo),
                contentDescription = "SEVE Logo",
                modifier = Modifier.size(64.dp),
                contentScale = ContentScale.Fit
            )
            Text(
                text = "SEVE v1.1.3",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Medium
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Secure • Private • Reliable",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
            )
        }
    }
}

@Composable
fun ThreatScoreCard(score: Int?, onRefresh: () -> Unit) {
    val displayScore = score ?: 0

    val scoreColor = when {
        score == null  -> Color(0xFF9E9E9E)
        displayScore >= 70 -> Color(0xFFE53935)
        displayScore >= 40 -> Color(0xFFFF9800)
        displayScore >= 20 -> Color(0xFFFFEB3B)
        else               -> Color(0xFF4CAF50)
    }
    val bgColor = when {
        score == null  -> Color(0xFF1A1A1A)
        displayScore >= 70 -> Color(0xFF2A0000)
        displayScore >= 40 -> Color(0xFF2A1A00)
        displayScore >= 20 -> Color(0xFF1A1A00)
        else               -> Color(0xFF001A00)
    }
    val label = when {
        score == null  -> "Analyzing..."
        displayScore >= 70 -> "Critical Risk"
        displayScore >= 40 -> "Suspicious"
        displayScore >= 20 -> "Low Risk"
        else               -> "Secure"
    }

    // Animate the score counter — re-triggers whenever score changes (including null→value on refresh)
    var animatedScore by remember { mutableStateOf(0) }
    LaunchedEffect(score) {
        if (score == null) {
            animatedScore = 0
            return@LaunchedEffect
        }
        val start = animatedScore
        val steps = 40
        repeat(steps) { i ->
            animatedScore = start + ((displayScore - start) * (i + 1) / steps)
            delay(12L)
        }
        animatedScore = displayScore
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = bgColor),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Circular arc gauge
            Box(
                modifier = Modifier.size(88.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val stroke = 10.dp.toPx()
                    val inset = stroke / 2f
                    val arcSize = Size(size.width - stroke, size.height - stroke)
                    val topLeft = Offset(inset, inset)
                    // Track arc
                    drawArc(
                        color = Color.White.copy(alpha = 0.1f),
                        startAngle = -220f, sweepAngle = 260f,
                        useCenter = false,
                        topLeft = topLeft, size = arcSize,
                        style = Stroke(width = stroke)
                    )
                    // Filled arc
                    val sweep = (animatedScore / 100f) * 260f
                    drawArc(
                        color = scoreColor,
                        startAngle = -220f, sweepAngle = sweep,
                        useCenter = false,
                        topLeft = topLeft, size = arcSize,
                        style = Stroke(width = stroke)
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "$animatedScore",
                        color = scoreColor,
                        fontWeight = FontWeight.Bold,
                        fontSize = 22.sp
                    )
                    Text(
                        text = "/100",
                        color = Color.Gray,
                        fontSize = 10.sp
                    )
                }
            }

            // Labels + breakdown
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "Device Threat Score",
                    color = Color.White.copy(alpha = 0.7f),
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = label,
                    color = scoreColor,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = when {
                        score == null  -> "Scanning installed apps..."
                        displayScore >= 70 -> "High-risk apps detected. Review immediately."
                        displayScore >= 40 -> "Some suspicious apps found."
                        displayScore >= 20 -> "Minor risks detected."
                        else               -> "No significant threats found."
                    },
                    color = Color.Gray,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            // Refresh button
            IconButton(onClick = onRefresh) {
                Icon(
                    Icons.Default.Refresh,
                    contentDescription = "Refresh threat score",
                    tint = Color.Gray,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
