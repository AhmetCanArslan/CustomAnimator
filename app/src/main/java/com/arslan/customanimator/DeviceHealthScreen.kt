package com.arslan.customanimator

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.Gradient
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.SmartButton
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.arslan.customanimator.ui.components.ScreenTopBar

enum class DeviceHealthSection(@StringRes val titleRes: Int) {
    INFO(R.string.dh_section_info),
    DISPLAY(R.string.dh_section_display),
    TOUCH(R.string.dh_section_touch),
    AUDIO(R.string.dh_section_audio),
    HARDWARE(R.string.dh_section_hardware)
}

enum class DeviceHealthTest(
    val section: DeviceHealthSection,
    @StringRes val titleRes: Int,
    @StringRes val descriptionRes: Int,
    val icon: ImageVector
) {
    DEVICE_INFO(DeviceHealthSection.INFO, R.string.dh_device_info, R.string.dh_device_info_desc, Icons.Filled.PhoneAndroid),
    COLORS(DeviceHealthSection.DISPLAY, R.string.dh_colors, R.string.dh_colors_desc, Icons.Filled.Palette),
    GRADIENT(DeviceHealthSection.DISPLAY, R.string.dh_gradient, R.string.dh_gradient_desc, Icons.Filled.Gradient),
    TOUCH_GRID(DeviceHealthSection.TOUCH, R.string.dh_touch_grid, R.string.dh_touch_grid_desc, Icons.Filled.TouchApp),
    MULTI_TOUCH(DeviceHealthSection.TOUCH, R.string.dh_multi_touch, R.string.dh_multi_touch_desc, Icons.Filled.PanTool),
    SPEAKER(DeviceHealthSection.AUDIO, R.string.dh_speaker, R.string.dh_speaker_desc, Icons.AutoMirrored.Filled.VolumeUp),
    VIBRATION(DeviceHealthSection.AUDIO, R.string.dh_vibration, R.string.dh_vibration_desc, Icons.Filled.Vibration),
    FLASHLIGHT(DeviceHealthSection.HARDWARE, R.string.dh_flashlight, R.string.dh_flashlight_desc, Icons.Filled.FlashlightOn),
    BUTTONS(DeviceHealthSection.HARDWARE, R.string.dh_buttons, R.string.dh_buttons_desc, Icons.Filled.SmartButton),
    SENSORS(DeviceHealthSection.HARDWARE, R.string.dh_sensors, R.string.dh_sensors_desc, Icons.Filled.Sensors)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeviceHealthScreen(
    onBack: () -> Unit,
    listState: LazyListState = rememberLazyListState()
) {
    val context = LocalContext.current
    val isPremium by rememberIsPremium()
    var activeTest by rememberSaveable { mutableStateOf<DeviceHealthTest?>(null) }
    val openTest: (DeviceHealthTest) -> Unit = { test ->
        runWithPremium(context, R.string.premium_device_health_required) { activeTest = test }
    }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            ScreenTopBar(
                title = stringResource(R.string.device_health),
                onBack = onBack,
                scrollBehavior = scrollBehavior
            )
        }
    ) { paddingValues ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(16.dp)
        ) {
            DeviceHealthSection.entries.forEach { section ->
                val rows = DeviceHealthTest.entries
                    .filter { it.section == section }
                    .map { test -> @Composable { DeviceHealthTestRow(test, isPremium) { openTest(test) } } }
                cardSection(section.titleRes, *rows.toTypedArray())
            }
            item {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    activeTest?.let { test ->
        DeviceHealthTestHost(test = test, onClose = { activeTest = null })
    }
}

@Composable
private fun DeviceHealthTestRow(test: DeviceHealthTest, isPremium: Boolean, onOpen: () -> Unit) {
    NavigationRow(
        icon = test.icon,
        title = stringResource(test.titleRes),
        description = stringResource(test.descriptionRes),
        enabled = isPremium,
        onDisabledClick = onOpen,
        onClick = onOpen
    )
}
