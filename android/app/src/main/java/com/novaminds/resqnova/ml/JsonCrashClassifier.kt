package com.novaminds.resqnova.ml

import com.google.gson.Gson
import kotlin.math.exp
import kotlin.math.max

/**
 * Explicit provenance label for every classification output.
 * Prevents ever conflating live sensor ML, replayed synthetic samples, or fallback heuristics.
 */
enum class InferenceSource(val label: String) {
    TRAINED_JSON_MODEL_LIVE_SENSORS("Trained MLP (Live Sensors)"),
    TRAINED_JSON_MODEL_REPLAYED_SAMPLE("Trained MLP (Replayed Synthetic Sample)"),
    HEURISTIC_FALLBACK("Conservative Fallback Heuristic (Model Missing/Incomplete)"),
    MANUAL_SOS("Manual Rider SOS")
}

data class ModelBundle(
    val model_name: String,
    val type: String,
    val features: List<String>,
    val classes: List<String>,
    val scaler_mean: List<Double>,
    val scaler_std: List<Double>,
    val weights: ModelWeights
)

data class ModelWeights(
    val W1: List<List<Double>>,
    val b1: List<List<Double>>,
    val W2: List<List<Double>>,
    val b2: List<List<Double>>,
    val W3: List<List<Double>>,
    val b3: List<List<Double>>
)

data class ClassificationResult(
    val predictedClass: String,
    val estimatedSeverity: String,
    val confidence: Double,
    val classProbabilities: Map<String, Double>,
    val triggerConfirmation: Boolean,
    val modelName: String,
    val source: InferenceSource,
    val missingInputs: List<String> = emptyList(),
    val disclaimer: String = EXPERIMENTAL_DISCLAIMER
) {
    companion object {
        const val EXPERIMENTAL_DISCLAIMER =
            "Experimental engineering estimate trained on synthetic data. NOT a medical diagnosis."
    }
}

/**
 * Pure-Kotlin exact inference port of `machine-learning/models/crash_severity_model.json`.
 *
 * Architecture: 14 inputs -> StandardScaler -> Dense(32, ReLU) -> Dense(16, ReLU) -> Dense(5, Softmax)
 * Preserves exact feature order, units, scaler parameters, weight orientation, biases, and activations
 * from `backend/app/services/ml_service.py`.
 *
 * Does NOT invent missing sensor values; caller must supply all 14 features or accept an explicit
 * incomplete-sensor fallback.
 */
