# Why Google Pay still blocks you (and what actually clears it)

Everything here was **tested on a Pixel 11 running Android 17 (QPR3 Beta 3) in November 2026** and, for the
Google Pay internals, read out of the Google Pay India 355 and 356 APKs. It is written down so nobody has to
repeat the dead ends. Behaviour can differ by phone, region and Google Pay version, and Google can change it
server-side at any time.

[Back to the README](../README.md)

## If Google Pay still blocks you (GPay 356+)

**Confirmed on a Pixel 11 (Android 17), Nov 2026.** Google Pay India **356** turned a simple "check at
launch" into a **latch**, and it arrived as a **server-side rollout**: the 356 app was installed on 29 Oct
but the behaviour only changed days later, and non-beta users report it too — so it's a gradual flag flip
on Google's side, not something wrong with your device. What was verified on-device:

- **Accessibility is the trigger.** Accessibility **OFF + a real reboot → payments work.** Turning *any*
  automation accessibility service back on **re-flags** it (not only MacroDroid UI Interaction).
- **It's a latch that only a reboot reliably clears.** On 356, turning accessibility off *afterwards* is
  **not enough** — once flagged you stay blocked until the state is flushed, and a **real reboot** is the
  proven clear.
- **The app can't do that last step.** On **Android 14+**, `killBackgroundProcesses()` only stops the
  app's *own* process, so it **cannot** force-stop Play Services or Google Pay, and no normal app can
  reboot. So the app reliably turns accessibility off, but **clearing the latch is a manual reboot.**
- **A force-stop does NOT clear 356's latch — only a reboot does (tested).** We force-stopped *both* Play
  Services and Google Pay (a real `am force-stop`, what the in-app "Deep reset" does) with accessibility
  off and **no** reboot → **still blocked.** The latch is a **cached Play Integrity / DroidGuard
  attestation** (`tapandpay_get_last_attestation_result` in the APK); a force-stop re-reads the cached
  verdict, only a reboot forces fresh attestation.

