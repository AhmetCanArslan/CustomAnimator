package com.arslan.customanimator.utils

import android.content.Context
import android.content.pm.PackageManager
import androidx.annotation.StringRes
import com.arslan.customanimator.R

enum class PermissionGroup(@StringRes val labelRes: Int, val permissions: Set<String>) {
    LOCATION(
        R.string.permission_group_location,
        platform("ACCESS_FINE_LOCATION", "ACCESS_COARSE_LOCATION", "ACCESS_BACKGROUND_LOCATION")
    ),
    CAMERA(R.string.app_op_camera, platform("CAMERA")),
    MICROPHONE(R.string.app_op_microphone, platform("RECORD_AUDIO")),
    CONTACTS(R.string.permission_group_contacts, platform("READ_CONTACTS", "WRITE_CONTACTS", "GET_ACCOUNTS")),
    PHONE(
        R.string.permission_group_phone,
        platform(
            "READ_PHONE_STATE", "READ_PHONE_NUMBERS", "CALL_PHONE", "ANSWER_PHONE_CALLS",
            "ADD_VOICEMAIL", "USE_SIP", "ACCEPT_HANDOVER"
        )
    ),
    CALL_LOG(R.string.permission_group_call_log, platform("READ_CALL_LOG", "WRITE_CALL_LOG", "PROCESS_OUTGOING_CALLS")),
    SMS(R.string.permission_group_sms, platform("SEND_SMS", "RECEIVE_SMS", "READ_SMS", "RECEIVE_MMS", "RECEIVE_WAP_PUSH")),
    CALENDAR(R.string.permission_group_calendar, platform("READ_CALENDAR", "WRITE_CALENDAR")),
    STORAGE(
        R.string.permission_group_storage,
        platform(
            "READ_EXTERNAL_STORAGE", "WRITE_EXTERNAL_STORAGE", "READ_MEDIA_IMAGES", "READ_MEDIA_VIDEO",
            "READ_MEDIA_AUDIO", "READ_MEDIA_VISUAL_USER_SELECTED", "ACCESS_MEDIA_LOCATION"
        )
    ),
    NEARBY_DEVICES(
        R.string.permission_group_nearby_devices,
        platform("BLUETOOTH_SCAN", "BLUETOOTH_CONNECT", "BLUETOOTH_ADVERTISE", "NEARBY_WIFI_DEVICES", "UWB_RANGING")
    ),
    BODY_SENSORS(R.string.permission_group_body_sensors, platform("BODY_SENSORS", "BODY_SENSORS_BACKGROUND")),
    PHYSICAL_ACTIVITY(R.string.permission_group_physical_activity, platform("ACTIVITY_RECOGNITION")),
    NOTIFICATIONS(R.string.permission_group_notifications, platform("POST_NOTIFICATIONS"))
}

private fun platform(vararg names: String): Set<String> = names.map { "android.permission.$it" }.toSet()

data class PermissionHolder(val packageName: String, val permissions: List<String>)

object PermissionReportManager {

    fun report(context: Context, packages: List<String>): Map<PermissionGroup, List<PermissionHolder>> =
        groupByPermission(packages.associateWith { DangerousPermissionsHelper.getGrantedDangerousPermissions(context, it) })

    fun groupByPermission(granted: Map<String, List<String>>): Map<PermissionGroup, List<PermissionHolder>> =
        PermissionGroup.entries.associateWith { group ->
            granted.mapNotNull { (packageName, permissions) ->
                permissions.filter { it in group.permissions }
                    .takeIf { it.isNotEmpty() }
                    ?.let { PermissionHolder(packageName, it) }
            }
        }.filterValues { it.isNotEmpty() }

    fun revoke(holder: PermissionHolder): Boolean =
        holder.permissions.map { DeveloperOptionsManager.revokePermission(holder.packageName, it) }.all { it }

    fun label(context: Context, permission: String): String = try {
        val packageManager = context.packageManager
        packageManager.getPermissionInfo(permission, 0).loadLabel(packageManager).toString()
    } catch (e: PackageManager.NameNotFoundException) {
        permission.substringAfterLast('.')
    }
}
