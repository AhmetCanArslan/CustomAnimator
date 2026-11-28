package com.arslan.customanimator.utils

import android.os.Binder
import android.os.DeadObjectException
import android.os.ParcelFileDescriptor
import moe.shizuku.server.IRemoteProcess
import moe.shizuku.server.IShizukuService
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import rikka.shizuku.Shizuku
import java.lang.reflect.Proxy
import java.util.concurrent.atomic.AtomicReference

@RunWith(RobolectricTestRunner::class)
class ShizukuHelperDeathTest {

    private val uncaught = AtomicReference<Throwable?>()
    private val originalHandler = Thread.getDefaultUncaughtExceptionHandler()

    @Before
    fun installFakeShizuku() {
        Thread.setDefaultUncaughtExceptionHandler { _, error -> uncaught.set(error) }
        setShizukuField("binder", Binder())
        setShizukuField("service", shizukuService())
        setShizukuField("permissionGranted", true)
    }

    @After
    fun removeFakeShizuku() {
        Thread.setDefaultUncaughtExceptionHandler(originalHandler)
        setShizukuField("binder", null)
        setShizukuField("service", null)
        setShizukuField("permissionGranted", false)
    }

    @Test
    fun commandFailsWithoutCrashingWhenShizukuDiesBeforeStderrIsOpened() {
        val result = ShizukuHelper.executeShellCommandWithOutput(arrayOf("true"))

        assertNull(uncaught.get())
        assertFalse(result.isSuccess)
    }

    private fun shizukuService(): IShizukuService = proxy { name ->
        if (name == "newProcess") remoteProcess() else null
    }

    private fun remoteProcess(): IRemoteProcess = proxy { name ->
        when (name) {
            "asBinder" -> Binder()
            "getErrorStream" -> throw DeadObjectException()
            "getInputStream", "getOutputStream" -> ParcelFileDescriptor.createPipe()
                .let { (read, write) ->
                    if (name == "getInputStream") read.also { write.close() } else write.also { read.close() }
                }
            "waitFor" -> 0
            else -> null
        }
    }

    private inline fun <reified T> proxy(crossinline answer: (String) -> Any?): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, _ ->
            answer(method.name)
        } as T

    private fun setShizukuField(name: String, value: Any?) {
        Shizuku::class.java.getDeclaredField(name).apply { isAccessible = true }.set(null, value)
    }
}
