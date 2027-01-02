package content.minigame.shades_of_mortton

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.replace

/**
 * Lighting the fire altar once the temple is repaired and blessing olive oil and serums in its flame
 * https://runescape.wiki/w/Shades_of_Mort'ton_(minigame)?oldid=3940664 https://youtu.be/YjFjAm0NepE?t=376
 */
class FlamtaerAltar : Script {

    init {
        objectOperate("Light", "flamtaer_altar") { (target) ->
            light(target)
        }

        itemOnObjectOperate("tinderbox", "flamtaer_altar") { (target) ->
            light(target)
        }

        itemOnObjectOperate("olive_oil_1,olive_oil_2,olive_oil_3,olive_oil_4", "flamtaer_altar_lit") {
            val doses = it.item.id.removePrefix("olive_oil_").toInt()
            bless(it.item, it.slot, "sacred_oil_$doses", required = 100, cost = doses * 9, "You carefully sanctify the oil in the sacred flame.")
        }

        itemOnObjectOperate("serum_207_1,serum_207_2,serum_207_3,serum_207_4", "flamtaer_altar_lit") {
            bless(it.item, it.slot, it.item.id.replace("207", "208"), required = 200, cost = 200, "You carefully sanctify the serum in the sacred flame.") // TODO proper message
        }
    }

    private suspend fun Player.light(altar: GameObject) {
        if (!inventory.contains("tinderbox")) {
            message("You need a tinderbox to light the altar.") // TODO proper message
            return
        }
        if (get("flamtaer_sanctity", 0) < 100) {
            message("You need at least 10% sanctity to light the altar.") // TODO proper message
            return
        }
        message("You attempt to light the fire altar.")
        do {
            anim("light_torch")
            pause(2)
            // It could have collapsed or been lit by someone else in the meantime
            if (GameObjects.findOrNull(altar.tile, "flamtaer_altar") == null || tile.distanceTo(altar.tile) > 1) {
                return
            }
            // TODO the chance is a guess, same as lighting regular logs
        } while (!Level.success(levels.get(Skill.Firemaking), Tables.intRange("firemaking.logs.chance")))
        GameObjects.add("flamtaer_altar_lit", altar.tile, altar.shape, altar.rotation)
        message("You light the temple fire.")
        exp(Skill.Firemaking, 100.0)
    }

    private fun Player.bless(item: Item, slot: Int, blessed: String, required: Int, cost: Int, text: String) {
        val sanctity = get("flamtaer_sanctity", 0)
        if (sanctity < required) {
            message("You need at least ${required / 10}% sanctity to bless that.") // TODO proper message
            return
        }
        if (!inventory.replace(slot, item.id, blessed)) {
            return
        }
        set("flamtaer_sanctity", sanctity - cost)
        anim("take")
        message(text)
    }
}
