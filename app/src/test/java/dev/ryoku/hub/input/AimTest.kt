package dev.ryoku.hub.input

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class AimTest {
    private val top = floatArrayOf(0f, 1f, 0f)
    private val flat = floatArrayOf(0f, 0f, 9.81f)

    private fun total(spin: FloatArray, up: FloatArray = flat, forward: FloatArray = top, steps: Int = 50): Pair<Int, Int> {
        val aim = Aim()
        var x = 0
        var y = 0
        repeat(steps) { aim.step(spin, up, forward, .01f).let { (dx, dy) -> x += dx; y += dy } }
        return x to y
    }

    @Test fun turningRightAndTiltingUpMoveThatWay() {
        val (right, level) = total(floatArrayOf(0f, 0f, -1f))
        assertTrue(right > 300)
        assertEquals(0, level)
        val (still, up) = total(floatArrayOf(1f, 0f, 0f))
        assertEquals(0, still)
        assertTrue(up < -300)
    }

    @Test fun holdingThePhoneAtAnAngleKeepsTheDirections() {
        val tilt = Math.toRadians(45.0).toFloat()
        val up = floatArrayOf(0f, sin(tilt), cos(tilt))
        val (right, level) = total(FloatArray(3) { -up[it] }, up)
        assertTrue(right > 300)
        assertEquals(0, level)
        // Rolled a quarter turn, the same upward tilt is now around another edge of the phone.
        val rolled = floatArrayOf(9.81f, 0f, 0f)
        val (side, lift) = total(floatArrayOf(0f, 0f, -1f), rolled)
        assertEquals(0, side)
        assertTrue(lift < -300)
    }

    @Test fun landscapePointsFromTheNewTopEdge() {
        val (side, lift) = total(floatArrayOf(0f, -1f, 0f), forward = floatArrayOf(1f, 0f, 0f))
        assertEquals(0, side)
        assertTrue(lift < -300)
    }

    @Test fun tremorStaysPutAndFastTurnsReachFurther() {
        assertEquals(0 to 0, total(floatArrayOf(.006f, 0f, -.007f), steps = 1000))
        val slow = total(floatArrayOf(0f, 0f, -.4f), steps = 100).first
        val fast = total(floatArrayOf(0f, 0f, -2f), steps = 20).first
        assertTrue("The same angle covers more when turned quickly", fast > slow * 1.3)
    }
}
