package com.seve.app.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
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
import com.seve.app.ui.scanner.ScannerViewModel
import kotlinx.coroutines.delay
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

    LaunchedEffect(Unit) { viewModel.scanMedia() }
    LaunchedEffect(Unit) {
        while (true) {
            viewModel.refreshSystemInfo()
            delay(3000L)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF000000))
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        TopHeader()
        HeroCard()
        ThreatScoreCard(score = threatScore, onRefresh = { viewModel.computeThreatScore() })
        SecurityToolsRow(
            onBatteryCpu = onNavigateToBatteryCpu,
            onApkScanner = onNavigateToApkScanner,
            onNetworkMonitor = onNavigateToNetworkMonitor
        )
        EnhancedSystemInfoCard(storageInfo = storageInfo, memoryInfo = memoryInfo)
        
        EnhancedStatsCard(
            mediaFiles = mediaFiles,
            selectedFiles = selectedFiles,
            isScanning = isScanning,
            onScan = { viewModel.scanMedia() }
        )
        
        SecurityFeaturesCard()
        AppInfoCard()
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
        CategoryData("Video",     videoSize, videoCount, Color(0xFFFF0000), "V"),
        CategoryData("Images",    imageSize, imageCount, Color(0xFF00E5FF), "I"),
        CategoryData("Audio",     audioSize, audioCount, Color(0xFFFFEA00), "A"),
        CategoryData("Documents", docSize,   docCount,   Color(0xFFFFFFFF), "D"),
    )
    val hasData = categories.any { it.size > 0 || it.count > 0 }

    Card(
        modifier = Modifier.fillMaxWidth().border(1.dp, Color.White.copy(alpha = 0.05f), RoundedCornerShape(16.dp)),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF0A0A0A)),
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
                    "FILES STATISTICS",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Black, letterSpacing = 2.sp),
                    color = Color.White
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Size button
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (showBySize) Color(0xFFFF0000) else Color(0xFF1A1A1A))
                            .border(1.dp, if (showBySize) Color.Transparent else Color.White.copy(alpha = 0.1f), RoundedCornerShape(8.dp))
                            .clickable { showBySize = true }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text("SIZE", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black)
                    }
                    // No of Files button
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (!showBySize) Color(0xFFFF0000) else Color(0xFF1A1A1A))
                            .border(1.dp, if (!showBySize) Color.Transparent else Color.White.copy(alpha = 0.1f), RoundedCornerShape(8.dp))
                            .clickable { showBySize = false }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text("FILES", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black)
                    }
                    IconButton(onClick = onScan, enabled = !isScanning, modifier = Modifier.size(32.dp)) {
                        if (isScanning) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color(0xFFFF0000), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = Color(0xFFFF0000), modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }

            // Total row
            Row(horizontalArrangement = Arrangement.spacedBy(48.dp)) {
                Column {
                    Text("TOTAL STORAGE", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.5f), fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    Text(
                        formatBytes(totalSize),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black),
                        color = Color.White
                    )
                }
                Column {
                    Text("TOTAL FILES", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.5f), fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    Text(
                        "$totalCount",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black),
                        color = Color.White
                    )
                }
            }

            if (hasData) {
                Text(
                    "MAJOR CATEGORIES",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Black, letterSpacing = 2.sp),
                    color = Color.White.copy(alpha = 0.7f)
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
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(cat.color.copy(alpha = 0.1f))
                                        .border(1.dp, cat.color.copy(alpha = 0.3f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(cat.icon, fontSize = 14.sp, color = cat.color)
                                }
                                Column {
                                    Text(cat.label, color = Color.White, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                    Text(
                                        if (showBySize) formatBytes(cat.size) else "${cat.count} files",
                                        color = Color.White.copy(alpha = 0.5f),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Medium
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
                                    fontWeight = FontWeight.Black,
                                    fontSize = 16.sp
                                )
                                Text(largest.label.uppercase(), color = Color.White.copy(alpha = 0.5f), fontSize = 9.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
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
        val strokeWidth = radius * 0.25f  // thinner donut for sentinel look
        
        // Background track
        drawArc(
            color = Color.White.copy(alpha = 0.05f),
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth)
        )

        var startAngle = -90f
        slices.forEach { (color, value) ->
            val sweep = (value / total) * 360f
            drawArc(
                color = color,
                startAngle = startAngle,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = androidx.compose.ui.graphics.StrokeCap.Round)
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
fun TopHeader() {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Default.Lock, contentDescription = null, tint = Color(0xFFFF0000), modifier = Modifier.size(28.dp))
            Text("SEVE", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IconButton(onClick = { }) {
                Icon(Icons.Default.Settings, contentDescription = null, tint = Color(0xFFFF0000))
            }
        }
    }
}

@Composable
fun HeroCard() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Brush.linearGradient(colors = listOf(Color(0xFFFF0000), Color(0xFF660000))))
            .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(12.dp))
            .padding(24.dp)
    ) {
        Column {
            Text("SEVE - Secure Erase Verification Engine", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, lineHeight = 28.sp)
            Spacer(modifier = Modifier.height(8.dp))
            Text("Secure your data with absolute confidence", color = Color.White.copy(alpha=0.8f), fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
fun ThreatScoreCard(score: Int?, onRefresh: () -> Unit) {
    val displayScore = score ?: 0

    val scoreColor = when {
        score == null  -> Color(0xFF9E9E9E)
        displayScore >= 70 -> Color(0xFFFF0000)
        displayScore >= 40 -> Color(0xFFFF9800)
        displayScore >= 20 -> Color(0xFFFFEB3B)
        else               -> Color(0xFF4CAF50)
    }
    val label = when {
        score == null  -> "Analyzing..."
        displayScore >= 70 -> "Critical Risk Detected"
        displayScore >= 40 -> "Suspicious"
        displayScore >= 20 -> "Low Risk"
        else               -> "Secure"
    }
    val desc = when {
        score == null  -> "Scanning installed apps..."
        displayScore >= 70 -> "High-risk environment detected. Actions required."
        displayScore >= 40 -> "Some suspicious apps or files found."
        displayScore >= 20 -> "Minor risks detected."
        else               -> "No significant threats found."
    }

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
        modifier = Modifier.fillMaxWidth().border(1.dp, Color.White.copy(alpha = 0.05f), RoundedCornerShape(16.dp)),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF0A0A0A)),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier.size(140.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val stroke = 8.dp.toPx()
                    val arcSize = Size(size.width - stroke, size.height - stroke)
                    val topLeft = Offset(stroke/2f, stroke/2f)
                    drawArc(
                        color = Color.White.copy(alpha = 0.05f),
                        startAngle = 0f, sweepAngle = 360f,
                        useCenter = false,
                        topLeft = topLeft, size = arcSize,
                        style = Stroke(width = stroke)
                    )
                    val sweep = (animatedScore / 100f) * 360f
                    drawArc(
                        color = scoreColor,
                        startAngle = -90f, sweepAngle = sweep,
                        useCenter = false,
                        topLeft = topLeft, size = arcSize,
                        style = Stroke(width = stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("$animatedScore", color = Color.White, fontSize = 42.sp, fontWeight = FontWeight.Black)
                    Text("THREAT INDEX", color = Color.White.copy(alpha = 0.5f), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
            Text(label, color = scoreColor, fontSize = 20.sp, fontWeight = FontWeight.Black)
            Spacer(modifier = Modifier.height(8.dp))
            Text(desc, color = Color.White.copy(alpha = 0.6f), fontSize = 14.sp, textAlign = TextAlign.Center)
            
            Spacer(modifier = Modifier.height(24.dp))
            Button(
                onClick = onRefresh,
                modifier = Modifier.fillMaxWidth().height(56.dp).border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(12.dp)),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF0000)),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, tint = Color.White)
                Spacer(modifier = Modifier.width(8.dp))
                Text("REFRESH ENGINE", color = Color.White, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
            }
        }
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
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ToolCard(icon = Icons.Default.Star, label = "Power", onClick = onBatteryCpu, modifier = Modifier.weight(1f))
        ToolCard(icon = Icons.Default.Info, label = "Scanner", onClick = onApkScanner, modifier = Modifier.weight(1f))
        ToolCard(icon = Icons.Default.Home, label = "Network", onClick = onNetworkMonitor, modifier = Modifier.weight(1f))
    }
}

