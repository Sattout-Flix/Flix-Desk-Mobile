package com.flix.deskmobile.alerts

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper

/** Hears when the phone is turned onto its face. One that already lay so has to be picked up first. */
class Flip(c: Context, private val turned: () -> Unit) : SensorEventListener {
    private val sensors = c.getSystemService(SensorManager::class.java)
    private var up = false
    private var since = 0L
    private var z = 0f
    private var first = true

    /** False when the phone has no such sensor. */
    fun start(): Boolean {
        up = false; since = 0; first = true
        val sensor = sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return false
        return sensors.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI, Handler(Looper.getMainLooper()))
    }

    fun stop() = sensors.unregisterListener(this)

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    override fun onSensorChanged(e: SensorEvent) {
        // The knock of being put down is smoothed away.
        z = if (first) e.values[2] else z * 0.5f + e.values[2] * 0.5f
        first = false
        if (z > -4f) up = true
        // Also on a pillow or half leaning on something: up to some 40 degrees from flat.
        if (!up || z > -7.4f) { since = 0; return }
        if (since == 0L) since = e.timestamp else if (e.timestamp - since > 350_000_000) { up = false; since = 0; turned() }
    }
}
