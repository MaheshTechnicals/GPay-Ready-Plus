# Changelog

All notable changes to **GPay Ready Plus** are listed here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and versions follow [Semantic Versioning](https://semver.org/).

The release workflow reads the section that matches `versionName` in `app/build.gradle.kts`, so every
release needs a `## [x.y.z]` heading below.

## [1.3]

### Added
- **Themed launcher icon**: added a `<monochrome>` adaptive icon layer and scaled the foreground artwork inside the adaptive icon safe zone.
- **Boot restore reminder**: after a reboot, if accessibility or debugging settings are still owed,
  a "Tap to restore" notification is shown without auto-restoring.

### Changed
- **Quick tile slot picker**: when all 5 Quick Settings tile slots are used, asks which slot to
  replace instead of overwriting slot 0, and saves the slot only after the system confirms the tile
  was added or updated.
- **Restore delay setting** in Settings → Automation (default 15 s; choices 5–60 s) so brief OTP
  or bank app switches don't restore mid-payment, while scaling the stale-fix timeout accordingly.
- **Allow external automation** setting added in Settings (off by default): `RunReceiver` broadcasts and
  external/legacy shortcuts without an app-issued token are now ignored unless enabled, blocked
  shortcuts open the app with an explanation, and external `CREATE_SHORTCUT` requests ask for user
  confirmation naming the calling app.
- **Open and close alerts** now deliver a single alert: shows the notification banner when allowed and
  enabled, and falls back to a toast only if the banner cannot be posted.
- **Auto restore** polling interval tightened (`750ms` active / `1000ms` idle while screen is on) and
  `runFixFor` checks that the target app is installed and launchable before changing any setting,
  waits up to ~500 ms for `AccessibilityManager` to unbind disabled services, and if any flagged
  setting stays on, does not open the payment app while keeping owed state so restore still works.
- **Status card & Accessibility check** now warn clearly when a blocking (`CONTROL`) service is marked
  "Stays on", and also track **Wireless debugging** (`adb_wifi_enabled`) in the pay-ready check.
- Exported `DispatchActivity` validates `WRITE_SECURE_SETTINGS` before launching payment apps (opening
  setup instead if missing) and restricts `EXTRA_PKG` to selected target apps.
- **Share app & permissions UI**: shares the releases link unless the installed APK is universal (copying
  off the main thread), marks Usage Access as required only when Auto restore is enabled, updates overlay
  list wording, and says "Confirm on your launcher" when pinning shortcuts.

### Fixed
- **Home performance, shortcuts & polish**: moved Home status queries and icon-pack loading onto
  `Dispatchers.Default`, updated existing pinned shortcuts before re-pinning, added shortcut icons to
  `CreateShortcutActivity`, trimmed tile emoji inputs by grapheme cluster, preserved app picker selections
  across rotation and empty loads, stopped fast 750 ms polling for held fixes outside target apps, and
  retained `SourceFile`/`LineNumberTable` attributes with `mapping.txt` uploaded per release.
- **Release R8 rules**: removed the risky `kotlin.jvm.internal.Intrinsics` side-effect stripping
  and `-overloadaggressively` rules from `proguard-rules.pro`.
- **Icon pack discovery**: declared icon-pack theme intent queries in `AndroidManifest.xml` so
  installed icon packs remain visible on Android 11+.
- **Home icon picker**: preserves selected app across rotation (`rememberSaveable`), decodes off
  the main thread via `ImageDecoder.setTargetSize`, and center-crops to 192 px.
- **Lock-screen Quick tiles**: Quick Settings tiles now prompt to unlock (`unlockAndRun`) before
  running the fix when tapped from the lock screen.
- **Empty or removed Quick tiles**: tapping an unassigned or removed app tile now opens GPay Ready
  Plus instead of running the primary app.
- **Attention alerts**: moved attention alerts onto a dedicated `attention` notification channel
  and fall back to a toast if the channel is blocked.
- **Watcher restart after app updates**: `BootReceiver` now handles `MY_PACKAGE_REPLACED` to
  restart `GpayWatchService` without clearing the pending fix marker.
- **Usage Access revocation**: `GpayWatchService` now clears stale foreground state, stops
  auto-disabling, and notifies once if Usage Access is turned off while running.
- **Persisted hand-off hold**: the `held` state for apps with "Restore on close" off now survives
  watcher restarts so the stale fallback does not restore mid-handoff, clearing when a
  restore-on-close target opens or when settings are restored.
- **Duplicate open alerts**: deduplicated replayed foreground events from the 2-second `UsageEvents`
  lookback window in `GpayWatchService`.
- **Accessibility check switches**: treats the secure setting as the source of truth when granted,
  checks toggle write results, returns actual disabled counts, refreshes on resume, and removes
  disabled services from `saved_a11y` (clearing `a11y_owed` and the fix marker when empty).
- **Status notification freshness**: the watcher refreshes the status notification on every tick
  (deduplicated) so manual setting changes are reflected, and when Auto restore is off the
  notification is non-ongoing with a `"Checked at HH:mm"` timestamp.
- **Turning Auto restore off** now restores any owed accessibility or debugging settings and reports
  the result instead of leaving them switched off silently.
- **Queued restore synchronization**: added a monotonic `fix_generation` counter, `restoreQueued`
  guard (preventing 750 ms ticks from starving the 1.2 s delayed restore), and shared lock around
  owed-state, disable, restore, and audit operations; `disableForPay` now exits early without
  touching prefs if `WRITE_SECURE_SETTINGS` is not granted.
- **Restore result reporting**: restore now returns `Restored`, `Nothing`, or `Failed` (including
  Developer options / debugging failures) so revoked permissions report failure and retry up to
  5 times, then stop with a single attention alert until a target app is reopened.
- Owed-state tracking (`a11y_owed` / `dev_owed`) so restore only re-enables accessibility services and
  Developer options / USB / Wireless debugging that the app itself turned off, never overwrites owed
  services or debugging flags across a reboot, merges with services turned on manually while paying, and
  removes `rememberIfOn` snapshots of user-managed state.
- Short vs. full `ComponentName` formatting mismatch (`pkg/.Service` vs `pkg/pkg.Service`) in
  `A11yAudit`, `keep_on`, and `mergeServices` so enabled services are reliably detected and toggled off.
- `GpayWatchService` skipping `disableForPay` when only Developer options or USB/Wireless debugging were
  on, reporting "safe to pay" when debugging remained on, and firing a queued restore mid-payment if
  you returned to a target app during the 1.2 s restore delay.
- Android 9 (API 28) compatibility in `hasUsageAccess` and `OverlayApps` (`AppOpsManager.checkOpNoThrow`
  fallback).

## [1.2]

First release as **GPay Ready Plus**: a rebrand, a new package name and a full redesign.

### Added
- **Boot restore reminder**: after a reboot, if accessibility or debugging settings are still owed,
  a "Tap to restore" notification is shown without auto-restoring.

### Changed
- **Renamed** to GPay Ready Plus. The package is now `com.gpayreadyplus`, so it installs next to the old
  `dev.gpayready` app. Uninstall the old one and run the setup command again for the new package.
- **New design** for every screen, sheet and notification: Material 3, light/dark themes, ten accent
  colours, a compact status card and a two-column layout on wide screens.
- Alerts replace toasts and dialogs: a short banner when a selected app opens and when it closes.
- Settings page (top-right gear) holds everything that is not needed on the home screen.
- Built for Android 17 (target SDK 37) with full R8 and resource shrinking. The APK is now about 2.5 MB.

### Added
- **Accessibility check** with a stoplight for each service: red ones can control or capture the screen
  and are what Google Pay objects to, yellow ones only read it, green ones are safe.
- **Stays on** list: pick accessibility services that should never be switched off (a gesture-navigation
  app, for example).
- **Permissions page** (and a last onboarding step) that shows what is allowed, with a button to allow
  the rest, including unrestricted battery use so Android keeps the watcher alive.
- Twenty payment-themed Quick Settings tile icons, plus the app's own logo or an emoji.
- A single notification instead of two, with a shortcut to hide the background one.
- Per-app "Restore on close" switch, and an overlay manager for apps that draw over other apps.
- One APK per CPU architecture plus a universal APK, signed by the release workflow.

### Fixed
- **Auto restore** sometimes did not bring accessibility back (or did not alert) when an app was opened and
  closed quickly, after the watcher restarted, or when the phone had been asleep.
- A saved list of services that was overwritten by a partial one, so only one service came back.
- Developer options and USB debugging not coming back after the fix ran twice.
- Onboarding and the app picker on big font sizes, and uninstalled apps counting as selected.

### Security
- Still **no `INTERNET` permission**: the app cannot send data anywhere.

## [1.1]

- Stoplight audit, honest "Restart the phone" guidance for Google Pay 356+, overlay manager.

## [1.0]

- Initial release: turn accessibility, Developer options and USB debugging off while paying, and back on
  afterwards. Quick Settings tile, Home-screen shortcut, MacroDroid/Tasker shortcut, automatic restore.
