package com.novaminds.resqnova

import com.novaminds.resqnova.relay.NearbyWireFrame
import com.novaminds.resqnova.relay.RelayAckFrame
import com.novaminds.resqnova.relay.RelayEnvelope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RelayPacketTest {

    private fun sampleEnvelope(
        hopCount: Int = 0,
        maxHops: Int = 5,
        ttlSeconds: Int = 3600,
        createdAtMs: Long = 1_000_000L
    ) = RelayEnvelope(
        packetId = "PKT-TEST-001",
        scheme = "RSA-OAEP-256+AES-256-GCM",
        keyId = "rk-test1234",
        encryptedKeyB64 = "ZW5jS2V5",
        ivB64 = "aXZieXRlczEyMzQ1Ng==",
        ciphertextB64 = "Y2lwaGVydGV4dA==",
        hopCount = hopCount,
        maxHops = maxHops,
        ttlSeconds = ttlSeconds,
        createdAtMs = createdAtMs,
        expiresAtMs = createdAtMs + ttlSeconds * 1000L,
        relayNodePath = listOf("Phone A")
    )

    @Test
    fun expiryIsEnforced() {
        val env = sampleEnvelope(ttlSeconds = 60, createdAtMs = 1_000_000L)
        assertFalse(env.isExpired(1_030_000L))
        assertTrue(env.isExpired(1_061_000L))
        assertFalse(env.canForward(1_061_000L))
    }

    @Test
    fun hopLimitAndPathTrackingAreEnforced() {
        val env = sampleEnvelope(hopCount = 0, maxHops = 2)
        val hop1 = env.withAddedHop("Phone B")
        assertEquals(1, hop1.hopCount)
        assertTrue(hop1.hasVisited("Phone B"))
        assertTrue(hop1.canForward(1_005_000L))

        val hop2 = hop1.withAddedHop("Phone C")
        assertEquals(2, hop2.hopCount)
        assertFalse(hop2.canForward(1_005_000L))
    }

    @Test
    fun malformedJsonIsRejected() {
        assertNull(RelayEnvelope.fromJson("{not valid json"))
        assertNull(RelayEnvelope.fromJson("{}"))
    }

    @Test
    fun wireFrameRoundTripsEnvelopeAndAck() {
        val env = sampleEnvelope()
        val envFrame = NearbyWireFrame.fromJson(NearbyWireFrame.ofEnvelope(env).toJson())
        assertNotNull(envFrame)
        assertEquals(NearbyWireFrame.TYPE_ENVELOPE, envFrame!!.type)
        assertEquals("PKT-TEST-001", envFrame.envelope!!.packetId)

        val ack = RelayAckFrame("PKT-TEST-001", "acknowledged", "INC-2027-ABCD", "ack-123", "2026-12-26T00:00:00Z", "Phone B")
        val ackFrame = NearbyWireFrame.fromJson(NearbyWireFrame.ofAck(ack).toJson())
        assertNotNull(ackFrame)
        assertEquals(NearbyWireFrame.TYPE_ACK, ackFrame!!.type)
        assertEquals("INC-2027-ABCD", ackFrame.ack!!.incidentCode)
    }
}
