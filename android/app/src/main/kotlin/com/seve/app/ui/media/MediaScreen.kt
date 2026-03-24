package com.seve.app.ui.media

import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import java.io.File
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.seve.app.data.model.MediaFile
import com.seve.app.ui.scanner.MediaFileCard
import com.seve.app.ui.scanner.MediaTypeSection
import com.seve.app.ui.scanner.ScannerViewModel
import com.seve.app.util.PermissionHelper

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaScreen(
    viewModel: ScannerViewModel = hiltViewModel(),
    onNavigateToDelete: () -> Unit = {}
) {
    val context = LocalContext.current

    // Opens a document with the system's default viewer via FileProvider
    val openDocument: (MediaFile) -> Unit = { file ->
        try {
            val f = File(file.path)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, file.mimeType.ifBlank { "*/*" })
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(context, "No app found to open this file", Toast.LENGTH_SHORT).show()
        }
    }
    val filteredFiles by viewModel.filteredFiles.collectAsState(initial = emptyList())
    val selectedFiles by viewModel.selectedFiles.collectAsState()
    val isScanning by viewModel.isScanning.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val selectedFilter by viewModel.selectedFilter.collectAsState()
    val selectedDocumentFilter by viewModel.selectedDocumentFilter.collectAsState()
    val showTrashOnly by viewModel.showTrashOnly.collectAsState()

    // Check permissions — re-evaluated on every resume
    var hasStoragePermission by remember { mutableStateOf(PermissionHelper.hasManageStoragePermission()) }
    var hasMediaPermission by remember { mutableStateOf(PermissionHelper.hasMediaPermissions(context)) }
    var showPermissionDialog by remember { mutableStateOf(false) }

    // Launcher for media permissions (runtime request)
    val mediaPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        hasMediaPermission = results.values.all { it }
        if (hasMediaPermission) {
            viewModel.scanMedia()
        }
    }

    // Launcher for MANAGE_EXTERNAL_STORAGE (settings page)
    val storagePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        hasStoragePermission = PermissionHelper.hasManageStoragePermission()
    }

    // Re-check on every resume (user may have toggled permissions in Settings)
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasStoragePermission = PermissionHelper.hasManageStoragePermission()
                hasMediaPermission = PermissionHelper.hasMediaPermissions(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    
    // Permission explanation dialog
    if (showPermissionDialog) {
        AlertDialog(
            onDismissRequest = { showPermissionDialog = false },
            title = { Text("Storage Permission Required") },
            text = {
                Text(
                    "SEVE needs 'All files access' permission to securely erase files. " +
                    "This permission allows the app to overwrite file data before deletion.\n\n" +
                    "You will be redirected to Settings to grant this permission."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showPermissionDialog = false
                        storagePermissionLauncher.launch(
                            PermissionHelper.createManageStorageIntent(context)
                        )
                    }
                ) {
                    Text("Open Settings")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPermissionDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
    
    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = { Text("Media Files") },
                    actions = {
                        if (selectedFiles.isNotEmpty()) {
                            // Show warning if no storage permission
                            if (!hasStoragePermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                IconButton(onClick = { showPermissionDialog = true }) {
                                    Icon(Icons.Default.Refresh, "Grant permission")
                                }
                            }
                            
                            BadgedBox(
                                badge = {
                                    Badge {
                                        Text("${selectedFiles.size}")
                                    }
                                }
                            ) {
                                IconButton(
                                    onClick = {
                                        if (!hasStoragePermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                            showPermissionDialog = true
                                        } else {
                                            onNavigateToDelete()
                                        }
                                    }
                                ) {
                                    Icon(Icons.Default.Delete, "Delete selected")
                                }
                            }
                        }
                    }
                )
                
                // Search Bar
                MediaSearchBar(
                    query = searchQuery,
                    onQueryChange = { viewModel.updateSearchQuery(it) },
                    onClear = { viewModel.clearSearch() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                )
                
                // Filter Chips
                FilterChips(
                    selectedFilter = selectedFilter,
                    onFilterSelected = { viewModel.setFilter(it) },
                    showTrashOnly = showTrashOnly,
                    onTrashFilterChanged = { viewModel.setShowTrashOnly(it) },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
                
                // Document Sub-Filter (only show when Documents filter is active)
                if (selectedFilter == MediaFile.Type.DOCUMENT) {
                    DocumentFilterChips(
                        selectedDocumentFilter = selectedDocumentFilter,
                        onDocumentFilterSelected = { viewModel.setDocumentFilter(it) },
                        modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp)
                    )
                }
            }
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { viewModel.scanMedia() }) {
                Icon(Icons.Default.Refresh, "Scan")
            }
        },
        bottomBar = {
            if (selectedFiles.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Button(
                        onClick = {
                            if (!hasStoragePermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                showPermissionDialog = true
                            } else {
                                onNavigateToDelete()
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        )
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Delete ${selectedFiles.size} file${if (selectedFiles.size > 1) "s" else ""}")
                    }
                }
            }
        },
    ) { padding ->
        if (!hasMediaPermission) {
            // Permission request UI
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(64.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Storage Permission Required",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "SEVE needs access to scan and securely erase media files",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Button(onClick = {
                        mediaPermissionLauncher.launch(PermissionHelper.getRequiredMediaPermissions())
                    }) {
                        Text("Grant Permission")
                    }
                }
            }
        } else if (isScanning) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Spacer(modifier = Modifier.height(16.dp))
                    Text("Scanning media files...")
                }
            }
        } else if (filteredFiles.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(64.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "No media files found",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = if (searchQuery.isNotEmpty() || selectedFilter != null) 
                            "Try adjusting your search or filter"
                        else
                            "Tap the scan button to search for files",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                // Storage permission warning banner
                if (!hasStoragePermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Limited Access",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                                Text(
                                    text = "Grant storage permission to enable secure deletion",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                            TextButton(onClick = { showPermissionDialog = true }) {
                                Text("Grant")
                            }
                        }
                    }
                }
                
                // Group files by type
                val imageFiles = filteredFiles.filter { it.type == MediaFile.Type.IMAGE }
                val videoFiles = filteredFiles.filter { it.type == MediaFile.Type.VIDEO }
                val audioFiles = filteredFiles.filter { it.type == MediaFile.Type.AUDIO }
                val documentFiles = filteredFiles.filter { it.type == MediaFile.Type.DOCUMENT }
                val apkFiles = filteredFiles.filter { it.type == MediaFile.Type.APK }

                // APK permission sheet state
                var selectedApk by remember { mutableStateOf<MediaFile?>(null) }
                
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Images Section
                    if (imageFiles.isNotEmpty()) {
                        item(key = "images_header") {
                            MediaTypeSection(
                                title = "Images",
                                count = imageFiles.size,
                                selectedCount = imageFiles.count { selectedFiles.contains(it) },
                                onSelectAll = {
                                    if (imageFiles.all { it in selectedFiles })
                                        imageFiles.forEach { viewModel.toggleSelection(it) }
                                    else
                                        imageFiles.filter { it !in selectedFiles }.forEach { viewModel.toggleSelection(it) }
                                }
                            )
                        }
                        items(items = imageFiles, key = { it.id }) { file ->
                            MediaFileCard(
                                file = file,
                                isSelected = selectedFiles.contains(file),
                                onSelect = { viewModel.toggleSelection(file) }
                            )
                        }
                    }

                    // Videos Section
                    if (videoFiles.isNotEmpty()) {
                        item(key = "videos_header") {
                            MediaTypeSection(
                                title = "Videos",
                                count = videoFiles.size,
                                selectedCount = videoFiles.count { selectedFiles.contains(it) },
                                onSelectAll = {
                                    if (videoFiles.all { it in selectedFiles })
                                        videoFiles.forEach { viewModel.toggleSelection(it) }
                                    else
                                        videoFiles.filter { it !in selectedFiles }.forEach { viewModel.toggleSelection(it) }
                                }
                            )
                        }
                        items(items = videoFiles, key = { it.id }) { file ->
                            MediaFileCard(
                                file = file,
                                isSelected = selectedFiles.contains(file),
                                onSelect = { viewModel.toggleSelection(file) }
                            )
                        }
                    }

                    // Audio Section
                    if (audioFiles.isNotEmpty()) {
                        item(key = "audio_header") {
                            MediaTypeSection(
                                title = "Audio",
                                count = audioFiles.size,
                                selectedCount = audioFiles.count { selectedFiles.contains(it) },
                                onSelectAll = {
                                    if (audioFiles.all { it in selectedFiles })
                                        audioFiles.forEach { viewModel.toggleSelection(it) }
                                    else
                                        audioFiles.filter { it !in selectedFiles }.forEach { viewModel.toggleSelection(it) }
                                }
                            )
                        }
                        items(items = audioFiles, key = { it.id }) { file ->
                            MediaFileCard(
                                file = file,
                                isSelected = selectedFiles.contains(file),
                                onSelect = { viewModel.toggleSelection(file) }
                            )
                        }
                    }

                    // Documents Section
                    if (documentFiles.isNotEmpty()) {
                        item(key = "documents_header") {
                            MediaTypeSection(
                                title = "Documents",
                                count = documentFiles.size,
                                selectedCount = documentFiles.count { selectedFiles.contains(it) },
                                onSelectAll = {
                                    if (documentFiles.all { it in selectedFiles })
                                        documentFiles.forEach { viewModel.toggleSelection(it) }
                                    else
                                        documentFiles.filter { it !in selectedFiles }.forEach { viewModel.toggleSelection(it) }
                                }
                            )
                        }
                        items(items = documentFiles, key = { it.id }) { file ->
                            MediaFileCard(
                                file = file,
                                isSelected = selectedFiles.contains(file),
                                onSelect = { viewModel.toggleSelection(file) },
                                onOpen = openDocument
                            )
                        }
                    }

                    // APK Section
                    if (apkFiles.isNotEmpty()) {
                        item(key = "apk_header") {
                            MediaTypeSection(
                                title = "APK Files",
                                count = apkFiles.size,
                                selectedCount = apkFiles.count { selectedFiles.contains(it) },
                                onSelectAll = {
                                    if (apkFiles.all { it in selectedFiles })
                                        apkFiles.forEach { viewModel.toggleSelection(it) }
                                    else
                                        apkFiles.filter { it !in selectedFiles }.forEach { viewModel.toggleSelection(it) }
                                }
                            )
                        }
                        items(items = apkFiles, key = { it.id }) { file ->
                            MediaFileCard(
                                file = file,
                                isSelected = selectedFiles.contains(file),
                                onSelect = { viewModel.toggleSelection(file) },
                                onOpen = { selectedApk = it }
                            )
                        }
                    }
                }

                // APK Permission Bottom Sheet
                selectedApk?.let { apk ->
                    ApkPermissionSheet(
                        apkFile = apk,
                        onDismiss = { selectedApk = null }
                    )
                }
            }
        }
    }
}


