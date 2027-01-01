import content.bot.BotManager
import content.bot.behaviour.NavigationEdgeLoader
import content.bot.behaviour.NavigationGraphLoader
import content.bot.chat.BotChatModel
import content.entity.obj.ObjectTeleportLoader
import content.entity.player.modal.book.BooksLoader
import content.entity.world.music.MusicTrackLoader
import content.social.report.Punishments
import content.social.trade.exchange.GrandExchange
import content.social.trade.exchange.SharedGrandExchange
import content.social.trade.exchange.history.ExchangeHistory
import content.social.trade.lend.LoanReturns
import org.koin.core.scope.Scope
import org.koin.dsl.module
import world.gregs.voidps.cache.Cache
import world.gregs.voidps.engine.Contexts
import world.gregs.voidps.engine.client.instruction.InstructionHandlers
import world.gregs.voidps.engine.client.instruction.InterfaceHandler
import world.gregs.voidps.engine.client.worldList
import world.gregs.voidps.engine.data.AccountLocks
import world.gregs.voidps.engine.data.ConfigFiles
import world.gregs.voidps.engine.data.LobbyStorage
import world.gregs.voidps.engine.data.Reports
import world.gregs.voidps.engine.data.SaveQueue
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.Storage
import world.gregs.voidps.engine.data.Worlds
import world.gregs.voidps.engine.data.definition.AccountDefinitions
import world.gregs.voidps.engine.data.exchange.OpenOffers
import world.gregs.voidps.engine.data.file.FileStorage
import world.gregs.voidps.engine.data.load.Loader
import world.gregs.voidps.engine.entity.character.player.Lobby
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.network.login.protocol.encode.WorldListing
import java.io.File

fun gameModule(files: ConfigFiles) = module {
    single { Reports(get()) }
    single { Punishments(get(), get(), get(), get(), get()) }
    single { LoanReturns(get(), get(), get()) }
    single(createdAtStart = true) { BotManager().load(files) }
    single { BotChatModel().load(files, get()) }
    single { InstructionHandlers(InterfaceHandler(get())) }
    val loadExchange = Settings["grandExchange.enabled", true]
    single(createdAtStart = true) {
        if (loadExchange && !Settings["world.shared", false]) get<Storage>().offers(Settings["grandExchange.offers.activeDays", 0]) else OpenOffers()
    }
    single(createdAtStart = true) {
        if (loadExchange) {
            ExchangeHistory(get<Storage>().priceHistory().toMutableMap()).also { it.calculatePrices() }
        } else {
            ExchangeHistory(mutableMapOf())
        }
    }
    single<GrandExchange>(createdAtStart = true) {
        val market = get<Worlds>().exchange()
        if (loadExchange && market != null) {
            return@single SharedGrandExchange(market, get(), get(), get(), get())
        }
        GrandExchange(get(), get(), if (loadExchange) get<Storage>().claims().toMutableMap() else mutableMapOf(), get(), get(), loaded = loadExchange)
    }
    single {
        if (Settings["storage.type", "files"] == "database") {
            val clazz: Class<*>
            val companion: Class<*>
            try {
                clazz = Class.forName("world.gregs.voidps.storage.DatabaseStorage")
                companion = Class.forName("${clazz.name}\$Companion")
            } catch (_: ClassNotFoundException) {
                throw IllegalStateException("Database class not found; are you compiling using `-PincludeDb`?")
            }
            val method = companion.declaredMethods.first { it.name == "connect" }
            val instance = companion.constructors.first().newInstance(null)
            method.invoke(
                instance,
                Settings["storage.database.username"],
                Settings["storage.database.password"],
                Settings["storage.database.driver"],
                Settings["storage.database.jdbcUrl"],
                Settings["storage.database.poolSize", 2],
            )
            clazz.getConstructor(Int::class.javaObjectType).newInstance(if (Settings["world.shared", false]) Settings.world else null) as Storage
        } else {
            val saves = File(Settings["storage.players.path"])
            if (!saves.exists()) {
                saves.mkdir()
            }
            FileStorage(saves)
        }
    }
    single<Worlds> {
        if (Settings["world.shared", false]) sharedWorlds() else Worlds.Single
    }
}

private fun Scope.sharedWorlds(): Worlds {
    check(Settings["storage.type", "files"] == "database") { "Accounts can only be shared between worlds using database storage." }
    check(!Settings["storage.disabled", false]) { "Accounts can't be shared between worlds without saving them." }
    get<Storage>() // Connects to the database
    val exchange = listOf("enabled", "tax", "tax.limit", "instantOffer", "buyLimit.hours", "offers.activeDays", "priceLimit").joinToString { Settings["grandExchange.$it", ""] }
    val settings = mapOf(
        "version" to SHARED_WORLDS_VERSION.toString(),
        "cache" to get<Cache>().versionTable.contentHashCode().toString(),
        "security.game.modulus" to Settings["security.game.modulus"].hashCode().toString(),
        "security.file.modulus" to Settings["security.file.modulus"].hashCode().toString(),
        "world.experienceRate" to Settings["world.experienceRate", 1.0].toString(),
        "grandExchange" to exchange,
        "world.itemDropRate" to Settings["world.itemDropRate", 1.0].toString(),
    )
    val listing: () -> WorldListing = { worldList().single() }
    val present: () -> Set<String> = {
        (Players.filter { !it.contains("bot") } + Lobby).mapTo(HashSet()) { it.accountName.lowercase() }
    }
    val saving: (String) -> Boolean = { account ->
        // Sessions are lowercase
        val name = get<AccountDefinitions>().getByAccount(account)?.accountName ?: account
        get<SaveQueue>().saving(name) || get<LobbyStorage>().saving(name) || get<AccountLocks>().locked(name)
    }
    return Class.forName("world.gregs.voidps.storage.DatabaseWorlds").constructors.first().newInstance(
        Settings.world,
        settings,
        Settings["storage.database.jdbcUrl"],
        Settings["storage.database.username"],
        Settings["storage.database.password"],
        Contexts.Game,
        listing,
        present,
        saving,
    ) as Worlds
}

/**
 * Increase when worlds running this version couldn't share accounts with ones running the version before
 */
private const val SHARED_WORLDS_VERSION = 1

/**
 * Loaders of every definition and config in the game content.
 */
fun gameLoaders(): List<Loader<*>> = listOf(
    ObjectTeleportLoader,
    MusicTrackLoader,
    BooksLoader,
    NavigationEdgeLoader,
    NavigationGraphLoader,
)

/**
 * Makes the results of [gameLoaders] available through koin.
 */
fun gameDefinitionsModule() = module {
    single { ObjectTeleportLoader.instance }
    single { MusicTrackLoader.instance }
    single { BooksLoader.instance }
}
