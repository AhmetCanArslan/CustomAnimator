package com.arslan.customanimator

import android.hardware.Sensor
import android.media.AudioTrack
import android.os.Build
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.arslan.customanimator.ui.components.ConnectedChoiceGroup
import com.arslan.customanimator.ui.theme.AppShapes
import com.arslan.customanimator.utils.DeviceHealthManager
import com.arslan.customanimator.utils.SpeakerChannel
import com.arslan.customanimator.utils.TorchToggle
import com.arslan.customanimator.utils.VibrationKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.ceil
import kotlin.math.max

private val TEST_COLORS = listOf(Color.Red, Color.Green, Color.Blue, Color.White, Color.Black, Color.Gray)
private val TOUCH_COLORS = listOf(Color(0xFF4285F4), Color(0xFFEA4335), Color(0xFFFBBC05), Color(0xFF34A853), Color(0xFFAB47BC))
private val TOUCH_CELL_SIZE = 48.dp
private val TOUCH_RADIUS = 44.dp

@Composable
fun DeviceHealthTestHost(test: DeviceHealthTest, onClose: () -> Unit) {
    when (test) {
        DeviceHealthTest.DEVICE_INFO -> TestDialog(test, onClose) { DeviceInfoTest() }
        DeviceHealthTest.COLORS -> FullScreenTest(onClose) { ColorTest(onClose) }
        DeviceHealthTest.GRADIENT -> FullScreenTest(onClose) { GradientTest(onClose) }
        DeviceHealthTest.TOUCH_GRID -> FullScreenTest(onClose) { TouchGridTest(onClose) }
        DeviceHealthTest.MULTI_TOUCH -> FullScreenTest(onClose) { MultiTouchTest() }
        DeviceHealthTest.SPEAKER -> TestDialog(test, onClose) { SpeakerTest() }
        DeviceHealthTest.VIBRATION -> TestDialog(test, onClose) { VibrationTest() }
        DeviceHealthTest.FLASHLIGHT -> TestDialog(test, onClose) { FlashlightTest() }
        DeviceHealthTest.BUTTONS -> TestDialog(test, onClose) { ButtonTest() }
        DeviceHealthTest.SENSORS -> TestDialog(test, onClose) { SensorTest() }
    }
}

@Composable
private fun FullScreenTest(onClose: () -> Unit, content: @Composable () -> Unit) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        HideSystemBars()
        Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
            content()
        }
    }
}

@Composable
private fun HideSystemBars() {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = (view.parent as? DialogWindowProvider)?.window
        if (window != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                window.attributes = window.attributes.apply {
                    layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
            WindowCompat.getInsetsController(window, view).apply {
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose { }
    }
}

@Composable
private fun TestDialog(test: DeviceHealthTest, onClose: () -> Unit, content: @Composable () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(test.titleRes)) },
        text = { content() },
        confirmButton = {
            TextButton(onClick = onClose, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(R.string.close))
            }
        }
    )
}

@Composable
private fun ColorTest(onClose: () -> Unit) {
    var index by remember { mutableIntStateOf(0) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(TEST_COLORS[index])
            .clickable {
                if (index == TEST_COLORS.lastIndex) onClose() else index++
            }
    )
}

@Composable
private fun GradientTest(onClose: () -> Unit) {
    val ends = listOf(Color.White, Color.Red, Color.Green, Color.Blue)
    Column(modifier = Modifier.fillMaxSize().clickable(onClick = onClose)) {
        ends.forEach { end ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(Brush.horizontalGradient(listOf(Color.Black, end)))
            )
        }
    }
}

@Composable
private fun TouchGridTest(onClose: () -> Unit) {
    val context = LocalContext.current
    val doneMessage = stringResource(R.string.dh_touch_grid_done)
    val cellPx = with(LocalDensity.current) { TOUCH_CELL_SIZE.toPx() }
    val touched = remember { mutableStateMapOf<Int, Boolean>() }
    val outline = MaterialTheme.colorScheme.outline
    val fill = MaterialTheme.colorScheme.primary
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val columns = ceil(constraints.maxWidth / cellPx).toInt()
        val rows = ceil(constraints.maxHeight / cellPx).toInt()
        val markCell: (Offset) -> Unit = { position ->
            val column = (position.x / cellPx).toInt().coerceIn(0, columns - 1)
            val row = (position.y / cellPx).toInt().coerceIn(0, rows - 1)
            if (touched.put(row * columns + column, true) == null && touched.size == columns * rows) {
                Toast.makeText(context, doneMessage, Toast.LENGTH_SHORT).show()
                onClose()
            }
        }
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(columns, rows) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent().changes.filter { it.pressed }.forEach { change ->
                                markSegment(change.previousPosition, change.position, cellPx / 2, markCell)
                                change.consume()
                            }
                        }
                    }
                }
        ) {
            for (cell in 0 until columns * rows) {
                val topLeft = Offset((cell % columns) * cellPx, (cell / columns) * cellPx)
                if (touched[cell] == true) drawRect(fill, topLeft, Size(cellPx, cellPx))
                drawRect(outline, topLeft, Size(cellPx, cellPx), style = Stroke(1f))
            }
        }
    }
}

