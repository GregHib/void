package content.skill.herblore

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove
import world.gregs.voidps.engine.inv.transact.operation.ReplaceItem.replace

class CleaningCloth : Script {

    init {
        itemOnItem("cleaning_cloth", "*") { _, toItem, _, toSlot ->
            val suffix = listOf("_p", "_p+", "_p++", "_kp").firstOrNull { toItem.id.endsWith(it) } ?: return@itemOnItem
            val clean = toItem.id.removeSuffix(suffix)
            if (!ItemDefinitions.contains(clean)) {
                return@itemOnItem
            }
            val success = inventory.transaction {
                // A whole stack is cleaned at once, and joins a stack of the same item already held
                if (toItem.def.stackable == 1) {
                    remove(toSlot, toItem.id, toItem.amount)
                    add(clean, toItem.amount)
                } else {
                    replace(toSlot, toItem.id, clean)
                }
            }
            if (success) {
                message("You clean the poison off the ${ItemDefinitions.get(clean).name.lowercase()}.")
            }
        }
    }
}
