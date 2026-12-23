package dev.ryoku.hub.link

import java.io.IOException
import java.net.ConnectException

internal const val HELPER_PORT = 47620

/** The Hub+ helper beside Ryoku's own service. It shares the pairing certificate and token. */
internal suspend fun <T> LinkClient.onHelper(peer: Peer, block: suspend Bridge.() -> T): T = onDesktop(peer, helper = true) {
    try {
        block()
    } catch (error: IOException) {
        if (error is ConnectException) throw LinkException(HELPER_MISSING)
        throw error
    }
}

internal const val HELPER_MISSING = "Install the Hub+ helper on this computer first. The Hub+ page on GitHub shows how."
