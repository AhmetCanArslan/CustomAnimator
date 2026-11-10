package com.arslan.customanimator.utils

import android.content.Context
import android.os.Build
import androidx.annotation.StringRes
import androidx.core.content.edit
import com.arslan.customanimator.R
import org.json.JSONObject

enum class StandbyBucket(
    val shellName: String,
    val value: Int,
    @StringRes val labelRes: Int,
    @StringRes val descriptionRes: Int,
    val minSdk: Int
) {
    ACTIVE("active", 10, R.string.standby_bucket_active, R.string.standby_bucket_active_desc, Build.VERSION_CODES.P),
    WORKING_SET("working_set", 20, R.string.standby_bucket_working_set, R.string.standby_bucket_working_set_desc, Build.VERSION_CODES.P),
    FREQUENT("frequent", 30, R.string.standby_bucket_frequent, R.string.standby_bucket_frequent_desc, Build.VERSION_CODES.P),
    RARE("rare", 40, R.string.standby_bucket_rare, R.string.standby_bucket_rare_desc, Build.VERSION_CODES.P),
    RESTRICTED("restricted", 45, R.string.standby_bucket_restricted, R.string.standby_bucket_restricted_desc, Build.VERSION_CODES.R);

    companion object {
        val available: List<StandbyBucket> get() = entries.filter { Build.VERSION.SDK_INT >= it.minSdk }

        fun fromShellName(name: String): StandbyBucket? = entries.firstOrNull { it.shellName == name }

        fun fromValue(value: Int): StandbyBucket? = entries.firstOrNull { it.value == value }
    }
}

class StandbyBucketManager(context: Context) {

    private val sharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getOverrides(): Map<String, StandbyBucket> {
        return try {
            val json = JSONObject(sharedPreferences.getString(KEY_OVERRIDES, "{}") ?: "{}")
            json.keys().asSequence()
                .mapNotNull { packageName -> StandbyBucket.fromShellName(json.optString(packageName))?.let { packageName to it } }
                .toMap()
        } catch (e: Exception) {
            emptyMap()
        }
    }

    fun setOverride(packageName: String, bucket: StandbyBucket?) {
        val current = getOverrides().toMutableMap()
        if (bucket == null) current.remove(packageName) else current[packageName] = bucket
        val json = JSONObject()
        current.forEach { (name, value) -> json.put(name, value.shellName) }
        sharedPreferences.edit { putString(KEY_OVERRIDES, json.toString()) }
    }

    companion object {
        private const val PREFS_NAME = "standby_buckets"
        private const val KEY_OVERRIDES = "overrides"
        private val BUCKET_LINE_REGEX = Regex("""^\s*(\S+): (\d+)\s*$""")

        val isSupported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P

        fun currentBuckets(): Map<String, Int> {
            val result = ShizukuHelper.executeShellCommandWithOutput(arrayOf("am", "get-standby-bucket"))
            if (!result.isSuccess) return emptyMap()
            return parseBuckets(result.output)
        }

        fun parseBuckets(output: String): Map<String, Int> =
            output.lineSequence()
                .mapNotNull { BUCKET_LINE_REGEX.find(it) }
                .associate { it.groupValues[1] to it.groupValues[2].toInt() }

        fun apply(packageName: String, bucket: StandbyBucket): Boolean =
            ShizukuHelper.executeShellCommand(arrayOf("am", "set-standby-bucket", packageName, bucket.shellName))
    }
}
