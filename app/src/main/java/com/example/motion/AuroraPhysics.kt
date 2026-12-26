package com.example.motion

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.view.Display
import android.view.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * Kinetic System Physics Constants matching specification:
 * Mass = 1.0, Stiffness = 340, Damping = 0.78 (snappy elastic settling, zero robotic bounce).
 */
object AuroraPhysics {
    const val MASS = 1.0f
    const val STIFFNESS_EXPAND = 340f
    const val STIFFNESS_SNAP = 420f
    const val DAMPING_RATIO = 0.78f
    const val DAMPING_DETENT = 0.64f
}

/**
 * Reads phone tilt using Accelerometer remapped via DisplayManager rotation so
 * interior luminous caustic filaments and Omni eyes gently shift with physical gravity.
 * Automatically pauses when lifecycle is paused to save battery.
 */
@Composable
fun rememberGyroTilt(enabled: Boolean = true): State<Offset> {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val tilt = remember { mutableStateOf(Offset.Zero) }

    DisposableEffect(context, lifecycleOwner, enabled) {
        if (!enabled) return@DisposableEffect onDispose { }
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            ?: return@DisposableEffect onDispose { }
        val displayManager = context.getSystemService(DisplayManager::class.java)

        var sx = 0f
        var sy = 0f

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val rotation = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation
                    ?: Surface.ROTATION_0
                val rawX = event.values[0]
                val rawY = event.values[1]
                val (rx, ry) = when (rotation) {
                    Surface.ROTATION_90 -> -rawY to rawX
                    Surface.ROTATION_180 -> -rawX to -rawY
                    Surface.ROTATION_270 -> rawY to -rawX
                    else -> rawX to rawY
                }
                val nx = (-rx / 9.8f).coerceIn(-1f, 1f)
                val ny = ((ry - 4.5f) / 9.8f).coerceIn(-1f, 1f)
                // Low-pass filter for buttery fluid inertia
                sx += (nx - sx) * 0.12f
                sy += (ny - sy) * 0.12f
                tilt.value = Offset(sx, sy)
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME ->
                    sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
                Lifecycle.Event.ON_PAUSE ->
                    sensorManager.unregisterListener(listener)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        }

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            sensorManager.unregisterListener(listener)
        }
    }

    return tilt
}
