package dev.ryoku.hub.ui

import kotlin.test.*

class PowerStateTest {
    @Test fun oneTurnIsAnHour() {
        val dial = TimerDial(30)
        dial.turn(90f)
        assertEquals(45, dial.minutes)
        repeat(4) { dial.turn(90f) }
        assertEquals(105, dial.minutes)
        dial.turn(12f)
        assertEquals(105, dial.minutes, "Five minute steps past an hour")
    }

    @Test fun theKnobStopsAtBothEnds() {
        val dial = TimerDial(10)
        dial.turn(-900f)
        assertEquals(1, dial.minutes)
        dial.turn(6f)
        assertEquals(2, dial.minutes, "Turning back past the stop isn't remembered")
        dial.turn(99_999f)
        assertEquals(LONGEST_TIMER, dial.minutes)
    }

    @Test fun crossingTheLeftSideTakesTheShortWay() {
        assertEquals(90f, turned(0f, -1f, 1f, 0f), .01f)
        assertEquals(20f, turned(-10f, 1.763f, -10f, -1.763f), .1f)
        assertEquals(-20f, turned(-10f, -1.763f, -10f, 1.763f), .1f)
    }

    @Test fun timesAreShort() {
        assertEquals("45 min", duration(45))
        assertEquals("2 h", duration(120))
        assertEquals("1 h 35 min", duration(95))
        assertEquals("9:05", countdown(545))
        assertEquals("1:00:09", countdown(3609))
    }
}
