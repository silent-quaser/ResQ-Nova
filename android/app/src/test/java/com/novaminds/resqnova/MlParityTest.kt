package com.novaminds.resqnova

import com.google.gson.Gson
import com.novaminds.resqnova.ml.InferenceSource
import com.novaminds.resqnova.ml.JsonCrashClassifier
import com.novaminds.resqnova.ml.RawSensorSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

/**
 * Verifies byte-accurate mathematical parity between Android Kotlin `JsonCrashClassifier`
 * and Python `backend/app/services/ml_service.py` on identical 14-feature input vectors.
 */
class MlParityTest {

    data class ParityFile(
        val model_name: String,
        val vectors: List<ParityVector>
    )

    data class ParityVector(
        val name: String,
        val feature_order: List<String>,
        val feature_vector: List<Double>,
        val expected_class: String,
        val expected_severity: String,
        val expected_confidence: Double,
        val expected_probabilities: Map<String, Double>
    )

    private fun loadClassifier(): JsonCrashClassifier {
        val modelFile = listOf(
            File("src/main/assets/crash_severity_model.json"),
            File("android/app/src/main/assets/crash_severity_model.json")
        ).firstOrNull { it.exists() }
            ?: error("crash_severity_model.json not found in test working directory")
        return JsonCrashClassifier.fromJson(modelFile.readText(Charsets.UTF_8))
    }

    private fun loadVectors(): ParityFile {
        val raw = javaClass.classLoader!!.getResourceAsStream("ml_parity_vectors.json")
            ?.bufferedReader()?.use { it.readText() }
            ?: error("ml_parity_vectors.json resource missing")
        return Gson().fromJson(raw, ParityFile::class.java)
    }

    @Test
    fun kotlinMatchesPythonInferenceAcrossAllReferenceVectors() {
        val classifier = loadClassifier()
        val parity = loadVectors()
        assertTrue("Model must be loaded", classifier.isModelLoaded)
        assertEquals(parity.model_name, classifier.modelName)

        for (v in parity.vectors) {
            assertEquals("Feature order mismatch for ${v.name}", JsonCrashClassifier.FEATURE_ORDER, v.feature_order)
            val result = classifier.classify(
                v.feature_vector.toDoubleArray(),
                sourceIfModelUsed = InferenceSource.TRAINED_JSON_MODEL_REPLAYED_SAMPLE
            )
            assertEquals("Class mismatch for ${v.name}", v.expected_class, result.predictedClass)
            assertEquals("Severity mismatch for ${v.name}", v.expected_severity, result.estimatedSeverity)
            assertTrue(
                "Confidence mismatch for ${v.name}: expected ${v.expected_confidence}, got ${result.confidence}",
                abs(v.expected_confidence - result.confidence) <= 1e-4
            )
            for ((cls, expProb) in v.expected_probabilities) {
                val actualProb = result.classProbabilities[cls] ?: -1.0
                assertTrue(
                    "Prob mismatch for ${v.name} [$cls]: expected $expProb, got $actualProb",
                    abs(expProb - actualProb) <= 1e-4
                )
            }
        }
    }

    @Test
    fun missingSensorSnapshotRefusesToInventDefaults() {
        val incomplete = RawSensorSnapshot(accelX = 1.0, accelY = 0.0, accelZ = 9.81)
        assertNull(incomplete.toFeatureVectorOrNull())
        val missing = incomplete.missingFeatures()
        assertTrue("gyroscope" in missing)
        assertTrue("gps_speed" in missing)
    }

    @Test
    fun unitConversionsMatchExpectedScale() {
        assertEquals(180.0, RawSensorSnapshot.radPerSecToDegPerSec(Math.PI), 1e-6)
        assertEquals(36.0, RawSensorSnapshot.metersPerSecToKmh(10.0), 1e-6)
    }
}
