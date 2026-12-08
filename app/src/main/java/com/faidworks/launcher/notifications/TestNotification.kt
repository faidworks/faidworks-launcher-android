package com.faidworks.launcher.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.faidworks.launcher.MainActivity
import com.faidworks.launcher.R

/** A notification from the launcher itself, so that the user can see a dot on its icon. */
object TestNotification {
    private const val CHANNEL = "test"
    private const val ID = 1

    /** The permission to ask for before [send], or null if there is nothing to ask. */
    fun missingPermission(context: Context): String? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            Manifest.permission.POST_NOTIFICATIONS
        } else {
            null
        }

    /** Returns false if the user has blocked notifications or dots from the launcher. */
    fun send(context: Context): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL, context.getString(R.string.test_channel), NotificationManager.IMPORTANCE_DEFAULT,
            ),
        )
        val channel = manager.getNotificationChannel(CHANNEL)
        if (!manager.areNotificationsEnabled() || !channel.canShowBadge() ||
            channel.importance == NotificationManager.IMPORTANCE_NONE
        ) {
            return false
        }
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(context.getString(R.string.test_title))
            .setContentText(context.getString(R.string.test_text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        manager.notify(ID, notification)
        return true
    }
}
