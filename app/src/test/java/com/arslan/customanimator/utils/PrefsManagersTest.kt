package com.arslan.customanimator.utils

import android.content.Context
import android.content.Intent
import android.content.ComponentName
import android.graphics.Bitmap
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.arslan.customanimator.data.SharedItem
import com.arslan.customanimator.data.ShortcutEntry
import com.arslan.customanimator.data.ShortcutType
import com.arslan.customanimator.ui.theme.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PrefsManagersTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    @Test
    fun gameTuningReadsValidEntriesAndDropsCorruptOnes() {
        context.getSharedPreferences("game_tuning", Context.MODE_PRIVATE).edit()
            .putString("com.example.both", "0.75,60")
            .putString("com.example.fps", ",45")
            .putString("com.example.corrupt", "2.5,999")
            .putInt("com.example.wrong_type", 3)
            .commit()

        val tunings = GameTuningManager.getAll(context)

        assertEquals(GameTuningManager.Tuning(scale = "0.75", fps = "60"), tunings["com.example.both"])
        assertEquals(GameTuningManager.Tuning(fps = "45"), tunings["com.example.fps"])
        assertEquals(setOf("com.example.both", "com.example.fps"), tunings.keys)
    }

    @Test
    fun infoNoticeStartsVisibleAndStaysDismissed() {
        assertFalse(InfoNoticeManager.isDismissed(context, "game_mode_info"))
        InfoNoticeManager.dismiss(context, "game_mode_info")
        assertTrue(InfoNoticeManager.isDismissed(context, "game_mode_info"))
        assertFalse(InfoNoticeManager.isDismissed(context, "hwui_restart"))
    }

    @Test
    fun selectedAppsRoundTripAndToggle() {
        val manager = GameModeManager(context)
        manager.setSelectedPackages(setOf("com.example.game", "com.example.other"))
        assertEquals(setOf("com.example.game", "com.example.other"), manager.getSelectedPackages())

        assertTrue(manager.getSelectedPackages().contains("com.example.game"))
        val afterRemove = manager.togglePackage("com.example.game")
        assertFalse(afterRemove.contains("com.example.game"))
        val afterAdd = manager.togglePackage("com.example.game")
        assertTrue(afterAdd.contains("com.example.game"))
    }

    @Test
    fun gameModeExclusionsAreStoredApartFromGames() {
        GameModeManager(context).setSelectedPackages(setOf("com.example.game"))
        val exclusions = GameModeExclusionManager(context)
        exclusions.setSelectedPackages(setOf("com.example.messenger"))

        assertEquals(setOf("com.example.messenger"), exclusions.getSelectedPackages())
        assertEquals(setOf("com.example.game"), GameModeManager(context).getSelectedPackages())
        assertFalse(
            GameModeTargets.resolve(context, setOf("com.example.game"), exclusions.getSelectedPackages())
                .contains("com.example.messenger")
        )
    }

    @Test
    fun selectedAppsNeverKeepOwnPackage() {
        val manager = GameModeManager(context)
        manager.setSelectedPackages(setOf(context.packageName, "com.example.app"))
        assertFalse(manager.getSelectedPackages().contains(context.packageName))
        assertTrue(manager.getSelectedPackages().contains("com.example.app"))
    }

    @Test
    fun selectedAppsSurviveCorruptStorage() {
        context.getSharedPreferences("game_mode_apps", Context.MODE_PRIVATE)
            .edit().putString("selected_packages", "not-json").apply()
        assertTrue(GameModeManager(context).getSelectedPackages().isEmpty())
    }

    @Test
    fun settingsDatabaseBootValuesRoundTripAndReapply() {
        SettingsDatabaseManager.setAppliedOnBoot(context, SettingsNamespace.GLOBAL, "custom_animator_global", "7")
        SettingsDatabaseManager.setAppliedOnBoot(context, SettingsNamespace.SECURE, "custom_animator_secure", "a=b")
        SettingsDatabaseManager.setAppliedOnBoot(context, SettingsNamespace.GLOBAL, "custom_animator_global", "8")
        assertEquals(setOf("custom_animator_global"), SettingsDatabaseManager.bootKeys(context, SettingsNamespace.GLOBAL))
        assertEquals(setOf("custom_animator_secure"), SettingsDatabaseManager.bootKeys(context, SettingsNamespace.SECURE))
        assertTrue(SettingsDatabaseManager.bootKeys(context, SettingsNamespace.SYSTEM).isEmpty())

        assertEquals(2, SettingsDatabaseManager.reapplyBootSettings(context))
        assertEquals("8", android.provider.Settings.Global.getString(context.contentResolver, "custom_animator_global"))
        assertEquals("a=b", android.provider.Settings.Secure.getString(context.contentResolver, "custom_animator_secure"))

        SettingsDatabaseManager.setAppliedOnBoot(context, SettingsNamespace.GLOBAL, "custom_animator_global", null)
        assertEquals(
            listOf(BootSetting(SettingsNamespace.SECURE, "custom_animator_secure", "a=b")),
            SettingsDatabaseManager.bootSettings(context)
        )
    }

    @Test
    fun settingsDatabaseBootValuesSurviveCorruptStorage() {
        val prefs = context.getSharedPreferences("settings_database", Context.MODE_PRIVATE)
        prefs.edit().putString("boot_settings", "{not json").commit()
        assertTrue(SettingsDatabaseManager.bootSettings(context).isEmpty())
        prefs.edit().putString(
            "boot_settings",
            "[{\"namespace\":\"NOPE\",\"key\":\"a\",\"value\":\"1\"},{\"namespace\":\"GLOBAL\",\"key\":\"bad key\",\"value\":\"1\"},{\"namespace\":\"SYSTEM\",\"key\":\"ok\"},3,{\"namespace\":\"SYSTEM\",\"key\":\"kept\",\"value\":\"\"}]"
        ).commit()
        assertEquals(listOf(BootSetting(SettingsNamespace.SYSTEM, "kept", "")), SettingsDatabaseManager.bootSettings(context))
        assertEquals(0, SettingsDatabaseManager.reapplyBootSettings(context))
    }

    @Test
    fun threadingConfigsPersistOnlyNonDefaults() {
        val manager = AppThreadingManager(context)
        manager.getConfigs().keys.forEach { manager.setConfig(it, AppThreadingConfig()) }

        manager.setConfig("com.example.game", AppThreadingConfig(ThreadAffinityMode.BIG, ThreadPriority.HIGH))
        manager.setConfig("com.example.plain", AppThreadingConfig())

        val configs = manager.getConfigs()
        assertEquals(1, configs.size)
        assertEquals(ThreadAffinityMode.BIG, configs["com.example.game"]?.affinity)
        assertEquals(ThreadPriority.HIGH, configs["com.example.game"]?.priority)
        assertFalse(configs.containsKey("com.example.plain"))

        manager.setConfig("com.example.game", AppThreadingConfig())
        assertTrue(manager.getConfigs().isEmpty())
    }

    @Test
    fun threadingEnumsFallBackToDefaults() {
        assertEquals(ThreadAffinityMode.ALL, ThreadAffinityMode.fromValue(null))
        assertEquals(ThreadAffinityMode.ALL, ThreadAffinityMode.fromValue("nonsense"))
        assertEquals(ThreadAffinityMode.LITTLE, ThreadAffinityMode.fromValue("little"))
        assertEquals(ThreadPriority.NORMAL, ThreadPriority.fromValue("nonsense"))
        assertEquals(ThreadPriority.HIGH, ThreadPriority.fromValue("high"))
        assertTrue(ThreadPriority.HIGH.nice < ThreadPriority.NORMAL.nice)
        assertTrue(ThreadPriority.LOW.nice > ThreadPriority.NORMAL.nice)
    }

    @Test
    fun threadingSurvivesCorruptStorage() {
        context.getSharedPreferences("app_threading", Context.MODE_PRIVATE)
            .edit().putString("configs", "{{{").apply()
        assertTrue(AppThreadingManager(context).getConfigs().isEmpty())
    }

    @Test
    fun settingsManagerDefaultsAndRoundTrip() {
        assertEquals(ThemeMode.SYSTEM, SettingsManager.getThemeMode(context))
        SettingsManager.setThemeMode(context, ThemeMode.DARK)
        assertEquals(ThemeMode.DARK, SettingsManager.getThemeMode(context))

        assertEquals("slider", SettingsManager.getInputMode(context))
        SettingsManager.setInputMode(context, "text")
        assertEquals("text", SettingsManager.getInputMode(context))

        assertNull(SettingsManager.getLastScreen(context))
        SettingsManager.setLastScreen(context, "HWUI_TWEAKS")
        SettingsManager.setLastTab(context, "MORE")
        assertEquals("HWUI_TWEAKS", SettingsManager.getLastScreen(context))
        assertEquals("MORE", SettingsManager.getLastTab(context))
    }

    @Test
    fun collapsedToolSectionsRoundTrip() {
        assertEquals(emptySet<String>(), SettingsManager.getCollapsedToolSections(context))
        SettingsManager.setCollapsedToolSections(context, setOf("apps", "developer"))
        assertEquals(setOf("apps", "developer"), SettingsManager.getCollapsedToolSections(context))
        SettingsManager.setCollapsedToolSections(context, setOf("developer"))
        assertEquals(setOf("developer"), SettingsManager.getCollapsedToolSections(context))
    }

    @Test
    fun animationPresetsRoundTrip() {
        val manager = PresetManager(context)
        assertTrue(manager.savePreset("Fast", 0.5f, 0.5f, 0.5f))
        val presets = manager.getAllPresets()
        assertEquals(1, presets.size)
        assertEquals("Fast", presets[0].name)
        assertEquals(0.5f, presets[0].windowAnimationScale, 0.001f)

        assertTrue(manager.deletePreset(presets[0].id))
        assertTrue(manager.getAllPresets().isEmpty())
    }

    @Test
    fun widthPresetsRoundTrip() {
        val manager = WidthPresetManager(context)
        assertTrue(manager.savePreset("Compact", 400))
        val presets = manager.getAllPresets()
        assertEquals(1, presets.size)
        assertEquals(400, presets[0].widthDp)
        assertTrue(manager.deletePreset(presets[0].id))
        assertTrue(manager.getAllPresets().isEmpty())
    }

    @Test
    fun backupExportsAndRestoresPreferences() {
        SettingsManager.setInputMode(context, "text")
        GameModeManager(context).setSelectedPackages(setOf("com.example.game"))

        val json = BackupManager.exportToJson(context)
        assertTrue(json.contains("custom_animator_prefs"))

        SettingsManager.setInputMode(context, "slider")
        val backup = requireNotNull(BackupManager.parse(json))
        assertTrue(BackupManager.restore(context, backup, backup.sections.toSet()))
        assertEquals("text", SettingsManager.getInputMode(context))
    }

    @Test
    fun backupRejectsGarbage() {
        assertNull(BackupManager.parse("definitely not json"))
    }

    @Test
    fun shortcutsRoundTripUpdateAndDelete() {
        val icon = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        val entry = ShortcutEntry(
            id = "photo",
            type = ShortcutType.FILE,
            label = "Holiday",
            uri = "content://media/1",
            mimeType = "image/jpeg"
        )

        ShortcutStore.save(context, entry, icon)
        assertEquals(listOf(entry), ShortcutStore.getAll(context))
        assertEquals(8, ShortcutStore.loadIcon(context, "photo")?.width)

        val reassigned = entry.copy(packageName = "com.example.gallery", activityName = "com.example.gallery.View")
        ShortcutStore.update(context, reassigned)
        assertEquals(reassigned, ShortcutStore.get(context, "photo"))

        ShortcutStore.delete(context, "photo")
        assertTrue(ShortcutStore.getAll(context).isEmpty())
        assertNull(ShortcutStore.loadIcon(context, "photo"))
    }

    @Test
    fun shortcutDefaultHandlerIsRememberedPerFileType() {
        val gallery = ComponentName("com.example.gallery", "com.example.gallery.View")
        assertNull(ShortcutStore.getDefaultHandler(context, "image/jpeg"))

        ShortcutStore.setDefaultHandler(context, "image/jpeg", gallery)
        assertEquals(gallery, ShortcutStore.getDefaultHandler(context, "image/jpeg"))
        assertNull(ShortcutStore.getDefaultHandler(context, "application/pdf"))

        ShortcutStore.setDefaultHandler(context, "image/jpeg", null)
        assertNull(ShortcutStore.getDefaultHandler(context, "image/jpeg"))
    }

    @Test
    fun shortcutLinksGetASchemeOnlyWhenMissing() {
        assertEquals("https://example.com", ShortcutMaker.normalizeLink(" example.com "))
        assertEquals("myapp://open", ShortcutMaker.normalizeLink("myapp://open"))
    }

    @Test
    fun saveToDeviceAsksUntilAFolderIsChosen() {
        val folder = Uri.parse("content://com.android.externalstorage.documents/tree/primary%3ADocuments%2FSaved")
        assertNull(SaveToDeviceManager.getDefaultFolder(context))

        SaveToDeviceManager.setDefaultFolder(context, folder)
        assertEquals(folder, SaveToDeviceManager.getDefaultFolder(context))
        assertEquals("Documents/Saved", SaveToDeviceManager.folderLabel(folder))

        SaveToDeviceManager.setDefaultFolder(context, null)
        assertNull(SaveToDeviceManager.getDefaultFolder(context))
    }

    @Test
    fun saveToDeviceReadsSharedTextAndIgnoresFileUris() {
        val text = Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_TEXT, "hello")
        assertEquals(listOf(SharedItem(text = "hello")), SaveToDeviceManager.sharedItems(text))

        val file = Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, Uri.parse("file:///data/data/secret"))
        assertTrue(SaveToDeviceManager.sharedItems(file).isEmpty())
    }

    @Test
    fun shortcutFoldersPointAtTheDocumentBehindThePickedTree() {
        val tree = Uri.parse("content://com.android.externalstorage.documents/tree/primary%3ADownload")
        assertEquals(
            "content://com.android.externalstorage.documents/document/primary%3ADownload",
            ShortcutMaker.folderUri(tree).toString()
        )
    }
}
