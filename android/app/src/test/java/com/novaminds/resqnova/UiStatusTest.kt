package com.novaminds.resqnova

import com.novaminds.resqnova.ui.components.formatAlertStatusLabel
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Verifies honest status wording used across Relay and History UI screens.
 */
class UiStatusTest {

    @Test
    fun acknowledgedShowsDeliveredOnlyOnRealAck() {
        val (label, _) = formatAlertStatusLabel("acknowledged")
        assertEquals("Delivered", label)
    }

    @Test
    fun forwardedNeverClaimsDelivered() {
        val (fwd, _) = formatAlertStatusLabel("forwarded")
        assertEquals("Sent to volunteer", fwd)

        val (stored, _) = formatAlertStatusLabel("stored_on_relay")
        assertEquals("Stored on relay", stored)

        val (pending, _) = formatAlertStatusLabel("pending")
        assertEquals("Queued offline", pending)
    }

    @Test
    fun failureAndExpiryLabelsAreExplicit() {
        assertEquals("Expired", formatAlertStatusLabel("expired").first)
        assertEquals("Delivery failed", formatAlertStatusLabel("failed").first)
        assertEquals("Cancelled safe", formatAlertStatusLabel("cancelled_safe").first)
    }
}
