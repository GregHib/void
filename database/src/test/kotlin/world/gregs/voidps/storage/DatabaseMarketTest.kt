package world.gregs.voidps.storage

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import org.jetbrains.exposed.sql.update
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.data.PlayerSave
import world.gregs.voidps.engine.data.exchange.*
import world.gregs.voidps.engine.data.exchange.ExchangeRequest.Type
import world.gregs.voidps.engine.entity.character.player.chat.clan.ClanRank
import world.gregs.voidps.network.login.protocol.encode.WorldListing
import world.gregs.voidps.type.Tile
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class DatabaseMarketTest : DatabaseTest {

    private val worlds = mutableListOf<World>()

    @AfterEach
    fun stop() {
        worlds.forEach { it.worlds.stop() }
    }

    @Test
    fun `Offer ids are never shared`() {
        val offer = ExchangeOffer(500, "whip", 1, 10, OfferState.OpenSell)
        DatabaseStorage().save(listOf(save("bob", offer)))
        val first = World(1)
        val second = World(2)

        val ids = List(250) { listOf(first.market.id(), second.market.id()) }.flatten()

        assertEquals(500, ids.toSet().size)
        assertTrue(ids.all { it > 500 })
    }

    @Test
    fun `Offer ids aren't reserved twice while another world starts`() = runBlocking {
        val first = World(1)
        val second = World(2)

        val ids = async(Dispatchers.IO) { List(3000) { first.market.id() } }
        while (!ids.isCompleted) {
            second.market.start(second)
        }

        val all = ids.await() + List(300) { second.market.id() }
        assertEquals(all.size, all.toSet().size)
    }

    @Test
    fun `World which fails to take over tries again`() = runBlocking<Unit> {
        val first = World(1)
        val second = World(2)
        first.silence()
        second.broken = true
        assertFailsWith<IllegalStateException> { second.heartbeat() }
        assertFalse(second.leading)

        second.broken = false
        second.heartbeat()

        assertTrue(second.leading)
    }

    @Test
    fun `Prices aren't replaced until there are shared ones`() {
        val world = World(1)
        assertTrue(world.leading)
        assertEquals(0, world.priced)
    }

    @Test
    fun `Only one world leads until it stops`() = runBlocking {
        val first = World(1)
        val second = World(2)
        second.heartbeat()
        assertTrue(first.leading)
        assertFalse(second.leading)

        first.silence()
        second.heartbeat()
        assertTrue(second.leading)

        first.heartbeat()
        assertFalse(first.leading)
        second.heartbeat()
        assertTrue(second.leading)
    }

    @Test
    fun `Offers reach the leader once and only when they're saved`() = runBlocking {
        val first = World(1)
        val second = World(2)
        val offer = ExchangeOffer(11, "whip", 1, 10, OfferState.PendingSell)
        val submitted = CopyOnWriteArrayList<Int>()
        second.market.submit(request(Type.Sell, 11, "bob")) { submitted.add(0) }

        second.hold("bob", offer)
        second.market.submit(request(Type.Sell, 11, "bob")) { submitted.add(1) }
        second.market.submit(request(Type.Sell, 11, "bob")) { submitted.add(2) }
        eventually { submitted.size == 2 }
        second.market.cancel("bob", 11)

        eventually { first.poll().size == 2 }
        assertEquals(listOf(Type.Sell, Type.Cancel), first.polled.map { it.type })
        assertEquals(listOf(1, 2), submitted.toList())
        assertTrue(second.poll().isEmpty())
        first.heartbeat()
        delay(100)
        assertEquals(2, first.poll().size)
    }

    @Test
    fun `Offer cancelled before it was submitted never reaches the leader`() = runBlocking<Unit> {
        val first = World(1)
        val second = World(2)
        second.market.cancel("bob", 11)
        eventually { first.poll().size == 1 }

        // Still pending when they log in somewhere else
        first.hold("bob", ExchangeOffer(11, "whip", 1, 10, OfferState.PendingSell), ExchangeOffer(12, "whip", 1, 10, OfferState.PendingSell))
        val submitted = CopyOnWriteArrayList<Int>()
        first.market.submit(request(Type.Sell, 11, "bob")) { submitted.add(11) }
        first.market.submit(request(Type.Sell, 12, "bob")) { submitted.add(12) }

        eventually { first.poll().size == 2 }
        assertEquals(listOf(11 to Type.Cancel, 12 to Type.Sell), first.polled.map { it.offer to it.type })
        assertEquals(listOf(12), submitted.toList())
    }

    @Test
    fun `Offers and cancellations are tried again when the database fails`() = runBlocking {
        val first = World(1)
        val second = World(2)
        second.hold("bob", ExchangeOffer(11, "whip", 1, 10, OfferState.PendingSell))
        val submitted = CopyOnWriteArrayList<Int>()
        transaction { exec("ALTER TABLE shared_exchange_requests RENAME TO unavailable") }
        second.market.submit(request(Type.Sell, 11, "bob")) { submitted.add(11) }
        second.market.cancel("bob", 12)
        delay(500)
        transaction { exec("ALTER TABLE unavailable RENAME TO shared_exchange_requests") }
        assertTrue(first.poll().isEmpty())

        second.heartbeat()
        eventually { first.poll().size == 2 }
        assertEquals(listOf(11 to Type.Sell, 12 to Type.Cancel), first.polled.map { it.offer to it.type })

        second.heartbeat()
        delay(100)
        assertEquals(listOf(11), submitted.toList())
    }

    @Test
    fun `Offers which weren't committed are matched again by the next leader`() = runBlocking {
        val first = World(1)
        val second = World(2)
        second.hold("bob", ExchangeOffer(11, "whip", 5, 10, OfferState.PendingSell), ExchangeOffer(12, "whip", 5, 10, OfferState.PendingSell))
        second.market.submit(request(Type.Sell, 11, "bob")) {}
        eventually { first.poll().size == 1 }
        first.commit(ExchangeChanges(first.polled.toList(), listOf(ExchangeFill(11, "bob", 2, 10)), listOf(open(11, "bob", 3)), emptyList(), listOf(ExchangeLimit("jim", "whip", 2, 123))))
        eventually { second.filled.isNotEmpty() }
        second.market.submit(request(Type.Sell, 12, "bob")) {}
        eventually { first.poll().size == 2 }

        first.silence()
        second.heartbeat()

        eventually { second.poll().size == 1 }
        assertEquals(12, second.polled.single().offer)
        assertEquals(listOf(ExchangeLimit("jim", "whip", 2, 123)), second.limits)
        assertEquals(3, DatabaseStorage(2).offers(0).selling("whip")[10]!!.single().remaining)

        // The first is still running, and doesn't know yet
        first.commit(ExchangeChanges(first.polled.drop(1), listOf(ExchangeFill(12, "bob", 5, 10)), emptyList(), listOf(11), emptyList()))
        eventually { !first.leading }

        assertEquals(1, transaction { ExchangeFillsTable.selectAll().count() })
        assertEquals(3, DatabaseStorage(2).offers(0).selling("whip")[10]!!.single().remaining)
    }

    @Test
    fun `Fills are kept until the player is saved with them`() = runBlocking {
        val first = World(1)
        val second = World(2)
        val offer = ExchangeOffer(11, "whip", 5, 10, OfferState.OpenSell)
        second.hold("bob", offer)
        first.commit(ExchangeChanges(emptyList(), listOf(ExchangeFill(11, "bob", 2, 10), ExchangeFill(11, "bob", 1, 9)), emptyList(), listOf(11), emptyList()))
        eventually { "bob" in second.filled && "bob" in first.filled }
        val fills = second.fills("bob", 0)
        assertEquals(listOf(2 to 10, 1 to 9), fills.map { it.amount to it.price })
        assertEquals(fills.drop(1), second.fills("bob", fills[0].number))

        DatabaseStorage(2).save(listOf(save("bob", offer)))
        assertEquals(2, second.fills("bob", 0).size)
        DatabaseStorage(1).save(listOf(save("bob", offer, fill = fills[1].number)))
        assertEquals(2, second.fills("bob", 0).size)
        DatabaseStorage(2).save(listOf(save("bob", offer, fill = fills[0].number)))
        assertEquals(fills.drop(1), second.fills("bob", 0))
    }

    @Test
    fun `Claims from before sharing are kept`() = runBlocking {
        DatabaseStorage().save(listOf(save("bob", ExchangeOffer(11, "whip", 5, 10, OfferState.OpenSell))))
        DatabaseStorage().saveClaims(mapOf(11 to Claim(3, 9)))

        val world = World(1)

        assertEquals(listOf(3 to 9), world.fills("bob", 0).map { it.amount to it.price })
        assertTrue(DatabaseStorage().claims().isEmpty())
    }

    @Test
    fun `Missed fills are found by the next heartbeat`() = runBlocking {
        val first = World(1)
        first.commit(ExchangeChanges(emptyList(), listOf(ExchangeFill(11, "bob", 2, 10)), emptyList(), emptyList(), emptyList()))
        eventually { first.filled.isNotEmpty() }
        val second = World(2)
        second.present = setOf("bob", "jim")
        second.heartbeat()

        assertEquals(setOf("bob"), second.filled.toSet())
    }

    @Test
    fun `Expired offers are known when logging in`() = runBlocking {
        val first = World(1)
        val second = World(2)
        second.hold("bob", ExchangeOffer(11, "whip", 1, 10, OfferState.OpenSell), ExchangeOffer(12, "whip", 1, 10, OfferState.OpenSell), ExchangeOffer(13, "whip", 1, 10, OfferState.PendingSell))
        first.commit(ExchangeChanges(emptyList(), emptyList(), listOf(open(11, "bob", 1).copy(offer = OpenOffer(11, 1, 0, "bob", 5))), emptyList(), emptyList()))
        eventually { DatabaseStorage().offers(0).size == 1 }
        transaction { ExchangeLeaderTable.update { it[term] = 100 } }
        second.market.submit(request(Type.Sell, 13, "bob")) {}

        val expired = CopyOnWriteArrayList<Set<Int>>()
        second.market.active("bob", setOf(11, 12, 13)) { expired.add(it) }
        eventually { expired.isNotEmpty() && "bob" in first.active }

        assertEquals(setOf(12), expired.single())
        assertEquals(1, DatabaseStorage().offers(1).size)
    }

    @Test
    fun `Prices are the same on every world`() = runBlocking {
        val first = World(1)
        val second = World(2)
        first.market.commitPrices(mapOf("whip" to 5))
        eventually { second.prices["whip"] == 5 }

        assertEquals(mapOf("whip" to 5), World(3).also { world -> eventually { world.prices.isNotEmpty() } }.prices.toMap())
    }

    @Test
    fun `Offer can't be made again after its request is forgotten`() = runBlocking<Unit> {
        val world = World(1)
        world.hold("bob", ExchangeOffer(11, "whip", 1, 10, OfferState.PendingSell), ExchangeOffer(12, "whip", 1, 10, OfferState.OpenSell))
        world.market.submit(request(Type.Sell, 11, "bob")) {}
        world.market.submit(request(Type.Sell, 12, "bob")) {}
        eventually { world.poll().size == 2 }
        world.commit(ExchangeChanges(world.polled.toList(), emptyList(), emptyList(), emptyList(), emptyList()))
        eventually { transaction { ExchangeRequestsTable.selectAll().all { it[ExchangeRequestsTable.handled] } } }
        transaction { ExchangeRequestsTable.update { it[timestamp] = 0 } }

        world.market.commitPrices(emptyMap())

        eventually { transaction { ExchangeRequestsTable.selectAll().map { it[ExchangeRequestsTable.offer] } } == listOf(11) }
    }

    private fun request(type: Type, offer: Int, account: String) = ExchangeRequest(type, offer, account, "whip", 5, 10)

    private fun open(id: Int, account: String, remaining: Int) = ExchangeChanges.Open(OpenOffer(id, remaining, 0, account), "whip", 10, sell = true)

    private fun save(name: String, vararg offers: ExchangeOffer, fill: Int? = null) = PlayerSave(name, "hash", Tile.EMPTY, IntArray(25), emptyList(), IntArray(25) { 1 }, true, IntArray(7), IntArray(5), if (fill == null) emptyMap() else mapOf("exchange_fill" to fill), emptyMap(), emptyMap<String, ClanRank>(), emptyList(), arrayOf(*offers), emptyList(), emptyMap(), emptyMap(), emptyList())

    private suspend fun eventually(block: suspend () -> Boolean) = withTimeout(5_000) {
        while (!block()) {
            delay(20)
        }
    }

    private inner class World(private val id: Int) : ExchangeMarket.World {
        private val game = Dispatchers.IO.limitedParallelism(1)
        var present = emptySet<String>()

        @Volatile
        var leading = false
        var limits = emptyList<ExchangeLimit>()
        var broken = false
        val filled = CopyOnWriteArrayList<String>()
        val active = CopyOnWriteArrayList<String>()
        val prices = ConcurrentHashMap<String, Int>()
        var priced = 0
        val polled = CopyOnWriteArrayList<ExchangeRequest>()

        val worlds = DatabaseWorlds(id, mapOf("rate" to "1.0"), DatabaseTest.url, DatabaseTest.username, DatabaseTest.PASSWORD, game, { WorldListing(id, 0) }, { present }, { false })
        val market = worlds.exchange()

        init {
            market.start(this)
            worlds.start()
            this@DatabaseMarketTest.worlds.add(this)
            runBlocking {
                eventually { transaction { exec("SELECT count(*) FROM pg_stat_activity WHERE application_name LIKE 'world % messages' AND query NOT LIKE '%advisory%'") { it.next() && it.getInt(1) >= this@DatabaseMarketTest.worlds.size } }!! }
            }
        }

        suspend fun hold(account: String, vararg offers: ExchangeOffer) {
            worlds.claim(account)
            present = present + account
            DatabaseStorage(id).save(listOf(save(account, *offers)))
        }

        suspend fun heartbeat() = worlds.heartbeat()

        fun silence() = transaction { WorldsTable.update({ WorldsTable.id eq this@World.id }) { it[heartbeat] = 0 } }

        suspend fun poll(): List<ExchangeRequest> = withContext(game) {
            polled.addAll(market.poll())
            polled
        }

        suspend fun commit(changes: ExchangeChanges) = withContext(game) { market.commit(changes) }

        suspend fun fills(account: String, after: Int): List<ExchangeFill> {
            var fills: List<ExchangeFill>? = null
            market.fills(account, after) { fills = it }
            withTimeout(5_000) {
                while (fills == null) delay(10)
            }
            return fills!!
        }

        override fun lead(limits: List<ExchangeLimit>) {
            check(!broken) { "Unable to load offers" }
            this.limits = limits
            leading = true
        }

        override fun follow() {
            leading = false
        }

        override fun filled(account: String) {
            filled.add(account)
        }

        override fun active(account: String) {
            active.add(account)
        }

        override fun prices(prices: Map<String, Int>) {
            priced++
            this.prices.putAll(prices)
        }
    }
}
