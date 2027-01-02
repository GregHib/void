package content.skill.cooking.brewing

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.noInterest
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.replace
import world.gregs.voidps.engine.queue.weakQueue

/**
 * A full barrel holds 8 pints, a glass takes 1 and a keg up to 4.
 */
class AleBarrel : Script {

    init {
        objectOperate("Level", "ale_barrel_*") { (target) ->
            val container = if (inventory.contains("calquat_keg")) "calquat_keg" else "beer_glass"
            if (!inventory.contains(container)) {
                message("You need a beer glass or a calquat keg to do that.") // TODO proper message
                return@objectOperate
            }
            level(target.id, container)
        }

        itemOnObjectOperate("beer_glass,calquat_keg", "ale_barrel_*") { (target, item) ->
            level(target.id, item.id)
        }

        objectOperate("Drain", "ale_barrel_*") { (target) ->
            clear(target.id)
            sound("farming_valve")
            message("You drain the barrel.") // TODO proper message
        }
    }

    private fun Player.level(barrel: String, container: String) {
        val contents = get(barrel, "empty")
        val pints = contents.substringAfterLast("_").toIntOrNull()
        if (pints == null) {
            noInterest()
            return
        }
        val brew = contents.substringBeforeLast("_")
        val mature = brew.endsWith("_mature")
        val row = Rows.get("brewing.${brew.removeSuffix("_mature")}")
        val keg = container == "calquat_keg"
        val taken = if (keg) minOf(pints, 4) else 1
        val glass = row.item(if (mature) "mature_glass" else "glass")
        val filled = if (keg) "${row.string(if (mature) "mature_keg" else "keg")}_$taken" else glass
        if (!inventory.replace(container, filled)) {
            return
        }
        val name = ItemDefinitions.get(glass).name
        val ticks = anim(if (keg) "farming_fill_keg" else "farming_fill_glass")
        sound("farming_pourpint")
        message("You fill the ${if (keg) "keg" else "glass"} with $name.") // TODO proper message
        if (pints == taken) {
            clear(barrel)
            message("The barrel is now empty.") // TODO proper message
            return
        }
        set(barrel, "${brew}_${pints - taken}")
        weakQueue("level_barrel", ticks.coerceAtLeast(1)) {
            level(barrel, container)
        }
    }
}
