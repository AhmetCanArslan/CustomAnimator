package com.arslan.customanimator

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.arslan.customanimator.utils.PremiumLimits

private var useChanges by mutableIntStateOf(0)

@Composable
fun rememberUseLimitReached(feature: PremiumLimits.Limited): Boolean {
    val context = LocalContext.current
    val isPremium by rememberIsPremium()
    return useChanges >= 0 && !isPremium && PremiumLimits.usesLeft(context, feature) == 0
}

fun runWithUseLimit(context: Context, feature: PremiumLimits.Limited, action: () -> Unit) {
    runIfUsesLeft(context, feature) {
        recordUse(context, feature)
        action()
    }
}

fun runIfUsesLeft(context: Context, feature: PremiumLimits.Limited, action: () -> Unit) {
    if (isPremiumNow() || PremiumLimits.usesLeft(context, feature) > 0) {
        action()
        return
    }
    PremiumPaywall.show(context.getString(R.string.premium_trial_used, feature.freeUses))
}

fun recordUse(context: Context, feature: PremiumLimits.Limited) {
    if (isPremiumNow()) return
    PremiumLimits.recordUse(context, feature)
    useChanges++
}

fun runWithShortcutLimit(context: Context, shortcutCount: Int, action: () -> Unit) {
    if (isPremiumNow() || shortcutCount < PremiumLimits.FREE_SHORTCUTS) {
        action()
        return
    }
    PremiumPaywall.show(context.getString(R.string.premium_shortcut_limit, PremiumLimits.FREE_SHORTCUTS))
}

fun runWithAppLimit(context: Context, configuredPackages: Collection<String>, packageName: String, action: () -> Unit) {
    if (isPremiumNow() || packageName in configuredPackages || configuredPackages.size < PremiumLimits.FREE_APPS) {
        action()
        return
    }
    PremiumPaywall.show(context.getString(R.string.premium_app_limit, PremiumLimits.FREE_APPS))
}

fun runWithButtonPremium(context: Context, alreadySet: Boolean, action: () -> Unit) {
    if (isPremiumNow() || alreadySet) {
        action()
        return
    }
    PremiumPaywall.show(context.getString(R.string.premium_button_required))
}

fun runWithPremium(context: Context, @StringRes messageRes: Int, action: () -> Unit) {
    if (isPremiumNow()) {
        action()
        return
    }
    PremiumPaywall.show(context.getString(messageRes))
}

@Composable
fun rememberShortcutLimitReached(shortcutCount: Int): Boolean {
    val isPremium by rememberIsPremium()
    return !isPremium && shortcutCount >= PremiumLimits.FREE_SHORTCUTS
}