**The reliable no-root recipe (works for everyone):**
1. **Accessibility (+ Developer Options) OFF** — the app does this (needs the one-time adb grant below).
2. **Reboot** the phone — this is the **only** confirmed way to clear the latch. (A force-stop / "Deep
   reset" does **not** work on 356.)
3. **Pay before turning accessibility back on** — turning it on re-flags you (needs another reboot).

> **Reinstalling the app? Re-grant the permission.** The `pm grant` is **per-install** — uninstalling or
> reinstalling **revokes** it, and the app then silently can't toggle anything. Re-run
> `adb shell pm grant com.gpayreadyplus android.permission.WRITE_SECURE_SETTINGS` and confirm the app shows
> **"Ready"** (not "Needs one-time adb setup"). Debug mode shows Accessibility flipping OFF when the fix runs.

> **On the Google Pay beta?** If your Play Store page says *"You're a beta tester,"* you got 356 early —
> leaving the beta (and reverting to the stable build) may delay this until the rollout reaches stable.

> **Why it worked on 355 but not 356 — an update that closed the loophole (assumption, not confirmed).**
> Best guess from the observed behaviour: GPay **355** appears to have re-checked **live / at launch**, so
> turning accessibility **off** right before opening it was enough — the launch check saw no automation
> service and allowed the payment. (The old "stop Play Services" step was decorative: on Android 14+ it
> can't stop another app anyway.) GPay **356** seems to have **closed that loophole** by **latching** the
> verdict — once it has seen an automation-capable service, it records a blocked state that a live
> re-check no longer clears, which is why its own screen says *"restart your phone to unblock."* So on 356
> the toggle alone is no longer sufficient; you need a real flush (restart / Force stop). This is inferred
> from behaviour, **not** confirmed by Google.

### Three different Google Pay blocks — they are not the same problem

| Message | Cause | Fixable by this app? |
|---|---|---|
| *"Payments blocked due to suspicious activity"* | An accessibility app is enabled | ✅ Turn accessibility off |
| *"…Some apps have permission to make payments… Restart your phone to unblock"* | Same, but **latched** (GPay 356+) | ✅ Turn off **+ restart** to clear the latch |
| *"Your device may not be secure / doesn't meet required security standards"* | **Device-integrity** Play Integrity failure (beta OS, root, unlocked bootloader, uncertified build) | ❌ **No** — not accessibility; an OS/device-integrity issue |

> **It may be *app-access risk*, not hardware integrity.** Google's `appAccessRiskVerdict`
> (controlling / capturing / overlay apps) specifically targets automation services like **MacroDroid UI
> Interaction**, Tasker and AutoInput, and apps with **"Display over other apps."** If toggling
> everything off **+ a real restart** still blocks you, try leaving **MacroDroid UI Interaction**
> (specifically) off, and/or revoking **Display over other apps** for your automation apps, then
> restart — that's the fix reported for this exact MacroDroid setup. Check your certification at
> **Settings → Security & privacy → More security & privacy → Android OS verification** (want *Certified
> · Locked · Verified*).

### Overlays, and the free "overlay detector" trick

An app with **"Display over other apps"** *actively drawing* on screen does two things at once:
- Google Pay's **`KNOWN_OVERLAYS`** risk check flags it and can block payments — **even with accessibility
  off** (it's a *separate* trigger from the accessibility one).
- Your browser (Chrome / Brave / any) **stops showing website popups** — Android marks the window
  "obscured" (`FLAG_WINDOW_IS_OBSCURED`) when an overlay covers it.

So **your browser is a free, live overlay detector**: if website popups are broken, an overlay is active
*right now*. Turn **Display over other apps** OFF for your overlay apps — Dynamic-Island clones (e.g.
Material Capsule), sidebar launchers (e.g. Panels), floating-bubble apps — **one at a time until popups
work again**. That app is the overlay culprit.

> **Device note (Nov 2026):** on our Pixel the overlay turned out to be **Panels** — turning its overlay
> off **fixed the browser but did *not* fix Google Pay** (that block was the **accessibility** one). So
> overlays and accessibility are *independent* axes: clear overlays to rule them out and to get your
> browser popups back, but don't expect it to fix payments on its own. If the Brave/Chrome geolocation
> prompt (try `browserleaks.com/geo`) says *"Close any bubbles or overlays from other apps,"* an overlay
> is live — kill it, then tackle accessibility + reboot separately for GPay.

The app has an **"Apps that can draw over GPay"** list that jumps you straight to each app's overlay
toggle. (Android won't let one app turn another's overlay off without root — `MANAGE_APP_OPS_MODES` isn't
adb-grantable the way `WRITE_SECURE_SETTINGS` is — so you flip them yourself; the list just saves the
digging.)

### Debug mode

**Debug mode** (on by default) shows a notification + an in-app card with **Accessibility / Developer
Options / USB debugging** each OFF and a **READY / NOT-READY** verdict, so you can confirm the safe state
in the notification shade before you pay.

## Which UPI app is right for you?

**General users (no automation apps): stick with Google Pay.** Its strictness is a genuine *security*
strength — it's the most aggressive of the UPI apps at spotting the screen-control, overlay and
screen-sharing tricks fraudsters use to drain UPI accounts. If you don't run automation/accessibility
apps you'll never hit the block, and those checks are protecting you. Recommended for most people.

**Power users (you run MacroDroid / Tasker / a gesture or sidebar app):** if you'd rather not toggle and
reboot around every payment, a practical option is a UPI app that doesn't currently block on
accessibility — **Paytm, PhonePe, BHIM, or your bank's own UPI app.** Same UPI rails, similar UX. Honest
caveat: these apps still *read* accessibility state, any of them could tighten later (Google Pay did),
and behaviour varies by version/region — so it's "works today," not a guarantee. This app + the stoplight
audit is for when you specifically want to keep using Google Pay.

