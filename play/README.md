# Google Play

Texts and answers for the Play Console. Update them when the app changes what they describe.

| File | Where it goes |
|---|---|
| [Privacy policy](../PRIVACY.md) | App content > Privacy policy, as a link. The build also copies it into the app's settings |
| [Store listing](listing.md) | Main store listing |
| [Release notes](release-notes.md) | Each release, under release notes |
| [Accessibility service](accessibility.md) | App content > accessibility declaration |
| [Notification access](notification-access.md) | Only if a reviewer asks |
| [Data safety](data-safety.md) | App content > Data safety |
| [Closed test](testing.md) | Testing, then the application for production |

## Graphics

| File | Where it goes | Size |
|---|---|---|
| [`art/icon/play-store.png`](../art/icon/play-store.png) | App icon | 512 × 512 px |
| [`graphics/feature.png`](graphics/feature.png) | Feature graphic | 1024 × 500 px |
| [`graphics/`](graphics) `1-home.png` to `7-settings.png` | Phone screenshots, in this order | 1080 × 1920 px |

The feature graphic is made from `graphics/feature.svg`, which includes two of the screenshots. Google does not accept transparency in it:

```sh
cd play/graphics
rsvg-convert feature.svg | magick - -alpha off -strip PNG24:feature.png
```

The screenshots are from a release build in Waydroid, with `adb shell wm size 1080x1920` and `adb shell wm density 400`.

## Privacy policy

Google must be able to open the privacy policy without signing in, so its link only works while this repository is public.
