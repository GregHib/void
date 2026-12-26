package content.area.misthalin.lumbridge.castle

import content.entity.player.dialogue.type.choice
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.chat.plural
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.inventoryFull
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove
import world.gregs.voidps.type.random

/**
 * Food which the Lumbridge cook gives away every day
 * Source: "Hamper" page of the RuneScape Wiki, January 2011
 */
class Hamper : Script {

    init {
        itemOption("Check", "hamper") {
            val held = contents()
            if (held.isEmpty()) {
                inventory.remove("hamper")
                message("You discard the empty hamper.")
                return@itemOption
            }
            message("The hamper contains ${held.joinToString { "${amount(it)} ${name(it).plural(amount(it))}" }}.") // TODO proper message
        }

        itemOption("Open", "hamper") {
            val held = contents()
            when (held.size) {
                0 -> message("The hamper is empty.") // TODO proper message
                1 -> take(held.first())
                else -> choice {
                    for (food in held) {
                        option(name(food).replaceFirstChar { it.uppercase() }) {
                            take(food)
                        }
                    }
                }
            }
        }

        itemOption("Empty", "hamper") {
            val emptied = inventory.transaction {
                remove("hamper")
                for (food in contents()) {
                    add(food, amount(food))
                }
            }
            if (!emptied) {
                inventoryFull()
                return@itemOption
            }
            for (food in FOOD) {
                clear("hamper_$food")
            }
        }

        itemOnItem("*", "hamper") { _, _ ->
            message("You can't put that in the container.")
        }
    }

    private fun Player.take(food: String) {
        if (!inventory.add(food)) {
            inventoryFull()
            return
        }
        dec("hamper_$food")
        if (food == "plain_pizza" && contents().isEmpty()) {
            inventory.remove("hamper")
        }
    }

    private fun Player.contents() = FOOD.filter { amount(it) > 0 }

    private fun Player.amount(food: String) = get("hamper_$food", 0)

    private fun name(food: String) = food.replace("_", " ")

    companion object {
        private val FOOD = listOf("plain_pizza", "lobster", "tuna", "swordfish")

        /**
         * Four to eight pieces of food, with no more than six of a kind
         */
        fun fill(player: Player) {
            if (!player.inventory.add("hamper")) {
                return
            }
            for (food in FOOD) {
                player.clear("hamper_$food")
            }
            repeat(random.nextInt(4, 9)) {
                val food = FOOD.filter { player["hamper_$it", 0] < 6 }.random(random)
                player.inc("hamper_$food")
            }
        }
    }
}
