package com.arslan.customanimator.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.input.TextFieldValue
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.arslan.customanimator.AlarmRevealerScreen
import com.arslan.customanimator.ActivityManagerScreen
import com.arslan.customanimator.SettingsDatabaseScreen
import com.arslan.customanimator.DeviceHealthScreen
import com.arslan.customanimator.NfcToolsScreen
import com.arslan.customanimator.StandbyBucketScreen
import com.arslan.customanimator.AppOpsScreen
import com.arslan.customanimator.AppOpsRecentScreen
import com.arslan.customanimator.PermissionReportScreen
import com.arslan.customanimator.TrackerScannerScreen
import com.arslan.customanimator.AppTargetsScreen
import com.arslan.customanimator.ActivityHistoryScreen
import com.arslan.customanimator.DataLimitScreen
import com.arslan.customanimator.WifiAnalyzerScreen
import com.arslan.customanimator.ApkExtractorScreen
import com.arslan.customanimator.ApkInstallerScreen
import com.arslan.customanimator.AppThreadingScreen
import com.arslan.customanimator.AutoForceStopScreen
import com.arslan.customanimator.AutoPermissionDisablerScreen
import com.arslan.customanimator.BatteryReportScreen
import com.arslan.customanimator.BatteryScreenContent
import com.arslan.customanimator.BatteryStatisticsScreen
import com.arslan.customanimator.CloseAppsExclusionsScreen
import com.arslan.customanimator.CompileBoosterScreen
import com.arslan.customanimator.WhatsAppCleanerScreen
import com.arslan.customanimator.OptimizerScreenContent
import com.arslan.customanimator.CarrierNameScreen
import com.arslan.customanimator.ButtonRemapperScreen
import com.arslan.customanimator.LiveUpdatesScreen
import com.arslan.customanimator.OtpCopierScreen
import com.arslan.customanimator.DebloaterScreen
import com.arslan.customanimator.StatusBarIconsScreen
import com.arslan.customanimator.SystemColorsScreen
import com.arslan.customanimator.DeveloperScreenContent
import com.arslan.customanimator.DozeWhitelistScreen
import com.arslan.customanimator.GameModeScreenContent
import com.arslan.customanimator.GraphicsApiOverrideScreen
import com.arslan.customanimator.HotspotManagerScreen
import com.arslan.customanimator.HwuiTweaksScreen
import com.arslan.customanimator.IconChangerScreen
import com.arslan.customanimator.OnboardingScreen
import com.arslan.customanimator.PerAppWidthScreen
import com.arslan.customanimator.PermissionsScreen
import com.arslan.customanimator.ProfileEditorScreen
import com.arslan.customanimator.ProfilesScreen
import com.arslan.customanimator.QsTilesScreen
import com.arslan.customanimator.R
import com.arslan.customanimator.ScreenshotActionsScreen
import com.arslan.customanimator.SettingsScreen
import com.arslan.customanimator.ShortcutsScreen
import com.arslan.customanimator.SetupGuideScreen
import com.arslan.customanimator.SoundTileScreen
import com.arslan.customanimator.SystemMeterScreenContent
import com.arslan.customanimator.TerminalScreenContent
import com.arslan.customanimator.ToolsScreenContent
import com.arslan.customanimator.WifiPasswordsScreen
import com.arslan.customanimator.ui.LayoutHarness.assertFitsEveryScreenSize
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ScreenLayoutTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun screenFits(vararg allowedTruncations: Int, content: @Composable () -> Unit) {
        composeTestRule.assertFitsEveryScreenSize(
            allowedTruncations = allowedTruncations.map { context.getString(it) },
            content = content
        )
    }

    @Test
    fun hwuiTweaksScreenFitsSmallPhones() = screenFits(R.string.hwui_tweaks) {
        HwuiTweaksScreen(onBack = {}, hasShizukuPermission = false)
    }

    @Test
    fun appThreadingScreenFitsSmallPhones() = screenFits(R.string.app_threading) {
        AppThreadingScreen(onBack = {}, hasShizukuPermission = false)
    }

    @Test
    fun gameModeScreenFitsSmallPhones() = screenFits {
        GameModeScreenContent(hasShizukuPermission = false)
    }

    @Test
    fun dozeWhitelistScreenFitsSmallPhones() = screenFits(R.string.doze_whitelist) {
        DozeWhitelistScreen(onBack = {}, hasShizukuPermission = false)
    }

    @Test
    fun graphicsApiOverrideScreenFitsSmallPhones() = screenFits(R.string.graphics_api_override) {
        GraphicsApiOverrideScreen(
            onBack = {},
            hasShizukuPermission = false,
            hasWriteSecureSettings = false
        )
    }

    @Test
    fun debloaterScreenFitsSmallPhones() = screenFits(R.string.debloater) {
        DebloaterScreen(onBack = {}, hasShizukuPermission = false)
    }

    @Test
    fun shortcutsScreenFitsSmallPhones() = screenFits(R.string.shortcuts) {
        ShortcutsScreen(onBack = {}, hasShizukuPermission = false)
    }

    @Test
    fun apkExtractorScreenFitsSmallPhones() = screenFits(R.string.apk_extractor) {
        ApkExtractorScreen(onBack = {})
    }

    @Test
    fun apkInstallerScreenFitsSmallPhones() = screenFits(R.string.apk_installer) {
        ApkInstallerScreen(onBack = {}, hasShizukuPermission = false)
    }

    @Test
    fun activityManagerScreenFitsSmallPhones() = screenFits(R.string.activity_manager) {
        ActivityManagerScreen(onBack = {}, hasShizukuPermission = false)
    }

    @Test
    fun settingsDatabaseScreenFitsSmallPhones() = screenFits(R.string.settings_database) {
        SettingsDatabaseScreen(onBack = {}, hasShizukuPermission = false)
    }

    @Test
    fun deviceHealthScreenFitsSmallPhones() = screenFits(R.string.device_health) {
        DeviceHealthScreen(onBack = {})
    }

    @Test
    fun nfcToolsScreenFitsSmallPhones() = screenFits(R.string.nfc_tools) {
        NfcToolsScreen(onBack = {}, hasShizukuPermission = false)
    }

    @Test
    fun standbyBucketScreenFitsSmallPhones() = screenFits(R.string.standby_buckets) {
        StandbyBucketScreen(onBack = {}, hasShizukuPermission = false)
    }

    @Test
    fun appOpsScreenFitsSmallPhones() = screenFits(R.string.app_ops) {
        AppOpsScreen(onBack = {}, onOpen = {}, hasShizukuPermission = false)
    }

    @Test
    fun appOpsRecentScreenFitsSmallPhones() = screenFits(R.string.app_ops_recent) {
        AppOpsRecentScreen(onBack = {}, hasShizukuPermission = false)
    }

    @Test
    fun permissionReportScreenFitsSmallPhones() = screenFits(R.string.permission_report) {
        PermissionReportScreen(onBack = {}, hasShizukuPermission = false)
    }

    @Test
    fun trackerScannerScreenFitsSmallPhones() = screenFits(R.string.tracker_scanner) {
        TrackerScannerScreen(onBack = {})
    }

    @Test
    fun appTargetsScreenFitsSmallPhones() = screenFits(R.string.app_targets) {
        AppTargetsScreen(onBack = {})
    }

    @Test
    fun activityHistoryScreenFitsSmallPhones() = screenFits(R.string.activity_history) {
        ActivityHistoryScreen(onBack = {}, hasShizukuPermission = false)
    }

    @Test
    fun dataLimitScreenFitsSmallPhones() = screenFits(R.string.data_limits) {
        DataLimitScreen(onBack = {}, hasShizukuPermission = false)
    }

    @Test
    fun wifiAnalyzerScreenFitsSmallPhones() = screenFits(R.string.wifi_analyzer) {
        WifiAnalyzerScreen(onBack = {}, hasShizukuPermission = false)
    }

    @Test
    fun iconChangerScreenFitsSmallPhones() = screenFits(R.string.icon_changer) {
        IconChangerScreen(onBack = {}, hasShizukuPermission = false)
    }

    @Test
    fun autoForceStopScreenFitsSmallPhones() = screenFits(R.string.auto_force_stop) {
        AutoForceStopScreen(onBack = {}, isShizukuAvailable = false, hasShizukuPermission = false)
    }

    @Test
    fun autoPermissionDisablerScreenFitsSmallPhones() = screenFits(R.string.auto_permission_disabler) {
        AutoPermissionDisablerScreen(onBack = {}, isShizukuAvailable = false, hasShizukuPermission = false)
    }

    @Test
    fun batteryScreenFitsSmallPhones() = screenFits {
        BatteryScreenContent(
            hasShizukuPermission = false,
            onNavigateToDozeWhitelist = {},
            onNavigateToBatteryHealth = {},
            onNavigateToBatteryStatistics = {},
            onNavigateToBatteryReport = {}
        )
    }

    @Test
    fun batteryStatisticsScreenFitsSmallPhones() = screenFits(R.string.bt_statistics_title) {
        BatteryStatisticsScreen(onBack = {}, hasShizukuPermission = false)
    }

    @Test
    fun batteryReportScreenFitsSmallPhones() = screenFits(R.string.bh_section_report) {
        BatteryReportScreen(onBack = {}, hasShizukuPermission = false)
    }

    @Test
    fun developerScreenFitsSmallPhones() = screenFits {
        DeveloperScreenContent(hasShizukuPermission = false, hasWriteSecureSettings = false)
    }

    @Test
    fun systemMeterScreenFitsSmallPhones() = screenFits {
        SystemMeterScreenContent()
    }

    @Test
    fun toolsScreenFitsSmallPhones() = screenFits {
        ToolsScreenContent(
            hasShizukuPermission = false,
            hasWriteSecureSettings = false,
            onNavigateToGraphicsApiOverride = {},
            onNavigateToHwuiTweaks = {},
            onNavigateToAppThreading = {},
            onNavigateToRefreshRate = {},
            onNavigateToQsTiles = {},
            onNavigateToScreenshotActions = {},
            onNavigateToDebloater = {},
            onNavigateToCompileBooster = {},
            onNavigateToShortcuts = {},
            onNavigateToIconChanger = {},
            onNavigateToApkExtractor = {},
            onNavigateToApkInstaller = {},
            onNavigateToActivityManager = {},
            onNavigateToSettingsDatabase = {},
            onNavigateToDeviceHealth = {},
            onNavigateToNfcTools = {},
            onNavigateToStandbyBuckets = {},
            onNavigateToAppOps = {},
            onNavigateToActivityHistory = {},
            onNavigateToDataLimits = {},
            onNavigateToWifiAnalyzer = {},
            onNavigateToAutoForceStop = {},
            onNavigateToAutoPermissionDisabler = {},
            onNavigateToWifiPasswords = {},
            onNavigateToHotspotManager = {},
            onNavigateToAlarmRevealer = {},
            onNavigateToCarrierName = {},
            onNavigateToOtpCopier = {},
            onNavigateToLiveUpdates = {},
            onNavigateToStatusBarIcons = {},
            onNavigateToSystemColors = {},
            onNavigateToButtonRemapper = {}
        )
    }

    @Test
    fun terminalScreenFitsSmallPhones() = screenFits {
        TerminalScreenContent(
            hasShizukuPermission = false,
            command = TextFieldValue(""),
            onCommandChange = {},
            history = emptyList(),
            onHistoryChange = {}
        )
    }

    @Test
    fun perAppWidthScreenFitsSmallPhones() = screenFits(R.string.per_app_width) {
        PerAppWidthScreen(onBack = {}, hasShizukuPermission = false)
    }

    @Test
    fun wifiPasswordsScreenFitsSmallPhones() = screenFits(R.string.wifi_password_manager) {
        WifiPasswordsScreen(onBack = {}, hasShizukuPermission = false)
    }

    @Test
    fun hotspotManagerScreenFitsSmallPhones() = screenFits(R.string.hotspot_manager, R.string.hotspot_no_ssid) {
        HotspotManagerScreen(onBack = {}, hasShizukuPermission = false)
    }

    @Test
    fun qsTilesScreenFitsSmallPhones() = screenFits(R.string.qs_tiles) {
        QsTilesScreen(onBack = {}, hasShizukuPermission = false)
    }

    @Test
    fun alarmRevealerScreenFitsSmallPhones() = screenFits(R.string.alarm_revealer) {
        AlarmRevealerScreen(onBack = {}, hasShizukuPermission = false)
    }

    @Test
    fun carrierNameScreenFitsSmallPhones() = screenFits(R.string.carrier_name) {
        CarrierNameScreen(onBack = {}, hasShizukuPermission = false)
    }

    @Test
    fun otpCopierScreenFitsSmallPhones() = screenFits(R.string.otp_copier) {
        OtpCopierScreen(onBack = {}, hasShizukuPermission = false)
    }

    @Test
    fun liveUpdatesScreenFitsSmallPhones() = screenFits(R.string.live_updates) {
        LiveUpdatesScreen(onBack = {})
    }

    @Test
    fun buttonRemapperScreenFitsSmallPhones() = screenFits(R.string.button_remapper) {
        ButtonRemapperScreen(onBack = {}, hasShizukuPermission = true, hasWriteSecureSettings = true)
    }

    @Test
    fun statusBarIconsScreenFitsSmallPhones() = screenFits(R.string.status_bar_icons) {
        StatusBarIconsScreen(onBack = {}, hasShizukuPermission = false)
    }

    @Test
    fun systemColorsScreenFitsSmallPhones() = screenFits(R.string.system_colors) {
        SystemColorsScreen(onBack = {}, hasShizukuPermission = false)
    }

    @Test
    fun soundTileScreenFitsSmallPhones() = screenFits(R.string.sound_tile) {
        SoundTileScreen(onBack = {}, hasShizukuPermission = false)
    }

    @Test
    fun screenshotActionsScreenFitsSmallPhones() = screenFits(R.string.screenshot_actions) {
        ScreenshotActionsScreen(onBack = {})
    }

    @Test
    fun profilesScreenFitsSmallPhones() = screenFits(R.string.profiles_title) {
        ProfilesScreen(onBack = {}, onCreate = {}, onEdit = {}, refreshToken = 0)
    }

    @Test
    fun profileEditorScreenFitsSmallPhones() = screenFits {
        ProfileEditorScreen(profileId = null, onBack = {}, onSaved = {})
    }

    @Test
    fun permissionsScreenFitsSmallPhones() = screenFits(R.string.permissions_title) {
        PermissionsScreen(onBack = {}, isShizukuAvailable = false)
    }

    @Test
    fun setupGuideScreenFitsSmallPhones() = screenFits(R.string.setup_title) {
        SetupGuideScreen(onBack = {})
    }

    @Test
    fun settingsScreenFitsSmallPhones() = screenFits(R.string.settings) {
        SettingsScreen(
            onBack = {},
            isShizukuAvailable = false,
            hasShizukuPermission = false,
            hasWriteSecureSettings = false,
            onNavigateToPermissions = {}
        )
    }

    @Test
    fun onboardingScreenFitsSmallPhones() = screenFits {
        OnboardingScreen(onFinished = {})
    }

    @Test
    fun optimizerScreenFitsSmallPhones() = screenFits {
        OptimizerScreenContent(onNavigateToCloseAppsExclusions = {}, onNavigateToWhatsAppCleaner = {})
    }

    @Test
    fun whatsAppCleanerScreenFitsSmallPhones() = screenFits(R.string.whatsapp_cleaner) {
        WhatsAppCleanerScreen(onBack = {}, hasShizukuPermission = false)
    }

    @Test
    fun compileBoosterScreenFitsSmallPhones() = screenFits(R.string.compile_booster) {
        CompileBoosterScreen(onBack = {}, hasShizukuPermission = false)
    }

    @Test
    fun closeAppsExclusionsScreenFitsSmallPhones() = screenFits(R.string.close_apps_exclusions) {
        CloseAppsExclusionsScreen(onBack = {})
    }

    @Test
    fun deviceUnderTestIsUsableForTheseChecks() {
        assert(context.resources.displayMetrics.widthPixels > 0)
    }
}
