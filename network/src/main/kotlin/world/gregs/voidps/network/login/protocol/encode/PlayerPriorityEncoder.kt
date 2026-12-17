package world.gregs.voidps.network.login.protocol.encode

import world.gregs.voidps.network.client.Client
import world.gregs.voidps.network.login.Protocol.PLAYER_PRIORITY
import world.gregs.voidps.network.login.protocol.writeByteAdd

/**
 * Sets whether players or npcs are drawn on top when they share a tile, which also decides
 * whose options are listed first in the right click menu
 * @param playersFirst Whether players should be above npcs, the client default is npcs above players
 */
fun Client.sendPlayerPriority(playersFirst: Boolean) = send(PLAYER_PRIORITY) {
    writeByteAdd(playersFirst)
}
