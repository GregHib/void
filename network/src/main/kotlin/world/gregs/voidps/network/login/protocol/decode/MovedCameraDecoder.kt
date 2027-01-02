package world.gregs.voidps.network.login.protocol.decode

import kotlinx.io.Source
import kotlinx.io.readUShort
import world.gregs.voidps.network.client.instruction.CameraMoved
import world.gregs.voidps.network.login.protocol.Decoder
import world.gregs.voidps.network.login.protocol.readUnsignedShortAddLittle

class MovedCameraDecoder : Decoder(4) {

    override suspend fun decode(packet: Source): CameraMoved {
        val yaw = packet.readUnsignedShortAddLittle()
        val pitch = packet.readUShort().toInt()
        return CameraMoved(pitch, yaw)
    }
}
