package world.gregs.voidps.storage

import com.github.michaelbull.logging.InlineLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.SqlExpressionBuilder.inList
import org.jetbrains.exposed.sql.SqlExpressionBuilder.less
import org.jetbrains.exposed.sql.SqlExpressionBuilder.notInSubQuery
import world.gregs.voidps.engine.data.exchange.ExchangeChanges
import world.gregs.voidps.engine.data.exchange.ExchangeFill
import world.gregs.voidps.engine.data.exchange.ExchangeLimit
import world.gregs.voidps.engine.data.exchange.ExchangeMarket
import world.gregs.voidps.engine.data.exchange.ExchangeRequest
import world.gregs.voidps.engine.data.exchange.OfferState
import world.gregs.voidps.storage.DatabaseWorlds.Companion.locking
import world.gregs.voidps.storage.DatabaseWorlds.Companion.now
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Shares the Grand Exchange between worlds using the same database.
 *
 * The world in [ExchangeLeaderTable] matches offers for as long as it's running, checked with every [commit] so one which
 * was replaced can't change anything.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class DatabaseMarket(
    private val worldId: Int,
    private val worlds: DatabaseWorlds,
    private val scope: CoroutineScope,
    private val game: CoroutineDispatcher,
) : ExchangeMarket {
    private val logger = InlineLogger()

    // One at a time so changes are made in order
    private val ordered = Dispatchers.IO.limitedParallelism(1)
    private val ids = ConcurrentLinkedQueue<Int>()
    private val loadingIds = AtomicBoolean()
    private var world: ExchangeMarket.World? = null

    /** Increases each time matching offers is taken over, zero while another world does */
    @Volatile
    private var term = 0

    /** The [term] offers were last loaded for, only used on the game thread */
    private var loaded = 0

    private val requests = ConcurrentLinkedQueue<ExchangeRequest>()

    /** Offers and cancellations which couldn't be written, tried again with each [heartbeat] */
    private val failed = ConcurrentLinkedQueue<() -> Unit>()

    /** Requests given to [poll] which haven't been committed yet */
    private val polled = HashSet<Int>()

    override fun ready(): Boolean {
        reserveIds()
        return ids.isNotEmpty()
    }

    override fun id(): Int {
        reserveIds()
        while (true) {
            ids.poll()?.let { return it }
            loadIds()
        }
    }

    private fun reserveIds() {
        if (ids.size >= MIN_IDS || !loadingIds.compareAndSet(false, true)) {
            return
        }
        scope.launch(ordered) {
            try {
                loadIds()
            } catch (e: Exception) {
                logger.error(e) { "Error reserving exchange offer ids." }
            } finally {
                loadingIds.set(false)
            }
        }
    }

    private fun loadIds() = locking {
        exec("SELECT nextval('$SEQUENCE') FROM generate_series(1, $MAX_IDS)") {
            while (it.next()) {
                ids.add(it.getInt(1))
            }
        }
    }

    override fun start(world: ExchangeMarket.World) {
        this.world = world
        locking {
            exec("CREATE SEQUENCE IF NOT EXISTS $SEQUENCE AS INTEGER")
            // Skips ids in use one by one, as setting the value could undo ids being reserved by other worlds
            exec(
                """
                SELECT COUNT(nextval('$SEQUENCE')) FROM generate_series(1, GREATEST(
                    (SELECT COALESCE(MAX(id), 0) FROM ${OffersTable.tableName}),
                    (SELECT COALESCE(MAX(id), 0) FROM ${ActiveOffersTable.tableName})
                ) - (SELECT last_value FROM $SEQUENCE) + 1)
                """.trimIndent(),
            ) {}
        }
        loadIds()
        worlds.receive(FILLED) { (account) -> world.filled(account) }
        worlds.receive(ACTIVE) { (account) -> world.active(account) }
        worlds.receive(REQUESTED) { fetch() }
        worlds.receive(PRICES) { loadPrices() }
        loadPrices()
    }

    /**
     * Takes over matching offers if the world doing so has stopped, and checks for anything missed
     * @param present accounts using this world
     */
    suspend fun heartbeat(present: Set<String> = emptySet()) {
        val world = world ?: return
        generateSequence { failed.poll() }.toList().forEach { it.invoke() }
        val previous = term
        val taken = withContext(ordered) { lead() }
        if (taken != null) {
            val (limits, prices) = taken
            try {
                withContext(game) {
                    requests.clear()
                    polled.clear()
                    loaded = term
                    if (prices.isNotEmpty()) {
                        world.prices(prices)
                    }
                    world.lead(limits)
                }
            } catch (e: Exception) {
                // Otherwise the next heartbeat wouldn't try again
                term = 0
                follow()
                throw e
            }
            logger.info { "Matching the exchange offers of every world." }
        } else if (previous != 0 && term == 0) {
            follow()
        }
        fetch()
        if (present.isNotEmpty()) {
            val filled = withContext(ordered) {
                locking {
                    ExchangeFillsTable.select(ExchangeFillsTable.account).where { ExchangeFillsTable.account inList present }.withDistinct().map { it[ExchangeFillsTable.account] }
                }
            }
            withContext(game) { filled.forEach(world::filled) }
        }
    }

    private suspend fun follow() {
        logger.warn { "Stopped matching exchange offers." }
        withContext(game) {
            loaded = 0
            world?.follow()
        }
    }

    private fun lead(): Pair<List<ExchangeLimit>, Map<String, Int>>? = locking {
        val row = ExchangeLeaderTable.selectAll().forUpdate().singleOrNull()
        val leader = row?.get(ExchangeLeaderTable.world)
        if (leader == worldId && term == row[ExchangeLeaderTable.term]) {
            return@locking null
        }
        if (leader != null && leader != worldId && !worlds.expired(leader, now())) {
            term = 0
            return@locking null
        }
        val next = (row?.get(ExchangeLeaderTable.term) ?: 0) + 1
        if (row == null) {
            val inserted = ExchangeLeaderTable.insertIgnore {
                it[id] = 1
                it[world] = worldId
                it[term] = next
            }
            if (inserted.insertedCount == 0) {
                return@locking null
            }
        } else {
            ExchangeLeaderTable.update {
                it[world] = worldId
                it[term] = next
            }
        }
        adoptClaims()
        term = next
        val limits = ExchangeLimitsTable.selectAll().map {
            ExchangeLimit(it[ExchangeLimitsTable.account], it[ExchangeLimitsTable.item], it[ExchangeLimitsTable.amount], it[ExchangeLimitsTable.timestamp])
        }
        limits to prices()
    }

    /**
     * Claims left from before the exchange was shared
     */
    private fun Transaction.adoptClaims() {
        val claims = ClaimsTable.join(OffersTable, JoinType.INNER, ClaimsTable.offerId, OffersTable.id)
            .join(AccountsTable, JoinType.INNER, OffersTable.playerId, AccountsTable.id)
            .select(ClaimsTable.offerId, ClaimsTable.amount, ClaimsTable.coins, AccountsTable.name)
            .map { ExchangeFill(it[ClaimsTable.offerId], it[AccountsTable.name], it[ClaimsTable.amount], it[ClaimsTable.coins]) }
        if (claims.isNotEmpty()) {
            fill(claims)
            ClaimsTable.deleteWhere { offerId inList claims.map { it.offer } }
        }
    }

    private fun prices() = ExchangePricesTable.selectAll().associate { it[ExchangePricesTable.item] to it[ExchangePricesTable.price] }

    private fun loadPrices() = background("loading exchange prices") {
        val prices = locking { prices() }
        if (prices.isNotEmpty()) {
            withContext(game) { world?.prices(prices) }
        }
    }

    override fun submit(request: ExchangeRequest, submitted: () -> Unit) = retried("submitting offer ${request.offer}") {
        val saved = locking {
            lock(request.offer)
            if (!ExchangeRequestsTable.selectAll().where { (ExchangeRequestsTable.offer eq request.offer) and (ExchangeRequestsTable.cancel eq true) }.empty()) {
                // Refunded when it's cancelled
                return@locking null
            }
            // Only once what's offered has been taken from the player, see [ExchangeMarket.submit]
            if (OffersTable.selectAll().where { OffersTable.id eq request.offer }.empty()) {
                return@locking false
            }
            insert(request)
            true
        }
        if (saved == true) {
            worlds.send(REQUESTED)
            withContext(game) { submitted() }
            fetch()
        } else if (saved == false) {
            logger.warn { "Offer ${request.offer} of ${request.account} wasn't saved." }
        }
    }

    override fun cancel(account: String, offer: Int) = retried("cancelling offer $offer") {
        locking {
            lock(offer)
            insert(ExchangeRequest(ExchangeRequest.Type.Cancel, offer, account))
        }
        worlds.send(REQUESTED)
        fetch()
    }

    /**
     * Until the end of the transaction, so an [offer] can't be submitted by one world while another cancels it
     */
    private fun Transaction.lock(offer: Int) = exec("SELECT pg_advisory_xact_lock($LOCK, $offer)") {}

    private fun Transaction.insert(request: ExchangeRequest) {
        val time = now()
        ExchangeRequestsTable.insertIgnore {
            it[offer] = request.offer
            it[cancel] = request.type == ExchangeRequest.Type.Cancel
            it[sell] = request.type == ExchangeRequest.Type.Sell
            it[account] = request.account
            it[item] = request.item
            it[amount] = request.amount
            it[price] = request.price
            it[timestamp] = time
        }
    }

    /**
     * Loads requests which haven't been matched
     */
    private fun fetch() {
        if (term == 0) {
            return
        }
        background("loading exchange requests") {
            val current = term
            val waiting = locking {
                ExchangeRequestsTable.selectAll().where { ExchangeRequestsTable.handled eq false }.orderBy(ExchangeRequestsTable.number).map {
                    val type = when {
                        it[ExchangeRequestsTable.cancel] -> ExchangeRequest.Type.Cancel
                        it[ExchangeRequestsTable.sell] -> ExchangeRequest.Type.Sell
                        else -> ExchangeRequest.Type.Buy
                    }
                    ExchangeRequest(
                        type = type,
                        offer = it[ExchangeRequestsTable.offer],
                        account = it[ExchangeRequestsTable.account],
                        item = it[ExchangeRequestsTable.item],
                        amount = it[ExchangeRequestsTable.amount],
                        price = it[ExchangeRequestsTable.price],
                        number = it[ExchangeRequestsTable.number],
                    )
                }
            }
            withContext(game) {
                if (loaded == current) {
                    waiting.filterTo(requests) { polled.add(it.number) }
                }
            }
        }
    }

    override fun poll(): List<ExchangeRequest> = generateSequence { requests.poll() }.toList()

    override fun commit(changes: ExchangeChanges) {
        val current = loaded
        scope.launch(ordered) {
            if (term != current) {
                return@launch
            }
            val leading = try {
                locking {
                    val row = ExchangeLeaderTable.selectAll().forUpdate().singleOrNull()
                    if (row?.get(ExchangeLeaderTable.world) != worldId || row[ExchangeLeaderTable.term] != current) {
                        return@locking false
                    }
                    write(changes)
                    true
                }
            } catch (e: Exception) {
                logger.error(e) { "Error saving exchange offers." }
                false
            }
            if (!leading) {
                // Start again from what was saved, if it's still up to this world
                term = 0
                follow()
                return@launch
            }
            for (account in changes.fills.map { it.account }.distinct()) {
                worlds.send(FILLED, account)
            }
            withContext(game) {
                polled.removeAll(changes.requests.mapTo(HashSet()) { it.number })
                for (account in changes.fills.map { it.account }.distinct()) {
                    world?.filled(account)
                }
            }
        }
    }

    override fun resign() {
        loaded = 0
        term = 0
    }

    private fun Transaction.write(changes: ExchangeChanges) {
        ExchangeRequestsTable.update({ ExchangeRequestsTable.number inList changes.requests.map { it.number } }) {
            it[handled] = true
        }
        fill(changes.fills)
        ActiveOffersTable.deleteWhere { id inList changes.closed }
        val names = changes.open.map { it.offer.account.lowercase() }.distinct()
        val accounts = AccountsTable
            .select(AccountsTable.id, AccountsTable.name)
            .where { LowerCase(AccountsTable.name) inList names }
            .associate { it[AccountsTable.name].lowercase() to it[AccountsTable.id] }
        // An account which doesn't exist any more shouldn't stop everyone else's offers
        val open = changes.open.filter { it.offer.account.lowercase() in accounts }
        ActiveOffersTable.batchUpsert(open, ActiveOffersTable.playerId, ActiveOffersTable.id) { (offer, item, price, sell) ->
            this[ActiveOffersTable.playerId] = accounts.getValue(offer.account.lowercase())
            this[ActiveOffersTable.id] = offer.id
            this[ActiveOffersTable.item] = item
            this[ActiveOffersTable.remaining] = offer.remaining
            this[ActiveOffersTable.price] = price
            this[ActiveOffersTable.coins] = offer.coins
            this[ActiveOffersTable.lastActive] = offer.lastActive
            this[ActiveOffersTable.sell] = sell
        }
        ExchangeLimitsTable.batchUpsert(changes.limits, ExchangeLimitsTable.account, ExchangeLimitsTable.item) { limit ->
            this[ExchangeLimitsTable.account] = limit.account
            this[ExchangeLimitsTable.item] = limit.item
            this[ExchangeLimitsTable.amount] = limit.amount
            this[ExchangeLimitsTable.timestamp] = limit.timestamp
        }
    }

    private fun fill(fills: List<ExchangeFill>) {
        ExchangeFillsTable.batchInsert(fills) { fill ->
            this[ExchangeFillsTable.offer] = fill.offer
            this[ExchangeFillsTable.account] = fill.account.lowercase()
            this[ExchangeFillsTable.amount] = fill.amount
            this[ExchangeFillsTable.price] = fill.price
            this[ExchangeFillsTable.cancelled] = fill.cancelled
        }
    }

    override fun fills(account: String, after: Int, handler: (List<ExchangeFill>) -> Unit) = background("loading exchange fills for $account") {
        val fills = locking {
            ExchangeFillsTable.selectAll()
                .where { (ExchangeFillsTable.account eq account.lowercase()) and (ExchangeFillsTable.number greater after) }
                .orderBy(ExchangeFillsTable.number)
                .map {
                    ExchangeFill(it[ExchangeFillsTable.offer], account, it[ExchangeFillsTable.amount], it[ExchangeFillsTable.price], it[ExchangeFillsTable.cancelled], it[ExchangeFillsTable.number])
                }
        }
        if (fills.isNotEmpty()) {
            withContext(game) { handler(fills) }
        }
    }

    override fun active(account: String, offers: Set<Int>, expired: (Set<Int>) -> Unit) = background("updating offers of $account") {
        val closed = locking {
            val player = AccountsTable.select(AccountsTable.id).where { LowerCase(AccountsTable.name) eq account.lowercase() }
            ActiveOffersTable.update({ ActiveOffersTable.playerId inSubQuery player }) {
                it[lastActive] = System.currentTimeMillis()
            }
            val open = ActiveOffersTable.select(ActiveOffersTable.id).where { ActiveOffersTable.id inList offers }.map { it[ActiveOffersTable.id] }
            val waiting = ExchangeRequestsTable
                .select(ExchangeRequestsTable.offer)
                .where { (ExchangeRequestsTable.offer inList offers) and (ExchangeRequestsTable.handled eq false) }
                .map { it[ExchangeRequestsTable.offer] }
            offers - open.toSet() - waiting.toSet()
        }
        worlds.send(ACTIVE, account)
        withContext(game) {
            world?.active(account)
            if (closed.isNotEmpty()) {
                expired(closed)
            }
        }
    }

    override fun commitPrices(prices: Map<String, Int>) = background("saving exchange prices") {
        locking {
            ExchangePricesTable.batchUpsert(prices.toList(), ExchangePricesTable.item) { (item, price) ->
                this[ExchangePricesTable.item] = item
                this[ExchangePricesTable.price] = price
            }
            val expiry = now() - REQUEST_EXPIRY_MS
            // Those still pending when their player was last saved will be submitted again when they next log in
            val pending = OffersTable.select(OffersTable.id).where { OffersTable.state inList listOf(OfferState.PendingBuy.name, OfferState.PendingSell.name) }
            ExchangeRequestsTable.deleteWhere { (handled eq true) and (timestamp less expiry) and (offer notInSubQuery pending) }
            ExchangeLimitsTable.deleteWhere { timestamp less System.currentTimeMillis() - LIMIT_EXPIRY_MS }
        }
        worlds.send(PRICES)
    }

    private fun background(description: String, onError: () -> Unit = {}, block: suspend () -> Unit) {
        scope.launch(ordered) {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.error(e) { "Error $description." }
                onError()
            }
        }
    }

    /**
     * Only for what has no effect when it's done twice
     */
    private fun retried(description: String, block: suspend () -> Unit): Unit = background(description, onError = { failed.add { retried(description, block) } }, block)

    private companion object {
        private const val SEQUENCE = "shared_exchange_offer_ids"
        private const val LOCK = 0x6f666672
        private const val MIN_IDS = 20
        private const val MAX_IDS = 100
        private const val REQUEST_EXPIRY_MS = 30 * 24 * 60 * 60 * 1000L
        private const val LIMIT_EXPIRY_MS = 30 * 24 * 60 * 60 * 1000L

        private const val FILLED = "exchange_filled"
        private const val ACTIVE = "exchange_active"
        private const val REQUESTED = "exchange_requested"
        private const val PRICES = "exchange_prices"
    }
}
