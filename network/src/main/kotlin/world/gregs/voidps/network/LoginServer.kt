package world.gregs.voidps.network

import com.github.michaelbull.logging.InlineLogger
import io.ktor.utils.io.*
import io.ktor.utils.io.core.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.SendChannel
import kotlinx.coroutines.withContext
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
 * Connects a client to their account in the game world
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

    private data class LobbyConnection(
        val client: Client,
        val ready: CompletableDeferred<Unit> = CompletableDeferred(),
        val closed: CompletableDeferred<Unit> = CompletableDeferred(),
    )

    private val lobbies = ConcurrentHashMap<String, LobbyConnection>()

    internal val online: MutableSet<String> = ConcurrentHashMap.newKeySet()

    override suspend fun connect(read: ByteReadChannel, write: ByteWriteChannel, hostname: String) {
        write.respond(Response.DATA_CHANGE)
        var lobby = false
        val packet = withTimeoutOrNull(GameServer.HANDSHAKE_TIMEOUT_MS) {
            val opcode = read.readByte().toInt()
            lobby = opcode == Request.LOBBY
            if (opcode != Request.LOGIN && opcode != Request.RECONNECT && !lobby) {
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
        checkClientVersion(read, packet, write, hostname, lobby)
    }

    private suspend fun checkClientVersion(read: ByteReadChannel, packet: Source, write: ByteWriteChannel, hostname: String, lobby: Boolean) {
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
        validateSession(read, ByteReadPacket(rsa), packet, write, hostname, lobby)
    }

    private suspend fun validateSession(read: ByteReadChannel, rsa: Source, packet: Source, write: ByteWriteChannel, hostname: String, lobby: Boolean) {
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
        if (lobby) {
            xtea.readUByte() // game ID
            xtea.readUByte() // language ID
        } else {
            xtea.readUByte() // social login
        }
        val displayMode = if (lobby) 0 else xtea.readUByte().toInt()
        if (!validate(write, username, password, hostname, lobby)) {
            return
        }
        val client = createClient(write, isaacKeys, hostname)
        val name = username.lowercase()
        val connection = LobbyConnection(client)
        if (lobby) {
            val claimed = synchronized(online) {
                !online.contains(name) && lobbies.putIfAbsent(name, connection) == null
            }
            if (!claimed) {
                client.disconnect(Response.ACCOUNT_ONLINE)
                return
            }
        }
        client.onDisconnected {
            if (!lobby) {
                online.remove(name)
            }
            read.cancel()
        }
        try {
            if (!lobby) {
                lobbies.remove(name)?.let {
                    it.ready.await()
                    it.client.disconnect()
                    it.closed.await()
                }
            }
            val passwordHash = passwordManager.encrypt(username, password)
            if (lobby) {
                loginLobby(read, client, username, passwordHash, connection.ready)
            } else {
                login(read, client, username, passwordHash, displayMode)
            }
        } finally {
            withContext(NonCancellable) {
                try {
                    client.exit()
                    client.disconnect()
                } finally {
                    if (lobby) {
                        lobbies.remove(name, connection)
                        connection.closed.complete(Unit)
                    }
                }
            }
        }
    }

    suspend fun validate(write: ByteWriteChannel, username: String, password: String, hostname: String, lobby: Boolean = false): Boolean {
        if (attempts.blocked(username, hostname)) {
            write.finish(Response.LOGIN_ATTEMPTS_EXCEEDED)
            return false
        }
        val response = passwordManager.validate(username, password)
        if (response == Response.INVALID_CREDENTIALS) {
            attempts.failed(username, hostname)
        }
        if (response != Response.SUCCESS) {
            write.finish(response)
            return false
        }
        attempts.succeeded(username)
        val name = username.lowercase()
        if (lobby) {
            if (online.contains(name) || lobbies.containsKey(name)) {
                write.finish(Response.ACCOUNT_ONLINE)
                return false
            }
            return true
        }
        if (!synchronized(online) { online.add(name) }) {
            write.finish(Response.ACCOUNT_ONLINE)
            return false
        }
        if (online.size >= loginLimit) {
            online.remove(name)
            write.finish(Response.WORLD_FULL)
            return false
        }
        return true
    }

    private fun createClient(write: ByteWriteChannel, isaacKeys: IntArray, hostname: String): Client {
        val inCipher = IsaacCipher(isaacKeys)
        for (i in isaacKeys.indices) {
            isaacKeys[i] += 50
        }
        val outCipher = IsaacCipher(isaacKeys)
        return Client(write, inCipher, outCipher, hostname)
    }

    suspend fun login(read: ByteReadChannel, client: Client, username: String, passwordHash: String, displayMode: Int) {
        try {
            val instructions = accounts.load(client, username, passwordHash, displayMode) ?: return
            readPackets(client, instructions, read)
        } catch (e: ClosedByteChannelException) {
            if (!client.disconnected) {
                throw e
            }
        } finally {
            withContext(NonCancellable) {
                client.exit()
                client.disconnect()
            }
        }
    }

    private suspend fun loginLobby(read: ByteReadChannel, client: Client, username: String, passwordHash: String, ready: CompletableDeferred<Unit>) {
        val session = try {
            accounts.loadLobby(client, username, passwordHash)
        } catch (exception: Exception) {
            client.disconnect()
            throw exception
        } finally {
            ready.complete(Unit)
        }
        try {
            if (session != null) {
                readPackets(client, read, session::handle)
            } else if (!client.disconnected) {
                client.disconnect(Response.LOGIN_SERVER_REJECTED_SESSION)
            }
        } finally {
            withContext(NonCancellable) {
                client.exit()
                client.disconnect()
            }
        }
    }

    private suspend fun readPackets(client: Client, instructions: SendChannel<Instruction>, read: ByteReadChannel) = readPackets(client, read) { instructions.send(it) }

    private suspend fun readPackets(client: Client, read: ByteReadChannel, handle: suspend (Instruction) -> Unit) {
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
            handle(decoder.decode(packet) ?: continue)
        }
    }

    companion object {
        private val logger = InlineLogger()

        private const val IDLE_TIMEOUT_MS = 60_000L

        fun load(properties: Properties, protocol: Array<Decoder?>, loader: AccountLoader): LoginServer {
            val gameModulus = BigInteger(properties.getProperty("security.game.modulus"), 16)
            val gamePrivate = BigInteger(properties.getProperty("security.game.private"), 16)
            val revision = properties.getProperty("server.revision").toInt()
            val maxPlayers = properties.getProperty("world.players.max").toInt()
            return LoginServer(protocol, revision, maxPlayers, gameModulus, gamePrivate, loader)
        }
    }
}
