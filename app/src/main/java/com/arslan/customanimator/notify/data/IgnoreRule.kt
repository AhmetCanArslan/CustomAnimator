package com.arslan.customanimator.notify.data

import android.os.Parcelable
import androidx.annotation.Keep
import com.google.gson.annotations.SerializedName
import kotlinx.parcelize.Parcelize
import java.util.UUID

enum class IgnoreType { APP, TITLE, BODY, TITLE_AND_BODY }

@Keep
@Parcelize
data class IgnoreRule(
    @SerializedName("id")
    val id: String = UUID.randomUUID().toString(),

    @SerializedName("type")
    val type: IgnoreType,

    @SerializedName("packageName")
    val packageName: String,

    @SerializedName("appName")
    val appName: String? = null,

    @SerializedName("matchValue")
    val matchValue: String? = null,

    @SerializedName("isRegex")
    val isRegex: Boolean = false,

    @SerializedName("matchValue2")
    val matchValue2: String? = null,

    @SerializedName("isRegex2")
    val isRegex2: Boolean = false,

    @SerializedName("blocksNotification")
    val blocksNotification: Boolean = false
) : Parcelable

val IgnoreRule.titlePattern: String
    get() = if (type == IgnoreType.TITLE || type == IgnoreType.TITLE_AND_BODY) matchValue.orEmpty() else ""

val IgnoreRule.titleIsRegex: Boolean
    get() = titlePattern.isNotEmpty() && isRegex

val IgnoreRule.bodyPattern: String
    get() = when (type) {
        IgnoreType.BODY -> matchValue.orEmpty()
        IgnoreType.TITLE_AND_BODY -> matchValue2.orEmpty()
        else -> ""
    }

val IgnoreRule.bodyIsRegex: Boolean
    get() = if (type == IgnoreType.BODY) isRegex else type == IgnoreType.TITLE_AND_BODY && isRegex2

fun IgnoreRule.withPatterns(title: String, titleRegex: Boolean, body: String, bodyRegex: Boolean): IgnoreRule {
    val titleValue = title.trim()
    val bodyValue = body.trim()
    return when {
        titleValue.isNotEmpty() && bodyValue.isNotEmpty() -> copy(
            type = IgnoreType.TITLE_AND_BODY,
            matchValue = titleValue,
            isRegex = titleRegex,
            matchValue2 = bodyValue,
            isRegex2 = bodyRegex
        )
        titleValue.isNotEmpty() -> copy(
            type = IgnoreType.TITLE,
            matchValue = titleValue,
            isRegex = titleRegex,
            matchValue2 = null,
            isRegex2 = false
        )
        bodyValue.isNotEmpty() -> copy(
            type = IgnoreType.BODY,
            matchValue = bodyValue,
            isRegex = bodyRegex,
            matchValue2 = null,
            isRegex2 = false
        )
        else -> copy(type = IgnoreType.APP, matchValue = null, isRegex = false, matchValue2 = null, isRegex2 = false)
    }
}

private val DIGIT_RUN = Regex("\\d+")
private val REGEX_META = Regex("[\\\\^$.|?*+()\\[\\]{}]")

fun literalToNumberRegex(text: String): String =
    text.trim().split(DIGIT_RUN).joinToString("\\d+") { part -> REGEX_META.replace(part) { "\\" + it.value } }
