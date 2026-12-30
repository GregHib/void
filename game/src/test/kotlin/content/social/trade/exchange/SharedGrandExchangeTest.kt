package content.social.trade.exchange

import WorldTest
import content.social.trade.exchange.history.ExchangeHistory
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.koin.test.get
import world.gregs.voidps.cache.definition.Params
import world.gregs.voidps.engine.data.PlayerSave
import world.gregs.voidps.engine.data.SaveQueue
import world.gregs.voidps.engine.data.Storage
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.data.exchange.*
import world.gregs.voidps.engine.data.exchange.ExchangeRequest.Type
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.clear
import world.gregs.voidps.engine.timer.epochMilliseconds
import java.util.TreeMap
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SharedGrandExchangeTest : WorldTest() {

    private lateinit var market: Market
    private lateinit var exchange: SharedGrandExchange
    private lateinit var saveQueue: SaveQueue
    private lateinit var player: Player
    private val saves = mutableListOf<PlayerSave>()
    private lateinit var open: OpenOffers

    @BeforeEach
    fun setup() {
        settings["grandExchange.tax"] = "0.0"
        settings["grandExchange.offers.activeDays"] = "7"
        saves.clear()
        open = OpenOffers()
        val storage = mockk<Storage>(relaxed = true)
        every { storage.save(any()) } answers { saves.addAll(firstArg<List<PlayerSave>>()) }
        every { storage.offers(any()) } returns open
        every { storage.priceHistory() } returns emptyMap()
        market = Market()
        saveQueue = SaveQueue(storage, scope = CoroutineScope(Dispatchers.Unconfined))
        exchange = SharedGrandExchange(market, saveQueue, ExchangeHistory(), get(), storage)
        market.world = exchange
        player = createPlayer(name = "player")
    }

    @Test
    fun `Offer is submitted once the player is saved without what they offered`() {
        player.offers[0] = exchange.sell(player, Item("abyssal_whip", 2), 100)
        exchange.run()
        exchange.run()
        assertTrue(market.requests.isEmpty())
        assertEquals(OfferState.PendingSell, player.offers[0].state)

        saveQueue.run()
        exchange.run()

        assertEquals(listOf(player.offers[0].id), saves.single().offers.filter { !it.isEmpty() }.map { it.id })
        assertEquals(listOf(ExchangeRequest(Type.Sell, 1, "player", "abyssal_whip", 2, 100, number = 1)), market.requests)
        assertEquals(OfferState.OpenSell, player.offers[0].state)
    }

    @Test
    fun `Offer aborted before it was submitted is refunded without being submitted`() {
        exchange.lead(emptyList())
        player.offers[0] = exchange.buy(player, Item("abyssal_whip"), 100)
        exchange.cancel(player, 0)
        place()
        exchange.run()

        assertEquals(listOf(Type.Cancel), market.requests.map { it.type })
        assertEquals(OfferState.CompletedBuy, player.offers[0].state)
        assertEquals(100, player.inventories.inventory("collection_box_0").count("coins"))
        exchange.cancel(player, 0)
        assertEquals(1, market.requests.size)
    }

    @Test
    fun `Offers from different worlds are matched by the leader`() {
        exchange.lead(emptyList())
        market.request(Type.Sell, 11, "one", 3, 100)
        exchange.run()
        market.request(Type.Buy, 12, "two", 2, 120)
        exchange.run()

        assertEquals(listOf(ExchangeFill(12, "two", 2, 100, number = 1), ExchangeFill(11, "one", 2, 100, number = 2)), market.fills)
        val changes = market.commits.last()
        assertEquals(listOf(11 to 1), changes.open.map { it.offer.id to it.offer.remaining })
        assertEquals(listOf(12), changes.closed)
        assertEquals(listOf("two" to 2), changes.limits.map { it.account to it.amount })
    }

    @Test
    fun `Nothing is matched while another world leads`() {
        market.request(Type.Sell, 11, "one", 1, 100)
        exchange.run()
        assertTrue(market.commits.isEmpty())

        exchange.lead(emptyList())
        exchange.run()
        assertEquals(1, market.commits.size)

        exchange.follow()
        market.request(Type.Buy, 12, "two", 1, 100)
        exchange.run()
        assertEquals(1, market.commits.size)
    }

    @Test
    fun `Offer which was already open isn't opened twice`() {
        exchange.lead(emptyList())
        market.request(Type.Sell, 11, "one", 1, 100)
        exchange.run()
        market.request(Type.Sell, 11, "one", 1, 100)
        exchange.run()
        market.request(Type.Buy, 12, "two", 2, 100)
        exchange.run()

        assertEquals(1, market.fills.filter { it.offer == 12 }.sumOf { it.amount })
    }

    @Test
    fun `Fills are collected once`() {
        player.offers[0] = exchange.buy(player, Item("abyssal_whip", 3), 100)
        place()

        market.fill(ExchangeFill(1, "player", 2, 90))
        exchange.filled("player")
        exchange.filled("player")

        val box = player.inventories.inventory("collection_box_0")
        assertEquals(2, box.count("abyssal_whip"))
        assertEquals(20, box.count("coins"))
        assertEquals(2, player.offers[0].completed)
        assertEquals(180, player.offers[0].coins)

        market.fill(ExchangeFill(1, "player", 1, 100))
        exchange.filled("player")
        assertEquals(3, box.count("abyssal_whip"))
        assertEquals(OfferState.CompletedBuy, player.offers[0].state)
        saveQueue.run()
        assertEquals(2, saves.last().variables["exchange_fill"])
    }

    @Test
    fun `Fills are collected whatever the case of the name`() {
        val capital = createPlayer(name = "Zed")
        capital.offers[0] = ExchangeOffer(7, "abyssal_whip", 1, 100, OfferState.OpenBuy)
        market.fills.add(ExchangeFill(7, "Zed", 1, 100, number = 1))

        exchange.filled("zed")

        assertEquals(1, capital.inventories.inventory("collection_box_0").count("abyssal_whip"))
    }

    @Test
    fun `Fills which don't fit are collected later`() {
        player.offers[0] = exchange.sell(player, Item("abyssal_whip", 2), 100)
        place()
        val box = player.inventories.inventory("collection_box_0")
        box.add("coins", Int.MAX_VALUE)

        market.fill(ExchangeFill(1, "player", 1, 100))
        exchange.filled("player")
        assertEquals(0, player.offers[0].completed)

        box.clear()
        exchange.filled("player")
        assertEquals(100, box.count("coins"))
    }

    @Test
    fun `Cancelled offer returns what wasn't traded`() {
        exchange.lead(emptyList())
        player.offers[0] = exchange.sell(player, Item("abyssal_whip", 3), 100)
        place()
        exchange.run()
        market.request(Type.Buy, 12, "two", 1, 100)
        exchange.run()
        exchange.cancel(player, 0)
        exchange.run()
        exchange.run()

        val box = player.inventories.inventory("collection_box_0")
        assertEquals(100, box.count("coins"))
        assertEquals(2, box.count("abyssal_whip"))
        assertEquals(OfferState.CompletedSell, player.offers[0].state)
        assertEquals(0, exchange.offers.size)
    }

    @Test
    fun `Offer nobody knows about can still be cancelled`() {
        exchange.lead(emptyList())
        player.offers[2] = ExchangeOffer(5, "abyssal_whip", 1, 100, OfferState.OpenBuy)
        exchange.cancel(player, 2)
        exchange.run()

        assertEquals(100, player.inventories.inventory("collection_box_2").count("coins"))
        assertEquals(OfferState.CompletedBuy, player.offers[2].state)
    }

    @Test
    fun `Login submits pending offers and collects fills`() {
        player.offers[1] = ExchangeOffer(5, "abyssal_whip", 1, 100, OfferState.PendingBuy)
        player.offers[2] = ExchangeOffer(6, "abyssal_whip", 1, 100, OfferState.OpenBuy)
        market.fill(ExchangeFill(6, "player", 1, 100))
        market.expired = setOf(6)

        exchange.login(player)

        assertEquals(listOf(5), market.requests.map { it.offer })
        assertEquals(OfferState.OpenBuy, player.offers[1].state)
        assertEquals(1, player.inventories.inventory("collection_box_2").count("abyssal_whip"))
        assertTrue(exchange.active(player.offers[1]))
        assertFalse(exchange.active(player.offers[2]))
    }

    @Test
    fun `Buy limits continue when taking over`() {
        val definition = ItemDefinitions.get("abyssal_whip")
        val original = definition.params
        definition.params = (original ?: emptyMap()) + (Params.LIMIT to 10)
        try {
            exchange.lead(listOf(ExchangeLimit("two", "abyssal_whip", 8, epochMilliseconds()), ExchangeLimit("three", "abyssal_whip", 10, epochMilliseconds() - TimeUnit.DAYS.toMillis(1))))
            market.request(Type.Sell, 11, "one", 20, 100)
            market.request(Type.Buy, 12, "two", 5, 100)
            market.request(Type.Buy, 13, "three", 5, 100)
            exchange.run()

            assertEquals(2, market.fills.filter { it.account == "two" }.sumOf { it.amount })
            assertEquals(5, market.fills.filter { it.account == "three" }.sumOf { it.amount })
        } finally {
            definition.params = original
        }
    }

    @Test
    fun `Expired offers are closed when taking over`() {
        val monthAgo = epochMilliseconds() - TimeUnit.DAYS.toMillis(30)
        open.add(11, "abyssal_whip", 100, sell = true, lastActive = monthAgo)
        open.sellByItem["abyssal_whip"] = TreeMap(mapOf(100 to mutableListOf(OpenOffer(11, 1, account = "one", lastActive = monthAgo))))

        exchange.lead(emptyList())

        assertEquals(listOf(11), market.commits.single().closed)
        assertEquals(0, exchange.offers.size)
    }

    @Test
    fun `Nothing is kept of a tick which failed`() {
        exchange.lead(emptyList())
        market.request(Type.Sell, 11, "one", 1, 100)
        market.broken = true

        assertThrows<IllegalStateException> { exchange.run() }

        assertTrue(market.commits.isEmpty())
        assertTrue(market.resigned)
        assertEquals(0, exchange.offers.size)
    }

    /**
     * Save the player and submit their offers
     */
    private fun place() {
        exchange.run()
        saveQueue.run()
        exchange.run()
    }

    private class Market : ExchangeMarket {
        lateinit var world: ExchangeMarket.World
        val requests = mutableListOf<ExchangeRequest>()
        val fills = mutableListOf<ExchangeFill>()
        val commits = mutableListOf<ExchangeChanges>()
        var expired = emptySet<Int>()
        var broken = false
        var resigned = false
        private var polled = 0
        private var id = 0

        fun request(type: Type, offer: Int, account: String, amount: Int, price: Int) {
            requests.add(ExchangeRequest(type, offer, account, "abyssal_whip", amount, price, requests.size + 1))
        }

        fun fill(fill: ExchangeFill) {
            fills.add(fill.copy(number = fills.size + 1))
        }

        override fun ready() = true

        override fun id() = ++id

        override fun submit(request: ExchangeRequest, submitted: () -> Unit) {
            requests.add(request.copy(number = requests.size + 1))
            submitted()
        }

        override fun cancel(account: String, offer: Int) {
            requests.add(ExchangeRequest(Type.Cancel, offer, account, number = requests.size + 1))
        }

        override fun fills(account: String, after: Int, handler: (List<ExchangeFill>) -> Unit) = handler(fills.filter { it.account == account })

        override fun active(account: String, offers: Set<Int>, expired: (Set<Int>) -> Unit) = expired(this.expired)

        override fun start(world: ExchangeMarket.World) {
        }

        override fun poll(): List<ExchangeRequest> {
            check(!broken)
            return requests.drop(polled).also { polled = requests.size }
        }

        override fun commit(changes: ExchangeChanges) {
            commits.add(changes)
            changes.fills.forEach(::fill)
            changes.fills.map { it.account }.distinct().forEach(world::filled)
        }

        override fun resign() {
            resigned = true
        }

        override fun commitPrices(prices: Map<String, Int>) {
        }
    }
}
