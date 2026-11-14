package com.arslan.customanimator

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SettingsBackupRestore
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.Image
import androidx.annotation.StringRes
import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arslan.customanimator.ui.components.IconBadge
import com.arslan.customanimator.ui.theme.AppShapes
import com.arslan.customanimator.ui.theme.LocalExtendedColors
import com.arslan.customanimator.ui.theme.LocalThemeController
import com.arslan.customanimator.ui.theme.ThemeMode
import com.arslan.customanimator.ui.theme.pressScale
import com.arslan.customanimator.utils.ChangelogManager
import com.arslan.customanimator.utils.ChangelogRelease
import com.arslan.customanimator.utils.BackupManager
import com.arslan.customanimator.utils.SystemResetManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.arslan.customanimator.utils.LocalShizukuAvailable
import com.arslan.customanimator.utils.LocalShizukuPermission
import com.arslan.customanimator.utils.LocalWriteSecureSettings
import androidx.compose.ui.input.nestedscroll.nestedScroll
import com.arslan.customanimator.ui.components.ScreenTopBar
import com.arslan.customanimator.ui.components.screenContentPadding

private const val DEVELOPER_EMAIL = "ahmetcanarslandev@gmail.com"
private const val PRIVACY_POLICY_URL =
    "https://github.com/ahmetcanarslan/customanimator/blob/main/PRIVACY_POLICY.md"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    isShizukuAvailable: Boolean = LocalShizukuAvailable.current,
    hasShizukuPermission: Boolean = LocalShizukuPermission.current,
    hasWriteSecureSettings: Boolean = LocalWriteSecureSettings.current,
    onNavigateToPermissions: () -> Unit,
    listState: LazyListState = rememberLazyListState()
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val openSetup = LocalOpenSetupGuide.current
    val coroutineScope = rememberCoroutineScope()
    val canRevert = hasShizukuPermission || hasWriteSecureSettings
    var showRevertConfirm by remember { mutableStateOf(false) }
    var changelog by remember { mutableStateOf<List<ChangelogRelease>>(emptyList()) }
    var isReverting by remember { mutableStateOf(false) }

    val toast: (Int) -> Unit = { res ->
        Toast.makeText(context, resources.getString(res), Toast.LENGTH_SHORT).show()
    }

    val isPremium by rememberIsPremium()
    val premiumPrice by rememberPremiumPrice()
    var isRestoring by remember { mutableStateOf(false) }
    val activity = LocalActivity.current

    val backupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        coroutineScope.launch {
            val success = withContext(Dispatchers.IO) { BackupManager.writeBackup(context, uri) }
            toast(if (success) R.string.backup_saved else R.string.action_failed)
        }
    }

    var pendingBackup by remember { mutableStateOf<BackupManager.Backup?>(null) }

    val restoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        coroutineScope.launch {
            val backup = withContext(Dispatchers.IO) { BackupManager.readBackup(context, uri) }
            when {
                backup == null -> toast(R.string.restore_failed)
                backup.sections.isEmpty() -> toast(R.string.restore_empty)
                else -> pendingBackup = backup
            }
        }
    }

    pendingBackup?.let { backup ->
        RestoreBackupSheet(
            backup = backup,
            onRestore = { sections ->
                pendingBackup = null
                coroutineScope.launch {
                    val success = withContext(Dispatchers.IO) { BackupManager.restore(context, backup, sections) }
                    toast(if (success) R.string.restore_done else R.string.action_failed)
                    if (success) activity?.recreate()
                }
            },
            onDismiss = { pendingBackup = null }
        )
    }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            ScreenTopBar(
                title = stringResource(R.string.settings),
                onBack = onBack,
                scrollBehavior = scrollBehavior
            )
        }
    ) { paddingValues ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = screenContentPadding(paddingValues, top = 0.dp, bottom = 0.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            item(key = "top_spacer") {
                Spacer(modifier = Modifier.height(4.dp))
            }

            item(key = "more_apps") {
                SettingsSection(title = stringResource(R.string.section_more_apps)) {
                    MORE_APPS.forEachIndexed { index, app ->
                        if (index > 0) SettingDivider()
                        MoreAppRow(app)
                    }
                }
            }

            item(key = "appearance") {
                SettingsSection(title = stringResource(R.string.settings_appearance)) {
                    ThemeModeSelector()
                }
            }

            item(key = "backup") {
                SettingsSection(title = stringResource(R.string.settings_backup)) {
                    ActionSettingRow(
                        icon = Icons.Filled.Save,
                        title = stringResource(R.string.backup_app_data),
                        description = stringResource(R.string.backup_app_data_desc),
                        onClick = {
                            backupLauncher.launch(BackupManager.suggestedFileName())
                        }
                    )
                    SettingDivider()
                    ActionSettingRow(
                        icon = Icons.Filled.Restore,
                        title = stringResource(R.string.restore_app_data),
                        description = stringResource(R.string.restore_app_data_desc),
                        onClick = { restoreLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }
                    )
                    SettingDivider()
                    ActionSettingRow(
                        icon = Icons.Filled.SettingsBackupRestore,
                        title = stringResource(R.string.revert_everything),
                        description = if (canRevert) {
                            stringResource(R.string.revert_everything_desc)
                        } else {
                            stringResource(R.string.developer_needs_shizuku)
                        },
                        descriptionColor = MaterialTheme.colorScheme.error,
                        onClick = {
                            if (canRevert) {
                                showRevertConfirm = true
                            } else {
                                openSetup()
                            }
                        }
                    )
                }
            }

            item(key = "premium") {
                SettingsSection(title = stringResource(R.string.settings_premium)) {
                    if (BuildConfig.DEBUG) DebugPremiumRow(isPremium)
                    if (isPremium) {
                        ActionSettingRow(
                            icon = Icons.Filled.CheckCircle,
                            title = stringResource(R.string.settings_premium),
                            description = stringResource(R.string.premium_owned),
                            descriptionColor = LocalExtendedColors.current.success,
                            onClick = {}
                        )
                    } else {
                        ActionSettingRow(
                            icon = Icons.Filled.WorkspacePremium,
                            title = stringResource(R.string.settings_premium),
                            description = premiumPrice?.let {
                                stringResource(R.string.premium_desc_price, it)
                            } ?: stringResource(R.string.premium_desc),
                            onClick = { PremiumPaywall.show(null) }
                        )
                        SettingDivider()
                        ActionSettingRow(
                            icon = Icons.Filled.ShoppingCart,
                            title = stringResource(R.string.premium_restore),
                            description = stringResource(R.string.premium_restore_desc),
                            onClick = {
                                if (isRestoring) return@ActionSettingRow
                                isRestoring = true
                                restorePurchases { owned ->
                                    isRestoring = false
                                    toast(
                                        if (owned) R.string.premium_restored
                                        else R.string.premium_nothing_to_restore
                                    )
                                }
                            }
                        )
                    }
                }
            }

            item(key = "about") {
                SettingsSection(title = stringResource(R.string.settings_about)) {
                    val contactSubject = stringResource(R.string.contact_developer_subject)
                    ActionSettingRow(
                        icon = Icons.Filled.Email,
                        title = stringResource(R.string.contact_developer),
                        description = stringResource(R.string.contact_developer_desc),
                        onClick = {
                            val intent = Intent(Intent.ACTION_SENDTO).apply {
                                data = Uri.parse("mailto:${DEVELOPER_EMAIL}")
                                putExtra(Intent.EXTRA_SUBJECT, contactSubject)
                            }
                            try {
                                context.startActivity(intent)
                            } catch (e: android.content.ActivityNotFoundException) {
                                toast(R.string.contact_developer_no_app)
                            }
                        }
                    )
                    SettingDivider()
                    ActionSettingRow(
                        icon = Icons.Filled.NewReleases,
                        title = stringResource(R.string.changelog_title),
                        description = stringResource(R.string.changelog_version, BuildConfig.VERSION_NAME),
                        trailingIcon = Icons.Filled.ChevronRight,
                        onClick = { changelog = ChangelogManager.readAll(context) }
                    )
                    SettingDivider()
                    ActionSettingRow(
                        icon = Icons.Filled.Security,
                        title = stringResource(R.string.permissions_title),
                        description = if (hasWriteSecureSettings)
                            stringResource(R.string.settings_permission_status_granted)
                        else
                            stringResource(R.string.settings_permission_status_not_granted),
                        descriptionColor = if (hasWriteSecureSettings)
                            LocalExtendedColors.current.success
                        else
                            MaterialTheme.colorScheme.error,
                        trailingIcon = Icons.Filled.ChevronRight,
                        onClick = onNavigateToPermissions
                    )
                    SettingDivider()
                    ActionSettingRow(
                        icon = Icons.AutoMirrored.Filled.HelpOutline,
                        title = stringResource(R.string.setup_open),
                        description = stringResource(R.string.setup_open_desc),
                        trailingIcon = Icons.Filled.ChevronRight,
                        onClick = openSetup
                    )
                    SettingDivider()
                    ActionSettingRow(
                        icon = Icons.Filled.PrivacyTip,
                        title = stringResource(R.string.settings_privacy_policy),
                        description = stringResource(R.string.settings_privacy_policy_desc),
                        onClick = {
                            context.startActivity(
                                Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse(PRIVACY_POLICY_URL)
                                )
                            )
                        }
                    )
                }
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (changelog.isNotEmpty()) {
        ChangelogDialog(releases = changelog, onDismiss = { changelog = emptyList() })
    }

    if (showRevertConfirm) {
        AlertDialog(
            onDismissRequest = { if (!isReverting) showRevertConfirm = false },
            title = { Text(stringResource(R.string.revert_everything)) },
            text = { Text(stringResource(R.string.revert_everything_confirm)) },
            confirmButton = {
                Button(
                    enabled = !isReverting,
                    onClick = {
                        isReverting = true
                        coroutineScope.launch {
                            val result = withContext(Dispatchers.IO) {
                                SystemResetManager.revertEverything(context, context.contentResolver)
                            }
                            isReverting = false
                            showRevertConfirm = false
                            toast(
                                if (result.allSucceeded) R.string.revert_everything_done
                                else R.string.revert_everything_partial
                            )
                        }
                    },
                    shapes = ButtonDefaults.shapes()
                ) {
                    Text(
                        stringResource(
                            if (isReverting) R.string.working else R.string.revert_everything
                        )
                    )
                }
            },
            dismissButton = {
                Button(
                    enabled = !isReverting,
                    onClick = { showRevertConfirm = false },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                    shapes = ButtonDefaults.shapes()
                ) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun DebugPremiumRow(isPremium: Boolean) {
    val context = LocalContext.current
    ToggleRow(
        icon = Icons.Filled.BugReport,
        title = stringResource(R.string.premium_debug),
        description = stringResource(R.string.premium_debug_desc),
        checked = isPremium,
        onCheckedChange = { Billing.setDebugPremium(context, it) }
    )
    SettingDivider()
}

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.padding(start = 4.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(width = 4.dp, height = 14.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(AppShapes.card)
                .background(MaterialTheme.colorScheme.surfaceContainer)
        ) {
            content()
        }
    }
}

private data class MoreApp(
    val packageName: String,
    @DrawableRes val icon: Int,
    @StringRes val name: Int,
    @StringRes val description: Int
)

private val MORE_APPS = listOf(
    MoreApp("com.arslan.flowactions", R.drawable.promo_flowactions, R.string.app_flowactions_name, R.string.app_flowactions_desc),
    MoreApp("com.arslan.shizuwall", R.drawable.promo_shizuwall, R.string.app_shizuwall_name, R.string.app_shizuwall_desc)
)

@Composable
private fun MoreAppRow(app: MoreApp) {
    val context = LocalContext.current
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(interactionSource, 0.985f)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=${app.packageName}"))
                    )
                }
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painter = painterResource(app.icon),
            contentDescription = null,
            modifier = Modifier.size(44.dp).clip(RoundedCornerShape(12.dp))
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(text = stringResource(app.name), style = MaterialTheme.typography.titleSmall)
            Text(
                text = stringResource(app.description),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Image(
            painter = painterResource(R.drawable.ic_google_play),
            contentDescription = stringResource(R.string.more_apps_open),
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun SettingDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
    )
}

@Composable
private fun ActionSettingRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    description: String,
    descriptionColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    trailingIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(interactionSource, 0.985f)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconBadge(icon = icon, size = 36.dp)
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = descriptionColor
            )
        }
        if (trailingIcon != null) {
            Icon(
                imageVector = trailingIcon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun ThemeModeSelector() {
    val controller = LocalThemeController.current
    val options = listOf(
        Triple(ThemeMode.SYSTEM, Icons.Filled.BrightnessAuto, R.string.theme_system),
        Triple(ThemeMode.LIGHT, Icons.Filled.LightMode, R.string.theme_light),
        Triple(ThemeMode.DARK, Icons.Filled.DarkMode, R.string.theme_dark)
    )
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
        Text(
            text = stringResource(R.string.settings_theme),
            style = MaterialTheme.typography.titleSmall
        )
        Spacer(modifier = Modifier.height(12.dp))
        val labels = options.map { stringResource(it.third) }
        val labelStyle = MaterialTheme.typography.labelMedium
        val textMeasurer = rememberTextMeasurer()
        val density = LocalDensity.current
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val stackedSegments = remember(maxWidth, labels, labelStyle, density) {
            val widestLabelPx = labels.maxOf { textMeasurer.measure(it, labelStyle).size.width }
            val segmentPx = with(density) {
                ((maxWidth - 8.dp - 8.dp) / options.size).toPx()
            }
            val iconAreaPx = with(density) { (18.dp + 6.dp + 8.dp).toPx() }
            widestLabelPx + iconAreaPx > segmentPx
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(AppShapes.chip)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            options.forEach { (mode, icon, labelRes) ->
                val selected = controller.mode == mode
                val container by animateColorAsState(
                    targetValue = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        Color.Transparent
                    },
                    animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
                    label = "themeSegment"
                )
                val content by animateColorAsState(
                    targetValue = if (selected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
                    label = "themeSegmentContent"
                )
                val interactionSource = remember { MutableInteractionSource() }
                val segmentModifier = Modifier
                    .weight(1f)
                    .pressScale(interactionSource, 0.94f)
                    .clip(AppShapes.chip)
                    .background(container)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = LocalIndication.current
                    ) { controller.updateMode(mode) }
                    .padding(vertical = 10.dp, horizontal = 4.dp)

                if (stackedSegments) {
                    Column(
                        modifier = segmentModifier,
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = content,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(labelRes),
                            style = MaterialTheme.typography.labelMedium,
                            color = content,
                            maxLines = 2,
                            textAlign = TextAlign.Center,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    Row(
                        modifier = segmentModifier,
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = content,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(
                            text = stringResource(labelRes),
                            style = MaterialTheme.typography.labelMedium,
                            color = content,
                            maxLines = 2,
                            textAlign = TextAlign.Center,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
        }
    }
}
