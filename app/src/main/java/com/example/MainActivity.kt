package com.example

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.configureAppCheck
import com.example.service.ScreenLingoService
import com.example.ui.ScreenLingoViewModel
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.theme.ScreenLingoTheme

enum class AppTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME("Home", Icons.Filled.Home, Icons.Outlined.Home),
    STUDIO("Translate", Icons.Filled.Translate, Icons.Outlined.Translate),
    HISTORY("History", Icons.Filled.History, Icons.Outlined.History),
    SETTINGS("Settings", Icons.Filled.Settings, Icons.Outlined.Settings)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before UI or ViewModel creation.
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            val vm: ScreenLingoViewModel = viewModel()
            val settings by vm.settings.collectAsStateWithLifecycle()

            ScreenLingoTheme(themeMode = settings.themeMode) {
                ScreenLingoApp(vm = vm)
            }
        }
    }
}

@Composable
private fun ScreenLingoApp(vm: ScreenLingoViewModel) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val settings by vm.settings.collectAsStateWithLifecycle()
    val overlayState by vm.overlayState.collectAsStateWithLifecycle()
    val studioState by vm.studioState.collectAsStateWithLifecycle()
    val allHistory by vm.filteredHistory.collectAsStateWithLifecycle()
    val favoriteHistory by vm.filteredFavorites.collectAsStateWithLifecycle()
    val totalHistoryCount by vm.allHistory.collectAsStateWithLifecycle()
    val totalFavoritesCount by vm.favoriteHistory.collectAsStateWithLifecycle()
    val searchQuery by vm.searchQuery.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(AppTab.HOME) }
    var openFavoritesByDefault by remember { mutableStateOf(false) }

    var hasOverlayPermission by remember { mutableStateOf(canDrawOverlays(context)) }
    var hasNotificationPermission by remember { mutableStateOf(hasPostNotifications(context)) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasOverlayPermission = canDrawOverlays(context)
                hasNotificationPermission = hasPostNotifications(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK && result.data != null) {
            val serviceIntent = Intent(context, ScreenLingoService::class.java).apply {
                action = ScreenLingoService.ACTION_START_PROJECTION
                putExtra(ScreenLingoService.EXTRA_RESULT_CODE, result.resultCode)
                putExtra(ScreenLingoService.EXTRA_RESULT_DATA, result.data)
            }
            ContextCompat.startForegroundService(context, serviceIntent)
            Toast.makeText(context, "Floating translator started!", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(
                context,
                "Screen capture permission is needed to translate over other apps.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted || hasPostNotifications(context)
    }

    val overlaySettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        hasOverlayPermission = canDrawOverlays(context)
    }

    fun requestOverlayPermission() {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        )
        overlaySettingsLauncher.launch(intent)
    }

    fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    fun launchMediaProjection() {
        val manager = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        mediaProjectionLauncher.launch(manager.createScreenCaptureIntent())
    }

    fun startFloatingFlow() {
        if (!canDrawOverlays(context)) {
            Toast.makeText(
                context,
                "First allow 'Display over other apps' so the bubble can float.",
                Toast.LENGTH_LONG
            ).show()
            requestOverlayPermission()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasPostNotifications(context)) {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        launchMediaProjection()
    }

    fun sendServiceAction(action: String) {
        val intent = Intent(context, ScreenLingoService::class.java).apply { this.action = action }
        context.startService(intent)
    }

    // Back from secondary tabs returns cleanly to Home dashboard.
    BackHandler(enabled = currentTab != AppTab.HOME) {
        currentTab = AppTab.HOME
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    if (tab == AppTab.HISTORY) openFavoritesByDefault = false
                                    currentTab = tab
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) }
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    if (tab == AppTab.HISTORY) openFavoritesByDefault = false
                                    currentTab = tab
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) }
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    when (currentTab) {
                        AppTab.HOME -> DashboardScreen(
                            settings = settings,
                            overlayState = overlayState,
                            hasOverlayPermission = hasOverlayPermission,
                            hasNotificationPermission = hasNotificationPermission,
                            historyCount = totalHistoryCount.size,
                            favoritesCount = totalFavoritesCount.size,
                            onStartFloating = { startFloatingFlow() },
                            onStopFloating = { sendServiceAction(ScreenLingoService.ACTION_STOP_SERVICE) },
                            onToggleBubbleVisibility = { sendServiceAction(ScreenLingoService.ACTION_TOGGLE_VISIBILITY) },
                            onToggleMinimizeBubble = { sendServiceAction(ScreenLingoService.ACTION_MINIMIZE_BUBBLE) },
                            onToggleReelsScan = { sendServiceAction(ScreenLingoService.ACTION_TOGGLE_REELS) },
                            onTriggerScanNow = { sendServiceAction(ScreenLingoService.ACTION_TRIGGER_SCAN) },
                            onOpenQuickDirection = { dir, reply ->
                                vm.setStudioDirection(dir, reply)
                                currentTab = AppTab.STUDIO
                            },
                            onOpenHistory = { favOnly ->
                                openFavoritesByDefault = favOnly
                                currentTab = AppTab.HISTORY
                            },
                            onOpenSettings = { currentTab = AppTab.SETTINGS }
                        )

                        AppTab.STUDIO -> StudioScreen(
                            state = studioState,
                            onInputChanged = vm::updateStudioInput,
                            onSelectDirection = vm::setStudioDirection,
                            onSelectStyle = vm::setStudioStyle,
                            onSwapDirection = vm::swapStudioDirection,
                            onClear = vm::clearStudio,
                            onTranslate = { vm.translateStudioText() },
                            onToggleFavorite = vm::toggleStudioFavorite,
                            onPickImageUri = vm::scanPickedImage,
                            onToggleBlock = vm::togglePickedBlock,
                            onSelectAllBlocks = vm::selectAllPickedBlocks,
                            onTranslateSelectedBlocks = vm::translateSelectedBlocks
                        )

                        AppTab.HISTORY -> HistoryScreen(
                            allItems = allHistory,
                            favoriteItems = favoriteHistory,
                            searchQuery = searchQuery,
                            favoritesOnlyInitial = openFavoritesByDefault,
                            onSearchChanged = vm::updateSearchQuery,
                            onToggleFavorite = vm::toggleRecordFavorite,
                            onDelete = vm::deleteRecord,
                            onClearAll = vm::clearAllHistory
                        )

                        AppTab.SETTINGS -> SettingsScreen(
                            settings = settings,
                            hasOverlayPermission = hasOverlayPermission,
                            hasNotificationPermission = hasNotificationPermission,
                            isCaptureActive = overlayState.isCaptureReady,
                            onRequestOverlayPermission = { requestOverlayPermission() },
                            onRequestNotificationPermission = { requestNotificationPermission() },
                            onRequestCapturePermission = { startFloatingFlow() },
                            onThemeModeChanged = vm::setThemeMode,
                            onDefaultDirectionChanged = vm::setDefaultDirection,
                            onTranslationStyleChanged = vm::setTranslationStyle,
                            onBubbleSizeChanged = vm::setBubbleSizeDp,
                            onBubbleOpacityChanged = vm::setBubbleOpacity,
                            onBubbleColorChanged = vm::setBubbleColorPreset,
                            onAutoSnapChanged = vm::setAutoSnapToEdge,
                            onReelsIntervalChanged = vm::setReelsIntervalSec,
                            onFullScreenDefaultChanged = vm::setFullScreenDefault,
                            onSaveHistoryChanged = vm::setSaveHistoryEnabled
                        )
                    }
                }
            }
        }
    }
}

private fun canDrawOverlays(context: Context): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) Settings.canDrawOverlays(context) else true

private fun hasPostNotifications(context: Context): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
