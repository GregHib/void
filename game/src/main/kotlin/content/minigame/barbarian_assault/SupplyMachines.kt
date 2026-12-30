package content.minigame.barbarian_assault

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.chat.an
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.inventoryFull
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot

/**
 * The machines by the way in with what each role needs
 * https://web.archive.org/web/20111005162246/http://www.runescape.com/kbase/guid/manual/barbarian_assault
 */
class SupplyMachines : Script {
    init {
        // "If you take runes, you will receive up to 50 elemental and catalytic runes"
        objectOperate("Take-runes", "attacker_item_machine") { (target) ->
            take(this, target, "attacker") {
                topUp("elemental_rune") && topUp("catalytic_rune")
            }
        }

        // "If you take arrows, you will receive up to 50 bronze, iron, steel and mithril arrows"
        objectOperate("Take-arrows", "attacker_item_machine") { (target) ->
            take(this, target, "attacker") {
                ARROWS.all { topUp(it) }
            }
        }

        objectOperate("Stock-up", "defender_item_machine") { (target) ->
            take(this, target, "defender") { stockUp(BAIT) }
        }

        objectOperate("Stock-up", "healer_item_machine") { (target) ->
            take(this, target, "healer") {
                if (!hasVial()) {
                    inventory.add("healing_vial")
                }
                stockUp(POISON)
            }
        }

        for (food in BAIT) {
            objectOperate("Take-$food", "defender_item_machine") { (target) ->
                take(this, target, "defender") { inventory.add(food) }
            }
        }

        for (food in POISON) {
            objectOperate("Take-${food.removePrefix("poisoned_")}", "healer_item_machine") { (target) ->
                take(this, target, "healer") { inventory.add(food) }
            }
        }

        objectOperate("Take-vial", "healer_item_machine") { (target) ->
            // "Note that the healer can only have one vial at a time"
            if (hasVial()) {
                message("You already have a healing vial.") // TODO proper message
                return@objectOperate
            }
            take(this, target, "healer") { inventory.add("healing_vial") }
        }
    }

    private fun take(player: Player, machine: GameObject, role: String, add: Player.() -> Boolean) {
        val wave = player.penanceWave ?: return
        if (wave.role(player) != role) {
            // https://youtu.be/bMMjy8vOPEk?t=264, https://youtu.be/Pr32zasy2rE?t=408
            val name = role.replaceFirstChar { it.uppercase() }
            player.message("You need to be${role.an()} $name to ${if (role == "defender") "pick from this device" else "take from this dispenser"}.")
            return
        }
        if (!add(player)) {
            player.inventoryFull()
            return
        }
        player.anim("item_machine_use")
        player.sound("item_machine_use")
        machine.anim("item_machine_dispense")
    }

    private fun Player.topUp(item: String): Boolean {
        val worn = equipped(EquipSlot.Ammo)
        val held = inventory.count(item) + if (worn.id == item) worn.amount else 0
        return held >= STACK || inventory.add(item, STACK - held)
    }

    /**
     * Fills the inventory with as even a share of each food as there's space for
     */
    private fun Player.stockUp(foods: List<String>): Boolean {
        if (inventory.isFull()) {
            return false
        }
        while (!inventory.isFull()) {
            inventory.add(foods.minBy { inventory.count(it) })
        }
        return true
    }

    private fun Player.hasVial() = inventory.items.any { it.id.startsWith("healing_vial") }

    companion object {
        private const val STACK = 50
        private val BAIT = listOf("crackers", "tofu", "worms")
        private val POISON = listOf("poisoned_tofu", "poisoned_worms", "poisoned_meat")
        private val ARROWS: List<String>
            get() = listOf("controlled", "accurate", "aggressive", "defensive").map { Tables.item("barbarian_assault_calls.$it.arrow") }
    }
}
