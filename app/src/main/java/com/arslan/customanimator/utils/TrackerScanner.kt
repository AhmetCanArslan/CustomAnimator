package com.arslan.customanimator.utils

import android.content.Context
import androidx.annotation.StringRes
import com.arslan.customanimator.R
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipFile

enum class TrackerCategory(@StringRes val labelRes: Int) {
    ADVERTISING(R.string.tracker_category_advertising),
    ANALYTICS(R.string.tracker_category_analytics),
    ATTRIBUTION(R.string.tracker_category_attribution),
    CRASH_REPORTING(R.string.tracker_category_crash_reporting),
    SESSION_RECORDING(R.string.tracker_category_session_recording),
    SOCIAL(R.string.tracker_category_social),
    LOCATION(R.string.tracker_category_location)
}

data class Tracker(val name: String, val category: TrackerCategory, val packages: List<String>) {
    val descriptorPrefixes: List<String> = packages.map { "L" + it.replace('.', '/') }
}

object TrackerScanner {

    private const val DEX_HEADER_SIZE = 0x70
    private const val STRING_IDS_OFFSET = 0x3C
    private const val TYPE_IDS_SIZE = 0x40
    private const val TYPE_IDS_OFFSET = 0x44
    private const val ULEB_CONTINUATION = 0x80
    private val DEX_ENTRY = Regex("""classes\d*\.dex""")
    private val cache = ConcurrentHashMap<String, Pair<String, List<Tracker>>>()

    val trackers: List<Tracker> = listOf(
        Tracker("Google AdMob", TrackerCategory.ADVERTISING, listOf("com.google.android.gms.ads.MobileAds", "com.google.android.gms.ads.AdView")),
        Tracker("Meta Audience Network", TrackerCategory.ADVERTISING, listOf("com.facebook.ads.")),
        Tracker("AppLovin", TrackerCategory.ADVERTISING, listOf("com.applovin.")),
        Tracker("Unity Ads", TrackerCategory.ADVERTISING, listOf("com.unity3d.ads.", "com.unity3d.services.")),
        Tracker("ironSource", TrackerCategory.ADVERTISING, listOf("com.ironsource.")),
        Tracker("Liftoff Vungle", TrackerCategory.ADVERTISING, listOf("com.vungle.")),
        Tracker("Chartboost", TrackerCategory.ADVERTISING, listOf("com.chartboost.")),
        Tracker("InMobi", TrackerCategory.ADVERTISING, listOf("com.inmobi.")),
        Tracker("Mintegral", TrackerCategory.ADVERTISING, listOf("com.mbridge.msdk.")),
        Tracker("Pangle", TrackerCategory.ADVERTISING, listOf("com.bytedance.sdk.openadsdk.")),
        Tracker("Yandex Ads", TrackerCategory.ADVERTISING, listOf("com.yandex.mobile.ads.")),
        Tracker("Huawei Ads", TrackerCategory.ADVERTISING, listOf("com.huawei.hms.ads.")),
        Tracker("Digital Turbine", TrackerCategory.ADVERTISING, listOf("com.fyber.")),
        Tracker("MoPub", TrackerCategory.ADVERTISING, listOf("com.mopub.")),
        Tracker("Amazon Ads", TrackerCategory.ADVERTISING, listOf("com.amazon.device.ads.")),
        Tracker("Google Firebase Analytics", TrackerCategory.ANALYTICS, listOf("com.google.firebase.analytics.")),
        Tracker("Google Analytics", TrackerCategory.ANALYTICS, listOf("com.google.android.gms.analytics.")),
        Tracker("Google Tag Manager", TrackerCategory.ANALYTICS, listOf("com.google.android.gms.tagmanager.", "com.google.tagmanager.")),
        Tracker("Meta Analytics", TrackerCategory.ANALYTICS, listOf("com.facebook.appevents.")),
        Tracker("Amplitude", TrackerCategory.ANALYTICS, listOf("com.amplitude.")),
        Tracker("Mixpanel", TrackerCategory.ANALYTICS, listOf("com.mixpanel.")),
        Tracker("Segment", TrackerCategory.ANALYTICS, listOf("com.segment.analytics.")),
        Tracker("Flurry", TrackerCategory.ANALYTICS, listOf("com.flurry.")),
        Tracker("AppMetrica", TrackerCategory.ANALYTICS, listOf("com.yandex.metrica.", "io.appmetrica.")),
        Tracker("Microsoft App Center Analytics", TrackerCategory.ANALYTICS, listOf("com.microsoft.appcenter.analytics.")),
        Tracker("Huawei Analytics", TrackerCategory.ANALYTICS, listOf("com.huawei.hms.analytics.")),
        Tracker("CleverTap", TrackerCategory.ANALYTICS, listOf("com.clevertap.")),
        Tracker("Braze", TrackerCategory.ANALYTICS, listOf("com.braze.", "com.appboy.")),
        Tracker("OneSignal", TrackerCategory.ANALYTICS, listOf("com.onesignal.")),
        Tracker("AppsFlyer", TrackerCategory.ATTRIBUTION, listOf("com.appsflyer.")),
        Tracker("Adjust", TrackerCategory.ATTRIBUTION, listOf("com.adjust.sdk.")),
        Tracker("Branch", TrackerCategory.ATTRIBUTION, listOf("io.branch.")),
        Tracker("Kochava", TrackerCategory.ATTRIBUTION, listOf("com.kochava.")),
        Tracker("Singular", TrackerCategory.ATTRIBUTION, listOf("com.singular.sdk.")),
        Tracker("Tenjin", TrackerCategory.ATTRIBUTION, listOf("com.tenjin.")),
        Tracker("Google Firebase Crashlytics", TrackerCategory.CRASH_REPORTING, listOf("com.google.firebase.crashlytics.", "com.crashlytics.")),
        Tracker("Sentry", TrackerCategory.CRASH_REPORTING, listOf("io.sentry.")),
        Tracker("Bugsnag", TrackerCategory.CRASH_REPORTING, listOf("com.bugsnag.")),
        Tracker("Instabug", TrackerCategory.CRASH_REPORTING, listOf("com.instabug.")),
        Tracker("Microsoft App Center Crashes", TrackerCategory.CRASH_REPORTING, listOf("com.microsoft.appcenter.crashes.")),
        Tracker("New Relic", TrackerCategory.CRASH_REPORTING, listOf("com.newrelic.agent.")),
        Tracker("Microsoft Clarity", TrackerCategory.SESSION_RECORDING, listOf("com.microsoft.clarity.")),
        Tracker("Smartlook", TrackerCategory.SESSION_RECORDING, listOf("com.smartlook.")),
        Tracker("UXCam", TrackerCategory.SESSION_RECORDING, listOf("com.uxcam.")),
        Tracker("FullStory", TrackerCategory.SESSION_RECORDING, listOf("com.fullstory.")),
        Tracker("LogRocket", TrackerCategory.SESSION_RECORDING, listOf("com.logrocket.")),
        Tracker("Hotjar", TrackerCategory.SESSION_RECORDING, listOf("com.hotjar.")),
        Tracker("Meta Login", TrackerCategory.SOCIAL, listOf("com.facebook.login.")),
        Tracker("Meta Share", TrackerCategory.SOCIAL, listOf("com.facebook.share.")),
        Tracker("Twitter Kit", TrackerCategory.SOCIAL, listOf("com.twitter.sdk.")),
        Tracker("Foursquare Pilgrim", TrackerCategory.LOCATION, listOf("com.foursquare.pilgrim.")),
        Tracker("Radar", TrackerCategory.LOCATION, listOf("io.radar.sdk."))
    )

