package world.gregs.voidps.network.login.protocol.encode

import world.gregs.voidps.network.Response
import world.gregs.voidps.network.client.Client
import world.gregs.voidps.network.login.protocol.writeByte
import world.gregs.voidps.network.login.protocol.writeMedium
import world.gregs.voidps.network.login.protocol.writeShort
import world.gregs.voidps.network.login.protocol.writeText

/**
 * @param quickChatWorld whether only staff can type and see what was typed
 */
fun Client.login(username: String, index: Int, rights: Int, member: Boolean = true, membersWorld: Boolean = true, quickChatWorld: Boolean = false) = send(-1) {
    writeByte(Response.SUCCESS)
    writeByte(13 + Client.string(username))
    writeByte(rights)
    writeByte(0) // Unknown - something to do with skipping chat messages
    writeByte(0)
    writeByte(0)
    writeByte(0)
    writeByte(quickChatWorld)
    writeShort(index)
    writeByte(member)
    writeMedium(0)
    writeByte(membersWorld)
    writeText(username)
    flush()
}
