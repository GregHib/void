package world.gregs.voidps.network

import io.ktor.utils.io.*
import io.ktor.utils.io.core.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.SendChannel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.io.readByteArray
import kotlinx.io.readUByte
import kotlinx.io.readUShort
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import world.gregs.voidps.cache.secure.RSA
import world.gregs.voidps.cache.secure.Xtea
import world.gregs.voidps.network.client.Client
import world.gregs.voidps.network.client.Instruction
import world.gregs.voidps.network.client.IsaacCipher
import world.gregs.voidps.network.client.instruction.LobbyWorldListRefresh
import world.gregs.voidps.network.login.AccountLoader
import world.gregs.voidps.network.login.protocol.Decoder
import world.gregs.voidps.network.login.protocol.decode.LobbyWorldListRefreshDecoder
import world.gregs.voidps.network.login.protocol.encode.EmailStatus
import world.gregs.voidps.network.login.protocol.encode.loginLobby
import world.gregs.voidps.network.login.protocol.encode.logout
import world.gregs.voidps.network.login.protocol.encode.openUrl
import world.gregs.voidps.network.login.protocol.readString
import world.gregs.voidps.network.login.protocol.writeByte
import world.gregs.voidps.network.login.protocol.writeText
import java.math.BigInteger

class LobbyProtocolTest {
    private val modulus = BigInteger("ea3680fdebf2621da7a33601ba39925ee203b3fc80775cd3727bf27fd8c0791c803e0bdb42b8b5257567177f8569024569da9147cef59009ed016af6007e57a556f1754f09ca84dd39a03287f7e41e8626fd78ab3b53262bd63f2e37403a549980bf3077bd402b82ef5fac269eb3c04d2a9b7712a67a018321ceba6c3bfb8f7f", 16)
    private val key = BigInteger("8330565e649c16d32f841f0b26a97ad044def821164045b176adf0ae25d5e1c0d2206ef9b8ccc7429d194ab33622149096f3436f2a80a7d6b77794d7087dbc4f21239a4012b18afa3d1bede29d63f33bc553885f7117aa5d842231fae613d6e612c651249e66b7c67d565b21e68202798ccdbd0cc6dea3f6d033e719cb75ea01", 16)

    private val instructions = Channel<Instruction>(20)
    private val events = mutableListOf<String>()
    private val accounts = object : AccountLoader {
        override fun used(username: String) = false

        override fun exists(username: String) = false

        override fun password(username: String): String? = null

        override suspend fun load(client: Client, username: String, passwordHash: String, displayMode: Int): SendChannel<Instruction> {
            events.add("world")
            client.send(-1) { writeByte(Response.SUCCESS) }
            return instructions
        }

        override suspend fun loadLobby(client: Client, username: String, passwordHash: String): SendChannel<Instruction> {
            client.onDisconnecting { events.add("left lobby") }
            events.add("lobby")
            client.loginLobby(username, 0, false, EmailStatus.Unregistered, 0, 0, 0, 0, 0, 16, "")
            return instructions
        }
    }
    private val server = LoginServer(arrayOfNulls<Decoder>(256).apply { this[30] = LobbyWorldListRefreshDecoder() }, 634, 10, modulus, BigInteger("10001", 16), accounts)

    @Test
    fun `Lobby reply is read in the same order as the client`() = runTest {
        val output = ByteChannel(autoFlush = true)
        val client = Client(output, IsaacCipher(IntArray(4)), null, "localhost")
        client.loginLobby("Tester", 2, true, EmailStatus.Registered, 3200, 5, 90, 3228, 0x7f000001, 16, "world.test:43595")
        assertEquals(Response.SUCCESS, output.readByte().toInt())
        val packet = output.readPacket(output.readByte().toInt() and 0xff)
        assertEquals(2, packet.readUByte().toInt()) // Rights
        repeat(4) { assertEquals(0, packet.readUByte().toInt()) }
        assertEquals(365, packet.readUShort().toInt()) // Membership days
        assertEquals(3200, packet.readUShort().toInt()) // Day recovery questions were set
        assertEquals(5, packet.readUShort().toInt()) // Unread messages
        assertEquals(3228, packet.readUShort().toInt()) // Last login day
        assertEquals(0x7f000001, packet.readInt()) // Last login address
        assertEquals(3, packet.readUByte().toInt()) // Email registered
        repeat(2) { packet.readUShort() }
        packet.readUByte()
        assertEquals(0, packet.readUByte().toInt())
        assertEquals("Tester", packet.readString())
        packet.readUByte()
        assertEquals(90, packet.readInt()) // Playtime
        assertEquals(16, packet.readUShort().toInt())
        assertEquals(0, packet.readUByte().toInt())
        assertEquals("world.test:43595", packet.readString())
        assertEquals(0L, packet.remaining)
    }

