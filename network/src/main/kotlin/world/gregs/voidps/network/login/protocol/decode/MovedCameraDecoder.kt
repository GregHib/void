package world.gregs.voidps.network.login.protocol.decode

import kotlinx.io.Source
import kotlinx.io.readUShort
import world.gregs.voidps.network.client.Instruction
import world.gregs.voidps.network.client.instruction.MovedCamera
import world.gregs.voidps.network.login.protocol.Decoder
import world.gregs.voidps.network.login.protocol.readUnsignedShortAddLittle

class MovedCameraDecoder : Decoder(4) {

    override suspend fun decode(packet: Source): Instruction {
        val yaw = packet.readUnsignedShortAddLittle()
        val pitch = packet.readUShort().toInt()
        return MovedCamera(yaw, pitch)
    }
}
