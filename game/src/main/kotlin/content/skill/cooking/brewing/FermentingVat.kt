package content.skill.cooking.brewing

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.noInterest
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.inv.replace
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove
import world.gregs.voidps.engine.timer.epochMinutes

/**
 * Ales take water, barley malt, optionally "the stuff", an ingredient then yeast.
 * Cider only takes apple mush and yeast.
 * https://runescape.wiki/w/Brewing?oldid=3843317
 */
class FermentingVat : Script {

    init {
        itemOnObjectOperate(obj = "vat_*") { (target, item) ->
            when (item.id) {
                "bucket_of_water" -> addWater(target.id)
                "barley_malt" -> addMalt(target.id)
                "the_stuff" -> addStuff(target.id)
                "ale_yeast" -> addYeast(target.id)
                else -> addIngredient(target.id, item.id)
            }
        }
    }

    private fun Player.addWater(vat: String) {
        if (get(vat, "empty") != "empty") {
            refuse()
            return
        }
        val filled = inventory.transaction {
            remove("bucket_of_water", 2)
            add("bucket", 2)
        }
        if (!filled) {
            message("You need two buckets of water to fill the vat.") // TODO proper message
            return
        }
        set(vat, "water")
        anim("farming_pour_water")
        sound("fill_vat")
        message("You add some water to the vat.") // TODO proper message
    }

    private fun Player.addMalt(vat: String) {
        if (get(vat, "empty") != "water") {
            refuse()
            return
        }
        if (!inventory.remove("barley_malt", 2)) {
            message("You need two handfuls of barley malt to add to the vat.") // TODO proper message
            return
        }
        set(vat, "barley")
        sprinkle("barley malt")
    }

    private fun Player.addStuff(vat: String) {
        if (get(vat, "empty") != "barley" || get("${vat}_stuff", false)) {
            refuse()
            return
        }
        if (!inventory.remove("the_stuff")) {
            return
        }
        set("${vat}_stuff", true)
        anim("farming_ingredient_sprinkle")
        message("You add \"the stuff\" to the vat.") // TODO proper message
    }

    private fun Player.addIngredient(vat: String, item: String) {
        val brew = Tables.get("brewing").rows().firstOrNull { it.item("ingredient") == item }
        if (brew == null) {
            noInterest()
            return
        }
        val cider = brew.rowId == "cider"
        if (get(vat, "empty") != if (cider) "empty" else "barley") {
            refuse()
            return
        }
        if (!has(Skill.Cooking, brew.int("level"), message = true)) {
            return
        }
        val amount = brew.int("amount")
        val name = ItemDefinitions.get(item).name.lowercase()
        val added = inventory.transaction {
            remove(item, amount)
            if (cider) {
                add("bucket", amount)
            }
        }
        if (!added) {
            message("You need $amount $name to add to the vat.") // TODO proper message
            return
        }
        set(vat, "${brew.rowId}_hops")
        sprinkle(name)
    }

    private fun Player.addYeast(vat: String) {
        val contents = get(vat, "empty")
        if (!contents.endsWith("_hops")) {
            refuse()
            return
        }
        if (!inventory.replace("ale_yeast", "empty_pot")) {
            return
        }
        set(vat, contents.replace("_hops", "_brewing_1"))
        set("${vat}_turn", epochMinutes() + Settings["cooking.brewing.mins", 720])
        timers.startIfAbsent("brewing")
        anim("farming_ingredient_sprinkle")
        message("You add a pot of ale yeast to the vat.") // TODO proper message
        message("The contents of the vat begin to ferment.") // TODO proper message
    }

    private fun Player.sprinkle(ingredient: String) {
        anim("farming_ingredient_sprinkle")
        message("You add some $ingredient to the vat.") // TODO proper message
    }

    private fun Player.refuse() {
        message("You can't add that to this vat.") // TODO proper message
    }
}
