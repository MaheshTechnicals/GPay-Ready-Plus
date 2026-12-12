<div align="center">

<img src="docs/logo.svg" width="96" alt="GPay Ready Plus logo">

# GPay Ready Plus

**Pay with Google Pay and other UPI apps without switching your accessibility apps off by hand.**
No root. No Shizuku. No internet permission.

[![Release](https://img.shields.io/github/v/release/MaheshTechnicals/GPay-Ready-Plus?label=release&color=1f883d)](https://github.com/MaheshTechnicals/GPay-Ready-Plus/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/MaheshTechnicals/GPay-Ready-Plus/total?color=1a73e8)](https://github.com/MaheshTechnicals/GPay-Ready-Plus/releases)
[![Website](https://img.shields.io/badge/website-gpay--ready--plus.netlify.app-0f5c4d)](https://gpay-ready-plus.netlify.app/)
[![License: MIT](https://img.shields.io/badge/license-MIT-black)](LICENSE)
[![Android 9+](https://img.shields.io/badge/Android-9%2B-3ddc84?logo=android&logoColor=white)](#install)
[![No root](https://img.shields.io/badge/root-not%20needed-success)](#how-it-works)
[![No INTERNET permission](https://img.shields.io/badge/INTERNET-not%20requested-success)](#privacy-and-security)

<a href="https://gpay-ready-plus.netlify.app/">
  <img src="docs/download-apk.svg" alt="Download the latest APK" height="54">
</a>

<br><br>

<img src="docs/hero.png" alt="GPay Ready Plus: home screen, accessibility check, Quick Settings tile icons and the permissions page" width="100%">

</div>

---

## What it does

Google Pay (and many banking apps) refuse to work while an **accessibility service that can control or
capture the screen** is switched on, and they also dislike **Developer options** and **USB debugging**. If you
run MacroDroid, Tasker, a gesture bar or a sidebar app, that means turning things off before every payment
and back on afterwards.

**GPay Ready Plus does that for you.** Pick the apps you pay with. When one opens, it switches the risky
settings off. When you leave, it puts back exactly what was on before.

<p align="center">
  <img src="docs/gpay-payments-blocked.webp" alt="Google Pay: Payments blocked due to suspicious activity" width="260">
</p>

## Features

| | |
|---|---|
| **One-tap fix** | Switches accessibility, Developer options and USB debugging off, then opens your app. |
| **Auto restore** | Brings everything back the moment you close the app. It can also tell you with a short alert. |
| **Accessibility check** | A stoplight for every service: red can control or capture the screen, yellow can read it, green is safe. |
| **Stays on** | Pick services that must never be switched off, such as a gesture-navigation app. |
| **Any app, any number** | Google Pay, PhonePe, Paytm, your bank, or anything else. Each gets its own card. |
| **Shortcuts everywhere** | Home-screen icon, Quick Settings tile (20 payment icons, the app logo or an emoji), MacroDroid and Tasker action. |
| **Permissions page** | One list of what the app needs, with a button to allow each. It is also the last onboarding step. |
| **Light on battery** | Pauses while the screen is off, polls slowly when idle, and uses one notification. |
| **Themes** | System, light or dark, ten accent colours and wallpaper colours on Android 12+. |

## Install

1. **Download** the APK from the [website](https://gpay-ready-plus.netlify.app/) (it picks the right file for your phone) or the [latest release](https://github.com/MaheshTechnicals/GPay-Ready-Plus/releases/latest)
   and install it. Pick the file that matches your phone:

   | File | Choose it if you have |
   | :--- | :--- |
   | `GPayReadyPlus-vX.Y-arm64-v8a.apk` | Almost every phone made after 2017 (**recommended**) |
   | `GPayReadyPlus-vX.Y-armeabi-v7a.apk` | An older 32-bit ARM phone |
   | `GPayReadyPlus-vX.Y-universal.apk` | You are not sure (works everywhere, slightly larger) |
   | `-x86_64.apk`, `-x86.apk` | An emulator or a Chromebook |

2. **Grant one permission, once, from a computer.** Android has no on-device way to give an app
   `WRITE_SECURE_SETTINGS`. Connect the phone with USB debugging on and run:

   ```bash
   adb shell pm grant com.gpayreadyplus android.permission.WRITE_SECURE_SETTINGS
   ```

   Then unplug and turn USB debugging off again. You never need the computer after this. The grant is
   **per install**, so run it again if you uninstall and reinstall.

3. **Open the app** and follow the last onboarding page, or go to **Settings → Permissions**. It shows what
   is allowed (Usage access, notifications, unrestricted battery) and takes you to the right screen for
   each one.

4. **Choose your apps**, tap **Run fix and open**, and pay. Turn on **Auto restore** in Settings if you want
   everything switched back on by itself.

> Older phones: Android 9 (API 28) or newer is required. Verified on a Pixel 11 with Android 17. Other
> phones should work because it only uses standard settings, but please report what you find.

## Screens

<p align="center">
  <img src="docs/more-screens.png" alt="Dark theme, app picker, open and close alert, and the settings page" width="100%">
</p>

## How it works

| Step | Mechanism | Needs |
|------|-----------|-------|
| Accessibility off and on | Writes `enabled_accessibility_services`, saving and restoring your list | `WRITE_SECURE_SETTINGS` (one-time adb grant) |
| Developer options and USB debugging off and on | Writes `development_settings_enabled`, `adb_enabled`, `adb_wifi_enabled` | `WRITE_SECURE_SETTINGS` |
| Notice when your app opens and closes | `UsageStatsManager` foreground events, read by a small foreground service | Usage access |
| Alerts | A heads-up banner plus a toast | Notifications |
| Keep the watcher alive | Battery optimisation exemption | Unrestricted battery (optional) |

Everything it changes is a normal Android setting that belongs to you. It never drives or automates a
banking app, and it never reads what is on your screen.

## Is it enough for Google Pay?

**Usually yes for older Google Pay builds. On Google Pay India 356 and newer, turning accessibility off is
not enough.** Google now caches the result of its security check, and only a **phone restart** clears it.
The honest recipe is:

1. Turn off the services marked red in the **Accessibility check** (keep the green and yellow ones).
2. **Restart the phone** once.
3. Pay **before** turning those services back on.

The full write-up, with what was tested and what does not work (force-stopping Play Services, Private Space,
Shizuku, downgrading), is in **[docs/GOOGLE_PAY_BLOCK.md](docs/GOOGLE_PAY_BLOCK.md)**. It also explains the three
different Google Pay block messages and which one this app can fix.

If you run automation apps and would rather not restart around every payment, another UPI app may suit you
better. From reading its code, Paytm blocks only on active screen sharing or known remote-access apps, not on
an idle accessibility service. That can change, so treat it as "works today".

## Use it from MacroDroid, Tasker or a launcher

- **MacroDroid:** Action → Launch Shortcut → **GPay Ready Plus**. (If you created the shortcut on an older
  version, re-create it once or enable **Allow external automation** in Settings.)
- **Broadcast:** first turn on **Settings → Allow external automation** (off by default so other apps
  cannot change your settings):

  ```bash
  adb shell am broadcast -n com.gpayreadyplus/.RunReceiver -a com.gpayreadyplus.RUN
  adb shell am broadcast -n com.gpayreadyplus/.RunReceiver -a com.gpayreadyplus.RESTORE
  ```

  Do not run the fix over adb: it turns USB debugging off and ends your adb session, which is the point.

## Privacy and security

- **No `INTERNET` permission.** The app physically cannot send data anywhere.
- No root, no Shizuku, no accounts, no analytics, no ads.
- Permissions it asks for: `WRITE_SECURE_SETTINGS` (adb grant), `PACKAGE_USAGE_STATS` (Usage access),
  `POST_NOTIFICATIONS`, `FOREGROUND_SERVICE`, `RECEIVE_BOOT_COMPLETED`, `KILL_BACKGROUND_PROCESSES` and
  `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`.
- Check it yourself:

  ```bash
  grep -o 'android.permission.[A-Z_]*' app/src/main/AndroidManifest.xml | sort -u
  ```

See [SECURITY.md](SECURITY.md) to report a vulnerability.

## Build it yourself

You need JDK 17 or newer and the Android SDK (`ANDROID_HOME` set).

```bash
git clone https://github.com/MaheshTechnicals/GPay-Ready-Plus.git
cd GPay-Ready-Plus

./gradlew :app:testDebugUnitTest      # unit tests
./gradlew :app:assembleDebug          # debug APK
./gradlew :app:assembleRelease        # R8-shrunk release APKs (debug-signed unless you set the keystore variables)

adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell pm grant com.gpayreadyplus android.permission.WRITE_SECURE_SETTINGS
```

| Stack | |
|---|---|
| UI | Jetpack Compose, Material 3 |
| Build | Android Gradle Plugin 9.5, Kotlin 2.5, Gradle 9.9 |
| SDK | min 28, target 37, compile 37.2 |
| Release size | about 2.5 MB with R8 and resource shrinking |

### Releases

Releases are built by the **Release** workflow (`.github/workflows/release.yml`): run it from
**Actions → Release → Run workflow**. It reads the version from `app/build.gradle.kts` and the notes from the
matching `## [x.y]` section in [CHANGELOG.md](CHANGELOG.md), runs the unit tests and release lint, builds a
signed APK for each architecture plus a universal one, and publishes them with a `SHA256SUMS.txt`.

It needs four repository secrets (**Settings → Secrets and variables → Actions**):

| Secret | What it is |
|---|---|
| `ANDROID_SIGNING_KEY` | Your keystore, base64 encoded: `base64 -w0 release.keystore` |
| `ANDROID_KEYSTORE_PASSWORD` | The keystore password |
| `ANDROID_ALIAS` | The key alias |
| `ANDROID_KEY_PASSWORD` | The key password |

## Contributing

Bug reports, test results from other phones and pull requests are welcome. Start with
[CONTRIBUTING.md](CONTRIBUTING.md). All the logic that changes settings is in one file,
[`GpayFix.kt`](app/src/main/java/com/gpayreadyplus/GpayFix.kt), and the watcher is
[`GpayWatchService.kt`](app/src/main/java/com/gpayreadyplus/GpayWatchService.kt).

> **Transparency:** this project was written with the help of an AI coding assistant, and its author does not
> know every Android internal. It uses documented APIs, but please read the source and the permissions before
> you trust it, especially because it asks for `WRITE_SECURE_SETTINGS`.

## Credits

The idea that switching the flagged accessibility services off clears the block came from this
[r/macrodroid thread](https://www.reddit.com/r/macrodroid/comments/1v1cao7/unable_to_make_payments_through_google_pay/).
Thanks to [u/Prophec20](https://www.reddit.com/user/Prophec20/) and
[u/binomat](https://www.reddit.com/user/binomat/). The original app, **GPay Ready**, was created by
[gdr1999](https://github.com/gdr1999/gpay-india-accessibility-fix); GPay Ready Plus continues it under the same MIT license.

<details>
<summary>The thread that started it</summary>
<br>
<img src="docs/reddit-macrodroid-thread.png" alt="r/macrodroid thread about the Google Pay block" width="680">
</details>

## License

[MIT](LICENSE). Not affiliated with Google. Google Pay is a trademark of Google LLC.
