package com.arslan.customanimator.service

import android.os.Build
import android.os.IBinder
import android.util.Log

class TaskStackUserService : ITaskStackUserService.Stub() {

    private val taskManager: Any by lazy {
        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ->
                Class.forName("android.app.ActivityTaskManager").getMethod("getService").invoke(null)
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O ->
                Class.forName("android.app.ActivityManager").getMethod("getService").invoke(null)
            else ->
                Class.forName("android.app.ActivityManagerNative").getMethod("getDefault").invoke(null)
        } ?: error("task manager unavailable")
    }

    private val listenerClass: Class<*> by lazy { Class.forName(LISTENER_CLASS) }

    private val asListener by lazy {
        Class.forName("$LISTENER_CLASS\$Stub").getMethod("asInterface", IBinder::class.java)
    }

    override fun destroy() {
        System.exit(0)
    }

    override fun register(listener: IBinder): Boolean = invoke("registerTaskStackListener", listener)

    override fun unregister(listener: IBinder): Boolean = invoke("unregisterTaskStackListener", listener)

    private fun invoke(method: String, listener: IBinder): Boolean =
        try {
            taskManager.javaClass.getMethod(method, listenerClass)
                .invoke(taskManager, asListener.invoke(null, listener))
            true
        } catch (e: Throwable) {
            Log.e(TAG, "$method failed", e)
            false
        }

    private companion object {
        const val TAG = "TaskStackUserService"
        const val LISTENER_CLASS = "android.app.ITaskStackListener"
    }
}
