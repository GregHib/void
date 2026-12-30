package content.social.trade.exchange

import content.social.trade.exchange.history.ExchangeHistory
import world.gregs.voidps.engine.GameLoop
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.SaveQueue
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.Storage
import world.gregs.voidps.engine.data.definition.AccountDefinitions
import world.gregs.voidps.engine.data.exchange.*
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.event.AuditLog

/**
 * A [GrandExchange] with the offers of players on every world sharing accounts, see [ExchangeMarket].
 * [offers] are only known by the world matching them.
 */
class SharedGrandExchange(
    private val market: ExchangeMarket,
    private val saveQueue: SaveQueue,
    history: ExchangeHistory,
    private val accounts: AccountDefinitions,
    private val storage: Storage,
) : GrandExchange(OpenOffers(), history, mutableMapOf(), accounts, storage),
    ExchangeMarket.World {

    private var leading = false

    /** Players who have made offers since the last tick, and those being saved because of it */
    private val placed = LinkedHashSet<Player>()
    private val saving = LinkedHashSet<Player>()

    /** Offers aborted before they were submitted */
    private val aborted = mutableSetOf<Int>()

    /** Offers of players on this world which expired */
    private val inactive = mutableSetOf<Int>()

    /** Request being matched, and what has come of matching this tick */
    private var matching: ExchangeOffer? = null
    private val fills = mutableListOf<ExchangeFill>()
    private val limited = mutableSetOf<Pair<String, String>>()

    override fun ready(): Boolean = market.ready()

    override fun sell(player: Player, item: Item, price: Int): ExchangeOffer {
        placed.add(player)
        AuditLog.event(player, "sell_offer", item, price)
        return ExchangeOffer(market.id(), item.id, item.amount, price, OfferState.PendingSell)
    }

    override fun buy(player: Player, item: Item, price: Int): ExchangeOffer {
        placed.add(player)
        AuditLog.event(player, "buy_offer", item, price)
        return ExchangeOffer(market.id(), item.id, item.amount, price, OfferState.PendingBuy)
    }

    override fun cancel(player: Player, slot: Int) {
        val offer = player.offers.getOrNull(slot) ?: return
        if (offer.state.open) {
            market.cancel(player.accountName, offer.id)
        } else if (offer.state.pending && !offer.isEmpty()) {
            aborted.add(offer.id)
        }
    }

    override fun active(offer: ExchangeOffer): Boolean = offer.id !in inactive

    override fun login(player: Player) {
        for (slot in 0 until 6) {
            if (!player.offers[slot].isEmpty()) {
                refresh(player, slot)
            }
        }
        if (player.offers.all { it.isEmpty() }) {
            return
        }
        submit(player)
        val open = player.offers.filter { !it.isEmpty() && it.state.open }.mapTo(mutableSetOf()) { it.id }
        market.active(player.accountName, open) { expired ->
            inactive.addAll(expired)
            for (slot in player.offers.indices) {
                if (player.offers[slot].id in expired) {
                    refresh(player, slot)
                }
            }
        }
        collect(player, login = true)
    }

    /**
     * Offers are filed after the player is saved without what they've offered, otherwise they'd still have it if the
     * world crashed. Those which weren't in time are still pending when they next log in.
     */
    private fun submit(player: Player) {
        for (offer in player.offers) {
            if (offer.isEmpty() || !offer.state.pending) {
                continue
            }
            val type = if (offer.sell) ExchangeRequest.Type.Sell else ExchangeRequest.Type.Buy
            market.submit(ExchangeRequest(type, offer.id, player.accountName, offer.item, offer.amount, offer.price)) {
                if (offer.state.pending) {
                    offer.open(player.accountName)
                    refresh(player, player.offers.indexOf(offer))
                }
                if (aborted.remove(offer.id)) {
                    market.cancel(player.accountName, offer.id)
                }
            }
        }
    }

    override fun filled(account: String) {
        collect(Players.firstOrNull { it.accountName.equals(account, ignoreCase = true) } ?: return, login = false)
    }

    private fun collect(player: Player, login: Boolean) {
        market.fills(player.accountName, player["exchange_fill", 0]) { fills ->
            if (Players.findByAccount(player.accountName) !== player || player["logged_out", false]) {
                return@fills
            }
            var collected = false
            for (fill in fills) {
                if (fill.number <= player["exchange_fill", 0]) {
                    continue
                }
                if (!apply(player, fill)) {
                    break
                }
                player["exchange_fill"] = fill.number
                collected = true
            }
            if (!collected) {
                return@fills
            }
            saveQueue.save(player)
            if (login) {
                player.message("You have items waiting in your Grand Exchange collection box!")
            }
        }
    }

    private fun apply(player: Player, fill: ExchangeFill): Boolean {
        val slot = player.offers.indexOfFirst { it.id == fill.offer }
        val offer = player.offers.getOrNull(slot) ?: return true
        if (fill.cancelled) {
            return refund(player, slot)
        }
        return fill(player, slot, fill.amount, fill.price, offer.price)
    }

    override fun run() {
        saving.removeIf { player ->
            val saved = !saveQueue.saving(player.accountName)
            if (saved) {
                submit(player)
            }
            saved
        }
        for (player in placed) {
            saveQueue.save(player)
            saving.add(player)
        }
        placed.clear()
        if (!leading) {
            return
        }
        try {
            match()
        } catch (e: Exception) {
            // Nothing from this tick can be kept as it might not be complete
            follow()
            market.resign()
            throw e
        }
    }

    private fun match() {
        limits.tick()
        val requests = market.poll()
        val changed = LinkedHashSet<Int>()
        for (request in requests) {
            if (request.type == ExchangeRequest.Type.Cancel) {
                val open = offers.find(request.offer)
                if (open != null) {
                    offers.remove(open.offer.id, open.item, open.price, open.sell)
                }
                // Also when it isn't open, as offers expire without being cancelled
                fills.add(ExchangeFill(request.offer, request.account, 0, 0, cancelled = true))
                continue
            }
            if (offers.find(request.offer) != null) {
                // Opened before the exchange was shared
                continue
            }
            changed.add(request.offer)
            val state = if (request.type == ExchangeRequest.Type.Sell) OfferState.PendingSell else OfferState.PendingBuy
            val offer = ExchangeOffer(request.offer, request.item, request.amount, request.price, state)
            offers.add(offer)
            matching = offer
            process(PendingOffer(request.account, offer))
            matching = null
            if (offer.state.cancelled) {
                offers.remove(offer)
            }
        }
        fills.mapTo(changed) { it.offer }
        if (GameLoop.tick > 0 && GameLoop.tick % 6000 == 0) { // 1 hour
            changed.addAll(offers.removeInactive(Settings["grandExchange.offers.activeDays", 0]))
            history.clean()
            history.calculatePrices()
            market.commitPrices(history.prices())
            save()
        }
        val open = changed.mapNotNull { offers.find(it) }
        val closed = changed - open.map { it.offer.id }.toSet()
        val changes = ExchangeChanges(requests, fills.toList(), open.map { it.copy(offer = it.offer.copy()) }, closed.toList(), limited.mapNotNull { (account, item) -> limits.get(account, item) })
        fills.clear()
        limited.clear()
        if (!changes.isEmpty()) {
            market.commit(changes)
        }
    }

    /**
     * Results are always passed on through the [market], even to players on this world, so they can't be lost or repeated
     */
    override fun claim(id: Int, account: String, item: String, traded: Int, price: Int, otherPrice: Int, sell: Boolean, queueOnFailure: Boolean): Boolean {
        val offer = matching
        if (offer != null && offer.id == id) {
            offer.completed += traded
            if (offer.completed == offer.amount) {
                offer.cancel()
            }
        }
        if (account.isNotEmpty()) {
            fills.add(ExchangeFill(id, account, traded, price))
            limited.add(account to item)
        }
        return true
    }

    override fun lead(limits: List<ExchangeLimit>) {
        follow()
        offers.replace(storage.offers(0))
        val expired = offers.removeInactive(Settings["grandExchange.offers.activeDays", 0])
        if (expired.isNotEmpty()) {
            market.commit(ExchangeChanges(emptyList(), emptyList(), emptyList(), expired, emptyList()))
        }
        history.history.clear()
        history.history.putAll(storage.priceHistory())
        for (limit in limits) {
            this.limits.record(limit.account, limit.item, limit.amount, limit.timestamp)
        }
        leading = true
    }

    override fun follow() {
        leading = false
        offers.clear()
        limits.clear()
        fills.clear()
        limited.clear()
        matching = null
    }

    override fun active(account: String) {
        if (leading) {
            offers.touch(account)
        }
    }

    override fun prices(prices: Map<String, Int>) {
        if (!leading) {
            history.set(prices)
        }
    }

    /**
     * Offers and claims are saved as they change
     */
    override fun save() {
        if (leading) {
            storage.savePriceHistory(history.history)
        }
    }
}
