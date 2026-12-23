package dev.ryoku.hub.ryotunes.widget

import dev.ryoku.hub.ui.NowPlaying

internal enum class WidgetAction(val control: String) {
    Toggle("playPause"), Previous("previous"), Next("next");
    val action get() = "dev.ryoku.hub.ryotunes.widget.$name"
}

internal data class WidgetState(
    val title: String = "", val artist: String = "", val art: String = "",
    val playing: Boolean = false, val computer: String = "", val offline: Boolean = false
) {
    val controls get() = title.isNotEmpty() && !offline

    /** A lock screen shows the song only while it plays. */
    fun forHost(keyguard: Boolean) = if (keyguard && !playing) copy(title = "", artist = "", art = "") else this
}

internal fun NowPlaying?.widgetState(computer: String) =
    if (this == null) WidgetState(computer = computer) else WidgetState(title, artist, art, playing, computer)
