package com.gpayreadyplus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure-JVM checks for P0 state model, component normalization, security guards, and alert routing. */
class GpayFixTest {

    @Test fun canonicalComponentExpandsShortFormAndLowercases() {
        assertEquals(
            "com.example.app/com.example.app.myservice",
            GpayFix.canonicalComponent("com.example.app/.MyService"),
        )
        assertEquals(
            "com.example.app/com.example.app.myservice",
            GpayFix.canonicalComponent("Com.Example.App/com.example.app.MyService"),
        )
        assertEquals(
            "com.example.app/org.other.svc",
            GpayFix.canonicalComponent(" com.example.app/org.other.Svc "),
        )
        assertEquals("", GpayFix.canonicalComponent("   "))
    }

    @Test fun mergeServicesDeduplicatesShortAndFullForms() {
        val merged = GpayFix.mergeServices(
            "com.a/.Svc1:com.b/com.b.Svc2",
            "com.a/com.a.Svc1:com.c/.Svc3",
        )
        assertEquals("com.a/.Svc1:com.b/com.b.Svc2:com.c/.Svc3", merged)
    }

    @Test fun payStateChecksAllFourFlags() {
        assertTrue(GpayFix.PayState(a11yOn = false, devOn = false, usbOn = false, wirelessOn = false).ready)
        assertFalse(GpayFix.PayState(a11yOn = false, devOn = false, usbOn = false, wirelessOn = true).ready)

        val labels = GpayFix.PayState(a11yOn = true, devOn = false, usbOn = true, wirelessOn = true).activeLabels()
        assertEquals(listOf("Accessibility", "USB debugging", "Wireless debugging"), labels)
    }

    @Test fun alertsUseBannerWhenPossibleAndToastOtherwise() {
        assertTrue(Alerts.shouldUseBanner(style = 0, bannerPossible = true))
        assertFalse(Alerts.shouldUseBanner(style = 0, bannerPossible = false))
        assertTrue(Alerts.shouldUseBanner(style = 1, bannerPossible = true))
        assertFalse(Alerts.shouldUseBanner(style = 1, bannerPossible = false))
        assertFalse(Alerts.shouldUseBanner(style = 2, bannerPossible = true))
        assertFalse(Alerts.shouldUseBanner(style = 2, bannerPossible = false))
    }

    // --- P0-1 & P0-2: Accessibility owed-state model ---

    @Test fun disableAccessibilitySavesOnlyNonKeptAndPreservesAcrossReboot() {
        val keep = setOf("com.keep/com.keep.k")
        val first = GpayFix.planDisableAccessibility(
            currentRaw = "com.auto/.A:com.keep/.K",
            keepSet = keep,
            savedRaw = "",
            a11yOwed = false,
        )
        assertFalse(first.nothingToDisable)
        assertEquals("com.auto/.A", first.nextSaved)
        assertTrue(first.nextOwed)
        assertEquals("com.keep/.K", first.nextSetting)
        assertEquals(1, first.nextEnabledFlag)

        // After reboot, only kept K is enabled -> nothing to disable, saved A is NOT lost.
        val second = GpayFix.planDisableAccessibility(
            currentRaw = "com.keep/.K",
            keepSet = keep,
            savedRaw = first.nextSaved,
            a11yOwed = first.nextOwed,
        )
        assertTrue(second.nothingToDisable)
        assertEquals("com.auto/.A", second.nextSaved)
        assertTrue(second.nextOwed)

        // If service B re-enabled itself while A is owed -> merged into A:B.
        val third = GpayFix.planDisableAccessibility(
            currentRaw = "com.auto2/.B:com.keep/.K",
            keepSet = keep,
            savedRaw = first.nextSaved,
            a11yOwed = first.nextOwed,
        )
        assertFalse(third.nothingToDisable)
        assertEquals("com.auto/.A:com.auto2/.B", third.nextSaved)
        assertTrue(third.nextOwed)
        assertEquals("com.keep/.K", third.nextSetting)
    }

    @Test fun restoreAccessibilitySkipsWhenNotOwedAndMergesUserEnabledServices() {
        val notOwed = GpayFix.planRestoreAccessibility(
            currentRaw = "",
            savedRaw = "com.old/.Svc",
            a11yOwed = false,
        )
        assertFalse(notOwed.shouldRestore)
        assertEquals(0, notOwed.restoredCount)

        val owed = GpayFix.planRestoreAccessibility(
            currentRaw = "com.keep/.K:com.manual/.M",
            savedRaw = "com.auto/.A",
            a11yOwed = true,
        )
        assertTrue(owed.shouldRestore)
        assertEquals("com.keep/.K:com.manual/.M:com.auto/.A", owed.nextSetting)
        assertEquals(1, owed.restoredCount)
    }

