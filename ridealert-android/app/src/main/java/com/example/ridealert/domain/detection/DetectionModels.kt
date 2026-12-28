package com.example.ridealert.domain.detection

enum class FatigueLevel {
    NORMAL,
    WARNING,
    CRITICAL
}

enum class PrimarySignal {
    FACIAL,
    MOTION,
    BOTH
}

enum class LightCondition {
    NORMAL,
    LOW
}

sealed interface FaceSample {
    data object NoFaceDetected : FaceSample

    data class FaceMetrics(
        val leftEyeOpenProb: Float?,
        val rightEyeOpenProb: Float?,
        val headEulerAngleX: Float? = null,
        val avgFrameLuminance: Float? = null
    ) : FaceSample
}

data class ImuSample(
    val accelX: Float,
    val accelY: Float,
    val accelZ: Float,
    val gyroX: Float,
    val gyroY: Float
)

data class DetectionConfig(
    val eyeClosedThreshold: Float = 0.30f,
    val warningClosureMs: Long = 1_000L,
    val microsleepClosureMs: Long = 2_000L,
    val microsleepCooldownMs: Long = 3_000L,
    val sustainedOpenToClearMs: Long = 500L,
    val warningEpisodesForCritical: Int = 3,
    val resetWindowMs: Long = 5 * 60 * 1_000L,
    val gyroWarningDelta: Float = 2.0f,
    val gyroCriticalDelta: Float = 4.5f,
    val accelWarningGForce: Float = 15.0f,
    val accelCriticalGForce: Float = 24.0f,
    val motionDebounceMs: Long = 2_000L,
    val lowLightLuxThreshold: Float = 15.0f,
    val lowLightLuminanceThreshold: Float = 50.0f
)

data class DetectionSignal(
    val source: PrimarySignal,
    val severity: FatigueLevel,
    val score: Double,
    val reason: String
)

fun interface Clock {
    fun nowMillis(): Long
}
