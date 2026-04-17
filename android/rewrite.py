import codecs
path = r"d:\Andoid-APP-SEVE\seve-phase1\app\src\main\kotlin\com\seve\app\ui\home\HomeScreen.kt"

with codecs.open(path, 'r', 'utf-8') as f:
    content = f.read().replace('\r\n', '\n')

start_idx = content.find("@Composable\nfun EnhancedStatsCard(")
end_idx = content.find("        \n        SecurityFeaturesCard()", start_idx)
if end_idx == -1: end_idx = content.find("        SecurityFeaturesCard()", start_idx)

stats_section = content[start_idx:end_idx].strip()

new_content = """package com.seve.app.ui.home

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

""" + stats_section + """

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
"""

with codecs.open(path, 'w', 'utf-8') as f:
    f.write(new_content)
print("fixed")
