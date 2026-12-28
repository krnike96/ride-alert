package com.example.ridealert.domain.detection

class LightConditionClassifier(private val config: DetectionConfig = DetectionConfig()) {

    var current: LightCondition = LightCondition.NORMAL
        private set

    fun onAmbientLux(lux: Float): LightCondition {
        current = if (lux <= config.lowLightLuxThreshold) LightCondition.LOW else LightCondition.NORMAL
        return current
    }

    fun onFrameLuminance(avgLuma: Float): LightCondition {
        current = if (avgLuma <= config.lowLightLuminanceThreshold) LightCondition.LOW else LightCondition.NORMAL
        return current
    }
}
