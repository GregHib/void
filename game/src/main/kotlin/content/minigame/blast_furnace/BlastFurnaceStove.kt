package content.minigame.blast_furnace

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.areaSound
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.replace

class BlastFurnaceStove : Script {

    init {
        objectOperate("Collect", "blast_furnace_coke") {
            collect()
        }

        itemOnObjectOperate("spade", "blast_furnace_coke") {
            collect()
        }

        objectOperate("Refuel", "blast_furnace_stove_*") {
            refuel()
        }

        itemOnObjectOperate("spadeful_of_coke", "blast_furnace_stove_*") {
            refuel()
        }
    }

    private suspend fun Player.collect() {
        if (!inventory.contains("spade")) {
            message("You need a spade to do that.") // TODO proper message
            return
        }
        anim("blast_furnace_coke_up")
        areaSound("blast_furnace_collect_coke", tile, radius = 4)
        delay(1)
        inventory.replace("spade", "spadeful_of_coke")
    }

    private suspend fun Player.refuel() {
        if (!inventory.contains("spadeful_of_coke")) {
            message("You need some coke to do that.") // TODO proper message
            return
        }
        if (!has(Skill.Firemaking, 30, message = true)) {
            return
        }
        val foreman = BlastFurnace.foreman() ?: return
        if (BlastFurnace.coke(foreman) >= BlastFurnace.MAX_COKE) {
            message("The furnace is full of coke already.") // https://runescape.wiki/w/Talk:Blast_Furnace
            return
        }
        anim("blast_furnace_coke_down")
        areaSound("blast_furnace_refuel_stove", tile, radius = 4)
        delay(2)
        if (!inventory.replace("spadeful_of_coke", "spade")) {
            return
        }
        anim("blast_furnace_coke_finish")
        foreman.inc("blast_furnace_coke", max = BlastFurnace.MAX_COKE)
        exp(Skill.Firemaking, 5.0)
        BlastFurnace.helped(this)
    }
}