    // --- P0-1 & P0-3: Dev / ADB / Wireless ADB owed-state model ---

    @Test fun disableDevOptionsResetsUnownedSavedAndPreservesOwedAcrossReboot() {
        // Stale saved=1 when not owed and all current=0 -> resets saved to 0, remains not owed.
        val stale = GpayFix.planDisableDevOptions(
            curDev = 0, curAdb = 0, curWifi = 0,
            savedDev = 1, savedAdb = 1, savedWifi = 0,
            devOwed = false,
        )
        assertEquals(0, stale.nextSavedDev)
        assertEquals(0, stale.nextSavedAdb)
        assertEquals(0, stale.nextSavedWifi)
        assertFalse(stale.nextOwed)
        assertFalse(stale.anyCurrentlyOn)

        // First disable when DEV=1, ADB=1 -> owes both.
        val first = GpayFix.planDisableDevOptions(
            curDev = 1, curAdb = 1, curWifi = 0,
            savedDev = 0, savedAdb = 0, savedWifi = 0,
            devOwed = false,
        )
        assertEquals(1, first.nextSavedDev)
        assertEquals(1, first.nextSavedAdb)
        assertEquals(0, first.nextSavedWifi)
        assertTrue(first.nextOwed)
        assertTrue(first.anyCurrentlyOn)

        // After reboot, current values are 0 while devOwed=true -> saved 1s must NOT be overwritten.
        val afterReboot = GpayFix.planDisableDevOptions(
            curDev = 0, curAdb = 0, curWifi = 0,
            savedDev = first.nextSavedDev, savedAdb = first.nextSavedAdb, savedWifi = first.nextSavedWifi,
            devOwed = first.nextOwed,
        )
        assertEquals(1, afterReboot.nextSavedDev)
        assertEquals(1, afterReboot.nextSavedAdb)
        assertEquals(0, afterReboot.nextSavedWifi)
        assertTrue(afterReboot.nextOwed)

        // User turns wireless debugging on while owed -> merges WIFI=1 without dropping DEV/ADB.
        val addWifi = GpayFix.planDisableDevOptions(
            curDev = 0, curAdb = 0, curWifi = 1,
            savedDev = afterReboot.nextSavedDev, savedAdb = afterReboot.nextSavedAdb, savedWifi = afterReboot.nextSavedWifi,
            devOwed = afterReboot.nextOwed,
        )
        assertEquals(1, addWifi.nextSavedDev)
        assertEquals(1, addWifi.nextSavedAdb)
        assertEquals(1, addWifi.nextSavedWifi)
        assertTrue(addWifi.nextOwed)
    }

    @Test fun oneTimeMigrationComputesOwedFlags() {
        // Pending fix active -> both owed.
        val pending = GpayFix.planMigration(
            savedA11y = "com.auto/.A",
            fixActiveAt = 12345L,
            currentA11ySetting = "com.keep/.K",
            savedDev = 1, savedAdb = 0, savedWifi = 0,
        )
        assertTrue(pending.a11yOwed)
        assertTrue(pending.devOwed)

        // Rebooted mid-fix (fixActiveAt=0, current setting blank, saved non-blank) -> a11y owed.
        val postReboot = GpayFix.planMigration(
            savedA11y = "com.auto/.A",
            fixActiveAt = 0L,
            currentA11ySetting = "",
            savedDev = 1, savedAdb = 0, savedWifi = 0,
        )
        assertTrue(postReboot.a11yOwed)
        assertFalse(postReboot.devOwed)

        // Stale leftover saved with no active fix and current services on -> nothing owed.
        val stale = GpayFix.planMigration(
            savedA11y = "com.auto/.A",
            fixActiveAt = 0L,
            currentA11ySetting = "com.auto/.A",
            savedDev = 1, savedAdb = 1, savedWifi = 1,
        )
        assertFalse(stale.a11yOwed)
        assertFalse(stale.devOwed)
    }

    // --- P0-4: External automation & DispatchActivity token guard ---

