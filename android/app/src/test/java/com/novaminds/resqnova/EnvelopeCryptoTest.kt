package com.novaminds.resqnova

import com.novaminds.resqnova.crypto.EnvelopeCrypto
import com.novaminds.resqnova.relay.InnerEmergencyPayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.security.KeyPairGenerator
import java.security.spec.MGF1ParameterSpec
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.OAEPParameterSpec
import javax.crypto.spec.PSource
import javax.crypto.spec.SecretKeySpec

class EnvelopeCryptoTest {

    private fun testKeyPair() = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()

    @Test
    fun sealedEnvelopeHidesPlaintextAndDecryptsWithMatchingPrivateKey() {
        val kp = testKeyPair()
        val spkiB64 = Base64.getEncoder().encodeToString(kp.public.encoded)
        val bundle = EnvelopeCrypto.PublicKeyBundle("rk-unit-01", EnvelopeCrypto.SCHEME_NAME, spkiB64, "")

        val inner = InnerEmergencyPayload(
            riderLabel = "SecretRiderName",
            locationName = "SecretCampusLocation",
            corridor = "Demo",
            latitude = 12.9915,
            longitude = 80.2337,
            locationAccuracyM = 4.2,
            severity = "Severe",
            alertSource = "Unit Test",
            inferenceSource = "manual_sos",
            clientTimestamp = "2026-12-26T00:00:00Z"
        )

        val env = EnvelopeCrypto.sealEnvelope("PKT-CRYPTO-001", inner, bundle)
        assertEquals(EnvelopeCrypto.SCHEME_NAME, env.scheme)
        assertFalse("Ciphertext must not expose rider label", env.ciphertextB64.contains("SecretRiderName"))
        assertFalse("Outer JSON must not expose location name", env.toJson().contains("SecretCampusLocation"))

        // Decrypt like the FastAPI backend does
        val oaep = OAEPParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA256, PSource.PSpecified.DEFAULT)
        val rsa = Cipher.getInstance("RSA/ECB/OAEPPadding")
        rsa.init(Cipher.DECRYPT_MODE, kp.private, oaep)
        val aesKeyBytes = rsa.doFinal(Base64.getDecoder().decode(env.encryptedKeyB64))

        val aes = Cipher.getInstance("AES/GCM/NoPadding")
        aes.init(
            Cipher.DECRYPT_MODE,
            SecretKeySpec(aesKeyBytes, "AES"),
            GCMParameterSpec(128, Base64.getDecoder().decode(env.ivB64))
        )
        aes.updateAAD("PKT-CRYPTO-001".toByteArray(StandardCharsets.UTF_8))
        val plaintext = String(aes.doFinal(Base64.getDecoder().decode(env.ciphertextB64)), StandardCharsets.UTF_8)
        assertTrue(plaintext.contains("SecretRiderName"))
        assertTrue(plaintext.contains("SecretCampusLocation"))
    }

    @Test(expected = javax.crypto.AEADBadTagException::class)
    fun tamperedPacketIdFailsGcmAuthentication() {
        val kp = testKeyPair()
        val bundle = EnvelopeCrypto.PublicKeyBundle(
            "rk-unit-02",
            EnvelopeCrypto.SCHEME_NAME,
            Base64.getEncoder().encodeToString(kp.public.encoded),
            ""
        )
        val inner = InnerEmergencyPayload(
            riderLabel = "Rider",
            deviceLabel = "OnePlus Nord",
            alertType = "manual_sos",
            locationName = "Loc",
            corridor = "Demo",
            latitude = 12.99,
            longitude = 80.23,
            locationAccuracyM = 5.0,
            locationStatus = "locked",
            severity = "Critical",
            alertSource = "Test",
            inferenceSource = "manual_sos",
            clientTimestamp = "2026-12-26T00:00:00Z"
        )
        val env = EnvelopeCrypto.sealEnvelope("PKT-REAL", inner, bundle)

        val oaep = OAEPParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA256, PSource.PSpecified.DEFAULT)
        val rsa = Cipher.getInstance("RSA/ECB/OAEPPadding")
        rsa.init(Cipher.DECRYPT_MODE, kp.private, oaep)
        val aesKeyBytes = rsa.doFinal(Base64.getDecoder().decode(env.encryptedKeyB64))

        val aes = Cipher.getInstance("AES/GCM/NoPadding")
        aes.init(
            Cipher.DECRYPT_MODE,
            SecretKeySpec(aesKeyBytes, "AES"),
            GCMParameterSpec(128, Base64.getDecoder().decode(env.ivB64))
        )
        // Wrong AAD must throw AEADBadTagException!
        aes.updateAAD("PKT-TAMPERED".toByteArray(StandardCharsets.UTF_8))
        aes.doFinal(Base64.getDecoder().decode(env.ciphertextB64))
    }
}
