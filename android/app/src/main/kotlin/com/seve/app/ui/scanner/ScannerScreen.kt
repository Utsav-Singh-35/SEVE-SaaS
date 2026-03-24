package com.seve.app.ui.scanner

import android.Manifest
import android.net.Uri
import android.os.Build
import coil.request.ImageRequest
import coil.decode.VideoFrameDecoder
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Android
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.rememberMultiplePermissionsState
import com.seve.app.data.model.MediaFile
import com.seve.app.ui.components.SystemInfoCard

@OptIn(ExperimentalPermissionsApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ScannerScreen(
    viewModel: ScannerViewModel = hiltViewModel()
) {
    val mediaFiles by viewModel.mediaFiles.collectAsState()
    val selectedFiles by viewModel.selectedFiles.collectAsState()
    val isScanning by viewModel.isScanning.collectAsState()
    val storageInfo by viewModel.storageInfo.collectAsState()
    val memoryInfo by viewModel.memoryInfo.collectAsState()
    
    // Request permissions
    val permissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        listOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_AUDIO
        )
    } else {
        listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }
    
    val permissionsState = rememberMultiplePermissionsState(permissions)
    
    LaunchedEffect(Unit) {
        if (!permissionsState.allPermissionsGranted) {
            permissionsState.launchMultiplePermissionRequest()
        }
    }
    
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("SEVE - Media Scanner") },
                actions = {
                    if (selectedFiles.isNotEmpty()) {
                        BadgedBox(
                            badge = {
                                Badge {
                                    Text("${selectedFiles.size}")
                                }
                            }
                        ) {
                            IconButton(onClick = { /* Navigate to erase */ }) {
                                Icon(Icons.Default.Delete, "Delete selected")
                            }
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { viewModel.scanMedia() }
            ) {
                Icon(Icons.Default.Refresh, "Scan")
            }
        }
    ) { padding ->
        if (!permissionsState.allPermissionsGranted) {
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
                        imageVector = Icons.Default.Lock,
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
                    Button(onClick = { permissionsState.launchMultiplePermissionRequest() }) {
                        Text("Grant Permission")
                    }
                }
            }
        } else if (isScanning) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Spacer(modifier = Modifier.height(16.dp))
                    Text("Scanning media files...")
                }
            }
        } else if (mediaFiles.isEmpty()) {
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
                        text = "Tap the scan button to search for files",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            // Group files by type
            val imageFiles = mediaFiles.filter { it.type == MediaFile.Type.IMAGE }
            val videoFiles = mediaFiles.filter { it.type == MediaFile.Type.VIDEO }
            val audioFiles = mediaFiles.filter { it.type == MediaFile.Type.AUDIO }
            
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // System Info Section
                item(key = "system_info") {
                    SystemInfoCard(
                        storageInfo = storageInfo,
                        memoryInfo = memoryInfo
                    )
                }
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
            }
        }
    }
}

@Composable
fun MediaTypeSection(
    title: String,
    count: Int,
    selectedCount: Int,
    onSelectAll: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.primary
        )
        if (onSelectAll != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Checkbox(
                    checked = count > 0 && selectedCount == count,
                    onCheckedChange = { onSelectAll() }
                )
                Text(
                    text = if (selectedCount == count && count > 0) "Deselect All" else "Select All",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            Text(
                text = if (selectedCount > 0) "$selectedCount/$count selected" else "$count files",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
    Divider()
}

@Composable
fun MediaFileCard(
    file: MediaFile,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onOpen: ((MediaFile) -> Unit)? = null
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if ((file.type == MediaFile.Type.DOCUMENT || file.type == MediaFile.Type.APK) && onOpen != null)
                    Modifier.clickable { onOpen(file) }
                else Modifier
            ),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected)
                MaterialTheme.colorScheme.primaryContainer
            else
                MaterialTheme.colorScheme.surface
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Preview thumbnail
            MediaPreview(file = file)

            Spacer(modifier = Modifier.width(12.dp))

            // File info
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = file.name,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 2
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = file.getSizeFormatted(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Checkbox
            Checkbox(
                checked = isSelected,
                onCheckedChange = { onSelect() }
            )
        }
    }
}

@Composable
fun MediaPreview(file: MediaFile) {
    val context = LocalContext.current
    Box(
        modifier = Modifier
            .size(64.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outline,
                shape = RoundedCornerShape(8.dp)
            ),
        contentAlignment = Alignment.Center
    ) {
        when (file.type) {
            MediaFile.Type.IMAGE -> {
                AsyncImage(
                    model = file.path,
                    contentDescription = file.name,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }
            MediaFile.Type.VIDEO -> {
                // Load video thumbnail via Coil's VideoFrameDecoder
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(Uri.parse("file://${file.path}"))
                        .decoderFactory { result, options, _ ->
                            VideoFrameDecoder(result.source, options)
                        }
                        .build(),
                    contentDescription = file.name,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                // Play icon overlay
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = androidx.compose.ui.graphics.Color.White
                    )
                }
            }
            MediaFile.Type.AUDIO -> {
                Icon(
                    imageVector = Icons.Default.MusicNote,
                    contentDescription = null,
                    modifier = Modifier.size(32.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            MediaFile.Type.DOCUMENT -> {
                Icon(
                    imageVector = Icons.Default.Description,
                    contentDescription = null,
                    modifier = Modifier.size(32.dp),
                    tint = MaterialTheme.colorScheme.error
                )
            }
            MediaFile.Type.APK -> {
                Icon(
                    imageVector = Icons.Default.Android,
                    contentDescription = null,
                    modifier = Modifier.size(32.dp),
                    tint = androidx.compose.ui.graphics.Color(0xFF4CAF50)
                )
            }
        }
    }
}
