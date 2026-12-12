package com.gpayreadyplus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure-JVM checks for component normalization, service merging, PayState readiness, and alert routing. */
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
}
