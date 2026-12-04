package content.minigame.castle_wars

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.EnumDefinitions
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.ChatType
import world.gregs.voidps.engine.event.AuditLog
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove

class Lanthus : Script {

    private val tabs = listOf("armour", "consumables", "misc")

    init {
        npcOperate("Trade-with", "lanthus") {
            open("castle_wars_shop")
        }

        interfaceOpened("castle_wars_shop") {
            open("castle_wars_shopside")
        }

        interfaceRefresh("castle_wars_shopside") {
            interfaceOptions.send("castle_wars_shopside", "inventory")
            interfaceOptions.unlockAll("castle_wars_shopside", "inventory", 0 until 28)
        }

        interfaceClosed("castle_wars_shop") {
            close("castle_wars_shopside")
        }

        interfaceOption(id = "castle_wars_shop:*_tab") {
            val selected = it.component.removeSuffix("_tab")
            for (tab in tabs) {
                interfaces.sendVisibility("castle_wars_shop", tab, tab == selected)
            }
        }

        interfaceOption("Buy", "castle_wars_shop:*") {
            val reward = Tables.get("castle_wars_rewards").rows().firstOrNull { row -> row.rowId == it.component } ?: return@interfaceOption
            buy(reward)
        }

        interfaceOption("Examine", "castle_wars_shop:*") {
            val reward = Tables.get("castle_wars_rewards").rows().firstOrNull { row -> row.rowId == it.component } ?: return@interfaceOption
            for (item in reward.itemList("items")) {
                message(ItemDefinitions.get(item).getOrNull("examine") ?: continue, ChatType.ItemExamine)
            }
        }
    }

    private fun Player.buy(reward: RowDefinition) {
        val items = reward.itemList("items")
        val cape = items.first().removePrefix("castle_wars_").removeSuffix("_cape")
        if (items.first().startsWith("castle_wars_") && items.first().endsWith("_cape") && !get("castle_wars_${cape}_cape_unlocked", false)) {
            message("You haven't unlocked this cape yet.")
            return
        }
        val cost = EnumDefinitions.int("castle_wars_ticket_prices", items.first())
        // Ammo is sold as a refill up to a maximum amount rather than a fixed quantity
        val topUp = reward.int("top_up")
        val amount = if (topUp > 0) topUp - inventory.count(items.single()) else 1
        if (amount <= 0) {
            message("You can't carry any more of those.")
            return
        }
        if (cost > 0 && inventory.count("castle_wars_ticket_gold") < cost) {
            // https://youtu.be/y5CsLeDx4MU?t=2844
            message("You don't have enough tickets to buy this item.")
            return
        }
        inventory.transaction {
            if (cost > 0) {
                remove("castle_wars_ticket_gold", cost)
            }
            for (item in items) {
                add(item, amount)
            }
        }
        when (inventory.transaction.error) {
            TransactionError.None -> {
                // TODO https://youtu.be/y5CsLeDx4MU?t=2870 item("cape", "You bought a Castle Wars kills cape.")
                // TODO https://youtu.be/BpU1PHc7fDU?t=15 item("cape", "You bought Castle Wars professional cape.")
                message(EnumDefinitions.string("castle_wars_purchase_messages", items.first()))
                AuditLog.event(this, "castle_wars_reward", reward.rowId, cost)
            }
            is TransactionError.Full -> message("You don't have enough inventory space.")
            else -> return
        }
    }
}