@Composable
fun ToolCard(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.clickable(onClick = onClick).border(1.dp, Color.White.copy(alpha = 0.05f), RoundedCornerShape(12.dp)),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF0A0A0A)),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Color(0xFFFF0000).copy(alpha=0.1f)).padding(12.dp)
            ) {
                Icon(icon, contentDescription = null, tint = Color(0xFFFF0000))
            }
            Text(label.uppercase(), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black)
        }
    }
}

@Composable
fun EnhancedSystemInfoCard(
    storageInfo: com.seve.app.domain.system.SystemInfoProvider.StorageInfo?,
    memoryInfo: com.seve.app.domain.system.SystemInfoProvider.MemoryInfo?
) {
    Card(
        modifier = Modifier.fillMaxWidth().border(1.dp, Color.White.copy(alpha = 0.05f), RoundedCornerShape(16.dp)),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF0A0A0A)),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Info, contentDescription = null, tint = Color(0xFFFF0000))
                Text("System Health", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }

            if (storageInfo != null) {
                ResourceInfoRow(
                    icon = Icons.Default.Home,
                    label = "Storage",
                    usedText = "${storageInfo.usedFormatted} / ${storageInfo.totalFormatted}",
                    percentage = storageInfo.usedPercentage,
                    color = Color(0xFFFF0000)
                )
            }
            
            if (memoryInfo != null) {
                ResourceInfoRow(
                    icon = Icons.Default.Refresh,
                    label = "Memory (RAM)",
                    usedText = "${memoryInfo.availableFormatted} Free",
                    percentage = memoryInfo.usedPercentage,
                    color = Color(0xFFFF0000)
                )
            }
        }
    }
}

