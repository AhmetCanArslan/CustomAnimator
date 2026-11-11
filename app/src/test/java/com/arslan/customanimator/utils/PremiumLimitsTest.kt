package com.arslan.customanimator.utils

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PremiumLimitsTest {

    private lateinit var context: Context
    private val noon = 1_700_000_000_000L
    private val dayMs = 24L * 60 * 60 * 1000

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("premium_limits", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun everyLimitedFeatureGetsThreeTriesThatNeverComeBack() {
        PremiumLimits.Limited.entries.filter { it != PremiumLimits.Limited.ICON_CHANGER }.forEach { feature ->
            assertEquals(3, PremiumLimits.usesLeft(context, feature))
            repeat(4) { PremiumLimits.recordUse(context, feature) }
            assertEquals(0, PremiumLimits.usesLeft(context, feature))
        }
    }

    @Test
    fun usingOneFeatureLeavesTheOthersUntouched() {
        PremiumLimits.recordUse(context, PremiumLimits.Limited.GAME_MODE)
        assertEquals(2, PremiumLimits.usesLeft(context, PremiumLimits.Limited.GAME_MODE))
        assertEquals(3, PremiumLimits.usesLeft(context, PremiumLimits.Limited.DEBLOATER))
    }

    @Test
    fun oldPeriodicUsesDoNotBreakTheNewCounters() {
        context.getSharedPreferences("premium_limits", Context.MODE_PRIVATE).edit()
            .putLong("booster", 19_000L)
            .putLong("last_seen_ms", noon)
            .commit()
        assertEquals(3, PremiumLimits.usesLeft(context, PremiumLimits.Limited.BOOSTER))
    }

    @Test
    fun freeLimitsMatchTheDocumentedValues() {
        assertEquals(3, PremiumLimits.FREE_SHORTCUTS)
        assertEquals(2, PremiumLimits.FREE_APPS)
        assertEquals(2, PremiumLimits.FREE_NOTIFY_RULES)
    }

    @Test
    fun iconChangesKeepTheirStoredCountAndStopAtTwo() {
        context.getSharedPreferences("premium_limits", Context.MODE_PRIVATE).edit().putInt("icon_changes", 1).commit()
        assertEquals(1, PremiumLimits.usesLeft(context, PremiumLimits.Limited.ICON_CHANGER))
        PremiumLimits.recordUse(context, PremiumLimits.Limited.ICON_CHANGER)
        PremiumLimits.recordUse(context, PremiumLimits.Limited.ICON_CHANGER)
        assertEquals(0, PremiumLimits.usesLeft(context, PremiumLimits.Limited.ICON_CHANGER))
    }

    @Test
    fun premiumPromptWaitsADayAfterItWasHandled() {
        assertTrue(SettingsManager.shouldShowPremiumPrompt(context, noon))
        SettingsManager.markPremiumPromptHandled(context, noon)
        assertFalse(SettingsManager.shouldShowPremiumPrompt(context, noon + dayMs - 1))
        assertTrue(SettingsManager.shouldShowPremiumPrompt(context, noon + dayMs))
    }
}
