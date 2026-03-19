package com.seve.app.ui.media

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
            FloatingActionButton(
                onClick = { viewModel.scanMedia() }
            ) {
                Icon(Icons.Default.Refresh, "Scan")
            }
        },
        bottomBar = {
            // Bottom action bar (like Android file manager)
            if (filteredFiles.isNotEmpty()) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .clip(RoundedCornerShape(24.dp)),
                    shadowElevation = 8.dp,
                    tonalElevation = 3.dp
                ) {
                    BottomAppBar(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.clip(RoundedCornerShape(24.dp))
                    ) {
                        val allSelected = filteredFiles.isNotEmpty() && 
                                        filteredFiles.all { it in selectedFiles }
                        
                        var selectAllClicked by remember { mutableStateOf(false) }
                        var deleteClicked by remember { mutableStateOf(false) }
                        
                        val selectAllScale by animateFloatAsState(
                            targetValue = if (selectAllClicked) 0.85f else 1f,
                            animationSpec = tween(durationMillis = 100),
                            finishedListener = { selectAllClicked = false }
                        )
                        
                        val deleteScale by animateFloatAsState(
                            targetValue = if (deleteClicked) 0.85f else 1f,
                            animationSpec = tween(durationMillis = 100),
                            finishedListener = { deleteClicked = false }
                        )
                        
                        // Select All / Deselect All
                        TextButton(
                            onClick = {
                                selectAllClicked = true
                                if (allSelected) {
                                    viewModel.deselectAll()
                                } else {
                                    viewModel.selectAllFiltered()
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .scale(selectAllScale)
                        ) {
                            Icon(
                                imageVector = if (allSelected) Icons.Default.Close else Icons.Default.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (allSelected) "Deselect All" else "Select All")
                        }
                        
                        // Selection count
                        if (selectedFiles.isNotEmpty()) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = MaterialTheme.shapes.small
                            ) {
                                Text(
                                    text = "${selectedFiles.size} selected",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                            
                            Spacer(modifier = Modifier.width(8.dp))
                            
                            // Delete button
                            Button(
                                onClick = {
                                    deleteClicked = true
                                    if (!hasStoragePermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                        showPermissionDialog = true
                                    } else {
                                        onNavigateToDelete()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error
                                ),
                                modifier = Modifier.scale(deleteScale)
                            ) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Delete")
                            }
                        }
                    }
                }
            }
        }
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
                                selectedCount = imageFiles.count { selectedFiles.contains(it) }
                            )
                        }
                        items(
                            items = imageFiles,
                            key = { it.id }
                        ) { file ->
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
                                selectedCount = videoFiles.count { selectedFiles.contains(it) }
                            )
                        }
                        items(
                            items = videoFiles,
                            key = { it.id }
                        ) { file ->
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
                                selectedCount = audioFiles.count { selectedFiles.contains(it) }
                            )
                        }
                        items(
                            items = audioFiles,
                            key = { it.id }
                        ) { file ->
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
                                selectedCount = documentFiles.count { selectedFiles.contains(it) }
                            )
                        }
                        items(
                            items = documentFiles,
                            key = { it.id }
                        ) { file ->
                            MediaFileCard(
                                file = file,
                                isSelected = selectedFiles.contains(file),
                                onSelect = { viewModel.toggleSelection(file) }
                            )
                        }
                    }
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
