package com.arslan.customanimator.utils

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.annotation.StringRes
import com.arslan.customanimator.R

enum class TargetRisk(@StringRes val labelRes: Int, val below: Int) {
    INSTALL_TIME_PERMISSIONS(R.string.app_target_risk_install_permissions, Build.VERSION_CODES.M),
    BACKGROUND_LOCATION(R.string.app_target_risk_background_location, Build.VERSION_CODES.Q),
    LEGACY_STORAGE(R.string.app_target_risk_legacy_storage, Build.VERSION_CODES.R)
}

object AppTargetReport {

    private const val OUTDATED_VERSIONS = 2
    private val VERSION_NAMES = mapOf(
        21 to "5.0", 22 to "5.1", 23 to "6", 24 to "7.0", 25 to "7.1", 26 to "8.0", 27 to "8.1", 28 to "9",
        29 to "10", 30 to "11", 31 to "12", 32 to "12L", 33 to "13", 34 to "14", 35 to "15", 36 to "16"
    )

    fun targets(context: Context, packages: List<String>): Map<String, Int> =
        packages.mapNotNull { packageName ->
            try {
                packageName to context.packageManager.getApplicationInfo(packageName, 0).targetSdkVersion
            } catch (e: PackageManager.NameNotFoundException) {
                null
            }
        }.toMap()

    fun isOutdated(target: Int, deviceSdk: Int = Build.VERSION.SDK_INT): Boolean = target <= deviceSdk - OUTDATED_VERSIONS

    fun risks(target: Int): List<TargetRisk> = TargetRisk.entries.filter { target < it.below }

    fun androidVersion(api: Int): String = VERSION_NAMES[api] ?: api.toString()
}
