package content.social.trade.lend

import com.github.michaelbull.logging.InlineLogger
import content.social.trade.lend.Loan.getExpiry
import content.social.trade.lend.Loan.getSecondsRemaining
import content.social.trade.lend.Loan.returnLoan
import content.social.trade.loanReturnedItems
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.chat.inventoryFull
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.sendInventory
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.inv.transact.operation.MoveItem.moveAll

class ItemReturning : Script {

    val logger = InlineLogger()

    init {
        interfaceOpened("returned_items") {
            sendInventory(loanReturnedItems)
        }

        interfaceOption("Reclaim", "returned_items:item") {
            if (getSecondsRemaining(this, "lend_timeout") > 0) {
                message("Your item will be returned to you ${getExpiry(this, "lend_timeout")}.") // TODO real message
                return@interfaceOption
            }
            if (contains("lend_timeout")) {
                softTimers.stop("loan_message")
            }
            if (!contains("lent_item_id")) {
                returnItem(this)
                return@interfaceOption
            }
            if (!contains("lent_to")) {
                logger.warn { "Invalid item lending state; can't force claim an item when target has already logged out." }
                return@interfaceOption
            }

            message("Demanding return of item.")
            val name: String? = get("lent_to")
            val borrower = if (name == null) null else Players.findByAccount(name)?.takeIf { it["borrowed_from", ""] == accountName }
            if (borrower == null) {
                message("There was an issue returning your item.")
                logger.warn { "Unable to find lent item borrower '$name'." }
                return@interfaceOption
            }

            softTimers.clear("loan_message")
            clear("lent_item_id")
            clear("lent_item_amount")
            returnLoan(borrower)
            returnItem(this)
            message("Your item has been returned.")
        }
    }

    fun returnItem(player: Player) {
        player.loanReturnedItems.transaction {
            moveAll(player.inventory)
        }
        when (player.loanReturnedItems.transaction.error) {
            TransactionError.Invalid -> logger.info { "Return item issue: $player" }
            is TransactionError.Full -> player.inventoryFull()
            else -> player.clear("lent_to")
        }
    }
}
