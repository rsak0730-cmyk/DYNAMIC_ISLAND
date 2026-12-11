package com.ios27.island.service

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale

/** Low-power step-counter sampler; registers only while explicitly enabled and screen-on. */
class StepPaceMonitor(context: Context, private val onUpdate: (steps: Int, walking: Boolean, milestone: Int?) -> Unit) : SensorEventListener {
    private val app = context.applicationContext
    private val manager = app.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val sensor = manager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
    private val preferences = app.getSharedPreferences("step_pace", Context.MODE_PRIVATE)
    private val cadence = ArrayDeque<Long>()
    private var registered = false
    private var previousTotal = -1f
    private var todayDate = todayKey()
    private var todaySteps = 0
    private var moving = false

    fun start(): Boolean {
        if (registered) return true
        if (Build.VERSION.SDK_INT >= 29 && ContextCompat.checkSelfPermission(app, Manifest.permission.ACTIVITY_RECOGNITION) != PackageManager.PERMISSION_GRANTED) return false
        val available = sensor ?: return false
        registered = manager.registerListener(this, available, SensorManager.SENSOR_DELAY_NORMAL)
        return registered
    }

    fun stop() {
        if (!registered) return
        manager.unregisterListener(this)
        registered = false
        moving = false
        cadence.clear()
        onUpdate(todaySteps, false, null)
    }

    override fun onSensorChanged(event: SensorEvent) {
        val total = event.values.firstOrNull() ?: return
        val currentDate = todayKey()
        if (currentDate != todayDate || preferences.getString("date", null) != currentDate) {
            todayDate = currentDate
            todaySteps = 0
            preferences.edit().putString("date", currentDate).putFloat("base", total).putInt("milestones", 0).apply()
            previousTotal = total
            cadence.clear()
            onUpdate(0, false, null)
            return
        }
        var base = preferences.getFloat("base", Float.NaN)
        if (base.isNaN() || total < base) {
            base = total
            preferences.edit().putString("date", currentDate).putFloat("base", base).putInt("milestones", 0).apply()
        }
        val oldSteps = todaySteps
        todaySteps = (total - base).toInt().coerceAtLeast(0)
        val delta = if (previousTotal < 0f || total < previousTotal) 0 else (total - previousTotal).toInt().coerceAtLeast(0)
        previousTotal = total
        val now = android.os.SystemClock.elapsedRealtime()
        repeat(delta.coerceAtMost(50)) { cadence.addLast(now) }
        while (cadence.isNotEmpty() && now - cadence.first() > 10_000L) cadence.removeFirst()
        moving = cadence.size >= 12
        preferences.edit().putInt("today", todaySteps).apply()
        val previousMilestones = preferences.getInt("milestones", 0)
        val goals = intArrayOf(2_500, 5_000, 10_000)
        var crossed: Int? = null
        goals.forEachIndexed { index, goal ->
            if (oldSteps < goal && todaySteps >= goal && previousMilestones and (1 shl index) == 0) {
                crossed = goal
                preferences.edit().putInt("milestones", previousMilestones or (1 shl index)).apply()
            }
        }
        onUpdate(todaySteps, moving, crossed)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun todayKey(): String = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date())
}