@Composable
fun ResourceInfoRow(
    icon: ImageVector,
    label: String,
    usedText: String,
    percentage: Float,
    color: Color
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(icon, contentDescription = null, tint = Color(0xFFFF0000), modifier = Modifier.size(18.dp))
                Text(label, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
            Text(usedText, color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        }
        Box(modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFF1A1A1A))) {
            Box(modifier = Modifier.fillMaxWidth(fraction = percentage / 100f).fillMaxHeight().background(color))
        }
    }
}

@Composable
fun SecurityFeaturesCard() {
    Card(
        modifier = Modifier.fillMaxWidth().border(1.dp, Color.White.copy(alpha = 0.05f), RoundedCornerShape(16.dp)),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF0A0A0A)),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFFFF0000))
                Text("Active Protection", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
            
            Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                SecurityFeature("DoD 5220.22-M Compliant")
                SecurityFeature("3-Pass Overwrite Enabled")
                SecurityFeature("Verification Engine Core")
                SecurityFeature("100% Offline Processing")
            }
        }
    }
}

@Composable
fun SecurityFeature(title: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(
            modifier = Modifier.clip(CircleShape).border(1.dp, Color(0xFFFF0000).copy(alpha=0.3f), CircleShape).background(Color(0xFFFF0000).copy(alpha=0.2f)).padding(6.dp)
        ) {
            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color(0xFFFF0000))
        }
        Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun AppInfoCard() {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Default.Lock, contentDescription = null, tint = Color(0xFFFF0000), modifier = Modifier.size(20.dp))
            Text("SEVE", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black)
            Box(modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Color(0xFF1A1A1A)).border(1.dp, Color.White.copy(alpha=0.1f)).padding(horizontal = 12.dp, vertical = 4.dp)) {
                Text("v1.1.3", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
        Text("SECURE • PRIVATE • RELIABLE", color = Color.White.copy(alpha = 0.5f), fontSize = 11.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
    }
}