    @Test fun runReceiverIgnoresWhenExternalOffAndUnknownActions() {
        assertEquals(GpayFix.RunBroadcastAction.IGNORE, GpayFix.decideRunBroadcast(false, RunReceiver.ACTION_RUN))
        assertEquals(GpayFix.RunBroadcastAction.IGNORE, GpayFix.decideRunBroadcast(false, RunReceiver.ACTION_RESTORE))
        assertEquals(GpayFix.RunBroadcastAction.IGNORE, GpayFix.decideRunBroadcast(false, null))

        assertEquals(GpayFix.RunBroadcastAction.RUN, GpayFix.decideRunBroadcast(true, RunReceiver.ACTION_RUN))
        assertEquals(GpayFix.RunBroadcastAction.RESTORE, GpayFix.decideRunBroadcast(true, RunReceiver.ACTION_RESTORE))
        assertEquals(GpayFix.RunBroadcastAction.IGNORE, GpayFix.decideRunBroadcast(true, "com.evil.OTHER"))
        assertEquals(GpayFix.RunBroadcastAction.IGNORE, GpayFix.decideRunBroadcast(true, null))
    }

    @Test fun dispatchRequiresTokenUnlessExternalAllowed() {
        val tok = "0123456789abcdef0123456789abcdef"
        assertTrue(GpayFix.isDispatchAuthorized(tok, tok, externalAllowed = false))
        assertFalse(GpayFix.isDispatchAuthorized(null, tok, externalAllowed = false))
        assertFalse(GpayFix.isDispatchAuthorized("", tok, externalAllowed = false))
        assertFalse(GpayFix.isDispatchAuthorized("wrong", tok, externalAllowed = false))
        assertFalse(GpayFix.isDispatchAuthorized(tok, "", externalAllowed = false))

        assertTrue(GpayFix.isDispatchAuthorized(null, tok, externalAllowed = true))
        assertTrue(GpayFix.isDispatchAuthorized("wrong", tok, externalAllowed = true))
    }

    @Test fun createShortcutRequiresCallerAndConfirmsWhenExternalOff() {
        val own = "com.gpayreadyplus"
        assertEquals(
            CreateShortcutActivity.ShortcutDecision.DENY,
            CreateShortcutActivity.decideShortcutCreation(null, own, externalAllowed = false),
        )
        assertEquals(
            CreateShortcutActivity.ShortcutDecision.DENY,
            CreateShortcutActivity.decideShortcutCreation("  ", own, externalAllowed = true),
        )
        assertEquals(
            CreateShortcutActivity.ShortcutDecision.CONFIRM,
            CreateShortcutActivity.decideShortcutCreation("com.arlosoft.macrodroid", own, externalAllowed = false),
        )
        assertEquals(
            CreateShortcutActivity.ShortcutDecision.ALLOW_IMMEDIATE,
            CreateShortcutActivity.decideShortcutCreation("com.arlosoft.macrodroid", own, externalAllowed = true),
        )
        assertEquals(
            CreateShortcutActivity.ShortcutDecision.ALLOW_IMMEDIATE,
            CreateShortcutActivity.decideShortcutCreation(own, own, externalAllowed = false),
        )
    }

    @Test fun launchBlockedWhenFixNotReady() {
        assertTrue(GpayFix.shouldLaunchAfterFix(ready = true, openRequested = true))
        assertFalse(GpayFix.shouldLaunchAfterFix(ready = false, openRequested = true))
        assertFalse(GpayFix.shouldLaunchAfterFix(ready = true, openRequested = false))
        assertFalse(GpayFix.shouldLaunchAfterFix(ready = false, openRequested = false))
    }

    @Test fun primaryTargetSelectsFirstLaunchableOrNull() {
        val launchable = setOf("com.bank.app", "com.upi.app")
        assertEquals(
            "com.bank.app",
            GpayFix.selectPrimaryTarget(listOf("com.missing.app", "com.bank.app", "com.upi.app")) { it in launchable },
        )
        assertEquals(
            null,
            GpayFix.selectPrimaryTarget(listOf("com.missing.app")) { it in launchable },
        )
        assertEquals(
            null,
            GpayFix.selectPrimaryTarget(emptyList()) { it in launchable },
        )

        assertTrue(GpayFix.canDisableForTarget(openRequested = true, launchable = true))
        assertFalse(GpayFix.canDisableForTarget(openRequested = true, launchable = false))
        assertTrue(GpayFix.canDisableForTarget(openRequested = false, launchable = false))
    }

