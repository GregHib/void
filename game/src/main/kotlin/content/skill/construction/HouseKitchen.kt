package content.skill.construction

import content.skill.construction.House.Companion.houseOwner
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.ChatType
import world.gregs.voidps.engine.entity.character.player.chat.inventoryFull
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.inv.transact.operation.ReplaceItem.replace
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.type.random

/**
 * Kitchen tea: water boiled in a kettle left on the stove makes a pot of four cups, better cups boost Construction more.
 * Leaves, water and milk are added with recipes.
 * https://runescape.wiki/w/Cup_of_tea?oldid=3844829
 * https://rsprox.net/download/269
 */
class HouseKitchen : Script {
    private val boilTicks = 5..15

    init {
        itemOnObjectOperate("full_kettle", "firepit_with_hook,firepit_with_pot,small_oven,large_oven,steel_range,fancy_range") { (target, item, slot) ->
            boil(target, item.id, slot)
        }

        objectOperate("Take-kettle") { (target) ->
            takeKettle(target)
        }

        itemOnObjectOperate("full_kettle", "firepit") {
            message("There's nowhere for you to hang a kettle over the fire.")
        }

        itemOnItem("hot_kettle", "teapot_clay,teapot_white,teapot_gold") { _, _ ->
            message("You should add tea leaves to the teapot first.")
        }

        itemOnItem("pot_of_tea_*_1,pot_of_tea_*_2,pot_of_tea_*_3,pot_of_tea_*_4", "empty_cup_player_owned_house,porcelain_cup_white,porcelain_cup_gold") { pot, cup, potSlot, cupSlot ->
            pour(pot, cup, potSlot, cupSlot)
        }

        consumed("cup_of_tea_clay,cup_of_tea_clay_milky") { _, _ ->
            levels.boost(Skill.Construction, 1)
        }

        consumed("cup_of_tea_white,cup_of_tea_white_milky") { _, _ ->
            levels.boost(Skill.Construction, 2)
        }

        consumed("cup_of_tea_gold,cup_of_tea_gold_milky") { _, _ ->
            levels.boost(Skill.Construction, 3)
        }
    }

    /**
     * A kettle boils on the stove it was left on whoever takes it off, so it's timed by the stoves tile for the owner of the house
     */
    private fun Player.boil(stove: GameObject, kettle: String, slot: Int) {
        if (!inventory.remove(slot, kettle)) {
            return
        }
        anim("cook_range")
        stove.replace("${stove.id}_kettle")
        message("You place the kettle over the fire.", ChatType.Filter)
        val ticks = boilTicks.random(random)
        (houseOwner() ?: this).start("kettle_boiling_${stove.tile.id}", ticks)
        queue("kettle_boiled", ticks) {
            message("The kettle boils.", ChatType.Filter)
        }
    }

    private fun Player.takeKettle(stove: GameObject) {
        if ((houseOwner() ?: this).hasClock("kettle_boiling_${stove.tile.id}")) {
            message("The kettle has not boiled yet.")
            return
        }
        if (!inventory.add("hot_kettle")) {
            inventoryFull()
            return
        }
        anim("cook_range")
        stove.replace(stove.id.removeSuffix("_kettle"))
    }

    private fun Player.pour(pot: Item, cup: Item, potSlot: Int, cupSlot: Int) {
        val servings = pot.id.substringAfterLast("_").toInt()
        val remaining = if (servings == 1) pot.def["empty"] else "${pot.id.substringBeforeLast("_")}_${servings - 1}"
        val tea = when (cup.id) {
            "porcelain_cup_white" -> "cup_of_tea_white"
            "porcelain_cup_gold" -> "cup_of_tea_gold"
            else -> "cup_of_tea_clay"
        }
        inventory.transaction {
            replace(potSlot, pot.id, remaining)
            replace(cupSlot, cup.id, tea)
        }
        message("You pour some tea.", ChatType.Filter)
    }
}
