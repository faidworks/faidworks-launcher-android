# Accessibility service declaration

Faidworks Launcher is **not** an accessibility tool, and does not set `isAccessibilityTool`. Google names launchers as an example of apps that are not.

## Answers

- **Why does the app use the AccessibilityService API?** App functionality
- **Does it collect or share personal or sensitive data through it?** No

## Explanation

```text
Faidworks Launcher is a home screen app. The user can choose a home screen gesture, such as a double tap, that locks the screen. The app uses the AccessibilityService API only for this: when the user makes that gesture, it calls performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN).

The alternative, locking through device administration, would keep the user from unlocking with a fingerprint the next time.

The service is optional and off by default. The rest of the app works without it. It requests no accessibility events, cannot retrieve window content (canRetrieveWindowContent is false), and does not collect, store or share any data. The app has no internet permission.

If the user chooses the lock action for a gesture, or makes that gesture, while the service is off, the app first explains why it needs the service and what it does not do. Only if the user then taps "Open settings" does the app open Android's accessibility settings, where the user turns the service on. "Cancel" closes the explanation and changes nothing.
```

## Disclosure in the app

> **Allow locking the screen?**
>
> Android only lets an accessibility service lock the screen. Faidworks Launcher uses it for nothing else: it does not read the screen or collect any data.
>
> On the next screen, turn on “Faidworks Launcher: lock screen gesture”.
>
> Cancel / Open settings

## Source code

- [Service](../app/src/main/java/com/faidworks/launcher/gestures/LockScreenService.kt)
- [Its configuration](../app/src/main/res/xml/lock_screen_service.xml)
- [Text of the disclosure](../app/src/main/res/values/strings.xml): `lock_access_title` and `lock_access_text`

## Video

The form asks for a link to a video. [`accessibility.mp4`](accessibility.mp4) shows the release build on Android 17, with captions. Record it again if the disclosure or the way to it changes. It must show:

1. Opening the app
2. The way to the disclosure, with its full text visible
3. **Cancel**, then making the disclosure appear again
4. **Open settings**, and turning on the service
5. The gesture locking the screen

[Google's requirements](https://support.google.com/googleplay/android-developer/answer/10964491)
