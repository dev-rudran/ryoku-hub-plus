package dev.ryoku.hub.ui

import kotlin.test.*

class PlayerCollapseTest {
    private fun fold() = PlayerCollapse().apply { headerRange = 50; playerRange = 150 }

    @Test fun theListMovesOnlyOnceThePlayerIsFolded() {
        val fold = fold()
        assertEquals(-100f, fold.drag(-100f), .01f)
        assertEquals(.5f, fold.progress, .001f)
        assertEquals(-100f, fold.drag(-160f), .01f)
        assertTrue(fold.collapsed)
        assertEquals(0f, fold.drag(-40f), .01f)
    }

    @Test fun pullingPastTheTopOpensItAgain() {
        val fold = fold().apply { drag(-500f) }
        assertEquals(200f, fold.drag(260f), .01f)
        assertEquals(0f, fold.progress)
        assertFalse(fold.collapsed)
    }

    @Test fun aShortPullFinishesInItsDirection() {
        val fold = fold()
        fold.drag(-20f)
        assertEquals(0f, fold.rest)
        fold.drag(-40f)
        assertEquals(1f, fold.rest)
        fold.drag(-500f)
        fold.drag(60f)
        assertEquals(0f, fold.rest)
    }

    @Test fun nothingToFoldLeavesTheDragToTheList() = assertEquals(0f, PlayerCollapse().drag(-80f))
}
