package dev.ryoku.hub.ryotunes.widget

import dev.ryoku.hub.ui.NowPlaying
import org.junit.Assert.*
import org.junit.Test

class WidgetStateTest {
    private val song = NowPlaying("1", "Northern lights", "Echo", "art", false, 0, 1)

    @Test fun nothingPlayingHidesTheTransport() {
        assertFalse(null.widgetState("ryoku").controls)
        assertTrue(song.widgetState("ryoku").controls)
        assertFalse(song.widgetState("ryoku").copy(offline = true).controls)
    }

    @Test fun lockScreenShowsASongOnlyWhileItPlays() {
        assertEquals("", song.widgetState("ryoku").forHost(true).title)
        assertEquals("Northern lights", song.copy(playing = true).widgetState("ryoku").forHost(true).title)
    }
}
