package content.skill.cooking

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove
import world.gregs.voidps.engine.inv.transact.operation.ReplaceItem.replace

/**
 * Pours a mixed cocktail out of its shaker and adds the finishing touches.
 */
class CocktailGarnish : Script {

    init {
        itemOption("Pour", "mixed_*") { (item, slot) ->
            pour(item, slot)
        }

        itemOption("Add-ingreds", "mixed_*") { (item, slot) ->
            garnish(item, slot, pour = false)
        }

        itemOnItem("cocktail_glass", "mixed_blast,mixed_punch,mixed_blizzard,mixed_sgg,mixed_blurberry_special,mixed_dragon_shaker,mixed_saturday_shaker") { fromItem, toItem, fromSlot, toSlot ->
            if (toItem.id == "cocktail_glass") {
                pour(fromItem, fromSlot)
            } else {
                pour(toItem, toSlot)
            }
        }
    }

    private fun Player.pour(item: Item, slot: Int) {
        if (!inventory.contains("cocktail_glass")) {
            message("You need a cocktail glass to pour the drink into.") // TODO proper message
            return
        }
        garnish(item, slot, pour = true)
    }

    private fun Player.garnish(item: Item, slot: Int, pour: Boolean) {
        val row = Rows.getOrNull("gnome_cocktail_garnishes.${item.id}") ?: return
        val garnishes = row.itemList("garnishes")
        val missing = garnishes.filter { !inventory.contains(it) }
        if (missing.isNotEmpty()) {
            val names = missing.map { ItemDefinitions.get(it).name.lowercase() }
            message("You need ${names.joinToString(" and ")} to finish this cocktail.") // TODO proper message
            return
        }
        val product = row.item("product")
        val made = inventory.transaction {
            for (garnish in garnishes) {
                remove(garnish)
            }
            if (pour) {
                replace(slot, item.id, "cocktail_shaker")
                replace("cocktail_glass", product)
            } else {
                replace(slot, item.id, product)
            }
        }
        if (!made) {
            return
        }
        val xp = row.int("xp")
        if (xp > 0) {
            exp(Skill.Cooking, xp / 10.0)
        }
        val finishing = if (garnishes.isEmpty()) "" else " and add the finishing touches"
        message(if (pour) "You pour the cocktail into the glass$finishing." else "You add the finishing touches to the cocktail.") // TODO proper message
    }
}