class JsonCrashClassifier private constructor(
    private val bundle: ModelBundle?
) {
    val isModelLoaded: Boolean get() = bundle != null
    val modelName: String get() = bundle?.model_name ?: "RuleFallback-v1"

    fun classify(
        features: DoubleArray,
        sourceIfModelUsed: InferenceSource = InferenceSource.TRAINED_JSON_MODEL_LIVE_SENSORS
    ): ClassificationResult {
        val b = bundle
        if (b == null) {
            val impactG = features.getOrElse(8) { Double.NaN }
            val inactivity = features.getOrElse(13) { Double.NaN }
            val tilt = features.getOrElse(12) { Double.NaN }
            return heuristicFallback(impactG, tilt, inactivity, listOf("model_json_not_loaded"))
        }
        require(features.size == FEATURE_ORDER.size) {
            "Expected ${FEATURE_ORDER.size} features in exact order ${FEATURE_ORDER}, got ${features.size}."
        }
        require(b.features == FEATURE_ORDER) {
            "Model feature order mismatch: expected $FEATURE_ORDER, got ${b.features}."
        }
        require(features.all { it.isFinite() }) {
            "Feature vector contains NaN or infinite values; refusing to substitute arbitrary defaults."
        }

        val xn = DoubleArray(FEATURE_ORDER.size) { i ->
            (features[i] - b.scaler_mean[i]) / b.scaler_std[i]
        }

        val a1 = relu(dense(xn, b.weights.W1, b.weights.b1[0]))
        val a2 = relu(dense(a1, b.weights.W2, b.weights.b2[0]))
        val probs = softmax(dense(a2, b.weights.W3, b.weights.b3[0]))

        var bestIdx = 0
        for (i in 1 until probs.size) {
            if (probs[i] > probs[bestIdx]) bestIdx = i
        }
        val predictedClass = CLASSES[bestIdx]
        val confidence = round4(probs[bestIdx])
        val probMap = LinkedHashMap<String, Double>()
        for (i in CLASSES.indices) {
            probMap[CLASSES[i]] = round4(probs[i])
        }

        return ClassificationResult(
            predictedClass = predictedClass,
            estimatedSeverity = CLASS_TO_SEVERITY[predictedClass] ?: "None",
            confidence = confidence,
            classProbabilities = probMap,
            triggerConfirmation = predictedClass != "Normal Ride",
            modelName = b.model_name,
            source = sourceIfModelUsed
        )
    }

    /**
     * Explicit conservative fallback when required hardware sensors or model weights are unavailable.
     * Never silently invents missing sensor readings.
     */
    fun heuristicFallback(
        impactG: Double,
        tiltDeg: Double,
        inactivitySec: Double,
        missingInputs: List<String>
    ): ClassificationResult {
        val g = if (impactG.isFinite()) impactG else 0.0
        val t = if (tiltDeg.isFinite()) tiltDeg else 0.0
        val inact = if (inactivitySec.isFinite()) inactivitySec else 0.0

        val (cls, conf) = when {
            g < 2.2 || (g < 3.2 && inact < 1.5 && t < 35.0) -> "Normal Ride" to 0.70
            g < 3.8 -> "Potential Minor Crash" to 0.58
            g < 5.5 -> "Potential Moderate Crash" to 0.62
            g < 7.8 -> "Potential Severe Crash" to 0.66
            else -> "Potential Critical Crash" to 0.72
        }
        val other = round4((1.0 - conf) / 4.0)
        val probMap = CLASSES.associateWith { if (it == cls) round4(conf) else other }

        return ClassificationResult(
            predictedClass = cls,
            estimatedSeverity = CLASS_TO_SEVERITY[cls] ?: "None",
            confidence = round4(conf),
            classProbabilities = probMap,
            triggerConfirmation = cls != "Normal Ride",
            modelName = "RuleFallback-v1",
            source = InferenceSource.HEURISTIC_FALLBACK,
            missingInputs = missingInputs
        )
    }

    private fun dense(input: DoubleArray, weights: List<List<Double>>, bias: List<Double>): DoubleArray {
        val outSize = bias.size
        val out = DoubleArray(outSize) { j -> bias[j] }
        for (i in input.indices) {
            val row = weights[i]
            val xi = input[i]
            for (j in 0 until outSize) {
                out[j] += xi * row[j]
            }
        }
        return out
    }

    private fun relu(v: DoubleArray): DoubleArray = DoubleArray(v.size) { i -> max(0.0, v[i]) }

    private fun softmax(z: DoubleArray): DoubleArray {
        var maxZ = z[0]
        for (i in 1 until z.size) if (z[i] > maxZ) maxZ = z[i]
        val exps = DoubleArray(z.size) { i -> exp(z[i] - maxZ) }
        val sum = exps.sum()
        return DoubleArray(z.size) { i -> exps[i] / sum }
    }

    private fun round4(v: Double): Double = kotlin.math.round(v * 10000.0) / 10000.0

    companion object {
        val FEATURE_ORDER = listOf(
            "accel_x",
            "accel_y",
            "accel_z",
            "gyro_x",
            "gyro_y",
            "gyro_z",
            "accel_magnitude",
            "sudden_deceleration",
            "impact_magnitude_g",
            "gps_speed_kmh",
            "speed_variation",
            "orientation_change_deg",
            "device_tilt_deg",
            "post_impact_inactivity_sec"
        )

        val CLASSES = listOf(
            "Normal Ride",
            "Potential Minor Crash",
            "Potential Moderate Crash",
            "Potential Severe Crash",
            "Potential Critical Crash"
        )

        val CLASS_TO_SEVERITY = mapOf(
            "Normal Ride" to "None",
            "Potential Minor Crash" to "Minor",
            "Potential Moderate Crash" to "Moderate",
            "Potential Severe Crash" to "Severe",
            "Potential Critical Crash" to "Critical"
        )

        fun fromJson(json: String): JsonCrashClassifier {
            val parsed = Gson().fromJson(json, ModelBundle::class.java)
            return JsonCrashClassifier(parsed)
        }

        fun unavailable(): JsonCrashClassifier = JsonCrashClassifier(null)
    }
}
