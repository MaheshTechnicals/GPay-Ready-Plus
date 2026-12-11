package com.gpayreadyplus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The stoplight tiers decide which accessibility services get switched off, so they are worth pinning down. */
class A11yAuditTest {
    private fun svc(caps: Int) = A11yAudit.Svc("pkg/.Service", "Label", "pkg", caps, enabled = true)

    @Test fun gesturesScreenshotsAndKeyFiltersAreControl() {
        assertEquals(A11yAudit.Tier.CONTROL, svc(0x0020).tier) // perform gestures
        assertEquals(A11yAudit.Tier.CONTROL, svc(0x0080).tier) // take screenshot
        assertEquals(A11yAudit.Tier.CONTROL, svc(0x0008).tier) // filter key events
        assertEquals(A11yAudit.Tier.CONTROL, svc(0x0040).tier) // fingerprint gestures
    }

    @Test fun controlWinsOverReadingTheScreen() {
        assertEquals(A11yAudit.Tier.CONTROL, svc(0x0001 or 0x0020).tier)
    }

    @Test fun readingTheScreenAloneIsTheMiddleTier() {
        assertEquals(A11yAudit.Tier.READ, svc(0x0001).tier)
    }

    @Test fun noCapabilitiesIsMinimal() {
        assertEquals(A11yAudit.Tier.MINIMAL, svc(0).tier)
        assertEquals("events only", svc(0).powers())
    }

    @Test fun powersListsEachCapability() {
        val p = svc(0x0001 or 0x0020).powers()
        assertTrue(p.contains("perform gestures"))
        assertTrue(p.contains("read screen"))
    }
}
