package com.adsbradar

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import android.view.WindowManager
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.emptyFlow

/**
 * Streams the phone's compass heading (magnetic, degrees 0..360), taking the screen
 * rotation into account. Used when the phone is not moving fast enough for a GPS track.
 */
class HeadingSensor(private val context: Context) {
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager

    fun updates(): Flow<Double> {
        val sensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) ?: return emptyFlow()
        return callbackFlow {
            val rotation = FloatArray(9)
            val remapped = FloatArray(9)
            val orientation = FloatArray(3)
            var smoothed: Double? = null
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    SensorManager.getRotationMatrixFromVector(rotation, event.values)
                    val (x, y) = when (displayRotation()) {
                        Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
                        Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
                        Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
                        else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
                    }
                    SensorManager.remapCoordinateSystem(rotation, x, y, remapped)
                    SensorManager.getOrientation(remapped, orientation)
                    val deg = (Math.toDegrees(orientation[0].toDouble()) + 360.0) % 360.0
                    // Light smoothing so the map does not shake.
                    smoothed = smoothed?.let { Headings.blend(it, deg, 0.15) } ?: deg
                    trySend(smoothed!!)
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }
            sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
            awaitClose { sensorManager.unregisterListener(listener) }
        }
    }

    @Suppress("DEPRECATION")
    private fun displayRotation(): Int =
        (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay.rotation
}

object Headings {
    /** Moves [from] toward [to] by [factor], taking the short way around the circle. */
    fun blend(from: Double, to: Double, factor: Double): Double {
        val diff = ((to - from + 540.0) % 360.0) - 180.0
        return (from + diff * factor + 360.0) % 360.0
    }
}
