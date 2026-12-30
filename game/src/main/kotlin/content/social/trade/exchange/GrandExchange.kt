package content.social.trade.exchange

import com.github.michaelbull.logging.InlineLogger
import content.social.trade.exchange.history.ExchangeHistory
import content.social.trade.exchange.limit.BuyLimits
import world.gregs.voidps.engine.GameLoop
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.sendScript
import world.gregs.voidps.engine.client.ui.chat.plural
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.menu
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.Storage
import world.gregs.voidps.engine.data.definition.AccountDefinitions
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.data.exchange.*
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.event.AuditLog
import world.gregs.voidps.engine.inv.sendInventory
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.timer.epochMilliseconds
import world.gregs.voidps.engine.timer.toTicks
import world.gregs.voidps.network.login.protocol.encode.grandExchange
import world.gregs.voidps.type.random
import java.util.concurrent.TimeUnit
import kotlin.math.ceil
import kotlin.math.floor

/**
 * The Grand Exchange matches buy and sell offers for items between players even when they are not in-game.
 *
 * It's achieved by comparing a new [ExchangeOffer] with existing [OpenOffer] [OpenOffers] which are active offers always stored on the server.
 * - Selling an item priced lower than all existing offers will sell to the highest buyer
 * - Buying an item priced over all existing offers will buy from the lowest seller
 * - Multiple identically priced offers are sampled based on their age; giving older offers a higher probability of being picked.
 *
 * If the target [OpenOffer.account] is not online when the exchange occurs then the items or coins they'll receive is added [claims]
 * to be claimed on next [login].
 *
 * [OpenOffers] older than 7 days become deactivated and need to be canceled and remade.
 *
 * There are [BuyLimits] on number of items that can be purchased within a 4-hour period.
 *
 */
