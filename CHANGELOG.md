# Changelog

All notable changes to **GPay Ready Plus** are listed here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and versions follow [Semantic Versioning](https://semver.org/).

The release workflow reads the section that matches `versionName` in `app/build.gradle.kts`, so every
release needs a `## [x.y.z]` heading below.

## [1.2]

First release as **GPay Ready Plus**: a rebrand, a new package name and a full redesign.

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
