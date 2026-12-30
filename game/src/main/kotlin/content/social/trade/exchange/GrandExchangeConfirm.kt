package content.social.trade.exchange

import com.github.michaelbull.logging.InlineLogger
import content.entity.player.bank.bank
import content.entity.player.bank.noted
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.exchange.ExchangeOffer
import world.gregs.voidps.engine.entity.World
import world.gregs.voidps.engine.entity.character.player.chat.notEnough
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.inv.clear
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.inv.transact.operation.RemoveItemLimit.removeToLimit

class GrandExchangeConfirm(val exchange: GrandExchange) : Script {

    val logger = InlineLogger()

    init {
        interfaceOption("Confirm Offer", "grand_exchange:confirm") {
            if (get("grand_exchange_item_id", -1) == -1) {
                // https://youtu.be/wAtBnxSxgiA?si=jsurs070eip_6INS&t=191
                message("You must choose an item first.")
                return@interfaceOption
            }
            val slot: Int? = get("grand_exchange_box")
            val itemId: String? = get("grand_exchange_item")
            val amount: Int? = get("grand_exchange_quantity")
            val price: Int? = get("grand_exchange_price")
            if (slot == null || itemId == null || amount == null || price == null) {
                logger.warn { "Incomplete GE offer $name slot=$slot item=$itemId amount=$amount price=$price" }
                message("Your offer is incomplete, please try again.")
                return@interfaceOption
            }
            val existing = offers.getOrNull(slot)
            if (existing == null || (slot > 1 && !World.members)) {
                logger.warn { "Invalid GE offer slot $name slot=$slot" }
                return@interfaceOption
            }
            if (!existing.isEmpty()) {
                // Confirming over an occupied slot would overwrite the offer and clear its collection box
                logger.warn { "GE offer slot already in use $name slot=$slot existing=$existing" }
                message("That Grand Exchange slot is already in use.")
                return@interfaceOption
            }
            if (amount < 1 || price < 0) {
                message("You must enter a valid quantity and price.")
                return@interfaceOption
            }
            if (price.toLong() * amount > Int.MAX_VALUE) {
                message("The total value of your offer cannot exceed 2147m coins.")
                return@interfaceOption
            }
            if (!exchange.ready()) {
                // TODO proper message
                message("The Grand Exchange is unavailable at the moment. Please try again in a minute.")
                return@interfaceOption
            }
            when (get("grand_exchange_page", "offers")) {
                "buy" -> {
                    val total = price * amount
                    var fromBank = false
                    inventory.transaction {
                        var removed = removeToLimit("coins", total)
                        if (removed < total && Settings["grandExchange.useBankCoins", false]) {
                            val txn = link(bank)
                            val bankRemoved = txn.removeToLimit("coins", total - removed)
                            removed += bankRemoved
                            fromBank = bankRemoved > 0
                        }
                        if (removed < total) {
                            error = TransactionError.Deficient(total - removed)
                        }
                    }
                    when (inventory.transaction.error) {
                        TransactionError.None -> {
                            offers[slot] = exchange.buy(this, Item(itemId, amount), price)
                            if (fromBank) {
                                message("Payment has been taken from your bank.")
                            }
                        }
                        is TransactionError.Deficient -> {
                            notEnough("coins")
                            return@interfaceOption
                        }
                        else -> return@interfaceOption
                    }
                }
                "sell" -> {
                    var removed = 0
                    inventory.transaction {
                        removed += removeToLimit(itemId, amount)
                        if (removed < amount) {
                            val noted = Item(itemId, amount).noted?.id ?: itemId
                            removed += removeToLimit(noted, amount - removed)
                        }

                        if (removed < amount) {
                            error = TransactionError.Deficient(amount - removed)
                        }
                    }
                    when (inventory.transaction.error) {
                        TransactionError.None -> offers[slot] = exchange.sell(this, Item(itemId, amount), price)
                        else -> {
                            logger.warn { "Error removing GE items $name ${inventory.transaction.error} $slot $itemId $amount $price" }
                            return@interfaceOption
                        }
                    }
                }
                else -> return@interfaceOption
            }

            inventories.inventory("collection_box_$slot").clear()
            exchange.refresh(this, slot)
            GrandExchange.clearSelection(this)
        }

        interfaceOption("Back", "grand_exchange:back") {
            val box: Int = get("grand_exchange_box", -1)
            val collectionBox = inventories.inventory("collection_box_$box")
            if (collectionBox.isEmpty()) {
                val offer = offers.getOrNull(box)
                if (offer != null && offer.state.cancelled) {
                    offers[box] = ExchangeOffer()
                    exchange.offers.remove(offer)
                    exchange.refresh(this, box)
                }
            }
            GrandExchange.clearSelection(this)
        }
    }
}