@Composable
fun MediaSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier,
        placeholder = { Text("Search files...") },
        leadingIcon = {
            Icon(Icons.Default.Search, contentDescription = "Search")
        },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = onClear) {
                    Icon(Icons.Default.Close, contentDescription = "Clear")
                }
            }
        },
        singleLine = true,
        shape = MaterialTheme.shapes.medium
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilterChips(
    selectedFilter: MediaFile.Type?,
    onFilterSelected: (MediaFile.Type?) -> Unit,
    showTrashOnly: Boolean,
    onTrashFilterChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            FilterChip(
                selected = selectedFilter == null && !showTrashOnly,
                onClick = { 
                    onFilterSelected(null)
                    onTrashFilterChanged(false)
                },
                label = { Text("All") }
            )
        }
        item {
            FilterChip(
                selected = selectedFilter == MediaFile.Type.IMAGE,
                onClick = { 
                    onFilterSelected(
                        if (selectedFilter == MediaFile.Type.IMAGE) null 
                        else MediaFile.Type.IMAGE
                    )
                    onTrashFilterChanged(false)
                },
                label = { Text("Images") }
            )
        }
        item {
            FilterChip(
                selected = selectedFilter == MediaFile.Type.VIDEO,
                onClick = { 
                    onFilterSelected(
                        if (selectedFilter == MediaFile.Type.VIDEO) null 
                        else MediaFile.Type.VIDEO
                    )
                    onTrashFilterChanged(false)
                },
                label = { Text("Videos") }
            )
        }
        item {
            FilterChip(
                selected = selectedFilter == MediaFile.Type.AUDIO,
                onClick = { 
                    onFilterSelected(
                        if (selectedFilter == MediaFile.Type.AUDIO) null 
                        else MediaFile.Type.AUDIO
                    )
                    onTrashFilterChanged(false)
                },
                label = { Text("Audio") }
            )
        }
        item {
            FilterChip(
                selected = selectedFilter == MediaFile.Type.DOCUMENT,
                onClick = { 
                    onFilterSelected(
                        if (selectedFilter == MediaFile.Type.DOCUMENT) null 
                        else MediaFile.Type.DOCUMENT
                    )
                    onTrashFilterChanged(false)
                },
                label = { Text("Documents") }
            )
        }
        item {
            FilterChip(
                selected = selectedFilter == MediaFile.Type.APK,
                onClick = {
                    onFilterSelected(
                        if (selectedFilter == MediaFile.Type.APK) null
                        else MediaFile.Type.APK
                    )
                    onTrashFilterChanged(false)
                },
                label = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("📦")
                        Text("APK")
                    }
                }
            )
        }
        item {
            FilterChip(
                selected = showTrashOnly,
                onClick = { 
                    onTrashFilterChanged(!showTrashOnly)
                    if (!showTrashOnly) {
                        onFilterSelected(null)
                    }
                },
                label = { 
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("🗑️")
                        Text("Trash")
                    }
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.errorContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onErrorContainer
                )
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentFilterChips(
    selectedDocumentFilter: MediaFile.DocumentType?,
    onDocumentFilterSelected: (MediaFile.DocumentType?) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            FilterChip(
                selected = selectedDocumentFilter == null,
                onClick = { onDocumentFilterSelected(null) },
                label = { Text("All Docs") }
            )
        }
        item {
            FilterChip(
                selected = selectedDocumentFilter == MediaFile.DocumentType.PDF,
                onClick = { 
                    onDocumentFilterSelected(
                        if (selectedDocumentFilter == MediaFile.DocumentType.PDF) null 
                        else MediaFile.DocumentType.PDF
                    )
                },
                label = { Text("PDF") }
            )
        }
        item {
            FilterChip(
                selected = selectedDocumentFilter == MediaFile.DocumentType.WORD,
                onClick = { 
                    onDocumentFilterSelected(
                        if (selectedDocumentFilter == MediaFile.DocumentType.WORD) null 
                        else MediaFile.DocumentType.WORD
                    )
                },
                label = { Text("Word") }
            )
        }
        item {
            FilterChip(
                selected = selectedDocumentFilter == MediaFile.DocumentType.EXCEL,
                onClick = { 
                    onDocumentFilterSelected(
                        if (selectedDocumentFilter == MediaFile.DocumentType.EXCEL) null 
                        else MediaFile.DocumentType.EXCEL
                    )
                },
                label = { Text("Excel") }
            )
        }
        item {
            FilterChip(
                selected = selectedDocumentFilter == MediaFile.DocumentType.POWERPOINT,
                onClick = { 
                    onDocumentFilterSelected(
                        if (selectedDocumentFilter == MediaFile.DocumentType.POWERPOINT) null 
                        else MediaFile.DocumentType.POWERPOINT
                    )
                },
                label = { Text("PowerPoint") }
            )
        }
        item {
            FilterChip(
                selected = selectedDocumentFilter == MediaFile.DocumentType.TEXT,
                onClick = { 
                    onDocumentFilterSelected(
                        if (selectedDocumentFilter == MediaFile.DocumentType.TEXT) null 
                        else MediaFile.DocumentType.TEXT
                    )
                },
                label = { Text("Text") }
            )
        }
    }
}