    @Test fun restoreResultDistinguishesRestoredNothingAndFailed() {
        // Nothing owed -> Nothing (even if saved list were non-blank).
        assertEquals(
            GpayFix.RestoreResult.Nothing,
            GpayFix.combineRestoreResults(
                a11yOwed = false, a11yRes = GpayFix.RestoreResult.Restored(2),
                devOwed = false, devRes = GpayFix.RestoreResult.Nothing,
            ),
        )
        // Owed a11y with blank saved -> planRestoreAccessibility still signals shouldRestore=true,
        // restoredCount=0 (not "Nothing"), which maps to Failed in restoreAccessibility.
        val blankSavedOwed = GpayFix.planRestoreAccessibility("", "", a11yOwed = true)
        assertTrue(blankSavedOwed.shouldRestore)
        assertEquals(0, blankSavedOwed.restoredCount)

        // Dev failure while a11y succeeded -> overall Failed.
        assertEquals(
            GpayFix.RestoreResult.Failed,
            GpayFix.combineRestoreResults(
                a11yOwed = true, a11yRes = GpayFix.RestoreResult.Restored(1),
                devOwed = true, devRes = GpayFix.RestoreResult.Failed,
            ),
        )
        // A11y failure -> overall Failed.
        assertEquals(
            GpayFix.RestoreResult.Failed,
            GpayFix.combineRestoreResults(
                a11yOwed = true, a11yRes = GpayFix.RestoreResult.Failed,
                devOwed = false, devRes = GpayFix.RestoreResult.Nothing,
            ),
        )
        // Dev-only restore -> Restored(0).
        assertEquals(
            GpayFix.RestoreResult.Restored(0),
            GpayFix.combineRestoreResults(
                a11yOwed = false, a11yRes = GpayFix.RestoreResult.Nothing,
                devOwed = true, devRes = GpayFix.RestoreResult.Restored(0),
            ),
        )
        // Both succeeded -> Restored(2).
        assertEquals(
            GpayFix.RestoreResult.Restored(2),
            GpayFix.combineRestoreResults(
                a11yOwed = true, a11yRes = GpayFix.RestoreResult.Restored(2),
                devOwed = true, devRes = GpayFix.RestoreResult.Restored(0),
            ),
        )
    }

    @Test fun queuedRestoreAbortsWhenGenerationChangedOrInTargetOrAutoOff() {
        assertFalse(GpayFix.shouldAbortQueuedRestore(capturedGen = 3L, currentGen = 3L, autoEnabled = true, inTargetApp = false))
        assertTrue(GpayFix.shouldAbortQueuedRestore(capturedGen = 3L, currentGen = 4L, autoEnabled = true, inTargetApp = false))
        assertTrue(GpayFix.shouldAbortQueuedRestore(capturedGen = 3L, currentGen = 3L, autoEnabled = false, inTargetApp = false))
        assertTrue(GpayFix.shouldAbortQueuedRestore(capturedGen = 3L, currentGen = 3L, autoEnabled = true, inTargetApp = true))
    }

    @Test fun turningAutoOffRestoresOnlyWhenOwed() {
        assertTrue(GpayFix.shouldRestoreOnAutoDisable(anythingOwed = true))
        assertFalse(GpayFix.shouldRestoreOnAutoDisable(anythingOwed = false))
    }

    @Test fun statusNotificationFormatsCheckedAtTimestamp() {
        val utc = java.util.TimeZone.getTimeZone("UTC")
        // 1970-01-01 09:05:00 UTC -> "Checked at 09:05"
        val ms = (9 * 60 + 5) * 60_000L
        assertEquals("Checked at 09:05", DebugStatus.formatCheckedAt(ms, utc))
    }

    @Test fun removingServiceFromSavedPrunesAndClearsOwedWhenEmpty() {
        // Removing one of two owed services keeps remaining and keeps a11y_owed = true.
        val partial = GpayFix.removeServiceFromSaved("com.a/.Svc1:com.b/com.b.Svc2", "com.a/com.a.Svc1")
        assertEquals("com.b/com.b.Svc2", partial.first)
        assertTrue(partial.second)

        // Removing the last owed service leaves saved empty and clears a11y_owed = false.
        val empty = GpayFix.removeServiceFromSaved("com.b/.Svc2", "com.b/com.b.Svc2")
        assertEquals("", empty.first)
        assertFalse(empty.second)
    }

    @Test fun auditUsesSecureSettingAsSourceOfTruthWhenGranted() {
        assertFalse(A11yAudit.shouldReadLiveManager(writeGranted = true))
        assertTrue(A11yAudit.shouldReadLiveManager(writeGranted = false))
    }

    @Test fun staleFixWith750msTicksQueuesOnceAndRestoresExactlyOnce() {
        var fixAt = 1_000L
        var now = fixAt + 120_000L // 120 s old fix
        val lastTargetAt = fixAt
        var armed = false
        val held = false
        var restoreQueued = false
        var scheduledAt = Long.MAX_VALUE
        var restoreCount = 0

        // Simulate 20 ticks every 750 ms (15 s total), executing the delayed task when due.
        repeat(20) {
            if (restoreQueued && now >= scheduledAt) {
                restoreQueued = false
                scheduledAt = Long.MAX_VALUE
                restoreCount++
                fixAt = 0L // restore succeeds and clears fix_active_at
            }
            if (GpayWatchService.shouldQueueRestore(armed, fixAt, held, restoreQueued, gaveUp = false, lastTargetAt, now)) {
                armed = false
                restoreQueued = true
                scheduledAt = now + 1200L
            }
            now += 750L
        }
        assertEquals(1, restoreCount)
    }

