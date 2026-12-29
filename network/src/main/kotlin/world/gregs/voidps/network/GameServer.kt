package world.gregs.voidps.network

import com.github.michaelbull.logging.InlineLogger
import io.ktor.network.selector.*
import io.ktor.network.sockets.*
import io.ktor.util.network.*
import io.ktor.utils.io.*
import kotlinx.coroutines.*
import kotlinx.io.EOFException
import world.gregs.voidps.cache.Cache
import world.gregs.voidps.network.client.ConnectionTracker
import world.gregs.voidps.network.login.protocol.finish
import world.gregs.voidps.network.login.registration.RegistrationResponse
import java.nio.channels.ClosedChannelException
import java.util.*
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/**
 * A network server for client's to connect to the game with
 */
class GameServer(
    private val fileServer: Server,
    private val connections: ConnectionTracker,
    private val maxConnections: Int = DEFAULT_MAX_CONNECTIONS,
) {
    private val open = AtomicInteger()
    private var job: Job? = null
    private var dispatcher: ExecutorCoroutineDispatcher? = null
    private var server: ServerSocket? = null
    var loginServer: Server? = null
    var registrationServer: RegistrationServer? = null

    fun start(port: Int): Job {
        Runtime.getRuntime().addShutdownHook(thread(start = false) { stop() })
        val executor = Executors.newCachedThreadPool()
        val dispatcher = executor.asCoroutineDispatcher()
        this.dispatcher = dispatcher
        try {
            val selector = ActorSelectorManager(dispatcher)
            runBlocking {
                this@GameServer.server = aSocket(selector).tcp().bind(port = port)
            }
        } catch (exception: Exception) {
            stop()
            throw exception
        }
        val server = server!!
        val scope = CoroutineScope(dispatcher)
        job = scope.launch {
            try {
                supervisorScope {
                    logger.info { "Listening for requests on port $port..." }
                    while (isActive) {
                        val socket = try {
                            server.accept()
                        } catch (e: ClosedChannelException) {
                            // stop() closes the socket right after cancelling, which can land between the isActive check and accept()
                            if (isActive) {
                                throw e
                            }
                            break
                        }
                        if (open.incrementAndGet() > maxConnections) {
                            open.decrementAndGet()
                            logger.warn { "Connection limit of $maxConnections reached, rejecting ${socket.remoteAddress}" }
                            socket.close()
                            continue
                        }
                        launch(dispatcher + exceptionHandler) {
                            try {
                                logger.trace { "New connection accepted ${socket.remoteAddress}" }
                                socket.use {
                                    val read = socket.openReadChannel()
                                    val write = socket.openWriteChannel(autoFlush = false)
                                    connect(read, write, socket.remoteAddress.toJavaAddress().hostname)
                                }
                            } finally {
                                open.decrementAndGet()
                            }
                        }
                    }
                }
            } finally {
                stop()
            }
        }
        return job!!
    }

    suspend fun connect(read: ByteReadChannel, write: ByteWriteChannel, hostname: String) {
        if (!connections.add(hostname)) {
            write.finish(Response.LOGIN_LIMIT_EXCEEDED)
            return
        }
        try {
            val opcode = withTimeoutOrNull(HANDSHAKE_TIMEOUT_MS) { read.readByte().toInt() }
            if (opcode == null) {
                logger.trace { "Handshake timed out: $hostname" }
                return
            }
            when (opcode) {
                Request.CONNECT_LOGIN -> loginServer?.connect(read, write, hostname)
                    ?: write.finish(Response.LOGIN_SERVER_OFFLINE)
                Request.CONNECT_JS5 -> fileServer.connect(read, write, hostname)
                Request.SIGN_UP, Request.CREATE_ACCOUNT -> registrationServer?.connect(opcode, read, write, hostname)
                    ?: write.finish(RegistrationResponse.UNAVAILABLE)
                else -> {
                    logger.trace { "Invalid sync session id: $opcode" }
                    write.finish(Response.INVALID_LOGIN_SERVER)
                }
            }
        } finally {
            connections.remove(hostname)
        }
    }

    fun stop() {
        if (job == null) {
            return
        }
        job?.cancel()
        job = null
        dispatcher?.close()
        server?.close()
        connections.clear()
    }

    companion object {

        fun load(cache: Cache, properties: Properties): GameServer {
            val limit = properties.getProperty("network.maxClientPerIP").toInt()
            val maxConnections = properties.getProperty("network.maxConnections")?.toInt() ?: DEFAULT_MAX_CONNECTIONS
            val fileServer = FileServer.load(cache, properties)
            return GameServer(fileServer, ConnectionTracker(limit), maxConnections)
        }

        private const val DEFAULT_MAX_CONNECTIONS = 4096
        const val HANDSHAKE_TIMEOUT_MS = 10_000L

        private val logger = InlineLogger()
        private val exceptionHandler = CoroutineExceptionHandler { context, throwable ->
            if (throwable is ClosedByteChannelException && throwable.message == "Connection reset") {
                logger.trace { "Connection reset: ${context.job}" }
            } else if (throwable is EOFException && throwable.message == "Not enough data available") {
                logger.trace { "EOF disconnection: ${context.job}" }
            } else {
                logger.error(throwable) { "Connection error" }
            }
        }
    }
}