    fun scan(context: Context, packageName: String): List<Tracker>? {
        return try {
            val apks = InstalledAppsProvider.sourceApks(context, packageName)
            val stamp = apks.joinToString { "${it.path}:${it.lastModified()}" }
            cache[packageName]?.takeIf { it.first == stamp }?.let { return it.second }
            val found = scanApks(apks)
            cache[packageName] = stamp to found
            found
        } catch (e: Exception) {
            null
        }
    }

    fun scanApks(apks: List<File>): List<Tracker> {
        val found = linkedSetOf<Tracker>()
        apks.forEach { apk ->
            ZipFile(apk).use { zip ->
                zip.entries().asSequence().filter { DEX_ENTRY.matches(it.name) }.forEach { entry ->
                    val dex = zip.getInputStream(entry).use { it.readBytes() }
                    found += match(typeDescriptors(dex))
                }
            }
        }
        return trackers.filter { it in found }
    }

    fun match(descriptors: List<String>): List<Tracker> {
        val sorted = descriptors.sorted()
        return trackers.filter { tracker -> tracker.descriptorPrefixes.any { sorted.hasPrefix(it) } }
    }

    fun typeDescriptors(dex: ByteArray): List<String> {
        if (dex.size < DEX_HEADER_SIZE) return emptyList()
        val buffer = dex.littleEndian()
        val stringIds = buffer.getInt(STRING_IDS_OFFSET)
        val typeIds = buffer.getInt(TYPE_IDS_OFFSET)
        return (0 until buffer.getInt(TYPE_IDS_SIZE)).map { index ->
            val stringIndex = buffer.getInt(typeIds + index * Int.SIZE_BYTES)
            var start = buffer.getInt(stringIds + stringIndex * Int.SIZE_BYTES)
            while (dex[start].toInt() and ULEB_CONTINUATION != 0) start++
            start++
            var end = start
            while (dex[end].toInt() != 0) end++
            String(dex, start, end - start, Charsets.UTF_8)
        }
    }

    private fun List<String>.hasPrefix(prefix: String): Boolean {
        val index = binarySearch(prefix).let { if (it < 0) -it - 1 else it }
        return index < size && this[index].startsWith(prefix)
    }
}
