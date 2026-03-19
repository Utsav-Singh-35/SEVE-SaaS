package com.seve.app.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.List
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.seve.app.ui.home.HomeScreen
import com.seve.app.ui.media.MediaScreen
import com.seve.app.ui.deletion.DeletionScreen
import com.seve.app.ui.format.FormatScreen
import com.seve.app.ui.splash.SplashScreen
import com.seve.app.ui.appmanager.AppManagerScreen
import com.seve.app.ui.security.PermissionScannerScreen
import com.seve.app.ui.security.SideloadedAppsScreen
import com.seve.app.ui.security.BehaviorMonitorScreen
import com.seve.app.ui.monitor.BatteryCpuScreen
import com.seve.app.ui.monitor.ApkScannerScreen
import com.seve.app.ui.monitor.NetworkMonitorScreen
import com.seve.app.ui.scanner.ScannerViewModel
import com.seve.app.util.PermissionHelper
import androidx.hilt.navigation.compose.hiltViewModel

sealed class Screen(
    val route: String,
    val title: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    object Splash : Screen("splash", "Splash", Icons.Filled.Home, Icons.Outlined.Home)
    object Home : Screen("home", "Home", Icons.Filled.Home, Icons.Outlined.Home)
    object Media : Screen("media", "Media", Icons.Filled.List, Icons.Outlined.List)
    object AppManager : Screen("appmanager", "Apps", Icons.Filled.Settings, Icons.Outlined.Settings)
    object Format : Screen("format", "Format", Icons.Filled.Delete, Icons.Outlined.Delete)
    object Deletion : Screen("deletion", "Deletion", Icons.Filled.Home, Icons.Outlined.Home)
    object PermissionScanner : Screen("permission_scanner", "Permissions", Icons.Filled.Settings, Icons.Outlined.Settings)
    object SideloadedApps : Screen("sideloaded_apps", "Sideloaded", Icons.Filled.Settings, Icons.Outlined.Settings)
    object BehaviorMonitor : Screen("behavior_monitor", "Behavior", Icons.Filled.Settings, Icons.Outlined.Settings)
    object BatteryCpu : Screen("battery_cpu", "Battery/CPU", Icons.Filled.Settings, Icons.Outlined.Settings)
    object ApkScanner : Screen("apk_scanner", "APK Scanner", Icons.Filled.Settings, Icons.Outlined.Settings)
    object NetworkMonitor : Screen("network_monitor", "Network", Icons.Filled.Settings, Icons.Outlined.Settings)
}

