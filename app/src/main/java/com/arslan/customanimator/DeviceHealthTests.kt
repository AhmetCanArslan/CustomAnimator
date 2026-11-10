package com.arslan.customanimator

import android.os.Build
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

private val TEST_COLORS = listOf(Color.Red, Color.Green, Color.Blue, Color.White, Color.Black, Color.Gray)

@Composable
fun DeviceHealthTestHost(test: DeviceHealthTest, onClose: () -> Unit) {
    when (test) {
        DeviceHealthTest.COLORS -> FullScreenTest(onClose) { ColorTest(onClose) }
        DeviceHealthTest.GRADIENT -> FullScreenTest(onClose) { GradientTest(onClose) }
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
