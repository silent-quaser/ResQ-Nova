package com.novaminds.resqnova.crypto

import com.google.gson.Gson
import com.novaminds.resqnova.relay.InnerEmergencyPayload
import com.novaminds.resqnova.relay.RelayEnvelope
import java.nio.charset.StandardCharsets
import java.security.KeyFactory
import java.security.PublicKey
import java.security.SecureRandom
import java.security.spec.MGF1ParameterSpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.OAEPParameterSpec
import javax.crypto.spec.PSource

/**
 * Public-key hybrid encryption (RSA-OAEP-SHA256 + AES-256-GCM) for offline P2P relay.
 *
 * Security guarantees:
 * - Only the backend's RSA-2048 SPKI PUBLIC key is ever stored on Android.
 * - Zero backend private keys or HMAC signing secrets exist in this APK.
 * - Relay peers (Phone B) see only minimal routing metadata and opaque ciphertext.
 * - AES-GCM AAD binds the ciphertext to `packetId` to prevent replay/substitution tampering.
 */
object EnvelopeCrypto {
    const val SCHEME_NAME = "RSA-OAEP-256+AES-256-GCM"
    private const val GCM_IV_BYTES = 12
    private const val GCM_TAG_BITS = 128
    private const val AES_KEY_BITS = 256

    private val gson = Gson()
    private val secureRandom = SecureRandom()

    data class PublicKeyBundle(
        val keyId: String,
        val scheme: String,
        val spkiBase64: String,
        val pem: String
    )

    fun parsePublicKey(spkiBase64: String): PublicKey {
        val der = Base64.getDecoder().decode(spkiBase64.trim())
        val spec = X509EncodedKeySpec(der)
        return KeyFactory.getInstance("RSA").generatePublic(spec)
    }

    fun extractSpkiFromPem(pem: String): String {
        return pem
            .replace("-----BEGIN PUBLIC KEY-----", "")
            .replace("-----END PUBLIC KEY-----", "")
            .replace("\\s+".toRegex(), "")
    }

    /**
     * Seal an emergency payload into an opaque RelayEnvelope readable ONLY by the backend.
     */
    fun sealEnvelope(
        packetId: String,
        inner: InnerEmergencyPayload,
        publicKeyBundle: PublicKeyBundle,
        maxHops: Int = 5,
        ttlSeconds: Int = 3600,
        createdAtMs: Long = System.currentTimeMillis(),
        originDeviceLabel: String = "Phone A (Rider)",
        isSimulated: Boolean = false
    ): RelayEnvelope {
        val pubKey = parsePublicKey(publicKeyBundle.spkiBase64)

        // Generate fresh ephemeral AES-256 key & 96-bit GCM IV per packet
        val keyGen = KeyGenerator.getInstance("AES")
        keyGen.init(AES_KEY_BITS, secureRandom)
        val aesKey: SecretKey = keyGen.generateKey()

        val iv = ByteArray(GCM_IV_BYTES)
        secureRandom.nextBytes(iv)

        val plaintext = gson.toJson(inner).toByteArray(StandardCharsets.UTF_8)
        val aesCipher = Cipher.getInstance("AES/GCM/NoPadding")
        aesCipher.init(Cipher.ENCRYPT_MODE, aesKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        aesCipher.updateAAD(packetId.toByteArray(StandardCharsets.UTF_8))
        val ciphertext = aesCipher.doFinal(plaintext)

        // Wrap AES key with backend RSA-2048 OAEP-SHA256
        val oaepSpec = OAEPParameterSpec(
            "SHA-256",
            "MGF1",
            MGF1ParameterSpec.SHA256,
            PSource.PSpecified.DEFAULT
        )
        val rsaCipher = Cipher.getInstance("RSA/ECB/OAEPPadding")
        rsaCipher.init(Cipher.ENCRYPT_MODE, pubKey, oaepSpec)
        val encryptedKey = rsaCipher.doFinal(aesKey.encoded)

        val enc = Base64.getEncoder()
        return RelayEnvelope(
            packetId = packetId,
            scheme = SCHEME_NAME,
            keyId = publicKeyBundle.keyId,
            encryptedKeyB64 = enc.encodeToString(encryptedKey),
            ivB64 = enc.encodeToString(iv),
            ciphertextB64 = enc.encodeToString(ciphertext),
            hopCount = 0,
            maxHops = maxHops,
            ttlSeconds = ttlSeconds,
            createdAtMs = createdAtMs,
            expiresAtMs = createdAtMs + ttlSeconds * 1000L,
            relayNodePath = listOf(originDeviceLabel),
            transport = "Google Nearby Connections (P2P)",
            isSimulated = isSimulated
        )
    }
}
