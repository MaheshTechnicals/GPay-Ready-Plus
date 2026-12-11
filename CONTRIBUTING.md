# Contributing to GPay Ready Plus

Thanks for taking a look! This is a small, single-purpose, no-root utility. The most useful thing you can do is
**test it on your phone** and tell us what happened: it has only been verified on a Pixel 11 with Android 17.

## Ways to help

- **Test reports.** Open an issue with your phone, Android version, app version and Google Pay version, and
  say whether the fix and the restore worked.
- **Bug fixes and small features**, through a pull request.
- **Docs and translations of the README.**
- **Review.** The app asks for `WRITE_SECURE_SETTINGS`, so careful reading of the code is welcome.

## Build

You need JDK 17 or newer and the Android SDK with `ANDROID_HOME` set.

```bash
git clone https://github.com/MaheshTechnicals/gpay-india-accessibility-fix.git
cd gpay-india-accessibility-fix

./gradlew :app:testDebugUnitTest :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell pm grant com.gpayreadyplus android.permission.WRITE_SECURE_SETTINGS
```

The grant is per install, so repeat the last line after every reinstall.

Open pull requests against `main`. Keep each one focused, and say how you tested it.

## Where things live

All code is in `app/src/main/java/com/gpayreadyplus/`.

| File | What it does |
|---|---|
| `GpayFix.kt` | The core: what gets switched, saved, restored and opened. Read this first. |
| `GpayWatchService.kt` | The Usage-Access service behind Auto restore. |
| `A11yAudit.kt` | Classifies accessibility services by what they can do (red, yellow, green). |
| `Permissions.kt` | The permissions checklist shown in onboarding and Settings. |
| `Alerts.kt`, `DebugStatus.kt` | The open/close alert and the status notification. |
| `MainActivity.kt`, `Sheets.kt`, `Onboarding.kt`, `ui/` | The Compose UI and theme. |
| `AppTile.kt`, `FixTile.kt`, `IconPacks.kt` | Quick Settings tiles and Home-screen icons. |
| `DispatchActivity.kt`, `RunReceiver.kt`, `CreateShortcutActivity.kt`, `BootReceiver.kt` | Entry points for shortcuts, automation apps and boot. |

## Ground rules

- **No `INTERNET` permission.** The app must never send data anywhere.
- **No root, no Shizuku, and no debugging left on.** Banking apps read that state.
- It only changes **the user's own** accessibility and developer settings, and puts them back. It must never
  drive or automate a banking app's screen.
- Prefer documented Android APIs and call out anything that depends on odd behaviour.
- Keep the UI standard: 4 dp grid, Material 3 components, 48 dp touch targets, and check it with a large font
  and in landscape.

## Do not do these in tests

Running the real fix over adb (`RunReceiver`, the tiles, `disableForPay`) turns USB debugging off and drops
your adb connection. To test the watcher on an emulator, write the secure settings directly and keep
`adb_enabled` on, and save and restore the accessibility list yourself.

## Releases (maintainers)

1. Bump `versionCode` and `versionName` in `app/build.gradle.kts`.
2. Add a `## [x.y]` section to `CHANGELOG.md`. The workflow fails without one.
3. Run **Actions → Release → Run workflow**. See the README for the four signing secrets it needs.

## Reporting issues

Use **Issues** for bugs and ideas and **Discussions** for questions. Report security problems privately, as
described in [SECURITY.md](SECURITY.md).
