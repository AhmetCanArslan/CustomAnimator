package com.arslan.customanimator

import android.os.Build
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlin.math.ceil
import kotlin.math.max

private val TEST_COLORS = listOf(Color.Red, Color.Green, Color.Blue, Color.White, Color.Black, Color.Gray)
private val TOUCH_CELL_SIZE = 48.dp

@Composable
fun DeviceHealthTestHost(test: DeviceHealthTest, onClose: () -> Unit) {
    when (test) {
        DeviceHealthTest.COLORS -> FullScreenTest(onClose) { ColorTest(onClose) }
        DeviceHealthTest.GRADIENT -> FullScreenTest(onClose) { GradientTest(onClose) }
        DeviceHealthTest.TOUCH_GRID -> FullScreenTest(onClose) { TouchGridTest(onClose) }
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
