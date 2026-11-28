# Aurora

A tiny, ad-free home screen for Android TV / Google TV boxes, built for the Xiaomi TV Box S (2nd gen) but should run on any Android TV 6.0+.

- **Lightweight:** about 30 KB, no libraries, around half the RAM of popular third-party TV launchers.
- **Modern:** a slowly drifting aurora background, rounded cards that grow and glow on focus, and a live clock with a greeting.
- **Accessible:** every option works with a D-pad. There are three text sizes, three card sizes, a reduce-motion mode, high-contrast focus states and screen-reader labels.
- **Customizable:** six accent colors, three backgrounds, 12/24-hour clock and app names always or on focus. You can pin, reorder and hide any app.
- **No ads, no tracking, no network access.** The only permission is reading whether you're online.

## Using it

| Action | How |
|---|---|
| Open an app | Select it and press OK |
| Pin, reorder, hide, app info | Hold OK on an app, or press Menu |
| Settings | **Customize** in the top right |
| Back to top | Press Home or Back on the home screen |
| Unhide apps | Customize → Hidden apps |

## Install

Download `Aurora.apk` from the latest [Actions run](../../actions), then:

```
adb install Aurora.apk
adb shell cmd package set-home-activity com.epochiya.aurora/.LauncherActivity
```

On Google TV, the stock launcher may need to be disabled before the Home button opens Aurora:
`adb shell pm disable-user --user 0 com.google.android.apps.tv.launcherx` (undo with `pm enable`).

## Configure over ADB

```
adb shell am broadcast -n com.epochiya.aurora/.ConfigReceiver --es favorites com.example.one,com.example.two --ei accent 2
```

Keys: `favorites` (package names, in order), `accent` 0-5, `cardSize` 0-2, `textSize` 0-2, `background` 0-2, `clock` 0-2, `labels` 0-1, `reduceMotion` 0-1.
Only the ADB shell can send this, because the receiver requires the `DUMP` permission.

## Build

The build doesn't use Gradle. It needs JDK 11+ and an Android SDK with `build-tools;34.0.0` and `platforms;android-35`.

```
./build.ps1
```

To sign the APK, set `AURORA_KEYSTORE` (the path to a `.jks` file) and `AURORA_KS_PASS`. Without them, the APK is left unsigned. CI builds every push to `main`, and if the `AURORA_KEYSTORE_B64` and `AURORA_KS_PASS` repository secrets are set, it signs with that key too.
