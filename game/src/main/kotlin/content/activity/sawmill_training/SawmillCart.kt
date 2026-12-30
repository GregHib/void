package content.activity.sawmill_training

import content.entity.player.dialogue.type.intEntry
import content.entity.player.dialogue.type.statement
import content.entity.player.modal.Tab
import content.entity.player.modal.tab
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove

/**
 * Holds the cut planks for a job, any extra can be taken out and saved for the next one.
 * https://www.youtube.com/watch?v=tRyF-mmPLJc&t=361
 */
class SawmillCart : Script {

    init {
        objectOperate("Inspect", "sawmill_cart") {
            if (!get("sawmill_job", false)) {
                // Line from another server, not found in a recording
                statement("You should get a job from the job board first.")
                return@objectOperate
            }
            open("sawmill_cart")
        }

        itemOnObjectOperate("*_plank", "sawmill_cart") { (_, item) ->
            deposit(item.id, Int.MAX_VALUE)
        }

        interfaceOpened("sawmill_cart") {
            tab(Tab.Inventory)
            open("sawmill_cart_side")
            interfaceOptions.send("sawmill_cart_side", "inventory")
            interfaceOptions.unlockAll("sawmill_cart_side", "inventory", 0 until 28)
            for (plank in Tables.get("sawmill_planks").rows()) {
                refresh(plank)
            }
        }

        interfaceOption("Close", "sawmill_cart:close") {
            close("sawmill_cart")
        }

        interfaceClosed("sawmill_cart") {
            close("sawmill_cart_side")
            open("inventory")
        }

        for (plank in Tables.get("sawmill_planks").rows()) {
            interfaceOption("*", "sawmill_cart:${plank.string("type")}") {
                val amount = when (it.option) {
                    "Withdraw 1" -> 1
                    "Withdraw 5" -> 5
                    "Withdraw 10" -> 10
                    "Withdraw X" -> intEntry("Enter amount:")
                    else -> return@interfaceOption
                }
                withdraw(plank, amount)
            }
        }

        interfaceOption(id = "sawmill_cart_side:inventory") { (item, _, option) ->
            val amount = when (option) {
                "Deposit-1" -> 1
                "Deposit-5" -> 5
                "Deposit-10" -> 10
                "Deposit-X" -> intEntry("Enter amount:")
                "Deposit-All" -> Int.MAX_VALUE
                else -> return@interfaceOption
            }
            deposit(item.id, amount)
        }
    }

    private fun Player.withdraw(plank: RowDefinition, requested: Int) {
        val count = count(this, plank)
        val wanted = requested.coerceIn(0, count)
        val amount = wanted.coerceAtMost(inventory.spaces)
        if (amount < wanted) {
            message("You can't carry that many.")
        }
        if (amount > 0 && inventory.add(plank.rowId, amount)) {
            set("sawmill_cart_${plank.string("type")}", count - amount)
            refresh(plank)
        }
    }

    private fun Player.deposit(id: String, requested: Int) {
        val plank = Rows.getOrNull("sawmill_planks.$id")
        if (plank == null) {
            message("Only finished planks go in the cart.") // TODO proper message
            return
        }
        val wanted = requested.coerceIn(0, inventory.count(id))
        val amount = wanted.coerceAtMost(space(this, plank))
        if (amount < wanted) {
            message("There isn't room in the cart for any more of those.") // TODO proper message
        }
        if (amount > 0 && inventory.remove(id, amount)) {
            inc("sawmill_cart_${plank.string("type")}", amount)
            refresh(plank)
        }
    }

    private fun Player.refresh(plank: RowDefinition) {
        val count = count(this, plank)
        val target = target(this, plank)
        val colour = when {
            count < target -> "red"
            count > target -> "green"
            else -> "yellow"
        }
        interfaces.sendText("sawmill_cart", "${plank.string("type")}_amount", "<$colour>x $count")
    }

    companion object {
        fun count(player: Player, plank: RowDefinition): Int = player["sawmill_cart_${plank.string("type")}", 0]

        fun target(player: Player, plank: RowDefinition): Int = SawmillJobBoard.planks(player["sawmill_target_${plank.string("type")}", 0])

        fun space(player: Player, plank: RowDefinition): Int = plank.int("limit") - count(player, plank)

        /**
         * Puts one [id] in the cart if there's room for it.
         */
        fun add(player: Player, id: String): Boolean {
            val plank = Rows.get("sawmill_planks.$id")
            if (space(player, plank) <= 0) {
                return false
            }
            player.inc("sawmill_cart_${plank.string("type")}")
            return true
        }
    }
}
