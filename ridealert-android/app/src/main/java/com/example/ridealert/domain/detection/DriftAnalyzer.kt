package com.example.ridealert.domain.detection

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Pure IMU analyzer emitting numeric driftScore [0.0..1.0] and explicit severity.
 */
class DriftAnalyzer(
    private val config: DetectionConfig = DetectionConfig(),
    private val clock: Clock = Clock { System.currentTimeMillis() }
) {
    private var lastGyroX: Float? = null
    private var lastGyroY: Float? = null
    private var lastEmitAt: Long = Long.MIN_VALUE / 2
    private var lastEmitSeverity: FatigueLevel = FatigueLevel.NORMAL

    fun analyze(sample: ImuSample): DetectionSignal? {
        val now = clock.nowMillis()
        val prevX = lastGyroX
        val prevY = lastGyroY
        lastGyroX = sample.gyroX
        lastGyroY = sample.gyroY

        val gForce = sqrt(
            (sample.accelX * sample.accelX + sample.accelY * sample.accelY + sample.accelZ * sample.accelZ).toDouble()
        ).toFloat()

        val maxGyroDelta = if (prevX != null && prevY != null) {
            maxOf(abs(sample.gyroX - prevX), abs(sample.gyroY - prevY))
        } else {
            0f
        }

        val signal = when {
            gForce >= config.accelCriticalGForce -> {
                val score = normalize(gForce, config.accelWarningGForce, config.accelCriticalGForce)
                DetectionSignal(PrimarySignal.MOTION, FatigueLevel.CRITICAL, score, "IMPACT_OR_FALL")
            }

            maxGyroDelta >= config.gyroCriticalDelta -> {
                val score = normalize(maxGyroDelta, config.gyroWarningDelta, config.gyroCriticalDelta)
                DetectionSignal(PrimarySignal.MOTION, FatigueLevel.CRITICAL, score, "EXTREME_SWERVE")
            }

            gForce >= config.accelWarningGForce -> {
                val score = normalize(gForce, config.accelWarningGForce, config.accelCriticalGForce)
                DetectionSignal(PrimarySignal.MOTION, FatigueLevel.WARNING, score, "HARSH_BRAKE_OR_BUMP")
            }

            maxGyroDelta >= config.gyroWarningDelta -> {
                val score = normalize(maxGyroDelta, config.gyroWarningDelta, config.gyroCriticalDelta)
                DetectionSignal(PrimarySignal.MOTION, FatigueLevel.WARNING, score, "SHARP_CORRECTION")
            }

            else -> null
        } ?: return null

        val inDebounce = (now - lastEmitAt) < config.motionDebounceMs
        // CRITICAL always preempts an active WARNING debounce window.
        if (inDebounce && !(signal.severity == FatigueLevel.CRITICAL && lastEmitSeverity != FatigueLevel.CRITICAL)) {
            return null
        }

        lastEmitAt = now
        lastEmitSeverity = signal.severity
        return signal
    }

    private fun normalize(value: Float, low: Float, high: Float): Double {
        if (high <= low) return 1.0
        return ((value - low) / (high - low)).toDouble().coerceIn(0.3, 1.0)
    }

    fun reset() {
        lastGyroX = null
        lastGyroY = null
        lastEmitAt = Long.MIN_VALUE / 2
        lastEmitSeverity = FatigueLevel.NORMAL
    }
}
