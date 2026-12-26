package content.minigame.fist_of_guthix

import content.entity.player.bank.ownsItem
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.ChatType
import world.gregs.voidps.engine.entity.character.player.chat.inventoryFull
import world.gregs.voidps.engine.event.AuditLog
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove
import world.gregs.voidps.engine.inv.transact.operation.SetCharge.setCharge

/**
 * Reggie's shop. Its buttons are named after the item they sell
 */
class FogRewards : Script {

    init {
        interfaceOption(id = "fist_of_guthix_rewards:*") {
            val row = Rows.getOrNull("fist_of_guthix_rewards.${it.component}") ?: return@interfaceOption
            val definition = ItemDefinitions.get(row.rowId)
            when (it.option.trim()) {
                "Value" -> message("${definition.name.removeSuffix(" 100")} costs ${row.int("cost")} tokens.") // TODO proper message
                "Buy 1" -> buy(row, 1)
                "Buy 5" -> buy(row, 5)
                "Buy 10" -> buy(row, 10)
                "Information" -> message(definition["examine", ""], ChatType.ItemExamine)
            }
        }
    }

    private fun Player.buy(row: RowDefinition, amount: Int) {
        val item = row.rowId
        // Only one pair of the gloves which can't be recharged can be owned at a time
        if (row.intOrNull("recharge") == null && ownsItem(item)) {
            message("You already have a pair of those gloves.") // TODO proper message
            return
        }
        val cost = row.int("cost") * amount
        val charges: Int? = ItemDefinitions.get(item).getOrNull("charges")
        inventory.transaction {
            remove("fist_of_guthix_token", cost)
            repeat(amount) {
                val index = add(item)
                if (charges != null && !failed) {
                    setCharge(index, charges)
                }
            }
        }
        when (inventory.transaction.error) {
            is TransactionError.Deficient -> message("You don't have enough tokens to buy that.") // TODO proper message
            is TransactionError.Full -> inventoryFull()
            TransactionError.None -> AuditLog.event(this, "fist_of_guthix_reward", item, amount, cost)
            else -> {}
        }
    }
}