    @Test fun disableForPayRequiresWriteSecureSettings() {
        assertTrue(GpayFix.canDisableForPay(writeGranted = true))
        assertFalse(GpayFix.canDisableForPay(writeGranted = false))
    }

    @Test fun gaveUpBlocksArmedAndStaleAfterMaxRetries() {
        var retries = 0
        var gaveUp = false
        val now = 10_000L

        // Retries 1..5 keep retrying.
        repeat(5) {
            val d = GpayWatchService.decideOnRestoreFailure(retries, now)
            assertTrue(d.shouldRetry)
            assertFalse(d.gaveUp)
            retries = d.nextRetries
            gaveUp = d.gaveUp
        }
        assertEquals(5, retries)

        // Failure beyond MAX_RETRIES sets gaveUp = true and stops retrying.
        val final = GpayWatchService.decideOnRestoreFailure(retries, now)
        assertFalse(final.shouldRetry)
        assertTrue(final.gaveUp)
        assertEquals(0, final.nextRetries)
        gaveUp = final.gaveUp

        // gaveUp blocks both armed and stale paths.
        assertFalse(GpayWatchService.shouldQueueRestore(
            armed = true, fixAt = 0L, held = false, restoreQueued = false, gaveUp = gaveUp,
            lastTargetAt = 0L, now = 200_000L,
        ))
        assertFalse(GpayWatchService.shouldQueueRestore(
            armed = false, fixAt = 1_000L, held = false, restoreQueued = false, gaveUp = gaveUp,
            lastTargetAt = 1_000L, now = 200_000L,
        ))
    }

    @Test fun duplicateForegroundEventsFromLookbackAreSkipped() {
        assertFalse(GpayWatchService.isNewForegroundEvent(1000L, "com.gpay", 1000L, "com.gpay"))
        assertFalse(GpayWatchService.isNewForegroundEvent(900L, "com.other", 1000L, "com.gpay"))
        assertTrue(GpayWatchService.isNewForegroundEvent(1000L, "com.other", 1000L, "com.gpay"))
        assertTrue(GpayWatchService.isNewForegroundEvent(1001L, "com.gpay", 1000L, "com.gpay"))
    }

    @Test fun restoreDelayDefaultsTo15sAndStaleAlwaysExceedsDelay() {
        assertEquals(15, GpayFix.DEFAULT_RESTORE_DELAY_SEC)
        assertTrue(GpayFix.effectiveStaleFixMs(15_000L) > 15_000L)
        assertTrue(GpayFix.effectiveStaleFixMs(60_000L) > 60_000L)
        assertEquals(90_000L, GpayFix.effectiveStaleFixMs(60_000L))

        // Armed at t=0: not ready at 10s (under 15s default), ready at 15s.
        assertFalse(GpayWatchService.shouldQueueRestore(
            armed = true, fixAt = 0L, held = false, restoreQueued = false, gaveUp = false,
            lastTargetAt = 0L, now = 10_000L,
        ))
        assertTrue(GpayWatchService.shouldQueueRestore(
            armed = true, fixAt = 0L, held = false, restoreQueued = false, gaveUp = false,
            lastTargetAt = 0L, now = 15_000L,
        ))

        // 60s delay: stale does not fire at 60s, fires at 90s when un-held and not queued/gaveUp.
        assertFalse(GpayWatchService.shouldQueueRestore(
            armed = false, fixAt = 1_000L, held = false, restoreQueued = false, gaveUp = false,
            lastTargetAt = 1_000L, now = 61_000L, restoreDelayMs = 60_000L,
        ))
        assertTrue(GpayWatchService.shouldQueueRestore(
            armed = false, fixAt = 1_000L, held = false, restoreQueued = false, gaveUp = false,
            lastTargetAt = 1_000L, now = 91_000L, restoreDelayMs = 60_000L,
        ))
    }

