package com.example.ridealert.domain.detection

data class FusionState(
    val level: FatigueLevel = FatigueLevel.NORMAL,
    val primarySignal: PrimarySignal = PrimarySignal.FACIAL,
    val lightCondition: LightCondition = LightCondition.NORMAL,
    val warningEpisodes: Int = 0,
    val alarmRequiresManualAck: Boolean = false,
    val lastReason: String? = null
)

/**
 * Graduated dual-signal fusion state machine.
 * In LOW light, MOTION becomes the primary indicator.
 * CRITICAL alarms require explicit driver acknowledgment (never auto-cleared by NoFaceDetected).
 */
class FatigueFusionEngine(
    private val config: DetectionConfig = DetectionConfig(),
    private val clock: Clock = Clock { System.currentTimeMillis() }
) {
    var state: FusionState = FusionState()
        private set

    private var lastSignalAt: Long = clock.nowMillis()
    private var lastFacialWarningAt: Long? = null
    private var lastMotionWarningAt: Long? = null

    @Synchronized
    fun onLightConditionChanged(condition: LightCondition) {
        if (state.lightCondition != condition) {
            state = state.copy(lightCondition = condition)
        }
    }

    @Synchronized
    fun ingest(signal: DetectionSignal): FusionState {
        val now = clock.nowMillis()
        if (now - lastSignalAt > config.resetWindowMs && !state.alarmRequiresManualAck) {
            state = state.copy(level = FatigueLevel.NORMAL, warningEpisodes = 0, lastReason = null)
        }
        lastSignalAt = now

        val effectiveSource = computePrimarySignal(signal.source, now)

        return when (signal.severity) {
            FatigueLevel.NORMAL -> state

            FatigueLevel.WARNING -> {
                val episodes = state.warningEpisodes + 1
                val escalated = episodes >= config.warningEpisodesForCritical
                val nextLevel = if (state.level == FatigueLevel.CRITICAL || escalated) {
                    FatigueLevel.CRITICAL
                } else {
                    FatigueLevel.WARNING
                }
                state = state.copy(
                    level = nextLevel,
                    primarySignal = effectiveSource,
                    warningEpisodes = if (escalated) 0 else episodes,
                    alarmRequiresManualAck = state.alarmRequiresManualAck || nextLevel == FatigueLevel.CRITICAL,
                    lastReason = signal.reason
                )
                state
            }

            FatigueLevel.CRITICAL -> {
                state = state.copy(
                    level = FatigueLevel.CRITICAL,
                    primarySignal = effectiveSource,
                    warningEpisodes = 0,
                    alarmRequiresManualAck = true,
                    lastReason = signal.reason
                )
                state
            }
        }
    }

    @Synchronized
    fun onSustainedEyesOpen(): FusionState {
        // Never silently clear a CRITICAL alarm: driver must acknowledge explicitly.
        if (state.level == FatigueLevel.WARNING && !state.alarmRequiresManualAck) {
            state = state.copy(level = FatigueLevel.NORMAL, lastReason = null)
        }
        return state
    }

    @Synchronized
    fun acknowledgeCriticalAlarm(): FusionState {
        state = state.copy(
            level = FatigueLevel.NORMAL,
            warningEpisodes = 0,
            alarmRequiresManualAck = false,
            lastReason = null
        )
        return state
    }

    private fun computePrimarySignal(source: PrimarySignal, now: Long): PrimarySignal {
        val bothWindowMs = 10_000L
        if (source == PrimarySignal.FACIAL) lastFacialWarningAt = now
        if (source == PrimarySignal.MOTION) lastMotionWarningAt = now

        val facialAt = lastFacialWarningAt
        val motionAt = lastMotionWarningAt
        val recentBoth = facialAt != null && motionAt != null &&
                (now - facialAt <= bothWindowMs) && (now - motionAt <= bothWindowMs)
        return when {
            recentBoth -> PrimarySignal.BOTH
            state.lightCondition == LightCondition.LOW && source == PrimarySignal.FACIAL -> PrimarySignal.MOTION
            else -> source
        }
    }
}
