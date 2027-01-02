package world.gregs.voidps.network.client

import io.ktor.utils.io.*
import kotlinx.coroutines.runBlocking
import kotlinx.io.readByteArray

/**
 * Passes packets on instead of writing them, for clients connected somewhere else which can send them with [Client.relay]
 */
class RelayClient(
    private val relay: (opcode: Int, type: Int, packet: ByteArray) -> Unit,
) : Client(ByteChannel(), IsaacCipher(IntArray(4)), null, "") {

    override fun send(opcode: Int, size: Int, type: Int, block: suspend ByteWriteChannel.() -> Unit) {
        val packet = runBlocking {
            val channel = ByteChannel()
            channel.block()
            channel.flushAndClose()
            channel.readRemaining().readByteArray()
        }
        relay.invoke(opcode, type, packet)
    }

    override fun flush() {
    }
}

/**
 * Sends a packet written by a [RelayClient]
 */
fun Client.relay(opcode: Int, type: Int, packet: ByteArray) = send(opcode, packet.size, type) {
    writeFully(packet)
}
