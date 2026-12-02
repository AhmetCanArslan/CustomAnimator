package com.arslan.customanimator.utils

import android.content.ContentResolver
import android.content.Context
import android.content.res.Resources
import android.provider.Settings

object AlwaysOnDisplayManager {

    const val DOZE_ALWAYS_ON = "doze_always_on"
    const val ONEUI_AOD_MODE = "aod_mode"

    fun isSupported(): Boolean = systemBoolean("config_dozeAlwaysOnDisplayAvailable", true)

    private fun isOnByDefault(): Boolean = systemBoolean("config_dozeAlwaysOnEnabled", false)

    private fun systemBoolean(name: String, missingValue: Boolean): Boolean {
        return try {
            val resources = Resources.getSystem()
            val id = resources.getIdentifier(name, "bool", "android")
            if (id == 0) missingValue else resources.getBoolean(id)
        } catch (e: Exception) {
            missingValue
        }
    }

    fun isActive(contentResolver: ContentResolver): Boolean {
        return try {
            Settings.Secure.getInt(contentResolver, DOZE_ALWAYS_ON, if (isOnByDefault()) 1 else 0) == 1
        } catch (e: Exception) {
            false
        }
    }

    fun isOneUiAodOn(contentResolver: ContentResolver): Boolean =
        DeveloperOptionsManager.isOneUi() && Settings.System.getInt(contentResolver, ONEUI_AOD_MODE, 0) == 1

    fun canApply(context: Context): Boolean =
        isSupported() &&
            (ShizukuHelper.hasShizukuPermission() || ShizukuHelper.hasWriteSecureSettingsPermission(context))

    fun setActive(contentResolver: ContentResolver, active: Boolean): Boolean {
        val value = if (active) 1 else 0
        if (ShizukuHelper.hasShizukuPermission()) {
            val applied = ShizukuHelper.executeShellCommand(
                arrayOf("settings", "put", "secure", DOZE_ALWAYS_ON, value.toString())
            )
            if (applied) return true
        }
        return try {
            Settings.Secure.putInt(contentResolver, DOZE_ALWAYS_ON, value)
        } catch (e: Exception) {
            false
        }
    }
}
