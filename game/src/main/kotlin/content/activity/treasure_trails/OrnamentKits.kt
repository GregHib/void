package content.activity.treasure_trails

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.chat.inventoryFull
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove
import world.gregs.voidps.engine.inv.transact.operation.ReplaceItem.replace

/**
 * Decorations which can be fitted to armour and taken off again.
 * https://runescape.wiki/w/Ornament_kit
 */
class OrnamentKits : Script {

    init {
        for (row in Tables.get("ornament_kits").rows()) {
            val decorated = row.rowId
            val item = row.item("item")
            val kit = row.item("kit")
            itemOnItem(kit, item) { _, _ ->
                inventory.transaction {
                    remove(kit)
                    replace(item, decorated)
                }
            }

            itemOption("Split", decorated) { (_, slot) ->
                inventory.transaction {
                    replace(slot, decorated, item)
                    add(kit)
                }
                if (inventory.transaction.error is TransactionError.Full) {
                    inventoryFull()
                }
            }
        }
    }
}