// Permissions considered risky / dangerous
private val riskyPermissions = setOf(
    "android.permission.READ_CONTACTS",
    "android.permission.WRITE_CONTACTS",
    "android.permission.READ_CALL_LOG",
    "android.permission.WRITE_CALL_LOG",
    "android.permission.PROCESS_OUTGOING_CALLS",
    "android.permission.READ_SMS",
    "android.permission.SEND_SMS",
    "android.permission.RECEIVE_SMS",
    "android.permission.RECEIVE_MMS",
    "android.permission.RECORD_AUDIO",
    "android.permission.CAMERA",
    "android.permission.ACCESS_FINE_LOCATION",
    "android.permission.ACCESS_COARSE_LOCATION",
    "android.permission.ACCESS_BACKGROUND_LOCATION",
    "android.permission.READ_EXTERNAL_STORAGE",
    "android.permission.WRITE_EXTERNAL_STORAGE",
    "android.permission.MANAGE_EXTERNAL_STORAGE",
    "android.permission.READ_MEDIA_IMAGES",
    "android.permission.READ_MEDIA_VIDEO",
    "android.permission.READ_MEDIA_AUDIO",
    "android.permission.GET_ACCOUNTS",
    "android.permission.USE_BIOMETRIC",
    "android.permission.USE_FINGERPRINT",
    "android.permission.BODY_SENSORS",
    "android.permission.ACTIVITY_RECOGNITION",
    "android.permission.READ_PHONE_STATE",
    "android.permission.CALL_PHONE",
    "android.permission.BIND_DEVICE_ADMIN",
    "android.permission.SYSTEM_ALERT_WINDOW",
    "android.permission.REQUEST_INSTALL_PACKAGES",
    "android.permission.PACKAGE_USAGE_STATS",
    "android.permission.BIND_ACCESSIBILITY_SERVICE",
    "android.permission.RECEIVE_BOOT_COMPLETED"
)