    @Test fun heldPersistsAcrossStaleAndClearsOnlyForRestoreOnCloseTargets() {
        assertTrue(GpayFix.shouldClearHeldOnTargetOpen(restoreOnClose = true))
        assertFalse(GpayFix.shouldClearHeldOnTargetOpen(restoreOnClose = false))

        // While held = true (after service restart), stale fix must not restore.
        assertFalse(GpayWatchService.shouldQueueRestore(
            armed = false, fixAt = 1_000L, held = true, restoreQueued = false, gaveUp = false,
            lastTargetAt = 1_000L, now = 120_000L,
        ))
    }

    @Test fun revokedUsageAccessNotifiesOnceAndResetsWhenRestored() {
        val first = GpayWatchService.checkUsageAccessState(hasAccess = false, alreadyWarned = false)
        assertTrue(first.abortTick)
        assertTrue(first.notifyOnce)
        assertTrue(first.nextWarned)

        val second = GpayWatchService.checkUsageAccessState(hasAccess = false, alreadyWarned = first.nextWarned)
        assertTrue(second.abortTick)
        assertFalse(second.notifyOnce)
        assertTrue(second.nextWarned)

        val restored = GpayWatchService.checkUsageAccessState(hasAccess = true, alreadyWarned = second.nextWarned)
        assertFalse(restored.abortTick)
        assertFalse(restored.notifyOnce)
        assertFalse(restored.nextWarned)
    }

    @Test fun packageReplacedStartsWatcherWithoutClearingPendingFix() {
        val boot = "android.intent.action.BOOT_COMPLETED"
        val replaced = "android.intent.action.MY_PACKAGE_REPLACED"
        assertTrue(BootReceiver.shouldHandleAction(boot))
        assertTrue(BootReceiver.shouldHandleAction(replaced))
        assertFalse(BootReceiver.shouldHandleAction("android.intent.action.SCREEN_ON"))

        assertTrue(BootReceiver.shouldForgetPendingFix(boot))
        assertFalse(BootReceiver.shouldForgetPendingFix(replaced))

        assertTrue(BootReceiver.shouldStartWatcher(replaced, autoEnabled = true))
        assertFalse(BootReceiver.shouldStartWatcher(replaced, autoEnabled = false))
    }

    @Test fun bootNotifiesOnlyWhenOwedAndOnlyOnBootCompleted() {
        val boot = "android.intent.action.BOOT_COMPLETED"
        val replaced = "android.intent.action.MY_PACKAGE_REPLACED"
        assertTrue(BootReceiver.shouldNotifyOwedAtBoot(boot, anythingOwed = true))
        assertFalse(BootReceiver.shouldNotifyOwedAtBoot(boot, anythingOwed = false))
        assertFalse(BootReceiver.shouldNotifyOwedAtBoot(replaced, anythingOwed = true))
    }

    @Test fun attentionFallsBackToToastWhenChannelBlocked() {
        assertTrue(Alerts.shouldPostAttentionNotification(notificationsAllowed = true, channelEnabled = true))
        assertFalse(Alerts.shouldPostAttentionNotification(notificationsAllowed = true, channelEnabled = false))
        assertFalse(Alerts.shouldPostAttentionNotification(notificationsAllowed = false, channelEnabled = true))
    }

    @Test fun tileSlotChoiceReturnsNullWhenFullAndCommitsOnlyOnAddedOrAlreadyAdded() {
        assertEquals(2, GpayFix.findFreeOrExistingTileSlot(listOf("a", "b", null, "d", "e"), "z"))
        assertEquals(1, GpayFix.findFreeOrExistingTileSlot(listOf("a", "b", "c", "d", "e"), "b"))
        assertEquals(null, GpayFix.findFreeOrExistingTileSlot(listOf("a", "b", "c", "d", "e"), "z"))

        assertTrue(TileIcons.shouldCommitTileSlot(result = 2, addedCode = 2, alreadyAddedCode = 1))
        assertTrue(TileIcons.shouldCommitTileSlot(result = 1, addedCode = 2, alreadyAddedCode = 1))
        assertFalse(TileIcons.shouldCommitTileSlot(result = 0, addedCode = 2, alreadyAddedCode = 1))
    }

    @Test fun emptyOrRemovedTileSlotDoesNotLaunchPrimaryApp() {
        assertFalse(SlotTileService.shouldLaunchAppForTileSlot(null, isTarget = true))
        assertFalse(SlotTileService.shouldLaunchAppForTileSlot("  ", isTarget = true))
        assertFalse(SlotTileService.shouldLaunchAppForTileSlot("com.removed.app", isTarget = false))
        assertTrue(SlotTileService.shouldLaunchAppForTileSlot("com.gpay.app", isTarget = true))
    }

