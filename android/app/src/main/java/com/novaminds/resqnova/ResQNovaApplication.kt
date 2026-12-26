package com.novaminds.resqnova

import android.app.Application
import com.novaminds.resqnova.data.local.ResQNovaDatabase
import com.novaminds.resqnova.data.prefs.SettingsStore
import com.novaminds.resqnova.ml.JsonCrashClassifier
import com.novaminds.resqnova.relay.AlertUploadWorker
import com.novaminds.resqnova.relay.ConnectivityMonitor
import com.novaminds.resqnova.relay.NearbyRelayManager

class ResQNovaApplication : Application() {
    lateinit var database: ResQNovaDatabase
        private set
    lateinit var settings: SettingsStore
        private set
    lateinit var crashClassifier: JsonCrashClassifier
        private set
    lateinit var connectivityMonitor: ConnectivityMonitor
        private set
    lateinit var relayManager: NearbyRelayManager
        private set

    override fun onCreate() {
        super.onCreate()
        database = ResQNovaDatabase.getInstance(this)
        settings = SettingsStore(this)
        crashClassifier = loadCrashClassifier()
        connectivityMonitor = ConnectivityMonitor(this) {
            // Automatically flush offline queue when internet returns!
            AlertUploadWorker.enqueueImmediate(this)
        }.also { it.start() }

        relayManager = NearbyRelayManager(
            context = this,
            dao = database.dao(),
            settings = settings,
            onEnvelopeReceivedFromPeer = { _ ->
                if (connectivityMonitor.refresh()) {
                    AlertUploadWorker.enqueueImmediate(this)
                }
            }
        )
    }

    private fun loadCrashClassifier(): JsonCrashClassifier {
        return try {
            val json = assets.open("crash_severity_model.json").bufferedReader().use { it.readText() }
            JsonCrashClassifier.fromJson(json)
        } catch (_: Exception) {
            JsonCrashClassifier.unavailable()
        }
    }
}
