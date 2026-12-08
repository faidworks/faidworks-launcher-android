package com.faidworks.launcher.gestures

import android.annotation.SuppressLint
import android.content.Context
import android.util.Log

/**
 * Opens the notification shade or the quick settings. There is no public API for this, but these
 * methods have been open to apps with the EXPAND_STATUS_BAR permission since Android 4.2.
 */
object StatusBar {
    fun showNotifications(context: Context) = call(context, "expandNotificationsPanel")

    fun showQuickSettings(context: Context) = call(context, "expandSettingsPanel")

    /** Returns false if this device does not allow it. */
    @SuppressLint("WrongConstant")
    private fun call(context: Context, method: String): Boolean = try {
        val service = context.getSystemService("statusbar")
        service.javaClass.getMethod(method).invoke(service)
        true
    } catch (e: ReflectiveOperationException) {
        Log.w("StatusBar", "Cannot call $method", e)
        false
    }
}
