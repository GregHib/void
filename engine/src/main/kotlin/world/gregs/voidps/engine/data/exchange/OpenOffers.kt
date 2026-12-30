package world.gregs.voidps.engine.data.exchange

import world.gregs.voidps.engine.timer.epochMilliseconds
import java.util.*
import java.util.concurrent.TimeUnit
import kotlin.math.absoluteValue

/**
 * @param sellByItem list of all [OfferState.OpenSell] [OpenOffer]'s grouped by id and price
 * @param buyByItem list of all [OfferState.OpenBuy] [OpenOffer]'s grouped by id and price
 * @param activity list of all Grand Exchange [OpenOffer]'s
 * @param counter accumulating id
 */
class OpenOffers(
    val sellByItem: MutableMap<String, TreeMap<Int, MutableList<OpenOffer>>> = mutableMapOf(),
    val buyByItem: MutableMap<String, TreeMap<Int, MutableList<OpenOffer>>> = mutableMapOf(),
    private val activity: SortedSet<Activity> = TreeSet(compareBy<Activity> { it.lastActive }.thenBy { it.id }),
    var counter: Int = 0,
) {

    data class Activity(val item: String, val price: Int, val id: Int, var lastActive: Long = epochMilliseconds())

    fun id(): Int = ++counter

    val size: Int
        get() = activity.size

    /**
     * @return ids of the offers removed
     */
    fun removeInactive(days: Int): List<Int> {
        if (days <= 0) {
            return emptyList()
        }
        val removed = mutableListOf<Int>()
        val now = epochMilliseconds()
        val it = activity.iterator()
        while (it.hasNext()) {
            val activity = it.next()
            val age = now - activity.lastActive
            if (TimeUnit.MILLISECONDS.toDays(age) <= days) {
                break
            }
            it.remove()
            remove(activity.id, activity.item, activity.price.absoluteValue, activity.price < 0)
            removed.add(activity.id)
        }
        return removed
    }

    fun active(offer: ExchangeOffer): Boolean {
        val map = if (offer.sell) selling(offer.item) else buying(offer.item)
        return map[offer.price]?.any { it.id == offer.id } ?: false
    }

    fun add(offer: ExchangeOffer) {
        add(offer.id, offer.item, offer.price, offer.state.sell)
    }

    fun add(id: Int, item: String, price: Int, sell: Boolean, lastActive: Long = epochMilliseconds()) {
        activity.add(Activity(item, if (sell) -price else price, id, lastActive))
    }

    fun buy(account: String, offer: ExchangeOffer): OpenOffer {
        val open = offer.open(account)
        buyByItem.getOrPut(offer.item) { TreeMap() }.getOrPut(offer.price) { mutableListOf() }.add(open)
        return open
    }

    fun sell(account: String, offer: ExchangeOffer): OpenOffer {
        val open = offer.open(account)
        if (offer.item.isBlank()) {
            return open
        }
        sellByItem.getOrPut(offer.item) { TreeMap() }.getOrPut(offer.price) { mutableListOf() }.add(open)
        return open
    }

    fun update(account: String, offer: ExchangeOffer, now: Long) {
        val byItem = if (offer.sell) sellByItem else buyByItem
        val open = byItem[offer.item]?.get(offer.price)?.firstOrNull { it.id == offer.id }
        if (open != null) {
            open.lastActive = now
            touch(offer.id, now)
            return
        }
        if (!offer.state.pending) {
            return
        }
        // If server shutdown same tick as pending, add the open offer
        if (offer.state.sell) {
            sell(account, offer)
        } else {
            buy(account, offer)
        }
    }

    /**
     * Refresh [Activity.lastActive] so active players' offers aren't removed by [removeInactive].
     * The set is ordered by lastActive so the entry has to be re-inserted.
     */
    private fun touch(id: Int, now: Long) {
        val existing = activity.firstOrNull { it.id == id } ?: return
        activity.remove(existing)
        activity.add(existing.copy(lastActive = now))
    }

    /**
     * Keeps every offer of [account] active
     */
    fun touch(account: String, now: Long = epochMilliseconds()) {
        for (byPrice in sellByItem.values + buyByItem.values) {
            for (offer in byPrice.values.flatten()) {
                if (offer.account.equals(account, ignoreCase = true)) {
                    offer.lastActive = now
                    touch(offer.id, now)
                }
            }
        }
    }

    fun find(id: Int): ExchangeChanges.Open? {
        val activity = activity.firstOrNull { it.id == id } ?: return null
        val sell = activity.price < 0 || activity.price == 0 && selling(activity.item)[0]?.any { it.id == id } == true
        val price = activity.price.absoluteValue
        val offer = (if (sell) selling(activity.item) else buying(activity.item))[price]?.firstOrNull { it.id == id } ?: return null
        return ExchangeChanges.Open(offer, activity.item, price, sell)
    }

    /**
     * Replaces every offer with those of [other]
     */
    fun replace(other: OpenOffers) {
        clear()
        counter = other.counter
        activity.addAll(other.activity)
        sellByItem.putAll(other.sellByItem)
        buyByItem.putAll(other.buyByItem)
    }

    fun selling(item: String): TreeMap<Int, MutableList<OpenOffer>> = sellByItem[item] ?: TreeMap()

    fun buying(item: String): TreeMap<Int, MutableList<OpenOffer>> = buyByItem[item] ?: TreeMap()

    fun remove(offer: ExchangeOffer) {
        remove(offer.id, offer.item, offer.price, offer.state.sell)
    }

    fun remove(id: Int, item: String, price: Int, sell: Boolean) {
        activity.removeIf { it.id == id }
        remove(sell, id, item, price)
    }

    private fun remove(sell: Boolean, id: Int, item: String, price: Int) {
        val offers = if (sell) sellByItem else buyByItem
        val map = offers[item] ?: return
        val list = map[price] ?: return
        list.removeIf { it.id == id }
        if (list.isEmpty()) {
            map.remove(price)
        }
        if (map.isEmpty()) {
            offers.remove(item)
        }
    }

    fun clear() {
        counter = 0
        activity.clear()
        buyByItem.clear()
        sellByItem.clear()
    }
}
