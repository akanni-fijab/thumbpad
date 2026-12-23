package com.example.util

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.TextUtils
import androidx.core.content.ContextCompat
import com.example.injector.TouchInjectorClient
import com.example.service.TouchpadAccessibilityService

data class PermissionStatus(
    val hasOverlayPermission: Boolean = false,
    val hasAccessibilityPermission: Boolean = false,
    val hasNotificationPermission: Boolean = true,
    val hasShizukuPermission: Boolean = false,
    val hasShizukuBinder: Boolean = false,
) {
    /** Either touch backend satisfies the touch-input requirement. */
    val hasTouchInput: Boolean
        get() = hasAccessibilityPermission || hasShizukuPermission

    val canStartOverlay: Boolean
        get() = hasOverlayPermission && hasTouchInput
}

object PermissionHelper {

    fun canDrawOverlays(context: Context): Boolean {
        return Settings.canDrawOverlays(context)
    }

    fun isAccessibilityServiceEnabled(context: Context): Boolean {
        if (TouchpadAccessibilityService.isServiceConnected.value) {
            return true
        }
        val expectedComponent = ComponentName(context, TouchpadAccessibilityService::class.java)
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        ) ?: return false

        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabledServices)
        while (splitter.hasNext()) {
            val componentStr = splitter.next()
            val enabledComponent = ComponentName.unflattenFromString(componentStr)
            if (enabledComponent == expectedComponent) {
                return true
            }
        }
        return false
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun snapshot(context: Context): PermissionStatus {
        return PermissionStatus(
            hasOverlayPermission = canDrawOverlays(context),
            hasAccessibilityPermission = isAccessibilityServiceEnabled(context),
            hasNotificationPermission = hasNotificationPermission(context),
            hasShizukuPermission = TouchInjectorClient.hasPermission(),
            hasShizukuBinder = TouchInjectorClient.isBinderAlive(),
        )
    }

    /**
     * True when the overlay may start right now: permissions are in place
     * and at least one touch backend is live (Shizuku authorized, or the
     * accessibility service process connected).
     */
    fun canStartNow(status: PermissionStatus): Boolean {
        return status.canStartOverlay &&
            (status.hasShizukuPermission || TouchpadAccessibilityService.isServiceConnected.value)
    }

    fun overlaySettingsIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun accessibilitySettingsIntent(): Intent {
        return Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
