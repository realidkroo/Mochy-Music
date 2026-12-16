package com.mochyy.mochymusic.ui.player

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.sqrt

class MotionGestureController(
    context: Context,
    private val onShakeSkipNext: () -> Unit,
    private val onFlipDownPause: () -> Unit
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private var lastShakeTime = 0L
    private var wasFaceDown = false

    fun start() {
        accelerometer?.let {
            sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
        }
    }

    fun stop() {
        sensorManager?.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent?) {
        val values = event?.values ?: return
        val x = values[0]
        val y = values[1]
        val z = values[2]

        // 1. Shake-to-Skip detection (> 2.4G spike)
        val gForce = sqrt(x * x + y * y + z * z) / SensorManager.GRAVITY_EARTH
        val now = System.currentTimeMillis()
        if (gForce > 2.4f && now - lastShakeTime > 1200L) {
            lastShakeTime = now
            onShakeSkipNext()
        }

        // 2. Face-Down Flip-to-Pause detection
        val isFaceDown = z < -8.5f
        if (isFaceDown && !wasFaceDown) {
            wasFaceDown = true
            onFlipDownPause()
        } else if (z > -4.0f) {
            wasFaceDown = false
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}
