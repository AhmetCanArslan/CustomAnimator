package com.arslan.customanimator

import android.content.res.Resources
import androidx.annotation.StringRes
import java.text.Collator
import androidx.lifecycle.compose.LocalLifecycleOwner
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AddToHomeScreen
import androidx.compose.material.icons.filled.AppShortcut
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Downloading
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.PlaylistRemove
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.ScreenLockRotation
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Screenshot
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Snooze
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.WebAsset
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.VideogameAsset
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.AutoMode
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.SettingsInputAntenna
import androidx.compose.material.icons.filled.DeveloperMode
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.arslan.customanimator.utils.DeveloperOptionsManager
import com.arslan.customanimator.utils.LiveUpdatesManager
import com.arslan.customanimator.utils.SettingsManager
import com.arslan.customanimator.utils.ShizukuHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.arslan.customanimator.utils.LocalShizukuPermission
import com.arslan.customanimator.utils.LocalWriteSecureSettings

@Composable
fun ToolsScreenContent(
    modifier: Modifier = Modifier,
    hasShizukuPermission: Boolean = LocalShizukuPermission.current,
    hasWriteSecureSettings: Boolean = LocalWriteSecureSettings.current,
    onNavigateToGraphicsApiOverride: () -> Unit,
    onNavigateToHwuiTweaks: () -> Unit,
    onNavigateToAppThreading: () -> Unit,
    onNavigateToRefreshRate: () -> Unit,
    onNavigateToQsTiles: () -> Unit,
    onNavigateToScreenshotActions: () -> Unit,
    onNavigateToWifiPasswords: () -> Unit,
    onNavigateToHotspotManager: () -> Unit,
    onNavigateToAlarmRevealer: () -> Unit,
    onNavigateToCarrierName: () -> Unit,
    onNavigateToOtpCopier: () -> Unit,
    onNavigateToLiveUpdates: () -> Unit,
    onNavigateToStatusBarIcons: () -> Unit,
    onNavigateToSystemColors: () -> Unit,
    onNavigateToButtonRemapper: () -> Unit,
    onNavigateToDebloater: () -> Unit,
    onNavigateToCompileBooster: () -> Unit,
    onNavigateToShortcuts: () -> Unit,
    onNavigateToIconChanger: () -> Unit,
    onNavigateToApkExtractor: () -> Unit,
    onNavigateToApkInstaller: () -> Unit,
    onNavigateToActivityManager: () -> Unit,
    onNavigateToSettingsDatabase: () -> Unit,
    onNavigateToDeviceHealth: () -> Unit,
    onNavigateToNfcTools: () -> Unit,
    onNavigateToStandbyBuckets: () -> Unit,
    onNavigateToAppOps: () -> Unit,
    onNavigateToActivityHistory: () -> Unit,
    onNavigateToDataLimits: () -> Unit,
    onNavigateToWifiAnalyzer: () -> Unit,
    onNavigateToAutoForceStop: () -> Unit,
    onNavigateToAutoPermissionDisabler: () -> Unit,
    listState: LazyListState = rememberLazyListState()
) {
    val context = LocalContext.current
    val isPremium by rememberIsPremium()
    val resources = LocalResources.current
    val openSetup = LocalOpenSetupGuide.current
    val contentResolver = context.contentResolver
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val liveUpdatesUnsupported = stringResource(R.string.live_updates_unsupported)

    var canWriteSystemSettings by remember { mutableStateOf(ShizukuHelper.canWriteSystemSettings(context)) }
    var fancyImeDisabled by remember { mutableStateOf(DeveloperOptionsManager.isFancyImeAnimationsDisabled(contentResolver)) }
    var rotationSuggestionsDisabled by remember { mutableStateOf(DeveloperOptionsManager.isRotationSuggestionsDisabled(contentResolver)) }
    var highVolumeWarningDisabled by remember { mutableStateOf(DeveloperOptionsManager.isHighVolumeWarningDisabled(context)) }
    var highVolumeWarningPending by remember { mutableStateOf(DeveloperOptionsManager.isHighVolumeWarningPendingRestart(context)) }
    var isRotationLocked by remember { mutableStateOf(!DeveloperOptionsManager.isAutoRotationEnabled(contentResolver)) }
    var userRotation by remember { mutableStateOf(DeveloperOptionsManager.getUserRotation(contentResolver)) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                canWriteSystemSettings = ShizukuHelper.canWriteSystemSettings(context)
                fancyImeDisabled = DeveloperOptionsManager.isFancyImeAnimationsDisabled(contentResolver)
                rotationSuggestionsDisabled = DeveloperOptionsManager.isRotationSuggestionsDisabled(contentResolver)
                DeveloperOptionsManager.reapplyHighVolumeWarning(context)
                highVolumeWarningDisabled = DeveloperOptionsManager.isHighVolumeWarningDisabled(context)
                highVolumeWarningPending = DeveloperOptionsManager.isHighVolumeWarningPendingRestart(context)
                isRotationLocked = !DeveloperOptionsManager.isAutoRotationEnabled(contentResolver)
                userRotation = DeveloperOptionsManager.getUserRotation(contentResolver)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var collapsedSections by remember { mutableStateOf(SettingsManager.getCollapsedToolSections(context)) }
    val toggleSection: (String) -> Unit = { section ->
        collapsedSections = if (section in collapsedSections) collapsedSections - section else collapsedSections + section
        SettingsManager.setCollapsedToolSections(context, collapsedSections)
    }

    val secureToggleEnabled = hasShizukuPermission || hasWriteSecureSettings
    val systemToggleEnabled = hasShizukuPermission || canWriteSystemSettings

    val applyToggle: (Boolean, (Boolean) -> Unit, () -> Boolean) -> Unit = { newValue, setState, action ->
        setState(newValue)
        coroutineScope.launch {
            val success = withContext(Dispatchers.IO) { action() }
            if (!success) {
                setState(!newValue)
                Toast.makeText(context, ShizukuHelper.failureMessage(context), Toast.LENGTH_SHORT).show()
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            if (!hasShizukuPermission) {
                item {
                    Column {
                        SetupNudgeCard(
                            message = stringResource(R.string.developer_needs_shizuku),
                            onOpenSetup = openSetup
                        )
                        Spacer(modifier = Modifier.height(24.dp))
                    }
                }
            }

            collapsibleCardSection(
                "apps",
                R.string.tools_section_apps,
                Icons.Filled.Apps,
                collapsedSections,
                toggleSection,
                *resources.sortedByTitle(
                    toolRow(R.string.debloater) {
                        NavigationRow(
                            icon = Icons.Filled.DeleteSweep,
                            title = stringResource(R.string.debloater),
                            description = stringResource(R.string.debloater_desc),
                            onClick = onNavigateToDebloater
                        )
                    },
                    toolRow(R.string.activity_manager) {
                        NavigationRow(
                            icon = Icons.Filled.Layers,
                            title = stringResource(R.string.activity_manager),
                            description = stringResource(R.string.activity_manager_desc),
                            onClick = onNavigateToActivityManager
                        )
                    },
                    toolRow(R.string.compile_booster) {
                        CompileBoosterToolRow(onClick = onNavigateToCompileBooster)
                    },
                    toolRow(R.string.auto_force_stop) {
                        NavigationRow(
                            icon = Icons.Filled.PlaylistRemove,
                            title = stringResource(R.string.auto_force_stop),
                            description = stringResource(R.string.auto_force_stop_desc),
                            onClick = onNavigateToAutoForceStop
                        )
                    },
                    toolRow(R.string.auto_permission_disabler) {
                        NavigationRow(
                            icon = Icons.Filled.Shield,
                            title = stringResource(R.string.auto_permission_disabler),
                            description = stringResource(R.string.auto_permission_disabler_desc),
                            onClick = onNavigateToAutoPermissionDisabler
                        )
                    },
                    toolRow(R.string.standby_buckets) {
                        NavigationRow(
                            icon = if (isPremium) Icons.Filled.Snooze else Icons.Filled.Lock,
                            title = stringResource(R.string.standby_buckets),
                            description = stringResource(R.string.standby_buckets_desc),
                            onClick = { runWithPremiumFeature(context, R.string.standby_buckets, onNavigateToStandbyBuckets) }
                        )
                    },
                    toolRow(R.string.app_ops) {
                        NavigationRow(
                            icon = if (isPremium) Icons.Filled.PrivacyTip else Icons.Filled.Lock,
                            title = stringResource(R.string.app_ops),
                            description = stringResource(R.string.app_ops_desc),
                            onClick = { runWithPremiumFeature(context, R.string.app_ops, onNavigateToAppOps) }
                        )
                    },
                    toolRow(R.string.activity_history) {
                        NavigationRow(
                            icon = if (isPremium) Icons.Filled.History else Icons.Filled.Lock,
                            title = stringResource(R.string.activity_history),
                            description = stringResource(R.string.activity_history_desc),
                            onClick = { runWithPremiumFeature(context, R.string.activity_history, onNavigateToActivityHistory) }
                        )
                    },
                    toolRow(R.string.data_limits) {
                        NavigationRow(
                            icon = if (isPremium) Icons.Filled.DataUsage else Icons.Filled.Lock,
                            title = stringResource(R.string.data_limits),
                            description = stringResource(R.string.data_limits_desc),
                            onClick = { runWithPremiumFeature(context, R.string.data_limits, onNavigateToDataLimits) }
                        )
                    }
                )
            )

            collapsibleCardSection(
                "apk",
                R.string.tools_section_apk,
                Icons.Filled.Android,
                collapsedSections,
                toggleSection,
                *resources.sortedByTitle(
                    toolRow(R.string.apk_installer) {
                        NavigationRow(
                            icon = Icons.Filled.InstallMobile,
                            title = stringResource(R.string.apk_installer),
                            description = stringResource(R.string.apk_installer_desc),
                            onClick = onNavigateToApkInstaller
                        )
                    },
                    toolRow(R.string.apk_extractor) {
                        NavigationRow(
                            icon = Icons.Filled.Unarchive,
                            title = stringResource(R.string.apk_extractor),
                            description = stringResource(R.string.apk_extractor_desc),
                            onClick = onNavigateToApkExtractor
                        )
                    },
                    toolRow(R.string.icon_changer) {
                        NavigationRow(
                            icon = Icons.Filled.AppShortcut,
                            title = stringResource(R.string.icon_changer),
                            description = stringResource(R.string.icon_changer_desc),
                            onClick = onNavigateToIconChanger
                        )
                    }
                )
            )

            collapsibleCardSection(
                "automation",
                R.string.tools_section_automation,
                Icons.Filled.AutoMode,
                collapsedSections,
                toggleSection,
                *resources.sortedByTitle(
                    toolRow(R.string.shortcuts) {
                        NavigationRow(
                            icon = Icons.AutoMirrored.Filled.AddToHomeScreen,
                            title = stringResource(R.string.shortcuts),
                            description = stringResource(R.string.shortcuts_desc),
                            onClick = onNavigateToShortcuts
                        )
                    },
                    toolRow(R.string.button_remapper) {
                        NavigationRow(
                            icon = Icons.Filled.PowerSettingsNew,
                            title = stringResource(R.string.button_remapper),
                            description = stringResource(R.string.button_remapper_desc),
                            onClick = onNavigateToButtonRemapper
                        )
                    },
                    toolRow(R.string.screenshot_actions) {
                        NavigationRow(
                            icon = Icons.Filled.Screenshot,
                            title = stringResource(R.string.screenshot_actions),
                            description = stringResource(R.string.screenshot_actions_desc),
                            onClick = onNavigateToScreenshotActions
                        )
                    },
                    toolRow(R.string.otp_copier) {
                        NavigationRow(
                            icon = Icons.Filled.Password,
                            title = stringResource(R.string.otp_copier),
                            description = stringResource(R.string.otp_copier_desc),
                            onClick = onNavigateToOtpCopier
                        )
                    },
                    toolRow(R.string.live_updates) {
                        NavigationRow(
                            icon = Icons.Filled.Downloading,
                            title = stringResource(R.string.live_updates),
                            description = stringResource(R.string.live_updates_desc),
                            enabled = LiveUpdatesManager.isSupported(),
                            onDisabledClick = {
                                coroutineScope.launch { snackbarHostState.showSnackbar(liveUpdatesUnsupported) }
                            },
                            onClick = onNavigateToLiveUpdates
                        )
                    },
                    toolRow(R.string.save_to_device) {
                        SaveToDeviceRow()
                    }
                )
            )

            collapsibleCardSection(
                "system_ui",
                R.string.tools_section_system_ui,
                Icons.Filled.Dashboard,
                collapsedSections,
                toggleSection,
                *resources.sortedByTitle(
                    toolRow(R.string.qs_tiles) {
                        NavigationRow(
                            icon = Icons.Filled.Widgets,
                            title = stringResource(R.string.qs_tiles),
                            description = stringResource(R.string.qs_tiles_desc),
                            onClick = onNavigateToQsTiles
                        )
                    },
                    toolRow(R.string.status_bar_icons) {
                        NavigationRow(
                            icon = Icons.Filled.WebAsset,
                            title = stringResource(R.string.status_bar_icons),
                            description = stringResource(R.string.status_bar_icons_desc),
                            onClick = onNavigateToStatusBarIcons
                        )
                    },
                    toolRow(R.string.system_colors) {
                        NavigationRow(
                            icon = Icons.Filled.Palette,
                            title = stringResource(R.string.system_colors),
                            description = stringResource(R.string.system_colors_desc),
                            onClick = onNavigateToSystemColors
                        )
                    },
                    toolRow(R.string.carrier_name) {
                        NavigationRow(
                            icon = Icons.Filled.SignalCellularAlt,
                            title = stringResource(R.string.carrier_name),
                            description = stringResource(R.string.carrier_name_desc),
                            onClick = onNavigateToCarrierName
                        )
                    },
                    toolRow(R.string.alarm_revealer) {
                        NavigationRow(
                            icon = Icons.Filled.Alarm,
                            title = stringResource(R.string.alarm_revealer),
                            description = stringResource(R.string.alarm_revealer_desc),
                            onClick = onNavigateToAlarmRevealer
                        )
                    },
                    toolRow(R.string.settings_database) {
                        NavigationRow(
                            icon = if (isPremium) Icons.Filled.Storage else Icons.Filled.Lock,
                            title = stringResource(R.string.settings_database),
                            description = stringResource(R.string.settings_database_desc),
                            onClick = { runWithPremium(context, R.string.premium_settings_database_required, onNavigateToSettingsDatabase) }
                        )
                    }
                )
            )

            collapsibleCardSection(
                "performance",
                R.string.tools_section_performance,
                Icons.Filled.Speed,
                collapsedSections,
                toggleSection,
                *resources.sortedByTitle(
                    toolRow(R.string.refresh_rate) {
                        NavigationRow(
                            icon = Icons.Filled.MonitorHeart,
                            title = stringResource(R.string.refresh_rate),
                            description = stringResource(R.string.refresh_rate_desc),
                            onClick = onNavigateToRefreshRate
                        )
                    },
                    toolRow(R.string.graphics_api_override) {
                        NavigationRow(
                            icon = Icons.Filled.VideogameAsset,
                            title = stringResource(R.string.graphics_api_override),
                            description = stringResource(R.string.graphics_api_override_desc),
                            onClick = onNavigateToGraphicsApiOverride
                        )
                    },
                    toolRow(R.string.hwui_tweaks) {
                        NavigationRow(
                            icon = Icons.Filled.Brush,
                            title = stringResource(R.string.hwui_tweaks),
                            description = stringResource(R.string.hwui_tweaks_desc),
                            onClick = onNavigateToHwuiTweaks
                        )
                    },
                    toolRow(R.string.app_threading) {
                        NavigationRow(
                            icon = Icons.Filled.Memory,
                            title = stringResource(R.string.app_threading),
                            description = stringResource(R.string.app_threading_desc),
                            onClick = onNavigateToAppThreading
                        )
                    }
                )
            )

            collapsibleCardSection(
                "device",
                R.string.tools_section_device,
                Icons.Filled.PhoneAndroid,
                collapsedSections,
                toggleSection,
                *resources.sortedByTitle(
                    toolRow(R.string.device_health) {
                        NavigationRow(
                            icon = Icons.Filled.HealthAndSafety,
                            title = stringResource(R.string.device_health),
                            description = stringResource(R.string.device_health_desc),
                            onClick = onNavigateToDeviceHealth
                        )
                    }
                )
            )

            collapsibleCardSection(
                "connectivity",
                R.string.tools_section_connectivity,
                Icons.Filled.SettingsInputAntenna,
                collapsedSections,
                toggleSection,
                *resources.sortedByTitle(
                    toolRow(R.string.wifi_password_manager) {
                        NavigationRow(
                            icon = Icons.Filled.Wifi,
                            title = stringResource(R.string.wifi_password_manager),
                            description = stringResource(R.string.wifi_password_manager_desc),
                            onClick = onNavigateToWifiPasswords
                        )
                    },
                    toolRow(R.string.hotspot_manager) {
                        NavigationRow(
                            icon = Icons.Filled.WifiTethering,
                            title = stringResource(R.string.hotspot_manager),
                            description = stringResource(R.string.hotspot_manager_desc),
                            onClick = onNavigateToHotspotManager
                        )
                    },
                    toolRow(R.string.wifi_analyzer) {
                        NavigationRow(
                            icon = if (isPremium) Icons.Filled.NetworkCheck else Icons.Filled.Lock,
                            title = stringResource(R.string.wifi_analyzer),
                            description = stringResource(R.string.wifi_analyzer_desc),
                            onClick = { runWithPremiumFeature(context, R.string.wifi_analyzer, onNavigateToWifiAnalyzer) }
                        )
                    },
                    toolRow(R.string.nfc_tools) {
                        NavigationRow(
                            icon = if (isPremium) Icons.Filled.Nfc else Icons.Filled.Lock,
                            title = stringResource(R.string.nfc_tools),
                            description = stringResource(R.string.nfc_tools_desc),
                            onClick = { runWithPremiumFeature(context, R.string.nfc_tools, onNavigateToNfcTools) }
                        )
                    }
                )
            )

            collapsibleCardSection(
                "developer",
                R.string.developer_tweaks,
                Icons.Filled.DeveloperMode,
                collapsedSections,
                toggleSection,
                *resources.sortedByTitle(
                    toolRow(R.string.disable_keyboard_animation) {
                        ToggleRow(
                            icon = Icons.Filled.Keyboard,
                            title = stringResource(R.string.disable_keyboard_animation),
                            description = stringResource(R.string.disable_keyboard_animation_desc),
                            checked = fancyImeDisabled,
                            enabled = secureToggleEnabled,
                            onCheckedChange = { newValue ->
                                applyToggle(
                                    newValue,
                                    { fancyImeDisabled = it },
                                    { DeveloperOptionsManager.setFancyImeAnimations(context, contentResolver, newValue) }
                                )
                            }
                        )
                    },
                    toolRow(R.string.disable_rotation_suggestions) {
                        ToggleRow(
                            icon = Icons.Filled.ScreenRotation,
                            title = stringResource(R.string.disable_rotation_suggestions),
                            description = stringResource(R.string.disable_rotation_suggestions_desc),
                            checked = rotationSuggestionsDisabled,
                            enabled = secureToggleEnabled,
                            onCheckedChange = { newValue ->
                                applyToggle(
                                    newValue,
                                    { rotationSuggestionsDisabled = it },
                                    { DeveloperOptionsManager.setRotationSuggestions(context, contentResolver, newValue) }
                                )
                            }
                        )
                    },
                    toolRow(R.string.remove_high_volume_warning) {
                        ToggleRow(
                            icon = Icons.AutoMirrored.Filled.VolumeUp,
                            title = stringResource(R.string.remove_high_volume_warning),
                            description = stringResource(R.string.remove_high_volume_warning_desc),
                            checked = highVolumeWarningDisabled,
                            enabled = secureToggleEnabled,
                            onCheckedChange = { newValue ->
                                applyToggle(
                                    newValue,
                                    { highVolumeWarningDisabled = it },
                                    {
                                        DeveloperOptionsManager.setHighVolumeWarningDisabled(context, contentResolver, newValue)
                                            .also { highVolumeWarningPending = DeveloperOptionsManager.isHighVolumeWarningPendingRestart(context) }
                                    }
                                )
                            }
                        )
                        if (highVolumeWarningPending) {
                            InfoNote(text = stringResource(R.string.remove_high_volume_warning_note), dismissKey = "high_volume_warning")
                        }
                    },
                    toolRow(R.string.lock_screen_rotation) {
                        ToggleRow(
                            icon = Icons.Filled.ScreenLockRotation,
                            title = stringResource(R.string.lock_screen_rotation),
                            description = stringResource(R.string.lock_screen_rotation_desc),
                            checked = isRotationLocked,
                            enabled = systemToggleEnabled,
                            onCheckedChange = { newValue ->
                                applyToggle(
                                    newValue,
                                    { isRotationLocked = it },
                                    { DeveloperOptionsManager.setAutoRotation(context, contentResolver, !newValue) }
                                )
                            }
                        )
                        if (isRotationLocked) {
                            HorizontalDivider(modifier = Modifier.padding(start = 16.dp))
                            RotationSelector(
                                currentRotation = userRotation,
                                enabled = systemToggleEnabled,
                                onRotationSelected = { rotation ->
                                    val previous = userRotation
                                    userRotation = rotation
                                    coroutineScope.launch {
                                        val success = withContext(Dispatchers.IO) {
                                            DeveloperOptionsManager.setUserRotation(context, contentResolver, rotation)
                                        }
                                        if (!success) {
                                            userRotation = previous
                                            Toast.makeText(context, ShizukuHelper.failureMessage(context), Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            )
                        }
                    },
                    toolRow(R.string.reset_rotation) {
                        ActionRow(
                            icon = Icons.Filled.ScreenRotation,
                            title = stringResource(R.string.reset_rotation),
                            description = stringResource(R.string.reset_rotation_desc),
                            buttonLabel = stringResource(R.string.reset),
                            enabled = systemToggleEnabled,
                            onClick = {
                                coroutineScope.launch {
                                    val success = withContext(Dispatchers.IO) {
                                        DeveloperOptionsManager.resetRotation(context, contentResolver)
                                    }
                                    isRotationLocked = !DeveloperOptionsManager.isAutoRotationEnabled(contentResolver)
                                    userRotation = DeveloperOptionsManager.getUserRotation(contentResolver)
                                    Toast.makeText(
                                        context,
                                        if (success) resources.getString(R.string.action_succeeded) else ShizukuHelper.failureMessage(context),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        )
                    },
                    toolRow(R.string.restart_system_ui) {
                        ActionRow(
                            icon = Icons.Filled.RestartAlt,
                            title = stringResource(R.string.restart_system_ui),
                            description = stringResource(R.string.restart_system_ui_desc),
                            buttonLabel = stringResource(R.string.restart),
                            enabled = hasShizukuPermission,
                            onClick = {
                                coroutineScope.launch {
                                    val success = withContext(Dispatchers.IO) {
                                        DeveloperOptionsManager.restartSystemUi()
                                    }
                                    if (!success) {
                                        Toast.makeText(
                                            context,
                                            ShizukuHelper.failureMessage(context),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            }
                        )
                    }
                )
            )

            item {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
        SnackbarHost(snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter))
    }
}

private class ToolRow(@StringRes val titleRes: Int, val content: @Composable () -> Unit)

private fun toolRow(@StringRes titleRes: Int, content: @Composable () -> Unit) = ToolRow(titleRes, content)

private fun Resources.sortedByTitle(vararg rows: ToolRow): Array<@Composable () -> Unit> {
    val collator = Collator.getInstance(configuration.locales[0])
    return rows.sortedWith(compareBy(collator) { getString(it.titleRes) }).map { it.content }.toTypedArray()
}