    @Test
    fun `Opened pages are encrypted after the packet's header`() = runTest {
        val output = ByteChannel(autoFlush = true)
        val keys = intArrayOf(1, 2, 3, 4)
        val client = Client(output, IsaacCipher(keys), IsaacCipher(keys), "localhost")
        client.openUrl("https://example.com/m=ticketing/inbox.ws")
        client.openUrl("https://example.com")

        val cipher = IsaacCipher(keys)
        for (url in listOf("https://example.com/m=ticketing/inbox.ws", "https://example.com")) {
            assertEquals(100, (output.readByte() - cipher.nextInt()) and 0xff)
            val packet = output.readPacket(output.readByte().toInt())
            assertEquals(url, packet.readByteArray().map { (it - cipher.nextInt()).toByte() }.toByteArray().decodeToString())
        }
    }

    @Test
    fun `Logout goes to the lobby or login screen`() = runTest {
        val output = ByteChannel(autoFlush = true)
        val client = Client(output, IsaacCipher(IntArray(4)), null, "localhost")
        client.logout(toLobby = true)
        client.logout()
        assertEquals(60, output.readByte().toInt())
        assertEquals(55, output.readByte().toInt())
    }

    @Test
    fun `Lobby login doesn't take a place in the world`() = runTest {
        val connection = login(Request.LOBBY)

        assertEquals(Response.SUCCESS, connection.reply())
        assertEquals(listOf("lobby"), events)
        assertTrue(server.online.isEmpty())
        connection.input.writeByte(30 + IsaacCipher(IntArray(4)).nextInt())
        connection.input.writeInt(42)
        advanceUntilIdle()
        assertEquals(LobbyWorldListRefresh(42), instructions.tryReceive().getOrNull())
        connection.job.cancelAndJoin()
    }

    @Test
    fun `Second lobby login is refused`() = runTest {
        val first = login(Request.LOBBY)
        val second = login(Request.LOBBY)

        assertEquals(Response.ACCOUNT_ONLINE, second.reply())
        assertEquals(listOf("lobby"), events)
        first.job.cancelAndJoin()
    }

    @Test
    fun `Lobby login is refused for a player in the world`() = runTest {
        val world = login(Request.LOGIN)
        val lobby = login(Request.LOBBY)

        assertEquals(Response.ACCOUNT_ONLINE, lobby.reply())
        assertEquals(listOf("world"), events)
        world.job.cancelAndJoin()
    }

    @Test
    fun `Entering the world finishes the lobby session first`() = runTest {
        val lobby = login(Request.LOBBY)
        val world = login(Request.LOGIN)

        assertEquals(Response.SUCCESS, world.reply())
        assertEquals(listOf("lobby", "left lobby", "world"), events)
        assertTrue(lobby.job.isCompleted)
        assertEquals(setOf("tester"), server.online)
        world.job.cancelAndJoin()
    }

    private class Connection(val input: ByteChannel, val output: ByteChannel, val job: Job) {
        suspend fun reply(): Int {
            assertEquals(Response.DATA_CHANGE, output.readByte().toInt())
            return output.readByte().toInt()
        }
    }

    private suspend fun TestScope.login(request: Int): Connection {
        val input = ByteChannel(autoFlush = true)
        val output = ByteChannel(autoFlush = true)
        val job = launch { server.connect(input, output, "localhost") }
        val rsa = buildPacket {
            writeByte(10)
            repeat(4) { writeInt(0) }
            writeLong(0L)
            writeText("password")
        }.readByteArray().let { RSA.crypt(it, modulus, key) }
        val xtea = buildPacket {
            writeText("tester")
            writeFully(ByteArray(9)) // Only the first two are read, the rest completes the xtea block
        }.readByteArray().also { Xtea.encipher(it, 0, it.size, IntArray(4)) }
        input.writeByte(request.toByte())
        input.writeShort((6 + rsa.size + xtea.size).toShort())
        input.writeInt(634)
        input.writeShort(rsa.size.toShort())
        input.writeFully(rsa)
        input.writeFully(xtea)
        testScheduler.runCurrent()
        return Connection(input, output, job)
    }
}