private fun markSegment(from: Offset, to: Offset, step: Float, mark: (Offset) -> Unit) {
    val steps = max(1, ((to - from).getDistance() / step).toInt())
    for (i in 0..steps) {
        mark(from + (to - from) * (i / steps.toFloat()))
    }
}

@Composable
private fun MultiTouchTest() {
    val pointers = remember { mutableStateMapOf<PointerId, Offset>() }
    var most by remember { mutableIntStateOf(0) }
    val radius = with(LocalDensity.current) { TOUCH_RADIUS.toPx() }
    Box(modifier = Modifier.fillMaxSize()) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent().changes.forEach { change ->
                                if (change.pressed) pointers[change.id] = change.position else pointers.remove(change.id)
                                change.consume()
                            }
                            most = max(most, pointers.size)
                        }
                    }
                }
        ) {
            pointers.values.forEachIndexed { index, position ->
                val color = TOUCH_COLORS[index % TOUCH_COLORS.size]
                drawLine(color.copy(alpha = 0.4f), Offset(0f, position.y), Offset(size.width, position.y), 2f)
                drawLine(color.copy(alpha = 0.4f), Offset(position.x, 0f), Offset(position.x, size.height), 2f)
                drawCircle(color, radius, position)
            }
        }
        Text(
            text = stringResource(R.string.dh_multi_touch_count, pointers.size, most),
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            textAlign = TextAlign.Center,
            modifier = Modifier.align(Alignment.Center).padding(16.dp)
        )
    }
}

@Composable
private fun SpeakerTest() {
    val context = LocalContext.current
    var channel by remember { mutableStateOf(SpeakerChannel.BOTH) }
    var track by remember { mutableStateOf<AudioTrack?>(null) }
    DisposableEffect(Unit) {
        onDispose { DeviceHealthManager.stopTone(track) }
    }
    val play: (SpeakerChannel) -> Unit = { selected ->
        DeviceHealthManager.stopTone(track)
        track = DeviceHealthManager.startTone(selected)
        if (track == null) Toast.makeText(context, R.string.action_failed, Toast.LENGTH_SHORT).show()
    }
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(stringResource(R.string.dh_speaker_desc), style = MaterialTheme.typography.bodyMedium)
        ConnectedChoiceGroup(
            options = listOf(
                SpeakerChannel.LEFT to stringResource(R.string.dh_speaker_left),
                SpeakerChannel.BOTH to stringResource(R.string.dh_speaker_both),
                SpeakerChannel.RIGHT to stringResource(R.string.dh_speaker_right)
            ),
            selected = channel,
            onSelect = { selected ->
                channel = selected
                if (track != null) play(selected)
            }
        )
        Button(
            onClick = {
                if (track == null) {
                    play(channel)
                } else {
                    DeviceHealthManager.stopTone(track)
                    track = null
                }
            },
            modifier = Modifier.fillMaxWidth(),
            shapes = ButtonDefaults.shapes()
        ) {
            Text(stringResource(if (track == null) R.string.dh_play else R.string.dh_stop))
        }
    }
}

@Composable
private fun VibrationTest() {
    val context = LocalContext.current
    if (!DeviceHealthManager.hasVibrator(context)) {
        UnsupportedCard(stringResource(R.string.dh_no_vibrator))
        return
    }
    val kinds = listOf(
        VibrationKind.SHORT to R.string.dh_vibration_short,
        VibrationKind.LONG to R.string.dh_vibration_long,
        VibrationKind.PATTERN to R.string.dh_vibration_pattern
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.dh_vibration_desc), style = MaterialTheme.typography.bodyMedium)
        kinds.forEach { (kind, labelRes) ->
            FilledTonalButton(
                onClick = { DeviceHealthManager.vibrate(context, kind) },
                modifier = Modifier.fillMaxWidth(),
                shapes = ButtonDefaults.shapes()
            ) {
                Text(stringResource(labelRes))
            }
        }
    }
}

