package com.arslan.customanimator.utils

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.util.Base64
import com.arslan.customanimator.notify.data.LoggingManager
import com.arslan.customanimator.service.ScreenshotWatcherService
import com.arslan.customanimator.service.BatteryAlertService
import com.arslan.customanimator.service.PowerButtonService
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object BackupManager {

    private const val FORMAT_VERSION = 2
    private const val FULL_BACKUP_FORMAT = 2

    internal val BACKED_UP_PREFS: List<String> = BackupSection.entries.flatMap { it.prefs }

    internal val EXCLUDED_PREFS = listOf(
        "per_app_width",
        "per_app_refresh_rate",
        "app_threading",
        "standby_buckets",
        "data_limit_state",
        "game_tuning",
        "settings_database",
        "high_volume_warning",
        "hwui_tweaks",
        "battery_tweaks",
        "battery_live_state",
        "caffeine_prefs",
        "debloater_state",
        "debloater_list",
        "per_app_width_state",
        "per_app_refresh_rate_state",
        "per_app_dpi",
        "auto_permission_disabler_state",
        "system_colors_state",
        "notify_aod_state",
        "game_mode_prefs",
        "add_edit_rule_draft",
        "shizuku_prefs",
        "custom_animator_billing",
        "premium_limits",
        "boost_widget_state",
        "game_mode_widget_state",
        "shortcut_widget_state",
        "notify_widget_configs",
        "notify_widget_items"
    )

    private val BACKED_UP_DIRS: List<String> = BackupSection.entries.flatMap { it.dirs }

    class Backup internal constructor(
        internal val format: Int,
        internal val prefs: JSONObject,
        internal val files: JSONObject,
        val sections: List<BackupSection>
    )

    private val EXCLUDED_KEYS = mapOf(
        "battery_alerts" to setOf("low_notified", "high_notified"),
        "button_remapper_prefs" to setOf("previous_assistant", "previous_recognizer"),
        "screenshot_actions_prefs" to setOf("screenshot_folder")
    )

    fun exportToJson(context: Context): String {
        LoggingManager.getInstance(context).persistNow()
        val prefsJson = JSONObject()
        BACKED_UP_PREFS.forEach { name -> prefsJson.put(name, exportPrefs(context, name)) }
        val filesJson = JSONObject()
        BACKED_UP_DIRS.forEach { dir -> filesJson.put(dir, exportDir(File(context.filesDir, dir))) }
        return JSONObject()
            .put("format", FORMAT_VERSION)
            .put("app_version", BuildConfigVersion.name(context))
            .put("created_at", System.currentTimeMillis())
            .put("preferences", prefsJson)
            .put("files", filesJson)
            .toString(2)
    }

    fun writeBackup(context: Context, uri: Uri): Boolean {
        return try {
            context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                out.write(exportToJson(context).toByteArray())
                out.flush()
            } ?: return false
            true
        } catch (e: Exception) {
            false
        }
    }

    fun readBackup(context: Context, uri: Uri): Backup? {
        return try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                parse(input.readBytes().toString(Charsets.UTF_8))
            }
        } catch (e: Exception) {
            null
        }
    }

    fun parse(json: String): Backup? {
        return try {
            val root = JSONObject(json)
            val format = root.optInt("format", 0)
            val prefs = root.optJSONObject("preferences")
            if (format > FORMAT_VERSION || prefs == null) return null
            val files = root.optJSONObject("files") ?: JSONObject()
            Backup(format, prefs, files, BackupSection.entries.filter { hasData(prefs, files, it) })
        } catch (e: Exception) {
            null
        }
    }

    fun restore(context: Context, backup: Backup, sections: Set<BackupSection>): Boolean {
        return try {
            sections.forEach { restoreSection(context, backup, it) }
            LoggingManager.getInstance(context).reload()
            syncServices(context)
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun hasData(prefs: JSONObject, files: JSONObject, section: BackupSection): Boolean =
        section.prefs.any { (prefs.optJSONObject(it)?.length() ?: 0) > 0 } ||
            section.dirs.any { (files.optJSONObject(it)?.length() ?: 0) > 0 }

    private fun restoreSection(context: Context, backup: Backup, section: BackupSection) {
        val replaceAll = backup.format >= FULL_BACKUP_FORMAT
        section.prefs.forEach { name ->
            val entries = backup.prefs.optJSONObject(name) ?: JSONObject().takeIf { replaceAll }
            entries?.let { importPrefs(context, name, it) }
        }
        section.dirs.forEach { dir ->
            val files = backup.files.optJSONObject(dir) ?: JSONObject().takeIf { replaceAll }
            files?.let { importDir(File(context.filesDir, dir), it) }
        }
    }

    fun suggestedFileName(): String {
        val stamp = java.text.SimpleDateFormat("yyyyMMdd-HHmm", java.util.Locale.US)
            .format(java.util.Date())
        return "customanimator-backup-$stamp.json"
    }

    private fun exportPrefs(context: Context, name: String): JSONObject {
        val excluded = EXCLUDED_KEYS[name].orEmpty()
        val entries = JSONObject()
        prefs(context, name).all
            .filterKeys { it !in excluded }
            .forEach { (key, value) -> encode(value)?.let { entries.put(key, it) } }
        return entries
    }

    private fun encode(value: Any?): JSONObject? = when (value) {
        is String -> typed("string", value)
        is Boolean -> typed("boolean", value)
        is Int -> typed("int", value)
        is Long -> typed("long", value)
        is Float -> typed("float", value.toDouble())
        is Set<*> -> typed("string_set", JSONArray().apply { value.forEach { put(it.toString()) } })
        else -> null
    }

    private fun typed(type: String, value: Any): JSONObject = JSONObject().put("type", type).put("value", value)

    private fun importPrefs(context: Context, name: String, entries: JSONObject) {
        val excluded = EXCLUDED_KEYS[name].orEmpty()
        val prefs = prefs(context, name)
        val editor = prefs.edit()
        prefs.all.keys.filterNot { it in excluded }.forEach { editor.remove(it) }
        entries.keys().asSequence().filterNot { it in excluded }.forEach { key ->
            entries.optJSONObject(key)?.let { decode(editor, key, it) }
        }
        editor.commit()
    }

    private fun decode(editor: SharedPreferences.Editor, key: String, entry: JSONObject) {
        when (entry.optString("type")) {
            "string" -> editor.putString(key, entry.optString("value"))
            "boolean" -> editor.putBoolean(key, entry.optBoolean("value"))
            "int" -> editor.putInt(key, entry.optInt("value"))
            "long" -> editor.putLong(key, entry.optLong("value"))
            "float" -> editor.putFloat(key, entry.optDouble("value").toFloat())
            "string_set" -> editor.putStringSet(key, stringSet(entry.optJSONArray("value") ?: JSONArray()))
        }
    }

    private fun stringSet(array: JSONArray): Set<String> = (0 until array.length()).mapTo(mutableSetOf()) { array.getString(it) }

    private fun exportDir(dir: File): JSONObject {
        val files = JSONObject()
        dir.walkTopDown().filter { it.isFile }.forEach { file ->
            files.put(file.relativeTo(dir).invariantSeparatorsPath, Base64.encodeToString(file.readBytes(), Base64.NO_WRAP))
        }
        return files
    }

    private fun importDir(dir: File, files: JSONObject) {
        dir.deleteRecursively()
        dir.mkdirs()
        val root = dir.canonicalFile
        files.keys().asSequence()
            .map { path -> File(dir, path).canonicalFile to path }
            .filter { (file, _) -> file.path.startsWith(root.path + File.separator) }
            .forEach { (file, path) ->
                file.parentFile?.mkdirs()
                file.writeBytes(Base64.decode(files.getString(path), Base64.NO_WRAP))
            }
    }

    private fun syncServices(context: Context) {
        val appContext = context.applicationContext
        ScreenshotWatcherService.sync(appContext)
        BatteryAlertService.sync(appContext)
        PowerButtonService.sync(appContext)
    }

    private fun prefs(context: Context, name: String): SharedPreferences =
        context.getSharedPreferences(name, Context.MODE_PRIVATE)

    private object BuildConfigVersion {
        fun name(context: Context): String {
            return try {
                context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
            } catch (e: Exception) {
                ""
            }
        }
    }
}
