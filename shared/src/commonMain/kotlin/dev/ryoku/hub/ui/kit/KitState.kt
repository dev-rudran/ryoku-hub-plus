package dev.ryoku.hub.ui

enum class KitTab { Downloads, Bots }

data class Download(
    val id: String, val name: String, val state: String, val size: Long, val done: Long, val speed: Long,
    val file: Incoming? = null
)

enum class LinkKind { Best, Video, Audio }

/** One quality to download. [label] is the picture size, or the file type for audio. */
data class LinkChoice(val kind: LinkKind, val label: String, val format: String, val size: Long)

/** What a link offers. Without [choices] the computer decides, as it does for plain files. */
data class LinkOptions(val title: String = "", val detail: String = "", val choices: List<LinkChoice> = emptyList(),
                       val note: String? = null)

fun String.isApkName() = length > 4 && endsWith(".apk",ignoreCase = true)

data class Bot(
    val id: String, val name: String, val portrait: String, val state: String,
    val status: String, val thread: String, val blocked: String, val permission: String = "",
    val paused: Boolean=false, val active: Boolean=false, val manager:Boolean=false, val hasChat:Boolean=false,
    val queued:Int=0
)

data class BotLine(val mine: Boolean, val text: String)

data class KitState(
    val tab: KitTab = KitTab.Downloads,
    val jobs: List<Download> = emptyList(),
    val rates: List<Long> = emptyList(),
    val bots: List<Bot> = emptyList(),
    val bot: Bot? = null,
    val messages: List<BotLine> = emptyList(),
    val url: String = "",
    val draft: String = "",
    val reading: Boolean = false,
    val options: LinkOptions? = null,
    val pending: Boolean = false,
    val loading: Boolean = false,
    val error: String? = null
)

sealed interface KitEvent {
    data class Switch(val tab: KitTab) : KitEvent
    data class Link(val url: String) : KitEvent
    data class Message(val text: String) : KitEvent
    data class Open(val bot: Bot) : KitEvent
    data class Pause(val job: Download) : KitEvent
    /** Finds out what the pasted link offers before anything downloads. */
    data object Read : KitEvent
    data object Dismiss : KitEvent
    data class Queue(val choice: LinkChoice? = null) : KitEvent
    data object Send : KitEvent
    data object Back : KitEvent
    data object Refresh : KitEvent
}
