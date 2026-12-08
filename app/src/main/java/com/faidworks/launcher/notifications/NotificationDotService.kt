package com.faidworks.launcher.notifications

import android.app.Notification
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.UserManager
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.faidworks.launcher.apps.AppEntry
import com.faidworks.launcher.apps.packageKey

/**
 * Knows which apps have notifications. It only keeps the app that each one belongs to, in memory,
 * and never looks at the content.
 */
class NotificationDotService : NotificationListenerService() {
    /** Maps the key of each notification that counts to the key of its app's package. */
    private val notifications = HashMap<String, String>()

    override fun onListenerConnected() {
        notifications.clear()
        activeNotifications.orEmpty().forEach(::track)
        publish(currentRanking)
    }

    override fun onListenerDisconnected() {
        notifications.clear()
        packages = emptySet()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification, rankingMap: RankingMap) {
        track(sbn)
        publish(rankingMap)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification, rankingMap: RankingMap) {
        notifications -= sbn.key
        publish(rankingMap)
    }

    // Also called when the user turns off dots for an app in the system settings.
    override fun onNotificationRankingUpdate(rankingMap: RankingMap) = publish(rankingMap)

    private fun track(sbn: StatusBarNotification) {
        // Something like music that is playing is not news. A summary only repeats its group.
        val ignored = Notification.FLAG_ONGOING_EVENT or Notification.FLAG_GROUP_SUMMARY
        if (sbn.notification.flags and ignored != 0) {
            notifications -= sbn.key
        } else {
            val user = getSystemService(UserManager::class.java).getSerialNumberForUser(sbn.user)
            notifications[sbn.key] = packageKey(sbn.packageName, user)
        }
    }

    private fun publish(rankingMap: RankingMap?) {
        val ranking = Ranking()
        packages = notifications
            .filterKeys { rankingMap?.getRanking(it, ranking) == true && ranking.canShowBadge() }
            .values.toSet()
    }

    companion object {
        private var packages by mutableStateOf(emptySet<String>())

        /** Reads Compose state, so the caller is updated when this changes. */
        fun hasDot(app: AppEntry?): Boolean = app != null && app.packageKey in packages

        private fun component(context: Context) =
            ComponentName(context, NotificationDotService::class.java)

        fun isAllowed(context: Context): Boolean =
            context.getSystemService(NotificationManager::class.java)
                .isNotificationListenerAccessGranted(component(context))

        /** Opens the system page where the user allows or stops this. False if there is none. */
        fun openAccessSettings(context: Context): Boolean {
            val details = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
                    Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                    component(context).flattenToString(),
                )
            } else {
                null
            }
            val list = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            return listOfNotNull(details, list).any {
                try {
                    context.startActivity(it)
                    true
                } catch (_: ActivityNotFoundException) {
                    false
                }
            }
        }
    }
}
