<p align="center">
  <img src="assets/readme/csp-pad-picker-hero.svg" width="100%" alt="CSP Pad Picker">
</p>
<p align="center"><strong>Pick colours by lightness and check values in CLIP STUDIO PAINT on an Android tablet.</strong></p>
<p align="center">
  <img alt="Platform" src="https://img.shields.io/badge/platform-Android%2014%2B-lightgrey?style=flat-square">
  <img alt="CLIP STUDIO PAINT 5.2.1" src="https://img.shields.io/badge/CLIP%20STUDIO%20PAINT-5.2.1-lightgrey?style=flat-square">
</p>
<p align="center">English | <a href="README.zh-CN.md">简体中文</a></p>

<p align="center">
  <img src="assets/readme/screenshots/picker.webp" width="240" alt="The picker with colours of one lightness, sliders and a palette">
  <img src="assets/readme/screenshots/wheel.webp" width="240" alt="The picker with a colour wheel, HSV sliders and a palette">
  <img src="assets/readme/screenshots/small.webp" width="180" alt="The small picker with the board and the lightness slider">
</p>
<p align="center">
  <img src="assets/readme/screenshots/grey-off.webp" width="49%" alt="Strokes of four hues and of four lightnesses">
  <img src="assets/readme/screenshots/grey-on.webp" width="49%" alt="The same strokes in grey: the four hues look alike, the four lightnesses stay apart">
</p>

> [!IMPORTANT]
> Unofficial and not supported by CELSYS. Only tested on a Wacom MovinkPad 14 with Android 15 and CLIP STUDIO PAINT 5.2.1.

---

### Features

- **Colour picker** — a small window over the canvas that shows every colour of the same lightness, so hue can change while light and shade stay. It follows CSP's colour and sets it directly.
- **Large view** — sliders for lightness, saturation and hue, and mixing between two colours, evenly or like paint: blue and yellow then give green.
- **Colour wheel** — a ring and triangle like CSP's own instead, with sliders in the large view: HSV, RGB, both or none.
- **Palette and recent colours** — the large view keeps colours of your own and the last ones used.
- **Grey view** — one tap turns the canvas grey to check values, and back. The palettes keep their colours, the pen works as usual, and the picture itself never changes.
- **English and Chinese** — follows the system language, or the one chosen for this app in the Android settings.

It does not make brushes faster. For that, on Apple Silicon Macs, see [CSP Mac Turbo](https://github.com/oodadoudou/csp-mac-turbo).

### Setup

1. On the tablet, download the `.apk` file from the [releases page](https://github.com/oodadoudou/csp-pad-picker/releases/latest), install it and open it. If Android asks, allow your browser to install apps.
2. Tap **Floating window**, find **CSP Picker** in the list and turn it on.
3. Tap **Open CSP**, then the picker icon on the small window.
4. Tap the phone icon in CSP's command bar. The picker connects by itself; no phone or second device is needed.

If Android says the setting is restricted: open **Settings → Apps → CSP Picker**, tap **⋮** and choose **Allow restricted settings**, then repeat step 2.

For the grey view, tap the half-filled circle, choose **A single app** and then CLIP STUDIO PAINT. Android asks again after the tablet was locked or restarted.

If the wrong part of the screen turns grey, tap the frame icon on the picker and drag the edges to the canvas.

### Good to know

- CSP accepts one companion at a time, so a phone cannot be connected as well.
- The grey picture follows about 12 ms behind the pen.
- The app talks only to CSP on the same tablet. Nothing is sent to the internet and no picture is saved.

### Development

Building needs a JDK (17 or newer) and the Android SDK with platform 35 and the build tools. If the SDK is not in the Homebrew folder, set `ANDROID_HOME`.

```bash
./build.sh
```

`tools/test.sh` checks the colour sums and the layout on the computer, without a tablet.

Without `KEYSTORE` and `KEY_PASS` the package is signed with your local debug key and cannot update an installed release.

Android has no "always allow" for sharing the screen. On your own tablet, adb can grant it:

```bash
adb shell appops set io.github.oodadoudou.csppadpicker PROJECT_MEDIA allow
adb shell "settings put global hidden_api_blacklist_exemptions 'Landroid/view/ViewRootImpl;->getSurfaceControl,Landroid/view/SurfaceControl\$Transaction;->setSkipScreenshot'"
```

The app may then record the whole screen without asking. The second line opens two internal Android calls to every app on the tablet; the grey view needs them to leave itself out of the recording. To undo both:

```bash
adb shell appops set io.github.oodadoudou.csppadpicker PROJECT_MEDIA default
adb shell settings delete global hidden_api_blacklist_exemptions
```

The connection to CSP follows the protocol notes of [clipremote](https://github.com/chocolatkey/clipremote) (MIT). Paint mixing follows [spectral.js](https://github.com/rvanwijnen/spectral.js) ([MIT](res/raw/spectral_js_license.txt)).
