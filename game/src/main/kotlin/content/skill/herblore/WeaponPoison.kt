package content.skill.herblore

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove
import world.gregs.voidps.engine.inv.transact.operation.ReplaceItem.replace
import world.gregs.voidps.engine.inv.transact.operation.TransactionOperation

class WeaponPoison : Script {

    private val poisons = mapOf(
        "weapon_poison" to "_p",
        "weapon_poison+" to "_p+",
        "weapon_poison++" to "_p++",
        "weak_weapon_poison" to "_p",
        "weapon_poison_dungeoneering" to "_p+",
        "strong_weapon_poison" to "_p++",
        "karambwan_paste_poison" to "_kp",
    )

    init {
        val ids = ItemDefinitions.definitions.map { it.stringId }
        for ((poison, suffix) in poisons) {
            val weapons = ids.filter { it.endsWith(suffix) }.map { it.removeSuffix(suffix) }.filter { ItemDefinitions.contains(it) }
            itemOnItem(poison, weapons.joinToString(",")) { fromItem, toItem, fromSlot, toSlot ->
                apply(this, fromItem, toItem, fromSlot, toSlot, suffix)
            }
        }
        for (suffix in poisons.values.distinct()) {
            val poisoned = ids.filter { it.endsWith(suffix) && ItemDefinitions.contains(it.removeSuffix(suffix)) }
            itemOnItem("cleaning_cloth", poisoned.joinToString(",")) { _, toItem, _, toSlot ->
                val clean = toItem.id.removeSuffix(suffix)
                if (inventory.transaction { convert(toSlot, toItem, clean, toItem.amount) }) {
                    message("You clean the poison off the ${ItemDefinitions.get(clean).name.lowercase()}.")
                }
            }
        }
    }

    private fun apply(player: Player, poison: Item, weapon: Item, poisonSlot: Int, weaponSlot: Int, suffix: String) {
        // One dose covers a single melee weapon or up to five projectiles
        val amount = weapon.amount.coerceAtMost(5)
        val empty: String = poison.def["empty", ""]
        val success = player.inventory.transaction {
            convert(weaponSlot, weapon, "${weapon.id}$suffix", amount)
            if (empty.isEmpty()) {
                remove(poisonSlot, poison.id)
            } else {
                replace(poisonSlot, poison.id, empty)
            }
        }
        if (success) {
            player.message("You dip the tip of the ${weapon.def.name.lowercase()} in the poison.")
        } else {
            player.message("Not enough space in your inventory.")
        }
    }

    // Stacks are removed and re-added so they join a stack of the same item already held
    private fun TransactionOperation.convert(slot: Int, item: Item, to: String, amount: Int) {
        if (item.def.stackable == 1) {
            remove(slot, item.id, amount)
            add(to, amount)
        } else {
            replace(slot, item.id, to)
        }
    }
}
