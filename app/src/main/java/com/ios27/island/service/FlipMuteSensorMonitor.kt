package com.ios27.island.service

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock

/** Motion observer that is active only while a call/notification alert is visible. */
class FlipMuteSensorMonitor(context: Context, private val onFlipped: () -> Unit) : SensorEventListener {
    private val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val proximity = manager.getDefaultSensor(Sensor.TYPE_PROXIMITY)
    private val accelerometer = manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private var near = false
    private var lastTrigger = 0L
    var isRunning: Boolean = false
        private set

    fun start() {
        if (isRunning) return
        val p = proximity ?: return
        val a = accelerometer ?: return
        near = false
        manager.registerListener(this, p, SensorManager.SENSOR_DELAY_UI)
        manager.registerListener(this, a, SensorManager.SENSOR_DELAY_UI)
        isRunning = true
    }

    fun stop() {
        if (!isRunning) return
        manager.unregisterListener(this)
        isRunning = false
        near = false
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_PROXIMITY -> near = event.values.firstOrNull()?.let { it < event.sensor.maximumRange } ?: false
            Sensor.TYPE_ACCELEROMETER -> {
                val z = event.values.getOrNull(2) ?: 0f
                val now = SystemClock.elapsedRealtime()
                if (near && z < -8.5f && now - lastTrigger > 3_000L) {
                    lastTrigger = now
                    onFlipped()
                }
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
