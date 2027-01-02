import com.github.michaelbull.logging.InlineLogger
import content.social.trade.exchange.GrandExchange
import content.social.trade.exchange.SharedGrandExchange
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import org.koin.core.logger.Level
import org.koin.core.module.Module
import org.koin.dsl.module
import org.koin.logger.slf4jLogger
import world.gregs.voidps.cache.Cache
import world.gregs.voidps.cache.CacheDownloader
import world.gregs.voidps.cache.Index
import world.gregs.voidps.cache.secure.Huffman
import world.gregs.voidps.engine.*
import world.gregs.voidps.engine.client.PlayerAccountLoader
import world.gregs.voidps.engine.data.*
import world.gregs.voidps.engine.data.definition.*
import world.gregs.voidps.engine.data.load.Loader
import world.gregs.voidps.engine.data.load.LoaderGraph
import world.gregs.voidps.engine.entity.World
import world.gregs.voidps.engine.event.AuditLog
import world.gregs.voidps.engine.event.Wildcards
import world.gregs.voidps.network.GameServer
import world.gregs.voidps.network.LoginServer
import world.gregs.voidps.network.RegistrationServer
import world.gregs.voidps.network.login.protocol.decoders
import world.gregs.voidps.network.login.registration.RegistrationLimiter
import world.gregs.voidps.web.WebServer
import world.gregs.voidps.web.account.AccountService
import java.awt.Desktop
import java.net.URI
import java.nio.file.Paths
import java.util.*
import kotlin.concurrent.thread
import kotlin.io.path.isRegularFile
import kotlin.system.exitProcess

/**
 * @author GregHib <greg@gregs.world>
 * @since April 18, 2020
 */
object Main {

    private val logger = InlineLogger()
    private const val MIN_API_KEY_LENGTH = 32
    lateinit var server: GameServer
        private set

    private lateinit var graph: LoaderGraph
    private lateinit var loaded: Map<Loader<*>, Any>
    private lateinit var cache: Cache

    fun reload(name: String, files: ConfigFiles): List<String> {
        val (reloaded, results) = graph.reload(name, files, cache, loaded)
        loaded = results
        return reloaded
    }

    @JvmStatic
    fun main(args: Array<String>) {
        AuditLog.info("startup")
        val startTime = System.currentTimeMillis()
        val settings = settings()
        val ci = isCi(System.getenv("CI"))
        if (!CacheDownloader.ensure(settings)) {
            return
        }
        ContentLoader.preload()
        val files = CoroutineScope(Dispatchers.IO).async { configFiles() }

        // File server
        val cache = timed("cache") { Cache.load(settings) }
        server = GameServer.load(cache, settings)
        val port = Settings["network.port"].toInt()
        val job = server.start(port)
        AuditLog.info("login online")

        // Content
        val configFiles = runBlocking { files.await() }
        try {
            preload(cache, configFiles)
        } catch (ex: Exception) {
            logger.error(ex) { "Error loading files." }
            server.stop()
            exitProcess(1)
        }

        // Other worlds, before the web server as accounts can't be changed until this world has joined
        val worlds: Worlds = get()
        try {
            (get<GrandExchange>() as? SharedGrandExchange)?.let { worlds.exchange()?.start(it) }
            worlds.start()
        } catch (ex: Exception) {
            logger.error(ex) { "Error joining other worlds." }
            server.stop()
            exitProcess(1)
        }

        // Web server
        var site: WebServer? = null
        if (!ci && Settings["web.server.enabled", true]) {
            try {
                site = webServer(port, cache)
            } catch (ex: Exception) {
                logger.error(ex) { "Error starting webserver." }
                server.stop()
                return
            }
            if (site == null) {
                server.stop()
                return
            }
            AuditLog.info("web online")
        }

        // Login server
        val decoders = decoders(get<Huffman>())
        val accountLoader: PlayerAccountLoader = get()
        val loginServer = LoginServer.load(settings, decoders, accountLoader, worlds.loginAttempts())
        val registrationServer = RegistrationServer.load(settings, accountLoader)

        // Game world
        val stages = getTickStages()
        World.start(configFiles)
        val scope = CoroutineScope(Contexts.Game)
        val engine = GameLoop(stages).start(scope)
        server.loginServer = loginServer
        server.registrationServer = registrationServer
        logger.info { "${Settings["server.name"]} loaded in ${System.currentTimeMillis() - startTime}ms" }
        AuditLog.info("game online")
        if (!ci && site != null && Settings["web.client.open", true]) {
            openWebClient()
        }
        runBlocking {
            try {
                job.join()
            } finally {
                engine.cancel()
                server.stop()
                site?.stop()
                AuditLog.info("game offline")
            }
        }
    }

