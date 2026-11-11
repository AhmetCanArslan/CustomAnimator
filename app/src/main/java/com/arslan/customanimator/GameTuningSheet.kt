package com.arslan.customanimator

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.arslan.customanimator.data.InstalledAppInfo
import com.arslan.customanimator.ui.components.ConnectedChoiceGroup
import com.arslan.customanimator.utils.GameTuningManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
internal fun GameTuningButton(onClick: () -> Unit) {
    IconButton(onClick = onClick, shapes = IconButtonDefaults.shapes()) {
        Icon(Icons.Filled.Tune, contentDescription = stringResource(R.string.game_tuning_title))
    }
}

@Composable
internal fun gameTuningSummary(tuning: GameTuningManager.Tuning): String = listOfNotNull(
    tuning.scale?.let { stringResource(R.string.game_tuning_scale_summary, scalePercent(it)) },
    tuning.fps?.let { stringResource(R.string.game_tuning_fps_summary, it) }
).joinToString(" · ")

@Composable
internal fun GameTuningSheet(
    app: InstalledAppInfo,
    tuning: GameTuningManager.Tuning,
    enabled: Boolean,
    onTuningChange: (GameTuningManager.Tuning) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val isGame by produceState<Boolean?>(initialValue = null, app.packageName) {
        value = withContext(Dispatchers.IO) { GameTuningManager.isGame(context, app.packageName) }
    }
    val off = stringResource(R.string.game_tuning_off)
    PickerSheet(
        title = app.label,
        subtitle = stringResource(R.string.game_tuning_subtitle),
        onDismiss = onDismiss
    ) {
        if (isGame == false) {
            item(key = "not_game") { UnsupportedCard(stringResource(R.string.game_tuning_not_game)) }
        }
        item(key = "scale") {
            TuningChoice(
                title = stringResource(R.string.game_tuning_resolution),
                options = listOf<Pair<String?, String>>(null to off).plus(
                    GameTuningManager.scaleOptions.map { it to stringResource(R.string.game_tuning_percent, scalePercent(it)) }
                ),
                selected = tuning.scale,
                enabled = enabled && isGame == true,
                onSelect = { onTuningChange(tuning.copy(scale = it)) }
            )
        }
        item(key = "fps") {
            TuningChoice(
                title = stringResource(R.string.game_tuning_fps),
                options = listOf<Pair<String?, String>>(null to off).plus(GameTuningManager.fpsOptions.map { it to it }),
                selected = tuning.fps,
                enabled = enabled && isGame == true,
                onSelect = { onTuningChange(tuning.copy(fps = it)) }
            )
        }
    }
}

@Composable
private fun TuningChoice(
    title: String,
    options: List<Pair<String?, String>>,
    selected: String?,
    enabled: Boolean,
    onSelect: (String?) -> Unit
) {
    Spacer(modifier = Modifier.height(8.dp))
    LabelSectionTitle(title)
    Spacer(modifier = Modifier.height(8.dp))
    ConnectedChoiceGroup(options = options, selected = selected, onSelect = onSelect, enabled = enabled)
}

private fun scalePercent(scale: String): Int = (scale.toFloat() * 100).roundToInt()
