# Aurora

A tiny, ad-free home screen for Android TV / Google TV boxes, built for the Xiaomi TV Box S (2nd gen) but should run on any Android TV 6.0+.

- **Lightweight:** about 45 KB, no libraries, around half the RAM of popular third-party TV launchers.
- **Calm, dark and square:** a midnight-blue screen edge to edge, with cool white text and square tiles. The focused app's artwork turns into soft blue moonlight behind everything, and its name shows as a large, light title. The focused card grows and gets a sharp accent ring at once; the focused row settles mid-screen so nothing gets cut off. Square buttons at the top show Wi-Fi status (OK opens network settings), night light and settings.
- **Night light and brightness, system-wide:** a warmth slider, strength and extra dimming beyond what the TV allows, plus a schedule. A before/after preview sits next to the sliders. It works like Twilight or f.lux, by drawing a warm see-through layer over every app.
- **Accessible:** every option works with a D-pad. There are three text sizes, three card sizes, a reduce-motion mode, high-contrast focus states and screen-reader labels.
- **Customizable:** six accent colors (Azure, Teal, Violet, Rose, Amber, Lime), four backgrounds (Dynamic, Aurora, Midnight, Pure black), 12/24-hour clock and app names always or on focus. You can pin, reorder and hide any app.
- **No ads, no tracking, no network access.** Permissions: network status (for the Wi-Fi chip), and display-over-other-apps plus start-at-boot for the night light.

## Using it

| Action | How |
|---|---|
| Open an app | Select it and press OK |
| Pin, reorder, hide, app info | Hold OK on an app, or press Menu |
| Settings | **Customize** in the top right |
| Back to top | Press Home or Back on the home screen |
| Unhide apps | Customize → Hidden apps |
| Night light on/off | Moon chip at the top |
| Night light settings | Hold OK on the moon chip, or Customize → Night light & brightness |

## Install

Download `Aurora.apk` from the latest [Actions run](../../actions), then:

```
adb install Aurora.apk
adb shell cmd package set-home-activity com.epochiya.aurora/.LauncherActivity
```

For the night light, allow Aurora to draw over other apps (Android TV often hides this setting):
`adb shell appops set com.epochiya.aurora SYSTEM_ALERT_WINDOW allow`

On Google TV, the stock launcher may need to be disabled before the Home button opens Aurora:
`adb shell pm disable-user --user 0 com.google.android.apps.tv.launcherx` (undo with `pm enable`).

## Configure over ADB

```
adb shell am broadcast -n com.epochiya.aurora/.ConfigReceiver --es favorites com.example.one,com.example.two --ei accent 2
```

Keys: `favorites` (package names, in order), `accent` 0-5, `cardSize` 0-2, `textSize` 0-2, `background` 0-3, `nightLight` 0-1, `nlWarmth` / `nlStrength` / `nlDim` 0-100, `nlSchedule` 0-3, `clock` 0-2, `labels` 0-1, `reduceMotion` 0-1.
Only the ADB shell can send this, because the receiver requires the `DUMP` permission.

## Build

The build doesn't use Gradle. It needs JDK 11+ and an Android SDK with `build-tools;34.0.0` and `platforms;android-35`.

```
./build.ps1
```

To sign the APK, set `AURORA_KEYSTORE` (the path to a `.jks` file) and `AURORA_KS_PASS`. Without them, the APK is left unsigned. CI builds every push to `main`, and if the `AURORA_KEYSTORE_B64` and `AURORA_KS_PASS` repository secrets are set, it signs with that key too.
