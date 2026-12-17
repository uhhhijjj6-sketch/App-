package com.padlink.hardware

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.padlink.model.GyroTarget
import com.padlink.model.PadSettings
import com.padlink.network.PadSender
import kotlin.math.abs

class GyroController(context: Context) : SensorEventListener {

    private val sensorManager = context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val gyroSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
    private val rotSensor: Sensor? = if (gyroSensor == null) {
        sensorManager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
    } else null

    val isAvailable: Boolean = gyroSensor != null || rotSensor != null

    private var registered = false
    private var sender: PadSender? = null
    @Volatile
    private var settings: PadSettings = PadSettings()

    private val rotMatrix = FloatArray(9)
    private val orientation = FloatArray(3)
    private val prevOrientation = FloatArray(3)
    private var hasPrevOrientation = false
    private var prevTimestampNs = 0L

    fun attach(padSender: PadSender?, currentSettings: PadSettings) {
        sender = padSender
        settings = currentSettings
        val shouldRun = padSender != null && currentSettings.gyroEnabled && isAvailable

        if (shouldRun && !registered) {
            val targetSensor = gyroSensor ?: rotSensor ?: return
            hasPrevOrientation = false
            prevTimestampNs = 0L
            registered = sensorManager.registerListener(this, targetSensor, SensorManager.SENSOR_DELAY_GAME)
        } else if (!shouldRun && registered) {
            stop()
        } else if (shouldRun) {
            sender?.clearGyroOffsets()
        }
    }

    fun stop() {
        if (registered) {
            sensorManager.unregisterListener(this)
            registered = false
        }
        hasPrevOrientation = false
        prevTimestampNs = 0L
        sender?.clearGyroOffsets()
    }

    override fun onSensorChanged(event: SensorEvent) {
        val pad = sender ?: return
        val s = settings
        if (!s.gyroEnabled) return

        val holdBit = s.gyroHoldButton
        if (holdBit >= 0 && !pad.isButtonDown(holdBit)) {
            pad.clearGyroOffsets()
            hasPrevOrientation = false
            return
        }

        var rawX = 0f
        var rawY = 0f

        if (event.sensor.type == Sensor.TYPE_GYROSCOPE) {
            rawX = -event.values[1]
            rawY = -event.values[0]
        } else if (event.sensor.type == Sensor.TYPE_GAME_ROTATION_VECTOR) {
            SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
            SensorManager.getOrientation(rotMatrix, orientation)
            val dt = if (prevTimestampNs != 0L) {
                ((event.timestamp - prevTimestampNs) * 1e-9f).coerceIn(0.002f, 0.1f)
            } else {
                0.016f
            }
            prevTimestampNs = event.timestamp
            if (hasPrevOrientation) {
                var dAzimuth = orientation[0] - prevOrientation[0]
                if (dAzimuth > Math.PI.toFloat()) dAzimuth -= (2f * Math.PI.toFloat())
                if (dAzimuth < -Math.PI.toFloat()) dAzimuth += (2f * Math.PI.toFloat())
                val dPitch = orientation[1] - prevOrientation[1]
                rawX = dAzimuth / dt
                rawY = dPitch / dt
            }
            prevOrientation[0] = orientation[0]
            prevOrientation[1] = orientation[1]
            prevOrientation[2] = orientation[2]
            hasPrevOrientation = true
        }

        val dz = s.gyroDeadZone
        val sens = s.gyroSensitivity * 0.35f

        var outX = if (abs(rawX) < dz) 0f else (rawX - kotlin.math.sign(rawX) * dz) * sens
        var outY = if (abs(rawY) < dz) 0f else (rawY - kotlin.math.sign(rawY) * dz) * sens

        if (s.gyroInvertX) outX = -outX
        if (s.gyroInvertY) outY = -outY

        pad.setGyroOffset(
            leftStick = s.gyroTarget == GyroTarget.LEFT_STICK,
            x = outX.coerceIn(-1f, 1f),
            y = outY.coerceIn(-1f, 1f)
        )
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}
