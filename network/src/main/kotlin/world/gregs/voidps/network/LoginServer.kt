package world.gregs.voidps.network

import com.github.michaelbull.logging.InlineLogger
import io.ktor.utils.io.*
import io.ktor.utils.io.core.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.SendChannel
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.Source
import kotlinx.io.readByteArray
import kotlinx.io.readUByte
import kotlinx.io.readUShort
import world.gregs.voidps.cache.secure.RSA
import world.gregs.voidps.network.client.Client
import world.gregs.voidps.network.client.Instruction
import world.gregs.voidps.network.client.IsaacCipher
import world.gregs.voidps.network.login.AccountLoader
import world.gregs.voidps.network.login.AccountNames
import world.gregs.voidps.network.login.LoginAttempts
import world.gregs.voidps.network.login.PasswordManager
import world.gregs.voidps.network.login.protocol.*
import java.math.BigInteger
import java.util.*
import java.util.concurrent.ConcurrentHashMap

/**
 * Connects a client to their account in the game world or the lobby
 */
class LoginServer(
    private val protocol: Array<Decoder?>,
    private val revision: Int,
    private val loginLimit: Int,
    private val modulus: BigInteger,
    private val private: BigInteger,
    private val accounts: AccountLoader,
    private val passwordManager: PasswordManager = PasswordManager(accounts),
    private val attempts: LoginAttempts = LoginAttempts(),
) : Server {

    private class LobbyConnection(val client: Client) {
        val closed = CompletableDeferred<Unit>()
    }

    internal val online: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val lobby = ConcurrentHashMap<String, LobbyConnection>()

    override suspend fun connect(read: ByteReadChannel, write: ByteWriteChannel, hostname: String) {
        write.respond(Response.DATA_CHANGE)
        var opcode = 0
        val packet = withTimeoutOrNull(GameServer.HANDSHAKE_TIMEOUT_MS) {
            opcode = read.readByte().toInt()
            if (opcode != Request.LOGIN && opcode != Request.RECONNECT && opcode != Request.LOBBY) {
                logger.trace { "Invalid request id: $opcode" }
                write.finish(Response.LOGIN_SERVER_REJECTED_SESSION)
                return@withTimeoutOrNull null
            }
            val size = read.readShort().toInt() and 0xffff
            read.readPacket(size)
        }
        if (packet == null) {
            return
        }
        checkClientVersion(read, packet, write, hostname, opcode == Request.LOBBY)
    }

    private suspend fun checkClientVersion(read: ByteReadChannel, packet: Source, write: ByteWriteChannel, hostname: String, toLobby: Boolean) {
        val version = packet.readInt()
        if (version != revision) {
            logger.trace { "Invalid client revision: $version" }
            write.finish(Response.GAME_UPDATE)
            return
        }
        val rsaBlockSize = packet.readUShort().toInt()
        if (rsaBlockSize == 0) {
            logger.debug { "Invalid rsa block size." }
            write.finish(Response.COULD_NOT_COMPLETE_LOGIN)
            return
        }
        val data = packet.readByteArray(rsaBlockSize)
        val rsa = RSA.crypt(data, modulus, private)
        validateSession(read, ByteReadPacket(rsa), packet, write, hostname, toLobby)
    }

    private suspend fun validateSession(read: ByteReadChannel, rsa: Source, packet: Source, write: ByteWriteChannel, hostname: String, toLobby: Boolean) {
        val sessionId = rsa.readUByte().toInt()
        if (sessionId != Request.SESSION) {
            logger.debug { "Bad session id $sessionId" }
            write.finish(Response.BAD_SESSION_ID)
            return
        }

        val isaacKeys = IntArray(4)
        for (i in isaacKeys.indices) {
            isaacKeys[i] = rsa.readInt()
        }

        val passwordMarker = rsa.readLong()
        if (passwordMarker != 0L) {
            logger.info { "Incorrect password marker $passwordMarker" }
            write.finish(Response.BAD_SESSION_ID)
            return
        }
        val password: String = rsa.readString()
        val xtea = packet.decryptXtea(isaacKeys)
        val username = AccountNames.normalise(xtea.readString())
        if (toLobby) {
            val passwordHash = authenticate(write, username, password, hostname) ?: return
            connectLobby(read, write, isaacKeys, username, passwordHash, hostname)
            return
        }
        xtea.readUByte() // social login
        val displayMode = xtea.readUByte().toInt()
        val passwordHash = validate(write, username, password, hostname) ?: return
        val client = createClient(write, isaacKeys, hostname)
        client.onDisconnected {
            online.remove(username.lowercase())
            read.cancel()
        }
        login(read, client, username, passwordHash, displayMode)
    }

    private suspend fun connectLobby(read: ByteReadChannel, write: ByteWriteChannel, isaacKeys: IntArray, username: String, passwordHash: String, hostname: String) {
        val name = username.lowercase()
        val client = createClient(write, isaacKeys, hostname)
        val connection = LobbyConnection(client)
        val connected = synchronized(online) { name !in online && lobby.putIfAbsent(name, connection) == null }
        if (!connected) {
            write.finish(Response.ACCOUNT_ONLINE)
            return
        }
        client.onDisconnected {
            read.cancel()
        }
        try {
            login(read, client) { accounts.loadLobby(client, username, passwordHash) }
        } finally {
            lobby.remove(name, connection)
            connection.closed.complete(Unit)
        }
    }

    /**
     * Players enter the world with a new connection, so the one they had to the lobby has to finish first
     */
    private suspend fun leaveLobby(username: String) {
        val connection = lobby[username.lowercase()] ?: return
        connection.client.disconnect()
        connection.closed.await()
    }

    private suspend fun validate(write: ByteWriteChannel, username: String, password: String, hostname: String): String? {
        val passwordHash = authenticate(write, username, password, hostname) ?: return null
        val name = username.lowercase()
        if (!synchronized(online) { online.add(name) }) {
            write.finish(Response.ACCOUNT_ONLINE)
            return null
        }
        if (online.size >= loginLimit) {
            online.remove(name)
            write.finish(Response.WORLD_FULL)
            return null
        }
        return passwordHash
    }

    /**
     * @return the hash [password] was checked against, which could be changed before they're logged in, or null if it's wrong
     */
    private suspend fun authenticate(write: ByteWriteChannel, username: String, password: String, hostname: String): String? {
        if (attempts.blocked(username, hostname)) {
            write.finish(Response.LOGIN_ATTEMPTS_EXCEEDED)
            return null
        }
        accounts.refresh(username)
        val passwordHash = accounts.password(username)
        val response = passwordManager.validate(username, password, passwordHash)
        if (response == Response.INVALID_CREDENTIALS) {
            attempts.failed(username, hostname)
        }
        if (response != Response.SUCCESS) {
            write.finish(response)
            return null
        }
        attempts.succeeded(username)
        return passwordHash ?: passwordManager.encrypt(password)
    }

    private fun createClient(write: ByteWriteChannel, isaacKeys: IntArray, hostname: String): Client {
        val inCipher = IsaacCipher(isaacKeys)
        for (i in isaacKeys.indices) {
            isaacKeys[i] += 50
        }
        val outCipher = IsaacCipher(isaacKeys)
        return Client(write, inCipher, outCipher, hostname)
    }

    suspend fun login(read: ByteReadChannel, client: Client, username: String, passwordHash: String, displayMode: Int) = login(read, client) {
        leaveLobby(username)
        accounts.load(client, username, passwordHash, displayMode)
    }

    private suspend fun login(read: ByteReadChannel, client: Client, load: suspend () -> SendChannel<Instruction>?) {
        try {
            val instructions = load() ?: return
            readPackets(client, instructions, read)
        } catch (e: ClosedByteChannelException) {
            if (!client.disconnected) {
                throw e
            }
        } finally {
            client.exit()
            client.disconnect()
        }
    }

    private suspend fun readPackets(client: Client, instructions: SendChannel<Instruction>, read: ByteReadChannel) {
        while (!client.disconnected) {
            val cipher = client.cipherIn.nextInt()
            val next = withTimeoutOrNull(IDLE_TIMEOUT_MS) { read.readUByte() }
            if (next == null) {
                logger.debug { "Client timed out: ${client.address}" }
                return
            }
            val opcode = (next - cipher) and 0xff // Exhausted due to client termination. Something not written correctly I would guess.
            val decoder = protocol.getOrNull(opcode)
            if (decoder == null) {
                logger.error { "No decoder for message opcode $opcode" }
                return
            }
            val size = when (decoder.length) {
                Decoder.BYTE -> read.readUByte()
                Decoder.SHORT -> read.readUShort()
                else -> decoder.length
            }
            val packet = read.readPacket(size)
            instructions.send(decoder.decode(packet) ?: continue)
        }
    }

    companion object {
        private val logger = InlineLogger()

        private const val IDLE_TIMEOUT_MS = 60_000L

        fun load(properties: Properties, protocol: Array<Decoder?>, loader: AccountLoader, attempts: LoginAttempts = LoginAttempts()): LoginServer {
            val gameModulus = BigInteger(properties.getProperty("security.game.modulus"), 16)
            val gamePrivate = BigInteger(properties.getProperty("security.game.private"), 16)
            val revision = properties.getProperty("server.revision").toInt()
            val maxPlayers = properties.getProperty("world.players.max").toInt()
            return LoginServer(protocol, revision, maxPlayers, gameModulus, gamePrivate, loader, attempts = attempts)
        }
    }
}
