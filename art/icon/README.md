# App icon artwork

Put the original artwork for the launcher's own icon here. The build does not read this folder: the
files still have to be converted into the resources listed below.

`Faidworks.png` is the original logo. `foreground.svg` is its letter, redrawn as a vector, and
`monochrome.svg` is the same in white. The name is
left out of the icon, where it would be too small to read.

| File | What it is | Size |
|---|---|---|
| `foreground.svg` | The logo, on a transparent background | 108 × 108 |
| `background.svg` | What is behind it, without transparency. Not needed for a plain color | 108 × 108 |
| `monochrome.svg` | The logo in a single color, for Android's themed icons | 108 × 108 |
| `play-store.png` | The complete icon, for the Play Store | 512 × 512 px |

PNG also works instead of SVG, at 432 × 432 px or larger.

Android cuts the icon into a circle or another shape, depending on the device. Keep everything
important within the middle circle, 66 of the 108 units wide. The background must fill the whole
square. Do not round the corners or add a shadow.

## Where the app's icon comes from

Under `app/src/main/res/`:

- `mipmap-anydpi/ic_launcher.xml` combines the layers
- `drawable/ic_launcher_foreground.xml` is the logo, the same shape as `foreground.svg`
- `drawable/ic_launcher_monochrome.xml` is the one for themed icons, the same shape as `monochrome.svg`.
  Android replaces its white with a color from the wallpaper
- the color `ic_launcher_background` in `values/` is the background
