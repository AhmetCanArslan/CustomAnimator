package com.arslan.customanimator.utils

import android.content.Context
import androidx.core.content.edit

object PremiumLimits {
    const val FREE_SHORTCUTS = 3
    const val FREE_APPS = 2
    const val FREE_NOTIFY_RULES = 2
    private const val FREE_TRIES = 3

    enum class Limited(val key: String, val freeUses: Int) {
        BOOSTER("booster_uses", FREE_TRIES),
        CLEANER("cleaner_uses", FREE_TRIES),
        GAME_MODE("game_mode_uses", FREE_TRIES),
        DEBLOATER("debloater_uses", FREE_TRIES),
        ACTIVITY_MANAGER("activity_manager_uses", FREE_TRIES),
        APK_EXTRACTOR("apk_extractor_uses", FREE_TRIES),
        APK_INSTALLER("apk_installer_uses", FREE_TRIES),
        WHATSAPP_CLEANER("whatsapp_cleaner_uses", FREE_TRIES),
        ICON_CHANGER("icon_changes", 2)
    }

    private const val PREFS_NAME = "premium_limits"

    fun usesLeft(context: Context, feature: Limited): Int =
        (feature.freeUses - prefs(context).getInt(feature.key, 0)).coerceAtLeast(0)

    fun recordUse(context: Context, feature: Limited) {
        val prefs = prefs(context)
        prefs.edit { putInt(feature.key, prefs.getInt(feature.key, 0) + 1) }
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
