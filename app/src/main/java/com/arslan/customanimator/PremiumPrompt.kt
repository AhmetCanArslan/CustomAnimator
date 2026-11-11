package com.arslan.customanimator

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import com.arslan.customanimator.utils.SettingsManager

@Composable
fun PremiumPrompt(enabled: Boolean) {
    val context = LocalContext.current
    LaunchedEffect(enabled) {
        val due = enabled &&
            !isPremiumNow() &&
            SettingsManager.hasCompletedOnboarding(context) &&
            SettingsManager.shouldShowPremiumPrompt(context)
        if (!due) return@LaunchedEffect
        SettingsManager.markPremiumPromptHandled(context)
        PremiumPaywall.show(null)
    }
}
