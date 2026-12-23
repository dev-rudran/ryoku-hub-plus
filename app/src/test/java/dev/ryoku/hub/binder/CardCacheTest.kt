package dev.ryoku.hub.binder

import org.junit.Assert.*
import org.junit.Test

class CardCacheTest {
    @Test fun aCardIsDrawnAgainOnlyWhenItsRevisionMoves() {
        val saved = SavedCard("one", byteArrayOf(1))
        assertTrue(saved.current("one"))
        assertFalse(saved.current("two"))
        assertTrue("The helper is away, keep what we have", saved.current(null))
        assertFalse((null as SavedCard?).current(null))
    }
}
