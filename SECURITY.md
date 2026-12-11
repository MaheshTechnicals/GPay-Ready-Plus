# Security policy

GPay Ready Plus asks for `WRITE_SECURE_SETTINGS` (granted once over adb) and Usage access, so security reports
are taken seriously.

## Reporting a vulnerability

Please **do not open a public issue** for a security problem. Use GitHub's private reporting instead:
**Security → Report a vulnerability** on
[this repository](https://github.com/MaheshTechnicals/gpay-india-accessibility-fix/security/advisories/new).

Include what you found, how to reproduce it, and the app version and Android version. You can expect a first
reply within a week.

## What the app is designed to guarantee

- It has **no `INTERNET` permission**, so it cannot send data anywhere.
- It changes only the user's own accessibility, Developer options and USB debugging settings, and restores them.
- It does not read the content of any screen and does not automate other apps.
- Exported components (`RunReceiver`, `CreateShortcutActivity`, `DispatchActivity`) only trigger the fix or the
  restore for the user's chosen apps. A report that shows otherwise is a vulnerability.

## Supported versions

Only the latest release receives fixes.