    private fun openWebClient() {
        val url = "http://localhost:${Settings["web.server.port"]}/play"
        val client = Paths.get(Settings["web.client.path", ""])
        if (!client.isRegularFile()) {
            return
        }
        val page = Paths.get(Settings["web.server.pages"], "play.html")
        if (!page.isRegularFile()) {
            logger.warn { "No webclient page found at $page; run `gradle web:site:run` before opening $url manually." }
            return
        }
        try {
            if (!Desktop.isDesktopSupported()) {
                logger.warn { "Desktop browsing is not supported; open the webclient at $url manually." }
                return
            }
            val desktop = Desktop.getDesktop()
            if (!desktop.isSupported(Desktop.Action.BROWSE)) {
                logger.warn { "Desktop browsing is not supported; open the webclient at $url manually." }
                return
            }
            desktop.browse(URI.create(url))
        } catch (ex: Exception) {
            logger.warn(ex) { "Failed to open the webclient at $url; open it manually." }
        }
    }

    internal fun isCi(value: String?): Boolean = when (value?.trim()?.lowercase()) {
        null, "", "false", "0", "no", "off" -> false
        else -> true
    }

    private fun settings(): Properties = timed("properties") {
        val properties = Settings.load()
        properties.putAll(System.getenv())
        return@timed properties
    }

    private fun preload(cache: Cache, configFiles: ConfigFiles) {
        startKoin {
            slf4jLogger(level = Level.ERROR)
        }
        this.cache = cache
        graph = LoaderGraph(engineLoaders() + gameLoaders())
        loaded = graph.run(configFiles, cache)
        val modules = listOf(
            engineModule(),
            gameModule(configFiles),
            definitionsModule(),
            gameDefinitionsModule(),
            module {
                single(createdAtStart = true) { Huffman().load(cache.data(Index.HUFFMAN, 1)!!) }
                single { loaded.getValue(MapLoader) as MapDefinitions }
                single { cache }
            },
        )
        GlobalContext.loadKoinModules(modules, createEagerInstances = false)
        createEagerInstances(modules)
        engineLoad()
        Wildcards.load(Settings["storage.wildcards"])
        ContentLoader().load()
        Wildcards.update(Settings["storage.wildcards"])
        Runtime.getRuntime().addShutdownHook(
            thread(start = false) {
                World.shutdown()
                AuditLog.save()
            },
        )
    }

    /**
     * Creates all [modules] `createdAtStart` singletons in parallel.
     * Dependencies must be requested with `get()` so koin can block until they're created.
     */
    private fun createEagerInstances(modules: List<Module>) = runBlocking(Dispatchers.Default) {
        val koin = GlobalContext.get()
        modules
            .flatMap { it.eagerInstances }
            .map { factory -> async { koin.get<Any>(factory.beanDefinition.primaryType, factory.beanDefinition.qualifier) } }
            .awaitAll()
    }

    @Suppress("HttpUrlsUsage")
    private fun webServer(port: Int, cache: Cache): WebServer? {
        val path = Paths.get(Settings["web.client.path", ""])
        val webclient = if (path.isRegularFile()) {
            path
        } else {
            logger.warn { "No webclient file found at path: $path; webclient disabled." }
            null
        }
        val apiKey = if (Settings["web.api.enabled", false]) Settings["web.api.token", ""] else null
        if (apiKey != null && apiKey.length < MIN_API_KEY_LENGTH) {
            logger.error { "web.api.token must be at least $MIN_API_KEY_LENGTH characters when web.api.enabled is true, generate one with `openssl rand -hex 32`." }
            return null
        }
        val accounts = apiKey?.let { accountService() }
        val webPort = Settings["web.server.port"].toInt()
        val address = "localhost"
        val webServer = WebServer(webclient, webPort, address, port, get<Storage>(), get<QuestDefinitions>(), cache, apiKey, accounts, get())
        webServer.start(wait = false)
        logger.info { "Webserver online. Play at http://$address:$webPort/play" }
        return webServer
    }

    private fun accountService(): AccountService {
        val limit = Settings["web.api.registration.maxPerIP", 3]
        val minutes = Settings["web.api.registration.windowMinutes", 60L]
        return AccountService(get(), get(), get(), get(), RegistrationLimiter(limit, minutes * 60_000L), get(), get())
    }
}