    @Test fun iconDecodeTargetSizeScalesShorterEdgeToTarget() {
        assertEquals(192 to 192, TileIcons.computeIconTargetSize(1080, 1080, 192))
        assertEquals(384 to 192, TileIcons.computeIconTargetSize(2000, 1000, 192))
        assertEquals(192 to 384, TileIcons.computeIconTargetSize(1000, 2000, 192))
        assertEquals(192 to 192, TileIcons.computeIconTargetSize(0, 100, 192))
    }

    @Test fun trimGraphemesDoesNotSplitMultiCodeUnitEmoji() {
        val grin = "\uD83D\uDE00" // 😀 (2 UTF-16 code units, 1 grapheme)
        val fiveGrins = "$grin$grin$grin$grin$grin" // 10 code units; v.take(4) previously cut mid-pair
        assertEquals(grin, trimGraphemes(grin, 4))
        assertEquals("$grin$grin$grin$grin", trimGraphemes(fiveGrins, 4))
        assertEquals("a$grin", trimGraphemes("a${grin}b", 2))
        assertEquals("abcd", trimGraphemes("abcdef", 4))
        assertEquals("", trimGraphemes(grin, 0))
    }

    @Test fun appPickerKeepsSelectionWhenAppsEmptyOrFailedAndPrunesUninstalled() {
        val saved = listOf("com.gpay.app", "com.gone.app")
        assertEquals(saved, pruneUnavailablePicked(saved, null))
        assertEquals(saved, pruneUnavailablePicked(saved, emptyList()))
        val loaded = listOf(GpayFix.AppItem("com.gpay.app", "GPay"), GpayFix.AppItem("com.other.app", "Other"))
        assertEquals(listOf("com.gpay.app"), pruneUnavailablePicked(saved, loaded))
    }

    @Test fun universalApkDetectionRejectsSingleAbiAndSplitInstalls() {
        val singleAbi = abiDirsFromEntryNames(sequenceOf("classes.dex", "lib/arm64-v8a/libandroidx.graphics.path.so"))
        val multiAbi = abiDirsFromEntryNames(
            sequenceOf(
                "lib/arm64-v8a/libandroidx.graphics.path.so",
                "lib/armeabi-v7a/libandroidx.graphics.path.so",
                "lib/x86/libandroidx.graphics.path.so",
                "lib/x86_64/libandroidx.graphics.path.so",
            )
        )
        assertFalse(isUniversalApk(singleAbi, hasSplits = false))
        assertFalse(isUniversalApk(multiAbi, hasSplits = true))
        assertTrue(isUniversalApk(multiAbi, hasSplits = false))
        assertTrue(isUniversalApk(emptySet(), hasSplits = false))
    }

    @Test fun heldFixOutsideTargetAppUsesRelaxedPolling() {
        assertFalse(GpayWatchService.shouldPollFast(armed = false, restoreQueued = false, inTargetApp = false, gaveUp = false))
        assertTrue(GpayWatchService.shouldPollFast(armed = true, restoreQueued = false, inTargetApp = false, gaveUp = false))
        assertTrue(GpayWatchService.shouldPollFast(armed = false, restoreQueued = true, inTargetApp = false, gaveUp = false))
        assertTrue(GpayWatchService.shouldPollFast(armed = false, restoreQueued = false, inTargetApp = true, gaveUp = false))
        assertFalse(GpayWatchService.shouldPollFast(armed = true, restoreQueued = true, inTargetApp = true, gaveUp = true))
    }

    @Test fun missingPermissionsCountsOnlyMissingRequiredItems() {
        assertFalse(Perms.usageAccessRequired(autoEnabled = false))
        assertTrue(Perms.usageAccessRequired(autoEnabled = true))

        val itemsWithAutoOff = listOf(
            true to true, // Secure settings
            false to Perms.usageAccessRequired(autoEnabled = false), // Usage access (optional when Auto off)
            false to false, // Battery
        )
        assertEquals(0, Perms.countMissingRequired(itemsWithAutoOff))

        val itemsWithAutoOn = listOf(
            true to true, // Secure settings
            false to Perms.usageAccessRequired(autoEnabled = true), // Usage access (required when Auto on)
            false to false, // Battery
        )
        assertEquals(1, Perms.countMissingRequired(itemsWithAutoOn))
    }

    @Test fun screenOffKeepsPollingOnlyWhileRestorePending() {
        assertTrue(GpayWatchService.shouldContinuePolling(screenOn = true, armed = false, restoreQueued = false))
        assertTrue(GpayWatchService.shouldContinuePolling(screenOn = false, armed = true, restoreQueued = false))
        assertTrue(GpayWatchService.shouldContinuePolling(screenOn = false, armed = false, restoreQueued = true))
        assertFalse(GpayWatchService.shouldContinuePolling(screenOn = false, armed = false, restoreQueued = false))
    }