open class GrandExchange(
    val offers: OpenOffers,
    val history: ExchangeHistory,
    private val claims: MutableMap<Int, Claim> = mutableMapOf(),
    private val accounts: AccountDefinitions,
    private val storage: Storage,
    private val loaded: Boolean = true,
) : Runnable {

    protected val limits = BuyLimits()

    protected data class PendingOffer(val account: String, val offer: ExchangeOffer)

    private val pending = mutableListOf<PendingOffer>()

    private data class Cancellation(val account: String, val slot: Int)

    private val cancellations = mutableListOf<Cancellation>()

    private val logger = InlineLogger()

    /**
     * Whether offers can be made, check before taking what's offered from a player
     */
    open fun ready(): Boolean = true

    /**
     * Add an offer to sell an item starting next tick
     */
    open fun sell(player: Player, item: Item, price: Int): ExchangeOffer {
        val id = offers.id()
        val offer = ExchangeOffer(id, item.id, item.amount, price, OfferState.PendingSell)
        offers.add(offer)
        pending.add(PendingOffer(player.accountName, offer))
        AuditLog.event(player, "sell_offer", item, price)
        return offer
    }

    /**
     * Add an offer to buy an item starting next tick
     */
    open fun buy(player: Player, item: Item, price: Int): ExchangeOffer {
        val id = offers.id()
        val offer = ExchangeOffer(id, item.id, item.amount, price, OfferState.PendingBuy)
        offers.add(offer)
        pending.add(PendingOffer(player.accountName, offer))
        AuditLog.event(player, "buy_offer", item, price)
        return offer
    }

    /**
     * Cancel an offer starting next tick
     */
    open fun cancel(player: Player, slot: Int) {
        cancellations.add(Cancellation(player.accountName, slot))
    }

    /**
     * Check for [claims] that were exchanged while the [player] was offline
     * Update existing [offers] with a new [OpenOffer.lastActive]
     */
    open fun login(player: Player) {
        val now = epochMilliseconds()
        var claimed = false
        for (slot in 0 until 6) {
            val offer = player.offers.getOrNull(slot) ?: continue
            if (offer.isEmpty()) {
                continue
            }
            offers.update(player.accountName, offer, now)
            refresh(player, slot)
            val claim = claims.remove(offer.id) ?: continue
            claim(offer.id, player.accountName, offer.item, claim.amount, claim.price, offer.price, offer.sell)
            claimed = true
        }
        if (claimed) {
            player.message("You have items waiting in your Grand Exchange collection box!")
        }
    }

    fun clear() {
        cancellations.clear()
        pending.clear()
        offers.clear()
        claims.clear()
        history.clear()
        limits.clear()
    }

    override fun run() {
        for ((account, index) in cancellations) {
            val player = Players.find(accounts.getByAccount(account)?.displayName ?: "") ?: continue
            val offer = player.offers[index]
            if (offer.isEmpty()) {
                continue
            }
            offers.remove(offer)
            refund(player, index)
        }
        cancellations.clear()
        for (offer in pending) {
            process(offer)
        }
        pending.clear()
        limits.tick()
        if (GameLoop.tick > 0 && GameLoop.tick % 6000 == 0) { // 1 hour
            offers.removeInactive(Settings["grandExchange.offers.activeDays", 0])
            history.clean()
            history.calculatePrices()
            save()
        }
    }

    /**
     * Ends an offer, returning what wasn't traded
     * @return false if there wasn't anywhere to put it
     */
    protected fun refund(player: Player, index: Int): Boolean {
        val offer = player.offers[index]
        if (offer.state.cancelled) {
            return true
        }
        val state = offer.state
        offer.cancel()
        val remaining = offer.amount - offer.completed
        if (!claim(player, offer, offer.item, offer.price, offer.price, remaining, !offer.sell)) {
            // Restore the offer so it can be aborted again later
            offer.state = state
            return false
        }
        refresh(player, index)
        return true
    }

    /**
     * Whether an open [offer] can still be matched
     */
    open fun active(offer: ExchangeOffer): Boolean = offers.active(offer)

    open fun save() {
        if (!loaded) {
            return
        }
        var start = System.currentTimeMillis()
        storage.savePriceHistory(history.history)
        logger.info { "Saved ${history.history.size} item ${"history".plural(history.history.size)} in ${System.currentTimeMillis() - start}ms" }
        start = System.currentTimeMillis()
        storage.saveClaims(claims)
        logger.info { "Saved ${claims.size} exchange ${"claim".plural(claims.size)} in ${System.currentTimeMillis() - start}ms" }
        start = System.currentTimeMillis()
        storage.saveOffers(offers)
        logger.info { "Saved ${offers.size} open ${"offer".plural(offers.size)} in ${System.currentTimeMillis() - start}ms" }
    }

    protected fun process(pending: PendingOffer) {
        val offer = pending.offer
        if (offer.state.cancelled) {
            // Aborted before it was ever opened, it has already been refunded
            return
        }
        if (offer.sell) {
            while (offer.completed < offer.amount) {
                // Find the highest buyer
                val buying = offers.buying(offer.item)
                val entry = buying.lastEntry()
                if (Settings["grandExchange.instantOffer", false]) {
                    val percent = Settings["grandExchange.instantSellUnderMarketPrice", 0.0]
                    val marketPrice = history.marketPrice(offer.item)
                    val instantPrice = marketPrice - (marketPrice * percent).toInt()
                    if (offer.price <= instantPrice) {
                        if (exchange(offer, pending.account, offer.price, mutableListOf(OpenOffer(remaining = offer.amount - offer.completed, lastActive = 0)))) {
                            continue
                        }
                        offers.sell(pending.account, offer)
                        break
                    }
                }
                if (entry == null || entry.key < offer.price || !exchange(offer, pending.account, entry.key, entry.value)) {
                    offers.sell(pending.account, offer)
                    break
                }
            }
        } else {
            while (offer.completed < offer.amount) {
                // Find the cheapest seller
                val selling = offers.selling(offer.item)
                val entry = selling.firstEntry()
                if (Settings["grandExchange.instantOffer", false]) {
                    val percent = Settings["grandExchange.instantBuyOverMarketPrice", 0.0]
                    val marketPrice = history.marketPrice(offer.item)
                    val instantPrice = marketPrice + (marketPrice * percent).toInt()
                    if (offer.price >= instantPrice) {
                        if (exchange(offer, pending.account, offer.price, mutableListOf(OpenOffer(remaining = offer.amount - offer.completed, lastActive = 0)))) {
                            continue
                        }
                        offers.buy(pending.account, offer)
                        break
                    }
                }
                if (entry == null || entry.key > offer.price || !exchange(offer, pending.account, entry.key, entry.value)) {
                    offers.buy(pending.account, offer)
                    break
                }
            }
        }
        val definition = accounts.getByAccount(pending.account) ?: return
        val player = Players.find(definition.displayName) ?: return
        for (i in 0 until 6) {
            refresh(player, i)
        }
    }

    fun refresh(player: Player, index: Int) {
        player.sendInventory("collection_box_$index")
        val offer = player.offers.getOrNull(index) ?: return
        if (offer.isEmpty()) {
            player.removeVarbit("grand_exchange_ranges", "slot_$index")
            player.client?.grandExchange(index)
            return
        }
        val price = history.marketPrice(offer.item)
        if (!Settings["grandExchange.priceLimit", true] && offer.state.open && !active(offer)) {
            // Use timer for inactive offers
            player.addVarbit("grand_exchange_ranges", "slot_$index")
        } else if (Settings["grandExchange.priceLimit", true] && offer.state.open && offer.price !in ceil(price * 0.95).toInt()..ceil(price * 1.05).toInt()) {
            // Timer icon for offers for out of range
            player.addVarbit("grand_exchange_ranges", "slot_$index")
        } else {
            player.removeVarbit("grand_exchange_ranges", "slot_$index")
        }
        player.sendVariable("grand_exchange_ranges")
        val itemDef = ItemDefinitions.get(offer.item)
        player.client?.grandExchange(index, offer.state.int, itemDef.id, offer.price, offer.amount, offer.completed, offer.coins)
    }

    /**
     * Exchange item(s) between a new [offer] and an existing [openOffers]
     */
    private fun exchange(offer: ExchangeOffer, account: String, traderPrice: Int, openOffers: MutableList<OpenOffer>): Boolean {
        // Buyers who've reached their buy limit can't trade, so don't let them block other offers at the same price
        val candidates = if (offer.sell) openOffers.filter { open -> open.account.isEmpty() || limits.limit(open.account, offer.item).let { it == -1 || it > 0 } } else openOffers
        if (candidates.isEmpty()) {
            return false
        }
        val open = weightedSample(candidates)
        // if offer has more or same as other
        val required = offer.amount - offer.completed
        val available = open.remaining
        val buyer = if (offer.sell) open.account else account
        var traded = if (required >= available) available else required
        val limit = if (buyer.isEmpty()) -1 else limits.limit(buyer, offer.item)
        if (limit != -1) {
            traded = traded.coerceAtMost(limit)
            if (traded <= 0) {
                return false
            }
        }
        // Update existing offer, if it can't be collected leave it open untouched rather than trading
        if (!claim(offer.id, account, offer.item, traded, traderPrice, offer.price, offer.sell, queueOnFailure = false)) {
            return false
        }
        // Update open offer and remove if complete
        open.remaining -= traded
        if (open.remaining == 0) {
            offers.remove(open.id, offer.item, traderPrice, !offer.sell)
        }
        claim(open.id, open.account, offer.item, traded, traderPrice, offer.price, !offer.sell)
        // Record the successful exchange
        if (buyer.isNotEmpty()) {
            limits.record(buyer, offer.item, traded)
        }
        history.record(offer.item, traded, traderPrice)
        return true
    }

    /**
     * Queue a pending claim, merging with any existing claim for the same offer so multiple fills aren't lost.
     * Fills at different prices are combined using the (rounded) weighted average price.
     */
    private fun addClaim(id: Int, traded: Int, price: Int) {
        val existing = claims[id]
        if (existing == null) {
            claims[id] = Claim(traded, price)
            return
        }
        val amount = existing.amount.toLong() + traded
        val total = existing.price.toLong() * existing.amount + price.toLong() * traded
        claims[id] = Claim(amount.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), ((total + amount / 2) / amount).toInt())
    }

    /**
     * Update offer and collect items if [account] is online, otherwise queue in [claims] for their next login
     */
    protected open fun claim(id: Int, account: String, item: String, traded: Int, price: Int, otherPrice: Int, sell: Boolean, queueOnFailure: Boolean = true): Boolean {
        if (account.isEmpty()) {
            // Synthetic instant-offer counterparty has nothing to claim
            return true
        }
        val definition = accounts.getByAccount(account)
        val player = Players.find(definition?.displayName ?: "")
        val slot = player?.offers?.indexOfFirst { it.id == id } ?: -1
        val offer = player?.offers?.getOrNull(slot)
        if (offer == null) {
            // Queue offer to be claimed next time they log in
            addClaim(id, traded, price)
            return true
        }
        if (!fill(player, slot, traded, price, otherPrice)) {
            if (queueOnFailure) {
                addClaim(id, traded, price)
            }
            return false
        }
        return true
    }

    /**
     * Collect items traded with a [player]'s offer
     * @return false if there wasn't anywhere to put them
     */
    protected fun fill(player: Player, slot: Int, traded: Int, price: Int, otherPrice: Int): Boolean {
        val offer = player.offers[slot]
        // Progress is only recorded once the claim succeeds so that a queued claim isn't counted twice when it's
        // applied on login.
        if (!claim(player, offer, offer.item, price, otherPrice, traded, offer.sell)) {
            return false
        }
        offer.completed += traded
        if (offer.completed == offer.amount) {
            offer.cancel()
        }
        offer.coins += price * traded
        refresh(player, slot)
        return true
    }

    /**
     * Put exchanged items and coins into the players collection box
     */
    private fun claim(player: Player, offer: ExchangeOffer, item: String, price: Int, otherPrice: Int, traded: Int, sell: Boolean): Boolean {
        val slot = player.offers.indexOfFirst { it.id == offer.id }
        val inv = player.inventories.inventory("collection_box_$slot")
        // Return excess coins if buying higher than lowest sold price.
        var coins = if (sell) price * traded else ((otherPrice - price) * traded).coerceAtLeast(0)
        val tax = Settings["grandExchange.tax", 0.0]
        if (sell && tax > 0.0) {
            val max = Settings["grandExchange.tax.limit", -1]
            coins -= if (max > 0) {
                floor(coins * tax).toInt().coerceAtMost(max)
            } else {
                floor(coins * tax).toInt()
            }
        }
        inv.transaction {
            if (!sell && traded > 0) {
                add(item, traded)
            }
            if (coins > 0) {
                add("coins", coins)
            }
        }
        if (inv.transaction.failed) {
            logger.warn { "Failed to claim GE exchange: ${player.name} $slot $offer $traded $price $coins $sell" }
            return false
        }
        if (player.menu != "grand_exchange" && !player.hasClock("grand_exchange_message_cooldown")) {
            player.start("grand_exchange_message_cooldown", TimeUnit.MINUTES.toTicks(10))
            // https://youtu.be/3ussM7P1j00?si=IHR8ZXl2kN0bjIfx&t=398
            player.message("One or more of your Grand Exchange offers have been updated.")
        }
        return true
    }

    /**
     * Sample the offers provided and weigh in favour of oldest offers
     */
    private fun weightedSample(offers: List<OpenOffer>): OpenOffer {
        if (offers.isEmpty()) {
            throw IllegalArgumentException("Offers must not be empty")
        }
        if (offers.size == 1) {
            return offers.first()
        }
        val cumulative = LongArray(offers.size)
        var totalWeight = 0L
        val now = epochMilliseconds()
        for ((index, offer) in offers.withIndex()) {
            // Minimum weight of one so offers placed this millisecond (or with a clock skew) can still be picked
            totalWeight += (now - offer.lastActive).coerceAtLeast(1)
            cumulative[index] = totalWeight
        }
        val randomValue = random.nextLong(totalWeight)
        val index = cumulative.indexOfFirst { it > randomValue }
        return offers[if (index == -1) offers.lastIndex else index]
    }

    companion object {
        fun clearSelection(player: Player) {
            player["grand_exchange_box"] = -1
            player["grand_exchange_page"] = "offers"
            player.sendScript("item_dialogue_close")
            player.close("stock_side")
            player.close("item_info")
            player.clear("grand_exchange_item")
            player.clear("grand_exchange_item_id")
            player.clear("grand_exchange_price")
            player.clear("grand_exchange_market_price")
            player.clear("grand_exchange_range_min")
            player.clear("grand_exchange_range_max")
            player.clear("grand_exchange_quantity")
        }
    }
}
