# Aurora

A tiny, ad-free home screen for Android TV / Google TV boxes, built for the Xiaomi TV Box S (2nd gen) but should run on any Android TV 6.0+.

- **Lightweight:** no libraries, around half the RAM of popular third-party TV launchers.
- **Six layouts:** Carousel (a console-style shelf), Dock (a big clock and a dock of favorites), Tiles (a tiling dashboard), Grid (every app at once), Minimal (just a clock and a few favorites) and HUD (a futuristic dial with your favorites orbiting the clock).
- **Five styles:** Glass (frosted panels over your wallpaper), Terminal (monospace panels labelled in their borders), Neon, Daylight (light) and Phosphor (green screen), each with six accent colors and any of seven font families.
- **Eight clock designs:** Thin, Stacked, Minimal, Terminal, Analog, Words, Ring and Flip, placed left, center or right.
- **Your own backgrounds:** pick a picture saved on the TV, or send one from your phone over your home Wi-Fi. Blur and dim are adjustable. Built-in backgrounds are Nebula, Solid and Pure black.
- **Smooth and sharp:** rows glide, cards spring forward with a glow, apps zoom open from their card, and app artwork is loaded at the highest resolution each app ships. Reduce motion turns all animation off.
- **Night light and brightness, system-wide:** a warmth slider, strength and extra dimming beyond what the TV allows, plus a schedule, with a before/after preview. It works like Twilight or f.lux, by drawing a warm see-through layer over every app.
- **Accessible:** every option works with a D-pad, with live previews in Customize. There are three text sizes, three card sizes, high-contrast focus rings and screen-reader labels.
- **No ads, no tracking.** Aurora only uses the network while the "From your phone" screen is open: it then serves a one-page upload form on your home network, protected by a 4-digit code that locks after five wrong tries, and closes it when you leave that screen. Permissions: network (for that upload page and the Wi-Fi chip), reading photos (only when you choose "From TV storage"), and display-over-other-apps plus start-at-boot for the night light.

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

Keys: `favorites` (package names, in order), `style` 0-4, `font` 0-6, `layout` 0-5, `clockDesign` 0-7, `clockPos` 0-2, `accent` 0-5, `cardSize` 0-2, `textSize` 0-2, `wallpaper` 0-3, `bgBlur` 0-2, `bgDim` 0-3, `nightLight` 0-1, `nlWarmth` / `nlStrength` / `nlDim` 0-100, `nlSchedule` 0-3, `clock` 0-2, `labels` 0-1, `reduceMotion` 0-1.
Only the ADB shell can send this, because the receiver requires the `DUMP` permission.

## Build

The build doesn't use Gradle. It needs JDK 11+ and an Android SDK with `build-tools;34.0.0` and `platforms;android-35`.

```
./build.ps1
```

To sign the APK, set `AURORA_KEYSTORE` (the path to a `.jks` file) and `AURORA_KS_PASS`. Without them, the APK is left unsigned. CI builds every push to `main`, and if the `AURORA_KEYSTORE_B64` and `AURORA_KS_PASS` repository secrets are set, it signs with that key too.
