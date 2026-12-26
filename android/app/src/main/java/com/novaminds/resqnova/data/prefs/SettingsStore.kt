package com.novaminds.resqnova.data.prefs

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.novaminds.resqnova.crypto.EnvelopeCrypto

/**
 * Local settings store (backend URL presets, rider display label, volunteer relay opt-in,
 * and cached backend public key ONLY — never private keys or backend signing secrets).
 */
class SettingsStore(private val context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("resqnova_settings", Context.MODE_PRIVATE)
    private val gson = Gson()

    companion object {
        const val URL_EMULATOR = "http://10.0.2.2:8000"
        const val URL_LAN_EXAMPLE = "http://192.168.1.100:8000"
        const val URL_HTTPS_DEPLOY = "https://resqnova-1.onrender.com"

        private const val KEY_BASE_URL = "base_url"
        private const val KEY_RIDER_LABEL = "rider_label"
        private const val KEY_DEVICE_LABEL = "device_label"
        private const val KEY_VOLUNTEER_RELAY = "volunteer_relay_opt_in"
        private const val KEY_PUBLIC_KEY_JSON = "cached_public_key_json"
        private const val KEY_MAX_HOPS = "max_hops"
        private const val KEY_TTL_SECONDS = "ttl_seconds"
    }

    var baseUrl: String
        get() = prefs.getString(KEY_BASE_URL, URL_EMULATOR)?.trimEnd('/') ?: URL_EMULATOR
        set(value) = prefs.edit().putString(KEY_BASE_URL, value.trim().trimEnd('/')).apply()

    var riderLabel: String
        get() = prefs.getString(KEY_RIDER_LABEL, "Demo Rider") ?: "Demo Rider"
        set(value) = prefs.edit().putString(KEY_RIDER_LABEL, value.trim().ifBlank { "Demo Rider" }).apply()

    var deviceLabel: String
        get() = prefs.getString(KEY_DEVICE_LABEL, android.os.Build.MODEL ?: "Android Phone") ?: "Android Phone"
        set(value) = prefs.edit().putString(KEY_DEVICE_LABEL, value.trim().ifBlank { "Android Phone" }).apply()

    var volunteerRelayEnabled: Boolean
        get() = prefs.getBoolean(KEY_VOLUNTEER_RELAY, false)
        set(value) = prefs.edit().putBoolean(KEY_VOLUNTEER_RELAY, value).apply()

    var maxHops: Int
        get() = prefs.getInt(KEY_MAX_HOPS, 5).coerceIn(1, 8)
        set(value) = prefs.edit().putInt(KEY_MAX_HOPS, value.coerceIn(1, 8)).apply()

    var ttlSeconds: Int
        get() = prefs.getInt(KEY_TTL_SECONDS, 3600).coerceIn(60, 86400)
        set(value) = prefs.edit().putInt(KEY_TTL_SECONDS, value.coerceIn(60, 86400)).apply()

    fun savePublicKey(bundle: EnvelopeCrypto.PublicKeyBundle) {
        val map = mapOf(
            "key_id" to bundle.keyId,
            "scheme" to bundle.scheme,
            "public_key_spki_b64" to bundle.spkiBase64,
            "public_key_pem" to bundle.pem
        )
        prefs.edit().putString(KEY_PUBLIC_KEY_JSON, gson.toJson(map)).apply()
    }

    /**
     * Load cached server public key, or fall back to the bundled demo PUBLIC key asset.
     */
    fun getPublicKeyBundle(): EnvelopeCrypto.PublicKeyBundle? {
        val cached = prefs.getString(KEY_PUBLIC_KEY_JSON, null)
        if (!cached.isNullOrBlank()) {
            parseBundleJson(cached)?.let { return it }
        }
        return try {
            val assetText = context.assets.open("relay_public_key.json").bufferedReader().use { it.readText() }
            parseBundleJson(assetText)
        } catch (_: Exception) {
            null
        }
    }

    private fun parseBundleJson(raw: String): EnvelopeCrypto.PublicKeyBundle? = try {
        @Suppress("UNCHECKED_CAST")
        val map = gson.fromJson(raw, Map::class.java) as? Map<String, Any?> ?: return null
        val keyId = map["key_id"]?.toString() ?: return null
        val scheme = map["scheme"]?.toString() ?: EnvelopeCrypto.SCHEME_NAME
        val spki = map["public_key_spki_b64"]?.toString() ?: return null
        val pem = map["public_key_pem"]?.toString() ?: ""
        EnvelopeCrypto.PublicKeyBundle(keyId, scheme, spki, pem)
    } catch (_: Exception) {
        null
    }
}
