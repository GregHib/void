package content.skill.cooking

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.closeMenu
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove
import world.gregs.voidps.engine.inv.transact.operation.ReplaceItem.replace

/**
 * https://runescape.wiki/w/Gnome_cooking?oldid=3662366
 */
class CocktailShaker : Script {

    init {
        itemOption("Mix-cocktail", "cocktail_shaker") {
            open("gnome_cocktails")
        }

        interfaceOpened("gnome_cocktails") {
            for (row in Tables.get("gnome_cocktails").rows()) {
                val ingredients = row.itemList("ingredients")
                val amounts = row.intList("amounts")
                val dummies = row.itemList("dummies")
                for (index in ingredients.indices) {
                    val item = if (inventory.contains(ingredients[index], amounts[index])) ingredients[index] else dummies[index]
                    interfaces.sendItem("gnome_cocktails", "${row.rowId}_ingredient_${index + 1}", Item(item))
                }
                val available = has(Skill.Cooking, row.int("level")) && hasIngredients(row)
                interfaces.sendItem("gnome_cocktails", row.rowId, Item(if (available) row.rowId else "wizard_blizzard_3"))
            }
        }

        interfaceOption("Make", "gnome_cocktails:*") {
            mix(Rows.getOrNull("gnome_cocktails.${it.component}") ?: return@interfaceOption)
        }
    }

    private fun Player.hasIngredients(row: RowDefinition): Boolean {
        val amounts = row.intList("amounts")
        return row.itemList("ingredients").withIndex().all { (index, item) -> inventory.contains(item, amounts[index]) }
    }

    private fun Player.mix(row: RowDefinition) {
        if (!has(Skill.Cooking, row.int("level"), message = true)) {
            return
        }
        val mixed = inventory.transaction {
            replace("cocktail_shaker", row.item("mixed"))
            val amounts = row.intList("amounts")
            for ((index, item) in row.itemList("ingredients").withIndex()) {
                remove(item, amounts[index])
                if (item == "bucket_of_milk") {
                    add("bucket")
                }
            }
        }
        if (!mixed) {
            message("You don't have the ingredients to make that cocktail.") // TODO proper message
            return
        }
        closeMenu()
        exp(Skill.Cooking, 30.0)
        message("You mix the ingredients together in the cocktail shaker.") // TODO proper message
    }
}
