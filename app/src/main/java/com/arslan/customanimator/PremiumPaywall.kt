package com.arslan.customanimator

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.SettingsSuggest
import androidx.compose.material.icons.filled.SmartButton
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.arslan.customanimator.ui.components.AppCard
import com.arslan.customanimator.ui.components.IconBadge

object PremiumPaywall {
    private class Request(val reason: String?)

    private var request by mutableStateOf<Request?>(null)

    fun show(reason: String?) {
        request = Request(reason)
    }

    @Composable
    fun Host() {
        val current = request ?: return
        val isPremium by rememberIsPremium()
        LaunchedEffect(isPremium) { if (isPremium) request = null }
        PremiumPaywallSheet(reason = current.reason, onDismiss = { request = null })
    }
}

private val PREMIUM_FEATURES: List<Pair<ImageVector, Int>> = listOf(
    Icons.Filled.Bolt to R.string.premium_feature_runs,
    Icons.Filled.CleaningServices to R.string.premium_feature_system_tools,
    Icons.Filled.Android to R.string.premium_feature_apk_tools,
    Icons.Filled.Apps to R.string.premium_feature_per_app,
    Icons.Filled.NotificationsActive to R.string.premium_feature_unlimited_items,
    Icons.Filled.SmartButton to R.string.premium_feature_buttons,
    Icons.Filled.SettingsSuggest to R.string.premium_feature_advanced,
    Icons.Filled.PrivacyTip to R.string.premium_feature_insights
)

@Composable
private fun PremiumPaywallSheet(reason: String?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val price by rememberPremiumPrice()
    val buyLabel = price?.let { stringResource(R.string.premium_paywall_buy_price, it) }
        ?: stringResource(R.string.premium_paywall_buy)
    PickerSheet(
        title = stringResource(R.string.premium_paywall_title),
        subtitle = stringResource(R.string.premium_paywall_subtitle),
        onDismiss = onDismiss
    ) {
        if (reason != null) {
            item(key = "reason") {
                AppCard(
                    contentPadding = 16.dp,
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier.padding(bottom = 8.dp)
                ) {
                    Text(
                        text = reason,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
            }
        }
        items(PREMIUM_FEATURES, key = { it.second }) { (icon, textRes) ->
            PremiumFeatureRow(icon = icon, text = stringResource(textRes))
        }
        item(key = "buy") {
            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = { startPremiumPurchase(context) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shapes = ButtonDefaults.shapes()
            ) {
                Text(text = buyLabel, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun PremiumFeatureRow(icon: ImageVector, text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconBadge(icon = icon, size = 36.dp)
        Text(text = text, style = MaterialTheme.typography.bodyLarge)
    }
}
