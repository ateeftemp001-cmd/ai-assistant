package com.example.ui

import android.Manifest
import android.content.Context
import android.media.projection.MediaProjectionManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.engine.PermissionChecker
import com.example.ui.screens.AssistantConsoleScreen
import com.example.ui.screens.CommandCenterScreen
import com.example.ui.screens.PermissionsChecklistScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.DeepCyanContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

enum class NovaTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    COMMAND(R.string.nav_home, Icons.Filled.Home, Icons.Outlined.Home, "tab_command"),
    CONSOLE(R.string.nav_console, Icons.Filled.GraphicEq, Icons.Outlined.GraphicEq, "tab_console"),
    SETUP(R.string.nav_permissions, Icons.Filled.Checklist, Icons.Outlined.Checklist, "tab_setup"),
    SETTINGS(R.string.nav_settings, Icons.Filled.Settings, Icons.Outlined.Settings, "tab_settings")
}

@Composable
fun NovaApp(
    viewModel: AssistantViewModel = viewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val listeningState by viewModel.listeningState.collectAsStateWithLifecycle()
    val serviceRunning by viewModel.serviceRunning.collectAsStateWithLifecycle()
    val lastTranscript by viewModel.lastTranscript.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val permissionStatus by viewModel.permissionStatus.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val overlayState by viewModel.overlayState.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(NovaTab.COMMAND) }

    // Refresh permissions whenever returning from Android Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val micLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshPermissions()
    }

    val notificationsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshPermissions()
    }

    val projectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        viewModel.onMediaProjectionResult(result.resultCode, result.data)
    }

    val requestMic: () -> Unit = {
        micLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    val requestOverlay: () -> Unit = {
        runCatching { context.startActivity(PermissionChecker.overlaySettingsIntent(context)) }
    }

    val requestAccessibility: () -> Unit = {
        runCatching { context.startActivity(PermissionChecker.accessibilitySettingsIntent()) }
    }

    val requestMediaProjection: () -> Unit = {
        val mgr = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projectionLauncher.launch(mgr.createScreenCaptureIntent())
    }

    val requestNotifications: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationsLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            runCatching { context.startActivity(PermissionChecker.appDetailsIntent(context)) }
        }
    }

    val requestBattery: () -> Unit = {
        runCatching { context.startActivity(PermissionChecker.batteryOptimizationIntent(context)) }
            .onFailure {
                runCatching { context.startActivity(PermissionChecker.appDetailsIntent(context)) }
            }
    }

    val missingPermissionsCount = 6 - permissionStatus.grantedCount

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = ObsidianBg,
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useRail) {
                    NavigationBar(containerColor = CarbonSurface) {
                        NovaTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                modifier = Modifier.testTag(tab.testTag),
                                icon = {
                                    TabIconWithBadge(
                                        tab = tab,
                                        selected = selected,
                                        missingCount = missingPermissionsCount
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = ElectricCyan,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = DeepCyanContainer,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                )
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
                    NavigationRail(containerColor = CarbonSurface) {
                        NovaTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                modifier = Modifier.testTag(tab.testTag),
                                icon = {
                                    TabIconWithBadge(
                                        tab = tab,
                                        selected = selected,
                                        missingCount = missingPermissionsCount
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = ElectricCyan,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = DeepCyanContainer,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                )
                            )
                        }
                    }
                }

                when (currentTab) {
                    NovaTab.COMMAND -> CommandCenterScreen(
                        settings = settings,
                        listeningState = listeningState,
                        serviceRunning = serviceRunning,
                        statusBanner = statusBanner,
                        lastTranscript = lastTranscript,
                        permissionStatus = permissionStatus,
                        pendingAction = overlayState.pendingAction,
                        onToggleService = {
                            if (serviceRunning) {
                                viewModel.stopWakeWordService()
                            } else {
                                val status = PermissionChecker.checkAll(context)
                                if (!status.recordAudio) {
                                    requestMic()
                                } else {
                                    viewModel.startWakeWordService()
                                }
                            }
                        },
                        onSpeakNow = {
                            val status = PermissionChecker.checkAll(context)
                            if (!status.recordAudio) {
                                requestMic()
                            } else {
                                viewModel.triggerOneShotListen()
                            }
                        },
                        onSafetyModeChange = viewModel::updateSafetyMode,
                        onSubmitCommand = viewModel::submitCommand,
                        onConfirmAction = viewModel::confirmPendingAction,
                        onCancelAction = viewModel::cancelPendingAction,
                        onOpenPermissions = { currentTab = NovaTab.SETUP }
                    )

                    NovaTab.CONSOLE -> AssistantConsoleScreen(
                        assistantName = settings.assistantName,
                        messages = messages,
                        onClearHistory = viewModel::clearConsole
                    )

                    NovaTab.SETUP -> PermissionsChecklistScreen(
                        status = permissionStatus,
                        onRequestMic = requestMic,
                        onRequestOverlay = requestOverlay,
                        onRequestAccessibility = requestAccessibility,
                        onRequestMediaProjection = requestMediaProjection,
                        onRequestNotifications = requestNotifications,
                        onRequestBatteryOptimization = requestBattery
                    )

                    NovaTab.SETTINGS -> SettingsScreen(
                        settings = settings,
                        onSaveIdentity = { name, wake ->
                            viewModel.updateAssistantName(name)
                            viewModel.updateWakePhrase(wake)
                        },
                        onSaveGeminiKey = viewModel::updateGeminiApiKey,
                        onToggleTts = viewModel::updateTtsEnabled,
                        onToggleOverlay = viewModel::updateOverlayEnabled
                    )
                }
            }
        }
    }
}

@Composable
private fun TabIconWithBadge(
    tab: NovaTab,
    selected: Boolean,
    missingCount: Int
) {
    val icon = if (selected) tab.selectedIcon else tab.unselectedIcon
    if (tab == NovaTab.SETUP && missingCount > 0) {
        BadgedBox(
            badge = {
                Badge {
                    Text(missingCount.toString(), color = TextPrimary)
                }
            }
        ) {
            Icon(imageVector = icon, contentDescription = stringResource(tab.labelRes))
        }
    } else {
        Icon(imageVector = icon, contentDescription = stringResource(tab.labelRes))
    }
}
