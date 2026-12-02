package com.arslan.customanimator.service

import android.content.ComponentName
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.os.Parcel
import android.os.RemoteException
import android.util.Log
import java.lang.reflect.Method

class AppMonitorUserService : IAppMonitorUserService.Stub() {

    private val lock = Object()

    private var dirty = true

    @Volatile
    private var watchThread: Thread? = null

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

    private val getTasksMethod: Method by lazy {
        taskManager.javaClass.methods.filter { it.name == "getTasks" }.maxBy { it.parameterTypes.size }
    }

    private val taskStackListener = object : Binder() {
        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            if (code < FIRST_CALL_TRANSACTION) return super.onTransact(code, data, reply, flags)
            synchronized(lock) {
                dirty = true
                lock.notifyAll()
            }
            return true
        }
    }

    private var registered = false

    override fun destroy() {
        watchThread?.interrupt()
        System.exit(0)
    }

    @Synchronized
    override fun setListener(listener: IForegroundAppListener?): Boolean {
        watchThread?.interrupt()
        watchThread = null
        if (listener == null) return true
        if (!registered) {
            registered = registerTaskStackListener()
            if (!registered) return false
        }
        val thread = Thread { watch(listener) }
        thread.isDaemon = true
        watchThread = thread
        synchronized(lock) { dirty = true }
        thread.start()
        return true
    }

    private fun registerTaskStackListener(): Boolean =
        try {
            val listenerClass = Class.forName(LISTENER_CLASS)
            val listener = Class.forName("$LISTENER_CLASS\$Stub")
                .getMethod("asInterface", IBinder::class.java)
                .invoke(null, taskStackListener)
            taskManager.javaClass.getMethod("registerTaskStackListener", listenerClass).invoke(taskManager, listener)
            true
        } catch (e: Throwable) {
            Log.e(TAG, "registerTaskStackListener failed", e)
            false
        }

    private fun watch(listener: IForegroundAppListener) {
        var last: String? = null
        try {
            while (watchThread === Thread.currentThread()) {
                awaitTaskChange()
                Thread.sleep(DEBOUNCE_MS)
                synchronized(lock) { dirty = false }
                val current = topPackage() ?: continue
                if (current == last) continue
                last = current
                listener.onForegroundApp(current)
            }
        } catch (_: InterruptedException) {
        } catch (e: RemoteException) {
            Log.d(TAG, "Listener is gone", e)
        }
    }

    private fun awaitTaskChange() {
        synchronized(lock) {
            while (!dirty) lock.wait()
            dirty = false
        }
    }

    private fun topPackage(): String? =
        try {
            val tasks = getTasksMethod.invoke(taskManager, *taskQueryArgs(getTasksMethod.parameterTypes)) as? List<*>
            tasks?.firstOrNull()?.let { fieldValue(it, "topActivity") as? ComponentName }?.packageName
        } catch (e: Throwable) {
            Log.e(TAG, "getTasks failed", e)
            null
        }

    private fun taskQueryArgs(types: Array<Class<*>>): Array<Any?> {
        var intIndex = 0
        var boolIndex = 0
        return Array(types.size) { i ->
            when (types[i]) {
                Int::class.javaPrimitiveType, Int::class.javaObjectType -> if (intIndex++ == 0) 1 else 0
                Boolean::class.javaPrimitiveType, Boolean::class.javaObjectType -> boolIndex++ == 0
                else -> null
            }
        }
    }

    private fun fieldValue(target: Any, name: String): Any? =
        generateSequence<Class<*>>(target.javaClass) { it.superclass }
            .firstNotNullOfOrNull { type -> runCatching { type.getDeclaredField(name) }.getOrNull() }
            ?.apply { isAccessible = true }
            ?.get(target)

    private companion object {
        const val TAG = "AppMonitorUserService"
        const val LISTENER_CLASS = "android.app.ITaskStackListener"
        const val DEBOUNCE_MS = 150L
    }
}
