package world.gregs.voidps.network.login.protocol.decode

import io.ktor.utils.io.core.*
import kotlinx.io.Source
import world.gregs.voidps.cache.definition.data.InterfaceDefinition
import world.gregs.voidps.network.client.Instruction
import world.gregs.voidps.network.client.instruction.InteractInterfaceTile
import world.gregs.voidps.network.login.protocol.Decoder
import world.gregs.voidps.network.login.protocol.readShortAdd
import world.gregs.voidps.network.login.protocol.readUnsignedShortAdd

/**
 * An interface component with a ground target (e.g. a minigame's "Move" command) used on a tile
 */
class APCoordinateDecoder : Decoder(12) {

    override suspend fun decode(packet: Source): Instruction {
        val x = packet.readShortLittleEndian().toInt()
        val item = packet.readShortAdd()
        val slot = packet.readShortLittleEndian().toInt()
        val packed = packet.readInt()
        val y = packet.readUnsignedShortAdd()
        return InteractInterfaceTile(
            x,
            y,
            InterfaceDefinition.id(packed),
            InterfaceDefinition.componentId(packed),
            item,
            slot,
        )
    }
}
