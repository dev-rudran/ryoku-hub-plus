package dev.ryoku.hub.input

import android.content.Context
import android.hardware.*
import android.view.Surface
import dev.ryoku.hub.ui.PadEvent
import kotlin.math.*

/** Turns rotation into pointer steps, the way a TV remote does: turn to go sideways, tilt to go up or down. */
internal class Aim {
    private var smoothX = 0f
    private var smoothY = 0f
    private var restX = 0f
    private var restY = 0f

    fun reset() { smoothX = 0f; smoothY = 0f; restX = 0f; restY = 0f }

    /**
     * [spin] is radians per second and [up] points away from the ground, both in phone axes.
     * [forward] is the edge of the phone that points at the screen.
     */
    fun step(spin: FloatArray, up: FloatArray, forward: FloatArray, seconds: Float): Pair<Int, Int> {
        val length = sqrt(dot(up, up))
        val sky = if (length < .1f) floatArrayOf(0f, 0f, 1f) else FloatArray(3) { up[it] / length }
        // The level axis across the phone, so holding it at an angle doesn't skew the pointer.
        var side = cross(forward, sky)
        val level = sqrt(dot(side, side))
        side = if (level > .35f) FloatArray(3) { side[it] / level } else cross(forward, floatArrayOf(0f, 0f, 1f))
        val x = -dot(spin, sky)
        val y = -dot(spin, side)

        // Slow movement is mostly hand tremor and gets smoothed. Fast movement passes straight through.
        val follow = (.22f + hypot(x, y) * 1.1f).coerceAtMost(1f)
        smoothX += (x - smoothX) * follow
        smoothY += (y - smoothY) * follow
        val speed = hypot(smoothX, smoothY)
        val still = ((speed - NOISE) / (TREMOR - NOISE)).coerceIn(0f, 1f)
        val gain = (SLOW + (FAST - SLOW) * (speed / 2.2f).coerceAtMost(1f)) * still * seconds
        restX += smoothX * gain
        restY += smoothY * gain
        val dx = restX.toInt()
        val dy = restY.toInt()
        restX -= dx
        restY -= dy
        return dx to dy
    }

    private fun dot(a: FloatArray, b: FloatArray) = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
    private fun cross(a: FloatArray, b: FloatArray) = floatArrayOf(
        a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])

    private companion object {
        // A phone lying still still reads up to about .008.
        const val NOISE = .012f
        const val TREMOR = .04f
        // Pixels per radian: precise when slow, one wrist turn across the screen when fast.
        const val SLOW = 1500f
        const val FAST = 3600f
    }
}

internal class GyroMouse(private val context: Context, private val send: (PadEvent) -> Unit) : SensorEventListener {
    private val sensors = context.getSystemService(SensorManager::class.java)
    private val gyro = sensors.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
    private val gravity = sensors.getDefaultSensor(Sensor.TYPE_GRAVITY)
    private val aim = Aim()
    private var up = floatArrayOf(0f, 0f, 1f)
    private var forward = floatArrayOf(0f, 1f, 0f)
    private var last = 0L
    val available get() = gyro != null

    @Suppress("DEPRECATION")
    fun start() {
        stop()
        val rotation = context.getSystemService(android.view.WindowManager::class.java).defaultDisplay.rotation
        forward = when (rotation) {
            Surface.ROTATION_90 -> floatArrayOf(1f, 0f, 0f)
            Surface.ROTATION_180 -> floatArrayOf(0f, -1f, 0f)
            Surface.ROTATION_270 -> floatArrayOf(-1f, 0f, 0f)
            else -> floatArrayOf(0f, 1f, 0f)
        }
        gravity?.let { sensors.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        gyro?.let { sensors.registerListener(this, it, 10_000) }
    }

    fun stop() {
        sensors.unregisterListener(this)
        aim.reset()
        last = 0
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type == Sensor.TYPE_GRAVITY) {
            up = event.values.copyOf(3)
            return
        }
        val seconds = (event.timestamp - last) / 1e9f
        val first = last == 0L
        last = event.timestamp
        if (first || seconds <= 0f || seconds > .1f) return
        val (x, y) = aim.step(event.values, up, forward, seconds)
        if (x != 0 || y != 0) send(PadEvent.Motion(PadEvent.Gesture.Move, x, y))
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
}
