package com.example.ridealert.domain.detection

/**
 * Episode-based eye closure analyzer.
 * Fixes forked-repo bugs:
 *  - Emits WARNING once per closure episode (never every frame).
 *  - Distinguishes NoFaceDetected from EyesOpen (never resets closure timer or dismisses CRITICAL alarm).
 *  - Requires sustained eyes-open duration before clearing an active closure episode.
 */
class EyeClosureAnalyzer(
    private val config: DetectionConfig = DetectionConfig(),
    private val clock: Clock = Clock { System.currentTimeMillis() }
) {
    private var closureStartedAt: Long? = null
    private var openStartedAt: Long? = null
    private var warningEmitted: Boolean = false
    private var lastMicrosleepAt: Long? = null

    var isEyesClosed: Boolean = false
        private set

    var isFaceVisible: Boolean = false
        private set

    var hasSustainedOpen: Boolean = false
        private set

    fun analyze(sample: FaceSample): DetectionSignal? {
        val now = clock.nowMillis()
        return when (sample) {
            is FaceSample.NoFaceDetected -> {
                isFaceVisible = false
                hasSustainedOpen = false
                openStartedAt = null
                // Do NOT treat missing face as eyes open or cancel an active closure episode.
                null
            }

            is FaceSample.FaceMetrics -> {
                isFaceVisible = true
                val left = sample.leftEyeOpenProb
                val right = sample.rightEyeOpenProb
                if (left == null || right == null) {
                    openStartedAt = null
                    return null
                }

                val closed = left < config.eyeClosedThreshold && right < config.eyeClosedThreshold
                val closureScore = (1.0 - ((left + right) / 2.0)).coerceIn(0.0, 1.0)

                if (closed) {
                    isEyesClosed = true
                    hasSustainedOpen = false
                    openStartedAt = null
                    val start = closureStartedAt ?: now.also { closureStartedAt = it }
                    val duration = now - start

                    if (duration >= config.microsleepClosureMs) {
                        val lastMicro = lastMicrosleepAt
                        if (lastMicro == null || now - lastMicro >= config.microsleepCooldownMs) {
                            lastMicrosleepAt = now
                            DetectionSignal(PrimarySignal.FACIAL, FatigueLevel.CRITICAL, closureScore, "MICROSLEEP")
                        } else {
                            null
                        }
                    } else if (duration >= config.warningClosureMs && !warningEmitted) {
                        warningEmitted = true
                        DetectionSignal(PrimarySignal.FACIAL, FatigueLevel.WARNING, closureScore, "PROLONGED_CLOSURE")
                    } else {
                        null
                    }
                } else {
                    isEyesClosed = false
                    val openStart = openStartedAt ?: now.also { openStartedAt = it }
                    if (now - openStart >= config.sustainedOpenToClearMs) {
                        closureStartedAt = null
                        warningEmitted = false
                        hasSustainedOpen = true
                    }
                    null
                }
            }
        }
    }

    fun reset() {
        closureStartedAt = null
        openStartedAt = null
        warningEmitted = false
        lastMicrosleepAt = null
        isEyesClosed = false
        isFaceVisible = false
        hasSustainedOpen = false
    }
}