@Composable
private fun FlashlightTest() {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var hasFlash by remember { mutableStateOf<Boolean?>(null) }
    var isOn by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        hasFlash = withContext(Dispatchers.IO) { TorchToggle.hasFlash(context) }
    }
    DisposableEffect(Unit) {
        onDispose { if (isOn) TorchToggle.setEnabled(context.applicationContext, false) }
    }
    when (hasFlash) {
        null -> Unit
        false -> UnsupportedCard(stringResource(R.string.dh_no_flash))
        true -> Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(stringResource(R.string.dh_flashlight_desc), style = MaterialTheme.typography.bodyMedium)
            Button(
                onClick = {
                    val target = !isOn
                    coroutineScope.launch {
                        val success = withContext(Dispatchers.IO) { TorchToggle.setEnabled(context, target) }
                        if (success) isOn = target else Toast.makeText(context, R.string.action_failed, Toast.LENGTH_SHORT).show()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shapes = ButtonDefaults.shapes()
            ) {
                Text(stringResource(if (isOn) R.string.dh_turn_off else R.string.dh_turn_on))
            }
        }
    }
}

@Composable
private fun ButtonTest() {
    val focusRequester = remember { FocusRequester() }
    var volumeUp by remember { mutableIntStateOf(0) }
    var volumeDown by remember { mutableIntStateOf(0) }
    var lastKey by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                val code = event.key.nativeKeyCode
                if (code == KeyEvent.KEYCODE_BACK) return@onPreviewKeyEvent false
                if (event.type == KeyEventType.KeyDown) {
                    when (code) {
                        KeyEvent.KEYCODE_VOLUME_UP -> volumeUp++
                        KeyEvent.KEYCODE_VOLUME_DOWN -> volumeDown++
                    }
                    lastKey = KeyEvent.keyCodeToString(code).removePrefix("KEYCODE_")
                }
                true
            }
    ) {
        Text(stringResource(R.string.dh_buttons_hint), style = MaterialTheme.typography.bodyMedium)
        KeyCounter(R.string.dh_volume_up, volumeUp)
        KeyCounter(R.string.dh_volume_down, volumeDown)
        lastKey?.let {
            Text(
                text = stringResource(R.string.dh_last_key, it),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun KeyCounter(@StringRes labelRes: Int, presses: Int) {
    val color = if (presses > 0) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(color, AppShapes.card)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(stringResource(labelRes), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        Text(presses.toString(), style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun DeviceInfoTest() {
    val context = LocalContext.current
    var info by remember { mutableStateOf<List<Pair<Int, String>>>(emptyList()) }
    LaunchedEffect(Unit) {
        info = withContext(Dispatchers.IO) { DeviceHealthManager.deviceInfo(context) }
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.verticalScroll(rememberScrollState())
    ) {
        info.forEach { (labelRes, value) -> LabeledValue(stringResource(labelRes), value) }
    }
}

private val SENSOR_LABELS = mapOf(
    Sensor.TYPE_ACCELEROMETER to (R.string.dh_sensor_accelerometer to R.string.dh_unit_acceleration),
    Sensor.TYPE_GYROSCOPE to (R.string.dh_sensor_gyroscope to R.string.dh_unit_rotation),
    Sensor.TYPE_MAGNETIC_FIELD to (R.string.dh_sensor_magnetometer to R.string.dh_unit_magnetic),
    Sensor.TYPE_GRAVITY to (R.string.dh_sensor_gravity to R.string.dh_unit_acceleration),
    Sensor.TYPE_LIGHT to (R.string.dh_sensor_light to R.string.dh_unit_light),
    Sensor.TYPE_PROXIMITY to (R.string.dh_sensor_proximity to R.string.dh_unit_distance),
    Sensor.TYPE_PRESSURE to (R.string.dh_sensor_pressure to R.string.dh_unit_pressure)
)

@Composable
private fun SensorTest() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val available = remember { DeviceHealthManager.availableSensorTypes(context) }
    val readings = remember { mutableStateMapOf<Int, List<Float>>() }
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            DeviceHealthManager.sensorReadings(context).collect { readings[it.type] = it.values }
        }
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.verticalScroll(rememberScrollState())
    ) {
        DeviceHealthManager.sensorTypes.forEach { type ->
            SensorRow(type, type in available, readings[type])
        }
    }
}

@Composable
private fun SensorRow(type: Int, isAvailable: Boolean, values: List<Float>?) {
    val (labelRes, unitRes) = SENSOR_LABELS.getValue(type)
    val unit = stringResource(unitRes)
    val reading = when {
        !isAvailable -> stringResource(R.string.dh_sensor_missing)
        values == null -> stringResource(R.string.dh_sensor_waiting)
        else -> values.take(3).joinToString("  ") { "%.2f".format(it) } + " $unit"
    }
    LabeledValue(stringResource(labelRes), reading)
}

@Composable
private fun LabeledValue(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.titleSmall)
        Text(value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
