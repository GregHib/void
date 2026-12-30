package world.gregs.voidps.web

import io.ktor.server.application.install
import io.ktor.server.application.log
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import io.ktor.server.http.content.staticFiles
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import io.ktor.server.websocket.WebSockets
import io.ktor.server.websocket.pingPeriod
import io.ktor.server.websocket.timeout
import world.gregs.voidps.cache.Cache
import world.gregs.voidps.cache.CacheDelegate
import world.gregs.voidps.cache.definition.decoder.ItemDecoder
import world.gregs.voidps.cache.definition.decoder.NPCDecoder
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.Storage
import world.gregs.voidps.engine.data.Worlds
import world.gregs.voidps.engine.data.configFiles
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.data.definition.NPCDefinitions
import world.gregs.voidps.engine.data.definition.QuestDefinitions
import world.gregs.voidps.engine.data.file.FileStorage
import world.gregs.voidps.web.account.AccountService
import world.gregs.voidps.web.api.route.api
import world.gregs.voidps.web.api.route.apiPlugins
import world.gregs.voidps.web.route.ProxyLimits
import world.gregs.voidps.web.route.proxy
import world.gregs.voidps.web.route.webclient
import java.io.File
import java.nio.file.Path
import java.nio.file.Paths
import kotlin.time.Duration.Companion.seconds

/**
 * @param webclient webclient to serve at /play with its websocket proxy, null to disable
 * @param apiKey shared key trusted backends use for the account api, null to disable
 * @param accounts account api service, set together with [apiKey]
 */
class WebServer(
    webclient: Path?,
    port: Int,
    serverAddress: String,
    serverPort: Int,
    storage: Storage,
    questDefinitions: QuestDefinitions,
    cache: Cache,
    apiKey: String? = null,
    accounts: AccountService? = null,
    worlds: Worlds = Worlds.Single,
) {
    private val embeddedServer = embeddedServer(CIO, port = port) {
        install(WebSockets.Plugin) {
            pingPeriod = 15.seconds
            timeout = 30.seconds
            maxFrameSize = MAX_FRAME_SIZE
            masking = false
        }
        apiPlugins(apiKey = apiKey)
        routing {
            val file = File(Settings["web.server.pages"])
            if (!file.exists() || file.isDirectory && file.list()?.size == 0) {
                get("/") {
                    log.warn("No website found at: $file")
                    call.respondText("No website found, please run `gradle web:site:run`")
                }
            } else {
                staticFiles("/", file)
            }
            if (webclient != null) {
                val limits = ProxyLimits(
                    maxPerHost = Settings["network.maxClientPerIP", 10],
                    maxTotal = Settings["web.proxy.maxConnections", 500],
                )
                proxy(serverAddress, serverPort, limits)
                webclient(webclient)
            }
            api(storage, questDefinitions, cache, accounts, worlds)
        }
    }

    fun start(wait: Boolean = true) {
        embeddedServer.start(wait)
    }

    fun stop() {
        embeddedServer.stop(1000L)
    }

    companion object {
        /** Largest websocket frame accepted from a client; game client packets are far smaller. */
        private const val MAX_FRAME_SIZE = 1024L * 1024L

        @JvmStatic
        fun main(args: Array<String>) {
            Settings.load("./game/src/main/resources/game.properties")
            val files = configFiles()
            val cache: Cache = CacheDelegate(Settings["storage.cache.path"])

            val npcDefinitions = NPCDecoder(true).load(cache)
            NPCDefinitions.init(npcDefinitions).load(files.getValue(Settings["definitions.npcs"]))

            val questDefinitions = QuestDefinitions().load(files.find(Settings["definitions.quests"]))
            ItemDefinitions.init(ItemDecoder().load(cache)).load(files.list(Settings["definitions.items"]))
            val path = Paths.get(Settings["web.client.path"])
            val storage = FileStorage(File(Settings["storage.players.path"]))
            WebServer(path, 8080, "localhost", 43594, storage, questDefinitions, cache).start()
        }
    }
}
