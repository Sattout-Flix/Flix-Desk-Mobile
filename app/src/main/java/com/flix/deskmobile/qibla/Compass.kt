package com.flix.deskmobile.qibla

import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager

/**
 * The phone's heading from true north, for a phone held flat.
 * [onHeading] also gets whether the sensor needs calibrating.
 */
class Compass(
    private val sensors: SensorManager,
    latitude: Double,
    longitude: Double,
    private val onHeading: (degrees: Float, unreliable: Boolean) -> Unit,
) : SensorEventListener {
    // The sensor points at magnetic north; this is the difference at the person's place.
    private val declination =
        GeomagneticField(latitude.toFloat(), longitude.toFloat(), 0f, System.currentTimeMillis()).declination
    private val rotation = FloatArray(9)
    private val angles = FloatArray(3)
    private var unreliable = false

    /** False when the phone has no such sensor. */
    fun start(): Boolean {
        val sensor = sensors.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) ?: return false
        return sensors.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI)
    }

    fun stop() = sensors.unregisterListener(this)

    override fun onSensorChanged(event: SensorEvent) {
        SensorManager.getRotationMatrixFromVector(rotation, event.values)
        SensorManager.getOrientation(rotation, angles)
        val heading = (Math.toDegrees(angles[0].toDouble()).toFloat() + declination).mod(360f)
        onHeading(heading, unreliable)
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {
        unreliable = accuracy <= SensorManager.SENSOR_STATUS_ACCURACY_LOW
    }
}
