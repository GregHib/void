package world.gregs.voidps.network.login.protocol.encode

import io.ktor.utils.io.*
import world.gregs.voidps.network.Response
import world.gregs.voidps.network.client.Client
import world.gregs.voidps.network.login.protocol.writeByte
import world.gregs.voidps.network.login.protocol.writeShort
import world.gregs.voidps.network.login.protocol.writeText

/**
 * Accepts a login to the lobby
 * @param email whether an email address is registered to the account
 * @param playtime zero sends the client straight on to the world, as the lobby isn't shown the first time an account plays
 * @param lastLoginDay days since 27 February 2002
 * @param lastLoginAddress IPv4 address
 * @param world the world "Click here to play" joins at [address], when blank the client stays on the address it started with
 */
fun Client.loginLobby(displayName: String, rights: Int, member: Boolean, email: Boolean, playtime: Int, lastLoginDay: Int, lastLoginAddress: Int, world: Int, address: String) {
    val size = 32 + Client.string(displayName) + Client.string(address)
    send(-1) {
        writeByte(Response.SUCCESS)
        writeByte(size)
        writeByte(rights)
        writeByte(0) // Player moderator level
        writeByte(false) // Underage
        writeByte(false) // Parental chat consent required
        writeByte(false) // Parental advertising consent required
        writeShort(if (member) MEMBER_DAYS else 0)
        writeShort(0) // Day recovery questions were set
        writeShort(0) // Unread messages
        writeShort(lastLoginDay)
        writeInt(lastLoginAddress)
        writeByte(if (email) EMAIL_REGISTERED else 0)
        writeShort(0) // Credit card expiry
        writeShort(0) // Grace period
        writeByte(false) // Date of birth requested
        writeByte(0)
        writeText(displayName)
        writeByte(0) // Membership status
        writeInt(playtime)
        writeShort(if (address.isEmpty()) CURRENT_WORLD else world)
        writeByte(0)
        writeText(address)
        flush()
    }
}

private const val MEMBER_DAYS = 365 // Shown as days of member credit left, membership is per world so it never runs out
private const val EMAIL_REGISTERED = 3
private const val CURRENT_WORLD = 65535
