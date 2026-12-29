package com.example.ridealert.domain.detection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DetectionEngineTest {

    @Test
    fun eyeClosure_emitsSingleWarningPerEpisodeThenMicrosleep() {
        var now = 1_000L
        val analyzer = EyeClosureAnalyzer(clock = Clock { now })

        // Eyes close at t=1000
        assertNull(analyzer.analyze(FaceSample.FaceMetrics(0.1f, 0.1f)))

        // Still closed at t=1500 (under 1s warning)
        now = 1_500L
        assertNull(analyzer.analyze(FaceSample.FaceMetrics(0.1f, 0.1f)))

        // Crosses 1s -> emits exactly ONE WARNING
        now = 2_100L
        val warning = analyzer.analyze(FaceSample.FaceMetrics(0.1f, 0.1f))
        assertNotNull(warning)
        assertEquals(FatigueLevel.WARNING, warning?.severity)

        // Subsequent frames in same closure episode MUST NOT spam warnings
        now = 2_200L
        assertNull(analyzer.analyze(FaceSample.FaceMetrics(0.1f, 0.1f)))
        now = 2_500L
        assertNull(analyzer.analyze(FaceSample.FaceMetrics(0.1f, 0.1f)))

        // Crosses 2s -> emits CRITICAL microsleep
        now = 3_100L
        val critical = analyzer.analyze(FaceSample.FaceMetrics(0.05f, 0.05f))
        assertNotNull(critical)
        assertEquals(FatigueLevel.CRITICAL, critical?.severity)
        assertEquals("MICROSLEEP", critical?.reason)
    }

    @Test
    fun eyeClosure_noFaceDetectedDoesNotResetClosureOrMarkSustainedOpen() {
        var now = 0L
        val analyzer = EyeClosureAnalyzer(clock = Clock { now })

        analyzer.analyze(FaceSample.FaceMetrics(0.1f, 0.1f))
        now = 1_200L
        assertEquals(FatigueLevel.WARNING, analyzer.analyze(FaceSample.FaceMetrics(0.1f, 0.1f))?.severity)

        // Driver head drops out of frame
        now = 1_600L
        assertNull(analyzer.analyze(FaceSample.NoFaceDetected))
        assertFalse(analyzer.isFaceVisible)
        assertFalse(analyzer.hasSustainedOpen)

        // Still counts toward microsleep once face reappears briefly closed
        now = 2_200L
        assertEquals(FatigueLevel.CRITICAL, analyzer.analyze(FaceSample.FaceMetrics(0.1f, 0.1f))?.severity)
    }

    @Test
    fun driftAnalyzer_classifiesSeverityAndRespectsDebounce() {
        var now = 10_000L
        val analyzer = DriftAnalyzer(clock = Clock { now })

        // Normal gravity noise ignored
        assertNull(analyzer.analyze(ImuSample(0f, 9.8f, 0.2f, 0f, 0f)))

        // Harsh brake -> WARNING
        now = 12_500L
        val warn = analyzer.analyze(ImuSample(16.0f, 0f, 0f, 0f, 0f))
        assertEquals(FatigueLevel.WARNING, warn?.severity)

        // Another WARNING within 2s debounce -> suppressed
        now = 13_000L
        assertNull(analyzer.analyze(ImuSample(17.0f, 0f, 0f, 0f, 0f)))

        // CRITICAL impact during WARNING debounce -> MUST preempt immediately
        now = 13_200L
        val crit = analyzer.analyze(ImuSample(30.0f, 0f, 0f, 0f, 0f))
        assertEquals(FatigueLevel.CRITICAL, crit?.severity)
        assertEquals("IMPACT_OR_FALL", crit?.reason)

        // Duplicate CRITICAL within debounce -> suppressed
        now = 13_500L
        assertNull(analyzer.analyze(ImuSample(30.0f, 0f, 0f, 0f, 0f)))
    }

    @Test
    fun fusionEngine_switchesToMotionPrimaryInLowLightAndRequiresManualCriticalAck() {
        var now = 0L
        val engine = FatigueFusionEngine(clock = Clock { now })

        // Low-light mode switches primary signal to MOTION
        engine.onLightConditionChanged(LightCondition.LOW)
        val afterWarn = engine.ingest(DetectionSignal(PrimarySignal.FACIAL, FatigueLevel.WARNING, 0.8, "PROLONGED_CLOSURE"))
        assertEquals(FatigueLevel.WARNING, afterWarn.level)
        assertEquals(PrimarySignal.MOTION, afterWarn.primarySignal)

        // 3 distinct warning episodes escalate to CRITICAL requiring manual ack
        now = 5_000L
        engine.ingest(DetectionSignal(PrimarySignal.MOTION, FatigueLevel.WARNING, 0.6, "SHARP_CORRECTION"))
        assertEquals(PrimarySignal.BOTH, engine.state.primarySignal)

        now = 8_000L
        val escalated = engine.ingest(DetectionSignal(PrimarySignal.MOTION, FatigueLevel.WARNING, 0.7, "HARSH_BRAKE"))
        assertEquals(FatigueLevel.CRITICAL, escalated.level)
        assertTrue(escalated.alarmRequiresManualAck)

        // Sustained eyes open MUST NOT auto-dismiss CRITICAL alarm
        engine.onSustainedEyesOpen()
        assertEquals(FatigueLevel.CRITICAL, engine.state.level)

        // Explicit manual ack clears it
        val cleared = engine.acknowledgeCriticalAlarm()
        assertEquals(FatigueLevel.NORMAL, cleared.level)
        assertFalse(cleared.alarmRequiresManualAck)
    }
}