@Composable
fun SeveNavigation() {
    val navController = rememberNavController()
    val items = listOf(Screen.Home, Screen.Media, Screen.AppManager, Screen.Format)
    val scannerViewModel: ScannerViewModel = hiltViewModel()
    val context = androidx.compose.ui.platform.LocalContext.current
    
    // Check permissions reactively on every composition
    val hasPermissions = PermissionHelper.hasAllPermissions(context)
    val startDestination = if (hasPermissions) Screen.Home.route else Screen.Splash.route
    
    Scaffold(
        bottomBar = {
            val navBackStackEntry by navController.currentBackStackEntryAsState()
            val currentDestination = navBackStackEntry?.destination
            
            // Only show bottom bar on main screens (not splash or deletion)
            if (currentDestination?.route != Screen.Deletion.route && 
                currentDestination?.route != Screen.Splash.route &&
                currentDestination?.route != Screen.PermissionScanner.route &&
                currentDestination?.route != Screen.SideloadedApps.route &&
                currentDestination?.route != Screen.BehaviorMonitor.route &&
                currentDestination?.route != Screen.BatteryCpu.route &&
                currentDestination?.route != Screen.ApkScanner.route &&
                currentDestination?.route != Screen.NetworkMonitor.route) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .clip(RoundedCornerShape(24.dp)),
                    shadowElevation = 8.dp,
                    tonalElevation = 3.dp
                ) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.clip(RoundedCornerShape(24.dp))
                    ) {
                        items.forEach { screen ->
                            val isSelected = currentDestination?.hierarchy?.any { it.route == screen.route } == true
                            var clicked by remember { mutableStateOf(false) }
                            
                            val scale by animateFloatAsState(
                                targetValue = if (clicked) 0.85f else 1f,
                                animationSpec = tween(durationMillis = 100),
                                finishedListener = { clicked = false }
                            )
                            
                            NavigationBarItem(
                                icon = {
                                    Icon(
                                        imageVector = if (isSelected)
                                            screen.selectedIcon
                                        else
                                            screen.unselectedIcon,
                                        contentDescription = screen.title,
                                        modifier = Modifier.scale(scale)
                                    )
                                },
                                label = { Text(screen.title) },
                                selected = isSelected,
                                onClick = {
                                    clicked = true
                                    // Auto-scan when navigating to Media tab
                                    if (screen.route == Screen.Media.route) {
                                        scannerViewModel.scanMedia()
                                    }
                                    navController.navigate(screen.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(Screen.Splash.route) {
                SplashScreen(
                    onPermissionsGranted = {
                        navController.navigate(Screen.Home.route) {
                            popUpTo(Screen.Splash.route) { inclusive = true }
                        }
                    }
                )
            }
            composable(Screen.Home.route) {
                HomeScreen(
                    viewModel = scannerViewModel,
                    onNavigateToDelete = {
                        navController.navigate(Screen.Deletion.route)
                    },
                    onNavigateToBatteryCpu = { navController.navigate(Screen.BatteryCpu.route) },
                    onNavigateToApkScanner = { navController.navigate(Screen.ApkScanner.route) },
                    onNavigateToNetworkMonitor = { navController.navigate(Screen.NetworkMonitor.route) }
                )
            }
            composable(Screen.Media.route) {
                MediaScreen(
                    viewModel = scannerViewModel,
                    onNavigateToDelete = {
                        navController.navigate(Screen.Deletion.route)
                    }
                )
            }
            composable(Screen.AppManager.route) {
                AppManagerScreen(
                    onNavigateToPermissionScanner = { navController.navigate(Screen.PermissionScanner.route) },
                    onNavigateToSideloaded = { navController.navigate(Screen.SideloadedApps.route) },
                    onNavigateToBehavior = { navController.navigate(Screen.BehaviorMonitor.route) }
                )
            }
            composable(Screen.PermissionScanner.route) {
                PermissionScannerScreen(onBack = { navController.popBackStack() })
            }
            composable(Screen.SideloadedApps.route) {
                SideloadedAppsScreen(onBack = { navController.popBackStack() })
            }
            composable(Screen.BehaviorMonitor.route) {
                BehaviorMonitorScreen(onBack = { navController.popBackStack() })
            }
            composable(Screen.BatteryCpu.route) {
                BatteryCpuScreen(onBack = { navController.popBackStack() })
            }
            composable(Screen.ApkScanner.route) {
                ApkScannerScreen(onBack = { navController.popBackStack() })
            }
            composable(Screen.NetworkMonitor.route) {
                NetworkMonitorScreen(onBack = { navController.popBackStack() })
            }
            composable(Screen.Format.route) {
                FormatScreen(
                    onFormatComplete = { scannerViewModel.scanMedia() }
                )
            }
            composable(Screen.Deletion.route) {
                val selectedFiles by scannerViewModel.selectedFiles.collectAsState()
                DeletionScreen(
                    files = selectedFiles,
                    onComplete = {
                        // Remove deleted files from the in-memory list immediately,
                        // then trigger a background rescan to fully sync with MediaStore
                        scannerViewModel.removeFiles(selectedFiles)
                        scannerViewModel.clearSelection()
                        scannerViewModel.scanMedia()
                        navController.popBackStack()
                    },
                    onCancel = {
                        navController.popBackStack()
                    }
                )
            }
        }
    }
}
