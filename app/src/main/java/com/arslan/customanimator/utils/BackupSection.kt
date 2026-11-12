package com.arslan.customanimator.utils

import androidx.annotation.StringRes
import com.arslan.customanimator.R

enum class BackupSection(
    @StringRes val title: Int,
    @StringRes val description: Int,
    val prefs: List<String>,
    val dirs: List<String> = emptyList()
) {
    NOTIFICATION_RULES(
        R.string.backup_section_notification_rules,
        R.string.backup_section_notification_rules_desc,
        listOf("prime_notify_rules", "prime_notify_ignore", "prime_notify_prefs")
    ),
    NOTIFICATION_LOG(
        R.string.backup_section_notification_log,
        R.string.backup_section_notification_log_desc,
        listOf("prime_notify_logs", "prime_notify_log_prefs")
    ),
    SHORTCUTS(
        R.string.backup_section_shortcuts,
        R.string.backup_section_shortcuts_desc,
        listOf("shortcut_maker_prefs"),
        listOf("shortcut_icons")
    ),
    PRESETS(
        R.string.backup_section_presets,
        R.string.backup_section_presets_desc,
        listOf("animator_presets", "width_presets", "terminal_presets", "toggle_tiles", "profiles")
    ),
    APP_LISTS(
        R.string.backup_section_app_lists,
        R.string.backup_section_app_lists_desc,
        listOf("auto_force_stop", "auto_permission_disabler", "close_apps_exclusions", "game_mode_apps", "game_mode_exclusions", "data_limits")
    ),
    BUTTONS(
        R.string.backup_section_buttons,
        R.string.backup_section_buttons_desc,
        listOf("button_remapper_prefs")
    ),
    APP_SETTINGS(
        R.string.backup_section_app_settings,
        R.string.backup_section_app_settings_desc,
        listOf(
            "custom_animator_prefs",
            "info_notices",
            "nfc_tools",
            "system_colors_prefs",
            "battery_alerts",
            "screenshot_actions_prefs",
            "otp_copier_prefs",
            "live_updates_prefs",
            "live_activity_prefs",
            "sound_tile_prefs",
            "fps_overlay_prefs",
            "apk_installer_prefs",
            "compile_booster_prefs"
        )
    )
}
