# Faidworks Launcher

A home screen replacement for Android, built with Kotlin and Jetpack Compose. No ads, no trackers, no internet permission.

Early development: usable, but many features are still missing.

## Features

- App drawer that updates as apps are installed, removed or changed
- Search that ignores case and accents and puts the best match first
- Search bars on the home screen and in the drawer, each of which can be turned off
- Optionally, pulling down in the drawer to search
- Home screen pages and a dock, arranged by drag and drop
- Widgets that can be moved and resized
- Folders, whose apps can be rearranged by dragging
- Separate folders in the app drawer, before or after the apps
- Notification dots
- App shortcuts, hide, app info and uninstall from the menu of each icon
- Themed icons, icon packs, adjustable icon sizes, spacing and grids for the home screen and drawer
- Gestures: swipe up, swipe down and double tap, for example to hide the dock or lock the screen
- Haptics for long presses, dragging, gestures and taps, each of which can be turned off
- Hidden apps, which a long press on a drawer tab shows until the drawer closes, and which search can optionally find
- Backup and restore to a file
- Layout stored locally on the device
- Work profile support, with an optional separate drawer tab that can also turn the profile on and off
- Private Space support (Android 15 and later): a drawer tab that locks and unlocks it

## Planned

- [ ] Custom tabs in the app drawer

## Permissions

- **Expand status bar**: opens the notification shade by gesture.
- **Request to uninstall apps**: opens Android's own uninstall prompt, which you still have to confirm.
- **Access hidden profiles**: shows the apps of your Private Space while it is unlocked. Android only allows this for the default launcher.
- **Notification access** (optional, off by default): shows which apps have notifications. The launcher does not read, store or send their content.
- **Notifications** (optional): only for the test notification in the settings.
- **Accessibility service** (optional, off by default): Android requires it to lock the screen by gesture. It does not read the screen.

See the [privacy policy](PRIVACY.md), which the app also shows in its settings.

## Using it

1. Open Faidworks Launcher and tap **Set as default launcher**, then pick it from the list.
2. Swipe up for the app drawer, or tap the search bar to search. Both search bars can be turned off in the settings.
3. Long-press an app in the drawer and drag it to the home screen or dock.
4. Drag an icon to move it, to the screen edge to change page, or to **Remove** at the top.
5. Drop an app on the middle of another to make a folder. Drop it nearer the edge to swap the two. In an open folder, drag an app to rearrange it, or out of the folder to take it out.
6. Long-press an icon and let go for its shortcuts and other actions. In the drawer, this is also how to add an app to a folder there.
7. Long-press an empty spot for widgets, wallpaper and settings. The launcher's own icon in the drawer also opens the settings. Long-press a widget and let go to resize it.

To switch back, change the default home app in Android's settings.

## Building

Requires JDK 17 and the Android SDK (platform 36). The app runs on Android 9 (API 28) and later.

```sh
./gradlew installDebug        # build and install on a connected device
./gradlew testDebugUnitTest   # unit tests
./gradlew lintDebug           # lint
```

Debug builds use the ID `com.faidworks.launcher.debug`, so they install next to a release build. Debug builds also scroll noticeably slower. For daily use, run `./gradlew installDaily`: it is optimized like a release, but replaces the debug build and keeps its layout. `./gradlew assembleRelease` produces the release APK. It is unsigned unless the project folder has a `keystore.properties`. Git ignores that file and `*.jks`, so back up both yourself:

```properties
storeFile=release.jks
storePassword=...
keyAlias=...
keyPassword=...
```

### Testing with Waydroid

```sh
waydroid session start        # keep running, use another terminal for the rest
waydroid show-full-ui
waydroid status               # shows the IP address
adb connect <ip>:5555
./gradlew installDebug
```

### Testing Private Space

Waydroid has no Private Space. It needs Android 15 or later, for example in the Android emulator. With the launcher set as the default home app there:

```sh
adb shell locksettings set-pin 1234
adb shell pm create-user --profileOf 0 --user-type android.os.usertype.profile.PRIVATE Private
adb shell am start-user -w <id from the last command>
```

## Project structure

Under `app/src/main/java/com/faidworks/launcher/`:

- `apps/`: lists, searches and launches installed apps
- `drawer/`: folders in the app drawer
- `widgets/`: finds, binds and hosts widgets
- `notifications/`: finds out which apps have notifications
- `gestures/`: gesture actions and the lock screen service
- `backup/`: backup file format
- `settings/`: stores the settings (DataStore)
- `layout/`: home screen layout rules and storage (Room)
- `ui/`: Compose screens and drag and drop

`art/icon/` is for the original artwork of the app icon.

`play/` has the texts and declarations for Google Play.

`app/schemas/` holds the exported database schemas. Keep them in version control, as migrations depend on them.

## License

Copyright (C) 2026 Tim Sippell

Licensed under the [GNU General Public License v3.0](LICENSE).
