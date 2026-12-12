package io.github.libretv.libretv.data.stalker

import io.github.libretv.libretv.data.db.LibreTVDatabase
import kotlinx.coroutines.runBlocking

/**
 * Resolves a stored `stalker://` link to a playable one, at play time. Synchronous on purpose: the player's
 * loading thread asks for a fresh link on every (re)connect, and there a suspend call would mean rebuilding
 * the data source. Wired by AppGraph; nothing global anymore.
 */
interface StalkerLinkResolver {
    fun resolve(link: String): String?
    fun headers(link: String): Map<String, String>
}

/** No portal wired (unit tests): no link, no headers — the same the old global defaults gave. */
object NoStalkerLinkResolver : StalkerLinkResolver {
    override fun resolve(link: String): String? = null
    override fun headers(link: String): Map<String, String> = emptyMap()
}

/**
 * The app's resolver: looks the playlist up in the database (blocking read on the loading thread, as the
 * globals it replaces did) and asks the portal for a fresh link and for the MAG box headers.
 */
class DbStalkerLinkResolver(
    private val db: LibreTVDatabase,
    private val portal: StalkerPortal,
) : StalkerLinkResolver {
    override fun resolve(link: String): String? =
        StalkerLinks.parse(link)?.let { (playlistId, cmd) ->
            val p = runBlocking { db.playlists().get(playlistId) }
            if (p?.url == null || p.xtreamUser == null) null else portal.link(p.url, p.xtreamUser, cmd, p.userAgent, p.xtreamPass)
        }

    override fun headers(link: String): Map<String, String> =
        StalkerLinks.parse(link)?.let { (playlistId, _) ->
            val p = runBlocking { db.playlists().get(playlistId) }
            if (p?.url == null || p.xtreamUser == null) null else StalkerLinks.boxHeaders(p.url, p.xtreamUser)
        }.orEmpty()
}