private fun calcRiskScore(dangerous: List<String>): Int {
    var score = 0
    dangerous.forEach { perm ->
        score += when (perm) {
            "android.permission.BIND_ACCESSIBILITY_SERVICE" -> 30
            "android.permission.SYSTEM_ALERT_WINDOW" -> 25
            "android.permission.READ_SMS", "android.permission.SEND_SMS" -> 20
            "android.permission.ACCESS_FINE_LOCATION" -> 15
            "android.permission.RECORD_AUDIO", "android.permission.CAMERA" -> 15
            "android.permission.RECEIVE_BOOT_COMPLETED" -> 10
            else -> 10
        }
    }
    return score
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApkPermissionSheet(
    apkFile: com.seve.app.data.model.MediaFile,
    onDismiss: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current

    val permissions = remember(apkFile.path) {
        try {
            val info = context.packageManager.getPackageArchiveInfo(
                apkFile.path, PackageManager.GET_PERMISSIONS
            )
            info?.requestedPermissions?.toList() ?: emptyList()
        } catch (e: Exception) { emptyList() }
    }

    val dangerous = remember(permissions) { permissions.filter { it in riskyPermissions } }
    val normal    = remember(permissions) { permissions.filter { it !in riskyPermissions } }
    val score     = remember(dangerous) { calcRiskScore(dangerous) }
    val riskLevel = when {
        score >= 60 -> "Dangerous"
        score >= 30 -> "Suspicious"
        else        -> "Safe"
    }
    val riskColor = when (riskLevel) {
        "Dangerous"  -> Color(0xFFE53935)
        "Suspicious" -> Color(0xFFFFC107)
        else         -> Color(0xFF4CAF50)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1A1A1A)
    ) {
        LazyColumn(
            modifier = androidx.compose.ui.Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 32.dp)
        ) {
            // Header — app name + risk summary
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        apkFile.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Row(
                        modifier = androidx.compose.ui.Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Risk Score", color = Color.White.copy(alpha = 0.6f),
                                style = MaterialTheme.typography.bodySmall)
                            Text(
                                "$score",
                                color = riskColor,
                                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                        Surface(
                            color = riskColor.copy(alpha = 0.2f),
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp)
                        ) {
                            Text(
                                riskLevel,
                                color = riskColor,
                                modifier = androidx.compose.ui.Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Divider(color = Color.White.copy(alpha = 0.1f))
                    Text(
                        "Total: ${permissions.size}  |  Dangerous: ${dangerous.size}",
                        color = Color.White.copy(alpha = 0.7f),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            // Dangerous permissions
            if (dangerous.isNotEmpty()) {
                item {
                    Text(
                        "⚠️ Dangerous Permissions (${dangerous.size})",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color(0xFFE53935),
                        fontWeight = FontWeight.SemiBold
                    )
                }
                items(dangerous) { perm ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF2A0000)),
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp)
                    ) {
                        Row(
                            modifier = androidx.compose.ui.Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            androidx.compose.material3.Icon(
                                androidx.compose.material.icons.Icons.Default.Warning,
                                contentDescription = null,
                                tint = Color(0xFFE53935),
                                modifier = androidx.compose.ui.Modifier.size(16.dp)
                            )
                            Column {
                                Text(
                                    perm.substringAfterLast('.'),
                                    color = Color(0xFFE53935),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    perm,
                                    color = Color.White.copy(alpha = 0.5f),
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // Normal permissions
            if (normal.isNotEmpty()) {
                item {
                    Spacer(androidx.compose.ui.Modifier.height(4.dp))
                    Text(
                        "Normal Permissions (${normal.size})",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White.copy(alpha = 0.7f),
                        fontWeight = FontWeight.SemiBold
                    )
                }
                items(normal) { perm ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF222222)),
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp)
                    ) {
                        Row(
                            modifier = androidx.compose.ui.Modifier.fillMaxWidth().padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            androidx.compose.material3.Icon(
                                androidx.compose.material.icons.Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = Color(0xFF4CAF50).copy(alpha = 0.7f),
                                modifier = androidx.compose.ui.Modifier.size(14.dp)
                            )
                            Text(
                                perm.substringAfterLast('.'),
                                color = Color.White.copy(alpha = 0.7f),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }

            if (permissions.isEmpty()) {
                item {
                    Text(
                        "No permissions declared",
                        color = Color.White.copy(alpha = 0.5f),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
    }
}

@Composable
fun PermissionRow(permission: String, isRisky: Boolean) {
    val shortName = permission.substringAfterLast('.')
    Row(
        modifier = androidx.compose.ui.Modifier
            .fillMaxWidth()
            .background(
                if (isRisky) Color(0x22E53935) else Color.Transparent,
                shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp)
            )
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(text = if (isRisky) "🔴" else "🟢", fontSize = 12.sp)
        Column {
            Text(
                text = shortName,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (isRisky) FontWeight.SemiBold else FontWeight.Normal,
                color = if (isRisky) Color(0xFFE53935) else MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = permission,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}
