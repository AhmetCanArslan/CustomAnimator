package com.arslan.customanimator.ui.components

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleStartEffect

@Composable
fun BroadcastEffect(vararg actions: String, key: Any? = null, onReceive: (Intent) -> Unit) {
    val context = LocalContext.current
    val currentOnReceive by rememberUpdatedState(onReceive)
    LifecycleStartEffect(context, key, *actions) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = currentOnReceive(intent)
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter().apply { actions.forEach(::addAction) },
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        onStopOrDispose { context.unregisterReceiver(receiver) }
    }
}
