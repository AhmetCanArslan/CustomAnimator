package com.arslan.customanimator.utils

import android.os.Build

object MediaScanManager {

    private const val INTERNAL_VOLUME = "external_primary"
    private const val RESULT_PREFIX = "Result:"

    fun isSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

    fun scanInternalStorage(): Boolean {
        val result = ShizukuHelper.executeShellCommandWithOutput(
            arrayOf("content", "call", "--uri", "content://media", "--method", "scan_volume", "--arg", INTERNAL_VOLUME)
        )
        return result.isSuccess && result.output.contains(RESULT_PREFIX)
    }
}
