package world.gregs.voidps.network.login.protocol.encode

import io.ktor.utils.io.*
import world.gregs.voidps.network.client.Client
import world.gregs.voidps.network.client.Client.Companion.smart
import world.gregs.voidps.network.client.Client.Companion.string
import world.gregs.voidps.network.login.Protocol.WORLD_LIST_FULL
import world.gregs.voidps.network.login.protocol.writeByte
import world.gregs.voidps.network.login.protocol.writeShort
import world.gregs.voidps.network.login.protocol.writeSmart
import world.gregs.voidps.network.login.protocol.writeText

/**
 * World flags
 */
object WorldFlag {
    const val MEMBERS = 0x1
    const val PVP = 0x4
    const val LOOT_SHARE = 0x8
    const val BOUNTY = 0x20
}

/**
 * @param flags [WorldFlag]s
 * @param address host players connect to, with an optional `:port`
 * @param players or [OFFLINE]
 */
data class WorldListing(
    val id: Int,
    val flags: Int,
    val activity: String = "",
    val address: String = "",
    val players: Int = 0,
    val country: Int = 0,
    val location: String = "",
) {
    val online: Boolean
        get() = players != OFFLINE

    companion object {
        /** Shown as such by the client */
        const val OFFLINE = -1
    }
}

/**
 * Sends the list of worlds.
 * Signed clients look up the current world's flags from this list (cs2 6506), without it every flag
 * is treated as set making the client think it's on a pvp/bounty world (e.g. showing the wilderness level)
 * @param known checksum of the list the client already has, only the player counts are sent if it's still correct
 */
fun Client.sendWorldList(worlds: List<WorldListing>, known: Int = 0) {
    val sorted = worlds.sortedBy { it.id }
    val lowest = sorted.first().id
    val locations = sorted.map { it.country to it.location }.distinct()
    val checksum = sorted.map { it.copy(players = 0) }.hashCode()
    val full = checksum != known
    var size = 3 + sorted.sumOf { smart(it.id - lowest) + 2 }
    if (full) {
        size += smart(locations.size) + locations.sumOf { (country, location) -> smart(country) + versioned(location) } +
            smart(lowest) + smart(sorted.last().id) + smart(sorted.size) +
            sorted.sumOf { smart(it.id - lowest) + 5 + versioned(it.activity) + versioned(it.address) } + 4
    }
    send(WORLD_LIST_FULL, size, Client.SHORT) {
        writeByte(true) // Complete
        writeByte(2) // Version
        writeByte(full) // Includes world info
        if (full) {
            writeSmart(locations.size)
            for ((country, location) in locations) {
                writeSmart(country)
                writeVersionedText(location)
            }
            writeSmart(lowest)
            writeSmart(sorted.last().id)
            writeSmart(sorted.size)
            for (world in sorted) {
                writeSmart(world.id - lowest)
                writeByte(locations.indexOf(world.country to world.location))
                writeInt(world.flags)
                writeVersionedText(world.activity)
                writeVersionedText(world.address)
            }
            writeInt(checksum)
        }
        for (world in sorted) {
            writeSmart(world.id - lowest)
            writeShort(world.players)
        }
    }
}

private fun versioned(value: String) = 1 + string(value)

private suspend fun ByteWriteChannel.writeVersionedText(value: String) {
    writeByte(0)
    writeText(value)
}
