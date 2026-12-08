# Notification access

```text
Faidworks Launcher is a home screen app. It uses notification access (NotificationListenerService) only to show a dot on the icons of apps that have notifications.

This is optional and off by default. Before opening Android's settings, the app explains that the access would also allow reading notifications, and that it does not do so. The user then has to allow it there.

For each notification, the app only uses which app and profile it belongs to, its key, its flags (to skip ongoing ones and group summaries), and whether the user allows dots for it. It keeps the key and the app in memory. It does not read the title, text or other content, and does not store or send anything. The app has no internet permission.
```

Source code: [`NotificationDotService.kt`](../app/src/main/java/com/faidworks/launcher/notifications/NotificationDotService.kt)
