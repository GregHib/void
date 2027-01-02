package world.gregs.voidps.network.login.protocol.decode

import kotlinx.io.Source
import world.gregs.voidps.network.client.Instruction
import world.gregs.voidps.network.client.instruction.OpenPage
import world.gregs.voidps.network.login.protocol.Decoder
import world.gregs.voidps.network.login.protocol.readString

class HyperlinkDecoder : Decoder(BYTE) {

    override suspend fun decode(packet: Source): Instruction {
        val module = packet.readString()
        val page = packet.readString()
        packet.readByte() // Whether to open in a new window
        return OpenPage(module, page)
    }
}
