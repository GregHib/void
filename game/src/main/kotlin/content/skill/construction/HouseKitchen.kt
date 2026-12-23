package content.skill.construction

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.entity.character.player.chat.ChatType
import world.gregs.voidps.engine.entity.character.player.chat.inventoryFull
import world.gregs.voidps.engine.entity.character.player.chat.noInterest
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.inv.transact.operation.ReplaceItem.replace
import world.gregs.voidps.engine.queue.queue

/**
 * Kitchen tea: water boiled in a kettle left on the stove makes a pot of four cups, better cups boost Construction more.
 * Leaves, water and milk are added with recipes.
 * https://runescape.wiki/w/Cup_of_tea?oldid=3844829
 */
class HouseKitchen : Script {
    private val boilTicks = 4 // Guessed

    init {
        itemOnObjectOperate("full_kettle", "firepit_with_hook,firepit_with_pot,small_oven,large_oven,steel_range,fancy_range") { (target, item, slot) ->
            if (!inventory.remove(slot, item.id)) {
                return@itemOnObjectOperate
            }
            anim("cook_range")
            target.replace("${target.id}_kettle")
            start("kettle_boiling", boilTicks)
            queue("kettle_boiled", boilTicks) {
                // https://runescape.wiki/w/Kettle?oldid=3608408
                message("The kettle boils.", ChatType.Filter)
            }
        }

        objectOperate("Take-kettle") { (target) ->
            if (!inventory.add(if (hasClock("kettle_boiling")) "full_kettle" else "hot_kettle")) {
                inventoryFull()
                return@objectOperate
            }
            anim("cook_range")
            target.replace(target.id.removeSuffix("_kettle"))
        }

        // There's nothing to hang a kettle from
        // https://oldschool.runescape.wiki/w/Cup_of_tea_(Player-owned_house)
        itemOnObjectOperate("full_kettle", "firepit") {
            noInterest()
        }

        itemOnItem("pot_of_tea_*_1,pot_of_tea_*_2,pot_of_tea_*_3,pot_of_tea_*_4", "empty_cup_player_owned_house,porcelain_cup_white,porcelain_cup_gold") { pot, cup, potSlot, cupSlot ->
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
            message("You pour some tea.", ChatType.Filter) // TODO proper message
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
}
