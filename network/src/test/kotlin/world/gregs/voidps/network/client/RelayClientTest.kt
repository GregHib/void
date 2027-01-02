package world.gregs.voidps.network.client

import io.ktor.utils.io.*
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Test
import world.gregs.voidps.network.login.protocol.encode.Member
import world.gregs.voidps.network.login.protocol.encode.logout
import world.gregs.voidps.network.login.protocol.encode.updateClanChat

class RelayClientTest {

    @Test
    fun `Relayed packets are the same as ones sent directly`() = runTest {
        val packets: Client.() -> Unit = {
            logout()
            updateClanChat("owner", "channel", 7, List(100) { Member("member$it", 2, it, "World 2") })
        }
        val direct = ByteChannel(autoFlush = true)
        client(direct).packets()

        val relayed = ByteChannel(autoFlush = true)
        val target = client(relayed)
        RelayClient { opcode, type, packet -> target.relay(opcode, type, packet) }.packets()

        assertArrayEquals(bytes(direct), bytes(relayed))
    }

    private fun client(channel: ByteChannel) = Client(channel, IsaacCipher(IntArray(4)), IsaacCipher(IntArray(4)), "")

    private suspend fun bytes(channel: ByteChannel): ByteArray {
        val bytes = ByteArray(channel.availableForRead)
        channel.readAvailable(bytes)
        return bytes
    }
}