    @Test fun preAndroid13TileFlowPreSavesSlotAndNamesTile() {
        assertTrue(shouldPreSaveTileSlot(32)) // Android 12L
        assertTrue(shouldPreSaveTileSlot(28)) // Android 9
        assertFalse(shouldPreSaveTileSlot(33)) // Android 13

        val hint = legacyTileHintMessage("Google Pay", slot = 2)
        assertTrue(hint.contains("Google Pay"))
        assertTrue(hint.contains("#3"))
        assertTrue(hint.contains("Quick Settings edit screen"))
    }

    @Test fun homeStatusStartsInLoadingStateAndNeverFakesReadyEmptyOrAllowed() {
        assertEquals(Readiness.Loading, resolveReadiness(granted = null, payReady = null))
        assertEquals(Readiness.Loading, resolveReadiness(granted = true, payReady = null))
        assertEquals(Readiness.Loading, resolveReadiness(granted = null, payReady = true))
        assertEquals(Readiness.Ready, resolveReadiness(granted = true, payReady = true))
        assertEquals(Readiness.NotReady, resolveReadiness(granted = true, payReady = false))
        assertEquals(Readiness.NeedsSetup, resolveReadiness(granted = false, payReady = true))

        assertEquals(AppsLoadState.Loading, resolveAppsState(null))
        assertEquals(AppsLoadState.Empty, resolveAppsState(emptyList()))
        assertEquals(AppsLoadState.Loaded, resolveAppsState(listOf("com.gpay")))

        assertEquals(PermBadgeState.Loading, resolvePermBadgeState(null))
        assertEquals(PermBadgeState.AllAllowed, resolvePermBadgeState(0))
        assertEquals(PermBadgeState.Missing, resolvePermBadgeState(2))

        assertEquals(AuditBadgeState.Loading, resolveAuditBadgeState(null, null))
        assertEquals(AuditBadgeState.AllClear, resolveAuditBadgeState(0, 0))
        assertEquals(AuditBadgeState.KeptOnly, resolveAuditBadgeState(0, 1))
        assertEquals(AuditBadgeState.Blocking, resolveAuditBadgeState(1, 0))
    }

    @Test fun backwardSystemClockDetectsJumpAndClampsQueryStart() {
        assertFalse(GpayWatchService.hasClockMovedBackwards(now = 10_750L, lastQuery = 10_000L, lastEventTimeMs = 9_900L))
        assertFalse(GpayWatchService.hasClockMovedBackwards(now = 10_000L, lastQuery = 10_000L, lastEventTimeMs = 0L))
        assertTrue(GpayWatchService.hasClockMovedBackwards(now = 5_000L, lastQuery = 10_000L, lastEventTimeMs = 9_900L))
        assertTrue(GpayWatchService.hasClockMovedBackwards(now = 9_920L, lastQuery = 9_900L, lastEventTimeMs = 9_950L))

        assertEquals(8_000L, GpayWatchService.queryStartMs(now = 10_750L, lastQuery = 10_000L))
        assertEquals(3_000L, GpayWatchService.queryStartMs(now = 5_000L, lastQuery = 10_000L))
        assertEquals(0L, GpayWatchService.queryStartMs(now = 500L, lastQuery = 10_000L))
    }

    @Test fun wakeLockHeldOnlyWhenScreenOffAndPendingOutsideTargetApp() {
        assertTrue(GpayWatchService.shouldHoldWakeLock(screenOn = false, armed = true, restoreQueued = false, inTargetApp = false))
        assertTrue(GpayWatchService.shouldHoldWakeLock(screenOn = false, armed = false, restoreQueued = true, inTargetApp = false))
        assertFalse(GpayWatchService.shouldHoldWakeLock(screenOn = true, armed = true, restoreQueued = true, inTargetApp = false))
        assertFalse(GpayWatchService.shouldHoldWakeLock(screenOn = false, armed = false, restoreQueued = false, inTargetApp = false))
        assertFalse(GpayWatchService.shouldHoldWakeLock(screenOn = false, armed = true, restoreQueued = false, inTargetApp = true))
        assertFalse(GpayWatchService.shouldHoldWakeLock(screenOn = false, armed = true, restoreQueued = true, inTargetApp = true))

        assertEquals(20_000L, GpayWatchService.wakeLockTimeoutMs(5))
        assertEquals(30_000L, GpayWatchService.wakeLockTimeoutMs(15))
        assertEquals(75_000L, GpayWatchService.wakeLockTimeoutMs(60))
    }
}
