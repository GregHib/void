package world.gregs.voidps.network.login.protocol

import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.availableForRead
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.test.runTest
import kotlinx.io.Buffer
import kotlinx.io.readByteArray
import kotlinx.io.readUByte
import kotlinx.io.readUShort
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import world.gregs.voidps.network.client.Client
import world.gregs.voidps.network.client.IsaacCipher
import world.gregs.voidps.network.login.Protocol
import world.gregs.voidps.network.login.protocol.encode.WorldFlag
import world.gregs.voidps.network.login.protocol.encode.WorldListing
import world.gregs.voidps.network.login.protocol.encode.sendWorldList

class WorldListEncoderTest {

    @Test
    fun `World list is read in the same order as the client`() = runTest {
        val channel = ByteChannel(true)
        val client = Client(channel, IsaacCipher(IntArray(4)), null, "")

        client.sendWorldList(listOf(WorldListing(id = 160, flags = WorldFlag.MEMBERS, activity = "Activity", address = "localhost", players = 12, location = "UK")))

        val bytes = ByteArray(channel.availableForRead)
        channel.readAvailable(bytes)
        val packet = Buffer().apply { write(bytes) }
        assertEquals(Protocol.WORLD_LIST_FULL, packet.readUByte().toInt())
        assertEquals(packet.size.toInt() - 2, packet.readUShort().toInt())
        assertEquals(1, packet.readUByte().toInt()) // Complete
        assertEquals(2, packet.readUByte().toInt()) // Version
        assertEquals(1, packet.readUByte().toInt()) // Includes world info
        assertEquals(1, packet.readSmart()) // Location count
        assertEquals(0, packet.readSmart()) // Country
        assertEquals("UK", packet.readVersionedString())
        assertEquals(160, packet.readSmart()) // Lowest
        assertEquals(160, packet.readSmart()) // Highest
        assertEquals(1, packet.readSmart()) // Count
        assertEquals(0, packet.readSmart()) // Offset
        assertEquals(0, packet.readUByte().toInt()) // Location index
        assertEquals(WorldFlag.MEMBERS, packet.readInt())
        assertEquals("Activity", packet.readVersionedString())
        assertEquals("localhost", packet.readVersionedString())
        packet.readInt() // Checksum
        assertEquals(0, packet.readSmart()) // Offset
        assertEquals(12, packet.readUShort().toInt()) // Players
        assertEquals(0L, packet.size)
    }

    @Test
    fun `Worlds are listed in order with shared locations`() = runTest {
        val packet = send(listOf(WorldListing(id = 3, flags = 0, location = "UK", players = 7), WorldListing(id = 1, flags = 0, location = "UK", players = 5)))

        repeat(3) { packet.readUByte() }
        assertEquals(1, packet.readSmart()) // Location count
        packet.readSmart()
        packet.readVersionedString()
        assertEquals(listOf(1, 3, 2), List(3) { packet.readSmart() }) // Lowest, highest, count
        for (offset in listOf(0, 2)) {
            assertEquals(offset, packet.readSmart())
            assertEquals(0, packet.readUByte().toInt())
            packet.readInt()
            repeat(2) { packet.readVersionedString() }
        }
        packet.readInt()
        assertEquals(listOf(0 to 5, 2 to 7), List(2) { packet.readSmart() to packet.readUShort().toInt() })
        assertEquals(0L, packet.size)
    }

    @Test
    fun `Only player counts are sent for a list the client already has`() = runTest {
        val full = send(listOf(WorldListing(id = 1, flags = 0, players = 5))).readByteArray()
        val checksum = Buffer().apply { write(full, full.size - 7, full.size - 3) }.readInt()

        val packet = send(listOf(WorldListing(id = 1, flags = 0, players = 6)), checksum)

        assertEquals(listOf(1, 2, 0), List(3) { packet.readUByte().toInt() })
        assertEquals(0, packet.readSmart())
        assertEquals(6, packet.readUShort().toInt())
        assertEquals(0L, packet.size)
    }

    private suspend fun send(worlds: List<WorldListing>, known: Int = 0): Buffer {
        val channel = ByteChannel(true)
        Client(channel, IsaacCipher(IntArray(4)), null, "").sendWorldList(worlds, known)
        val bytes = ByteArray(channel.availableForRead)
        channel.readAvailable(bytes)
        return Buffer().apply {
            write(bytes)
            assertEquals(Protocol.WORLD_LIST_FULL, readUByte().toInt())
            assertEquals(size.toInt() - 2, readUShort().toInt())
        }
    }

    private fun Buffer.readVersionedString(): String {
        assertEquals(0, readByte().toInt())
        return readString()
    }

    private fun Buffer.readInt(): Int = readByteArray(4).fold(0) { acc, byte -> (acc shl 8) or (byte.toInt() and 0xff) }
}
