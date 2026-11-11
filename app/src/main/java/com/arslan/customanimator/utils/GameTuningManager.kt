package com.arslan.customanimator.utils

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.core.content.edit

object GameTuningManager {

    private const val PREFS_NAME = "game_tuning"
    private const val SEPARATOR = ","
    private const val STANDARD_MODE = "standard"
    private const val SCALE_DISABLED = "disable"
    private const val FPS_DISABLED = "0"

    val scaleOptions = listOf("0.9", "0.75", "0.6", "0.5")
    val fpsOptions = listOf("30", "45", "60", "90")

    data class Tuning(val scale: String? = null, val fps: String? = null) {
        val isEmpty: Boolean get() = scale == null && fps == null
    }

    @ChecksSdkIntAtLeast(api = Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    fun isSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE

    fun isGame(context: Context, packageName: String): Boolean = try {
        val info = context.packageManager.getApplicationInfo(packageName, 0)
        isSupported() && info.category == ApplicationInfo.CATEGORY_GAME
    } catch (e: Exception) {
        false
    }

    fun getAll(context: Context): Map<String, Tuning> =
        prefs(context).all.mapNotNull { (packageName, raw) ->
            (raw as? String)?.let { packageName to decode(it) }
        }.toMap().filterValues { !it.isEmpty }

    fun set(context: Context, packageName: String, tuning: Tuning, gameModeActive: Boolean): Boolean {
        if (!activate(packageName, tuning)) return false
        if (!gameModeActive && !setStandardMode(packageName)) return false
        prefs(context).edit {
            if (tuning.isEmpty) remove(packageName) else putString(packageName, encode(tuning))
        }
        return true
    }

    fun savedFor(context: Context, packages: Collection<String>): Map<String, Tuning> =
        if (isSupported()) getAll(context).filterKeys { it in packages } else emptyMap()

    fun activate(packageName: String, tuning: Tuning): Boolean =
        ShizukuHelper.executeShellCommand(
            arrayOf(
                "cmd", "game", "set",
                "--downscale", tuning.scale ?: SCALE_DISABLED,
                "--fps", tuning.fps ?: FPS_DISABLED,
                packageName
            )
        )

    private fun setStandardMode(packageName: String): Boolean =
        ShizukuHelper.executeShellCommand(arrayOf("cmd", "game", "mode", STANDARD_MODE, packageName))

    private fun encode(tuning: Tuning): String = "${tuning.scale.orEmpty()}$SEPARATOR${tuning.fps.orEmpty()}"

    private fun decode(raw: String): Tuning {
        val parts = raw.split(SEPARATOR)
        return Tuning(
            scale = parts.getOrNull(0)?.takeIf { it in scaleOptions },
            fps = parts.getOrNull(1)?.takeIf { it in fpsOptions }
        )
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
