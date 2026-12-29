package com.example.ridealert.platform.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.example.ridealert.domain.detection.ImuSample
import com.example.ridealert.domain.detection.LightCondition
import com.example.ridealert.domain.detection.LightConditionClassifier

class MotionAndLightSensorSource(
    context: Context,
    private val lightClassifier: LightConditionClassifier,
    private val onImuSample: (ImuSample) -> Unit,
    private val onLightChanged: (LightCondition) -> Unit
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val gyroscope = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
    private val lightSensor = sensorManager.getDefaultSensor(Sensor.TYPE_LIGHT)

    val hasLightSensor: Boolean
        get() = lightSensor != null

    private var ax = 0f
    private var ay = 0f
    private var az = 0f
    private var gx = 0f
    private var gy = 0f
    private var lastLightCondition: LightCondition? = null

    fun start() {
        accelerometer?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
        gyroscope?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
        lightSensor?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
    }

    fun stop() {
        sensorManager.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_ACCELEROMETER -> {
                ax = event.values[0]
                ay = event.values[1]
                az = event.values[2]
                onImuSample(ImuSample(ax, ay, az, gx, gy))
            }

            Sensor.TYPE_GYROSCOPE -> {
                gx = event.values[0]
                gy = event.values[1]
                onImuSample(ImuSample(ax, ay, az, gx, gy))
            }

            Sensor.TYPE_LIGHT -> {
                val next = lightClassifier.onAmbientLux(event.values[0])
                if (next != lastLightCondition) {
                    lastLightCondition = next
                    onLightChanged(next)
                }
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
