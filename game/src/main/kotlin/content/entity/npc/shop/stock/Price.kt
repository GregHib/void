package content.entity.npc.shop.stock

import org.koin.mp.KoinPlatformTools
import world.gregs.voidps.engine.data.definition.EnumDefinitions
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.entity.character.player.Player
import kotlin.math.max

object Price {
    private fun getRealItem(item: String): Int {
        val def = ItemDefinitions.get(item)
        if (def.noted) {
            return def.noteId
        }
        return def.id
    }

    /**
     * The price of one [item] with [stock] left in the shop, rising by up to 30% as it sells out.
     * The client works out the price it shows in the shop with the same formula, in client script 2720.
     */
    fun getPrice(player: Player, item: String, index: Int, stock: Int): Int {
        val itemId = getRealItem(item)
        var price = EnumDefinitions.get("price_runes").int(itemId)
        if (player["shop_currency", "coins"] == "tokkul" && price != -1 && price > 0) {
            return price
        }
        price = EnumDefinitions.get("price_garden").int(itemId)
        if (price != -1 && price > 0) {
            return price
        }
        val def = ItemDefinitions.get(itemId)
        if (def.contains("skill_cape") || def.contains("skill_cape_t")) {
            return 99000
        }
        val fullStock = player["amount_$index", 0]
        val percent = if (stock >= fullStock) 100 else 130 - 30 * stock / fullStock
        price = def.cost * percent / 100
        if (player["shop_currency", "coins"] == "tokkul") {
            price = 3 * price / 2
        }
        return max(price, 1)
    }

    /**
     * The most one [item] can cost, no matter how much of it is left
     */
    fun of(item: String, currency: String = "coins"): Int {
        val itemId = getRealItem(item)
        val koin = KoinPlatformTools.defaultContext().getOrNull()
        if (koin != null) {
            var price = EnumDefinitions.get("price_runes").int(itemId)
            if (currency == "tokkul" && price != -1 && price > 0) {
                return price
            }
            price = EnumDefinitions.get("price_garden").int(itemId)
            if (price != -1 && price > 0) {
                return price
            }
        }
        val def = ItemDefinitions.get(itemId)
        if (def.contains("skill_cape") || def.contains("skill_cape_t")) {
            return 99000
        }
        val price = def.cost * 130 / 100
        return max(price, 1)
    }
}
