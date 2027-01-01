package world.gregs.voidps.storage

import com.github.michaelbull.logging.InlineLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.SqlExpressionBuilder.inList
import org.jetbrains.exposed.sql.SqlExpressionBuilder.less
import org.jetbrains.exposed.sql.SqlExpressionBuilder.neq
import org.jetbrains.exposed.sql.statements.UpdateBuilder
import org.jetbrains.exposed.sql.transactions.transaction
import org.postgresql.PGConnection
import world.gregs.voidps.engine.data.SharedPlayer
import world.gregs.voidps.engine.data.Worlds
import world.gregs.voidps.engine.data.Worlds.Claim
import world.gregs.voidps.engine.data.exchange.ExchangeMarket
import world.gregs.voidps.engine.entity.character.player.chat.clan.ClanRank
import world.gregs.voidps.network.login.LoginAttempts
import world.gregs.voidps.network.login.protocol.encode.WorldListing
import java.sql.Connection
import java.sql.DriverManager
import java.util.Properties
import java.util.concurrent.ConcurrentHashMap

/**
 * Shares accounts between worlds using the same database.
 *
 * Each world proves it's still running with a heartbeat. A world which hasn't been heard from for [EXPIRY_MS] is treated
 * as stopped, so its accounts can be claimed by others; if it's still running it finds out on its next heartbeat and
 * they're kicked. [DatabaseStorage] refuses saves for accounts the world no longer holds.
 *
 * @param settings values which have to be the same for every world sharing accounts
 * @param listing how this world is described to the others
 * @param present lowercase names of the accounts using this world, including the lobby
 * @param saving whether an account still has to be saved
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DatabaseWorlds(
    private val worldId: Int,
    private val settings: Map<String, String>,
    private val url: String,
    private val username: String,
    private val password: String,
    private val game: CoroutineDispatcher,
    private val listing: () -> WorldListing,
    private val present: () -> Set<String>,
    private val saving: (String) -> Boolean,
) : Worlds {
    private val logger = InlineLogger()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // One at a time so a session isn't claimed again before it was released
    private val ordered = Dispatchers.IO.limitedParallelism(1)
    private val handlers = ConcurrentHashMap<String, (List<String>) -> Unit>()

    @Volatile
    private var others: List<WorldListing> = emptyList()

    @Volatile
    private var sessions: Map<String, Int> = emptyMap()

    // Changes are applied in the order they were read
    private val changes = Mutex()
    private var players: Map<String, SharedPlayer> = emptyMap()
    private var changed: ((String, SharedPlayer?) -> Unit)? = null

    /** Latest details of players on this world which haven't been written yet */
    private val unshared = ConcurrentHashMap<String, SharedPlayer>()

    /** Accounts which changed without other worlds being told yet */
    private val unsent = ConcurrentHashMap.newKeySet<String>()

    @Volatile
    private var listener: Connection? = null

    /** Whether other worlds are kept from starting with the same id, see [lock] */
    private var locked = false

    private val market = DatabaseMarket(worldId, this, scope, game)

    override val shared = true

    override fun start() {
        val connection = connect()
        var waited = 0L
        locked = lock(connection)
        while (!locked && waited < LOCK_MS) {
            // The database can take a moment to notice this world stopped when it's restarted
            Thread.sleep(LOCK_RETRY_MS)
            waited += LOCK_RETRY_MS
            locked = lock(connection)
        }
        try {
            join()
        } catch (e: Exception) {
            connection.close()
            throw e
        }
        runBlocking {
            refresh()
            market.heartbeat()
        }
        scope.launch { heartbeats() }
        scope.launch { listen(connection) }
        logger.info { "Sharing accounts with ${others.count { it.online }} other worlds." }
    }

    /**
     * Lets other worlds know about this one, unless it can't share accounts with them
     */
    private fun join() {
        val own = listing()
        locking {
            val now = now()
            check(locked || stopped(now)) { "World $worldId is already running, every world sharing accounts needs its own world.id." }
            for (row in WorldsTable.selectAll().where { WorldsTable.id neq worldId }) {
                if (now - row[WorldsTable.heartbeat] < EXPIRY_MS) {
                    val theirs = row[WorldsTable.settings].lines().associate { it.substringBefore('=') to it.substringAfter('=') }
                    val different = (settings.keys + theirs.keys).filter { settings[it] != theirs[it] }
                    check(different.isEmpty()) { "Can't share accounts with world ${row[WorldsTable.id]} as it has different values for: ${different.joinToString()}." }
                }
            }
            WorldsTable.upsert { write(it, own, now) }
            SessionsTable.deleteWhere { world eq worldId }
        }
    }

    /**
     * Held for as long as the [connection], so a world which crashed can start again straight away.
     */
    private fun lock(connection: Connection): Boolean = connection.createStatement().use { statement ->
        statement.executeQuery("SELECT pg_try_advisory_lock($LOCK, $worldId)").use { it.next() && it.getBoolean(1) }
    }

    /**
     * Whether whoever still holds the [lock] is gone without the database having noticed
     */
    private fun stopped(now: Long): Boolean = WorldsTable.select(WorldsTable.heartbeat).where { WorldsTable.id eq worldId }.any { now - it[WorldsTable.heartbeat] >= EXPIRY_MS }

    override fun stop() {
        scope.cancel()
        listener?.close()
        runBlocking(ordered) {
            locking {
                SessionsTable.deleteWhere { world eq worldId }
                // Kept so the lobby can show it's offline
                val now = now()
                WorldsTable.update({ WorldsTable.id eq worldId }) { it[heartbeat] = now - EXPIRY_MS }
            }
        }
    }

    override fun exchange(): ExchangeMarket = market

    override fun list(): List<WorldListing> = others + listing()

    override fun world(account: String): Int? = sessions[account.lowercase()]

    override suspend fun claim(account: String, edit: Boolean): Claim = withContext(ordered) {
        val name = account.lowercase()
        val claim = locking {
            val now = now()
            val row = SessionsTable.selectAll().where { SessionsTable.account eq name }.forUpdate().singleOrNull()
            val holder = row?.get(SessionsTable.world)
            when {
                row == null -> SessionsTable.insert {
                    it[SessionsTable.account] = name
                    it[world] = worldId
                    it[since] = now
                }
                holder == worldId && (edit || !row[SessionsTable.leaving]) -> return@locking Claim.Held
                holder == worldId || expired(holder!!, now) -> SessionsTable.update({ SessionsTable.account eq name }) {
                    it[world] = worldId
                    it[leaving] = false
                    it[variables] = emptyList()
                    it[since] = now
                }
                row[SessionsTable.leaving] -> return@locking Claim.Leaving
                else -> return@locking Claim.Online
            }
            Claim.Granted
        }
        if (claim == Claim.Granted) {
            sessions = sessions + (name to worldId)
        }
        claim
    }

    override fun leaving(account: String) = change(account) { name ->
        SessionsTable.update({ (SessionsTable.account eq name) and (SessionsTable.world eq worldId) }) {
            it[leaving] = true
        }
    }

    override fun release(account: String) {
        unshared.remove(account.lowercase())
        change(account) { name ->
            if (SessionsTable.deleteWhere { (SessionsTable.account eq name) and (world eq worldId) } > 0) {
                notify(PLAYER, name)
            }
            sessions = sessions - name
        }
    }

    override fun share(player: SharedPlayer) {
        val name = player.account.lowercase()
        unshared[name] = player
        shareLatest(name)
    }

    /**
     * Tried again with the next heartbeat if it couldn't be written
     */
    private fun shareLatest(name: String) {
        scope.launch(ordered) {
            val player = unshared[name] ?: return@launch
            try {
                locking { update(name, player) }
                unshared.remove(name, player)
            } catch (e: Exception) {
                logger.error(e) { "Error sharing ${player.account} with other worlds." }
            }
        }
    }

    private fun Transaction.update(name: String, player: SharedPlayer) {
        val updated = SessionsTable.update({ (SessionsTable.account eq name) and (SessionsTable.world eq worldId) }) {
            it[variables] = player.variables.map { (key, value) -> "$key=$value" }
            it[lobby] = player.lobby
            it[friends] = player.friends.keys.toList()
            it[ranks] = player.friends.values.map { rank -> rank.name }
            it[ignores] = player.ignores
            it[channel] = player.channel
        }
        if (updated > 0) {
            notify(PLAYER, name)
        }
    }

    override fun changed(handler: (account: String, player: SharedPlayer?) -> Unit) {
        changed = handler
    }

    private fun change(account: String, block: Transaction.(String) -> Unit) {
        scope.launch(ordered) {
            try {
                locking { block(account.lowercase()) }
            } catch (e: Exception) {
                // Heartbeats clear up sessions nobody is using
                logger.error(e) { "Error updating the session of $account." }
            }
        }
    }

    override fun send(type: String, vararg args: String, world: Int) {
        scope.launch(ordered) {
            try {
                locking { notify(type, *args, world = world) }
            } catch (e: Exception) {
                logger.error(e) { "Error sending $type to other worlds." }
                if (type == ACCOUNT) {
                    unsent.addAll(args)
                }
            }
        }
    }

    /**
     * Delivered to other worlds when the transaction is committed
     */
    private fun Transaction.notify(type: String, vararg args: String, world: Int = 0) {
        val payload = (listOf(world.toString(), worldId.toString(), type) + args).joinToString(SEPARATOR)
        exec("SELECT pg_notify('$CHANNEL', ?)", listOf(TextColumnType() to payload)) {}
    }

    override fun receive(type: String, handler: (args: List<String>) -> Unit) {
        handlers[type] = handler
    }

    override fun botAccount(name: String) = "${Worlds.botPrefix(worldId)}$name"

    override suspend fun reserveName(name: String, account: String): Boolean {
        val display = name.lowercase()
        val owner = account.lowercase()
        try {
            while (true) {
                // Again if whoever had it gave it up just now
                return withContext(Dispatchers.IO) { reserve(display, owner) } ?: continue
            }
        } finally {
            withContext(NonCancellable + game) {}
        }
    }

    /**
     * @return null if it was reserved by someone who has since given it up
     */
    private fun reserve(display: String, owner: String): Boolean? = locking {
        val now = now()
        NamesTable.deleteWhere { since less now - NAME_EXPIRY_MS }
        NamesTable.insertIgnore {
            it[name] = display
            it[account] = owner
            it[since] = now
        }
        val holder = NamesTable.selectAll().where { NamesTable.name eq display }.forUpdate().singleOrNull()?.get(NamesTable.account) ?: return@locking null
        if (holder != owner) {
            return@locking false
        }
        val free = !nameUsed(display, owner)
        if (free) {
            // Only the last one asked for is kept
            NamesTable.deleteWhere { (account eq owner) and (name neq display) }
        } else {
            NamesTable.deleteWhere { name eq display }
        }
        free
    }

    override suspend fun releaseName(name: String, account: String) {
        try {
            withContext(Dispatchers.IO) {
                locking {
                    NamesTable.deleteWhere { (NamesTable.name eq name.lowercase()) and (NamesTable.account eq account.lowercase()) }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.error(e) { "Unable to give up the name '$name' of $account." }
        }
    }

    /**
     * Whether an account other than [owner] was saved with [name], bots can have the same as a player
     */
    private fun nameUsed(name: String, owner: String): Boolean {
        val accounts = AccountsTable.select(AccountsTable.name).where { LowerCase(AccountsTable.name) eq name }.map { it[AccountsTable.name] }
        val displays = VariablesTable.join(AccountsTable, JoinType.INNER, VariablesTable.playerId, AccountsTable.id)
            .select(AccountsTable.name)
            .where { (VariablesTable.name eq "display_name") and (LowerCase(VariablesTable.string) eq name) }
            .map { it[AccountsTable.name] }
        return (accounts + displays).any { it.lowercase() != owner && !Worlds.isBotAccount(it) }
    }

    override fun loginAttempts(): LoginAttempts = DatabaseLoginAttempts()

    private suspend fun heartbeats() {
        while (scope.isActive) {
            delay(HEARTBEAT_MS)
            try {
                heartbeat()
            } catch (e: Exception) {
                logger.error(e) { "World heartbeat failed." }
            }
        }
    }

    internal suspend fun heartbeat() {
        // Before reading sessions, otherwise anyone who logged in since would look like they'd lost theirs
        val (own, present) = withContext(game) { listing() to present() }
        withContext(ordered) {
            locking {
                val now = now()
                WorldsTable.upsert { write(it, own, now) }
                val unused = SessionsTable
                    .select(SessionsTable.account)
                    .where { (SessionsTable.world eq worldId) and (SessionsTable.since less now - EXPIRY_MS) }
                    .map { it[SessionsTable.account] }
                    .filter { it !in present && !saving(it) }
                SessionsTable.deleteWhere { (world eq worldId) and (account inList unused) }
            }
        }
        unshared.keys.forEach(::shareLatest)
        for (account in unsent) {
            unsent.remove(account)
            send(ACCOUNT, account)
        }
        refresh()
        market.heartbeat(present)
        val missing = present.filter { sessions[it] != worldId }
        if (missing.isNotEmpty()) {
            withContext(game) {
                for (account in missing) {
                    handlers["kick"]?.invoke(listOf(account))
                }
            }
        }
    }

    private suspend fun refresh() = changes.withLock {
        val current = withContext(ordered) { load() }
        apply(players.keys - current.keys, current.filter { (account, player) -> players[account] != player })
    }

    private fun load(): Map<String, SharedPlayer> = locking {
        val now = now()
        WorldsTable.deleteWhere { heartbeat less now - FORGET_MS }
        others = WorldsTable.selectAll()
            .where { WorldsTable.id neq worldId }
            .map {
                WorldListing(
                    id = it[WorldsTable.id],
                    flags = it[WorldsTable.flags],
                    activity = it[WorldsTable.activity],
                    address = it[WorldsTable.address],
                    players = if (now - it[WorldsTable.heartbeat] < EXPIRY_MS) it[WorldsTable.players] else WorldListing.OFFLINE,
                    country = it[WorldsTable.country],
                    location = it[WorldsTable.location],
                )
            }
        val rows = SessionsTable.selectAll().toList()
        sessions = rows.associate { it[SessionsTable.account] to it[SessionsTable.world] }
        val worlds = others.filter { it.online }.map { it.id }
        rows.filter { it[SessionsTable.world] in worlds }.mapNotNull(::player).associateBy { it.account }
    }

    /**
     * @return null if they haven't entered the world or lobby yet
     */
    private fun player(row: ResultRow): SharedPlayer? {
        val variables = row[SessionsTable.variables].associate { it.substringBefore('=') to it.substringAfter('=') }
        if (variables.isEmpty()) {
            return null
        }
        return SharedPlayer(
            account = row[SessionsTable.account],
            world = row[SessionsTable.world],
            lobby = row[SessionsTable.lobby],
            variables = variables,
            friends = row[SessionsTable.friends].zip(row[SessionsTable.ranks]) { friend, rank -> friend to ClanRank.valueOf(rank) }.toMap(),
            ignores = row[SessionsTable.ignores],
            channel = row[SessionsTable.channel],
        )
    }

    private suspend fun apply(removed: Set<String>, updated: Map<String, SharedPlayer>) {
        players = players - removed + updated
        val changed = changed ?: return
        if (removed.isEmpty() && updated.isEmpty()) {
            return
        }
        withContext(game) {
            for (account in removed) {
                changed(account, null)
            }
            for ((account, player) in updated) {
                changed(account, player)
            }
        }
    }

    private suspend fun playerChanged(account: String) = changes.withLock {
        val player = withContext(ordered) {
            locking {
                val row = SessionsTable.selectAll().where { (SessionsTable.account eq account) and (SessionsTable.world neq worldId) }.singleOrNull()
                sessions = if (row == null) sessions.filterNot { (key, world) -> key == account && world != worldId } else sessions + (account to row[SessionsTable.world])
                row?.let(::player)
            }
        }
        if (player != null) {
            apply(emptySet(), mapOf(account to player))
        } else if (account in players) {
            apply(setOf(account), emptyMap())
        }
    }

    private fun connect(): Connection {
        val properties = Properties().apply {
            this["user"] = username
            this["password"] = password
            this["ApplicationName"] = "world $worldId messages"
        }
        return DriverManager.getConnection(url, properties).also { listener = it }
    }

    private suspend fun listen(first: Connection) {
        var next: Connection? = first
        while (scope.isActive) {
            try {
                (next ?: connect().also { locked = false }).use { connection ->
                    next = null
                    connection.createStatement().use { it.execute("LISTEN $CHANNEL") }
                    withContext(game) { handlers[Worlds.MISSED]?.invoke(emptyList()) }
                    val notifications = connection.unwrap(PGConnection::class.java)
                    while (scope.isActive) {
                        if (!locked) {
                            locked = lock(connection)
                        }
                        val received = notifications.getNotifications(LISTEN_MS)
                        if (received.isNullOrEmpty()) {
                            // Waiting for messages doesn't fail when the database is gone without closing the connection
                            check(connection.isValid(VALID_SECONDS)) { "Connection for messages from other worlds was lost." }
                            continue
                        }
                        for (notification in received) {
                            received(notification.parameter)
                        }
                    }
                }
            } catch (e: Exception) {
                if (scope.isActive) {
                    logger.error(e) { "Lost messages from other worlds, reconnecting." }
                    delay(RECONNECT_MS)
                }
            }
        }
    }

    private suspend fun received(payload: String) {
        val parts = payload.split(SEPARATOR)
        val target = parts[0].toInt()
        val from = parts[1].toInt()
        if (from == worldId || target != 0 && target != worldId) {
            return
        }
        if (parts[2] == PLAYER) {
            return playerChanged(parts[3])
        }
        val handler = handlers[parts[2]] ?: return
        withContext(game) {
            try {
                handler(parts.drop(3))
            } catch (e: Exception) {
                logger.error(e) { "Error handling ${parts[2]} from world $from." }
            }
        }
    }

    private fun WorldsTable.write(statement: UpdateBuilder<*>, world: WorldListing, now: Long) {
        statement[id] = world.id
        statement[flags] = world.flags
        statement[activity] = world.activity
        statement[address] = world.address
        statement[players] = world.players
        statement[country] = world.country
        statement[location] = world.location
        statement[heartbeat] = now
        statement[settings] = this@DatabaseWorlds.settings.toSortedMap().entries.joinToString("\n") { "${it.key}=${it.value}" }
    }

    internal fun expired(world: Int, now: Long): Boolean {
        val heartbeat = WorldsTable.select(WorldsTable.heartbeat).where { WorldsTable.id eq world }.singleOrNull()?.get(WorldsTable.heartbeat) ?: return true
        return now - heartbeat >= EXPIRY_MS
    }

    companion object {
        /**
         * Sessions are locked by row, the default isolation would only fail changes to other accounts made at the same time
         */
        internal fun <T> locking(block: Transaction.() -> T): T = transaction(Connection.TRANSACTION_READ_COMMITTED) { block() }

        internal const val EXPIRY_MS = 60_000L
        private const val FORGET_MS = 7 * 24 * 60 * 60_000L
        private const val NAME_EXPIRY_MS = 24 * 60 * 60_000L
        private const val HEARTBEAT_MS = 10_000L
        private const val LISTEN_MS = 1_000
        private const val RECONNECT_MS = 1_000L
        private const val VALID_SECONDS = 5
        private const val CHANNEL = "worlds"
        private const val LOCK = 0x766f6964
        private const val LOCK_MS = 2_000L
        private const val LOCK_RETRY_MS = 100L
        private const val PLAYER = "player"
        private const val ACCOUNT = "account"
        private const val SEPARATOR = "\u001F"

        /**
         * The database's clock, as worlds could be on machines with different ones
         */
        internal fun Transaction.now(): Long = exec("SELECT (EXTRACT(EPOCH FROM clock_timestamp()) * 1000)::BIGINT") {
            it.next()
            it.getLong(1)
        }!!
    }
}
