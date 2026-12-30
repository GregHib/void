package content.social.trade.exchange

import FakeRandom
import WorldTest
import containsMessage
import content.entity.player.bank.bank
import interfaceOption
import io.mockk.every
import io.mockk.mockkObject
import io.mockk.unmockkObject
import kotlinx.coroutines.test.runTest
import npcOption
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.koin.test.get
import world.gregs.voidps.cache.definition.Params
import world.gregs.voidps.engine.client.command.Commands
import world.gregs.voidps.engine.client.ui.dialogue.Dialogues
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.data.exchange.ExchangeOffer
import world.gregs.voidps.engine.data.exchange.OfferState
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.PlayerRights
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.rights
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.clear
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.suspend.Suspension
import world.gregs.voidps.engine.timer.setCurrentTime
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class GrandExchangeTest : WorldTest() {

    private lateinit var exchange: GrandExchange
    private lateinit var clerk: NPC
    private var startTime = 1_760_000_000_000L

    @BeforeEach
    fun setup() {
        setRandom(object : FakeRandom() {
            override fun nextLong(): Long = 0
        })
        startTime = 1_760_000_000_000L
        setCurrentTime { startTime }
        settings["grandExchange.tax"] = 0.0
        exchange = get()
        exchange.clear()
        clerk = createNPC("grand_exchange_clerk_short", Tile(3164, 3488))
    }

    @Test
    fun `Edit sell quantity with a large stack of unnoteable items`() {
        val seller = createPlayer(Tile(3164, 3487), "seller")
        seller.inventory.add("fire_rune", 2_140_000_000)

        sell(seller, "fire_rune")
        seller.interfaceOption("grand_exchange", "add_x", "Edit Quantity")
        (seller.suspension as Suspension.IntEntry).resume(100_000)

        assertEquals(100_000, seller.get<Int>("grand_exchange_quantity"))
        tick()
        seller.interfaceOption("grand_exchange", "add_x", "Edit Quantity")
        (seller.suspension as Suspension.IntEntry).resume(Int.MAX_VALUE)
        assertEquals(2_140_000_000, seller.get<Int>("grand_exchange_quantity"))
    }

    @Test
    fun `Combined noted and unnoted sell quantities saturate at integer maximum`() {
        val seller = createPlayer(Tile(3164, 3487), "seller")
        seller.inventory.add("rune_longsword_noted", Int.MAX_VALUE)
        seller.inventory.add("rune_longsword")

        sell(seller, "rune_longsword")
        seller.interfaceOption("grand_exchange", "add_x", "Edit Quantity")
        (seller.suspension as Suspension.IntEntry).resume(100_000)

        assertEquals(100_000, seller.get<Int>("grand_exchange_quantity"))
        tick()
        seller.interfaceOption("grand_exchange", "add_x", "Edit Quantity")
        (seller.suspension as Suspension.IntEntry).resume(Int.MAX_VALUE)
        assertEquals(Int.MAX_VALUE, seller.get<Int>("grand_exchange_quantity"))
    }

    @Test
    fun `Instant sells do not share a synthetic buyer limit`() {
        Settings.load(mapOf("grandExchange.instantOffer" to "true", "grandExchange.instantSellUnderMarketPrice" to "0.0"))
        val definition = ItemDefinitions.get("rune_longsword")
        val originalParams = definition.params
        definition.params = (originalParams ?: emptyMap()) + (Params.LIMIT to 1)
        try {
            for (name in listOf("sellerone", "sellertwo")) {
                val seller = createPlayer(Tile(3164, 3487), name)
                seller.inventory.add("rune_longsword")
                sell(seller, "rune_longsword")
                confirm(seller)
                tick()
                val offer = seller.offers[1]
                assertEquals(OfferState.CompletedSell, offer.state)
                assertEquals(1, offer.completed)
            }
        } finally {
            definition.params = originalParams
        }
    }

    @Test
    fun `Instant buy over the buy limit is not silently dropped`() {
        Settings.load(mapOf("grandExchange.instantOffer" to "true", "grandExchange.instantBuyOverMarketPrice" to "0.0"))
        val definition = ItemDefinitions.get("rune_longsword")
        val originalParams = definition.params
        definition.params = (originalParams ?: emptyMap()) + (Params.LIMIT to 1)
        try {
            val buyer = createPlayer(Tile(3164, 3487), "buyer")
            buyer.inventory.add("coins", 100_000)

            buy(buyer, "rune_longsword")
            buyer.interfaceOption("grand_exchange", "add_1", "Add 1")
            confirm(buyer)
            tick()
            assertEquals(OfferState.CompletedBuy, buyer.offers[0].state)
            collect(buyer, 0)
            val coinsAfterFirst = buyer.inventory.count("coins")

            // Limit of 1 now reached, second instant buy cannot be filled
            buy(buyer, "rune_longsword")
            buyer.interfaceOption("grand_exchange", "add_1", "Add 1")
            confirm(buyer)
            tick()

            val offer = buyer.offers[0]
            assertEquals(OfferState.OpenBuy, offer.state)
            assertTrue(exchange.offers.active(offer), "Offer should be left open until the limit resets")
            assertTrue(buyer.inventory.count("coins") < coinsAfterFirst, "Coins were taken for the offer")
        } finally {
            definition.params = originalParams
            Settings.load(mapOf("grandExchange.instantOffer" to "false"))
        }
    }

    @Test
    fun `Multiple fills of an offline offer are all claimed on login`() {
        val seller = createPlayer(Tile(3164, 3487), "seller")
        seller.inventory.add("air_rune", 10)
        sell(seller, "air_rune")
        confirm(seller)
        tick()
        Players.remove(seller)

        for ((name, amount) in listOf("buyerone" to 4, "buyertwo" to 6)) {
            val buyer = createPlayer(Tile(3164, 3487), name)
            buyer.inventory.add("coins", 1_000)
            buy(buyer, "air_rune")
            repeat(amount) { buyer.interfaceOption("grand_exchange", "add_1", "Add 1") }
            confirm(buyer)
            tick()
            assertEquals(OfferState.CompletedBuy, buyer.offers[0].state)
        }

        Players.add(seller)
        exchange.login(seller)

        assertEquals(10, seller.offers[1].completed)
        assertTrue(seller.inventories.inventory("collection_box_1").contains("coins", 50))
    }

    @Test
    fun `Logging in keeps offers from becoming inactive`() {
        val seller = createPlayer(Tile(3164, 3487), "seller")
        seller.inventory.add("air_rune", 100)
        sell(seller, "air_rune")
        confirm(seller)
        tick()
        val offer = seller.offers[1]
        val day = 24 * 60 * 60 * 1000L

        startTime += 6 * day
        setCurrentTime { startTime }
        exchange.login(seller)

        // 12 days since placed but only 6 since last login
        startTime += 6 * day
        setCurrentTime { startTime }
        exchange.offers.removeInactive(7)

        assertTrue(exchange.offers.active(offer))
    }

    @Test
    fun `Aborting a pending offer in the same tick does not open it`() {
        val buyer = createPlayer(Tile(3164, 3487), "buyer")
        buyer.inventory.add("coins", 1_000)
        buy(buyer, "air_rune")
        buyer.interfaceOption("grand_exchange", "add_100", "Add 100")
        confirm(buyer)

        // Abort requested before the pending offer is processed
        abort(buyer, 0)

        assertEquals(OfferState.CompletedBuy, buyer.offers[0].state)
        assertTrue(exchange.offers.buying("air_rune").isEmpty())
        assertFalse(exchange.offers.active(buyer.offers[0]))
    }

    @Test
    fun `Nothing is taken while offers can't be made`() {
        val seller = createPlayer(Tile(3164, 3487), "seller")
        seller.inventory.add("air_rune", 100)
        sell(seller, "air_rune")
        mockkObject(exchange)
        every { exchange.ready() } returns false
        try {
            confirm(seller)
        } finally {
            unmockkObject(exchange)
        }

        assertEquals(100, seller.inventory.count("air_rune"))
        assertTrue(seller.offers.all { it.isEmpty() })
        assertTrue(seller.containsMessage("The Grand Exchange is unavailable"))
    }

    @Test
    fun `Can't confirm an offer over an occupied slot`() {
        val seller = createPlayer(Tile(3164, 3487), "seller")
        seller.inventory.add("air_rune", 100)
        sell(seller, "air_rune")
        confirm(seller)
        tick()
        val first = seller.offers[1].copy()
        seller.inventory.add("air_rune", 50)

        sell(seller, "air_rune")
        confirm(seller)

        assertEquals(first, seller.offers[1])
        assertEquals(50, seller.inventory.count("air_rune"))
    }

    @Test
    fun `A claim that doesn't fit in the collection box isn't counted twice`() {
        val seller = createPlayer(Tile(3164, 3487), "seller")
        seller.inventory.add("air_rune", 10)
        sell(seller, "air_rune")
        confirm(seller)
        tick()
        val box = seller.inventories.inventory("collection_box_1")
        box.add("coins", Int.MAX_VALUE)

        val buyer = createPlayer(Tile(3164, 3487), "buyer")
        buyer.inventory.add("coins", 1_000)
        buy(buyer, "air_rune")
        buyer.interfaceOption("grand_exchange", "add_10", "Add 10")
        confirm(buyer)
        tick()

        // Sale couldn't be collected so is queued without progressing the offer
        assertEquals(0, seller.offers[1].completed)
        box.clear()
        exchange.login(seller)

        assertEquals(10, seller.offers[1].completed)
        assertEquals(OfferState.CompletedSell, seller.offers[1].state)
        assertTrue(box.contains("coins", 50))
    }

    @Test
    fun `Offer that can't be collected is left open instead of trading`() {
        val seller = createPlayer(Tile(3164, 3487), "seller")
        seller.inventory.add("air_rune", 10)
        sell(seller, "air_rune")
        confirm(seller)
        tick()

        val buyer = createPlayer(Tile(3164, 3487), "buyer")
        buyer.inventory.add("coins", 1_000)
        buy(buyer, "air_rune")
        buyer.interfaceOption("grand_exchange", "add_10", "Add 10")
        confirm(buyer)
        buyer.inventories.inventory("collection_box_0").add("air_rune", Int.MAX_VALUE)
        tick()

        assertEquals(OfferState.OpenBuy, buyer.offers[0].state)
        assertEquals(0, buyer.offers[0].completed)
        assertEquals(OfferState.OpenSell, seller.offers[1].state)
        assertEquals(0, seller.offers[1].completed)
    }

    @Test
    fun `Offers placed in the same millisecond can still be matched`() {
        val seller = createPlayer(Tile(3164, 3487), "seller")
        seller.inventory.add("air_rune", 10)
        sell(seller, "air_rune")
        confirm(seller)
        tick()
        val buyer = createPlayer(Tile(3164, 3487), "buyer")
        buyer.inventory.add("coins", 1_000)
        buy(buyer, "air_rune")
        buyer.interfaceOption("grand_exchange", "add_10", "Add 10")
        // No time passes between the offers so the open offer has an age of zero
        buyer.interfaceOption("grand_exchange", "confirm", "Confirm Offer")
        tick()

        assertEquals(OfferState.CompletedBuy, buyer.offers[0].state)
        assertEquals(OfferState.CompletedSell, seller.offers[1].state)
    }

    @Test
    fun `Sell skips buyers who have reached their buy limit`() {
        val definition = ItemDefinitions.get("rune_longsword")
        val originalParams = definition.params
        definition.params = (originalParams ?: emptyMap()) + (Params.LIMIT to 1)
        try {
            val capped = createPlayer(Tile(3164, 3487), "capped")
            capped.inventory.add("coins", 100_000)
            val other = createPlayer(Tile(3164, 3487), "other")
            other.inventory.add("coins", 100_000)

            // Use up the capped buyer's limit
            val first = createPlayer(Tile(3164, 3487), "first")
            first.inventory.add("rune_longsword")
            sell(first, "rune_longsword")
            confirm(first)
            tick()
            buy(capped, "rune_longsword")
            capped.interfaceOption("grand_exchange", "add_1", "Add 1")
            confirm(capped)
            tick()
            collect(capped, 0)

            // Both place buy offers at the same price, the capped buyer first so it would be sampled first
            for (buyer in listOf(capped, other)) {
                buy(buyer, "rune_longsword")
                buyer.interfaceOption("grand_exchange", "add_1", "Add 1")
                confirm(buyer)
                tick()
            }

            val seller = createPlayer(Tile(3164, 3487), "seller")
            seller.inventory.add("rune_longsword")
            sell(seller, "rune_longsword")
            confirm(seller)
            tick()

            assertEquals(OfferState.CompletedSell, seller.offers[1].state)
            assertEquals(OfferState.CompletedBuy, other.offers[0].state)
            assertEquals(OfferState.OpenBuy, capped.offers[0].state)
        } finally {
            definition.params = originalParams
        }
    }

    @Test
    fun `Offers command lists sell offers`() {
        val seller = createPlayer(Tile(3164, 3487), "seller")
        seller.inventory.add("air_rune", 10)
        sell(seller, "air_rune")
        confirm(seller)
        tick()
        val admin = createPlayer(Tile(3164, 3487), "admin")
        admin.rights = PlayerRights.Admin

        runTest { Commands.call(admin, "offers air_rune") }

        assertTrue(admin.containsMessage("1 sell offers found."))
        assertTrue(admin.containsMessage("amount: 10 player: seller"))
    }

    @Test
    fun `Sell item mid price using coins in bank`() {
        val seller = createPlayer(Tile(3164, 3487), "seller")
        seller.inventory.add("rune_longsword")
        val buyer = createPlayer(Tile(3164, 3487), "buyer")
        buyer.bank.add("coins", 20_000)

        sell(seller, "rune_longsword")
        confirm(seller)
        val expectedSell = ExchangeOffer(1, "rune_longsword", 1, 19_000, OfferState.PendingSell)
        assertOffer(expectedSell, seller, 1)
        tick()
        assertOffer(expectedSell.copy(state = OfferState.OpenSell), seller, 1)

        buy(buyer, "rune_longsword")
        buyer.interfaceOption("grand_exchange", "add_1", "Add 1")
        confirm(buyer)

        val expectedBuy = ExchangeOffer(2, "rune_longsword", 1, 19_000, OfferState.PendingBuy)
        assertOffer(expectedBuy, buyer, 0)
        tick()
        assertOffer(expectedSell.copy(state = OfferState.CompletedSell, completed = 1, coins = 19_000), seller, 1)
        assertOffer(expectedBuy.copy(state = OfferState.CompletedBuy, completed = 1, coins = 19_000), buyer, 0)

        collect(buyer, 0)
        collect(seller, 1)

        assertEquals(1, buyer.inventory.count("rune_longsword"))
        assertEquals(1_000, buyer.bank.count("coins"))
        assertEquals(0, seller.inventory.count("rune_longsword"))
        assertEquals(19_000, seller.inventory.count("coins"))
    }

    @Test
    fun `Sell item with sellers tax`() {
        Settings.load(mapOf("grandExchange.tax" to "0.02"))
        val seller = createPlayer(Tile(3164, 3487), "seller")
        seller.inventory.add("rune_longsword")
        val buyer = createPlayer(Tile(3164, 3487), "buyer")
        buyer.bank.add("coins", 20_000)

        sell(seller, "rune_longsword")
        confirm(seller)
        val expectedSell = ExchangeOffer(1, "rune_longsword", 1, 19_000, OfferState.PendingSell)
        assertOffer(expectedSell, seller, 1)
        tick()
        assertOffer(expectedSell.copy(state = OfferState.OpenSell), seller, 1)

        buy(buyer, "rune_longsword")
        buyer.interfaceOption("grand_exchange", "add_1", "Add 1")
        confirm(buyer)

        val expectedBuy = ExchangeOffer(2, "rune_longsword", 1, 19_000, OfferState.PendingBuy)
        assertOffer(expectedBuy, buyer, 0)
        tick()
        assertOffer(expectedSell.copy(state = OfferState.CompletedSell, completed = 1, coins = 19_000), seller, 1)
        assertOffer(expectedBuy.copy(state = OfferState.CompletedBuy, completed = 1, coins = 19_000), buyer, 0)

        collect(buyer, 0)
        collect(seller, 1)

        assertEquals(1, buyer.inventory.count("rune_longsword"))
        assertEquals(1_000, buyer.bank.count("coins"))
        assertEquals(0, seller.inventory.count("rune_longsword"))
        assertEquals(18_620, seller.inventory.count("coins"))
    }

    @Test
    fun `Sellers tax is capped`() {
        Settings.load(mapOf("grandExchange.tax" to "0.02", "grandExchange.tax.limit" to "5000000", "grandExchange.priceLimit" to "false"))
        val seller = createPlayer(Tile(3164, 3487), "seller")
        seller.inventory.add("rune_longsword")
        val buyer = createPlayer(Tile(3164, 3487), "buyer")
        buyer.bank.add("coins", 500_000_000)

        sell(seller, "rune_longsword")
        seller.interfaceOption("grand_exchange", "offer_x", "Edit Price")
        (seller.suspension as? Suspension.IntEntry)?.resume(500_000_000)
        confirm(seller)
        val expectedSell = ExchangeOffer(1, "rune_longsword", 1, 500_000_000, OfferState.PendingSell)
        assertOffer(expectedSell, seller, 1)
        tick()
        assertOffer(expectedSell.copy(state = OfferState.OpenSell), seller, 1)

        buy(buyer, "rune_longsword")
        buyer.interfaceOption("grand_exchange", "add_1", "Add 1")
        buyer.interfaceOption("grand_exchange", "offer_x", "Edit Price")
        (buyer.suspension as? Suspension.IntEntry)?.resume(500_000_000)
        confirm(buyer)

        val expectedBuy = ExchangeOffer(2, "rune_longsword", 1, 500_000_000, OfferState.PendingBuy)
        assertOffer(expectedBuy, buyer, 0)
        tick()
        assertOffer(expectedSell.copy(state = OfferState.CompletedSell, completed = 1, coins = 500_000_000), seller, 1)
        assertOffer(expectedBuy.copy(state = OfferState.CompletedBuy, completed = 1, coins = 500_000_000), buyer, 0)

        collect(buyer, 0)
        collect(seller, 1)

        assertEquals(1, buyer.inventory.count("rune_longsword"))
        assertEquals(0, buyer.bank.count("coins"))
        assertEquals(0, seller.inventory.count("rune_longsword"))
        assertEquals(495_000_000, seller.inventory.count("coins"))
    }

    @Test
    fun `Sell item priced more than existing offer does nothing`() {
        val seller = createPlayer(Tile(3164, 3487), "seller")
        seller.inventory.add("abyssal_whip")
        val buyer = createPlayer(Tile(3164, 3487), "buyer")
        buyer.inventory.add("coins", 1_000_000)

        buy(buyer, "abyssal_whip")
        buyer.interfaceOption("grand_exchange", "add_1", "Add 1")
        confirm(buyer)
        val expectedBuy = ExchangeOffer(1, "abyssal_whip", 1, 865_326, OfferState.PendingBuy)
        assertOffer(expectedBuy, buyer, 0)

        sell(seller, "abyssal_whip")
        seller.interfaceOption("grand_exchange", "offer_max", "Offer Maximum Price")
        confirm(seller)
        val expectedSell = ExchangeOffer(2, "abyssal_whip", 1, 908_593, OfferState.PendingSell)
        assertOffer(expectedSell, seller, 1)

        tick()

        assertOffer(expectedBuy.copy(state = OfferState.OpenBuy), buyer, 0)
        assertOffer(expectedSell.copy(state = OfferState.OpenSell), seller, 1)
    }

    @Test
    fun `Sell item underpriced sells to highest buyer`() {
        val seller = createPlayer(Tile(3164, 3487), "seller")
        seller.inventory.add("flax_noted", 100)
        val buyer1 = createPlayer(Tile(3164, 3487), "buyer")
        buyer1.inventory.add("coins", 10_000)
        val buyer2 = createPlayer(Tile(3164, 3487), "buyer2")
        buyer2.inventory.add("coins", 10_000)

        buy(buyer1, "flax")
        buyer1.interfaceOption("grand_exchange", "add_100", "Add 100")
        confirm(buyer1)
        val expectedBuy1 = ExchangeOffer(1, "flax", 100, 67, OfferState.PendingBuy)
        assertOffer(expectedBuy1, buyer1, 0)

        buy(buyer2, "flax")
        buyer2.interfaceOption("grand_exchange", "add_100", "Add 100")
        buyer2.interfaceOption("grand_exchange", "offer_max", "Offer Maximum Price")
        confirm(buyer2)
        val expectedBuy2 = ExchangeOffer(2, "flax", 100, 71, OfferState.PendingBuy)
        assertOffer(expectedBuy2, buyer2, 0)

        sell(seller, "flax_noted")
        seller.interfaceOption("grand_exchange", "offer_min", "Offer Minimum Price")
        confirm(seller)
        val expectedSell = ExchangeOffer(3, "flax", 100, 64, OfferState.PendingSell)
        assertOffer(expectedSell, seller, 1)

        tick()

        assertOffer(expectedBuy1.copy(state = OfferState.OpenBuy), buyer1, 0)
        assertOffer(expectedBuy2.copy(state = OfferState.CompletedBuy, completed = 100, coins = 7_100), buyer2, 0)
        assertOffer(expectedSell.copy(state = OfferState.CompletedSell, completed = 100, coins = 7_100), seller, 1)
        val buyerBox = buyer2.inventories.inventory("collection_box_0")
        val sellerBox = seller.inventories.inventory("collection_box_1")
        assertTrue(buyerBox.contains("flax", 100))
        assertTrue(sellerBox.contains("coins", 7100))
    }

    @Test
    fun `Buying over price will give lowest open sell offer`() {
        val seller1 = createPlayer(Tile(3164, 3487), "seller1")
        seller1.inventory.add("abyssal_whip")
        val seller2 = createPlayer(Tile(3164, 3487), "seller2")
        seller2.inventory.add("abyssal_whip")
        val buyer = createPlayer(Tile(3164, 3487), "buyer")
        buyer.inventory.add("coins", 1_000_000)

        sell(seller1, "abyssal_whip")
        confirm(seller1)
        val expectedSell = ExchangeOffer(1, "abyssal_whip", 1, 865_326, OfferState.PendingSell)
        assertOffer(expectedSell, seller1, 1)

        sell(seller2, "abyssal_whip")
        seller2.interfaceOption("grand_exchange", "offer_max", "Offer Maximum Price")
        confirm(seller2)
        assertOffer(expectedSell.copy(id = 2, price = 908_593), seller2, 1)

        buy(buyer, "abyssal_whip")
        buyer.interfaceOption("grand_exchange", "add_1", "Add 1")
        buyer.interfaceOption("grand_exchange", "offer_max", "Offer Maximum Price")
        confirm(buyer)
        val expectedBuy = ExchangeOffer(3, "abyssal_whip", 1, 908_593, OfferState.PendingBuy)
        assertOffer(expectedBuy, buyer, 0)

        tick()

        assertOffer(expectedSell.copy(id = 2, price = 908_593, state = OfferState.OpenSell), seller2, 1)
        assertOffer(expectedSell.copy(state = OfferState.CompletedSell, completed = 1, coins = 865_326), seller1, 1)
        assertOffer(expectedBuy.copy(state = OfferState.CompletedBuy, completed = 1, coins = 865_326), buyer, 0)
        val buyerBox = buyer.inventories.inventory("collection_box_0")
        val sellerBox = seller1.inventories.inventory("collection_box_1")
        assertTrue(buyerBox.contains("abyssal_whip"))
        assertTrue(buyerBox.contains("coins", 43_267))
        assertTrue(sellerBox.contains("coins", 865_326))
    }

    @Test
    fun `Buy item priced less than existing offer does nothing`() {
        val seller = createPlayer(Tile(3164, 3487), "seller")
        seller.inventory.add("abyssal_whip")
        val buyer = createPlayer(Tile(3164, 3487), "buyer")
        buyer.inventory.add("coins", 1_000_000)

        sell(seller, "abyssal_whip")
        confirm(seller)
        val expectedSell = ExchangeOffer(1, "abyssal_whip", 1, 865_326, OfferState.PendingSell)
        assertOffer(expectedSell, seller, 1)

        buy(buyer, "abyssal_whip")
        buyer.interfaceOption("grand_exchange", "add_1", "Add 1")
        buyer.interfaceOption("grand_exchange", "offer_min", "Offer Minimum Price")
        confirm(buyer)
        val expectedBuy = ExchangeOffer(2, "abyssal_whip", 1, 822_060, OfferState.PendingBuy)
        assertOffer(expectedBuy, buyer, 0)

        tick()

        assertOffer(expectedBuy.copy(state = OfferState.OpenBuy), buyer, 0)
        assertOffer(expectedSell.copy(state = OfferState.OpenSell), seller, 1)
    }

    @Test
    fun `Multiple buy offers at same price samples one`() {
        val seller = createPlayer(Tile(3164, 3487), "seller")
        seller.inventory.add("fire_rune", 100)
        val buyer1 = createPlayer(Tile(3164, 3487), "buyer")
        buyer1.inventory.add("coins", 10_000)
        val buyer2 = createPlayer(Tile(3164, 3487), "buyer2")
        buyer2.inventory.add("coins", 10_000)

        buy(buyer1, "fire_rune")
        buyer1.interfaceOption("grand_exchange", "add_100", "Add 100")
        confirm(buyer1)
        val expectedBuy1 = ExchangeOffer(1, "fire_rune", 100, 4, OfferState.PendingBuy)
        assertOffer(expectedBuy1, buyer1, 0)

        buy(buyer2, "fire_rune")
        buyer2.interfaceOption("grand_exchange", "add_100", "Add 100")
        confirm(buyer2)
        val expectedBuy2 = ExchangeOffer(2, "fire_rune", 100, 4, OfferState.PendingBuy)
        assertOffer(expectedBuy2, buyer2, 0)

        sell(seller, "fire_rune")
        confirm(seller)
        val expectedSell = ExchangeOffer(3, "fire_rune", 100, 4, OfferState.PendingSell)
        assertOffer(expectedSell, seller, 1)

        tick()

        assertOffer(expectedBuy1.copy(state = OfferState.CompletedBuy, completed = 100, coins = 400), buyer1, 0)
        assertOffer(expectedBuy2.copy(state = OfferState.OpenBuy), buyer2, 0)
        assertOffer(expectedSell.copy(state = OfferState.CompletedSell, completed = 100, coins = 400), seller, 1)
        val buyerBox = buyer1.inventories.inventory("collection_box_0")
        val sellerBox = seller.inventories.inventory("collection_box_1")
        assertTrue(buyerBox.contains("fire_rune", 100))
        assertTrue(sellerBox.contains("coins", 50))
    }

    @Test
    fun `Multiple sell offers at same price samples one`() {
        val seller1 = createPlayer(Tile(3164, 3487), "seller1")
        seller1.inventory.add("abyssal_whip")
        val seller2 = createPlayer(Tile(3164, 3487), "seller2")
        seller2.inventory.add("abyssal_whip")
        val buyer = createPlayer(Tile(3164, 3487), "buyer")
        buyer.inventory.add("coins", 1_000_000)

        sell(seller1, "abyssal_whip")
        confirm(seller1)
        val expectedSell1 = ExchangeOffer(1, "abyssal_whip", 1, 865_326, OfferState.PendingSell)
        assertOffer(expectedSell1, seller1, 1)

        sell(seller2, "abyssal_whip")
        confirm(seller2)
        val expectedSell2 = ExchangeOffer(2, "abyssal_whip", 1, 865_326, OfferState.PendingSell)
        assertOffer(expectedSell2, seller2, 1)

        buy(buyer, "abyssal_whip")
        buyer.interfaceOption("grand_exchange", "add_1", "Add 1")
        confirm(buyer)
        val expectedBuy = ExchangeOffer(3, "abyssal_whip", 1, 865_326, OfferState.PendingBuy)
        assertOffer(expectedBuy, buyer, 0)

        tick()

        assertOffer(expectedSell1.copy(state = OfferState.CompletedSell, completed = 1, coins = 865_326), seller1, 1)
        assertOffer(expectedSell2.copy(state = OfferState.OpenSell), seller2, 1)
        assertOffer(expectedBuy.copy(state = OfferState.CompletedBuy, completed = 1, coins = 865_326), buyer, 0)
        val buyerBox = buyer.inventories.inventory("collection_box_0")
        val sellerBox = seller1.inventories.inventory("collection_box_1")
        assertTrue(buyerBox.contains("abyssal_whip"))
        assertEquals(0, buyerBox.count("coins"))
        assertTrue(sellerBox.contains("coins", 865_326))
    }

    @Test
    fun `Buy more amount than available`() {
        val seller1 = createPlayer(Tile(3164, 3487), "seller1")
        seller1.inventory.add("abyssal_whip")
        val seller2 = createPlayer(Tile(3164, 3487), "seller2")
        seller2.inventory.add("abyssal_whip")
        val buyer = createPlayer(Tile(3164, 3487), "buyer")
        buyer.inventory.add("coins", 10_000_000)

        sell(seller1, "abyssal_whip")
        confirm(seller1)
        val expectedSell1 = ExchangeOffer(1, "abyssal_whip", 1, 865_326, OfferState.PendingSell)
        assertOffer(expectedSell1, seller1, 1)

        sell(seller2, "abyssal_whip")
        confirm(seller2)
        val expectedSell2 = ExchangeOffer(2, "abyssal_whip", 1, 865_326, OfferState.PendingSell)
        assertOffer(expectedSell2, seller2, 1)

        buy(buyer, "abyssal_whip")
        buyer.interfaceOption("grand_exchange", "add_10", "Add 10")
        buyer.interfaceOption("grand_exchange", "offer_max", "Offer Maximum Price")
        confirm(buyer)
        val expectedBuy = ExchangeOffer(3, "abyssal_whip", 10, 908_593, OfferState.PendingBuy)
        assertOffer(expectedBuy, buyer, 0)

        tick()

        assertOffer(expectedSell1.copy(state = OfferState.CompletedSell, completed = 1, coins = 865_326), seller1, 1)
        assertOffer(expectedSell2.copy(state = OfferState.CompletedSell, completed = 1, coins = 865_326), seller2, 1)
        assertOffer(expectedBuy.copy(state = OfferState.OpenBuy, completed = 2, coins = 1_730_652), buyer, 0)
        val buyerBox = buyer.inventories.inventory("collection_box_0")
        val sellerBox = seller1.inventories.inventory("collection_box_1")
        assertTrue(buyerBox.contains("abyssal_whip"))
        assertTrue(buyerBox.contains("coins", 86_534))
        assertTrue(sellerBox.contains("coins", 865_326))
    }

    @Test
    fun `Buy less amount than available`() {
        val seller1 = createPlayer(Tile(3164, 3487), "seller1")
        seller1.inventory.add("spirit_shards", 1_000)
        val seller2 = createPlayer(Tile(3164, 3487), "seller2")
        seller2.inventory.add("spirit_shards", 1_000)
        val buyer = createPlayer(Tile(3164, 3487), "buyer")
        buyer.inventory.add("coins", 1_000_000)

        sell(seller1, "spirit_shards")
        confirm(seller1)
        val expectedSell1 = ExchangeOffer(1, "spirit_shards", 1_000, 24, OfferState.PendingSell)
        assertOffer(expectedSell1, seller1, 1)

        sell(seller2, "spirit_shards")
        confirm(seller2)
        val expectedSell2 = ExchangeOffer(2, "spirit_shards", 1_000, 24, OfferState.PendingSell)
        assertOffer(expectedSell2, seller2, 1)

        buy(buyer, "spirit_shards")
        buyer.interfaceOption("grand_exchange", "add_x", "Edit Quantity")
        (buyer.suspension as? Suspension.IntEntry)?.resume(1_500)
        confirm(buyer)
        val expectedBuy = ExchangeOffer(3, "spirit_shards", 1_500, 24, OfferState.PendingBuy)
        assertOffer(expectedBuy, buyer, 0)

        tick()

        assertOffer(expectedSell1.copy(state = OfferState.CompletedSell, completed = 1_000, coins = 24_000), seller1, 1)
        assertOffer(expectedSell2.copy(state = OfferState.OpenSell, completed = 500, coins = 12_000), seller2, 1)
        assertOffer(expectedBuy.copy(state = OfferState.CompletedBuy, completed = 1_500, coins = 36_000), buyer, 0)
        val buyerBox = buyer.inventories.inventory("collection_box_0")
        val sellerBox = seller1.inventories.inventory("collection_box_1")
        assertTrue(buyerBox.contains("spirit_shards", 1_500))
        assertTrue(sellerBox.contains("coins", 24_000))
    }

    @Test
    fun `Sell more amount than demand`() {
        val seller = createPlayer(Tile(3164, 3487), "seller")
        seller.inventory.add("fire_rune", 100)
        val buyer1 = createPlayer(Tile(3164, 3487), "buyer")
        buyer1.inventory.add("coins", 1_000)
        val buyer2 = createPlayer(Tile(3164, 3487), "buyer2")
        buyer2.inventory.add("coins", 1_000)

        buy(buyer1, "fire_rune")
        buyer1.interfaceOption("grand_exchange", "add_10", "Add 10")
        confirm(buyer1)
        val expectedBuy1 = ExchangeOffer(1, "fire_rune", 10, 4, OfferState.PendingBuy)
        assertOffer(expectedBuy1, buyer1, 0)

        buy(buyer2, "fire_rune")
        buyer2.interfaceOption("grand_exchange", "add_10", "Add 10")
        confirm(buyer2)
        val expectedBuy2 = ExchangeOffer(2, "fire_rune", 10, 4, OfferState.PendingBuy)
        assertOffer(expectedBuy2, buyer2, 0)

        sell(seller, "fire_rune")
        confirm(seller)
        val expectedSell = ExchangeOffer(3, "fire_rune", 100, 4, OfferState.PendingSell)
        assertOffer(expectedSell, seller, 1)

        tick()

        assertOffer(expectedBuy1.copy(state = OfferState.CompletedBuy, completed = 10, coins = 40), buyer1, 0)
        assertOffer(expectedBuy2.copy(state = OfferState.CompletedBuy, completed = 10, coins = 40), buyer2, 0)
        assertOffer(expectedSell.copy(state = OfferState.OpenSell, completed = 20, coins = 80), seller, 1)
        val buyerBox = buyer1.inventories.inventory("collection_box_0")
        val sellerBox = seller.inventories.inventory("collection_box_1")
        assertTrue(buyerBox.contains("fire_rune", 10))
        assertTrue(sellerBox.contains("coins", 80))
    }

    @Test
    fun `Sell less amount than demand`() {
        val seller = createPlayer(Tile(3164, 3487), "seller")
        seller.inventory.add("fire_rune", 15)
        val buyer1 = createPlayer(Tile(3164, 3487), "buyer")
        buyer1.inventory.add("coins", 1_000)
        val buyer2 = createPlayer(Tile(3164, 3487), "buyer2")
        buyer2.inventory.add("coins", 1_000)

        buy(buyer1, "fire_rune")
        buyer1.interfaceOption("grand_exchange", "add_10", "Add 10")
        confirm(buyer1)
        val expectedBuy1 = ExchangeOffer(1, "fire_rune", 10, 4, OfferState.PendingBuy)
        assertOffer(expectedBuy1, buyer1, 0)

        buy(buyer2, "fire_rune")
        buyer2.interfaceOption("grand_exchange", "add_10", "Add 10")
        confirm(buyer2)
        val expectedBuy2 = ExchangeOffer(2, "fire_rune", 10, 4, OfferState.PendingBuy)
        assertOffer(expectedBuy2, buyer2, 0)

        sell(seller, "fire_rune")
        confirm(seller)
        val expectedSell = ExchangeOffer(3, "fire_rune", 15, 4, OfferState.PendingSell)
        assertOffer(expectedSell, seller, 1)

        tick()

        assertOffer(expectedBuy1.copy(state = OfferState.CompletedBuy, completed = 10, coins = 40), buyer1, 0)
        assertOffer(expectedBuy2.copy(state = OfferState.OpenBuy, completed = 5, coins = 20), buyer2, 0)
        assertOffer(expectedSell.copy(state = OfferState.CompletedSell, completed = 15, coins = 60), seller, 1)
        val buyerBox = buyer1.inventories.inventory("collection_box_0")
        val sellerBox = seller.inventories.inventory("collection_box_1")
        assertTrue(buyerBox.contains("fire_rune", 10))
        assertTrue(sellerBox.contains("coins", 60))
    }

    @Test
    fun `Cancel an uncompleted sale`() {
        val seller = createPlayer(Tile(3164, 3487), "seller")
        seller.inventory.add("air_rune", 100)

        sell(seller, "air_rune")
        confirm(seller)
        val expectedSell = ExchangeOffer(1, "air_rune", 100, 5, OfferState.PendingSell)
        assertOffer(expectedSell, seller, 1)
        tick()

        abort(seller, 1)
        assertOffer(expectedSell.copy(state = OfferState.CompletedSell), seller, 1)

        collect(seller, 1)

        assertEquals(100, seller.inventory.count("air_rune"))
        assertEquals(0, seller.inventory.count("coins"))
    }

    @Test
    fun `Cancel an uncompleted purchase`() {
        val buyer = createPlayer(Tile(3164, 3487), "buyer")
        buyer.inventory.add("coins", 1_000)

        buy(buyer, "air_rune")
        buyer.interfaceOption("grand_exchange", "add_100", "Add 100")
        confirm(buyer)

        val expectedBuy = ExchangeOffer(1, "air_rune", 100, 5, OfferState.PendingBuy)
        assertOffer(expectedBuy, buyer, 0)
        tick()

        abort(buyer, 0)
        assertOffer(expectedBuy.copy(state = OfferState.CompletedBuy), buyer, 0)

        collect(buyer, 0)

        assertEquals(0, buyer.inventory.count("air_rune"))
        assertEquals(1_000, buyer.inventory.count("coins"))
    }

    @Test
    fun `Cancel a partially completed sale`() {
        val seller = createPlayer(Tile(3164, 3487), "seller")
        seller.inventory.add("rune_longsword", 2)
        val buyer = createPlayer(Tile(3164, 3487), "buyer")
        buyer.inventory.add("coins", 20_000)

        buy(buyer, "rune_longsword")
        buyer.interfaceOption("grand_exchange", "add_1", "Add 1")
        confirm(buyer)
        val expectedBuy = ExchangeOffer(1, "rune_longsword", 1, 19_000, OfferState.PendingBuy)
        assertOffer(expectedBuy, buyer, 0)
        tick()

        sell(seller, "rune_longsword")
        seller.interfaceOption("grand_exchange", "increase_quantity", "Increase Quantity")
        confirm(seller)
        val expectedSell = ExchangeOffer(2, "rune_longsword", 2, 19_000, OfferState.PendingSell)
        assertOffer(expectedSell, seller, 1)
        tick()

        assertOffer(expectedBuy.copy(state = OfferState.CompletedBuy, completed = 1, coins = 19_000), buyer, 0)
        assertOffer(expectedSell.copy(state = OfferState.OpenSell, completed = 1, coins = 19_000), seller, 1)
        val sellerBox = seller.inventories.inventory("collection_box_1")
        assertTrue(sellerBox.contains("coins", 19_000))

        abort(seller, 1)
        collect(seller, 1)
        assertEquals(1, seller.inventory.count("rune_longsword"))
        assertEquals(19_000, seller.inventory.count("coins"))
    }

    @Test
    fun `Cancel a partially completed purchase`() {
        val seller = createPlayer(Tile(3164, 3487), "seller")
        seller.inventory.add("rune_longsword")
        val buyer = createPlayer(Tile(3164, 3487), "buyer")
        buyer.inventory.add("coins", 190_000)

        sell(seller, "rune_longsword")
        confirm(seller)
        val expectedSell = ExchangeOffer(1, "rune_longsword", 1, 19_000, OfferState.PendingSell)
        assertOffer(expectedSell, seller, 1)

        buy(buyer, "rune_longsword")
        buyer.interfaceOption("grand_exchange", "add_10", "Add 10")
        confirm(buyer)
        val expectedBuy = ExchangeOffer(2, "rune_longsword", 10, 19_000, OfferState.PendingBuy)
        assertOffer(expectedBuy, buyer, 0)
        tick()

        assertOffer(expectedBuy.copy(state = OfferState.OpenBuy, completed = 1, coins = 19_000), buyer, 0)
        assertOffer(expectedSell.copy(state = OfferState.CompletedSell, completed = 1, coins = 19_000), seller, 1)
        val buyerBox = buyer.inventories.inventory("collection_box_0")
        assertTrue(buyerBox.contains("rune_longsword"))

        abort(buyer, 0)
        collect(buyer, 0)
        assertEquals(1, buyer.inventory.count("rune_longsword"))
        assertEquals(171_000, buyer.inventory.count("coins"))
    }

    @Test
    fun `Can't cancel completed offers`() {
        val seller = createPlayer(Tile(3164, 3487), "seller")
        seller.inventory.add("rune_longsword")
        val buyer = createPlayer(Tile(3164, 3487), "buyer")
        buyer.inventory.add("coins", 20_000)

        sell(seller, "rune_longsword")
        confirm(seller)
        val expectedSell = ExchangeOffer(1, "rune_longsword", 1, 19_000, OfferState.PendingSell)
        assertOffer(expectedSell, seller, 1)
        tick()
        assertOffer(expectedSell.copy(state = OfferState.OpenSell), seller, 1)

        buy(buyer, "rune_longsword")
        buyer.interfaceOption("grand_exchange", "add_1", "Add 1")
        confirm(buyer)

        val expectedBuy = ExchangeOffer(2, "rune_longsword", 1, 19_000, OfferState.PendingBuy)
        assertOffer(expectedBuy, buyer, 0)
        tick()
        assertOffer(expectedSell.copy(state = OfferState.CompletedSell, completed = 1, coins = 19_000), seller, 1)
        assertOffer(expectedBuy.copy(state = OfferState.CompletedBuy, completed = 1, coins = 19_000), buyer, 0)

        abort(buyer, 0)
        abort(seller, 1)

        collect(buyer, 0)
        collect(seller, 1)

        assertEquals(1, buyer.inventory.count("rune_longsword"))
        assertEquals(1000, buyer.inventory.count("coins"))
        assertEquals(0, seller.inventory.count("rune_longsword"))
        assertEquals(19000, seller.inventory.count("coins"))
    }

    @Test
    fun `Try sell more items than in inventory`() {
        val seller = createPlayer(Tile(3164, 3487), "seller")
        seller.inventory.add("rune_longsword")

        sell(seller, "rune_longsword")
        seller.interfaceOption("grand_exchange", "increase_quantity", "Increase Quantity")
        confirm(seller)
        val expectedSell = ExchangeOffer(1, "rune_longsword", 1, 19_000, OfferState.PendingSell)
        assertOffer(expectedSell, seller, 1)
    }

    @Test
    fun `Can sell a mix of noted an unnoted items in inventory`() {
        val seller = createPlayer(Tile(3164, 3487), "seller")
        seller.inventory.add("rune_longsword")
        seller.inventory.add("rune_longsword_noted")

        sell(seller, "rune_longsword")
        seller.interfaceOption("grand_exchange", "increase_quantity", "Increase Quantity")
        confirm(seller)
        val expectedSell = ExchangeOffer(1, "rune_longsword", 2, 19_000, OfferState.PendingSell)
        assertOffer(expectedSell, seller, 1)
        tick()
        assertOffer(expectedSell.copy(state = OfferState.OpenSell), seller, 1)

        assertFalse(seller.inventory.contains("rune_longsword"))
        assertFalse(seller.inventory.contains("rune_longsword_noted"))
    }

    @Test
    fun `Can't buy for more the coins in inventory`() {
        val buyer = createPlayer(Tile(3164, 3487), "buyer")
        buyer.inventory.add("coins", 10_000)

        buy(buyer, "rune_longsword")
        buyer.interfaceOption("grand_exchange", "add_1", "Add 1")
        confirm(buyer)
        tick()
        assertTrue(buyer.offers[0].isEmpty())
        assertTrue(buyer.containsMessage("You don't have enough coins."))
    }

    @Test
    fun `Can't buy when total price overflows`() {
        Settings.load(mapOf("grandExchange.priceLimit" to "false"))
        val buyer = createPlayer(Tile(3164, 3487), "buyer")
        buyer.inventory.add("coins", 10_000)

        buy(buyer, "rune_longsword")
        buyer.interfaceOption("grand_exchange", "add_x", "Edit Quantity")
        (buyer.suspension as? Suspension.IntEntry)?.resume(3)
        buyer.interfaceOption("grand_exchange", "offer_x", "Edit Price")
        (buyer.suspension as? Suspension.IntEntry)?.resume(1_431_655_766)
        confirm(buyer)
        tick()
        assertTrue(buyer.offers[0].isEmpty())
        assertEquals(10_000, buyer.inventory.count("coins"))
        assertTrue(buyer.containsMessage("The total value of your offer cannot exceed 2147m coins."))
    }

    private fun buy(player: Player, item: String) {
        player.npcOption(clerk, "Exchange")
        tick()
        player.interfaceOption("grand_exchange", "buy_offer_0", "Make Buy Offer")
        tick()
        Dialogues.continueItem(player, item)
    }

    private fun sell(player: Player, item: String) {
        player.npcOption(clerk, "Exchange")
        tick()
        player.interfaceOption("grand_exchange", "sell_offer_1", "Make Sell Offer")
        tick()
        player.interfaceOption("stock_side", "items", "Offer", item = Item(item, 1), slot = player.inventory.indexOf(item))
    }

    private fun confirm(player: Player) {
        startTime += 10
        setCurrentTime { startTime }
        player.interfaceOption("grand_exchange", "confirm", "Confirm Offer")
    }

    private fun collect(player: Player, slot: Int) {
        player.interfaceOption("grand_exchange", "view_offer_$slot", "Make Offer")
        tick()
        player.interfaceOption("grand_exchange", "collect_slot_0", "Collect_notes")
        player.interfaceOption("grand_exchange", "collect_slot_1", "Collect_notes")
    }

    private fun assertOffer(expected: ExchangeOffer, player: Player, slot: Int) {
        val sellOffer = player.offers.getOrNull(slot)
        assertNotNull(sellOffer)
        assertFalse(sellOffer.isEmpty())
        assertEquals(expected.id, sellOffer.id)
        assertEquals(expected, sellOffer)
    }

    private fun abort(player: Player, slot: Int) {
        exchange.cancel(player, slot)
        tick()
    }
}
