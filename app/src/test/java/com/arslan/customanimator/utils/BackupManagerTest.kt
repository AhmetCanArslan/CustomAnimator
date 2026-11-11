package com.arslan.customanimator.utils

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.arslan.customanimator.notify.data.LoggingManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class BackupManagerTest {

    private lateinit var context: Context

    private val prefsNamePatterns = listOf(
        Regex("const val (?:[A-Z_]*PREFS[A-Z_]*|NAME) = \"([a-z_]+)\""),
        Regex("getSharedPreferences\\(\"([a-z_]+)\""),
        Regex("SelectedAppsManager\\(context, \"([a-z_]+)\"\\)")
    )

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        LoggingManager::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
    }

    @Test
    fun everyPreferencesFileIsEitherBackedUpOrExcluded() {
        val declared = File("src/main/java").walkTopDown()
            .filter { it.extension == "kt" }
            .flatMap { file -> prefsNamePatterns.flatMap { it.findAll(file.readText()).map { match -> match.groupValues[1] } } }
            .toSet()
        val classified = BackupManager.BACKED_UP_PREFS + BackupManager.EXCLUDED_PREFS

        assertTrue(declared.isNotEmpty())
        assertEquals(emptySet<String>(), declared - classified.toSet())
        assertEquals(emptySet<String>(), classified.toSet() - declared)
        assertEquals(classified.size, classified.toSet().size)
    }

    @Test
    fun restoreBringsBackUserDataAndKeepsDeviceState() {
        val game = "com.example.game"
        GameModeManager(context).setSelectedPackages(setOf(game))
        prefs("prime_notify_rules").edit().putString("notification_rules_list", "[]").commit()
        prefs("battery_alerts").edit().putInt("low_level", 15).putBoolean("low_notified", true).commit()
        shortcutIcon("photo.png").apply { parentFile?.mkdirs() }.writeBytes(byteArrayOf(1, 2, 3))
        val json = BackupManager.exportToJson(context)

        GameModeManager(context).setSelectedPackages(emptySet())
        prefs("prime_notify_rules").edit().clear().commit()
        prefs("battery_alerts").edit().putInt("low_level", 40).putBoolean("low_notified", false).commit()
        shortcutIcon("photo.png").delete()
        shortcutIcon("stale.png").writeBytes(byteArrayOf(9))
        assertTrue(restoreAll(json))

        assertEquals(setOf(game), GameModeManager(context).getSelectedPackages())
        assertEquals("[]", prefs("prime_notify_rules").getString("notification_rules_list", null))
        assertEquals(15, prefs("battery_alerts").getInt("low_level", 0))
        assertFalse(prefs("battery_alerts").getBoolean("low_notified", true))
        assertEquals(listOf(1, 2, 3), shortcutIcon("photo.png").readBytes().map { it.toInt() })
        assertFalse(shortcutIcon("stale.png").exists())
    }

    @Test
    fun settingsThatChangeTheSystemStayOutOfTheBackup() {
        prefs("per_app_width").edit().putString("com.example.app", "600").commit()
        prefs("game_tuning").edit().putString("com.example.game", "0.75,60").commit()
        prefs("settings_database").edit().putString("boot_settings", "[]").commit()
        prefs("premium_limits").edit().putInt("game_mode_uses", 3).commit()

        val json = BackupManager.exportToJson(context)

        BackupManager.EXCLUDED_PREFS.forEach { name -> assertFalse(name, json.contains("\"$name\"")) }
    }

    @Test
    fun excludedFilesInABackupAreIgnoredOnImport() {
        prefs("per_app_width").edit().putString("com.example.app", "600").commit()
        prefs("premium_limits").edit().putInt("game_mode_uses", 3).commit()
        val json = """
            {"format": 2,
             "preferences": {
               "per_app_width": {"com.example.app": {"type": "string", "value": "320"}},
               "premium_limits": {"game_mode_uses": {"type": "int", "value": 0}}
             },
             "files": {"shortcut_icons": {"../escaped.png": "AQ=="}}}
        """.trimIndent()

        assertTrue(restoreAll(json))

        assertEquals("600", prefs("per_app_width").getString("com.example.app", null))
        assertEquals(3, prefs("premium_limits").getInt("game_mode_uses", 0))
        assertFalse(File(context.filesDir, "escaped.png").exists())
    }

    @Test
    fun userDataCreatedAfterTheBackupIsRemovedOnRestore() {
        val json = BackupManager.exportToJson(context)
        prefs("close_apps_exclusions").edit().putString("selected_packages", "[\"com.example.chat\"]").commit()

        assertTrue(restoreAll(json))

        assertTrue(prefs("close_apps_exclusions").all.isEmpty())
    }

    @Test
    fun restoredNotificationLogReplacesTheOneInMemory() {
        val logger = LoggingManager.getInstance(context)
        logger.clearLogs()
        logger.logNotification("com.example.mail", "Mail", "Hello", "Body", emptyList())
        val json = BackupManager.exportToJson(context)

        logger.clearLogs()
        logger.logNotification("com.example.chat", "Chat", "Other", "Body", emptyList())
        assertTrue(restoreAll(json))

        assertEquals(listOf("com.example.mail"), logger.getLogs().map { it.packageName })
    }

    @Test
    fun backupsFromANewerFormatAreRejected() {
        assertNull(BackupManager.parse("""{"format": 99, "preferences": {}}"""))
    }

    @Test
    fun onlyTheSelectedSectionsAreRestored() {
        GameModeManager(context).setSelectedPackages(setOf("com.example.game"))
        prefs("prime_notify_rules").edit().putString("notification_rules_list", "[1]").commit()
        val backup = requireNotNull(BackupManager.parse(BackupManager.exportToJson(context)))

        GameModeManager(context).setSelectedPackages(emptySet())
        prefs("prime_notify_rules").edit().putString("notification_rules_list", "[2]").commit()
        assertTrue(BackupManager.restore(context, backup, setOf(BackupSection.APP_LISTS)))

        assertEquals(setOf("com.example.game"), GameModeManager(context).getSelectedPackages())
        assertEquals("[2]", prefs("prime_notify_rules").getString("notification_rules_list", null))
    }

    @Test
    fun onlySectionsWithDataAreOffered() {
        prefs("prime_notify_rules").edit().putString("notification_rules_list", "[1]").commit()

        val backup = requireNotNull(BackupManager.parse(BackupManager.exportToJson(context)))

        assertTrue(BackupSection.NOTIFICATION_RULES in backup.sections)
        assertFalse(BackupSection.SHORTCUTS in backup.sections)
    }

    private fun restoreAll(json: String): Boolean {
        val backup = BackupManager.parse(json) ?: return false
        return BackupManager.restore(context, backup, BackupSection.entries.toSet())
    }

    private fun prefs(name: String) = context.getSharedPreferences(name, Context.MODE_PRIVATE)

    private fun shortcutIcon(name: String) = File(File(context.filesDir, "shortcut_icons"), name)
}
