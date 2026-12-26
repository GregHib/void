package content.entity.player.bank

import com.github.michaelbull.logging.InlineLogger
import content.entity.player.dialogue.type.intEntry
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.menu
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.inventoryFull
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.inv.transact.operation.MoveItem.move
import world.gregs.voidps.engine.inv.transact.operation.MoveItemLimit.moveToLimit
import world.gregs.voidps.engine.inv.transact.operation.ShiftItem.shiftToFreeIndex

class BankWithdraw : Script {

    val logger = InlineLogger()

    init {
        interfaceOption(id = "bank:inventory") { (item, itemSlot, option) ->
            val amount = when (option) {
                "Withdraw-1" -> 1
                "Withdraw-5" -> 5
                "Withdraw-10" -> 10
                "Withdraw-*" -> get("last_bank_amount", 0)
                "Withdraw-All" -> bank.count(item.id)
                "Withdraw-All but one" -> bank.count(item.id) - 1
                "Withdraw-X" -> intEntry("Enter amount:").also {
                    set("last_bank_amount", it)
                }
                else -> return@interfaceOption
            }
            withdraw(this, item, itemSlot, amount)
        }

        interfaceOption("Toggle item/note withdrawl", "bank:note_mode") {
            toggle("bank_notes")
        }
    }

    fun withdraw(player: Player, item: Item, index: Int, amount: Int) {
        if (player.menu != "bank" || amount < 1) {
            return
        }

        val note = player["bank_notes", false]
        val noted = if (note) item.noted ?: item else item
        val charged = ItemDefinitions.chargeable(item.def)
        if (note && (charged || noted.id == item.id)) {
            player.message("This item cannot be withdrawn as a note.")
        }
        if (charged) {
            withdrawCharged(player, item, index, amount)
            return
        }
        var removed = false
        var moved = 0
        player.bank.transaction {
            val inv = player.inventory
            moved = moveToLimit(item.id, amount, inv, noted.id)
            if (moved <= 0) {
                error = TransactionError.Full()
                return@transaction
            }
            if (inventory[index].isEmpty()) {
                shiftToFreeIndex(index)
                removed = true
            }
        }
        when (player.bank.transaction.error) {
            TransactionError.None -> {
                if (moved < amount && !removed) {
                    player.inventoryFull("to withdraw that many")
                }
                if (removed) {
                    Bank.decreaseTab(player, Bank.getTab(player, index))
                }
            }
            is TransactionError.Full -> player.inventoryFull()
            TransactionError.Invalid -> logger.info { "Bank withdraw issue: $player $item $amount" }
            else -> {}
        }
    }

    /**
     * Items holding charges are one to a slot and moved whole to keep them, the slot clicked first and then any others of the same item
     */
    private fun withdrawCharged(player: Player, item: Item, index: Int, amount: Int) {
        val bank = player.bank
        repeat(minOf(amount, bank.count(item.id))) {
            val slot = if (it == 0) index else bank.indexOf(item.id)
            bank.transaction {
                move(slot, player.inventory)
                shiftToFreeIndex(slot)
            }
            if (bank.transaction.error != TransactionError.None) {
                player.inventoryFull(if (it == 0) "" else "to withdraw that many")
                return
            }
            Bank.decreaseTab(player, Bank.getTab(player, slot))
        }
    }
}
